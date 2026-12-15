package com.leha.nova.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Clock
import androidx.media3.datasource.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.*
import androidx.media3.ui.PlayerView
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.browser.BrowserTab
import com.leha.nova.core.toast
import com.leha.nova.data.DownloadEntry
import com.leha.nova.ui.SheetKit
import java.io.File
import java.io.IOException

object StreamTools {
    const val WIFI = "downloads_wifi"
    const val SUBS = "downloads_subs"
    const val BLOCK = "video_deny"
    val wifiOnly get() = NovaApp.instance.prefs.sp.getBoolean(WIFI,false)
    fun wifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
    fun allowed(a: BrowserActivity): Boolean {
        if (!wifiOnly || wifi(a)) return true
        a.toast("Chỉ tải qua Wi-Fi. Hãy kết nối Wi-Fi hoặc đổi cài đặt tải.")
        return false
    }
    fun blocked(url: String): Boolean {
        val host = Uri.parse(url).host?.lowercase() ?: return true
        return NovaApp.instance.prefs.sp.getStringSet(BLOCK,emptySet()).orEmpty().any {
            if (it.contains("://")) url == it else host == it || host.endsWith(".$it")
        }
    }
    fun timestamp(text: String): Long? {
        val parts = text.trim().split(':')
        if (parts.size !in 1..3 || parts.any { it.isBlank() || it.any { c -> c !in '0'..'9' } }) return null
        var seconds = 0L
        for ((i,p) in parts.withIndex()) {
            val n = p.toLongOrNull() ?: return null
            if (n > 604800 || (i > 0 && n > 59)) return null
            seconds = seconds*60+n
        }
        return seconds*1000
    }
    private fun factory(a: BrowserActivity,tab: BrowserTab,export: Boolean): DefaultMediaSourceFactory {
        val http = DefaultHttpDataSource.Factory().setUserAgent(tab.userAgent)
        val safe = ResolvingDataSource.Factory(http) { data ->
            val url = data.uri
            if (url.scheme !in listOf("http","https") || blocked(url.toString())) throw IOException("Nguồn bị chặn")
            if (export && wifiOnly && !wifi(a)) throw IOException("Cần Wi-Fi")
            data
        }
        return DefaultMediaSourceFactory(safe)
    }
    private fun item(m: com.leha.nova.browser.MediaItem): MediaItem.Builder {
        val b = MediaItem.Builder().setUri(m.url)
        if (m.type == "m3u8") b.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (m.type == "mpd") b.setMimeType(MimeTypes.APPLICATION_MPD)
        return b
    }
    fun play(a: BrowserActivity,tab: BrowserTab,m: com.leha.nova.browser.MediaItem) {
        val p = ExoPlayer.Builder(a).setMediaSourceFactory(factory(a,tab,false)).build()
        val view = PlayerView(a).apply { player = p; keepScreenOn = true }
        tab.evaluate(com.leha.nova.browser.Scripts.PAUSE_MEDIA)
        p.addListener(object: Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                a.toast("Không phát được luồng · ${error.errorCodeName}",true)
                if (a.stream === p) a.onHideCustomView()
            }
        })
        a.stream = p
        a.onShowCustomView(view) {
            view.player = null
            p.release()
            a.stream = null
            MediaService.stopIfIdle(a)
        }
        if (a.stream != null) {
            p.setMediaItem(item(m).build())
            p.prepare()
            p.play()
        }
    }

    fun clip(a: BrowserActivity,tab: BrowserTab,m: com.leha.nova.browser.MediaItem) {
        SheetKit.inputDialog(a,"Cắt clip · phút:giây",listOf(
            Triple("Bắt đầu","0:00",false), Triple("Kết thúc",if (m.duration in 1.0..29.99) m.duration.toInt().toString() else "0:30",false)
        ),"Lưu MP4") { values ->
            val l = timestamp(values[0])
            val r = timestamp(values[1])
            if (l == null || r == null || r <= l || (m.duration > 0 && l >= m.duration*1000)) {
                a.toast("Khoảng thời gian không hợp lệ")
                return@inputDialog
            }
            export(a,tab,m,l,r)
        }
    }

    fun export(a: BrowserActivity,tab: BrowserTab,m: com.leha.nova.browser.MediaItem,start: Long=0,end: Long=0) {
        if (!allowed(a) || blocked(m.url)) return
        val app = NovaApp.instance
        val input = item(m)
        if (end>0) input.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(start).setEndPositionMs(end).build())
        val name = (if (end>0) "Clip" else "Video") + "_${System.currentTimeMillis()}.mp4"
        val tmp = File(a.cacheDir,name)
        val job = DownloadEntry(app.store.newId(),name,m.url,"",System.currentTimeMillis(),-1,-1,"running")
        app.store.downloads.add(0,job)
        app.store.saveDownloads()
        fun failed() {
            tmp.delete()
            job.status = "failed"
            app.store.saveDownloads()
            a.toast("Không xuất được MP4. Kiểm tra mạng, nguồn phát và định dạng.",true)
        }
        runCatching {
            val source = ExoPlayerAssetLoader.Factory(app,DefaultDecoderFactory.Builder(app).build(),
                Clock.DEFAULT,factory(a,tab,true))
            val tr = Transformer.Builder(app).setAssetLoaderFactory(source)
                .addListener(object: Transformer.Listener {
                    override fun onError(composition: Composition,result: ExportResult,exception: ExportException) { failed() }
                    override fun onCompleted(composition: Composition,result: ExportResult) {
                        app.background.execute {
                            val size = tmp.length()
                            val saved = runCatching {
                                Downloader.writeToDownloads(app,name,"video/mp4") { dst -> tmp.inputStream().use { it.copyTo(dst) } }
                            }.getOrNull()
                            tmp.delete()
                            a.runOnUiThread {
                                if (saved == null) failed()
                                else {
                                    job.uri=saved.toString()
                                    job.status="done"
                                    job.size=size
                                    m.downloadedUri=job.uri
                                    app.store.saveDownloads()
                                    a.toast("Đã lưu $name")
                                }
                            }
                        }
                    }
                }).build()
            tr.start(input.build(),tmp.absolutePath)
            a.toast("Đang xuất $name · Giữ ứng dụng mở",true)
        }.onFailure { failed() }
    }
}
