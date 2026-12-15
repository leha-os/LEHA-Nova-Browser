package com.leha.nova.data

import android.net.Uri
import com.leha.nova.NovaApp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.*

object Backup {
    private val directories = listOf("attachments","extensions","filters")
    private val validName = Regex("(attachments|extensions)/[0-9a-f-]{36}|filters/[a-zA-Z0-9_-]+[.]txt")
    private fun encode(page: Library.Page) = JSONObject().put("id",page.id).put("title",page.title)
        .put("url",page.url).put("folder",page.folder).put("tags",page.tags)
        .put("note",page.note).put("changed",page.changed)

    suspend fun export(app: NovaApp, uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val root = withContext(Dispatchers.Main) { app.store.exportAll(app.prefs) }
        val pages = JSONArray()
        app.library.pages().all().forEach { pages.put(encode(it)) }
        root.put("format",2).put("collections",pages)
        app.contentResolver.openOutputStream(uri,"w")!!.buffered().use { dest ->
            ZipOutputStream(BackupCipher.encrypt(dest,password)).use { zip ->
                zip.putNextEntry(ZipEntry("nova.json"))
                zip.write(root.toString().toByteArray())
                zip.closeEntry()
                for (dir in directories) {
                    File(app.filesDir,dir).listFiles().orEmpty().filter { it.isFile }.forEach { file ->
                        val name = "$dir/${file.name}"
                        if (validName.matches(name)) {
                            zip.putNextEntry(ZipEntry(name))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
    }

    private fun unpack(app: NovaApp, uri: Uri, password: CharArray, stage: File): JSONObject {
        val archive = File(stage,"verified.zip")
        app.contentResolver.openInputStream(uri)!!.buffered().use { src ->
            if (password.isEmpty()) {
                val data = JSONObject(src.bufferedReader().readText())
                require(data.getInt("format") == 1)
                return data
            }
            archive.outputStream().use { BackupCipher.decrypt(src,it,password) }
        }
        directories.forEach { require(File(stage,it).mkdir()) }
        ZipFile(archive).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                val name = entry.name
                require(name == "nova.json" || validName.matches(name))
                val output = File(stage,name)
                require(output.createNewFile())
                zip.getInputStream(entry).use { src -> output.outputStream().use { src.copyTo(it) } }
            }
        }
        return JSONObject(File(stage,"nova.json").readText()).also { require(it.getInt("format") == 2) }
    }

    private fun checkData(root: JSONObject, stage: File) {
        require(root.getString("app") == "NovaLEHA")
        val modern = root.getInt("format") == 2
        for (key in listOf("bookmarks","history","shortcuts","pairs","notes","sites","proxies","abNetwork","abCss","abAllowed"))
            root.getJSONArray(key)
        val prefs = root.getJSONObject("settings")
        val booleans = setOf("downloads_wifi","downloads_subs","restore_tabs","open_background","bar_bottom","pull_refresh","swipe_tabs",
            "hide_bar_on_scroll","javascript","popups","third_party_cookies","data_saver","adblock",
            "yt_ad_skip","https_upgrade","block_external","block_apk","clear_on_exit","background_play",
            "auto_pip","warn_mobile","min_video_filter","isolate_panes","home_sc_collapsed","home_notes_collapsed")
        prefs.keys().forEach { key ->
            if (key !in Prefs.K.SECRET) {
                val value = prefs.get(key)
                when (key) {
                    in booleans -> require(value is Boolean)
                    "video_deny","profiles","filter_lists","toolbar_buttons","home_folders" -> require(value is JSONArray)
                    "blocked_total","filters_updated" -> require(value is Int || value is Long)
                    "text_zoom","menu_layout" -> require(value is Int)
                    else -> if (key.matches(Regex("workspace_[0-9]+_(text|zoom:.*)"))) require(value is Int)
                        else require(value is String)
                }
            }
        }
        if (modern) {
            root.getJSONArray("downloads")
            root.getJSONArray("collections")
            root.optJSONObject("session")?.let { session ->
                for (key in listOf("tabs","panes")) session.optJSONArray(key)?.let { array ->
                    for (i in 0 until array.length()) array.getJSONObject(i)
                }
            }
        }
        val notes = root.getJSONArray("notes")
        for (i in 0 until notes.length()) {
            val note = Note.from(notes.getJSONObject(i))
            if (!modern) { require(note.files == "[]" && note.styles == "[]"); continue }
            val styles = JSONArray(note.styles)
            for (k in 0 until styles.length()) {
                val mark = styles.getJSONArray(k)
                mark.getInt(0); mark.getInt(1); mark.getString(2)
            }
            val attachments = JSONArray(note.files)
            for (j in 0 until attachments.length()) {
                val item = attachments.getJSONObject(j)
                val id = item.getString("id")
                require(UUID.fromString(id).toString() == id && File(stage,"attachments/$id").isFile)
                item.getString("name"); item.getString("mime")
            }
        }
    }

    suspend fun restore(app: NovaApp, uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val stage = File(app.noBackupFilesDir,UUID.randomUUID().toString())
        require(stage.mkdir())
        try {
            val root = unpack(app,uri,password,stage)
            checkData(root,stage)
            val modern = root.getInt("format") == 2
            val pages = root.optJSONArray("collections") ?: JSONArray()
            val items = List(pages.length()) { i ->
                val p = pages.getJSONObject(i)
                Library.Page().apply {
                    id = p.getLong("id")
                    url = p.getString("url")
                    require(url.startsWith("https://") || url.startsWith("http://"))
                    title = p.getString("title"); folder = p.getString("folder")
                    tags = p.getString("tags"); note = p.getString("note"); changed = p.getLong("changed")
                }
            }
            withContext(NonCancellable) {
                if (modern) {
                    val moved = mutableListOf<String>()
                    try {
                        app.library.runInTransaction(Runnable {
                            val dao = app.library.pages()
                            dao.clear()
                            items.forEach { dao.save(it) }
                            directories.forEach { name ->
                                val current = File(app.filesDir,name)
                                if (current.exists()) check(current.renameTo(File(stage,"old-$name")))
                                moved += name
                                check(File(stage,name).renameTo(current))
                            }
                        })
                    } catch (e: Exception) {
                        moved.reversed().forEach { name ->
                            val current = File(app.filesDir,name)
                            current.renameTo(File(stage,name))
                            File(stage,"old-$name").renameTo(current)
                        }
                        throw e
                    }
                    app.getSharedPreferences("extension_grants",0).edit().clear().commit()
                }
                withContext(Dispatchers.Main) {
                    app.store.importAll(root,app.prefs)
                    app.restoredTabs = if (modern) root.optJSONObject("session") ?: JSONObject() else null
                }
                app.adBlocker.load()
            }
        } finally { stage.deleteRecursively() }
    }
}
