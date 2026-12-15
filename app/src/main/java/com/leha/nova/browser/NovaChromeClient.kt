/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

class NovaChromeClient(private val tab: BrowserTab, private val host: TabHost) : WebChromeClient() {

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        tab.progress = newProgress
        host.onTabChanged(tab)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        tab.title = title.orEmpty()
        host.onTabChanged(tab)
    }

    override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
        tab.favicon = icon
        host.onTabChanged(tab)
    }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) = host.onShowCustomView(view, callback)

    override fun onHideCustomView() = host.onHideCustomView()

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean =
        host.onCreateWindow(tab, isUserGesture, resultMsg)

    override fun onCloseWindow(window: WebView) = host.onCloseWindow(tab)

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean = host.onShowFileChooser(filePathCallback, fileChooserParams)

    override fun onPermissionRequest(request: PermissionRequest) = host.onPermissionRequest(tab, request)

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
        host.onGeolocation(tab, origin, callback)

    override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
}
