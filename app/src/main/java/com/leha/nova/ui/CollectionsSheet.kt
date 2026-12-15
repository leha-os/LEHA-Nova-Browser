package com.leha.nova.ui

import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.leha.nova.BrowserActivity
import com.leha.nova.core.*
import com.leha.nova.data.Library.Page
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object CollectionsSheet {
    fun edit(a: BrowserActivity, existing: Page? = null, folder: String = "", after: () -> Unit = {}) {
        val tab = a.currentTab()
        val fields = listOf(
            Triple("Tiêu đề", existing?.title ?: tab?.displayTitle.orEmpty(), false),
            Triple("Địa chỉ trang", existing?.url ?: tab?.url?.takeIf { !tab.isHome }.orEmpty(), false),
            Triple("Thư mục", existing?.folder ?: folder, false),
            Triple("Thẻ, cách nhau bằng dấu phẩy", existing?.tags.orEmpty(), false),
            Triple("Ghi chú", existing?.note.orEmpty(), true)
        )
        SheetKit.inputDialog(a, "Lưu vào bộ sưu tập", fields) { v ->
            val link = v[1].trim().toHttpUrlOrNull() ?: return@inputDialog a.toast("Cần địa chỉ http hoặc https")
            val page = Page().apply {
                id = existing?.id ?: 0L
                title = v[0].trim().ifBlank { link.host }
                url = link.toString()
                this.folder = v[2].trim()
                tags = v[3].split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
                note = v[4]
                changed = System.currentTimeMillis()
            }
            a.lifecycleScope.launch {
                withContext(Dispatchers.IO) { a.app.library.pages().save(page) }
                a.toast("Đã lưu trang")
                a.home.renderAll()
                after()
            }
        }
    }

    fun show(a: BrowserActivity, start: String? = null) {
        SheetKit.create(a, "Bộ sưu tập") { content, dialog ->
            val search = EditText(a).apply { hint = "Tìm trang, ghi chú hoặc #thẻ"; setSingleLine() }
            content.addView(search)
            val folders = SheetKit.row(a)
            content.addView(HorizontalScrollView(a).apply { addView(folders) })
            var selected = start
            val add = SheetKit.button(a, "Lưu trang hiện tại", true) {}
            content.addView(add)
            val rows = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(rows)
            var pages = listOf<Page>()
            fun display() {
                rows.removeAllViews()
                val query = search.text.toString().trim()
                val entries = pages.filter { p ->
                    (selected == null || selected == p.folder) &&
                        if (query.startsWith("#")) p.tags.split(", ").any { it.equals(query.drop(1), true) }
                        else listOf(p.title,p.url,p.tags,p.note,p.folder).any { it.contains(query,true) }
                }
                rows.addView(SheetKit.sectionLabel(a, "${selected ?: "Tất cả"}   ·   ${entries.size} trang"))
                entries.forEach { page ->
                    val info = listOf(page.folder, UrlUtils.host(page.url), page.tags.split(", ").filter { it.isNotBlank() }
                        .joinToString(" ") { "#$it" },page.note).filter { it.isNotBlank() }.joinToString("  ·  ")
                    rows.addView(a.twoLineItem(page.title, info, 8).apply {
                        setOnClickListener {
                            SheetKit.create(a, page.title) { box, d ->
                                box.addView(TextView(a).apply { text = page.url + "\n\n" + page.note; setTextIsSelectable(true) })
                                page.tags.split(", ").filter { it.isNotBlank() }.forEach { tag ->
                                    box.addView(SheetKit.button(a, "#$tag") { d.dismiss(); search.setText("#$tag") })
                                }
                                box.addView(SheetKit.button(a,"Mở trang",true) { d.dismiss(); dialog.dismiss(); a.load(page.url) })
                                box.addView(SheetKit.button(a,"Sửa và chuyển thư mục") {
                                    d.dismiss(); edit(a,page) { dialog.dismiss(); show(a) }
                                })
                                box.addView(SheetKit.button(a,"Xóa") {
                                    SheetKit.confirm(a,"Xóa trang đã lưu?",page.title,"Xóa") {
                                        a.lifecycleScope.launch {
                                            withContext(Dispatchers.IO) { a.app.library.pages().remove(page) }
                                            d.dismiss(); dialog.dismiss(); a.home.renderAll(); show(a)
                                        }
                                    }
                                })
                            }
                        }
                    })
                }
            }
            add.setOnClickListener { edit(a,folder = selected.orEmpty()) { dialog.dismiss(); show(a) } }
            search.doAfterTextChanged { display() }
            a.lifecycleScope.launch {
                pages = withContext(Dispatchers.IO) { a.app.library.pages().all() }
                (listOf<String?>(null) + pages.map { it.folder }.distinct()).forEach { name ->
                    folders.addView(SheetKit.button(a, name?.ifEmpty { "Chưa phân loại" } ?: "Tất cả") {
                        selected = name; display()
                    })
                }
                display()
            }
        }
    }
}
