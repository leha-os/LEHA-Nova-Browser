/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.adblock.AdBlocker
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.Scripts
import com.leha.nova.core.Fmt
import com.leha.nova.core.dp
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.core.twoLineItem
import com.leha.nova.proxy.NetEngine
import org.json.JSONObject

object AdblockSheets {

    fun showSite(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val host = tab.pageHost
        val blocker = a.app.adBlocker
        SheetKit.create(a, a.getString(R.string.adblock)) { content, dialog ->
            content.addView(TextView(a).apply {
                text = a.getString(R.string.adblock_stats, tab.blocked.size, a.blockedTotal, blocker.ruleCount)
                textSize = 14f
                setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                setPadding(4.dp, 0, 4.dp, 8.dp)
            })
            content.addView(MaterialSwitch(a).apply {
                text = a.getString(R.string.adblock_global)
                isChecked = a.prefs.adblock
                textSize = 16f
                setOnCheckedChangeListener { _, v -> a.prefs.adblock = v; tab.reload() }
            })
            if (host.isNotEmpty()) content.addView(MaterialSwitch(a).apply {
                text = a.getString(R.string.adblock_on_site, host)
                isChecked = a.store.site(host)?.adblockOff != true
                textSize = 16f
                setOnCheckedChangeListener { _, v -> a.store.editSite(host) { it.adblockOff = !v }; tab.reload() }
            })
            if (host.isNotEmpty()) content.addView(MaterialSwitch(a).apply {
                text = a.getString(R.string.keep_light_site)
                isChecked = a.store.site(host)?.keepLight == true
                textSize = 16f
                setOnCheckedChangeListener { _, v -> a.store.editSite(host) { it.keepLight = v }; tab.applySettings(); tab.reload() }
            })
            content.addView(SheetKit.buttonGrid(a, 2, listOf(
                a.getString(R.string.view_blocked) to { _ -> dialog.dismiss(); showBlocked(a, tab) },
                a.getString(R.string.block_element) to { _ -> dialog.dismiss(); startPicker(a) },
                a.getString(R.string.custom_rules) to { _ -> dialog.dismiss(); showRules(a) },
                a.getString(R.string.update_filters) to { _ -> updateFilters(a) },
            )))
            if (a.prefs.filtersUpdatedAt > 0) content.addView(TextView(a).apply {
                text = a.getString(R.string.filters_updated_at, Fmt.dateTime(a.prefs.filtersUpdatedAt))
                textSize = 12f
                setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                setPadding(4.dp, 6.dp, 4.dp, 0)
            })
        }
    }

    fun updateFilters(a: BrowserActivity) {
        a.toast(R.string.updating_filters)
        NovaApp.instance.background.execute {
            val n = a.app.adBlocker.updateLists(NetEngine.base)
            a.runOnUiThread { a.toast(a.getString(R.string.filters_updated, n, a.app.adBlocker.ruleCount)) }
        }
    }

    fun showBlocked(a: BrowserActivity, tab: BrowserTab) {
        val items = synchronized(tab.blocked) { tab.blocked.toList() }
        SheetKit.create(a, a.getString(R.string.blocked_on_page, items.size), fullHeight = true) { content, dialog ->
            if (items.isEmpty()) content.addView(TextView(a).apply { text = a.getString(R.string.empty); setPadding(4.dp, 12.dp, 4.dp, 12.dp) })
            content.addView(TextView(a).apply {
                text = a.getString(R.string.blocked_hint)
                textSize = 13f
                setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                setPadding(4.dp, 0, 4.dp, 8.dp)
            })
            items.groupBy { android.net.Uri.parse(it.url).host ?: "" }.forEach { (domain, list) ->
                content.addView(SheetKit.sectionLabel(a, "$domain (${list.size})"))
                list.take(30).forEach { b ->
                    val row = a.twoLineItem(b.url.substringAfter("://").take(140), b.rule, 4)
                    row.setOnClickListener {
                        SheetKit.confirm(a, a.getString(R.string.allow_url_q), b.url, a.getString(R.string.allow)) {
                            a.store.allowedUrls += b.url
                            a.store.saveAdRules()
                            dialog.dismiss()
                            tab.reload()
                        }
                    }
                    row.setOnLongClickListener {
                        SheetKit.confirm(a, a.getString(R.string.allow_domain_q), domain, a.getString(R.string.allow)) {
                            a.store.customNetworkRules += "@@||$domain^"
                            a.store.saveAdRules()
                            NovaApp.instance.background.execute { a.app.adBlocker.load() }
                            dialog.dismiss()
                            tab.reload()
                        }
                        true
                    }
                    content.addView(row)
                }
            }
        }
    }

    fun startPicker(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        if (tab.isHome) return
        val labels = JSONObject()
            .put("up", "Lên").put("down", "Xuống").put("try", a.getString(R.string.picker_try))
            .put("add", a.getString(R.string.picker_add)).put("undo", "Hoàn tác").put("done", a.getString(R.string.done))
        tab.evaluate("window.__novaPickerHint=${Scripts.jsString(a.getString(R.string.picker_hint))};window.__novaPickerLabels=$labels;" +
            Scripts.get(a, "picker.js"))
        a.toast(R.string.picker_hint, long = true)
    }

    fun onPicked(a: BrowserActivity, tab: BrowserTab, host: String, selectors: List<String>) {
        MaterialAlertDialogBuilder(a)
            .setTitle(a.getString(R.string.save_rules_q, selectors.size))
            .setMessage(selectors.joinToString("\n") { "$host##$it" })
            .setPositiveButton(R.string.save) { _, _ ->
                selectors.forEach { a.store.customCssRules += "$host##$it" }
                a.store.saveAdRules()
                NovaApp.instance.background.execute {
                    a.app.adBlocker.load()
                    a.runOnUiThread { tab.reload() }
                }
                a.toast(R.string.rules_saved)
            }
            .setNegativeButton(R.string.cancel) { _, _ -> tab.reload() }
            .show()
    }

    fun showRules(a: BrowserActivity, initialTab: Int = 0) {
        SheetKit.create(a, a.getString(R.string.custom_rules), fullHeight = true) { content, dialog ->
            val tabs = TabLayout(a)
            tabs.addTab(tabs.newTab().setText(R.string.rules_network))
            tabs.addTab(tabs.newTab().setText(R.string.rules_css))
            content.addView(tabs)
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)
            var which = initialTab
            fun data() = if (which == 0) a.store.customNetworkRules else a.store.customCssRules
            fun fill() {
                list.removeAllViews()
                val rules = data()
                if (rules.isEmpty()) list.addView(TextView(a).apply { text = a.getString(R.string.empty); setPadding(4.dp, 12.dp, 4.dp, 12.dp) })
                rules.forEachIndexed { i, r ->
                    val row = a.twoLineItem(r, null, 4)
                    row.setOnClickListener {
                        MaterialAlertDialogBuilder(a).setTitle(r).setItems(arrayOf(a.getString(R.string.edit), a.getString(R.string.delete))) { _, w ->
                            if (w == 0) SheetKit.inputDialog(a, a.getString(R.string.edit), listOf(Triple(a.getString(R.string.rule), r, false))) { v ->
                                if (v[0].isNotBlank()) { rules[i] = v[0].trim(); save(a); fill() }
                            } else { rules.removeAt(i); save(a); fill() }
                        }.show()
                    }
                    list.addView(row)
                }
            }
            tabs.getTabAt(which)?.select()
            tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(t: TabLayout.Tab) { which = t.position; fill() }
                override fun onTabUnselected(t: TabLayout.Tab) {}
                override fun onTabReselected(t: TabLayout.Tab) {}
            })
            fill()
            content.addView(SheetKit.buttonGrid(a, 3, listOf(
                (a.getString(R.string.add)) to { _ ->
                    val hint = a.getString(if (which == 0) R.string.rule_network_hint else R.string.rule_css_hint)
                    SheetKit.inputDialog(a, a.getString(R.string.add), listOf(Triple(hint, "", true))) { v ->
                        v[0].lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { data() += it }
                        save(a); fill()
                    }
                },
                a.getString(R.string.import_txt) to { _ ->
                    a.pickDocument(arrayOf("text/plain", "*/*")) { uri ->
                        runCatching {
                            val lines = a.contentResolver.openInputStream(uri)!!.bufferedReader().readLines()
                            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("!") }.forEach { l ->
                                if (l.contains("##") || (!l.contains("/") && !l.startsWith("||") && !l.startsWith("@@") && (l.startsWith(".") || l.startsWith("#") || l.startsWith("[")))) {
                                    a.store.customCssRules += l
                                } else a.store.customNetworkRules += l
                            }
                            save(a); fill()
                            a.toast(a.getString(R.string.imported_n, lines.size))
                        }
                    }
                },
                a.getString(R.string.export_txt) to { _ ->
                    a.createDocument("nova_rules.txt") { uri ->
                        runCatching {
                            a.contentResolver.openOutputStream(uri)!!.use { out ->
                                out.write(("! Nova LEHA custom rules\n" + (a.store.customNetworkRules + a.store.customCssRules.map { if (it.contains("##")) it else "##$it" }).joinToString("\n")).toByteArray())
                            }
                            a.toast(R.string.exported)
                        }
                    }
                },
            )))
            content.addView(SheetKit.sectionLabel(a, a.getString(R.string.filter_lists)))
            AdBlocker.SOURCES.forEach { src ->
                content.addView(MaterialSwitch(a).apply {
                    text = src.title
                    isChecked = src.id in a.prefs.filterLists
                    setOnCheckedChangeListener { _, v ->
                        val set = a.prefs.filterLists.toMutableSet()
                        if (v) set += src.id else set -= src.id
                        a.prefs.sp.edit().putStringSet("filter_lists", set).apply()
                    }
                })
            }
            content.addView(SheetKit.button(a, a.getString(R.string.update_filters), true) { updateFilters(a) }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
    }

    private fun save(a: BrowserActivity) {
        a.store.saveAdRules()
        NovaApp.instance.background.execute { a.app.adBlocker.load() }
    }
}
