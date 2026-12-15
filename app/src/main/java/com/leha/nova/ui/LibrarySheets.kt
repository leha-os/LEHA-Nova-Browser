/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.core.Fmt
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.copyToClipboard
import com.leha.nova.core.dp
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.core.twoLineItem
import com.leha.nova.data.Bookmark
import java.io.File

object LibrarySheets {

    // ---- Bookmarks ----------------------------------------------------------------------------

    fun addBookmarkDialog(a: BrowserActivity, title: String, url: String) {
        val existing = a.store.localBookmarks.firstOrNull { !it.isFolder && it.url == url }
        if (existing != null) {
            MaterialAlertDialogBuilder(a).setTitle(R.string.bookmark_exists).setMessage(existing.title)
                .setPositiveButton(R.string.remove_bookmark) { _, _ -> a.store.removeBookmark(existing); a.toast(R.string.removed) }
                .setNegativeButton(R.string.edit) { _, _ -> editBookmark(a, existing) {} }
                .setNeutralButton(R.string.cancel, null).show()
            return
        }
        SheetKit.inputDialog(a, a.getString(R.string.add_bookmark), listOf(
            Triple(a.getString(R.string.title), title, false), Triple(a.getString(R.string.url), url, false),
        )) { v ->
            val folders = a.store.localBookmarks.filter { it.isFolder }
            if (folders.isEmpty()) {
                a.store.addBookmark(v[0], v[1]); a.toast(R.string.bookmark_added)
            } else {
                val names = listOf(a.getString(R.string.bookmarks_root)) + folders.map { it.title }
                MaterialAlertDialogBuilder(a).setTitle(R.string.choose_folder).setItems(names.toTypedArray()) { _, w ->
                    a.store.addBookmark(v[0], v[1], if (w == 0) 0 else folders[w - 1].id); a.toast(R.string.bookmark_added)
                }.show()
            }
        }
    }

    private fun editBookmark(a: BrowserActivity, b: Bookmark, done: () -> Unit) {
        val fields = if (b.isFolder) listOf(Triple(a.getString(R.string.title), b.title, false))
        else listOf(Triple(a.getString(R.string.title), b.title, false), Triple(a.getString(R.string.url), b.url, false))
        SheetKit.inputDialog(a, a.getString(R.string.edit), fields) { v ->
            b.title = v[0].ifBlank { b.title }
            if (!b.isFolder) b.url = v[1].ifBlank { b.url }
            a.store.saveBookmarks()
            done()
        }
    }

    fun bookmarks(a: BrowserActivity, folder: Long = 0, arrange: Boolean = false) {
        val path = ArrayList<Bookmark>()
        var f = folder
        while (f != 0L) {
            val node = a.store.localBookmarks.firstOrNull { it.id == f } ?: break
            path.add(0, node); f = node.parentId
        }
        SheetKit.create(a, a.getString(R.string.bookmarks), fullHeight = true) { content, dialog ->
            val crumbs = TextView(a).apply {
                text = (listOf(a.getString(R.string.bookmarks_root)) + path.map { it.title }).joinToString("  ›  ")
                textSize = 13f
                setTextColor(a.themeColor(android.R.attr.textColorSecondary))
                setPadding(4.dp, 0, 4.dp, 8.dp)
                if (path.isNotEmpty()) setOnClickListener { dialog.dismiss(); bookmarks(a, path.last().parentId) }
            }
            content.addView(crumbs)
            val (til, search) = SheetKit.textField(a, a.getString(R.string.search))
            content.addView(til)
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)

            fun fill(query: String) {
                list.removeAllViews()
                val items = if (query.isBlank()) a.store.children(folder)
                else a.store.localBookmarks.filter { !it.isFolder && (it.title.contains(query, true) || it.url.contains(query, true)) }
                if (items.isEmpty()) list.addView(TextView(a).apply {
                    text = a.getString(R.string.empty); setPadding(4.dp, 16.dp, 4.dp, 16.dp)
                })
                items.forEachIndexed { idx, b ->
                    val row = a.twoLineItem((if (b.isFolder) "Thư mục · " else "") + b.title, if (b.isFolder) null else UrlUtils.shortDisplay(b.url), 4)
                    if (arrange && query.isBlank()) {
                        val ctl = SheetKit.row(a)
                        ctl.addView(row, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        ctl.addView(SheetKit.button(a, "Lên") { move(a, folder, idx, -1); fill("") }, LinearLayout.LayoutParams(52.dp, 48.dp))
                        ctl.addView(SheetKit.button(a, "Xuống") { move(a, folder, idx, 1); fill("") }, LinearLayout.LayoutParams(52.dp, 48.dp))
                        list.addView(ctl)
                        return@forEachIndexed
                    }
                    row.setOnClickListener {
                        dialog.dismiss()
                        if (b.isFolder) bookmarks(a, b.id) else a.load(b.url)
                    }
                    row.setOnLongClickListener {
                        val opts = mutableListOf(a.getString(R.string.edit), a.getString(R.string.move_to), a.getString(R.string.delete))
                        if (!b.isFolder) opts.addAll(0, listOf(a.getString(R.string.open_new_tab), a.getString(R.string.open_beside), a.getString(R.string.copy_link)))
                        MaterialAlertDialogBuilder(a).setTitle(b.title).setItems(opts.toTypedArray()) { _, w ->
                            when (opts[w]) {
                                a.getString(R.string.open_new_tab) -> { dialog.dismiss(); a.newTab(b.url) }
                                a.getString(R.string.open_beside) -> { dialog.dismiss(); a.openBeside(b.url) }
                                a.getString(R.string.copy_link) -> a.copyToClipboard(b.url)
                                a.getString(R.string.edit) -> editBookmark(a, b) { fill(search.text.toString()) }
                                a.getString(R.string.move_to) -> moveTo(a, b) { fill(search.text.toString()) }
                                a.getString(R.string.delete) -> { a.store.removeBookmark(b); fill(search.text.toString()) }
                            }
                        }.show()
                        true
                    }
                    list.addView(row)
                }
            }
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
            })
            fill("")
            content.addView(SheetKit.buttonGrid(a, 3, listOf(
                (a.getString(R.string.new_folder)) to { _ ->
                    SheetKit.inputDialog(a, a.getString(R.string.new_folder), listOf(Triple(a.getString(R.string.title), "", false))) { v ->
                        if (v[0].isNotBlank()) { a.store.addFolder(v[0], folder); fill("") }
                    }
                },
                (if (arrange) a.getString(R.string.done) else a.getString(R.string.arrange)) to { _ -> dialog.dismiss(); bookmarks(a, folder, !arrange) },
                a.getString(R.string.import_html) to { _ -> dialog.dismiss(); importHtml(a) },
                a.getString(R.string.export_html) to { _ -> exportHtml(a) },
            ), if (arrange) 1 else -1))
        }
    }

    private fun move(a: BrowserActivity, folder: Long, index: Int, dir: Int) {
        val items = a.store.children(folder).toMutableList()
        val target = index + dir
        if (target !in items.indices) return
        java.util.Collections.swap(items, index, target)
        items.forEachIndexed { i, b -> b.order = i }
        a.store.saveBookmarks()
    }

    private fun moveTo(a: BrowserActivity, b: Bookmark, done: () -> Unit) {
        val folders = a.store.localBookmarks.filter { it.isFolder && it.id != b.id }
        val names = listOf(a.getString(R.string.bookmarks_root)) + folders.map { it.title }
        MaterialAlertDialogBuilder(a).setTitle(R.string.move_to).setItems(names.toTypedArray()) { _, w ->
            b.parentId = if (w == 0) 0 else folders[w - 1].id
            a.store.saveBookmarks(); done()
        }.show()
    }

    private fun importHtml(a: BrowserActivity) {
        a.pickDocument(arrayOf("text/html", "text/*", "*/*")) { uri ->
            runCatching {
                val html = a.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                val n = BookmarkHtml.import(a.store, html)
                a.toast(a.getString(R.string.imported_n, n))
                bookmarks(a)
            }.onFailure { a.toast(it.message ?: "Error") }
        }
    }

    private fun exportHtml(a: BrowserActivity) {
        a.createDocument("nova_bookmarks_${Fmt.date(System.currentTimeMillis()).replace('/', '-')}.html") { uri ->
            runCatching {
                a.contentResolver.openOutputStream(uri)!!.use { it.write(BookmarkHtml.export(a.store).toByteArray()) }
                a.toast(R.string.exported)
            }.onFailure { a.toast(it.message ?: "Error") }
        }
    }

    // ---- History ------------------------------------------------------------------------------

    fun history(a: BrowserActivity) {
        SheetKit.create(a, a.getString(R.string.history), fullHeight = true) { content, dialog ->
            val (til, search) = SheetKit.textField(a, a.getString(R.string.search))
            content.addView(til)
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)
            fun fill(q: String) {
                list.removeAllViews()
                var lastDay = ""
                a.store.localHistory.asSequence()
                    .filter { q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true) }
                    .take(400).forEach { h ->
                        val day = Fmt.date(h.time)
                        if (day != lastDay) { lastDay = day; list.addView(SheetKit.sectionLabel(a, day)) }
                        val row = a.twoLineItem(h.title.ifBlank { h.url }, "${Fmt.dateTime(h.time).substringAfter(' ')} · ${UrlUtils.shortDisplay(h.url)}", 4)
                        row.setOnClickListener { dialog.dismiss(); a.load(h.url) }
                        row.setOnLongClickListener {
                            val opts = arrayOf(a.getString(R.string.open_new_tab), a.getString(R.string.open_beside), a.getString(R.string.copy_link), a.getString(R.string.delete))
                            MaterialAlertDialogBuilder(a).setItems(opts) { _, w ->
                                when (w) {
                                    0 -> { dialog.dismiss(); a.newTab(h.url) }
                                    1 -> { dialog.dismiss(); a.openBeside(h.url) }
                                    2 -> a.copyToClipboard(h.url)
                                    3 -> { a.store.removeHistory(h); fill(search.text.toString()) }
                                }
                            }.show()
                            true
                        }
                        list.addView(row)
                    }
                if (list.childCount == 0) list.addView(TextView(a).apply { text = a.getString(R.string.empty); setPadding(4.dp, 16.dp, 4.dp, 16.dp) })
            }
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
            })
            fill("")
            content.addView(SheetKit.button(a, a.getString(R.string.clear_history)) {
                SheetKit.confirm(a, a.getString(R.string.clear_history_q), null) {
                    a.store.clearHistory(); dialog.dismiss(); a.toast(R.string.history_cleared)
                }
            })
        }
    }

    // ---- Downloads ----------------------------------------------------------------------------

    fun downloads(a: BrowserActivity) {
        refreshStatuses(a)
        SheetKit.create(a, a.getString(R.string.downloads), fullHeight = true) { content, dialog ->
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list)
            fun fill() {
                list.removeAllViews()
                a.store.downloads.forEach { d ->
                    val status = when (d.status) {
                        "running" -> a.getString(R.string.dl_running)
                        "failed" -> a.getString(R.string.dl_failed)
                        else -> Fmt.size(d.size)
                    }
                    val row = a.twoLineItem(d.name, "${Fmt.dateTime(d.time)} · $status", 4)
                    row.setOnClickListener { openDownload(a, d.uri, d.name) }
                    row.setOnLongClickListener {
                        val opts = arrayOf(a.getString(R.string.open), a.getString(R.string.copy_link), a.getString(R.string.remove_from_list))
                        MaterialAlertDialogBuilder(a).setTitle(d.name).setItems(opts) { _, w ->
                            when (w) {
                                0 -> openDownload(a, d.uri, d.name)
                                1 -> a.copyToClipboard(d.url)
                                2 -> { a.store.downloads.remove(d); a.store.saveDownloads(); fill() }
                            }
                        }.show()
                        true
                    }
                    list.addView(row)
                }
                if (a.store.downloads.isEmpty()) list.addView(TextView(a).apply { text = a.getString(R.string.empty); setPadding(4.dp, 16.dp, 4.dp, 16.dp) })
            }
            fill()
            content.addView(SheetKit.button(a, a.getString(R.string.open_downloads_folder)) {
                runCatching { a.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
            })
        }
    }

    private fun refreshStatuses(a: BrowserActivity) {
        val dm = a.getSystemService(DownloadManager::class.java)
        var changed = false
        a.store.downloads.filter { it.systemId >= 0 && it.status == "running" }.forEach { d ->
            runCatching {
                dm.query(DownloadManager.Query().setFilterById(d.systemId)).use { c ->
                    if (c.moveToFirst()) {
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                d.status = "done"
                                d.size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                d.uri = dm.getUriForDownloadedFile(d.systemId)?.toString() ?: d.uri
                                changed = true
                            }
                            DownloadManager.STATUS_FAILED -> { d.status = "failed"; changed = true }
                        }
                    } else { d.status = "failed"; changed = true }
                }
            }
        }
        if (changed) a.store.saveDownloads()
    }

    fun openDownload(a: BrowserActivity, uriString: String, name: String) {
        if (uriString.isBlank()) { a.toast(R.string.dl_running); return }
        var uri = Uri.parse(uriString)
        if (uri.scheme == "file") uri = FileProvider.getUriForFile(a, a.packageName + ".files", File(uri.path!!))
        val mime = a.contentResolver.getType(uri)
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "")) ?: "*/*"
        try {
            a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: Exception) {
            a.toast(R.string.no_app_for_file)
        }
    }
}

/** Netscape bookmark file format used by Chrome, Edge and Firefox. */
object BookmarkHtml {
    fun import(store: com.leha.nova.data.Store, html: String): Int {
        val stack = ArrayDeque<Long>().apply { addLast(0L) }
        var pendingFolder: Long? = null
        var count = 0
        val token = Regex("(?is)<DT><H3[^>]*>(.*?)</H3>|<DT><A\\s+([^>]*)>(.*?)</A>|<DL>|</DL>")
        token.findAll(html).forEach { m ->
            val t = m.value
            when {
                t.startsWith("<DT><H3", true) -> pendingFolder = store.addFolder(unescape(m.groupValues[1]), stack.last()).id
                t.startsWith("<DT><A", true) -> {
                    val href = Regex("(?i)HREF=\"([^\"]*)\"").find(m.groupValues[2])?.groupValues?.get(1)
                    if (href != null && href.startsWith("http")) {
                        store.bookmarks += com.leha.nova.data.Bookmark(store.newId(), unescape(m.groupValues[3]).ifBlank { href }, href, stack.last(), false, count,space=store.activeSpace)
                        count++
                    }
                }
                t.equals("<DL>", true) -> { stack.addLast(pendingFolder ?: stack.last()); pendingFolder = null }
                t.equals("</DL>", true) -> if (stack.size > 1) stack.removeLast()
            }
        }
        store.saveBookmarks()
        return count
    }

    fun export(store: com.leha.nova.data.Store): String {
        val sb = StringBuilder("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>Bookmarks</TITLE>\n<H1>Nova LEHA Bookmarks</H1>\n<DL><p>\n")
        fun write(parent: Long, indent: String) {
            store.children(parent).forEach { b ->
                if (b.isFolder) {
                    sb.append("$indent<DT><H3>${escape(b.title)}</H3>\n$indent<DL><p>\n")
                    write(b.id, "$indent    ")
                    sb.append("$indent</DL><p>\n")
                } else sb.append("$indent<DT><A HREF=\"${escape(b.url)}\" ADD_DATE=\"${b.created / 1000}\">${escape(b.title)}</A>\n")
            }
        }
        write(0, "    ")
        return sb.append("</DL><p>\n").toString()
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").trim()
}
