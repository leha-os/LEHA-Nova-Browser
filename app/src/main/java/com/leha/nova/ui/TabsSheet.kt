/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup

import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.browser.Session
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.dp
import com.leha.nova.core.roundedBg
import com.leha.nova.core.themeColor

object TabsSheet {

    fun show(a: BrowserActivity) {
        val s = a.session
        SheetKit.create(a, "Ô ${s.panes[s.focused].space+1}  ·  ${s.localTabs().size} tab") { content, dialog ->
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)
            val current = a.currentTab()
            var currentRow: android.view.View? = null
            s.localTabs().forEach { tab ->
                val active = tab === current
                val pane = s.paneOf(tab)
                val row = LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(14.dp, 10.dp, 8.dp, 10.dp)
                    background = roundedBg(
                        a.themeColor(com.google.android.material.R.attr.colorSurfaceVariant), 14,
                        if (active) ContextCompat.getColor(a, R.color.nova_primary) else a.themeColor(com.google.android.material.R.attr.colorOutlineVariant),
                        if (active) 2 else 1
                    )
                }
                val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
                val t1 = TextView(a).apply {
                    text = (if (tab.incognito) "Ẩn danh · " else "") + tab.displayTitle
                    textSize = 16f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (active) ContextCompat.getColor(a, R.color.nova_primary) else a.themeColor(android.R.attr.textColorPrimary))
                }
                val status = buildList {
                    if (active) add(a.getString(R.string.tab_viewing))
                    else if (pane != null) add(a.getString(R.string.tab_in_pane, pane + 1))
                    if (tab.frozen) add(a.getString(R.string.tab_frozen))
                    
                    add(if (tab.isHome) a.getString(R.string.home_title) else UrlUtils.shortDisplay(tab.url.ifEmpty { tab.pendingUrl }))
                }.joinToString(" • ")
                val t2 = TextView(a).apply {
                    text = status
                    textSize = 13f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                }
                texts.addView(t1)
                texts.addView(t2)
                row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val close = TextView(a).apply {
                    text = "Đóng"
                    gravity = Gravity.CENTER
                    setTextColor(ContextCompat.getColor(a, R.color.nova_primary))
                    background = roundedBg(a.themeColor(com.google.android.material.R.attr.colorSurface), 12)
                    contentDescription = a.getString(R.string.close_tab)
                    setOnClickListener {
                        a.closeTab(tab)
                        list.removeView(row)
                        dialog.dismiss()
                    }
                }
                row.addView(close, LinearLayout.LayoutParams(60.dp, 44.dp))
                row.setOnClickListener { a.switchToTab(tab); dialog.dismiss() }
                row.setOnLongClickListener {
                    if (s.paneCount > 1) {
                        val names = (1..s.paneCount).map { "Mở bản sao ở ô ${s.panes[it-1].space+1}" }.toTypedArray()
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(a).setItems(names) { _, which ->
                            a.switchToTab(tab, which); a.focusPane(which); dialog.dismiss()
                        }.show()
                    } else {
                        a.openBesideTab(tab); dialog.dismiss()
                    }
                    true
                }
                list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = 8.dp
                })
                if (active) currentRow = row
            }
            content.addView(SheetKit.buttonGrid(a, 3, listOf(
                a.getString(R.string.close_incognito) to { _ -> a.closeIncognitoTabs(); dialog.dismiss() },
                a.getString(R.string.incognito) to { _ -> a.newTab(incognito = true); dialog.dismiss() },
                a.getString(R.string.split_screen) to { _ -> dialog.dismiss(); SplitSheet.show(a) },
                a.getString(R.string.reopen_closed) to { _ -> a.reopenClosedTab(); dialog.dismiss() },
                a.getString(R.string.close_all) to { _ ->
                    SheetKit.confirm(a, a.getString(R.string.close_all_q), null) { a.closeAllTabs(); dialog.dismiss() }
                },
                a.getString(R.string.close_others) to { _ -> a.closeOtherTabs(); dialog.dismiss() },
            )))
            val bottom = SheetKit.row(a)
            bottom.addView(SheetKit.button(a, a.getString(R.string.new_tab), true) { a.newTab(); dialog.dismiss() }, SheetKit.lp())
            bottom.addView(SheetKit.button(a, a.getString(R.string.hide)) { dialog.dismiss() }, SheetKit.lp())
            content.addView(bottom)
            content.post {
                val row = currentRow ?: return@post
                (content.parent as? android.widget.ScrollView)?.smoothScrollTo(0, (row.top - 40.dp).coerceAtLeast(0))
            }
        }
    }
}
