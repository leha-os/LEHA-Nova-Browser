package com.leha.nova.ui

import android.content.Intent
import android.graphics.Typeface
import android.provider.OpenableColumns
import android.text.*
import android.text.style.*
import android.view.Gravity
import android.widget.*
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import android.view.View
import com.leha.nova.R
import com.leha.nova.BrowserActivity
import com.leha.nova.core.*
import com.leha.nova.data.Note
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object Notes {
    private fun span(kind: String): CharacterStyle? = when (kind) {
        "Đậm" -> StyleSpan(Typeface.BOLD)
        "Nghiêng" -> StyleSpan(Typeface.ITALIC)
        "Gạch chân" -> UnderlineSpan()
        "Gạch ngang" -> StrikethroughSpan()
        "Tiêu đề" -> RelativeSizeSpan(1.45f)
        "Nhỏ" -> RelativeSizeSpan(0.8f)
        "Tô sáng" -> BackgroundColorSpan(0x66ffbc00)
        "Xanh" -> ForegroundColorSpan(0xff3886ed.toInt())
        else -> null
    }
    private val kinds = listOf("Đậm","Nghiêng","Gạch chân","Gạch ngang","Tiêu đề","Nhỏ","Tô sáng","Xanh")
    private fun name(style: CharacterStyle) = when (style) {
        is StyleSpan -> if (style.style == Typeface.BOLD) "Đậm" else "Nghiêng"
        is UnderlineSpan -> "Gạch chân"
        is StrikethroughSpan -> "Gạch ngang"
        is RelativeSizeSpan -> if (style.sizeChange > 1) "Tiêu đề" else "Nhỏ"
        is BackgroundColorSpan -> "Tô sáng"
        is ForegroundColorSpan -> "Xanh"
        else -> ""
    }
    private fun applyStyle(text: Editable, from: Int, to: Int, kind: String) {
        if (from < 0 || to > text.length || from >= to) return
        fun add(k: String, l: Int, r: Int) {
            if (l < r) span(k)?.let { text.setSpan(it,l,r,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        var covered = false
        text.getSpans(from,to,CharacterStyle::class.java).forEach { s ->
            val k = name(s)
            if (k.isEmpty() || kind != "Xóa kiểu" && kind != k &&
                !(kind in listOf("Tiêu đề","Nhỏ") && s is RelativeSizeSpan)) return@forEach
            val l = text.getSpanStart(s)
            val r = text.getSpanEnd(s)
            if (l <= from && r >= to && k == kind) covered = true
            text.removeSpan(s)
            add(k,l,from)
            add(k,to,r)
        }
        if (!covered) add(kind,from,to)
    }

    fun show(a: BrowserActivity) {
        SheetKit.create(a,"Ghi chú") { box, dialog ->
            box.addView(SheetKit.button(a,"Viết ghi chú",true) { dialog.dismiss(); edit(a) })
            a.store.notes.sortedByDescending { it.time }.forEach { note ->
                box.addView(a.twoLineItem(note.title.ifBlank { note.text.take(90).ifBlank { "Tệp đính kèm" } },Fmt.date(note.time) + if (note.title.isNotBlank()) "   ·   " + note.text.take(80) else "").apply {
                    setOnClickListener { dialog.dismiss(); edit(a,note) }
                    setOnLongClickListener { delete(a,note) { dialog.dismiss(); show(a) }; true }
                })
            }
        }
    }

    private fun dir(a: BrowserActivity) = File(a.filesDir,"attachments").apply { mkdirs() }
    private fun files(note: Note?): MutableList<JSONObject> {
        val list = JSONArray(note?.files ?: "[]")
        return MutableList(list.length()) { list.getJSONObject(it) }
    }
    private fun local(a: BrowserActivity,o: JSONObject): File {
        val key = o.getString("id")
        require(UUID.fromString(key).toString() == key)
        return File(dir(a),key)
    }
    fun delete(a: BrowserActivity, note: Note, done: () -> Unit = {}) {
        SheetKit.confirm(a,"Xóa ghi chú và tệp đính kèm?",null,"Xóa") {
            a.store.notes.remove(note)
            a.store.saveNotes()
            files(note).forEach { local(a,it).delete() }
            a.home.renderAll()
            done()
        }
    }

    fun edit(a: BrowserActivity, note: Note? = null) {
        val dialog = android.app.Dialog(a, R.style.Theme_Nova_Editor)
        dialog.setCanceledOnTouchOutside(false)
        val window = dialog.window!!
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(a.ink(R.color.nova_surface))
        }
        ViewCompat.setOnApplyWindowInsetsListener(box) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.displayCutout())
            val margin = ((a.resources.configuration.screenWidthDp - 720)/2).coerceAtLeast(0).dp
            view.setPadding(safe.left+margin,safe.top,safe.right+margin,safe.bottom)
            insets
        }
        val title = EditText(a).apply {
            hint = "Tiêu đề"
            textSize = 26f
            setTextColor(a.ink(R.color.nova_text))
            setHintTextColor(a.ink(R.color.nova_text_secondary))
            typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL)
            letterSpacing = -0.02f
            setSingleLine()
            background = null
            isSaveEnabled = false
            setPadding(0,4.dp,0,6.dp)
            setText(note?.title.orEmpty())
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        }
        val metadata = a.label("",12f,R.color.nova_text_secondary)
        val body = object: androidx.appcompat.widget.AppCompatEditText(a) {
            var onSelection: (() -> Unit)? = null
            override fun onSelectionChanged(selStart: Int, selEnd: Int) {
                super.onSelectionChanged(selStart,selEnd)
                onSelection?.invoke()
            }
        }.apply {
            hint = "Bắt đầu viết…"
            textSize = 17f
            background = null
            isSaveEnabled = false
            setTextColor(a.ink(R.color.nova_text))
            setHintTextColor(a.ink(R.color.nova_text_secondary))
            setPadding(0,16.dp,0,16.dp)
            setLineSpacing(3.dp.toFloat(),1.18f)
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(note?.text.orEmpty())
        }
        title.setOnEditorActionListener { _, id, _ ->
            if (id == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) { body.requestFocus(); true } else false
        }
        val date = java.text.SimpleDateFormat("d 'tháng' M, yyyy   ·   HH:mm", java.util.Locale.US)
            .format(java.util.Date(note?.time ?: System.currentTimeMillis()))
        fun updateMetadata() {
            metadata.text = "$date     ·     ${body.length()} ký tự"
        }
        updateMetadata()
        val styles = JSONArray(note?.styles ?: "[]")
        for (i in 0 until styles.length()) {
            val item = styles.getJSONArray(i)
            applyStyle(body.text!!,item.getInt(0),item.getInt(1),item.getString(2))
        }
        val attached = files(note)
        val created = mutableListOf<File>()
        var dirty = false
        fun close() {
            if (!dirty) dialog.dismiss()
            else SheetKit.confirm(a,"Bỏ thay đổi?","Phần vừa chỉnh sửa sẽ không được lưu.","Bỏ thay đổi") { dialog.dismiss() }
        }

        dialog.setCancelable(false)
        val save = a.link("Lưu",true) {}
        box.addView(a.row().apply {
            setPadding(8.dp,10.dp,16.dp,10.dp)
            addView(a.link("Hủy") { close() },LinearLayout.LayoutParams(72.dp,-2))
            addView(a.label(if (note == null) "Ghi chú mới" else "Ghi chú",16f,medium=true).apply {
                gravity = Gravity.CENTER
            },fill())
            addView(save,LinearLayout.LayoutParams(72.dp,-2))
        })
        box.rule()
        val gallery = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val scrollContent = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22.dp,16.dp,22.dp,16.dp)
            addView(title)
            addView(metadata)
            addView(body,LinearLayout.LayoutParams(-1,-2))
            addView(gallery)
            addView(View(a).apply { setOnClickListener { body.requestFocus(); (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(body,0) } },LinearLayout.LayoutParams(-1,0,1f))
        }
        val scroller = ScrollView(a).apply { isFillViewport = true; addView(scrollContent) }
        box.addView(scroller,LinearLayout.LayoutParams(-1,0,1f))
        box.rule()
        val extra = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8.dp,4.dp,8.dp,4.dp)
            visibility = View.GONE
            setBackgroundColor(a.ink(R.color.nova_paper))
        }
        val tools = a.row().apply { setPadding(10.dp,6.dp,10.dp,6.dp) }
        val pending = mutableSetOf<String>()
        val buttons = mutableMapOf<String,TextView>()
        fun updateStyles() {
            val l = minOf(body.selectionStart,body.selectionEnd)
            val r = maxOf(body.selectionStart,body.selectionEnd)
            val text = body.text!!
            val selected = if (l >= 0 && r > l) text.getSpans(l,r,CharacterStyle::class.java)
                .filter { text.getSpanStart(it) <= l && text.getSpanEnd(it) >= r }.map { name(it) }.toSet() else pending
            buttons.forEach { (kind,b) ->
                val active = kind in selected
                b.isSelected = active
                b.background = roundedBg(if (active) a.ink(R.color.nova_primary_soft) else 0,9)
                b.setTextColor(a.ink(if (active) R.color.nova_primary else R.color.nova_text))
            }
        }
        fun apply(kind: String) {
            val l = minOf(body.selectionStart,body.selectionEnd)
            val r = maxOf(body.selectionStart,body.selectionEnd)
            if (l >= 0 && r > l) {
                applyStyle(body.text!!,l,r,kind)
                dirty = true
            } else {
                body.requestFocus()
                if (kind == "Xóa kiểu") pending.clear()
                else if (!pending.remove(kind)) {
                    if (kind == "Nhỏ") pending.remove("Tiêu đề")
                    if (kind == "Tiêu đề") pending.remove("Nhỏ")
                    pending.add(kind)
                }
            }
            updateStyles()
        }
        fun tool(kind: String, text: String, size: Float): TextView {
            val b = a.label(text,size).apply {
                gravity = Gravity.CENTER
                contentDescription = kind
                minHeight = 44.dp
                setOnClickListener { apply(kind) }
            }
            buttons[kind] = b
            return b
        }
        tools.addView(tool("Đậm","B",18f).apply { setTypeface(null,Typeface.BOLD) },fill())
        tools.addView(tool("Nghiêng","I",19f).apply { setTypeface(Typeface.SERIF,Typeface.BOLD_ITALIC) },fill())
        tools.addView(tool("Gạch chân","U",17f).apply { paint.isUnderlineText = true },fill())
        tools.addView(tool("Gạch ngang","S",17f).apply { paint.isStrikeThruText = true },fill())
        tools.addView(a.label("Aa",16f,medium=true).apply {
            gravity = Gravity.CENTER
            minHeight = 44.dp
            contentDescription = "Thêm định dạng"
            action {
                extra.visibility = if (extra.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                setTextColor(a.ink(if (extra.visibility == View.VISIBLE) R.color.nova_primary else R.color.nova_text))
            }
        },fill())
        val attach = a.icon(R.drawable.ic_clip,"Đính kèm tệp") {}
        val insert = a.icon(R.drawable.ic_photo,"Thêm ảnh",R.color.nova_primary) {}
        tools.addView(insert,fill())
        tools.addView(attach,fill())
        extra.addView(a.row().apply {
            for (kind in listOf("Tiêu đề","Nhỏ","Tô sáng","Xanh")) addView(tool(kind,kind,13f),fill())
        })
        extra.addView(a.row().apply {
            addView(tool("Xóa kiểu","Xóa kiểu",13f),fill())
            addView(a.link("Chèn liên kết trang") {
                val url = a.currentTab()?.url.orEmpty()
                if (!url.startsWith("http")) a.toast("Hãy mở một trang web trước.")
                else {
                    val offset = body.selectionEnd.takeIf { it >= 0 } ?: body.length()
                    body.text!!.insert(offset,url)
                    body.requestFocus()
                    body.setSelection(offset+url.length)
                }
            },LinearLayout.LayoutParams(0,-2,2f))
        })
        box.addView(extra)
        box.addView(tools)
        body.onSelection = { updateStyles() }
        title.doAfterTextChanged { dirty = true }
        body.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) { updateMetadata(); updateStyles() }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                dirty = true
                if (count <= 0 || pending.isEmpty()) return
                val text = body.text!!
                pending.forEach { kind ->
                    val last = text.getSpans(0,start,CharacterStyle::class.java).lastOrNull {
                        name(it) == kind && text.getSpanEnd(it) == start
                    }
                    val from = if (last == null) start else text.getSpanStart(last)
                    if (last != null) text.removeSpan(last)
                    applyStyle(text,from,start+count,kind)
                }
            }
        })
        dialog.setContentView(box)
        dialog.show()
        window.setLayout(-1,-1)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            dialog.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        }
        dialog.setOnKeyListener { _, key, event ->
            if (key != android.view.KeyEvent.KEYCODE_BACK) false
            else { if (event.action == android.view.KeyEvent.ACTION_UP) close(); true }
        }
        fun openFile(o: JSONObject) {
            runCatching {
                val uri = FileProvider.getUriForFile(a,a.packageName+".files",local(a,o),o.getString("name"))
                a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,o.getString("mime")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure { a.toast("Không thể mở tệp") }
        }
        lateinit var photos: PhotoGrid
        val docs = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        fun display(end: Boolean = false) {
            val (images,others) = attached.partition { it.getString("mime").startsWith("image/") }
            photos.render(images,end)
            docs.removeAllViews()
            others.forEach { o ->
                docs.addView(a.row().apply {
                    addView(a.icon(R.drawable.ic_clip,"Mở tệp") { openFile(o) },LinearLayout.LayoutParams(38.dp,46.dp))
                    addView(a.label(o.getString("name"),14f).apply {
                        minHeight = 46.dp
                        action { openFile(o) }
                    },fill())
                    addView(a.icon(R.drawable.ic_cross,"Gỡ tệp") { dirty=true; attached.remove(o); display() },LinearLayout.LayoutParams(42.dp,46.dp))
                })
            }
        }
        photos = PhotoGrid(a,{ local(a,it) },::openFile) { o ->
            dirty = true
            attached.remove(o)
            display()
        }
        gallery.addView(photos,LinearLayout.LayoutParams(-1,-2))
        gallery.addView(docs)
        dialog.setOnDismissListener { photos.stop(); created.forEach { it.delete() } }
        display()
        fun choose(type: String) {
            a.pickMany(arrayOf(type)) { uris ->
                if (!dialog.isShowing) return@pickMany
                fun busy(on: Boolean) {
                    listOf(attach,insert,save).forEach { it.isEnabled = !on; it.alpha = if (on) .4f else 1f }
                }
                busy(true)
                a.lifecycleScope.launch {
                    var failed = 0
                    try {
                        for ((idx,uri) in uris.withIndex()) {
                            if (!dialog.isShowing) break
                            metadata.text = "Đang thêm ${idx+1}/${uris.size}"
                            val file = File(dir(a),UUID.randomUUID().toString())
                            try {
                                val o = withContext(Dispatchers.IO) {
                                    val cr = a.contentResolver
                                    val label = cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                                        if (it.moveToFirst()) it.getString(0) else null
                                    } ?: "Tệp"
                                    cr.openInputStream(uri)!!.use { src -> file.outputStream().use { src.copyTo(it) } }
                                    val mime = cr.getType(uri) ?: android.webkit.MimeTypeMap.getSingleton()
                                        .getMimeTypeFromExtension(label.substringAfterLast('.').lowercase()) ?: "application/octet-stream"
                                    JSONObject().put("name",label).put("mime",mime).put("id",file.name)
                                }
                                if (dialog.isShowing) {
                                    dirty=true
                                    created.add(file)
                                    attached.add(o)
                                } else file.delete()
                            } catch (ex: CancellationException) { file.delete(); throw ex }
                            catch (_: Exception) { file.delete(); failed++ }
                        }
                        if (dialog.isShowing) {
                            if (failed > 0) a.toast("Không thể thêm $failed tệp")
                            display(true)
                            scroller.post { scroller.fullScroll(View.FOCUS_DOWN) }
                        }
                    } finally { busy(false); updateMetadata() }
                }
            }
        }
        insert.setOnClickListener { choose("image/*") }
        attach.setOnClickListener { choose("*/*") }
        save.setOnClickListener {
            val text = body.text!!
            if (text.isBlank() && title.text.isBlank() && attached.isEmpty()) return@setOnClickListener a.toast("Ghi chú trống")
            val marks = JSONArray()
            text.getSpans(0,text.length,CharacterStyle::class.java).forEach {
                if (name(it).isNotBlank()) marks.put(JSONArray().put(text.getSpanStart(it)).put(text.getSpanEnd(it)).put(name(it)))
            }
            val record = Note(note?.id ?: a.store.newId(),text.toString(),System.currentTimeMillis(),marks.toString(),JSONArray(attached).toString(),title.text.toString().trim())
            a.store.notes.removeAll { it.id == record.id }
            a.store.notes.add(record)
            a.store.saveNotes()
            val keep = attached.map { local(a,it) }.toSet()
            created.removeAll(keep)
            files(note).map { local(a,it) }.filterNot { it in keep }.forEach { it.delete() }
            a.home.renderAll()
            dialog.dismiss()
        }
    }
}
