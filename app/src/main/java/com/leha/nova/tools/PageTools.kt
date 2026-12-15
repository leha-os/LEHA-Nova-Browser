/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.tools

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.browser.Scripts
import com.leha.nova.core.Fmt
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.copyToClipboard
import com.leha.nova.core.dp
import com.leha.nova.core.toast
import com.leha.nova.media.Downloader
import com.leha.nova.ui.SheetKit
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder

object PageTools {

    private fun decode(raw: String?): String = runCatching { JSONTokener(raw ?: "null").nextValue() as? String ?: "" }.getOrDefault("")

    // ---- Translate ----------------------------------------------------------------------------

    fun translate(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        if (tab.isHome) return
        val lang = a.resources.configuration.locales[0].language.ifBlank { "vi" }
        a.load("https://translate.google.com/translate?sl=auto&tl=$lang&u=" + URLEncoder.encode(tab.url, "UTF-8"), tab)
    }

    // ---- Reader mode --------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    fun reader(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        if (tab.isHome) return
        tab.evaluate(Scripts.get(a, "reader.js")) { raw ->
            val json = decode(raw)
            if (json.isEmpty()) { a.toast(R.string.reader_failed); return@evaluate }
            val o = JSONObject(json)
            showReader(a, o.optString("title"), o.optString("html"), o.optString("url"))
        }
    }

    private val themes = listOf(
        Triple("light", "#ffffff", "#1d1d1f"),
        Triple("sepia", "#f4ecd8", "#5b4636"),
        Triple("dark", "#15171c", "#d7dae0"),
    )

    @SuppressLint("SetJavaScriptEnabled")
    private fun showReader(a: BrowserActivity, title: String, html: String, url: String) {
        val dialog = Dialog(a, android.R.style.Theme_Material_NoActionBar_Fullscreen)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = SheetKit.row(a).apply { setPadding(8.dp, 6.dp, 8.dp, 6.dp) }
        val web = WebView(a)
        web.settings.javaScriptEnabled = false
        web.settings.textZoom = a.prefs.textZoom
        var theme = 0
        var size = 19
        fun render() {
            val (_, bg, fg) = themes[theme]
            val doc = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>body{background:$bg;color:$fg;font:${size}px/1.7 Georgia,'Noto Serif',serif;margin:0;padding:24px 20px 80px;overflow-wrap:anywhere}
                h1{font:700 1.45em/1.3 system-ui,sans-serif;margin:0 0 6px}.src{font:13px system-ui;opacity:.6;margin-bottom:22px;word-break:break-all}
                img,video,figure{max-width:100%!important;height:auto!important;border-radius:8px}a{color:#2B6BEA}
                pre,code{white-space:pre-wrap;font-size:.85em}table{display:block;overflow-x:auto}</style></head>
                <body><h1>${escape(title)}</h1><div class="src">${escape(UrlUtils.host(url))}</div>$html</body></html>"""
            web.loadDataWithBaseURL(url, doc, "text/html", "utf-8", null)
            root.setBackgroundColor(Color.parseColor(bg))
        }
        bar.addView(SheetKit.button(a, "Đóng") { dialog.dismiss() }, LinearLayout.LayoutParams(56.dp, 48.dp))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(SheetKit.button(a, "A−") { size = (size - 2).coerceAtLeast(12); render() }, LinearLayout.LayoutParams(56.dp, 48.dp))
        bar.addView(SheetKit.button(a, "A+") { size = (size + 2).coerceAtMost(34); render() }, LinearLayout.LayoutParams(56.dp, 48.dp))
        bar.addView(SheetKit.button(a, "Nền") { theme = (theme + 1) % themes.size; render() }, LinearLayout.LayoutParams(56.dp, 48.dp))
        bar.addView(SheetKit.button(a, "Nghe") { dialog.dismiss(); ReadAloud.start(a) }, LinearLayout.LayoutParams(56.dp, 48.dp))
        root.addView(bar)
        root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dialog.setContentView(root)
        dialog.setOnDismissListener { web.destroy() }
        render()
        dialog.show()
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    // ---- Screenshots --------------------------------------------------------------------------

    fun screenshot(a: BrowserActivity) {
        val wv = a.currentTab()?.webView ?: return
        val bmp = Bitmap.createBitmap(wv.width.coerceAtLeast(1), wv.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        wv.draw(Canvas(bmp))
        saveBitmap(a, bmp, "screenshot")
    }

    /** Captures the whole page (up to 16,000 px tall). */
    fun fullScreenshot(a: BrowserActivity) {
        val wv = a.currentTab()?.webView ?: return
        a.toast(R.string.capturing)
        wv.post {
            runCatching {
                val density = a.resources.displayMetrics.density
                val contentH = (wv.contentHeight * density).toInt().coerceAtLeast(wv.height)
                val maxH = 16_000
                val scale = if (contentH > maxH) maxH.toFloat() / contentH else 1f
                val pixels = wv.width.toLong() * (contentH * scale).toLong()
                val finalScale = if (pixels > 24_000_000L) scale * kotlin.math.sqrt(24_000_000.0 / pixels).toFloat() else scale
                val w = (wv.width * finalScale).toInt().coerceAtLeast(1)
                val h = (contentH * finalScale).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
                val canvas = Canvas(bmp)
                canvas.scale(finalScale, finalScale)
                val oldScroll = wv.scrollY
                val lp = wv.layoutParams
                wv.measure(View.MeasureSpec.makeMeasureSpec(wv.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(contentH, View.MeasureSpec.EXACTLY))
                wv.layout(0, 0, wv.width, contentH)
                wv.scrollTo(0, 0)
                wv.draw(canvas)
                wv.layoutParams = lp
                (wv.parent as? View)?.requestLayout()
                wv.scrollTo(0, oldScroll)
                saveBitmap(a, bmp, "page")
            }.onFailure { a.toast(a.getString(R.string.capture_failed, it.message ?: "")) }
        }
    }

    private fun saveBitmap(a: BrowserActivity, bmp: Bitmap, prefix: String) {
        NovaApp.instance.background.execute {
            val result = runCatching {
                val name = "nova_${prefix}_${System.currentTimeMillis()}.png"
                val resolver = a.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NovaLEHA")
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore")
                resolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
                uri
            }
            a.runOnUiThread {
                result.onSuccess { uri ->
                    com.google.android.material.snackbar.Snackbar.make(a.split, R.string.screenshot_saved, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                        .setAction(R.string.open) {
                            runCatching { a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        }.show()
                }.onFailure { a.toast(a.getString(R.string.capture_failed, it.message ?: "")) }
            }
        }
    }

    // ---- Print / PDF --------------------------------------------------------------------------

    fun printPdf(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val wv = tab.webView ?: return
        val pm = a.getSystemService(PrintManager::class.java)
        val name = tab.title.ifBlank { "Nova page" }.take(60)
        pm.print(name, wv.createPrintDocumentAdapter(name), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    // ---- Page info & cookies ------------------------------------------------------------------

    fun pageInfo(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        val wv = tab.webView ?: return
        val url = tab.url
        val cookies = tab.cookieManager.getCookie(url).orEmpty()
        val cert = wv.certificate
        val info = buildString {
            append(a.getString(R.string.info_title)).append(": ").append(tab.title).append("\n\n")
            append("URL: ").append(url).append("\n\n")
            append(a.getString(R.string.info_connection)).append(": ")
            append(if (url.startsWith("https")) a.getString(R.string.info_secure) else a.getString(R.string.info_insecure)).append("\n")
            if (cert != null) {
                append(a.getString(R.string.info_issued_to)).append(": ").append(cert.issuedTo.cName).append("\n")
                append(a.getString(R.string.info_issued_by)).append(": ").append(cert.issuedBy.oName.ifBlank { cert.issuedBy.cName }).append("\n")
                cert.validNotAfterDate?.let { append(a.getString(R.string.info_valid_until)).append(": ").append(Fmt.date(it.time)).append("\n") }
            }
            append("\nUser-Agent: ").append(tab.userAgent).append("\n")
            tab.route.proxy?.let { append("Proxy: ").append(it.label).append("\n") }
            append("\nCookies (").append(if (cookies.isEmpty()) 0 else cookies.split(';').size).append("):\n")
            append(cookies.split(';').joinToString("\n") { it.trim() })
        }
        val tv = TextView(a).apply {
            text = info
            setTextIsSelectable(true)
            textSize = 13f
            setPadding(22.dp, 12.dp, 22.dp, 12.dp)
        }
        MaterialAlertDialogBuilder(a)
            .setTitle(UrlUtils.host(url))
            .setView(ScrollView(a).apply { addView(tv) })
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.copy_cookies) { _, _ -> a.copyToClipboard(cookies, "cookies") }
            .setNegativeButton(R.string.clear_site_cookies) { _, _ ->
                cookies.split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.forEach { name ->
                    tab.cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/")
                    tab.cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.${UrlUtils.host(url)}")
                }
                tab.cookieManager.flush()
                a.toast(R.string.cookies_cleared)
                tab.reload()
            }
            .show()
    }

    fun viewSource(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        tab.evaluate("document.documentElement.outerHTML") { raw ->
            val src = decode(raw).take(300_000)
            val tv = TextView(a).apply {
                text = src
                typeface = Typeface.MONOSPACE
                textSize = 11f
                setTextIsSelectable(true)
                setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            }
            val dialog = Dialog(a, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
            val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            val bar = SheetKit.row(a).apply { setPadding(8.dp, 6.dp, 8.dp, 6.dp) }
            bar.addView(SheetKit.button(a, "Đóng") { dialog.dismiss() }, LinearLayout.LayoutParams(56.dp, 48.dp))
            bar.addView(TextView(a).apply { text = UrlUtils.shortDisplay(tab.url); maxLines = 1; setPadding(8.dp, 0, 8.dp, 0) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            bar.addView(SheetKit.button(a, a.getString(R.string.copy)) { a.copyToClipboard(src, "source") }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 48.dp))
            root.addView(bar)
            root.addView(ScrollView(a).apply { addView(HorizontalScrollView(a).apply { addView(tv) }) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            dialog.setContentView(root)
            dialog.show()
        }
    }

    fun pinShortcut(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        if (tab.isHome) return
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(a)) { a.toast(R.string.pin_unsupported); return }
        val icon = tab.favicon?.let { IconCompat.createWithBitmap(Bitmap.createScaledBitmap(it, 96, 96, true)) }
            ?: IconCompat.createWithResource(a, R.mipmap.ic_launcher)
        val intent = Intent(a, BrowserActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(tab.url))
        val info = ShortcutInfoCompat.Builder(a, "pin_" + tab.url.hashCode())
            .setShortLabel(tab.title.ifBlank { UrlUtils.host(tab.url) }.take(24))
            .setIcon(icon)
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.requestPinShortcut(a, info, null)
    }

    fun saveImages(a: BrowserActivity) {
        val tab = a.currentTab() ?: return
        tab.evaluate(Scripts.IMAGES) { raw ->
            val urls = runCatching { JSONArray(decode(raw)).let { arr -> (0 until arr.length()).map { arr.getString(it) } } }.getOrDefault(emptyList())
            com.leha.nova.ui.PageImages.show(a,tab,urls)
        }
    }
}
