/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.proxy

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.leha.nova.data.ProxyProfile
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.ByteArrayInputStream
import java.net.Authenticator
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Network routing for the browser.
 *
 * The WebView process has one global proxy (set through [ProxyController]); it carries the
 * proxy of the primary pane. Every other pane that uses a different route (another proxy,
 * direct, or DNS-over-HTTPS) has its GET traffic fetched here through its own OkHttp client,
 * so each pane leaves the device from its own IP.
 */
object NetEngine {

    val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val clients = ConcurrentHashMap<String, OkHttpClient>()
    private val socksCredentials = ConcurrentHashMap<String, ProxyProfile>()
    @Volatile var globalProxy: ProxyProfile? = null
        private set

    init {
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                val p = socksCredentials["$requestingHost:$requestingPort"] ?: return null
                return PasswordAuthentication(p.username, p.password.toCharArray())
            }
        })
    }

    fun dohDns(mode: String): Dns? {
        val url = when (mode) {
            "cloudflare" -> "https://cloudflare-dns.com/dns-query"
            "google" -> "https://dns.google/dns-query"
            "adguard" -> "https://dns.adguard-dns.com/dns-query"
            "quad9" -> "https://dns.quad9.net/dns-query"
            else -> return null
        }
        val bootstrap = when (mode) {
            "cloudflare" -> listOf("1.1.1.1", "1.0.0.1")
            "google" -> listOf("8.8.8.8", "8.8.4.4")
            "adguard" -> listOf("94.140.14.14", "94.140.15.15")
            else -> listOf("9.9.9.9", "149.112.112.112")
        }.map { InetAddress.getByName(it) }
        return DnsOverHttps.Builder().client(base).url(url.toHttpUrl()).bootstrapDnsHosts(bootstrap).build()
    }

    /** Client for one route: a proxy (or none), a DNS mode and a cookie store. */
    fun client(profile: ProxyProfile?, doh: String, cookies: CookieManager?): OkHttpClient {
        val key = "${profile?.key ?: "direct"}|$doh|${System.identityHashCode(cookies)}"
        return clients.getOrPut(key) {
            val b = base.newBuilder()
            if (profile != null) {
                val type = if (profile.type == ProxyProfile.SOCKS5) Proxy.Type.SOCKS else Proxy.Type.HTTP
                b.proxy(Proxy(type, InetSocketAddress.createUnresolved(profile.host, profile.port)))
                if (profile.hasAuth) {
                    if (type == Proxy.Type.HTTP) {
                        b.proxyAuthenticator { _, response ->
                            if (response.request.header("Proxy-Authorization") != null) null
                            else response.request.newBuilder()
                                .header("Proxy-Authorization", Credentials.basic(profile.username, profile.password))
                                .build()
                        }
                    } else {
                        socksCredentials["${profile.host}:${profile.port}"] = profile
                    }
                }
            } else {
                b.proxy(Proxy.NO_PROXY)
            }
            if (profile?.type != ProxyProfile.SOCKS5) dohDns(doh)?.let { b.dns(it) }
            if (cookies != null) b.cookieJar(WebViewCookieJar(cookies))
            b.build()
        }
    }

    fun invalidate() = clients.clear()

    /** Applies the process-wide WebView proxy. */
    fun applyGlobal(profile: ProxyProfile?, executor: Executor, done: () -> Unit = {}) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            globalProxy = null
            done(); return
        }
        if (profile?.key == globalProxy?.key && (profile != null) == (globalProxy != null)) {
            done(); return
        }
        globalProxy = profile
        val controller = ProxyController.getInstance()
        if (profile == null) {
            controller.clearProxyOverride(executor) { done() }
        } else {
            val scheme = when (profile.type) {
                ProxyProfile.SOCKS5 -> "socks5"
                ProxyProfile.HTTPS -> "https"
                else -> "http"
            }
            val config = ProxyConfig.Builder()
                .addProxyRule("$scheme://${profile.host}:${profile.port}")
                .addBypassRule("127.0.0.1")
                .addBypassRule("localhost")
                .build()
            controller.setProxyOverride(config, executor) { done() }
        }
    }

    val globalProxySupported get() = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    /**
     * Fetches a WebView request through [client]. Never falls back to a direct connection:
     * failures are answered with an error response so the route cannot leak.
     */
    fun fetch(request: WebResourceRequest, client: OkHttpClient, userAgent: String): WebResourceResponse? {
        if (!request.method.equals("GET", true)) return null
        val url = request.url.toString()
        if (!url.startsWith("http")) return null
        return try {
            val rb = Request.Builder().url(url)
            request.requestHeaders.forEach { (k, v) ->
                if (!k.equals("Accept-Encoding", true) && !k.equals("Cookie", true)) rb.header(k, v)
            }
            if (request.requestHeaders.keys.none { it.equals("User-Agent", true) }) rb.header("User-Agent", userAgent)
            val resp = client.newCall(rb.build()).execute()
            val finalUrl = resp.request.url.toString()
            if (request.isForMainFrame && finalUrl != url) {
                resp.close()
                return html(200, "<script>location.replace(${jsString(finalUrl)})</script>")
            }
            val body = resp.body ?: return html(502, "")
            val ct = body.contentType()
            val mime = ct?.let { "${it.type}/${it.subtype}" } ?: guessMime(url)
            val charset = ct?.charset()?.name() ?: if (mime.startsWith("text/")) "utf-8" else null
            val headers = LinkedHashMap<String, String>()
            resp.headers.names().forEach { name ->
                val lower = name.lowercase()
                if (lower != "content-encoding" && lower != "content-length" && lower != "transfer-encoding" && lower != "set-cookie") {
                    headers[name] = resp.headers.values(name).joinToString(", ")
                }
            }
            var code = resp.code
            var reason = resp.message.ifBlank { "OK" }
            if (code in 300..399 || code < 100) { code = 200; reason = "OK" }
            WebResourceResponse(mime, charset, code, reason, headers, body.byteStream())
        } catch (e: Exception) {
            if (request.isForMainFrame) {
                html(502, errorPage(url, e.message ?: e.javaClass.simpleName))
            } else {
                WebResourceResponse("text/plain", "utf-8", 502, "Bad Gateway", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
        }
    }

    fun html(code: Int, content: String) = WebResourceResponse(
        "text/html", "utf-8", code, if (code == 200) "OK" else "Bad Gateway",
        mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(content.toByteArray())
    )

    private fun errorPage(url: String, msg: String) = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>body{font-family:system-ui,sans-serif;padding:32px 20px;color:#333;background:#f3f6fb}
        h2{color:#2B6BEA}code{word-break:break-all;color:#666}</style></head>
        <body><h2>Proxy/Network</h2><p>${escape(msg)}</p><code>${escape(url)}</code></body></html>
    """.trimIndent()

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun jsString(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun guessMime(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".js") -> "application/javascript"
            path.endsWith(".css") -> "text/css"
            path.endsWith(".png") -> "image/png"
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
            path.endsWith(".gif") -> "image/gif"
            path.endsWith(".webp") -> "image/webp"
            path.endsWith(".svg") -> "image/svg+xml"
            path.endsWith(".json") -> "application/json"
            path.endsWith(".woff2") -> "font/woff2"
            path.endsWith(".mp4") -> "video/mp4"
            else -> "text/html"
        }
    }

    /** Result of an IP check through a route. */
    data class IpInfo(val ip: String, val country: String, val city: String, val isp: String)

    fun checkIp(profile: ProxyProfile?, doh: String): IpInfo {
        val c = client(profile, doh, null)
        val body = c.newCall(Request.Builder().url("http://ip-api.com/json/?fields=query,country,city,isp").build())
            .execute().use { it.body?.string() ?: "" }
        val o = org.json.JSONObject(body)
        return IpInfo(o.optString("query"), o.optString("country"), o.optString("city"), o.optString("isp"))
    }
}

/** Bridges OkHttp cookies with a WebView [CookieManager] so proxied tabs keep their sessions. */
class WebViewCookieJar(private val manager: CookieManager) : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val u = url.toString()
        cookies.forEach { manager.setCookie(u, it.toString()) }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = manager.getCookie(url.toString()) ?: return emptyList()
        return raw.split(';').mapNotNull { Cookie.parse(url, it.trim()) }
    }
}
