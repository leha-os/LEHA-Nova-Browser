/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.MediaItem
import com.leha.nova.core.Fmt
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.copyToClipboard
import com.leha.nova.core.dp
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.media.Downloader
import com.leha.nova.media.StreamTools
import com.leha.nova.media.SleepTimer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.leha.nova.proxy.NetEngine

/** Detected media streams (MP4, M3U8, MPD) of the current page. */
object MediaSheet {

    fun notifyFound(a: BrowserActivity, tab: BrowserTab) {
        if (tab === a.currentTab()) a.showMediaFab(visibleItems(a, tab).isNotEmpty())
    }

    private fun visibleItems(a: BrowserActivity, tab: BrowserTab): List<MediaItem> {
        val all = synchronized(tab.media) { tab.media.values.filterNot { StreamTools.blocked(it.url) } }
        if (!a.prefs.minVideoFilter) return all
        return all.filter { m ->
            val tooSmallBox = m.width in 1 until 230 && m.height in 1 until 230
            val tooShort = m.duration in 0.1..9.99
            val tooLight = m.probed && m.size in 1 until 2L * 1024 * 1024 && m.type == "mp4"
            !tooSmallBox && !tooShort && !tooLight
        }
    }

    fun show(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        SheetKit.create(a,"Tải xuống & Bắt video") { box,d ->
            fun item(id: Int, title: String, hint: String = "", block: () -> Unit) {
                box.addView(a.row().apply {
                    minimumHeight = 49.dp
                    addView(android.widget.ImageView(a).apply {
                        setImageResource(id)
                        setColorFilter(a.ink(R.color.nova_primary))
                    },LinearLayout.LayoutParams(21.dp,21.dp).apply { marginEnd=14.dp })
                    addView(a.label(title,15f).apply { maxLines=2 },fill())
                    if (hint.isNotEmpty()) addView(a.label(hint,13f,R.color.nova_primary,true))
                    setPadding(8.dp,0,10.dp,0)
                    action { d.dismiss(); block() }
                })
            }
            item(R.drawable.ic_clipfilm,"Video trên trang",visibleItems(a,tab).size.toString()) { videos(a) }
            item(R.drawable.ic_photo,"Ảnh trên trang") { com.leha.nova.tools.PageTools.saveImages(a) }
            item(R.drawable.ic_save,"Tệp đã tải và đang tải",a.store.downloads.size.toString()) { LibrarySheets.downloads(a) }
            box.rule()
            item(R.drawable.ic_bolt,"Tải nhanh liên kết","X · FB · IG · VK") {
                SheetKit.inputDialog(a,"Tải nhanh",listOf(Triple("Liên kết bài đăng hoặc tệp","",true)),"Mở") { quick(a,it[0]) }
            }
            item(R.drawable.ic_spin,"Quét lại video") { scan(a,tab) }
            item(R.drawable.ic_blocked,"Danh sách chặn",a.prefs.sp.getStringSet(StreamTools.BLOCK,emptySet()).orEmpty().size.toString()) {
                val old = a.prefs.sp.getStringSet(StreamTools.BLOCK,emptySet()).orEmpty()
                SheetKit.inputDialog(a,"Chặn video",listOf(Triple("Mỗi dòng một tên miền hoặc URL",old.joinToString("\n"),true))) { values ->
                    val rules = values[0].lines().map { it.trim() }.filter { it.isNotBlank() }.map {
                        if (it.contains("://")) it else it.lowercase().trim('.')
                    }.toSet()
                    a.prefs.sp.edit().putStringSet(StreamTools.BLOCK,rules).apply()
                    notifyFound(a,tab)
                }
            }
            item(R.drawable.ic_watch,"Hẹn giờ dừng phát",if (SleepTimer.active) "${SleepTimer.remainingMinutes()} phút" else "") { MenuSheet.showTimer(a) }
            box.rule()
            fun toggle(label: String,key: String) {
                box.addView(com.google.android.material.materialswitch.MaterialSwitch(a).apply {
                    text = label
                    textSize = 15f
                    minHeight = 48.dp
                    setPadding(8.dp,0,8.dp,0)
                    isChecked = a.prefs.sp.getBoolean(key,false)
                    setOnCheckedChangeListener { _,b -> a.prefs.sp.edit().putBoolean(key,b).apply() }
                },LinearLayout.LayoutParams(-1,-2))
            }
            toggle("Chỉ tải qua Wi-Fi",StreamTools.WIFI)
            toggle("Phụ đề HLS · Việt/Anh",StreamTools.SUBS)
            box.addView(com.google.android.material.materialswitch.MaterialSwitch(a).apply {
                text = "Lọc clip ngắn và video nhỏ"
                textSize=15f
                setPadding(8.dp,0,8.dp,0)
                isChecked = a.prefs.minVideoFilter
                setOnCheckedChangeListener { _,b -> a.prefs.sp.edit().putBoolean(com.leha.nova.data.Prefs.K.MIN_VIDEO_FILTER,b).apply() }
            },LinearLayout.LayoutParams(-1,48.dp))
        }
    }

    fun quick(a: BrowserActivity, input: String) {
        val url = Regex("https?://[^\\s<>]+",RegexOption.IGNORE_CASE).find(input)?.value?.trimEnd('.',',',')')
        val uri = url?.toHttpUrlOrNull()
        if (uri == null || uri.username.isNotBlank() || uri.password.isNotBlank()) { a.toast("Liên kết không hợp lệ"); return }
        val value = uri.toString()
        if (StreamTools.blocked(value)) { a.toast("Nguồn này nằm trong danh sách chặn"); return }
        val type = UrlUtils.isMediaUrl(value)
        val tab = a.currentTab() ?: return
        if (type != null) {
            val m = MediaItem(value,type,title=UrlUtils.fileNameFromUrl(value))
            tab.media[value]=m
            videos(a,true)
        } else if (uri.encodedPath.substringAfterLast('.').lowercase() in setOf("jpg","jpeg","webp","gif","png","avif")) {
            Downloader.request(a,tab,value,tab.userAgent,null,null,-1)
        } else {
            val dest = a.newTab(value) ?: return
            dest.scanWhenReady = true
            a.toast("Đang mở bài đăng. Nếu cần, hãy bấm phát rồi quét lại.",true)
        }
    }

    fun scan(a: BrowserActivity,tab: BrowserTab) {
        if (tab !== a.currentTab()) return
        tab.evaluate(com.leha.nova.browser.Scripts.get(a,"media.js")) {
            a.window.decorView.postDelayed({
                if (!a.isFinishing && !a.isDestroyed && tab === a.currentTab()) videos(a,true)
            },400)
        }
    }


    fun videos(a: BrowserActivity, all: Boolean = false) {
        val tab = a.currentTab() ?: return
        SheetKit.create(a, a.getString(R.string.media_detect), fullHeight = true) { content, dialog ->
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)
            fun fill() {
                list.removeAllViews()
                val items = if (all) synchronized(tab.media) { tab.media.values.filterNot { StreamTools.blocked(it.url) } } else visibleItems(a, tab)
                if (!all && items.size < tab.media.size) list.addView(a.link("Hiện cả clip ngắn") { dialog.dismiss(); videos(a,true) })
                if (items.isEmpty()) list.addView(a.link("Quét lại",true) { dialog.dismiss(); scan(a,tab) })
                if (items.isEmpty()) list.addView(TextView(a).apply {
                    text = a.getString(R.string.no_media)
                    setPadding(4.dp, 12.dp, 4.dp, 12.dp)
                    setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                })
                val direct = items.filter { it.type !in listOf("m3u8","mpd") }
                if (direct.size > 1) list.addView(a.link("Tải tất cả tệp trực tiếp (${direct.size})",true) {
                    SheetKit.confirm(a,"Tải ${direct.size} tệp?", "Các luồng HLS và DASH cần chọn chất lượng riêng.","Tải") {
                        Downloader.confirmMetered(a) {
                            dialog.dismiss()
                            val stamp = System.currentTimeMillis()
                            direct.forEachIndexed { i,m ->
                                val name = "Nova_${stamp}_${i+1}_" + UrlUtils.fileNameFromUrl(m.url,if (m.type=="audio") "mp3" else m.type)
                                Downloader.enqueue(a,m.url,name,tab.userAgent,null,tab.cookieManager,false)
                            }
                            a.toast("Đã gửi yêu cầu tải")
                        }
                    }
                })
                items.forEach { m -> list.addView(card(a, tab, m, dialog)) }
            }
            fill()
            probeAll(a, tab) { if (dialog.isShowing) fill() }
            if (a.isMetered()) content.addView(TextView(a).apply {
                text = a.getString(R.string.metered_warning)
                textSize = 13f
                setPadding(4.dp, 8.dp, 4.dp, 0)
                setTextColor(0xFFB26A00.toInt())
            })
        }
    }

    private fun card(a: BrowserActivity, tab: BrowserTab, m: MediaItem, dialog: com.google.android.material.bottomsheet.BottomSheetDialog): LinearLayout {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4.dp, 10.dp, 4.dp, 10.dp)
        }
        val meta = buildList {
            add(m.type.uppercase())
            if (m.width > 0 && m.height > 0) add("${m.width}x${m.height}")
            Fmt.duration(m.duration).takeIf { it.isNotEmpty() }?.let { add(it) }
            if (m.size > 0) add(Fmt.size(m.size))
        }.joinToString(" · ")
        box.addView(TextView(a).apply {
            text = m.title.ifBlank { UrlUtils.fileNameFromUrl(m.url) }
            textSize = 15f
            maxLines = 2
        })
        box.addView(TextView(a).apply {
            text = meta + "\n" + m.url.take(120)
            textSize = 12f
            setTextColor(a.themeColor(android.R.attr.textColorSecondary))
            maxLines = 3
        })
        val actions = mutableListOf<Pair<String, (android.view.View) -> Unit>>()
        if (m.downloadedUri != null) {
            actions += (a.getString(R.string.open_file)) to { _ -> LibrarySheets.openDownload(a, m.downloadedUri!!, "video.mp4") }
        }
        actions += (a.getString(if (m.downloadedUri != null) R.string.download_other else R.string.download)) to { _ ->
            dialog.dismiss(); download(a, tab, m)
        }
        actions += (a.getString(R.string.play)) to { _ ->
            dialog.dismiss()
            StreamTools.play(a,tab,m)
        }
        actions += "Cắt clip" to { _ ->
            dialog.dismiss()
            if (StreamTools.allowed(a)) Downloader.confirmMetered(a) { StreamTools.clip(a,tab,m) }
        }
        actions += "Chặn nguồn" to { _ ->
            val domain = Uri.parse(m.url).host.orEmpty().lowercase()
            if (domain.isNotBlank()) SheetKit.confirm(a,"Chặn video từ $domain?",null,"Chặn") {
                val rules = a.prefs.sp.getStringSet(StreamTools.BLOCK,emptySet()).orEmpty() + domain
                a.prefs.sp.edit().putStringSet(StreamTools.BLOCK,rules).apply()
                dialog.dismiss()
                notifyFound(a,tab)
            }
        }
        actions += (a.getString(R.string.copy_link)) to { _ -> a.copyToClipboard(m.url) }
        box.addView(SheetKit.buttonGrid(a, 2, actions, 0 + if (m.downloadedUri != null) 0 else 0))
        box.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return box
    }

    private fun download(a: BrowserActivity, tab: BrowserTab, m: MediaItem) {
        if (!StreamTools.allowed(a) || StreamTools.blocked(m.url)) return
        val go: () -> Unit = {
            when (m.type) {
                "m3u8" -> chooseVariant(a, tab, m)
                "mpd" -> StreamTools.export(a,tab,m)
                else -> {
                    val name = UrlUtils.fileNameFromUrl(m.url, if (m.type == "audio") "mp3" else "mp4")
                    Downloader.enqueue(a, m.url, name, tab.userAgent, null, tab.cookieManager)
                }
            }
        }
        if (a.prefs.warnMobileData && a.isMetered()) {
            MaterialAlertDialogBuilder(a).setTitle(R.string.metered_title).setMessage(R.string.metered_message)
                .setPositiveButton(R.string.download) { _, _ -> go() }.setNegativeButton(R.string.cancel, null).show()
        } else go()
    }

    private fun chooseVariant(a: BrowserActivity, tab: BrowserTab, m: MediaItem) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !a.hasPermission(android.Manifest.permission.POST_NOTIFICATIONS)) {
            a.notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val route = tab.route
        val client = NetEngine.client(route.proxy, route.doh, tab.cookieManager)
        NovaApp.instance.background.execute {
            val variants = runCatching { Downloader.hlsVariants(client, m.url, tab.userAgent) }.getOrDefault(emptyList())
            a.runOnUiThread {
                if (variants.size <= 1) {
                    Downloader.downloadHls(a, tab, variants.firstOrNull()?.url ?: m.url, m.title, m.url)
                    a.toast(R.string.hls_started)
                } else {
                    val labels = variants.map { v -> listOf(v.resolution, if (v.bandwidth > 0) "${v.bandwidth / 1000} kbps" else "").filter { it.isNotEmpty() }.joinToString(" · ") }
                    MaterialAlertDialogBuilder(a).setTitle(R.string.choose_quality).setItems(labels.toTypedArray()) { _, w ->
                        Downloader.downloadHls(a, tab, variants[w].url, m.title + "_" + variants[w].resolution,m.url)
                        a.toast(R.string.hls_started)
                    }.show()
                }
            }
        }
    }

    private fun probeAll(a: BrowserActivity, tab: BrowserTab, done: () -> Unit) {
        val pending = synchronized(tab.media) { tab.media.values.filter { !it.probed && !StreamTools.blocked(it.url) }.take(30) }
        if (pending.isEmpty() || StreamTools.wifiOnly && !StreamTools.wifi(a)) return
        val route = tab.route
        val client = NetEngine.client(route.proxy, route.doh, tab.cookieManager)
        NovaApp.instance.background.execute {
            pending.forEach { m ->
                m.probed = true
                if (m.type == "m3u8") {
                    if (m.duration <= 0) m.duration = Downloader.hlsDuration(client, m.url, tab.userAgent)
                } else if (m.type != "mpd") {
                    m.size = Downloader.probe(client, m.url, tab.userAgent)
                }
            }
            a.runOnUiThread(done)
        }
    }
}
