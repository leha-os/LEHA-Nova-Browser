/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.content.Context
import android.webkit.WebSettings
import com.leha.nova.NovaApp

object UserAgents {
    const val MOBILE = "mobile"
    const val IPAD = "ipad"
    const val DESKTOP = "desktop"
    const val FOLD = "fold"
    const val CUSTOM = "custom"

    val MODES = listOf(MOBILE, IPAD, DESKTOP, FOLD, "iPhone", "Pixel 9", "Galaxy S24", CUSTOM)

    private const val UA_IPAD =
        "Mozilla/5.0 (iPad; CPU OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
    private const val UA_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Volatile private var defaultUa: String? = null

    fun default(context: Context): String =
        defaultUa ?: WebSettings.getDefaultUserAgent(context).also { defaultUa = it }

    private fun fold(context: Context) = default(context).replace(" Mobile", "").replace("; wv", "")

    fun forMode(context: Context, mode: String): String {
        val prefs = NovaApp.instance.prefs
        return when (mode) {
            "iPhone" -> UA_IPAD.replace("iPad; CPU OS", "iPhone; CPU iPhone OS")
            "Pixel 9", "Galaxy S24" -> "Mozilla/5.0 (Linux; Android 15; ${if (mode == "Pixel 9") mode else "SM-S921B"}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            IPAD -> UA_IPAD
            DESKTOP -> UA_DESKTOP
            FOLD -> fold(context)
            CUSTOM -> prefs.customUa.ifBlank { default(context) }
            else -> default(context).replace("; wv", "")
        }
    }

    /** Priority: per-tab override, then per-site mode, then the global mode. */
    fun resolve(context: Context, tabOverride: String?, siteMode: String?): String {
        val mode = tabOverride ?: siteMode?.takeIf { it.isNotEmpty() } ?: NovaApp.instance.prefs.uaMode
        return forMode(context, mode)
    }
}
