/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.data

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Local-first JSON store. All collections live in memory and are written to
 * disk atomically on a background thread with a short debounce.
 */
class Store(private val context: Context) {
    private val dir = File(context.filesDir, "store").apply { mkdirs() }
    private val io = HandlerThread("store-io").apply { start() }
    private val ioHandler = Handler(io.looper)
    private val idGen = AtomicLong(System.currentTimeMillis())

    val bookmarks: MutableList<Bookmark> = load("bookmarks") { Bookmark.from(it) }
    val history: MutableList<HistoryEntry> = load("history") { HistoryEntry.from(it) }
    var activeSpace = 0
    val localHistory get() = history.filter { it.space == activeSpace }
    val localBookmarks get() = bookmarks.filter { it.space == activeSpace }
    val shortcuts: MutableList<Shortcut> = load("shortcuts") { Shortcut.from(it) }
    val pairs: MutableList<TabPair> = load("pairs") { TabPair.from(it) }
    val notes: MutableList<Note> = load("notes") { Note.from(it) }
    val proxies: MutableList<ProxyProfile> = load("proxies") { ProxyProfile.from(it) }
    val downloads: MutableList<DownloadEntry> = load("downloads") { DownloadEntry.from(it) }
    private val sites: MutableMap<String, SiteSettings> =
        load("sites") { SiteSettings.from(it) }.associateBy { it.host }.toMutableMap()

    /** Custom ad-block data: network rules, cosmetic selectors, allow-listed URLs. */
    val customNetworkRules: MutableList<String> = loadStrings("ab_network")
    val customCssRules: MutableList<String> = loadStrings("ab_css")
    val allowedUrls: MutableList<String> = loadStrings("ab_allowed")

    init {
        if (shortcuts.isEmpty() && !File(dir, "shortcuts.json").exists()) {
            listOf(
                "Google" to "https://www.google.com",
                "YouTube" to "https://m.youtube.com",
                "Facebook" to "https://m.facebook.com",
                "X" to "https://x.com",
                "TikTok" to "https://www.tiktok.com",
                "Wikipedia" to "https://vi.wikipedia.org",
            ).forEachIndexed { i, (t, u) -> shortcuts += Shortcut(newId(), t, u, i) }
            saveShortcuts()
        }
    }

    fun newId(): Long = idGen.incrementAndGet()

    // ---- Sites --------------------------------------------------------------------------------
    fun site(host: String): SiteSettings? = sites[host]

    fun editSite(host: String, block: (SiteSettings) -> Unit) {
        if (host.isEmpty()) return
        val s = sites[host] ?: SiteSettings(host)
        block(s)
        if (s.isDefault) sites.remove(host) else sites[host] = s
        save("sites", sites.values.toList())
    }

    fun allSites(): List<SiteSettings> = sites.values.toList()

    // ---- History ------------------------------------------------------------------------------
    fun addHistory(url: String, title: String, space: Int = activeSpace) {
        if (url.startsWith("file:") || url.startsWith("about:") || url.startsWith("data:")) return
        val now = System.currentTimeMillis()
        val existing = history.indexOfFirst { it.url == url && it.space == space }
        if (existing >= 0) history.removeAt(existing)
        history.add(0, HistoryEntry(url, title, now,space))
        if (history.count { it.space == space } > MAX_HISTORY) history.removeAt(history.indexOfLast { it.space == space })
        saveDebounced("history") { history.toList() }
    }

    fun updateHistoryTitle(url: String, title: String) {
        localHistory.firstOrNull { it.url == url }?.let {
            if (it.title != title) {
                it.title = title
                saveDebounced("history") { history.toList() }
            }
        }
    }

    fun removeHistory(entry: HistoryEntry) {
        history.remove(entry)
        save("history", history)
    }

    fun clearHistory() {
        history.removeAll { it.space == activeSpace }
        save("history", history)
    }

    // ---- Bookmarks ----------------------------------------------------------------------------
    fun isBookmarked(url: String) = localBookmarks.any { !it.isFolder && it.url == url }

    fun addBookmark(title: String, url: String, parent: Long = 0): Bookmark {
        val order = (localBookmarks.filter { it.parentId == parent }.maxOfOrNull { it.order } ?: -1) + 1
        val b = Bookmark(newId(), title.ifBlank { url }, url, parent, false, order, space=activeSpace)
        bookmarks += b
        saveBookmarks()
        return b
    }

    fun addFolder(title: String, parent: Long = 0): Bookmark {
        val order = (localBookmarks.filter { it.parentId == parent }.maxOfOrNull { it.order } ?: -1) + 1
        val b = Bookmark(newId(), title, "", parent, true, order, space=activeSpace)
        bookmarks += b
        saveBookmarks()
        return b
    }

    fun removeBookmark(b: Bookmark) {
        val ids = HashSet<Long>().apply { add(b.id) }
        var changed = true
        while (changed) {
            changed = false
            bookmarks.forEach { if (it.parentId in ids && ids.add(it.id)) changed = true }
        }
        bookmarks.removeAll { it.id in ids }
        saveBookmarks()
    }

    fun children(parent: Long) = localBookmarks.filter { it.parentId == parent }
        .sortedWith(compareByDescending<Bookmark> { it.isFolder }.thenBy { it.order })

    fun saveBookmarks() = save("bookmarks", bookmarks)
    fun saveShortcuts() = save("shortcuts", shortcuts)
    fun savePairs() = save("pairs", pairs)
    fun saveNotes() = save("notes", notes)
    fun saveProxies() = save("proxies", proxies)
    fun saveDownloads() = save("downloads", downloads)
    fun saveAdRules() {
        saveStrings("ab_network", customNetworkRules)
        saveStrings("ab_css", customCssRules)
        saveStrings("ab_allowed", allowedUrls)
    }

    // ---- Session ------------------------------------------------------------------------------
    private var recentSession: JSONObject? = null
    fun saveSession(json: JSONObject) {
        recentSession = json
        writeAsync("session", json.toString())
    }
    fun loadSession(): JSONObject? = recentSession ?: readFile("session")?.let { runCatching { JSONObject(it) }.getOrNull() }

    // ---- Backup -------------------------------------------------------------------------------
    fun exportAll(prefs: Prefs): JSONObject {
        val settings = JSONObject()
        prefs.sp.all.forEach { (k, v) ->
            if (k in Prefs.K.SECRET) return@forEach
            when (v) {
                is Set<*> -> settings.put(k, JSONArray(v.toList()))
                else -> settings.put(k, v)
            }
        }
        return JSONObject()
            .put("app", "NovaLEHA")
            .put("format", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("bookmarks", bookmarks.toJsonArray())
            .put("history", history.toJsonArray())
            .put("downloads", downloads.toJsonArray())
            .put("session", if (prefs.restoreTabs) loadSession() else null)
            .put("shortcuts", shortcuts.toJsonArray())
            .put("pairs", pairs.toJsonArray())
            .put("notes", notes.toJsonArray())
            .put("proxies", proxies.toJsonArray())
            .put("sites", sites.values.toList().toJsonArray())
            .put("abNetwork", JSONArray(customNetworkRules))
            .put("abCss", JSONArray(customCssRules))
            .put("abAllowed", JSONArray(allowedUrls))
            .put("settings", settings)
    }

    fun importAll(root: JSONObject, prefs: Prefs) {
        require(root.optString("app") == "NovaLEHA") { "Invalid backup file" }
        fun <T> replace(target: MutableList<T>, key: String, parse: (JSONObject) -> T) {
            root.optJSONArray(key)?.let { arr -> target.clear(); target.addAll(arr.mapObjects(parse)) }
        }
        replace(bookmarks, "bookmarks") { Bookmark.from(it) }
        ioHandler.removeCallbacksAndMessages("history")
        if (root.optInt("format") == 2) {
            saveSession(root.optJSONObject("session") ?: JSONObject())
            replace(downloads,"downloads") { DownloadEntry.from(it) }
            saveDownloads()
        }
        replace(history, "history") { HistoryEntry.from(it) }
        replace(shortcuts, "shortcuts") { Shortcut.from(it) }
        replace(pairs, "pairs") { TabPair.from(it) }
        replace(notes, "notes") { Note.from(it) }
        replace(proxies, "proxies") { ProxyProfile.from(it) }
        root.optJSONArray("sites")?.let { arr ->
            sites.clear(); arr.mapObjects { SiteSettings.from(it) }.forEach { sites[it.host] = it }
        }
        fun strings(key: String, target: MutableList<String>) = root.optJSONArray(key)?.let { a ->
            target.clear(); for (i in 0 until a.length()) target += a.optString(i)
        }
        strings("abNetwork", customNetworkRules)
        strings("abCss", customCssRules)
        strings("abAllowed", allowedUrls)
        root.optJSONObject("settings")?.let { s ->
            val ed = prefs.sp.edit()
            if (root.optInt("format") == 2) prefs.sp.all.keys.filterNot { it in Prefs.K.SECRET }.forEach { ed.remove(it) }
            s.keys().forEach { k ->
                if (k in Prefs.K.SECRET) return@forEach
                when (val v = s.get(k)) {
                    is Boolean -> ed.putBoolean(k, v)
                    is Int -> when (k) {
                        Prefs.K.TEXT_ZOOM -> ed.putInt(k, v.coerceIn(50,200))
                        Prefs.K.BLOCKED_TOTAL, Prefs.K.FILTERS_UPDATED -> ed.putLong(k,v.toLong())
                        else -> if (k == "menu_layout" || k.startsWith("workspace_")) ed.putInt(k,v) else ed.putString(k,v.toString())
                    }
                    is Long -> ed.putLong(k, v)
                    is JSONArray -> ed.putStringSet(k, (0 until v.length()).map { v.optString(it) }.toSet())
                    else -> ed.putString(k, v.toString())
                }
            }
            ed.apply()
        }
        saveBookmarks(); save("history", history); saveShortcuts(); savePairs(); saveNotes(); saveProxies()
        save("sites", sites.values.toList()); saveAdRules()
    }

    fun wipeBrowsingData() {
        history.clear(); save("history", history)
    }

    // ---- File IO ------------------------------------------------------------------------------
    private fun <T> load(name: String, parse: (JSONObject) -> T): MutableList<T> {
        val text = readFile(name) ?: return mutableListOf()
        return runCatching { JSONArray(text).mapObjects(parse) }.getOrElse { mutableListOf() }
    }

    private fun loadStrings(name: String): MutableList<String> {
        val text = readFile(name) ?: return mutableListOf()
        return runCatching {
            val a = JSONArray(text); MutableList(a.length()) { a.optString(it) }
        }.getOrElse { mutableListOf() }
    }

    private fun saveStrings(name: String, list: List<String>) = writeAsync(name, JSONArray(list).toString())

    private fun <T : JsonModel> save(name: String, list: List<T>) = writeAsync(name, list.toJsonArray().toString())

    private fun <T : JsonModel> saveDebounced(name: String, snapshot: () -> List<T>) {
        ioHandler.removeCallbacksAndMessages(name)
        val data = snapshot()
        ioHandler.postAtTime({ writeNow(name, data.toJsonArray().toString()) }, name, android.os.SystemClock.uptimeMillis() + 800)
    }

    private fun readFile(name: String): String? {
        val f = File(dir, "$name.json")
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    private fun writeAsync(name: String, text: String) {
        ioHandler.removeCallbacksAndMessages(name)
        ioHandler.post { writeNow(name, text) }
    }

    private fun writeNow(name: String, text: String) {
        val tmp = File(dir, "$name.json.tmp")
        runCatching {
            tmp.writeText(text)
            tmp.renameTo(File(dir, "$name.json"))
        }
    }

    companion object {
        const val MAX_HISTORY = 5000
    }
}
