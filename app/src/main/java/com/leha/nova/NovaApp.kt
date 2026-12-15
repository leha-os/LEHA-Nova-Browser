/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.webkit.WebView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.leha.nova.adblock.AdBlocker
import com.leha.nova.data.Prefs
import com.leha.nova.data.Store
import java.util.Calendar
import java.util.concurrent.Executors

class NovaApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var store: Store
        private set
    lateinit var adBlocker: AdBlocker
        private set

    var restoredTabs: org.json.JSONObject? = null
    val library by lazy { androidx.room.Room.databaseBuilder(this, com.leha.nova.data.Library::class.java, "library.db").build() }
    val background = Executors.newFixedThreadPool(3)

    override fun onCreate() {
        super.onCreate()
        instance = this
        WebView.enableSlowWholeDocumentDraw()
        prefs = Prefs(this)
        store = Store(this)
        adBlocker = AdBlocker(this, prefs, store)
        background.execute { adBlocker.load() }
        applyNightMode()
        applyLanguage()
        createChannels()
    }

    fun applyNightMode() {
        val mode = when (prefs.darkMode) {
            "on" -> AppCompatDelegate.MODE_NIGHT_YES
            "off" -> AppCompatDelegate.MODE_NIGHT_NO
            "schedule" -> if (inDarkWindow()) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun inDarkWindow(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val from = prefs.darkFrom
        val to = prefs.darkTo
        return if (from <= to) h in from until to else h >= from || h < to
    }

    fun applyLanguage() {
        val tags = when (prefs.language) {
            "vi" -> "vi"
            "en" -> "en"
            else -> ""
        }
        val target = if (tags.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tags)
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != target.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(target)
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_DOWNLOADS, getString(R.string.channel_downloads), NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_MEDIA, getString(R.string.channel_media), NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val CH_DOWNLOADS = "downloads"
        const val CH_MEDIA = "media"
        lateinit var instance: NovaApp
            private set
    }
}
