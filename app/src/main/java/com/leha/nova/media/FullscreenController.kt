/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.media

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.media.AudioManager
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.leha.nova.BrowserActivity
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.Scripts
import com.leha.nova.core.dp
import com.leha.nova.core.roundedBg
import kotlin.math.abs

/**
 * Fullscreen video host with gestures: pinch to zoom (1.0x–3.0x), horizontal swipe to seek,
 * vertical swipe on the left half for brightness and on the right half for volume.
 */
class FullscreenController(private val activity: BrowserActivity, private val root: FrameLayout) {
    private var container: FrameLayout? = null
    private var callback: WebChromeClient.CustomViewCallback? = null
    private var videoView: View? = null
    private var tab: BrowserTab? = null
    private var savedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private val hud = TextView(activity).apply {
        setTextColor(Color.WHITE)
        textSize = 18f
        setPadding(18.dp, 10.dp, 18.dp, 10.dp)
        background = roundedBg(0x99000000.toInt(), 14)
        visibility = View.GONE
    }
    val isShowing get() = container != null
    private var scale = 1f
    private var pip = false

    @SuppressLint("ClickableViewAccessibility")
    fun show(view: View, cb: WebChromeClient.CustomViewCallback, tab: BrowserTab?) {
        if (container != null) { cb.onCustomViewHidden(); return }
        this.tab = tab
        callback = cb
        videoView = view
        scale = 1f
        val c = FrameLayout(activity).apply { setBackgroundColor(Color.BLACK) }
        c.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val overlay = View(activity)
        c.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        c.addView(hud, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        installGestures(overlay, view)
        root.addView(c, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container = c
        savedOrientation = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    fun hide() {
        val c = container ?: return
        root.removeView(c)
        c.removeAllViews()
        container = null
        videoView = null
        callback?.onCustomViewHidden()
        callback = null
        activity.requestedOrientation = savedOrientation
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    fun setPipMode(enabled: Boolean) {
        pip = enabled
        hud.visibility = View.GONE
        videoView?.scaleX = if (enabled) 1f else scale
        videoView?.scaleY = if (enabled) 1f else scale
    }

    private fun showHud(text: String) {
        hud.text = text
        hud.visibility = View.VISIBLE
        hud.removeCallbacks(hideHud)
        hud.postDelayed(hideHud, 800)
    }

    private val hideHud = Runnable { hud.visibility = View.GONE }

    @SuppressLint("ClickableViewAccessibility")
    private fun installGestures(overlay: View, video: View) {
        val audio = activity.getSystemService(AudioManager::class.java)
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        var mode = 0 // 1 seek, 2 brightness, 3 volume
        var seekAccum = 0f
        var startVol = 0
        var startBright = 0.5f
        var accumY = 0f

        val scaleDetector = ScaleGestureDetector(activity, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                scale = (scale * d.scaleFactor).coerceIn(1f, 3f)
                video.scaleX = scale
                video.scaleY = scale
                showHud(String.format(java.util.Locale.US, "%.1fx", scale))
                return true
            }
        })
        fun seek(seconds: Int) {
            val p = activity.stream
            if (p != null) {
                if (p.isCurrentMediaItemSeekable) p.seekTo((p.currentPosition + seconds * 1000L).coerceAtLeast(0))
            } else tab?.evaluate("${Scripts.SEEK}($seconds)")
        }
        val gestures = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                mode = 0; seekAccum = 0f; accumY = 0f
                startVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                val lp = activity.window.attributes
                startBright = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val dir = if (e.x < overlay.width / 2f) -10 else 10
                seek(dir)
                showHud(if (dir < 0) "« 10s" else "10s »")
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // Forward taps to the player so its own controls keep working.
                video.dispatchTouchEvent(MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_DOWN })
                video.dispatchTouchEvent(MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_UP })
                return true
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                if (scaleDetector.isInProgress || e1 == null) return false
                if (mode == 0) {
                    mode = if (abs(e2.x - e1.x) > abs(e2.y - e1.y)) 1 else if (e1.x < overlay.width / 2f) 2 else 3
                }
                when (mode) {
                    1 -> {
                        seekAccum -= dx
                        val secs = (seekAccum / overlay.width * 120).toInt()
                        showHud((if (secs >= 0) "+" else "") + "${secs}s")
                    }
                    2 -> {
                        accumY += dy
                        val b = (startBright + accumY / overlay.height).coerceIn(0.02f, 1f)
                        val lp = activity.window.attributes
                        lp.screenBrightness = b
                        activity.window.attributes = lp
                        showHud("☀ ${(b * 100).toInt()}%")
                    }
                    3 -> {
                        accumY += dy
                        val v = (startVol + accumY / overlay.height * maxVol * 1.5f).toInt().coerceIn(0, maxVol)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                        showHud("🔊 ${v * 100 / maxVol.coerceAtLeast(1)}%")
                    }
                }
                return true
            }
        })
        overlay.setOnTouchListener { _, e ->
            if (pip) return@setOnTouchListener false
            scaleDetector.onTouchEvent(e)
            gestures.onTouchEvent(e)
            if (e.actionMasked == MotionEvent.ACTION_UP && mode == 1) {
                val secs = (seekAccum / overlay.width * 120).toInt()
                if (secs != 0) seek(secs)
                mode = 0
            }
            true
        }
    }
}
