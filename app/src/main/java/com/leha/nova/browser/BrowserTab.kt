/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.leha.nova.NovaApp
import com.leha.nova.core.UrlUtils
import com.leha.nova.data.ProxyProfile
import java.util.Collections

data class BlockedItem(val url: String, val rule: String, val time: Long = System.currentTimeMillis())

data class MediaItem(
    val url: String,
    val type: String,
    var duration: Double = 0.0,
    var width: Int = 0,
    var height: Int = 0,
    var size: Long = -1,
    var title: String = "",
    var probed: Boolean = false,
    var downloadedUri: String? = null,
)

/** Network route of a tab: the proxy of its pane and whether traffic must be fetched in-app. */
data class Route(val proxy: ProxyProfile?, val intercept: Boolean, val doh: String)

/**
 * One browser tab. The WebView is created lazily so restored and frozen tabs cost
 * almost nothing until they are shown.
 */
class BrowserTab(
    val id: Long,
    val incognito: Boolean,
    /** WebView profile used for session isolation (cookies, storage), or null for the default one. */
    val profileName: String?,
    private val host: TabHost,
) {
    var webView: WebView? = null
        private set
    var url: String = ""
    var title: String = ""
    var favicon: Bitmap? = null
    var progress: Int = 100
    var loading = false
    var scanWhenReady = false
    var paneIndex = 0
    var space = 0
    var profileError = false
        private set
    private val prefsForSpace get() = NovaApp.instance.prefs.sp
    private fun key(item: String) = "workspace_${space}_$item"
    var customDevice: String
        get() = prefsForSpace.getString(key("custom"),null) ?: NovaApp.instance.prefs.customUa
        set(value) { prefsForSpace.edit().putString(key("custom"),value).apply() }
    val device get() = prefsForSpace.getString(key("ua"),null)
    fun deviceFor(host: String) = prefsForSpace.getString(key("ua:$host"),null)
    fun chooseDevice(mode: String?, host: String? = null) {
        prefsForSpace.edit().apply {
            if (host.isNullOrBlank()) putString(key("ua"),mode) else putString(key("ua:$host"),mode)
        }.apply()
    }
    var savedZoom: Int
        get() = prefsForSpace.getInt(key("zoom:$pageHost"),NovaApp.instance.store.site(pageHost)?.zoom ?: 100)
        set(n) { prefsForSpace.edit().putInt(key("zoom:$pageHost"),n).apply() }
    var textSizePercent: Int
        get() = prefsForSpace.getInt(key("text"),NovaApp.instance.prefs.textZoom)
        set(n) { prefsForSpace.edit().putInt(key("text"),n).apply() }

    var lastActive = System.currentTimeMillis()
    var frozen = false
    var pendingUrl: String? = null
    var desktopOverride: String? = null
    var pageZoom = 100
        private set
    fun zoom(percent: Int, initial: Boolean = false) {
        val previous = pageZoom
        pageZoom = percent.coerceIn(50,250)
        val wv = webView ?: return
        if (initial && isDesktop) evaluate("""(function(){
          let m=document.querySelector('meta[name=viewport]');
          if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m)}
          m.content='width=1280,user-scalable=yes'
        })()""")
        if (wv.settings.javaScriptEnabled) {
            if (initial && pageZoom == 100) return
            evaluate("""(function(){let r=document.documentElement;
                if(!('_novaBase' in r)) r._novaBase=r.style.zoom;
                r.style.zoom=$pageZoom===100?r._novaBase:'$pageZoom%';
            })()""")
        } else if (pageZoom != 100 || !initial) wv.zoomBy(pageZoom.toFloat() / if (initial) 100 else previous)
    }

    var speed = 1f

    @Volatile var route = Route(null, false, "off")
    @Volatile var currentUrl: String = ""
    @Volatile var pageHost: String = ""
    @Volatile var userAgent: String = ""

    val blocked: MutableList<BlockedItem> = Collections.synchronizedList(ArrayList())
    val media: MutableMap<String, MediaItem> = Collections.synchronizedMap(LinkedHashMap())

    val isHome get() = UrlUtils.isHome(url) || (url.isEmpty() && webView == null && pendingUrl.isNullOrEmpty())
    val displayTitle get() = when {
        isHome -> host.homeTitle()
        title.isNotBlank() -> title
        else -> UrlUtils.shortDisplay(url.ifEmpty { pendingUrl })
    }

    val cookieManager: CookieManager
        get() {
            val pName = profileName
            return if (pName != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getOrCreateProfile(pName).cookieManager
            } else CookieManager.getInstance()
        }

    fun hasWebView() = webView != null

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureWebView(context: Context): WebView {
        webView?.let { return it }
        val wv = NovaWebView(context)
        val pName = profileName
        profileError = false
        if (pName != null) {
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(pName)
                WebViewCompat.setProfile(wv, pName)
                check(WebViewCompat.getProfile(wv).name == pName)
            }.onFailure {
                profileError = true
                wv.destroy()
                throw ProfileUnavailable()
            }
        }
        wv.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        wv.importantForAutofill = if (incognito) View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS else View.IMPORTANT_FOR_AUTOFILL_YES
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        wv.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        wv.webViewClient = NovaWebViewClient(this, host)
        wv.webChromeClient = NovaChromeClient(this, host)
        wv.addJavascriptInterface(PageBridge(this, host), "NovaBridge")
        wv.setDownloadListener { u, ua, cd, mime, len -> host.onDownload(this, u, ua, cd, mime, len) }
        wv.setOnLongClickListener { host.onLongPress(this, wv) }
        webView = wv
        applySettings()
        installDocumentStartScripts(wv)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, NovaApp.instance.prefs.thirdPartyCookies && !incognito)
        if (incognito) cookieManager.setAcceptCookie(true)
        pendingUrl?.let { pendingUrl = null; load(it) }
        return wv
    }

    fun applySettings() {
        val wv = webView ?: return
        val prefs = NovaApp.instance.prefs
        val s = wv.settings
        s.javaScriptEnabled = isHome || prefs.javascript
        s.domStorageEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportZoom(true)
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = prefs.popups
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.textZoom = textSizePercent
        s.blockNetworkImage = prefs.dataSaver
        s.loadsImagesAutomatically = !prefs.dataSaver
        s.cacheMode = if (incognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        s.setGeolocationEnabled(!incognito)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            val keepLight = NovaApp.instance.store.site(pageHost)?.keepLight == true
            if (android.os.Build.VERSION.SDK_INT >= 33) s.isAlgorithmicDarkeningAllowed = !keepLight && !isHome
            else WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, !keepLight && !isHome)
        }
        updateUserAgent()
    }

    /** Resolves the user agent for the current host and returns true if it changed. */
    fun updateUserAgent(forHost: String = pageHost): Boolean {
        val wv = webView ?: return false
        val localMode = desktopOverride ?: deviceFor(forHost) ?: device
        val ua = if (localMode == UserAgents.CUSTOM && customDevice.isNotBlank()) customDevice
            else UserAgents.resolve(wv.context, localMode, NovaApp.instance.store.site(forHost)?.ua)
        if (wv.settings.userAgentString != ua) {
            wv.settings.userAgentString = ua
            userAgent = ua
            return true
        }
        userAgent = ua
        return false
    }

    val isDesktop get() = userAgent.contains("Windows NT") || userAgent.contains("Macintosh")

    private fun installDocumentStartScripts(wv: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        val app = NovaApp.instance
        runCatching {
            if (app.prefs.backgroundPlay) WebViewCompat.addDocumentStartJavaScript(wv, Scripts.get(wv.context, "bgplay.js"), setOf("*"))
        }
    }

    fun load(target: String) {
        val wv = webView
        if (wv == null) {
            pendingUrl = target
            url = target
            return
        }
        val h = UrlUtils.host(target)
        wv.settings.javaScriptEnabled = UrlUtils.isHome(target) || NovaApp.instance.prefs.javascript
        pageHost = h
        updateUserAgent(h)
        currentUrl = target
        wv.loadUrl(target)
    }

    fun reload() = webView?.reload() ?: pendingUrl?.let { load(it) }

    fun evaluate(js: String, callback: ((String?) -> Unit)? = null) {
        webView?.evaluateJavascript(js) { callback?.invoke(it) } ?: callback?.invoke(null)
    }

    fun freeze() {
        if (frozen) return
        webView?.onPause()
        frozen = true
    }

    fun thaw() {
        if (!frozen) return
        webView?.onResume()
        frozen = false
    }

    fun attachPopup(msg: Message, context: Context) {
        val wv = ensureWebView(context)
        val transport = msg.obj as WebView.WebViewTransport
        transport.webView = wv
        msg.sendToTarget()
    }

    fun destroy() {
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.webChromeClient = null
            wv.loadUrl("about:blank")
            wv.destroy()
        }
        webView = null
    }
}

class ProfileUnavailable : IllegalStateException("WebView profile unavailable")
