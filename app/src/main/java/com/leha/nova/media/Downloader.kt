/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.media

import android.Manifest
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.browser.BrowserTab
import com.leha.nova.core.Fmt
import com.leha.nova.core.toast
import com.leha.nova.data.DownloadEntry
import com.leha.nova.proxy.NetEngine
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.OutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** File downloads (system DownloadManager) and HLS stream downloads (in-app). */
object Downloader {

    fun request(
        activity: BrowserActivity, tab: BrowserTab?, url: String, userAgent: String,
        contentDisposition: String?, mime: String?, length: Long,
    ) {
        if (url.startsWith("data:")) { saveDataUrl(activity, url); return }
        if (url.startsWith("blob:")) { activity.toast(R.string.blob_unsupported); return }
        val name = URLUtil.guessFileName(url, contentDisposition, mime)
        val isApk = name.endsWith(".apk", true) || mime == "application/vnd.android.package-archive"
        val proceed = {
            confirmMetered(activity) {
                enqueue(activity, url, name, userAgent, mime, tab?.cookieManager ?: CookieManager.getInstance())
            }
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(if (isApk && activity.prefs.blockApk) R.string.apk_warning_title else R.string.download_q)
            .setMessage(buildString {
                append(name)
                if (length > 0) append("\n").append(Fmt.size(length))
                if (isApk && activity.prefs.blockApk) append("\n\n").append(activity.getString(R.string.apk_warning))
            })
            .setPositiveButton(R.string.download) { _, _ -> proceed() }
            .setNegativeButton(R.string.cancel, null)
        dialog.show()
    }

    fun confirmMetered(activity: BrowserActivity, action: () -> Unit) {
        val cm = activity.getSystemService(ConnectivityManager::class.java)
        if (activity.prefs.warnMobileData && cm.isActiveNetworkMetered) {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.metered_title)
                .setMessage(R.string.metered_message)
                .setPositiveButton(R.string.download) { _, _ -> action() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        } else action()
    }

    fun enqueue(context: Context, url: String, fileName: String, userAgent: String, mime: String?, cookies: CookieManager, announce: Boolean = true) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) { context.toast("Không hỗ trợ địa chỉ này"); return }
        val dm = context.getSystemService(DownloadManager::class.java)
        val req = DownloadManager.Request(Uri.parse(url)).apply {
            if (StreamTools.wifiOnly) setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
            setTitle(fileName)
            setMimeType(mime ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "")))
            addRequestHeader("User-Agent", userAgent)
            cookies.getCookie(url)?.let { addRequestHeader("Cookie", it) }
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "NovaLEHA/$fileName")
        }
        runCatching {
            val id = dm.enqueue(req)
            val store = NovaApp.instance.store
            store.downloads.add(0, DownloadEntry(store.newId(), fileName, url, "", System.currentTimeMillis(), -1, id, "running"))
            store.saveDownloads()
            if (announce) context.toast(context.getString(R.string.download_started, fileName))
        }.onFailure { context.toast(it.message ?: "Download error") }
    }

    private fun saveDataUrl(context: Context, url: String) {
        runCatching {
            val meta = url.substringAfter("data:").substringBefore(',')
            val mime = meta.substringBefore(';').ifBlank { "application/octet-stream" }
            val data = url.substringAfter(',')
            val bytes = if (meta.contains("base64")) Base64.decode(data, Base64.DEFAULT) else Uri.decode(data).toByteArray()
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
            val name = "nova_${System.currentTimeMillis()}.$ext"
            val uri = writeToDownloads(context, name, mime) { it.write(bytes) }
            record(name, url, uri.toString(), bytes.size.toLong())
            context.toast(context.getString(R.string.saved_to, name))
        }.onFailure { context.toast(it.message ?: "Error") }
    }

    fun writeToDownloads(context: Context, name: String, mime: String, writer: (OutputStream) -> Unit): Uri {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NovaLEHA")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Cannot create file")
            try { checkNotNull(resolver.openOutputStream(uri)).use(writer) }
            catch (e: Exception) { resolver.delete(uri,null,null); throw e }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "NovaLEHA").apply { mkdirs() }
            val f = File(dir, name)
            try { f.outputStream().use(writer) } catch (e: Exception) { f.delete(); throw e }
            return Uri.fromFile(f)
        }
    }

    private fun record(name: String, url: String, uri: String, size: Long) {
        val store = NovaApp.instance.store
        store.downloads.add(0, DownloadEntry(store.newId(), name, url, uri, System.currentTimeMillis(), size))
        store.saveDownloads()
    }

    // ---- HLS ----------------------------------------------------------------------------------

    data class Variant(val url: String, val bandwidth: Long, val resolution: String)

    fun hlsVariants(client: OkHttpClient, url: String, ua: String): List<Variant> {
        val text = get(client, url, ua)
        if (!text.contains("#EXT-X-STREAM-INF")) return emptyList()
        val lines = text.lines()
        val out = ArrayList<Variant>()
        lines.forEachIndexed { i, line ->
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                val res = Regex("RESOLUTION=(\\d+x\\d+)").find(line)?.groupValues?.get(1) ?: ""
                val next = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return@forEachIndexed
                out += Variant(resolve(url, next.trim()), bw, res)
            }
        }
        return out.sortedByDescending { it.bandwidth }
    }

    /** Downloads an HLS media playlist into a single MPEG-TS file. Runs on a background thread. */
    fun downloadHls(context: Context, tab: BrowserTab, playlistUrl: String, title: String, master: String = playlistUrl) {
        val app = NovaApp.instance
        val route = tab.route
        val client = NetEngine.client(route.proxy, route.doh, tab.cookieManager).newBuilder().addNetworkInterceptor { chain ->
            if (StreamTools.wifiOnly && !StreamTools.wifi(context)) throw java.io.IOException("Cần Wi-Fi")
            if (StreamTools.blocked(chain.request().url.toString())) throw java.io.IOException("Nguồn bị chặn")
            chain.proceed(chain.request())
        }.build()
        val ua = tab.userAgent
        val nm = NotificationManagerCompat.from(context)
        val notifId = (System.currentTimeMillis() % 100000).toInt()
        val name = (title.ifBlank { "video" }.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)) + "_" + System.currentTimeMillis() % 100000 + ".ts"
        val builder = NotificationCompat.Builder(context, NovaApp.CH_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(name)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        fun notify(b: NotificationCompat.Builder) {
            if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                nm.notify(notifId, b.build())
            }
        }
        val job = DownloadEntry(app.store.newId(),name,playlistUrl,"",System.currentTimeMillis(),-1,-1,"running")
        app.store.downloads.add(0,job)
        app.store.saveDownloads()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        app.background.execute {
            try {
                var mediaUrl = playlistUrl
                hlsVariants(client, playlistUrl, ua).firstOrNull()?.let { mediaUrl = it.url }
                val text = get(client, mediaUrl, ua)
                if (text.contains("#EXT-X-MAP:") || text.contains("#EXT-X-BYTERANGE:") ||
                    text.lines().any { it.startsWith("#EXT-X-KEY:") && !it.contains("METHOD=NONE") && !it.contains("METHOD=AES-128,") }) {
                    error("Luồng này cần định dạng MP4 hoặc không hỗ trợ tải")
                }
                val segments = ArrayList<String>()
                var keyUrl: String? = null
                var iv: ByteArray? = null
                text.lines().forEach { l ->
                    val line = l.trim()
                    when {
                        line.startsWith("#EXT-X-KEY") && line.contains("AES-128") -> {
                            keyUrl = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)?.let { resolve(mediaUrl, it) }
                            iv = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)?.let { hex ->
                                hex.padStart(32, '0').chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                            }
                        }
                        line.isNotEmpty() && !line.startsWith("#") -> segments += resolve(mediaUrl, line)
                    }
                }
                if (segments.isEmpty()) error("Empty playlist")
                val key = keyUrl?.let { bytes(client, it, ua) }
                var total = 0L
                val uri = writeToDownloads(context, name, "video/mp2t") { out ->
                    segments.forEachIndexed { i, seg ->
                        var data = bytes(client, seg, ua)
                        if (key != null) {
                            val ivBytes = iv ?: ByteArray(16).also { b -> for (k in 0 until 4) b[15 - k] = ((i shr (8 * k)) and 0xff).toByte() }
                            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ivBytes))
                            data = cipher.doFinal(data)
                        }
                        out.write(data)
                        total += data.size
                        if (i % 3 == 0) notify(builder.setProgress(segments.size, i + 1, false).setContentText("${i + 1}/${segments.size} · ${Fmt.size(total)}"))
                    }
                }
                main.post {
                    job.uri = uri.toString()
                    job.size = total
                    job.status = "done"
                    app.store.saveDownloads()
                    tab.media[master]?.downloadedUri = job.uri
                }
                if (app.prefs.sp.getBoolean(StreamTools.SUBS,false)) {
                    runCatching { subtitles(master,get(client,master,ua)) }.getOrDefault(emptyMap()).forEach { (lang,url) ->
                        runCatching {
                            val raw = get(client,url,ua)
                            val parts = if (raw.trimStart().startsWith("#EXTM3U")) raw.lines().map { it.trim() }
                                .filter { it.isNotEmpty() && !it.startsWith("#") }.map { resolve(url,it) } else listOf(url)
                            val output = name.substringBeforeLast('.') + "." + lang + ".vtt"
                            var length = 0L
                            val sub = writeToDownloads(context,output,"text/vtt") { dst ->
                                dst.write("WEBVTT\n\n".toByteArray())
                                parts.forEach { part ->
                                    val source = if (part == url) raw else get(client,part,ua)
                                    require(source.trimStart().startsWith("WEBVTT"))
                                    val cues = source.lineSequence().dropWhile { it.isNotBlank() }.joinToString("\n").trim()
                                    if (cues.isNotEmpty()) {
                                        val buf = (cues+"\n\n").toByteArray()
                                        dst.write(buf)
                                        length+=buf.size
                                    }
                                }
                                require(length>0)
                            }
                            main.post { record(output,url,sub.toString(),length) }
                        }
                    }
                }
                notify(builder.setOngoing(false).setProgress(0, 0, false).setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentText(context.getString(R.string.download_done, Fmt.size(total))))
            } catch (e: Exception) {
                main.post { job.status="failed"; app.store.saveDownloads(); context.toast("Tải HLS thất bại") }
                notify(builder.setOngoing(false).setProgress(0, 0, false).setContentText(e.message ?: "Error"))
            }
        }
    }

    private fun get(client: OkHttpClient, url: String, ua: String): String =
        client.newCall(Request.Builder().url(url).header("User-Agent", ua).build()).execute().use {
            if (!it.isSuccessful) error("HTTP ${it.code}")
            it.body?.string() ?: ""
        }

    private fun bytes(client: OkHttpClient, url: String, ua: String): ByteArray =
        client.newCall(Request.Builder().url(url).header("User-Agent", ua).build()).execute().use {
            if (!it.isSuccessful) error("HTTP ${it.code}")
            it.body?.bytes() ?: ByteArray(0)
        }

    fun subtitles(base: String,text: String): Map<String,String> {
        val found = linkedMapOf<String,String>()
        text.lineSequence().filter { it.startsWith("#EXT-X-MEDIA:") && it.contains("TYPE=SUBTITLES") }.forEach { line ->
            fun attr(k: String) = Regex("""(?:^|[:,])$k="([^"]+)"""").find(line)?.groupValues?.get(1)
            val lang = when (attr("LANGUAGE")?.lowercase()?.substringBefore('-')) {
                "vi","vie" -> "vi"
                "en","eng" -> "en"
                else -> return@forEach
            }
            val url = attr("URI")?.let { resolve(base,it) } ?: return@forEach
            if (url.startsWith("https://") || url.startsWith("http://")) found.putIfAbsent(lang,url)
        }
        return found
    }

    private fun resolve(base: String, ref: String): String = runCatching {
        java.net.URI(base).resolve(ref).toString()
    }.getOrDefault(ref)

    /** Reads size (and checks reachability) with a 1 KB range request. */
    fun probe(client: OkHttpClient, url: String, ua: String): Long = runCatching {
        client.newCall(Request.Builder().url(url).header("User-Agent", ua).header("Range", "bytes=0-1023").build()).execute().use { r ->
            r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: r.header("Content-Length")?.toLongOrNull() ?: -1L
        }
    }.getOrDefault(-1L)

    /** Sums segment durations of an HLS playlist. */
    fun hlsDuration(client: OkHttpClient, url: String, ua: String): Double = runCatching {
        var media = url
        hlsVariants(client, url, ua).lastOrNull()?.let { media = it.url }
        get(client, media, ua).lines().filter { it.startsWith("#EXTINF:") }
            .sumOf { it.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0 }
    }.getOrDefault(0.0)
}
