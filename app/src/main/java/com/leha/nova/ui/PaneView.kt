package com.leha.nova.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.*
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.core.*

/** Header controls always target their own slot, even with keyboard or accessibility focus. */
class PaneView(private val a: BrowserActivity, val index: Int) : LinearLayout(a) {
    private val header = a.row()
    private val address = a.label("",13f).apply {
        ellipsize = TextUtils.TruncateAt.START
        setPadding(10.dp,0,8.dp,0)
    }
    private val badge = a.label("",13f,medium=true).apply { gravity = Gravity.CENTER }
    private val tabs = a.label("",12f,medium=true).apply { gravity = Gravity.CENTER }
    private val back = a.icon(R.drawable.ic_left,"Quay lại") {
        activate()
        webView()?.let { if (it.canGoBack()) it.goBack() else a.goHome() }
    }
    private val reload = a.icon(R.drawable.ic_spin,"Tải lại") { activate(); a.currentTab()?.reload() }
    private val plus = a.icon(R.drawable.ic_plus,"Tab mới") { activate(); a.newTab() }
    private val expand = a.icon(R.drawable.ic_expand,"Phóng to ô") { activate(); a.togglePane(index) }
    val refresh = SwipeRefreshLayout(a)
    val holder = FrameLayout(a)
    var focusedPane = false
        set(value) { field = value; invalidate() }
    var showChrome = false
        set(value) { field = value; header.visibility = if (value) VISIBLE else GONE; invalidate() }
    var pullEnabled = true
    private val edge = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.5f.dp }
    private fun activate() { a.focusPane(index) }

    private val strip = HorizontalScrollView(a).apply {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(a.ink(R.color.nova_surface))
        visibility = GONE
    }
    private val chips = a.row()
    private var stripKey = ""
    private var stripCount = 0
    fun updateStrip() {
        val local = a.session.localTabs(index)
        val tab = a.session.tabInPane(index)
        val key = local.joinToString { "${it.id} ${it.displayTitle}" } + "#" + tab?.id
        if (key == stripKey) return
        stripKey = key
        stripCount = local.size
        chips.removeAllViews()
        val tint = a.spaceTint(a.session.panes[index].space)
        var selected: View? = null
        local.forEach { t ->
            val current = t === tab
            val chip = a.row().apply {
                setPadding(9.dp,0,0,0)
                val icon = ImageView(a)
                val fav = t.favicon
                if (!t.incognito && !t.isHome && fav != null) icon.setImageBitmap(fav)
                else {
                    icon.setImageResource(if (t.incognito) R.drawable.ic_mask else if (t.isHome) R.drawable.ic_railhome else R.drawable.ic_world)
                    icon.setColorFilter(tint)
                }
                addView(icon,LayoutParams(16.dp,16.dp).apply { marginEnd=6.dp })
                addView(a.label(if (t.isHome) "Trang mới" else t.displayTitle,12.5f,medium=current).apply {
                    maxWidth=106.dp
                    if (current) setTextColor(tint)
                })
                addView(a.icon(R.drawable.ic_cross,"Đóng tab") { a.closeTab(t) },LayoutParams(34.dp,34.dp))
                action(if (current) (tint and 0xffffff) or 0x20000000 else a.ink(R.color.nova_surface_variant),11) {
                    a.switchToTab(t)
                }
                isSelected=current
            }
            if (current) selected=chip
            chips.addView(chip,LayoutParams(-2,34.dp).apply { marginStart=6.dp })
        }
        chips.addView(a.icon(R.drawable.ic_plus,"Thêm tab") { activate(); a.newTab() },LayoutParams(42.dp,38.dp))
        strip.post { selected?.let { if (it.parent === chips) it.requestRectangleOnScreen(android.graphics.Rect(0,0,it.width,it.height),true) } }
        requestLayout()
    }

    init {
        orientation = VERTICAL
        header.setPadding(5.dp,0,5.dp,0)
        header.setBackgroundColor(a.ink(R.color.nova_surface))
        fun tool(v: View, w: Int) = header.addView(v, LayoutParams(w.dp,42.dp))
        header.addView(badge,LayoutParams(30.dp,30.dp).apply { marginStart=3.dp; marginEnd=3.dp })
        tool(back,36)
        address.action(a.ink(R.color.nova_surface_variant),11) { activate(); PaneTools.editAddress(a,index) }
        address.setOnLongClickListener { activate(); a.copyCurrentUrl(); true }
        header.addView(address,LayoutParams(0,34.dp,1f).apply { setMargins(2.dp,0,2.dp,0) })
        tool(reload,38)
        tool(plus,38)
        val frame = FrameLayout(a)
        tabs.background = roundedBg(0,6,a.ink(R.color.nova_text),2)
        frame.addView(tabs,FrameLayout.LayoutParams(22.dp,22.dp,Gravity.CENTER))
        frame.action { activate(); if (!a.side.opened) a.side.toggle() }
        frame.setOnLongClickListener { activate(); TabsSheet.show(a); true }
        tool(frame,40)
        tool(expand,38)
        header.visibility = GONE
        addView(header,LayoutParams(-1,48.dp))
        strip.addView(chips)
        addView(strip,LayoutParams(-1,40.dp))
        refresh.addView(holder,ViewGroup.LayoutParams(-1,-1))
        refresh.setColorSchemeColors(a.ink(R.color.nova_primary))
        refresh.setOnChildScrollUpCallback { _, _ ->
            val w = webView()
            !pullEnabled || w == null || w.scrollY > 0 || w.canScrollVertically(-1)
        }
        addView(refresh, LayoutParams(-1,0,1f))
    }

    fun update() {
        val state = a.session.panes[index]
        val tab = a.session.tabInPane(index)
        val tint = a.spaceTint(state.space)
        edge.color = tint
        val name = "Ô ${state.space+1}"
        badge.text = (state.space+1).toString()
        badge.contentDescription = "$name · Tùy chọn"
        badge.setTextColor(if (focusedPane) a.ink(R.color.nova_surface) else tint)
        badge.action(if (focusedPane) tint else (tint and 0xffffff) or 0x21000000,11) {
            activate(); PaneTools.options(a,index)
        }

        val url = tab?.url.orEmpty()
        val nameText = if (tab == null || tab.isHome) "Tìm kiếm" else android.net.Uri.parse(url).authority?.substringAfterLast('@') ?: tab.displayTitle
        address.text = if (tab?.incognito == true) "Ẩn danh · $nameText" else nameText
        address.contentDescription = "$name · Địa chỉ"
        back.alpha = if (webView()?.canGoBack() == true) 1f else .52f
        back.setImageResource(if (webView()?.canGoBack() == true) R.drawable.ic_left else R.drawable.ic_railhome)
        back.contentDescription = if (webView()?.canGoBack() == true) "Quay lại" else "Trang chủ"
        val n = a.session.localTabs(index).size
        tabs.text = n.coerceAtMost(99).toString()
        (tabs.parent as View).contentDescription = "$name · $n tab"
        val big = a.split.expanded == index
        expand.setImageResource(if (big) R.drawable.ic_collapse else R.drawable.ic_expand)
        expand.contentDescription = if (big) "Trở lại bố cục chia" else "Phóng to $name"
        expand.tooltipText = expand.contentDescription
        expand.setOnLongClickListener { a.closePane(index); true }
        invalidate()
    }

    fun webView(): WebView? = holder.getChildAt(0) as? WebView
    fun attach(view: View?) {
        if (holder.getChildAt(0) === view) return
        holder.removeAllViews()
        if (view != null) {
            (view.parent as? ViewGroup)?.removeView(view)
            holder.addView(view,FrameLayout.LayoutParams(-1,-1))
        }
    }
    override fun onMeasure(wSpec: Int,hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        strip.visibility = if (stripCount > 1 && w >= 195.dp && MeasureSpec.getSize(hSpec) >= 300.dp) VISIBLE else GONE
        fun show(v: View, min: Int) { v.visibility = if (w >= min.dp) VISIBLE else GONE }
        show(back,252)
        show(reload,360)
        show(plus,310)
        show(tabs.parent as View,176)
        show(address,121)
        show(expand,90)
        super.onMeasure(wSpec,hSpec)
    }
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && !focusedPane) activate()
        return super.onInterceptTouchEvent(ev)
    }
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (showChrome && focusedPane) {
            val h = edge.strokeWidth/2
            canvas.drawRect(h,h,width-h,height-h,edge)
        }
    }
}
