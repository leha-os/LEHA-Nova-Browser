/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager

/** Typed access to user settings. Keys are shared with the preference screens. */
class Prefs(context: Context) {
    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    private fun b(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun s(key: String, def: String) = sp.getString(key, def) ?: def
    private fun i(key: String, def: Int) = s(key, def.toString()).toIntOrNull() ?: def

    // General
    val searchEngine get() = s(K.SEARCH_ENGINE, "google")
    val customSearch get() = s(K.CUSTOM_SEARCH, "")
    val homepage get() = s(K.HOMEPAGE, "")
    val restoreTabs get() = b(K.RESTORE_TABS, true)
    val maxTabs get() = i(K.MAX_TABS, 50)
    val language get() = s(K.LANGUAGE, "system")
    val openLinksInBackground get() = b(K.OPEN_BACKGROUND, false)

    // Appearance and layout
    val addressBarBottom get() = b(K.BAR_BOTTOM, true)
    val barHeight get() = s(K.BAR_HEIGHT, "normal")
    val darkMode get() = s(K.DARK_MODE, "system")
    val darkFrom get() = i(K.DARK_FROM, 19)
    val darkTo get() = i(K.DARK_TO, 6)
    val accent get() = s(K.ACCENT, "#106951")
    val homeWallpaper get() = s(K.HOME_WALLPAPER, "")
    val toolbarButtons: Set<String> get() = sp.getStringSet(K.TOOLBAR_BUTTONS, DEFAULT_BUTTONS) ?: DEFAULT_BUTTONS
    val pullToRefresh get() = b(K.PULL_REFRESH, true)
    val swipeTabs get() = b(K.SWIPE_TABS, true)
    val fullscreenScroll get() = b(K.HIDE_BAR_ON_SCROLL, false)

    // Web content
    val javascript get() = b(K.JAVASCRIPT, true)
    val popups get() = b(K.POPUPS, false)
    val thirdPartyCookies get() = b(K.THIRD_PARTY_COOKIES, true)
    var textZoom: Int
        get() = sp.getInt(K.TEXT_ZOOM, 100)
        set(v) = sp.edit { putInt(K.TEXT_ZOOM, v) }
    var dataSaver: Boolean
        get() = b(K.DATA_SAVER, false)
        set(v) = sp.edit { putBoolean(K.DATA_SAVER, v) }
    var uaMode: String
        get() = s(K.UA_MODE, "mobile")
        set(v) = sp.edit { putString(K.UA_MODE, v) }
    var customUa: String
        get() = s(K.CUSTOM_UA, "")
        set(v) = sp.edit { putString(K.CUSTOM_UA, v) }

    // Ad blocking
    var adblock: Boolean
        get() = b(K.ADBLOCK, true)
        set(v) = sp.edit { putBoolean(K.ADBLOCK, v) }
    val filterLists: Set<String> get() = sp.getStringSet(K.FILTER_LISTS, DEFAULT_FILTERS) ?: DEFAULT_FILTERS
    val ytAdSkip get() = b(K.YT_AD_SKIP, true)
    var blockedTotal: Long
        get() = sp.getLong(K.BLOCKED_TOTAL, 0)
        set(v) = sp.edit { putLong(K.BLOCKED_TOTAL, v) }
    var filtersUpdatedAt: Long
        get() = sp.getLong(K.FILTERS_UPDATED, 0)
        set(v) = sp.edit { putLong(K.FILTERS_UPDATED, v) }

    // Protection
    val httpsUpgrade get() = b(K.HTTPS_UPGRADE, true)
    val blockExternalApps get() = b(K.BLOCK_EXTERNAL, true)
    val blockApk get() = b(K.BLOCK_APK, true)
    val doh get() = s(K.DOH, "off")
    val clearOnExit get() = b(K.CLEAR_ON_EXIT, false)
    val pinEnabled get() = b(K.PIN_ENABLED, false)
    var pinHash: String
        get() = s(K.PIN_HASH, "")
        set(v) = sp.edit { putString(K.PIN_HASH, v) }
    val biometric get() = b(K.BIOMETRIC, true)

    // Media and downloads
    val backgroundPlay get() = b(K.BACKGROUND_PLAY, true)
    val autoPip get() = b(K.AUTO_PIP, true)
    val warnMobileData get() = b(K.WARN_MOBILE, true)
    val minVideoFilter get() = b(K.MIN_VIDEO_FILTER, true)

    // Memory
    val freezeMinutes get() = i(K.FREEZE_MINUTES, 3)

    // Split and proxy
    var isolatePanes: Boolean
        get() = b(K.ISOLATE_PANES, true)
        set(v) = sp.edit { putBoolean(K.ISOLATE_PANES, v) }

    // Assistant
    val aiApiKey get() = s(K.AI_KEY, "")
    val aiModel get() = s(K.AI_MODEL, "gemini-flash-latest")
    val aiEffort get() = s(K.AI_EFFORT, "medium")
    val aiLanguage get() = s(K.AI_LANGUAGE, "auto")

    // Home page UI state
    var shortcutsCollapsed: Boolean
        get() = b(K.HOME_SC_COLLAPSED, false)
        set(v) = sp.edit { putBoolean(K.HOME_SC_COLLAPSED, v) }
    var notesCollapsed: Boolean
        get() = b(K.HOME_NOTES_COLLAPSED, false)
        set(v) = sp.edit { putBoolean(K.HOME_NOTES_COLLAPSED, v) }

    object K {
        const val SEARCH_ENGINE = "search_engine"
        const val CUSTOM_SEARCH = "custom_search"
        const val HOMEPAGE = "homepage"
        const val RESTORE_TABS = "restore_tabs"
        const val MAX_TABS = "max_tabs"
        const val LANGUAGE = "language"
        const val OPEN_BACKGROUND = "open_background"
        const val BAR_BOTTOM = "bar_bottom"
        const val BAR_HEIGHT = "bar_height"
        const val DARK_MODE = "dark_mode"
        const val DARK_FROM = "dark_from"
        const val DARK_TO = "dark_to"
        const val ACCENT = "accent"
        const val HOME_WALLPAPER = "home_wallpaper"
        const val TOOLBAR_BUTTONS = "toolbar_buttons"
        const val PULL_REFRESH = "pull_refresh"
        const val SWIPE_TABS = "swipe_tabs"
        const val HIDE_BAR_ON_SCROLL = "hide_bar_on_scroll"
        const val JAVASCRIPT = "javascript"
        const val POPUPS = "popups"
        const val THIRD_PARTY_COOKIES = "third_party_cookies"
        const val TEXT_ZOOM = "text_zoom"
        const val DATA_SAVER = "data_saver"
        const val UA_MODE = "ua_mode"
        const val CUSTOM_UA = "custom_ua"
        const val ADBLOCK = "adblock"
        const val FILTER_LISTS = "filter_lists"
        const val YT_AD_SKIP = "yt_ad_skip"
        const val BLOCKED_TOTAL = "blocked_total"
        const val FILTERS_UPDATED = "filters_updated"
        const val HTTPS_UPGRADE = "https_upgrade"
        const val BLOCK_EXTERNAL = "block_external"
        const val BLOCK_APK = "block_apk"
        const val DOH = "doh"
        const val CLEAR_ON_EXIT = "clear_on_exit"
        const val PIN_ENABLED = "pin_enabled"
        const val PIN_HASH = "pin_hash"
        const val BIOMETRIC = "biometric"
        const val BACKGROUND_PLAY = "background_play"
        const val AUTO_PIP = "auto_pip"
        const val WARN_MOBILE = "warn_mobile"
        const val MIN_VIDEO_FILTER = "min_video_filter"
        const val FREEZE_MINUTES = "freeze_minutes"
        const val ISOLATE_PANES = "isolate_panes"
        const val AI_KEY = "gemini_key"
        const val AI_MODEL = "gemini_model"
        const val AI_EFFORT = "ai_effort"
        const val AI_LANGUAGE = "ai_language"
        const val HOME_SC_COLLAPSED = "home_sc_collapsed"
        const val HOME_NOTES_COLLAPSED = "home_notes_collapsed"

        /** Keys never written into a backup file. */
        val SECRET = setOf("account_locks",AI_KEY, "ai_key", PIN_HASH, PIN_ENABLED, BIOMETRIC)
    }

    companion object {
        val DEFAULT_BUTTONS = setOf("home", "reload", "newtab", "tabs", "menu")
        val ALL_BUTTONS = listOf("home", "back", "forward", "reload", "newtab", "tabs", "ai", "split", "shield", "menu")
        val DEFAULT_FILTERS = setOf("easylist", "easyprivacy", "abpvn")
    }
}
