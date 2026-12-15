package com.leha.nova.ui

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.drawerlayout.widget.DrawerLayout
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.ai.AiSheet
import com.leha.nova.core.dp
import com.leha.nova.core.Motion

/** The browser retains its full width beneath a phone drawer. Wide windows can dock it. */
class SidePanel(private val a: BrowserActivity, content: View) : DrawerLayout(a) {
    val dock = FrameLayout(a).apply { visibility = GONE }
    private val drawer = FrameLayout(a).apply { setBackgroundColor(a.ink(R.color.nova_surface)) }
    private val panel = a.row()
    private val spaces = a.row()
    private val body = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(a.ink(R.color.nova_surface))
    }
    private val tabs = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val list = ScrollView(a).apply { isVerticalScrollBarEnabled = false }
    private val count = a.label("",13f,R.color.nova_primary,true)
    private var signature = ""
    private var wide = false
    val opened get() = if (wide) dock.visibility == VISIBLE else isDrawerVisible(drawer)

    init {
        setScrimColor(0x540d1b1b)
        drawerElevation = 10.dp.toFloat()
        addView(content, LayoutParams(-1,-1))
        addView(drawer, LayoutParams(316.dp,-1,Gravity.START))
        setDrawerTitle(Gravity.START,"Tab và thư viện")
        val rail = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(6.dp,10.dp,6.dp,14.dp)
            fun shortcut(icon: Int,name: String, selected: Boolean = false, block: () -> Unit) {
                val b = a.icon(icon,name,if (selected) R.color.nova_primary else R.color.nova_text_secondary) { runAction(block) }
                b.isSelected = selected
                if (selected) b.action(a.ink(R.color.nova_primary_soft),14) { runAction(block) }
                addView(b,LinearLayout.LayoutParams(44.dp,44.dp).apply { bottomMargin = 7.dp })
            }
            shortcut(R.drawable.ic_stack,"Quản lý tab",true) { TabsSheet.show(a) }
            shortcut(R.drawable.ic_profile,"Hồ sơ") { Profiles.show(a) }
            shortcut(R.drawable.ic_pane,"Chia màn hình") { SplitSheet.show(a) }
            rule(7)
            shortcut(R.drawable.ic_note,"Ghi chú") { Notes.show(a) }
            shortcut(R.drawable.ic_shelf,"Bộ sưu tập") { CollectionsSheet.show(a) }
            shortcut(R.drawable.ic_saved,"Dấu trang") { LibrarySheets.bookmarks(a) }
            shortcut(R.drawable.ic_recent,"Lịch sử") { LibrarySheets.history(a) }
            shortcut(R.drawable.ic_magic,"Gemini AI") { AiSheet.show(a) }
        }
        panel.addView(ScrollView(a).apply {
            setBackgroundColor(a.ink(R.color.nova_paper))
            isVerticalScrollBarEnabled = false
            addView(rail)
        },LinearLayout.LayoutParams(56.dp,-1))
        panel.addView(body,LinearLayout.LayoutParams(0,-1,1f))
        val header = a.row().apply {
            setPadding(20.dp,12.dp,8.dp,10.dp)
            addView(a.label("Tab",24f,medium=true).apply { letterSpacing = -0.025f })
            addView(count.apply {
                setPadding(9.dp,3.dp,9.dp,3.dp)
                background = com.leha.nova.core.roundedBg(a.ink(R.color.nova_primary_soft),16)
            },LinearLayout.LayoutParams(-2,-2).apply { marginStart = 10.dp })
            addView(View(a),LinearLayout.LayoutParams(0,1,1f))
            addView(a.icon(R.drawable.ic_cross,"Đóng") { toggle() },LinearLayout.LayoutParams(42.dp,42.dp))
        }
        body.addView(header)
        body.addView(spaces.apply { setPadding(10.dp,0,10.dp,8.dp) })
        val feed = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10.dp,0,10.dp,12.dp)
            addView(tabs)
        }
        list.addView(feed)
        body.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        body.rule()
        body.addView(a.row().apply {
            setPadding(16.dp,12.dp,16.dp,14.dp)
            addView(a.link("Tab mới",true) { runAction { a.newTab() } },fill())
            addView(a.icon(R.drawable.ic_mask,"Tab ẩn danh") { runAction { a.newTab(incognito = true) } }, LinearLayout.LayoutParams(54.dp,44.dp))
        })
        adapt()
        addDrawerListener(object: SimpleDrawerListener() {
            override fun onDrawerStateChanged(newState: Int) {
                if (!wide && newState == STATE_DRAGGING) refresh(true)
            }
            override fun onDrawerOpened(drawerView: View) { refresh(true) }
        })
    }

    fun adapt() {
        val wasOpen = opened
        val screen = resources.configuration.screenWidthDp
        wide = screen >= 760
        closeDrawer(drawer,false)
        setDrawerLockMode(if (wide) LOCK_MODE_LOCKED_CLOSED else LOCK_MODE_UNLOCKED,Gravity.START)
        drawer.layoutParams = (drawer.layoutParams as LayoutParams).apply {
            width = minOf(330.dp,(screen.dp * .85f).toInt())
        }
        (panel.parent as? ViewGroup)?.removeView(panel)
        if (wide) dock.addView(panel, FrameLayout.LayoutParams(314.dp,-1))
        else drawer.addView(panel, FrameLayout.LayoutParams(-1,-1))
        dock.visibility = if (wide && wasOpen) VISIBLE else GONE
        if (!wide && wasOpen) openDrawer(drawer,false)
        if (wasOpen) refresh(true)
    }

    fun safeArea(left: Int, top: Int, bottom: Int) = drawer.setPadding(left,top,0,bottom)

    fun toggle() {
        if (opened) {
            if (wide) dock.visibility = GONE else closeDrawer(drawer,!Motion.reduced(a))
        } else {
            a.bar.clearEditing()
            refresh(true)
            if (wide) dock.visibility = VISIBLE else openDrawer(drawer,!Motion.reduced(a))
        }
    }

    private fun runAction(block: () -> Unit) {
        if (!wide) closeDrawer(drawer,false)
        block()
    }

    fun refresh(force: Boolean = false) {
        if (!force && !opened) return
        val local = a.session.localTabs()
        val current = a.currentTab()
        val key = a.session.panes.map { it.space }.toString() + a.session.paneCount + local.joinToString { "${it.id} ${it.displayTitle} ${it.pageHost}" } + current?.id
        if (key == signature) return
        signature = key
        tabs.removeAllViews()
        spaces.removeAllViews()
        a.session.panes.indices.take(4).sortedBy { a.session.panes[it].space }.forEach { i ->
            val id = a.session.panes[i].space
            val selected = i == a.session.focused
            val tint = a.spaceTint(id)
            val b = a.label("Ô ${id+1}",13f,medium=true).apply {
                isSelected = selected
                setTextColor(if (selected) a.ink(R.color.nova_surface) else tint)
                gravity = Gravity.CENTER
                action(if (selected) tint else (tint and 0xffffff) or 0x14000000) { a.selectSpace(i); refresh(true) }
            }
            spaces.addView(b,LinearLayout.LayoutParams(0,38.dp,1f).apply { setMargins(2.dp,0,2.dp,0) })
        }
        count.text = local.size.toString()
        local.forEachIndexed { index, tab ->
            val active = tab === current
            val tint = if (active) R.color.nova_primary else R.color.nova_text_secondary
            val row = a.row().apply {
                minimumHeight = 54.dp
                setPadding(8.dp,9.dp,2.dp,9.dp)
                isSelected = active
                val favicon = when {
                    tab.incognito -> R.drawable.ic_mask
                    tab.isHome -> R.drawable.ic_railhome
                    else -> R.drawable.ic_world
                }
                addView(ImageView(a).apply {
                    val fav = tab.favicon
                    if (fav != null && !tab.incognito && !tab.isHome) setImageBitmap(fav)
                    else { setImageResource(favicon); setColorFilter(a.ink(tint)) }
                },LinearLayout.LayoutParams(19.dp,19.dp).apply { marginEnd = 10.dp })
                val lines = LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(a.label(if (tab.isHome) "Trang mới" else tab.displayTitle,15f,
                        if (active) R.color.nova_primary else R.color.nova_text,active).apply {
                        maxLines = if (active) 2 else 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    val sub = if (tab.incognito) "Ẩn danh" else if (tab.isHome) "" else tab.pageHost
                    if (sub.isNotEmpty()) addView(a.label(sub,12f,R.color.nova_text_secondary).apply {
                        setPadding(0,2.dp,0,0)
                    })
                }
                addView(lines,fill())
                addView(a.icon(R.drawable.ic_cross,"Đóng tab ${index+1}",R.color.nova_text_secondary) {
                    a.closeTab(tab); refresh(true)
                },LinearLayout.LayoutParams(36.dp,42.dp))
                action(if (active) a.ink(R.color.nova_primary_soft) else 0,12) { runAction { a.switchToTab(tab) } }
                setOnLongClickListener {
                    SheetKit.confirm(a,"Đóng tab?",tab.displayTitle,"Đóng tab") { a.closeTab(tab) }
                    true
                }
            }
            tabs.addView(row)
            if (active) row.post { if (row.parent === tabs) row.requestRectangleOnScreen(android.graphics.Rect(0,0,row.width,row.height),true) }
        }
    }
}
