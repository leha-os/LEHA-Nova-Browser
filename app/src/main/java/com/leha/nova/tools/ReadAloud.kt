/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.tools

import android.annotation.SuppressLint
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.Scripts
import com.leha.nova.core.dp
import com.leha.nova.core.fadeUpIn
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.ui.SheetKit
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

/**
 * Reads the page aloud with the system TTS engine. Picks a voice matching the page language,
 * highlights and scrolls to the paragraph being read.
 */
@SuppressLint("StaticFieldLeak")
object ReadAloud {
    private var tts: TextToSpeech? = null
    private var chunks: List<Pair<Int, String>> = emptyList()
    private var index = 0
    private var playing = false
    private var rate = 1f
    private var panel: LinearLayout? = null
    private var status: TextView? = null
    private var playBtn: TextView? = null
    private var activity: BrowserActivity? = null
    private var tab: BrowserTab? = null

    fun start(a: BrowserActivity) {
        val t = a.currentTab() ?: return
        if (t.isHome) return
        stop()
        activity = a
        tab = t
        t.evaluate(Scripts.get(a, "ttstext.js")) { raw ->
            val json = runCatching { JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull()
            if (json.isNullOrEmpty()) { a.toast(R.string.reader_failed); return@evaluate }
            val o = JSONObject(json)
            val arr = o.getJSONArray("blocks")
            val list = ArrayList<Pair<Int, String>>()
            for (i in 0 until arr.length()) {
                split(arr.getString(i)).forEach { list += i to it }
            }
            if (list.isEmpty()) { a.toast(R.string.reader_failed); return@evaluate }
            chunks = list
            index = 0
            val lang = o.optString("lang")
            tts = TextToSpeech(a.applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) { a.runOnUiThread { a.toast(R.string.tts_unavailable) }; return@TextToSpeech }
                a.runOnUiThread { configure(lang); showPanel(a); play() }
            }
        }
    }

    private fun split(text: String): List<String> {
        val max = 3500
        if (text.length <= max) return listOf(text)
        val out = ArrayList<String>()
        val sb = StringBuilder()
        text.split(Regex("(?<=[.!?。！？])\\s+")).forEach { s ->
            if (sb.length + s.length > max && sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
            sb.append(s).append(' ')
        }
        if (sb.isNotBlank()) out += sb.toString()
        return out
    }

    private fun configure(pageLang: String) {
        val engine = tts ?: return
        val locale = pageLang.takeIf { it.isNotBlank() }?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
        if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) engine.language = locale
        val best: Voice? = runCatching {
            engine.voices?.filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
                ?.maxByOrNull { it.quality }
        }.getOrNull()
        best?.let { engine.voice = it }
        engine.setSpeechRate(rate)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {
                val i = id.toIntOrNull() ?: return
                activity?.runOnUiThread {
                    tab?.evaluate("${Scripts.get(activity!!, "tts.js")}(${chunks[i].first})")
                    status?.text = "${chunks[i].first + 1}/${chunks.last().first + 1}"
                }
            }

            override fun onDone(id: String) {
                val i = id.toIntOrNull() ?: return
                if (i >= chunks.size - 1) activity?.runOnUiThread { stop() } else index = i + 1
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String) {}
        })
    }

    private fun play() {
        val engine = tts ?: return
        playing = true
        playBtn?.text = "⏸"
        engine.stop()
        for (i in index until chunks.size) {
            engine.speak(chunks[i].second, if (i == index) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, i.toString())
        }
    }

    private fun pause() {
        playing = false
        playBtn?.text = "▶"
        tts?.stop()
    }

    private fun jump(delta: Int) {
        val curBlock = chunks.getOrNull(index)?.first ?: 0
        val target = (curBlock + delta).coerceAtLeast(0)
        index = chunks.indexOfFirst { it.first >= target }.takeIf { it >= 0 } ?: (chunks.size - 1)
        if (playing) play()
    }

    fun stop() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        playing = false
        tab?.evaluate("${activity?.let { Scripts.get(it, "tts.js") } ?: "(function(){})"}(-1)")
        panel?.let { p -> (p.parent as? android.view.ViewGroup)?.removeView(p) }
        panel = null
    }

    private fun showPanel(a: BrowserActivity) {
        val p = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10.dp, 6.dp, 10.dp, 6.dp)
            setBackgroundColor(a.themeColor(com.google.android.material.R.attr.colorSurfaceVariant))
            elevation = 10f
        }
        fun btn(text: String, onClick: () -> Unit) = SheetKit.button(a, text) { onClick() }.also {
            p.addView(it, LinearLayout.LayoutParams(0, 48.dp, 1f).apply { marginEnd = 4.dp })
        }
        status = TextView(a).apply { textSize = 13f; text = "🔊" }
        p.addView(status, LinearLayout.LayoutParams(60.dp, 48.dp).apply { gravity = Gravity.CENTER_VERTICAL })
        btn("⏮") { jump(-1) }
        playBtn = btn("⏸") { if (playing) pause() else play() }
        btn("⏭") { jump(1) }
        btn("${rate}x") {}.also { b ->
            b.setOnClickListener {
                val rates = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                rate = rates[(rates.indexOf(rate) + 1) % rates.size]
                b.text = "${rate}x"
                tts?.setSpeechRate(rate)
                if (playing) play()
            }
        }
        btn("✕") { stop() }
        a.addOverlay(p)
        p.fadeUpIn()
        panel = p
    }

}
