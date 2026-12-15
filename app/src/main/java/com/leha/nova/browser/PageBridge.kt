/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.webkit.JavascriptInterface
import com.leha.nova.core.UrlUtils
import org.json.JSONArray
import org.json.JSONObject

/** JavaScript interface exposed to pages as `NovaBridge`. */
class PageBridge(private val tab: BrowserTab, private val host: TabHost) {

    @JavascriptInterface
    fun onMedia(json: String) {
        runCatching {
            val o = JSONObject(json)
            val url = o.getString("url")
            if (!url.startsWith("https://") && !url.startsWith("http://") || url.length > 8192 || tab.media.size >= 150) return
            val type = UrlUtils.isMediaUrl(url) ?: if (o.optString("tag") == "audio") "audio" else "mp4"
            val item = tab.media[url] ?: MediaItem(url, type)
            item.duration = o.optDouble("duration", 0.0).takeIf { !it.isNaN() } ?: 0.0
            item.width = o.optInt("width")
            item.height = o.optInt("height")
            item.title = o.optString("title")
            tab.media[url] = item
            host.onMediaFound(tab)
        }
    }

    @JavascriptInterface
    fun onPicked(pageHost: String, json: String) {
        runCatching {
            val arr = JSONArray(json)
            val list = (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }
            if (list.isNotEmpty()) host.onPicked(tab, pageHost.removePrefix("www."), list)
        }
    }

    @JavascriptInterface
    fun home(action: String, payload: String) {
        if (!UrlUtils.isHome(tab.currentUrl)) return
        host.onHomeAction(tab, action, payload)
    }
}
