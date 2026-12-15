package com.leha.nova.ai

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class Assistant(private val apiKey: String, private val model: String, private val effort: String) {
    data class Turn(val user: Boolean, val text: String)
    sealed class Result {
        data class Done(val text: String) : Result()
        data class Refused(val text: String) : Result()
        data class Error(val message: String) : Result()
    }
    companion object {
        private val client = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false).build()
    }

    private fun content(text: String) = JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    fun stream(system: String, history: List<Turn>, onDelta: (String) -> Unit, cancelled: () -> Boolean): Result {
        return try {
            require(model.matches(Regex("gemini-[A-Za-z0-9.-]+"))) { "Kiểm tra tên mô hình Gemini" }
            val turns = JSONArray()
            history.forEach { turns.put(content(it.text).put("role", if (it.user) "user" else "model")) }
            val body = JSONObject().put("systemInstruction", content(system)).put("contents", turns)
            val budget = when (effort) { "low" -> 512; "high" -> 8192; else -> 2048 }
            if (model.startsWith("gemini-2.5")) body.put("generationConfig",
                JSONObject().put("thinkingConfig", JSONObject().put("thinkingBudget", budget)))
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse")
                .header("x-goog-api-key", apiKey.trim())
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return Result.Error(when(response.code) {
                    400, 401, 403 -> "Kiểm tra khóa API, quyền và mô hình Gemini."
                    429 -> "Đã hết hạn mức Gemini. Hãy thử lại sau."
                    else -> "Gemini HTTP ${response.code}"
                })
                val source = response.body!!.source()
                val out = StringBuilder()
                while (!cancelled()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val chunk = JSONObject(line.drop(5).trim())
                    val parts = chunk.optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                    for (i in 0 until parts.length()) {
                        val part = parts.getJSONObject(i)
                        if (!part.optBoolean("thought")) {
                            val delta = part.optString("text")
                            out.append(delta)
                            onDelta(delta)
                        }
                    }
                }
                if (out.isEmpty()) Result.Refused("") else Result.Done(out.toString())
            }
        } catch (_: Exception) { Result.Error("Không nhận được phản hồi. Kiểm tra mạng, khóa API và tên mô hình.") }
    }
}
