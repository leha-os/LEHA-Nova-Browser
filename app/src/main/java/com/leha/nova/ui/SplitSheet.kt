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
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.core.twoLineItem
import com.leha.nova.data.ProxyProfile
import com.leha.nova.proxy.NetEngine

/** Split-screen layouts, per-pane proxies and the proxy manager. */
object SplitSheet {

    fun show(a: BrowserActivity) {
        SheetKit.create(a, a.getString(R.string.split_screen)) { content, dialog ->
            val cur = a.session.layout
            val layouts = listOf(SplitLayout.SINGLE, SplitLayout.DUAL_H, SplitLayout.DUAL_V, SplitLayout.TRIPLE, SplitLayout.QUAD)
            val grid = a.row()
            layouts.forEachIndexed { i,layout ->
                val title = listOf("Một","Trên dưới","Hai bên","Ba ô","Bốn ô")[i]
                val selected = layout == cur
                val cell = LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER
                    setPadding(0,9.dp,0,8.dp)
                    contentDescription = title
                    action(if (selected) a.ink(R.color.nova_primary_soft) else 0) {
                        a.setSplit(layout)
                        dialog.dismiss()
                    }
                }
                cell.addView(object : android.view.View(a) {
                    override fun onDraw(c: android.graphics.Canvas) {
                        val p = android.graphics.Paint(1)
                        fun part(n: Int,x: Int,y: Int,w: Int,h: Int) {
                            p.color = a.spaceTint(a.session.panes[n].space)
                            p.alpha = if (selected) 255 else 165
                            c.drawRoundRect(x.dp.toFloat(),y.dp.toFloat(),(x+w).dp.toFloat(),(y+h).dp.toFloat(),3.dp.toFloat(),3.dp.toFloat(),p)
                        }
                        when (layout) {
                            SplitLayout.SINGLE -> part(0,0,0,34,38)
                            SplitLayout.DUAL_H -> { part(0,0,0,34,18); part(1,0,20,34,18) }
                            SplitLayout.DUAL_V -> { part(0,0,0,16,38); part(1,18,0,16,38) }
                            SplitLayout.TRIPLE -> { part(0,0,0,16,38); part(1,18,0,16,18); part(2,18,20,16,18) }
                            SplitLayout.QUAD -> repeat(4) { part(it,it%2*18,it/2*20,16,18) }
                        }
                    }
                },LinearLayout.LayoutParams(34.dp,38.dp))
                cell.addView(a.label(title,11f,medium=selected).apply { setPadding(0,6.dp,0,0) })
                grid.addView(cell,fill())
            }
            content.addView(grid)
            fun ratio(horizontal: Boolean) {
                val start = if (horizontal) a.session.ratioX else a.session.ratioY
                val name = if (horizontal) "Trái/Phải" else "Trên/Dưới"
                fun caption(v: Int) = "$name    $v%/${100-v}%"
                val label = SheetKit.sectionLabel(a, caption((start * 100).toInt()))
                content.addView(label)
                val slider = com.google.android.material.slider.Slider(a).apply {
                    valueFrom = 15f; valueTo = 85f; stepSize = 1f
                    value = (start * 100).toInt().coerceIn(15,85).toFloat()
                    addOnChangeListener { _, v, _ ->
                        label.text = caption(v.toInt())
                        if (horizontal) a.session.ratioX = v/100 else a.session.ratioY = v/100
                        a.split.setRatios(a.session.ratioX, a.session.ratioY)
                    }
                }
                content.addView(slider)
                content.addView(SheetKit.buttonGrid(a,3,listOf(33,50,67).map { n ->
                    "$n/${100-n}" to { _: android.view.View -> slider.value = n.toFloat() }
                }))
            }
            if (cur == SplitLayout.DUAL_V || cur.panes >= 3) ratio(true)
            if (cur == SplitLayout.DUAL_H || cur.panes >= 3) ratio(false)

            val iso = MaterialSwitch(a).apply {
                text = a.getString(R.string.isolate_sessions)
                isEnabled = a.session.spacesSupported
                if (!isEnabled) text = "WebView dùng chung cookie"
                isChecked = isEnabled && a.prefs.isolatePanes
                setOnCheckedChangeListener { _, v ->
                    a.prefs.isolatePanes = v
                    a.toast(R.string.isolate_applies_new)
                }
            }
            content.addView(iso)

            content.addView(SheetKit.sectionLabel(a, a.getString(R.string.proxy_per_pane)))
            for (i in 0 until a.session.paneCount) {
                val p = a.proxyById(a.session.panes[i].proxyId)
                val row = SheetKit.row(a)
                row.addView(TextView(a).apply {
                    text = a.getString(R.string.pane_n, a.session.panes[i].space + 1)
                    textSize = 15f
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f))
                row.addView(SheetKit.button(a, p?.name ?: a.getString(R.string.proxy_direct)) {
                    dialog.dismiss(); showProxyPicker(a, i)
                }, SheetKit.lp(2f))
                content.addView(row)
            }
            val bottom = SheetKit.row(a)
            bottom.addView(SheetKit.button(a, a.getString(R.string.save_pair)) { a.saveTabPair(); dialog.dismiss() }, SheetKit.lp())
            bottom.addView(SheetKit.button(a, a.getString(R.string.manage_proxies)) { dialog.dismiss(); showManager(a) }, SheetKit.lp())
            content.addView(bottom)
        }
    }

    fun showProxyPicker(a: BrowserActivity, pane: Int) {
        val proxies = a.store.proxies
        val labels = listOf(a.getString(R.string.proxy_direct)) + proxies.map { it.label } +
            listOf(a.getString(R.string.add_proxy), a.getString(R.string.manage_proxies))
        val current = a.session.panes[pane].proxyId
        val checked = if (current == 0L) 0 else proxies.indexOfFirst { it.id == current } + 1
        MaterialAlertDialogBuilder(a)
            .setTitle(a.getString(R.string.proxy_for_pane, a.session.panes[pane].space + 1))
            .setSingleChoiceItems(labels.toTypedArray(), checked) { d, which ->
                d.dismiss()
                when {
                    which == 0 -> a.assignProxy(pane, 0)
                    which <= proxies.size -> a.assignProxy(pane, proxies[which - 1].id)
                    which == proxies.size + 1 -> edit(a, null) { a.assignProxy(pane, it.id) }
                    else -> showManager(a)
                }
            }.show()
    }

    fun showManager(a: BrowserActivity) {
        SheetKit.create(a, a.getString(R.string.manage_proxies)) { content, dialog ->
            val store = a.store
            if (store.proxies.isEmpty()) content.addView(TextView(a).apply {
                text = a.getString(R.string.no_proxies)
                setPadding(4.dp, 8.dp, 4.dp, 8.dp)
                setTextColor(a.themeColor(android.R.attr.textColorSecondary))
            })
            store.proxies.forEach { p ->
                val item = a.twoLineItem(p.name, "${p.type} ${p.host}:${p.port}" + if (p.hasAuth) " · ${p.username}" else "", 4)
                item.setOnClickListener {
                    val opts = arrayOf(a.getString(R.string.check_ip), a.getString(R.string.edit), a.getString(R.string.delete))
                    MaterialAlertDialogBuilder(a).setTitle(p.name).setItems(opts) { _, w ->
                        when (w) {
                            0 -> checkIp(a, p)
                            1 -> { dialog.dismiss(); edit(a, p) { showManager(a) } }
                            2 -> {
                                store.proxies.remove(p); store.saveProxies()
                                a.session.panes.forEach { if (it.proxyId == p.id) it.proxyId = 0 }
                                NetEngine.invalidate(); a.renderPanes()
                                dialog.dismiss(); showManager(a)
                            }
                        }
                    }.show()
                }
                content.addView(item)
            }
            val row = SheetKit.row(a)
            row.addView(SheetKit.button(a, a.getString(R.string.add_proxy), true) { dialog.dismiss(); edit(a, null) { showManager(a) } }, SheetKit.lp())
            row.addView(SheetKit.button(a, a.getString(R.string.import_list)) { dialog.dismiss(); importList(a) }, SheetKit.lp())
            content.addView(row)
            content.addView(SheetKit.button(a, a.getString(R.string.check_my_ip)) { checkIp(a, null) }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
    }

    private fun edit(a: BrowserActivity, existing: ProxyProfile?, done: (ProxyProfile) -> Unit) {
        val types = arrayOf(ProxyProfile.HTTP, ProxyProfile.HTTPS, ProxyProfile.SOCKS5)
        var type = existing?.type ?: ProxyProfile.HTTP
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.proxy_type)
            .setSingleChoiceItems(types, types.indexOf(type).coerceAtLeast(0)) { d, w ->
                type = types[w]
                d.dismiss()
                SheetKit.inputDialog(a, a.getString(if (existing == null) R.string.add_proxy else R.string.edit_proxy), listOf(
                    Triple(a.getString(R.string.proxy_name), existing?.name ?: "", false),
                    Triple(a.getString(R.string.proxy_host_port), existing?.let { "${it.host}:${it.port}" } ?: "", false),
                    Triple(a.getString(R.string.username), existing?.username ?: "", false),
                    Triple(a.getString(R.string.password), existing?.password ?: "", false),
                )) { v ->
                    val parsed = ProxyProfile.parse(existing?.id ?: a.store.newId(), v[1], v[0].ifBlank { null })
                    if (parsed == null) { a.toast(R.string.proxy_invalid); return@inputDialog }
                    parsed.type = if (v[1].contains("://")) parsed.type else type
                    if (v[2].isNotBlank()) { parsed.username = v[2]; parsed.password = v[3] }
                    val list = a.store.proxies
                    val idx = list.indexOfFirst { it.id == parsed.id }
                    if (idx >= 0) list[idx] = parsed else list += parsed
                    a.store.saveProxies()
                    NetEngine.invalidate()
                    a.recomputeRoutes()
                    done(parsed)
                }
            }.show()
    }

    private fun importList(a: BrowserActivity) {
        SheetKit.inputDialog(a, a.getString(R.string.import_list), listOf(Triple(a.getString(R.string.proxy_list_hint), "", true)),
            a.getString(R.string.import_action)) { v ->
            var n = 0
            v[0].lines().forEach { line ->
                ProxyProfile.parse(a.store.newId(), line)?.let { a.store.proxies += it; n++ }
            }
            a.store.saveProxies()
            a.toast(a.getString(R.string.imported_n, n))
            showManager(a)
        }
    }

    fun checkIp(a: BrowserActivity, p: ProxyProfile?) {
        a.toast(R.string.checking)
        val doh = a.prefs.doh
        NovaApp.instance.background.execute {
            val result = runCatching { NetEngine.checkIp(p, doh) }
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                val msg = result.fold(
                    { "IP: ${it.ip}\n${it.city}, ${it.country}\n${it.isp}" },
                    { a.getString(R.string.proxy_failed, it.message ?: it.javaClass.simpleName) }
                )
                MaterialAlertDialogBuilder(a).setTitle(p?.name ?: a.getString(R.string.proxy_direct)).setMessage(msg)
                    .setPositiveButton(R.string.ok, null).show()
            }
        }
    }
}
