/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import com.leha.nova.NovaApp
import com.leha.nova.ui.SplitLayout
import org.json.JSONArray
import org.json.JSONObject

data class PaneState(val space: Int, var tabId: Long = -1, var proxyId: Long = 0)
data class ClosedTab(val url: String, val title: String, val incognito: Boolean, val pane: Int, val index: Int)

/** Tabs, panes and their assignment. Pure state; the activity renders it. */
class Session(private val host: TabHost) {
    val tabs = ArrayList<BrowserTab>()
    val panes = (listOf(0,1,2,3) + NovaApp.instance.prefs.sp.getStringSet("profiles",emptySet()).orEmpty()
        .mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 4 until Int.MAX_VALUE } }.distinct().sorted())
        .map { id -> PaneState(id,proxyId=NovaApp.instance.prefs.sp.getString("account_proxy_$id",null)?.toLongOrNull() ?: 0L) }.toMutableList()
    fun addProfile(): Int {
        val id = panes.maxOf { it.space } + 1
        panes.add(PaneState(id))
        val sp = NovaApp.instance.prefs.sp
        sp.edit().putStringSet("profiles",sp.getStringSet("profiles",emptySet()).orEmpty()+id.toString()).apply()
        return panes.lastIndex
    }
    fun swapSlots(first: Int, second: Int) {
        java.util.Collections.swap(panes,first,second)
        tabs.forEach { it.paneIndex = when(it.paneIndex) { first -> second; second -> first; else -> it.paneIndex } }
    }
    var layout = SplitLayout.SINGLE
    var focused = 0
    var ratioX = 0.5f
    var ratioY = 0.5f
    val closed = ArrayDeque<ClosedTab>()
    private var nextId = 1L

    val paneCount get() = layout.panes

    fun tab(id: Long) = tabs.firstOrNull { it.id == id }
    fun tabInPane(i: Int): BrowserTab? = tab(panes[i].tabId)
    fun current(): BrowserTab? = tabInPane(focused)
    fun visibleTabs() = (0 until paneCount).mapNotNull { tabInPane(it) }
    fun isVisible(tab: BrowserTab) = (0 until paneCount).any { panes[it].tabId == tab.id }
    fun paneOf(tab: BrowserTab) = (0 until paneCount).firstOrNull { panes[it].tabId == tab.id }

    fun localTabs(pane: Int = focused) = tabs.filter { it.paneIndex == pane }
    val spacesSupported get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Move a whole workspace, including suspended tabs and network settings. */
    fun moveSpace(from: Int, to: Int) {
        if (from == to) return
        val previous = panes.toList()
        panes.add(to,panes.removeAt(from))
        fun moved(i: Int) = panes.indexOf(previous[i])
        tabs.forEach { it.paneIndex = moved(it.paneIndex) }
        focused = moved(focused)
    }

    fun profileFor(pane: Int, incognito: Boolean): String? {
        val space = panes[pane].space
        if (!spacesSupported && space < 4) return null
        return when {
            incognito -> if (space == 0) INCOGNITO_PROFILE else "${INCOGNITO_PROFILE}_${space + 1}"
            space >= 4 || NovaApp.instance.prefs.isolatePanes && space > 0 -> "nova_pane_${space + 1}"
            else -> null
        }
    }

    fun create(url: String, incognito: Boolean, pane: Int, insertAfter: BrowserTab? = null): BrowserTab {
        val tab = BrowserTab(nextId++, incognito, profileFor(pane, incognito), host)
        tab.space = panes[pane].space
        tab.paneIndex = pane
        tab.pendingUrl = url
        tab.url = url
        val idx = insertAfter?.let { tabs.indexOf(it) + 1 } ?: tabs.size
        tabs.add(idx.coerceIn(0, tabs.size), tab)
        return tab
    }

    fun show(tab: BrowserTab, pane: Int) {
        require(tab.space == panes[pane].space) { "Open a copy in the destination profile" }
        panes.indices.forEach { if (it != pane && panes[it].tabId == tab.id) panes[it].tabId = -1 }
        panes[pane].tabId = tab.id
        tab.paneIndex = pane
        tab.lastActive = System.currentTimeMillis()
    }

    fun remove(tab: BrowserTab): Int {
        val idx = tabs.indexOf(tab)
        if (!tab.incognito && tab.url.isNotEmpty()) {
            closed.addFirst(ClosedTab(tab.url, tab.title, false, tab.space, idx))
            while (closed.size > 25) closed.removeLast()
        }
        tabs.remove(tab)
        panes.forEach { if (it.tabId == tab.id) it.tabId = -1 }
        tab.destroy()
        return idx
    }

    fun deleteIncognitoProfile() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        for (p in panes) {
            val i = p.space+1
            val name = if (i == 1) INCOGNITO_PROFILE else "${INCOGNITO_PROFILE}_$i"
            if (tabs.none { it.profileName == name }) runCatching { ProfileStore.getInstance().deleteProfile(name) }
        }
    }

    fun toJson(): JSONObject {
        val arr = JSONArray()
        tabs.filter { !it.incognito }.forEach { t ->
            val u = t.url.ifEmpty { t.pendingUrl.orEmpty() }
            arr.put(JSONObject().put("id", t.id).put("url", u).put("title", t.title).put("pane", t.paneIndex)
                .put("profile", t.profileName ?: ""))
        }
        val p = JSONArray()
        panes.forEach { p.put(JSONObject().put("tab", it.tabId).put("proxy", it.proxyId).put("space", it.space)) }
        return JSONObject().put("tabs", arr).put("panes", p).put("layout", layout.name).put("focused", focused)
            .put("rx", ratioX.toDouble()).put("ry", ratioY.toDouble())
    }

    fun restore(o: JSONObject) {
        val arr = o.optJSONArray("tabs") ?: return
        val saved = o.optJSONArray("panes")
        val previous = List(saved?.length() ?: 0) { i -> saved?.optJSONObject(i)?.optInt("space",i) ?: i }
        val known = panes.associateBy { it.space }
        val order = (previous + known.keys).distinct().mapNotNull { known[it] }
        panes.clear()
        panes.addAll(order)
        val positions = panes.mapIndexed { i,p -> p.space to i }.toMap()
        fun location(i: Int): Int? = positions[previous.getOrNull(i) ?: if (i in 0..3) i else -1]
        val idMap = HashMap<Long, Long>()
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val pane = location(t.optInt("pane")) ?: continue
            val tab = BrowserTab(nextId++, false, profileFor(pane,false), host)
            tab.space = panes[pane].space
            tab.paneIndex = pane
            tab.pendingUrl = t.optString("url").takeIf {
                it.startsWith("https://") || it.startsWith("http://") || it.startsWith("view-source:https://") || it.startsWith("view-source:http://")
            } ?: com.leha.nova.core.UrlUtils.HOME_URL
            tab.url = tab.pendingUrl.orEmpty()
            tab.title = t.optString("title")
            tabs += tab
            idMap[t.optLong("id")] = tab.id
        }
        layout = SplitLayout.of(o.optString("layout"))
        focused = o.optInt("focused").coerceIn(0, layout.panes - 1)
        ratioX = o.optDouble("rx", 0.5).toFloat()
        ratioY = o.optDouble("ry", 0.5).toFloat()
        o.optJSONArray("panes")?.let { p ->
            for (slot in 0 until p.length()) {
                val i = location(slot) ?: continue
                val ps = p.getJSONObject(slot)
                panes[i].tabId = idMap[ps.optLong("tab")]?.takeIf { tab(it)?.paneIndex == i } ?: -1
                panes[i].proxyId = ps.optLong("proxy")
            }
        }
    }

    companion object {
        const val INCOGNITO_PROFILE = "nova_incognito"
    }
}
