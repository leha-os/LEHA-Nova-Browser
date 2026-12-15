/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.content.Context
import android.webkit.WebView

class NovaWebView(context: Context) : WebView(context) {
    var onScrollChangedListener: ((dy: Int) -> Unit)? = null

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        onScrollChangedListener?.invoke(t - oldt)
    }
}
