/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.home

import com.leha.nova.BrowserActivity
import com.leha.nova.BuildConfig
import com.leha.nova.R
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.Scripts
import com.leha.nova.core.UrlUtils
import com.leha.nova.ui.*
import com.leha.nova.ai.AiSheet
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.leha.nova.data.Shortcut
import com.leha.nova.data.toJsonArray
import com.leha.nova.ui.SheetKit
import org.json.JSONArray
import org.json.JSONObject

/** Serves data to the local home page and applies its actions. */
class HomeController(private val activity: BrowserActivity) {
    private val store get() = activity.store
    private val prefs get() = activity.prefs

    private var folders: Set<String>
        get() = prefs.sp.getStringSet("home_folders", emptySet()).orEmpty() + store.shortcuts.map { it.folder }.filter { it.isNotBlank() }
        set(value) { prefs.sp.edit().putStringSet("home_folders",value).apply() }

    private fun data(): JSONObject {
        val strings = JSONObject()
            .put("subtitle", activity.getString(R.string.home_subtitle, activity.app.adBlocker.ruleCount.let { if (it > 0) formatCount(activity.blockedTotal) else "0" }))
            .put("shortcuts", activity.getString(R.string.home_shortcuts))
            .put("notes", activity.getString(R.string.home_notes))
            .put("pairs", activity.getString(R.string.home_pairs))
            .put("addShortcut", activity.getString(R.string.add_shortcut))
            .put("addNote", activity.getString(R.string.add_note))
            .put("arrange", activity.getString(R.string.arrange))
            .put("done", activity.getString(R.string.done))
            .put("edit", activity.getString(R.string.edit))
            .put("delete", activity.getString(R.string.delete))
            .put("search", activity.getString(R.string.address_hint))
            .put("by", "by Le Ha")
        return JSONObject()
            .put("version", BuildConfig.VERSION_NAME)
            .put("strings", strings)
            .put("shortcuts", store.shortcuts.sortedBy { it.order }.toJsonArray())
            .put("notes", JSONArray().apply {
                store.notes.sortedByDescending { it.time }.take(6).forEach {
                    put(JSONObject().put("id",it.id).put("time",it.time).put("text",listOf(it.title,it.text).filter { s -> s.isNotBlank() }.joinToString("\n").take(160).ifBlank { "Tệp đính kèm" }))
                }
            })
            .put("folders", JSONArray(folders.sorted()))
            .put("signature",prefs.sp.getString("signature","by Le Ha"))
            .put("pairs", store.pairs.toJsonArray())
            .put("collapsedShortcuts", prefs.shortcutsCollapsed)
            .put("collapsedNotes", prefs.notesCollapsed)
            .put("accent", prefs.accent)
            .put("wallpaper", prefs.homeWallpaper)
            .put("dark", (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES)
    }

    private fun formatCount(n: Long) = when {
        n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000f)
        n >= 10_000 -> String.format(java.util.Locale.US, "%.1fK", n / 1000f)
        else -> n.toString()
    }

    fun render(tab: BrowserTab) {
        if (!tab.isHome || tab.webView == null) return
        activity.lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) {
                activity.app.library.pages().counts()
            }
            if (tab.webView?.url != UrlUtils.HOME_URL) return@launch
            val payload = data().put("collections",JSONArray().apply {
                entries.forEach { put(JSONObject().put("folder",it.folder).put("count",it.total)) }
            })
            tab.evaluate("if(location.href===${Scripts.jsString(UrlUtils.HOME_URL)} && window.nova) nova.render(${Scripts.jsString(payload.toString())})")
        }
    }

    fun renderAll() = activity.session.tabs.filter { it.isHome && it.hasWebView() }.forEach { render(it) }

    fun handle(tab: BrowserTab, action: String, payload: String) {
        val a = activity
        when (action) {
            "ready" -> render(tab)
            "open" -> payload.toHttpUrlOrNull()?.let { a.load(it.toString(), tab) }
            "panel" -> a.side.toggle()
            "split" -> SplitSheet.show(a)
            "gemini" -> AiSheet.show(a)
            "collections" -> CollectionsSheet.show(a)
            "collection" -> CollectionsSheet.show(a,payload)
            "notes" -> Notes.show(a)
            "signature" -> SheetKit.inputDialog(a,"Chữ ký trang chủ",listOf(Triple("Chữ ký",prefs.sp.getString("signature","by Le Ha").orEmpty(),false))) {
                prefs.sp.edit().putString("signature",it[0]).apply()
                renderAll()
            }
            "addFolder" -> SheetKit.inputDialog(a,"Thư mục mới",listOf(Triple("Tên thư mục","",false))) {
                val name = it[0].trim()
                if (name.isNotBlank()) { folders = folders + name; renderAll() }
            }
            "deleteFolder" -> SheetKit.confirm(a,"Xóa thư mục $payload?","Các lối tắt sẽ chuyển về trang chính.","Xóa") {
                store.shortcuts.filter { it.folder == payload }.forEach { it.folder = "" }
                folders = folders - payload
                store.saveShortcuts()
                renderAll()
            }
            "openNew" -> a.newTab(payload)
            "openBeside" -> a.openBeside(payload)
            "search" -> a.load(UrlUtils.resolveInput(payload, prefs.searchEngine, prefs.customSearch, prefs.httpsUpgrade), tab)
            "openPair" -> payload.toLongOrNull()?.let { a.openPair(it) }
            "deletePair" -> payload.toLongOrNull()?.let { id ->
                store.pairs.removeAll { it.id == id }; store.savePairs(); renderAll()
            }
            "addShortcut" -> editShortcut(null,payload)
            "editShortcut" -> store.shortcuts.firstOrNull { it.id == payload.toLongOrNull() }?.let { editShortcut(it) }
            "deleteShortcut" -> payload.toLongOrNull()?.let { id ->
                store.shortcuts.removeAll { it.id == id }; store.saveShortcuts(); renderAll()
            }
            "reorder" -> runCatching {
                val arr = JSONArray(payload)
                for (i in 0 until arr.length()) store.shortcuts.firstOrNull { it.id == arr.getLong(i) }?.order = i
                store.saveShortcuts()
            }
            "addNote" -> Notes.edit(a)
            "editNote" -> store.notes.firstOrNull { it.id == payload.toLongOrNull() }?.let { Notes.edit(a,it) }
            "deleteNote" -> payload.toLongOrNull()?.let { id ->
                store.notes.firstOrNull { it.id == id }?.let { Notes.delete(a,it) }
            }
            "collapse" -> runCatching {
                val o = JSONObject(payload)
                if (o.optString("section") == "shortcuts") prefs.shortcutsCollapsed = o.optBoolean("value")
                else prefs.notesCollapsed = o.optBoolean("value")
            }
        }
    }

    fun pin(tab: BrowserTab) = editShortcut(null,"",tab)
    private fun editShortcut(existing: Shortcut?, folder: String = "", tab: BrowserTab? = null) {
        val a = activity
        val defTitle = existing?.title ?: tab?.displayTitle.orEmpty()
        val defUrl = existing?.url ?: tab?.url.orEmpty()
        SheetKit.inputDialog(
            a, a.getString(if (existing == null) R.string.add_shortcut else R.string.edit_shortcut),
            listOf(Triple(a.getString(R.string.title), defTitle, false), Triple(a.getString(R.string.url), defUrl, false), Triple("Thư mục",existing?.folder ?: folder,false)),
        ) { v ->
            val url = UrlUtils.resolveInput(v[1], prefs.searchEngine, prefs.customSearch, prefs.httpsUpgrade)
            if (v[1].isBlank() || url.toHttpUrlOrNull() == null) return@inputDialog
            val title = v[0].ifBlank { UrlUtils.host(url) }
            if (existing != null) {
                existing.title = title; existing.url = url; existing.folder = v[2].trim()
            } else {
                store.shortcuts += Shortcut(store.newId(), title, url, (store.shortcuts.maxOfOrNull { it.order } ?: -1) + 1, v[2].trim())
            }
            store.saveShortcuts()
            renderAll()
        }
    }

}
