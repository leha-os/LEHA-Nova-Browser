/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.data

import org.json.JSONArray
import org.json.JSONObject

interface JsonModel { fun toJson(): JSONObject }

data class Bookmark(
    val id: Long,
    var title: String,
    var url: String,
    var parentId: Long = 0,
    val isFolder: Boolean = false,
    var order: Int = 0,
    val created: Long = System.currentTimeMillis(),
    val space: Int = 0,
) : JsonModel {
    override fun toJson() = JSONObject().put("id", id).put("title", title).put("url", url)
        .put("parent", parentId).put("folder", isFolder).put("order", order).put("created", created).put("space",space)

    companion object {
        fun from(o: JSONObject) = Bookmark(
            o.getLong("id"), o.optString("title"), o.optString("url"), o.optLong("parent"),
            o.optBoolean("folder"), o.optInt("order"), o.optLong("created"),o.optInt("space")
        )
    }
}

data class HistoryEntry(val url: String, var title: String, var time: Long, val space: Int = 0) : JsonModel {
    override fun toJson() = JSONObject().put("url", url).put("title", title).put("time", time).put("space",space)

    companion object {
        fun from(o: JSONObject) = HistoryEntry(o.getString("url"), o.optString("title"), o.optLong("time"),o.optInt("space"))
    }
}

data class Shortcut(val id: Long, var title: String, var url: String, var order: Int = 0, var folder: String = "") : JsonModel {
    override fun toJson() = JSONObject().put("id", id).put("title", title).put("url", url).put("order", order).put("folder",folder)

    companion object {
        fun from(o: JSONObject) = Shortcut(o.getLong("id"), o.optString("title"), o.optString("url"), o.optInt("order"), o.optString("folder"))
    }
}

data class TabPair(val id: Long, val title: String, val left: String, val right: String, val vertical: Boolean = true, val ratio: Float = 0.5f) : JsonModel {
    override fun toJson() = JSONObject().put("id", id).put("title", title).put("left", left)
        .put("right", right).put("vertical", vertical).put("ratio",ratio.toDouble())

    companion object {
        fun from(o: JSONObject) = TabPair(
            o.getLong("id"), o.optString("title"), o.optString("left"), o.optString("right"), o.optBoolean("vertical", true), o.optDouble("ratio",0.5).toFloat().coerceIn(0.15f,0.85f)
        )
    }
}

data class Note(val id: Long, var text: String, var time: Long, var styles: String = "[]", var files: String = "[]", val title: String = "") : JsonModel {
    override fun toJson() = JSONObject().put("id", id).put("text", text).put("time", time).put("styles",styles).put("files",files).put("title",title)

    companion object {
        fun from(o: JSONObject) = Note(o.getLong("id"), o.optString("text"), o.optLong("time"), o.optString("styles","[]"), o.optString("files","[]"),o.optString("title"))
    }
}

data class ProxyProfile(
    val id: Long,
    var name: String,
    var type: String,
    var host: String,
    var port: Int,
    var username: String = "",
    var password: String = "",
) : JsonModel {
    val hasAuth get() = username.isNotEmpty()
    val label get() = "$name ($type $host:$port)"
    val key get() = "$type|$host|$port|$username|$password"

    override fun toJson() = JSONObject().put("id", id).put("name", name).put("type", type).put("host", host)
        .put("port", port).put("user", username).put("pass", password)

    companion object {
        const val HTTP = "HTTP"
        const val HTTPS = "HTTPS"
        const val SOCKS5 = "SOCKS5"

        fun from(o: JSONObject) = ProxyProfile(
            o.getLong("id"), o.optString("name"), o.optString("type", HTTP), o.optString("host"),
            o.optInt("port"), o.optString("user"), o.optString("pass")
        )

        /** Parses "host:port", "host:port:user:pass", "user:pass@host:port" or "socks5://user:pass@host:port". */
        fun parse(id: Long, raw: String, name: String? = null): ProxyProfile? {
            var text = raw.trim()
            if (text.isEmpty()) return null
            var type = HTTP
            val scheme = text.substringBefore("://", "")
            if (scheme.isNotEmpty()) {
                type = when (scheme.lowercase()) {
                    "socks5", "socks", "socks5h" -> SOCKS5
                    "https" -> HTTPS
                    else -> HTTP
                }
                text = text.substringAfter("://")
            }
            var user = ""
            var pass = ""
            if (text.contains('@')) {
                val cred = text.substringBefore('@')
                user = cred.substringBefore(':')
                pass = cred.substringAfter(':', "")
                text = text.substringAfter('@')
            }
            val parts = text.split(':')
            if (parts.size < 2) return null
            val host = parts[0]
            val port = parts[1].toIntOrNull() ?: return null
            if (parts.size >= 4 && user.isEmpty()) {
                user = parts[2]
                pass = parts[3]
            }
            return ProxyProfile(id, name ?: "$host:$port", type, host, port, user, pass)
        }
    }
}

data class DownloadEntry(
    val id: Long,
    val name: String,
    val url: String,
    var uri: String,
    val time: Long,
    var size: Long,
    val systemId: Long = -1,
    var status: String = "done",
) : JsonModel {
    override fun toJson() = JSONObject().put("id", id).put("name", name).put("url", url).put("uri", uri)
        .put("time", time).put("size", size).put("sys", systemId).put("status", status)

    companion object {
        fun from(o: JSONObject) = DownloadEntry(
            o.getLong("id"), o.optString("name"), o.optString("url"), o.optString("uri"),
            o.optLong("time"), o.optLong("size"), o.optLong("sys", -1), o.optString("status", "done")
        )
    }
}

/** Per-site overrides keyed by host. */
data class SiteSettings(
    val host: String,
    var adblockOff: Boolean = false,
    var keepLight: Boolean = false,
    var ua: String = "",
    var speed: Float = 0f,
    var zoom: Int = 100,
) : JsonModel {
    val isDefault get() = !adblockOff && !keepLight && ua.isEmpty() && speed == 0f && zoom == 100
    override fun toJson() = JSONObject().put("host", host).put("adOff", adblockOff).put("light", keepLight)
        .put("ua", ua).put("speed", speed.toDouble()).put("zoom",zoom)

    companion object {
        fun from(o: JSONObject) = SiteSettings(
            o.getString("host"), o.optBoolean("adOff"), o.optBoolean("light"), o.optString("ua"),
            o.optDouble("speed", 0.0).toFloat(), o.optInt("zoom",100).coerceIn(50,250)
        )
    }
}

fun <T : JsonModel> List<T>.toJsonArray(): JSONArray = JSONArray().also { a -> forEach { a.put(it.toJson()) } }

inline fun <T> JSONArray.mapObjects(block: (JSONObject) -> T): MutableList<T> {
    val out = ArrayList<T>(length())
    for (i in 0 until length()) optJSONObject(i)?.let { runCatching { out += block(it) } }
    return out
}
