/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

enum class OpenMode { CURRENT, NEW_TAB, BACKGROUND, BESIDE, INCOGNITO }

/** Callbacks from tabs to the browser UI. All calls arrive on the main thread unless noted. */
interface TabHost {
    fun homeTitle(): String
    fun onTabChanged(tab: BrowserTab)
    fun onPageStarted(tab: BrowserTab)
    fun onPageFinished(tab: BrowserTab)
    fun open(url: String, mode: OpenMode, from: BrowserTab?)
    fun onCreateWindow(tab: BrowserTab, userGesture: Boolean, resultMsg: Message): Boolean
    fun onCloseWindow(tab: BrowserTab)
    fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onHideCustomView()
    fun onShowFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean
    fun onDownload(tab: BrowserTab, url: String, userAgent: String, contentDisposition: String?, mime: String?, length: Long)
    fun onLongPress(tab: BrowserTab, view: WebView): Boolean
    fun onExternalScheme(tab: BrowserTab, uri: Uri, userGesture: Boolean)
    fun onHttpAuth(tab: BrowserTab, handler: HttpAuthHandler, host: String, realm: String?)
    fun onSslError(tab: BrowserTab, handler: SslErrorHandler, error: SslError)
    fun onPermissionRequest(tab: BrowserTab, request: PermissionRequest)
    fun onGeolocation(tab: BrowserTab, origin: String, callback: GeolocationPermissions.Callback)
    fun onRendererGone(tab: BrowserTab)

    /** Called from a WebView IO thread. */
    fun onBlocked(tab: BrowserTab)
    /** Called from a WebView IO or bridge thread. */
    fun onMediaFound(tab: BrowserTab)
    /** Called from the JavaScript bridge thread. */
    fun onPicked(tab: BrowserTab, host: String, selectors: List<String>)
    /** Called from the JavaScript bridge thread, only for the home page. */
    fun onHomeAction(tab: BrowserTab, action: String, payload: String)
}
