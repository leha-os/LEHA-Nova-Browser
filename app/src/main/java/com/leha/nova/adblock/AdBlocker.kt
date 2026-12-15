/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.adblock

import android.content.Context
import android.net.Uri
import com.leha.nova.data.Prefs
import com.leha.nova.data.Store
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Three-layer content blocker:
 *  1. network layer  – host rules (`||host^`, hosts files) and URL path patterns
 *  2. cosmetic layer – element hiding selectors (`##selector`, `site##selector`)
 *  3. script layer   – site scripts (YouTube ad skipping) injected by the tab
 */
class AdBlocker(private val context: Context, private val prefs: Prefs, private val store: Store) {

    data class FilterSource(val id: String, val title: String, val url: String)

    @Volatile private var blockedHosts: Set<String> = emptySet()
    @Volatile private var exceptionHosts: Set<String> = emptySet()
    @Volatile private var pathPatterns: List<String> = emptyList()
    @Volatile private var genericCss: String = ""
    @Volatile private var siteCss: Map<String, List<String>> = emptyMap()
    @Volatile var ruleCount = 0
        private set

    private val filterDir = File(context.filesDir, "filters").apply { mkdirs() }

    fun load() {
        val hosts = HashSet<String>(65536)
        val exceptions = HashSet<String>()
        val paths = ArrayList<String>()
        val generic = LinkedHashSet<String>()
        val perSite = HashMap<String, MutableList<String>>()
        val parser = Parser(hosts, exceptions, paths, generic, perSite)

        runCatching {
            context.assets.open("adblock/base.txt").bufferedReader().useLines { it.forEach(parser::line) }
        }
        val enabled = prefs.filterLists
        SOURCES.filter { it.id in enabled }.forEach { src ->
            val f = File(filterDir, "${src.id}.txt")
            if (f.exists()) runCatching { f.bufferedReader().useLines { it.forEach(parser::line) } }
        }
        store.customNetworkRules.forEach(parser::line)
        store.customCssRules.forEach { rule ->
            if (rule.contains("##")) parser.line(rule) else parser.line("##$rule")
        }

        blockedHosts = hosts
        exceptionHosts = exceptions
        pathPatterns = paths
        genericCss = buildCss(generic.take(MAX_GENERIC_SELECTORS))
        siteCss = perSite
        ruleCount = hosts.size + paths.size + generic.size + perSite.values.sumOf { it.size }
    }

    /** Returns the matching rule when the request must be blocked, or null. */
    fun match(url: Uri, pageHost: String?): String? {
        if (!prefs.adblock) return null
        if (pageHost != null && store.site(pageHost)?.adblockOff == true) return null
        val full = url.toString()
        if (store.allowedUrls.contains(full)) return null
        val host = url.host?.lowercase() ?: return null
        // Requests to the page's own host are never blocked.
        if (pageHost != null && (host == pageHost || host == "www.$pageHost")) return null
        if (matchesHost(host, exceptionHosts) != null) return null
        matchesHost(host, blockedHosts)?.let { return "||$it^" }
        val path = full.substringAfter(host).lowercase()
        for (p in pathPatterns) if (path.contains(p)) return p
        return null
    }

    private fun matchesHost(host: String, set: Set<String>): String? {
        if (set.isEmpty()) return null
        var h = host
        while (true) {
            if (set.contains(h)) return h
            val dot = h.indexOf('.')
            if (dot < 0 || dot == h.length - 1) return null
            h = h.substring(dot + 1)
            if (!h.contains('.')) return null
        }
    }

    /** Stylesheet hiding ad elements on a page host. */
    fun cssFor(host: String): String {
        if (!prefs.adblock || store.site(host)?.adblockOff == true) return ""
        val sb = StringBuilder(genericCss)
        val map = siteCss
        var h = host
        while (h.contains('.')) {
            map[h]?.let { sb.append(buildCss(it)) }
            h = h.substringAfter('.')
        }
        return sb.toString()
    }

    fun isEnabledFor(host: String) = prefs.adblock && store.site(host)?.adblockOff != true

    /** Downloads the enabled filter lists. Returns the number of lists updated. */
    fun updateLists(client: OkHttpClient): Int {
        val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()
        var ok = 0
        SOURCES.filter { it.id in prefs.filterLists }.forEach { src ->
            runCatching {
                http.newCall(Request.Builder().url(src.url).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val tmp = File(filterDir, "${src.id}.tmp")
                    resp.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    if (tmp.length() > 0 && tmp.renameTo(File(filterDir, "${src.id}.txt"))) ok++
                }
            }
        }
        if (ok > 0) prefs.filtersUpdatedAt = System.currentTimeMillis()
        load()
        return ok
    }

    private fun buildCss(selectors: Collection<String>): String {
        if (selectors.isEmpty()) return ""
        val sb = StringBuilder()
        selectors.chunked(400).forEach { chunk ->
            sb.append(chunk.joinToString(",")).append("{display:none!important;}\n")
        }
        return sb.toString()
    }

    private class Parser(
        val hosts: MutableSet<String>,
        val exceptions: MutableSet<String>,
        val paths: MutableList<String>,
        val generic: MutableSet<String>,
        val perSite: MutableMap<String, MutableList<String>>,
    ) {
        private val allowedOptions = setOf(
            "third-party", "3p", "script", "image", "subdocument", "xmlhttprequest", "popup", "all",
            "media", "object", "ping", "other", "important", "document"
        )

        fun line(raw: String) {
            val line = raw.trim()
            if (line.isEmpty() || line[0] == '!' || line[0] == '[' || line[0] == '#' && !line.startsWith("##")) return
            when {
                line.contains("#@#") || line.contains("#?#") || line.contains("#$#") || line.contains("#%#") -> return
                line.contains("##") -> cosmetic(line)
                line.startsWith("@@||") -> hostRule(line.substring(4))?.let { exceptions += it }
                line.startsWith("@@") -> return
                line.startsWith("||") -> hostRule(line.substring(2))?.let { hosts += it }
                line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") -> {
                    val h = line.substringAfter(' ').trim().substringBefore(' ').substringBefore('#').lowercase()
                    if (h.contains('.') && h != "localhost" && h != "0.0.0.0") hosts += h
                }
                line.startsWith("/") && line.length > 4 && !line.contains('$') && !line.endsWith("/") -> return
                !line.contains('$') && !line.contains('*') && !line.contains('^') && line.length >= 6 &&
                    line.contains('/') && !line.contains(' ') -> paths += line.lowercase()
                !line.contains(' ') && !line.contains('/') && line.count { it == '.' } >= 1 &&
                    Regex("^[a-z0-9.-]+$").matches(line) -> hosts += line
            }
        }

        private fun hostRule(rest: String): String? {
            val caret = rest.indexOf('^')
            val hostPart: String
            val after: String
            if (caret >= 0) {
                hostPart = rest.substring(0, caret)
                after = rest.substring(caret + 1)
            } else {
                val dollar = rest.indexOf('$')
                hostPart = if (dollar >= 0) rest.substring(0, dollar) else rest
                after = if (dollar >= 0) rest.substring(dollar) else ""
                if (hostPart.contains('/')) return null
            }
            if (hostPart.isEmpty() || hostPart.contains('*') || hostPart.contains('/') || !hostPart.contains('.')) return null
            if (after.isNotEmpty() && after != "|") {
                if (!after.startsWith("$")) return null
                val opts = after.substring(1).split(',')
                if (opts.any { o -> o.removePrefix("~") !in allowedOptions }) return null
            }
            return hostPart.lowercase()
        }

        private fun cosmetic(line: String) {
            val idx = line.indexOf("##")
            val domains = line.substring(0, idx)
            val selector = line.substring(idx + 2).trim()
            if (selector.isEmpty() || selector.startsWith("+js") || selector.contains(":-abp") ||
                selector.contains(":has-text") || selector.contains(":xpath") || selector.contains(":style") ||
                selector.contains(":matches-") || selector.contains(":upward") || selector.contains(":remove")
            ) return
            if (domains.isEmpty()) {
                generic += selector
            } else {
                domains.split(',').forEach { d ->
                    val dom = d.trim().lowercase()
                    if (dom.isNotEmpty() && !dom.startsWith("~")) perSite.getOrPut(dom.removePrefix("www.")) { ArrayList() } += selector
                }
            }
        }
    }

    companion object {
        const val MAX_GENERIC_SELECTORS = 6000

        val SOURCES = listOf(
            FilterSource("easylist", "EasyList", "https://easylist.to/easylist/easylist.txt"),
            FilterSource("easyprivacy", "EasyPrivacy", "https://easylist.to/easylist/easyprivacy.txt"),
            FilterSource("abpvn", "ABPVN (Việt Nam)", "https://abpvn.com/filter/abpvn-IPl6HE.txt"),
            FilterSource("adguard_mobile", "AdGuard Mobile", "https://filters.adtidy.org/extension/ublock/filters/11.txt"),
            FilterSource("peter_lowe", "Peter Lowe's List", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext"),
            FilterSource("annoyances", "Fanboy Annoyances", "https://secure.fanboy.co.nz/fanboy-annoyance.txt"),
        )
    }
}
