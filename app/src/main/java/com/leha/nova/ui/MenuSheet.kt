/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.content.Intent
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.ai.AiSheet
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.OpenMode
import com.leha.nova.browser.Scripts
import com.leha.nova.browser.UserAgents
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.copyToClipboard
import com.leha.nova.core.dp
import com.leha.nova.core.shareText
import com.leha.nova.core.toast
import com.leha.nova.media.Downloader
import com.leha.nova.media.MediaService
import com.leha.nova.media.SleepTimer
import com.leha.nova.settings.SettingsActivity
import com.leha.nova.tools.PageTools
import com.leha.nova.tools.ReadAloud
import java.util.Locale

object MenuSheet {

    private class Entry(val icon: Int, val name: String, val active: Boolean, val run: () -> Unit)

    fun show(a: BrowserActivity) {
        val tab = a.currentTab()
        val dark = a.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val options = listOf("Danh sách nhỏ","Danh sách lớn","2 dòng","3 dòng","Mở rộng")
        var mode = a.prefs.sp.getInt("menu_layout",4).coerceIn(0,4)
        fun settings(screen: String = "root") {
            a.startActivity(Intent(a,SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SCREEN,screen))
        }
        fun night() {
            a.prefs.sp.edit().putString("dark_mode",if (dark) "off" else "on").apply()
            a.app.applyNightMode()
        }
        val commands = mutableListOf<Entry>()
        fun add(icon: Int,name: String,active: Boolean = false,fn: () -> Unit) { commands.add(Entry(icon,name,active,fn)) }
        add(R.drawable.ic_profile,"Hồ sơ") { Profiles.show(a) }
        add(R.drawable.ic_recent,"Lịch sử") { LibrarySheets.history(a) }
        add(R.drawable.ic_save,"Tải xuống") { MediaSheet.show(a) }
        add(R.drawable.ic_newtab,"Tab mới") { a.newTab() }
        add(R.drawable.ic_photo,"Ảnh trang") { PageTools.saveImages(a) }
        add(R.drawable.ic_clipfilm,"Bắt video") { MediaSheet.videos(a) }
        add(R.drawable.ic_expand,"Toàn màn",immersive) { toggleImmersive(a) }
        add(R.drawable.ic_pane,"Chia màn",a.session.paneCount>1) { SplitSheet.show(a) }
        add(R.drawable.ic_translate,"Dịch") { PageTools.translate(a) }
        add(R.drawable.ic_volume,"Đọc to") { ReadAloud.start(a) }
        add(R.drawable.ic_magic,"Gemini") { AiSheet.show(a) }
        add(R.drawable.ic_shelf,"Bộ sưu tập") { CollectionsSheet.show(a) }
        add(R.drawable.ic_linkshare,"Chia sẻ") { a.shareCurrent() }
        add(R.drawable.ic_finder,"Tìm chữ") { a.findBar.open() }
        add(R.drawable.ic_saved,"Dấu trang") { showBookmarks(a) }
        add(R.drawable.ic_printer,"In/PDF") { PageTools.printPdf(a) }
        add(R.drawable.ic_screen,"Thiết bị",tab?.isDesktop == true) { showUserAgent(a) }
        add(R.drawable.ic_zoom,"Zoom ${tab?.pageZoom ?: 100}%") { showZoom(a) }
        add(R.drawable.ic_font,"Cỡ chữ") { showTextSize(a) }
        add(R.drawable.ic_target,"Chụp trang") { PageTools.fullScreenshot(a) }
        add(R.drawable.ic_note,"Ghi chú") { Notes.show(a) }
        add(R.drawable.ic_railhome,"Ghim trang") { if (tab!=null && !tab.isHome) a.home.pin(tab) else a.goHome() }
        add(R.drawable.ic_stack,"Các tab") { TabsSheet.show(a) }
        add(R.drawable.ic_plug,"Tiện ích") { Extensions.show(a) }
        add(R.drawable.ic_backup,"Sao lưu") { settings("backup") }
        add(R.drawable.ic_world,"Proxy") { SplitSheet.showProxyPicker(a,a.session.focused) }
        if (tab != null && !tab.isHome) {
            add(R.drawable.ic_plus,"Đánh dấu",a.store.isBookmarked(tab.url)) { LibrarySheets.addBookmarkDialog(a,tab.title,tab.url) }
            add(R.drawable.ic_grid,"Lưu vào bộ") { CollectionsSheet.edit(a) }
            add(R.drawable.ic_copy,"Sao chép") { a.copyCurrentUrl() }
        }
        if (a.session.paneCount>1) add(R.drawable.ic_pair,"Lưu cặp") { a.saveTabPair() }
        add(R.drawable.ic_shieldline,"Chặn QC") { AdblockSheets.showSite(a) }
        add(R.drawable.ic_blocked,"Chặn vùng") { AdblockSheets.startPicker(a) }
        add(R.drawable.ic_photo,"Chặn ảnh",a.prefs.dataSaver) {
            a.prefs.dataSaver = !a.prefs.dataSaver
            a.applyWebSettingsToAll()
            tab?.reload()
        }
        add(R.drawable.ic_speed,"Tốc độ") { showSpeed(a) }
        add(R.drawable.ic_code,"Mã nguồn") { PageTools.viewSource(a) }
        add(R.drawable.ic_watch,"Hẹn giờ",SleepTimer.active) { showTimer(a) }
        add(R.drawable.ic_keyline,"Tự điền") {
            runCatching { a.startActivity(Intent("android.settings.AUTOFILL_SETTINGS")) }
                .onFailure { a.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        }
        add(R.drawable.ic_tune,"DNS") { settings("privacy") }
        add(R.drawable.ic_trash,"Xóa đệm") {
            SheetKit.confirm(a,"Xóa bộ nhớ đệm?",null,"Xóa") { a.clearBrowsingData(cache=true,cookies=false,history=false); a.toast(R.string.cache_cleared) }
        }
        add(R.drawable.ic_more,"Thêm") { showTools(a) }

        SheetKit.create(a,scrollable=false) { box,d ->
            val top = a.row()
            val bottom = a.row()
            val scroll = android.widget.ScrollView(a).apply { isVerticalScrollBarEnabled = false }
            val group = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(group)
            fun render() {
                group.removeAllViews()
                scroll.scrollTo(0,0)
                val w = a.resources.configuration.screenWidthDp
                val cols = if (w < 355 || a.resources.configuration.fontScale>1.15f) 4 else 5
                val size = if (mode==0) 46 else if (mode==1) 62 else 72
                fun cell(entry: Entry): LinearLayout {
                    val b = LinearLayout(a).apply {
                        gravity = if (mode<2) android.view.Gravity.CENTER_VERTICAL else android.view.Gravity.CENTER
                        orientation = if (mode<2) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                        minimumHeight = size.dp
                        contentDescription = entry.name
                        if (mode<2) setPadding(10.dp,0,0,0)
                        action(if (entry.active) a.ink(R.color.nova_primary_soft) else 0,12) { d.dismiss(); entry.run() }
                    }
                    val color = if (entry.active) R.color.nova_primary else R.color.nova_text
                    b.addView(android.widget.ImageView(a).apply {
                        setImageResource(entry.icon)
                        setColorFilter(a.ink(color))
                        scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                    },LinearLayout.LayoutParams(22.dp,22.dp))
                    b.addView(a.label(entry.name,if(mode<2) 15f else 11.5f,color).apply {
                        gravity = android.view.Gravity.CENTER
                        maxLines=2
                        if(mode<2) setPadding(16.dp,0,0,0) else setPadding(1.dp,6.dp,1.dp,0)
                    })
                    return b
                }
                if (mode < 2) commands.forEach { group.addView(cell(it)) }
                else if (mode == 4) commands.chunked(cols).forEach { items ->
                    group.addView(a.row().apply {
                        items.forEach { addView(cell(it),fill()) }
                        repeat(cols-items.size) { addView(android.view.View(a),fill()) }
                    })
                } else {
                    val wrap = android.widget.HorizontalScrollView(a)
                    val strip = a.row()
                    commands.chunked(mode).forEach { entries ->
                        strip.addView(LinearLayout(a).apply {
                            orientation = LinearLayout.VERTICAL
                            entries.forEach { addView(cell(it),LinearLayout.LayoutParams(-1,-2)) }
                        }, LinearLayout.LayoutParams(((w.coerceAtMost(640)-32)/cols).dp,-2))
                    }
                    wrap.addView(strip)
                    group.addView(wrap)
                }
            }
            fun LinearLayout.quick(icon: Int,title: String,fn: () -> Unit) {
                addView(a.icon(icon,title) { d.dismiss(); fn() },LinearLayout.LayoutParams(0,48.dp,1f))
            }
            top.quick(R.drawable.ic_spin,"Tải lại") { tab?.reload() }
            top.quick(R.drawable.ic_side,"Bảng bên") { a.side.toggle() }
            top.quick(R.drawable.ic_left,"Quay lại") { tab?.webView?.goBack() }
            top.quick(R.drawable.ic_right,"Tiến tới") { tab?.webView?.goForward() }
            top.addView(android.view.View(a),LinearLayout.LayoutParams(0,1,1f))
            val pick = a.icon(R.drawable.ic_listmode,"Kiểu menu") {}
            pick.setOnClickListener {
                android.widget.PopupMenu(a,pick).apply {
                    options.forEachIndexed { i,title -> menu.add(1,i+1,i,title).isCheckable = true }
                    menu.setGroupCheckable(1,true,true)
                    menu.findItem(mode+1).isChecked = true
                    setOnMenuItemClickListener {
                        mode = it.itemId-1
                        a.prefs.sp.edit().putInt("menu_layout",mode).apply()
                        render()
                        true
                    }
                }.show()
            }
            top.addView(pick,LinearLayout.LayoutParams(0,48.dp,1f))
            top.quick(R.drawable.ic_tune,"Cài đặt") { settings() }
            bottom.quick(R.drawable.ic_mask,"Tab ẩn danh") { a.newTab(incognito=true) }
            bottom.quick(if (dark) R.drawable.ic_day else R.drawable.ic_night,"Chế độ tối") { night() }
            bottom.quick(R.drawable.ic_book,"Chế độ đọc") { PageTools.reader(a) }
            bottom.quick(R.drawable.ic_clipfilm,"Tải xuống và bắt video") { MediaSheet.show(a) }
            bottom.quick(R.drawable.ic_power,"Thoát") { a.finishAndRemoveTask() }
            box.addView(top)
            box.rule()
            box.addView(scroll,LinearLayout.LayoutParams(-1,-2,1f))
            box.rule()
            box.addView(bottom)
            render()
        }
    }
    fun showZoom(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val host = tab.pageHost
        SheetKit.create(a, "Thu phóng trang") { content, _ ->
            val label = SheetKit.titleView(a, "${tab.pageZoom}%")
            val slider = Slider(a).apply {
                valueFrom = 50f; valueTo = 250f; stepSize = 5f
                value = tab.pageZoom.toFloat()
                addOnChangeListener { _, v, _ ->
                    label.text = "${v.toInt()}%"
                    if (host.isNotBlank()) tab.savedZoom = v.toInt()
                    a.session.localTabs(tab.paneIndex).filter { it.pageHost == host }.forEach { it.zoom(v.toInt()) }
                }
            }
            content.addView(label)
            content.addView(slider)
            content.addView(SheetKit.buttonGrid(a, 3, listOf(75,100,125).map { n ->
                "$n%" to { _: android.view.View -> slider.value = n.toFloat() }
            }))
            if (host.isNotBlank()) content.addView(SheetKit.sectionLabel(a, "Ô ${tab.space+1} · $host"))
            content.addView(SheetKit.button(a, "Chỉ chỉnh cỡ chữ") { showTextSize(a) })
        }
    }

    private var immersive = false

    fun toggleImmersive(a: BrowserActivity) {
        immersive = !immersive
        a.setBarsVisible(!immersive)
        val ctl = androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView)
        if (immersive) {
            ctl.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            a.toast(R.string.fullscreen_hint)
        } else ctl.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    fun showBookmarks(a: BrowserActivity) = LibrarySheets.bookmarks(a)

    // ---- Tools --------------------------------------------------------------------------------

    fun showTools(a: BrowserActivity) {
        val tab = a.currentTab()
        SheetKit.create(a, a.getString(R.string.page_tools)) { content, dialog ->
            val grid = SheetKit.tileGrid(a)
            fun tile(label: String, active: Boolean = false, action: () -> Unit) =
                SheetKit.addTile(grid, label, active) { dialog.dismiss(); action() }
            tile(a.getString(R.string.reader_mode)) { PageTools.reader(a) }
            tile(a.getString(R.string.translate)) { PageTools.translate(a) }
            tile(a.getString(R.string.find_text)) { a.findBar.open() }
            tile(a.getString(R.string.long_screenshot)) { PageTools.fullScreenshot(a) }
            tile(a.getString(R.string.screenshot)) { PageTools.screenshot(a) }
            tile(a.getString(R.string.save_pdf)) { PageTools.printPdf(a) }
            tile(a.getString(R.string.page_cookie)) { PageTools.pageInfo(a) }
            tile(a.getString(R.string.sleep_timer), SleepTimer.active) { showTimer(a) }
            val rate = tab?.let { a.store.site(it.pageHost)?.speed?.takeIf { s -> s > 0f } ?: it.speed } ?: 1f
            tile(a.getString(R.string.speed_x, fmtRate(rate)), rate != 1f) { showSpeed(a) }
            tile(a.getString(R.string.text_size_pct, (a.currentTab()?.textSizePercent ?: a.prefs.textZoom)), (a.currentTab()?.textSizePercent ?: a.prefs.textZoom) != 100) { showTextSize(a) }
            tile(a.getString(R.string.pin_home)) { PageTools.pinShortcut(a) }
            tile(a.getString(R.string.view_source)) { PageTools.viewSource(a) }
            tile(a.getString(R.string.block_element)) { AdblockSheets.startPicker(a) }
            tile(a.getString(R.string.save_images)) { PageTools.saveImages(a) }
            tile(a.getString(R.string.copy_link)) { a.copyCurrentUrl() }
            content.addView(grid)
            val saver = MaterialSwitch(a).apply {
                text = a.getString(R.string.data_saver)
                isChecked = a.prefs.dataSaver
                textSize = 16f
                setPadding(4.dp, 8.dp, 4.dp, 8.dp)
                setOnCheckedChangeListener { _, v ->
                    a.prefs.dataSaver = v
                    a.applyWebSettingsToAll()
                    a.currentTab()?.reload()
                }
            }
            content.addView(saver)
            content.addView(SheetKit.button(a, a.getString(R.string.hide)) { dialog.dismiss() }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
    }

    private fun fmtRate(r: Float) = if (r % 1f == 0f) String.format(Locale.US, "%.1f", r) else String.format(Locale.US, "%.2f", r).trimEnd('0')

    fun showSpeed(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val rates = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)
        SheetKit.create(a, a.getString(R.string.playback_speed)) { content, dialog ->
            val remember = CheckBox(a).apply {
                text = a.getString(R.string.remember_for_site, tab.pageHost)
                isChecked = (a.store.site(tab.pageHost)?.speed ?: 0f) > 0f
            }
            val current = a.store.site(tab.pageHost)?.speed?.takeIf { it > 0f } ?: tab.speed
            content.addView(SheetKit.buttonGrid(a, 3, rates.map { r ->
                (fmtRate(r) + "x") to { _: android.view.View ->
                    tab.speed = r
                    tab.evaluate(Scripts.setSpeed(r))
                    a.store.editSite(tab.pageHost) { it.speed = if (remember.isChecked) r else 0f }
                    a.toast(a.getString(R.string.speed_set, fmtRate(r)))
                    dialog.dismiss()
                }
            }, rates.indexOf(current)))
            content.addView(remember)
            content.addView(SheetKit.button(a, a.getString(R.string.sleep_timer)) { dialog.dismiss(); showTimer(a) })
        }
    }

    fun showTimer(a: BrowserActivity) {
        SheetKit.create(a, a.getString(R.string.sleep_timer)) { content, dialog ->
            if (SleepTimer.active) content.addView(TextView(a).apply {
                text = a.getString(R.string.sleep_remaining, SleepTimer.remainingMinutes())
                textSize = 15f
                setPadding(4.dp, 0, 4.dp, 8.dp)
            })
            val items = listOf(15, 30, 60, 90).map { m ->
                a.getString(R.string.minutes_n, m) to { _: android.view.View ->
                    if (android.os.Build.VERSION.SDK_INT >= 33 && !a.hasPermission(android.Manifest.permission.POST_NOTIFICATIONS)) {
                        a.notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                    MediaService.start(a, a.currentTab()?.displayTitle.orEmpty())
                    SleepTimer.start(m, a)
                    a.toast(a.getString(R.string.sleep_set, m))
                    dialog.dismiss()
                }
            } + (a.getString(R.string.cancel_timer) to { _: android.view.View ->
                SleepTimer.cancel(); MediaService.refresh(a); a.toast(R.string.timer_cancelled); dialog.dismiss()
            })
            content.addView(SheetKit.buttonGrid(a, 3, items))
        }
    }

    fun showTextSize(a: BrowserActivity) {
        SheetKit.create(a, a.getString(R.string.text_size)) { content, _ ->
            val label = TextView(a).apply { text = "${(a.currentTab()?.textSizePercent ?: a.prefs.textZoom)}%"; textSize = 18f; setPadding(4.dp, 0, 4.dp, 0) }
            val slider = Slider(a).apply {
                valueFrom = 50f; valueTo = 200f; stepSize = 10f
                value = (a.currentTab()?.textSizePercent ?: a.prefs.textZoom).toFloat().coerceIn(50f, 200f)
                addOnChangeListener { _, v, _ ->
                    a.currentTab()?.textSizePercent = v.toInt()
                    label.text = "${v.toInt()}%"
                    a.session.localTabs().forEach { t -> t.webView?.settings?.textZoom = v.toInt() }
                }
            }
            content.addView(label)
            content.addView(slider)
            content.addView(SheetKit.button(a, a.getString(R.string.reset_100)) {
                slider.value = 100f
            })
        }
    }

    // ---- User agent ---------------------------------------------------------------------------

    fun showUserAgent(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val host = tab.pageHost
        val siteUa = tab.deviceFor(host).orEmpty()
        SheetKit.create(a, a.getString(R.string.ua_title)) { content, dialog ->
            val labels = mapOf(
                UserAgents.MOBILE to R.string.ua_mobile, UserAgents.IPAD to R.string.ua_ipad,
                UserAgents.DESKTOP to R.string.ua_desktop, UserAgents.FOLD to R.string.ua_fold, UserAgents.CUSTOM to R.string.ua_custom,
            )
            content.addView(TextView(a).apply { text = "Ô ${tab.space+1} · Đổi User-Agent của ô này." })
            val group = RadioGroup(a)
            val selected = siteUa.ifEmpty { tab.device ?: a.store.site(host)?.ua?.takeIf { it.isNotBlank() } ?: a.prefs.uaMode }
            UserAgents.MODES.forEachIndexed { i, mode ->
                group.addView(RadioButton(a).apply {
                    id = 1000 + i
                    text = labels[mode]?.let { a.getString(it) } ?: mode
                    textSize = 17f
                    isChecked = mode == selected
                    setPadding(8.dp, 10.dp, 8.dp, 10.dp)
                })
            }
            content.addView(group)
            val siteOnly = CheckBox(a).apply {
                text = a.getString(R.string.ua_site_only, host.ifEmpty { "-" })
                isChecked = siteUa.isNotEmpty()
                isEnabled = host.isNotEmpty()
                textSize = 16f
            }
            content.addView(siteOnly)
            content.addView(a.link("Dùng mặc định") {
                tab.chooseDevice(null)
                if (host.isNotBlank()) tab.chooseDevice(null,host)
                a.session.localTabs(tab.paneIndex).forEach { it.updateUserAgent() }
                tab.reload()
                dialog.dismiss()
            })
            content.addView(SheetKit.button(a, a.getString(R.string.apply), true) {
                val mode = UserAgents.MODES[(group.checkedRadioButtonId - 1000).coerceIn(0, UserAgents.MODES.size - 1)]
                val apply = {
                    if (siteOnly.isChecked && host.isNotEmpty()) {
                        tab.chooseDevice(mode,host)
                    } else {
                        tab.chooseDevice(mode)
                        if (host.isNotEmpty()) tab.chooseDevice(null,host)
                    }
                    a.session.localTabs(tab.paneIndex).forEach { it.updateUserAgent() }
                    tab.reload()
                    dialog.dismiss()
                }
                if (mode == UserAgents.CUSTOM) {
                    SheetKit.inputDialog(a, a.getString(R.string.ua_custom), listOf(Triple("User-Agent", tab.customDevice, true))) { v ->
                        tab.customDevice = v[0].trim(); apply()
                    }
                } else apply()
            }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 52.dp).apply { topMargin = 8.dp } })
            content.addView(SheetKit.button(a, a.getString(R.string.hide)) { dialog.dismiss() }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 52.dp)
            })
        }
    }

    // ---- Link context menu --------------------------------------------------------------------

    fun showLinkMenu(a: BrowserActivity, tab: BrowserTab, href: String?, imageUrl: String?, title: String?) {
        val link = href?.takeIf { it.startsWith("http") || it.startsWith("data:") }
        val img = imageUrl?.takeIf { it.startsWith("http") || it.startsWith("data:") }
        if (link == null && img == null) return
        SheetKit.create(a, title?.takeIf { it.isNotBlank() } ?: UrlUtils.shortDisplay(link ?: img)) { content, dialog ->
            fun item(text: String, action: () -> Unit) {
                content.addView(SheetKit.button(a, text) { dialog.dismiss(); action() }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
                })
            }
            if (link != null) {
                item(a.getString(R.string.open_beside)) { a.open(link, OpenMode.BESIDE, tab) }
                item(a.getString(R.string.open_new_tab)) { a.open(link, OpenMode.NEW_TAB, tab) }
                item(a.getString(R.string.open_background)) { a.open(link, OpenMode.BACKGROUND, tab) }
                item(a.getString(R.string.open_incognito)) { a.open(link, OpenMode.INCOGNITO, tab) }
                item(a.getString(R.string.copy_link)) { a.copyToClipboard(link) }
                item(a.getString(R.string.share_link)) { a.shareText(link) }
                item(a.getString(R.string.download_link)) {
                    Downloader.request(a, tab, link, tab.userAgent, null, null, -1)
                }
                item(a.getString(R.string.ai_summarize_link)) { AiSheet.show(a, linkToSummarize = link) }
            }
            if (img != null) {
                item(a.getString(R.string.open_image)) { a.open(img, OpenMode.NEW_TAB, tab) }
                item(a.getString(R.string.save_image)) {
                    Downloader.request(a, tab, img, tab.userAgent, null, "image/*", -1)
                }
                item(a.getString(R.string.copy_image_link)) { a.copyToClipboard(img) }
                item(a.getString(R.string.search_image)) {
                    a.open("https://lens.google.com/uploadbyurl?url=" + java.net.URLEncoder.encode(img, "UTF-8"), OpenMode.NEW_TAB, tab)
                }
            }
        }
    }
}
