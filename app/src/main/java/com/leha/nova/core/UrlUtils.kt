/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.core

import android.net.Uri
import android.util.Patterns
import java.net.URLEncoder

object UrlUtils {
    const val HOME_URL = "file:///android_asset/home/index.html"

    fun isHome(url: String?) = url != null && url.startsWith(HOME_URL)

    fun host(url: String?): String = try {
        Uri.parse(url ?: "").host?.removePrefix("www.") ?: ""
    } catch (_: Exception) { "" }

    fun searchUrl(engine: String, query: String, custom: String = ""): String {
        val q = URLEncoder.encode(query, "UTF-8")
        return when (engine) {
            "bing" -> "https://www.bing.com/search?q=$q"
            "duckduckgo" -> "https://duckduckgo.com/?q=$q"
            "coccoc" -> "https://coccoc.com/search?query=$q"
            "yandex" -> "https://yandex.com/search/?text=$q"
            "brave" -> "https://search.brave.com/search?q=$q"
            "custom" -> if (custom.contains("%s")) custom.replace("%s", q) else "https://www.google.com/search?q=$q"
            else -> "https://www.google.com/search?q=$q"
        }
    }

    /** Turns raw omnibox input into a loadable URL, or a search URL. */
    fun resolveInput(input: String, engine: String, custom: String = "", httpsUpgrade: Boolean = true): String {
        val text = input.trim()
        if (text.isEmpty()) return HOME_URL
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://") ||
            lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("view-source:")
        ) return text
        if (!text.contains(' ') && (Patterns.WEB_URL.matcher(text).matches() || text.startsWith("localhost") ||
                Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$").matches(text))
        ) {
            return (if (httpsUpgrade) "https://" else "http://") + text
        }
        return searchUrl(engine, text, custom)
    }

    fun displayUrl(url: String?): String {
        if (url == null || isHome(url)) return ""
        return url
    }

    fun shortDisplay(url: String?): String {
        if (url == null || isHome(url)) return ""
        return url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
    }

    fun fileNameFromUrl(url: String, fallbackExt: String = ""): String {
        val last = Uri.parse(url).lastPathSegment?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: "file"
        val clean = last.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80)
        return if (fallbackExt.isNotEmpty() && !clean.contains('.')) "$clean.$fallbackExt" else clean
    }

    fun isMediaUrl(url: String): String? {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") -> "m3u8"
            path.endsWith(".mpd") -> "mpd"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "mp4"
            path.endsWith(".webm") -> "webm"
            path.endsWith(".mov") -> "mov"
            path.endsWith(".mp3") || path.endsWith(".m4a") -> "audio"
            else -> null
        }
    }
}
