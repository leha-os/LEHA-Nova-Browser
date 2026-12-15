package com.leha.nova.ui

import com.leha.nova.R
import com.leha.nova.core.dp

import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.leha.nova.BrowserActivity
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.Scripts
import com.leha.nova.core.toast
import kotlinx.coroutines.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.UUID
import java.util.zip.ZipInputStream

/** Local, opt-in content scripts. No background pages, privileged extension APIs or native code. */
object Extensions {
    private const val LIMIT = 4 * 1024 * 1024
    private fun strings(array: JSONArray?) = List(array?.length() ?: 0) { array!!.getString(it) }
    private fun parse(input: InputStream): JSONObject {
        val files = mutableMapOf<String,String>()
        ZipInputStream(input).use { zip ->
            var remaining = LIMIT
            val buf = ByteArray(8192)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                require(files.size < 256)
                val out = ByteArrayOutputStream()
                while (true) {
                    val n = zip.read(buf)
                    if (n < 0) break
                    remaining -= n
                    require(remaining >= 0)
                    out.write(buf,0,n)
                }
                files[entry.name] = out.toString("UTF-8")
            }
        }
        val manifest = JSONObject(files.getValue("manifest.json"))
        require(manifest.getInt("manifest_version") in 2..3)
        val scripts = manifest.getJSONArray("content_scripts")
        require(scripts.length() in 1..50)
        val blocks = JSONArray()
        var size = 0
        for (i in 0 until scripts.length()) {
            val script = scripts.getJSONObject(i)
            require(!script.has("include_globs") && !script.has("exclude_globs"))
            val block = JSONObject().put("matches",script.getJSONArray("matches"))
                .put("exclude",script.optJSONArray("exclude_matches") ?: JSONArray())
            val code = StringBuilder()
            for (type in listOf("css","js")) for (file in strings(script.optJSONArray(type))) {
                val source = files.getValue(file)
                size += source.length + 100
                require(size <= LIMIT)
                if (type == "css") code.append("{let s=document.createElement('style');s.textContent=${Scripts.jsString(source)};document.head.appendChild(s);}")
                else code.append("\n$source\n;")
            }
            require(code.isNotEmpty())
            blocks.put(block.put("code",code.toString()))
        }
        return JSONObject().put("name",manifest.getString("name")).put("version",manifest.getString("version"))
            .put("blocks",blocks)
    }

    private fun matches(u: HttpUrl, rule: String): Boolean {
        if (rule == "<all_urls>") return true
        val scheme = rule.substringBefore("://")
        if (scheme != "*" && scheme != u.scheme) return false
        val part = rule.substringAfter("://")
        val host = part.substringBefore("/")
        if (host != "*" && host != u.host && !(host.startsWith("*.") &&
                (u.host == host.drop(2) || u.host.endsWith(host.drop(1))))) return false
        val pattern = "/" + part.substringAfter("/", "")
        val path = u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
        return pattern.split('*').joinToString(".*") { Regex.escape(it) }.toRegex().matches(path)
    }
    private fun code(ext: JSONObject, url: HttpUrl): List<String> {
        val blocks = ext.getJSONArray("blocks")
        return (0 until blocks.length()).mapNotNull { index ->
            val b = blocks.getJSONObject(index)
            if (strings(b.optJSONArray("matches")).any { matches(url,it) } &&
                strings(b.optJSONArray("exclude")).none { matches(url,it) }) b.getString("code") else null
        }
    }
    private fun dir(a: BrowserActivity) = File(a.filesDir,"extensions").apply { mkdirs() }
    private fun installed(a: BrowserActivity) = dir(a).listFiles().orEmpty().mapNotNull { file ->
        runCatching { file to JSONObject(file.readText()) }.getOrNull()
    }
    private fun origin(url: HttpUrl) = "${url.scheme}://${url.host}:${url.port}"
    private fun grantKey(file: File, space: Int) = if (space==0) file.name else "$space/${file.name}"
    private fun grants(a: BrowserActivity,file: File,space: Int) =
        a.getSharedPreferences("extension_grants",0).getStringSet(grantKey(file,space), emptySet()).orEmpty()

    fun applyTo(a: BrowserActivity, tab: BrowserTab) {
        if (tab.incognito || tab.isHome || !a.prefs.javascript) return
        val url = tab.url.toHttpUrlOrNull() ?: return
        val target = tab.url
        a.lifecycleScope.launch {
            val scripts = withContext(Dispatchers.IO) {
                installed(a).flatMap { (f,ext) ->
                    if (origin(url) in grants(a,f,tab.space)) runCatching { code(ext,url) }.getOrDefault(emptyList()) else emptyList()
                }
            }
            if (tab.webView?.url == target) scripts.forEach { script ->
                tab.evaluate("(function(){if(location.href!==${Scripts.jsString(target)})return;\n$script\n})();")
            }
        }
    }

    fun show(a: BrowserActivity) {
        SheetKit.create(a,"Tiện ích mở rộng") { box, dialog ->
            val target = a.currentTab()?.url?.toHttpUrlOrNull()
            val tab=a.currentTab()
            val space=tab?.space ?: 0
            box.addView(a.label("${Profiles.title(space)}  ·  ${tab?.blocked?.size ?: 0} mục đã chặn",13f,com.leha.nova.R.color.nova_text_secondary))
            val rows = mutableListOf<android.widget.LinearLayout>()
            var count = 0
            fun tile(icon: Int,title: String,color: String,run: () -> Unit) {
                if (count++%4==0) rows.add(a.row().also { box.addView(it) })
                val tile=android.widget.LinearLayout(a).apply {
                    orientation=android.widget.LinearLayout.VERTICAL
                    gravity=android.view.Gravity.CENTER_HORIZONTAL
                    setPadding(0,12.dp,0,2.dp)
                    action { dialog.dismiss(); run() }
                    val image=android.widget.ImageView(a).apply {
                        setImageResource(icon)
                        background=com.leha.nova.core.roundedBg(android.graphics.Color.parseColor(color),16)
                        setColorFilter(android.graphics.Color.WHITE)
                        scaleType=android.widget.ImageView.ScaleType.CENTER
                    }
                    addView(image,android.widget.LinearLayout.LayoutParams(46.dp,46.dp))
                    addView(a.label(title,12f).apply {
                        gravity=android.view.Gravity.CENTER
                        maxLines=2
                        setPadding(0,5.dp,0,0)
                    })
                }
                rows.last().addView(tile,fill())
            }
            tile(R.drawable.ic_shieldline,"Chặn QC","#287449") { AdblockSheets.showSite(a) }
            tile(R.drawable.ic_speed,"Tốc độ","#087789") { MenuSheet.showSpeed(a) }
            tile(R.drawable.ic_photo,"Hình ảnh","#3275cc") { com.leha.nova.tools.PageTools.saveImages(a) }
            tile(R.drawable.ic_clipfilm,"Video","#d1474e") { MediaSheet.show(a) }
            tile(R.drawable.ic_translate,"Dịch","#138471") { com.leha.nova.tools.PageTools.translate(a) }
            tile(R.drawable.ic_volume,"Đọc to","#943ea4") { com.leha.nova.tools.ReadAloud.start(a) }
            tile(R.drawable.ic_watch,"Hẹn giờ","#bc6819") { MenuSheet.showTimer(a) }
            tile(R.drawable.ic_printer,"Lưu PDF","#ac3d52") { com.leha.nova.tools.PageTools.printPdf(a) }
            tile(R.drawable.ic_profile,"Hồ sơ","#7845ac") { Profiles.show(a) }
            tile(R.drawable.ic_zoom,"Thu phóng","#246a89") { MenuSheet.showZoom(a) }
            tile(R.drawable.ic_note,"Ghi chú","#056952") { Notes.show(a) }
            tile(R.drawable.ic_magic,"Gemini","#4763ad") { com.leha.nova.ai.AiSheet.show(a) }
            box.addView(SheetKit.button(a,"Nhập tiện ích ZIP",true) {
                a.pickDocument(arrayOf("*/*")) { uri ->
                    a.lifecycleScope.launch {
                        val pkg = runCatching { withContext(Dispatchers.IO) {
                            parse(a.contentResolver.openInputStream(uri)!!)
                        } }.getOrElse { a.toast("ZIP không tương thích hoặc lớn hơn 4 MB khi giải nén"); return@launch }
                        SheetKit.confirm(a,pkg.getString("name"),"Chỉ cài từ nguồn tin cậy. Tiện ích bị tắt sau khi cài.","Cài đặt") {
                            a.lifecycleScope.launch {
                                withContext(Dispatchers.IO) { File(dir(a),UUID.randomUUID().toString()).writeText(pkg.toString()) }
                                dialog.dismiss(); show(a)
                            }
                        }
                    }
                }
            })
            a.lifecycleScope.launch {
                val list = withContext(Dispatchers.IO) { installed(a) }
                for ((file,ext) in list) {
                    val name = ext.optString("name")
                    box.addView(SheetKit.sectionLabel(a,"$name   ·   ${ext.optString("version")}"))
                    val domains = grants(a,file,space)
                    fun set(value: Set<String>) {
                        a.getSharedPreferences("extension_grants",0).edit().putStringSet(grantKey(file,space),value).apply()
                        dialog.dismiss(); a.currentTab()?.reload()
                    }
                    if (target != null && origin(target) !in domains && runCatching { code(ext,target).isNotEmpty() }.getOrDefault(false)) {
                        box.addView(SheetKit.button(a,"Bật cho ${target.host}") {
                            SheetKit.confirm(a,"Cho phép $name?", "Tiện ích có thể đọc và thay đổi nội dung trang trên ${origin(target)}. Chỉ tiếp tục khi tin cậy mã nguồn.","Cho phép") {
                                set(domains + origin(target))
                            }
                        })
                    } else if (domains.isEmpty()) box.addView(TextView(a).apply { text = "Mở trang phù hợp để cấp quyền" })
                    domains.forEach { site -> box.addView(SheetKit.button(a,"Tắt cho $site") { set(domains - site) }) }
                    box.addView(SheetKit.button(a,"Gỡ tiện ích") {
                        SheetKit.confirm(a,"Gỡ $name?",null,"Gỡ") { file.delete(); set(emptySet()) }
                    })
                }
            }
        }
    }
}
