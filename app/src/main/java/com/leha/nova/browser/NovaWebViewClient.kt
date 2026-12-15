/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.leha.nova.NovaApp
import com.leha.nova.core.UrlUtils
import com.leha.nova.proxy.NetEngine
import java.io.ByteArrayInputStream
import java.util.Collections

class NovaWebViewClient(private val tab: BrowserTab, private val host: TabHost) : WebViewClient() {

    private val app = NovaApp.instance

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "http" || scheme == "https") {
            if (!request.isForMainFrame) return false
            val target = uri.toString()
            if (scheme == "http" && app.prefs.httpsUpgrade && shouldUpgrade(uri)) {
                upgraded += uri.host ?: ""
                tab.load(target.replaceFirst("http://", "https://"))
                return true
            }
            val newHost = UrlUtils.host(target)
            if (newHost != tab.pageHost) {
                tab.pageHost = newHost
                if (tab.updateUserAgent(newHost)) {
                    tab.load(target)
                    return true
                }
            }
            return false
        }
        if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "file" || scheme == "javascript") return false
        host.onExternalScheme(tab, uri, request.hasGesture())
        return true
    }

    private fun shouldUpgrade(uri: Uri): Boolean {
        val h = uri.host ?: return false
        if (h in httpOnly || h == "localhost" || Regex("^[0-9.]+$").matches(h) || h.endsWith(".local")) return false
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        tab.url = url
        tab.currentUrl = url
        tab.pageHost = UrlUtils.host(url)
        tab.loading = true
        tab.favicon = favicon
        tab.blocked.clear()
        tab.media.clear()
        tab.applySettings()
        injectCosmetic(view)
        host.onPageStarted(tab)
    }

    override fun onPageCommitVisible(view: WebView, url: String) {
        injectCosmetic(view)
    }

    override fun onPageFinished(view: WebView, url: String) {
        tab.loading = false
        tab.url = url
        tab.currentUrl = url
        val ctx = view.context
        injectCosmetic(view)
        if (!UrlUtils.isHome(url)) {
            view.evaluateJavascript(Scripts.get(ctx, "media.js"), null)
            if (app.prefs.backgroundPlay) view.evaluateJavascript(Scripts.get(ctx, "bgplay.js"), null)
            val h = tab.pageHost
            if (app.prefs.ytAdSkip && app.adBlocker.isEnabledFor(h) && (h.endsWith("youtube.com") || h == "youtu.be")) {
                view.evaluateJavascript(Scripts.get(ctx, "youtube.js"), null)
            }
            val siteSpeed = app.store.site(h)?.speed ?: 0f
            val rate = if (siteSpeed > 0f) siteSpeed else tab.speed
            if (rate != 1f) view.evaluateJavascript(Scripts.setSpeed(rate), null)
        }
        host.onPageFinished(tab)
    }

    private fun injectCosmetic(view: WebView) {
        val h = tab.pageHost
        if (h.isEmpty()) return
        val css = app.adBlocker.cssFor(h)
        if (css.isNotEmpty()) view.evaluateJavascript(Scripts.injectCss("__nova_ab", css), null)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        tab.url = url
        tab.currentUrl = url
        host.onTabChanged(tab)
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        val scheme = uri.scheme ?: return null
        if (scheme != "http" && scheme != "https") return null
        val url = uri.toString()

        if (!request.isForMainFrame) {
            val rule = app.adBlocker.match(uri, tab.pageHost.ifEmpty { null })
            if (rule != null) {
                tab.blocked += BlockedItem(url, rule)
                host.onBlocked(tab)
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            UrlUtils.isMediaUrl(url)?.let { type ->
                if (type != "audio" && !tab.media.containsKey(url)) {
                    tab.media[url] = MediaItem(url, type, title = tab.title)
                    host.onMediaFound(tab)
                }
            }
        }

        val route = tab.route
        if (route.intercept) {
            val client = NetEngine.client(route.proxy, route.doh, tab.cookieManager)
            return NetEngine.fetch(request, client, tab.userAgent)
        }
        return null
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!request.isForMainFrame) return
        val uri = request.url
        val h = uri.host ?: return
        if (uri.scheme == "https" && h in upgraded && h !in httpOnly) {
            httpOnly += h
            tab.load(uri.toString().replaceFirst("https://", "http://"))
        }
    }

    override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, hostName: String, realm: String?) {
        val p = tab.route.proxy ?: NetEngine.globalProxy
        if (p != null && p.hasAuth && p.host.equals(hostName, true)) {
            handler.proceed(p.username, p.password)
            return
        }
        app.store.proxies.firstOrNull { it.hasAuth && it.host.equals(hostName, true) }?.let {
            handler.proceed(it.username, it.password)
            return
        }
        host.onHttpAuth(tab, handler, hostName, realm)
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        host.onSslError(tab, handler, error)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        host.onRendererGone(tab)
        return true
    }

    companion object {
        private val upgraded: MutableSet<String> = Collections.synchronizedSet(HashSet())
        private val httpOnly: MutableSet<String> = Collections.synchronizedSet(HashSet())
    }
}
