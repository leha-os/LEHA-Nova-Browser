/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.core

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.core.content.ContextCompat
import com.leha.nova.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val Int.dp: Int get() = (this * Resources.getSystem().displayMetrics.density).roundToInt()
val Float.dp: Float get() = this * Resources.getSystem().displayMetrics.density

fun Context.toast(text: CharSequence, long: Boolean = false) =
    Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

fun Context.toast(resId: Int, long: Boolean = false) = toast(getString(resId), long)

fun Context.themeColor(@AttrRes attr: Int): Int {
    val tv = TypedValue()
    theme.resolveAttribute(attr, tv, true)
    return if (tv.resourceId != 0) ContextCompat.getColor(this, tv.resourceId) else tv.data
}

fun Context.copyToClipboard(text: String, label: String = "url") {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    toast(R.string.copied)
}

fun Activity.shareText(text: String, subject: String? = null) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
    }
    startActivity(Intent.createChooser(intent, null))
}

fun roundedBg(color: Int, radiusDp: Int = 14, strokeColor: Int = Color.TRANSPARENT, strokeDp: Int = 0) =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp.dp.toFloat()
        setColor(color)
        if (strokeDp > 0) setStroke(strokeDp.dp, strokeColor)
    }

/** Tactile press feedback (scale 0.96) using GPU-only properties. */
fun View.pressFeedback() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(120).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }
}

fun View.haptic() = performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

fun View.fadeUpIn() {
    if (Motion.reduced(context)) return
    alpha = 0f
    translationY = 6f.dp
    animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(Motion.ease).start()
}

object Motion {
    val ease = android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)
    fun reduced(ctx: Context): Boolean = try {
        android.provider.Settings.Global.getFloat(
            ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    } catch (_: Exception) { false }
}

object Fmt {
    private val date = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val dateTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
    fun date(ms: Long): String = date.format(Date(ms))
    fun dateTime(ms: Long): String = dateTime.format(Date(ms))
    fun size(bytes: Long): String = when {
        bytes < 0 -> "?"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1048576f)
        else -> String.format(Locale.US, "%.2f GB", bytes / 1073741824f)
    }
    fun duration(sec: Double): String {
        if (sec.isNaN() || sec <= 0) return ""
        val s = sec.toLong()
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}

/** Builds the row of a simple vertical list item with a title and a subtitle. */
fun Context.twoLineItem(title: String, subtitle: String?, padH: Int = 16): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padH.dp, 10.dp, padH.dp, 10.dp)
        addView(TextView(context).apply {
            text = title
            textSize = 16f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(themeColor(android.R.attr.textColorPrimary))
        })
        if (!subtitle.isNullOrEmpty()) addView(TextView(context).apply {
            text = subtitle
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(themeColor(android.R.attr.textColorSecondary))
        })
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        gravity = Gravity.CENTER_VERTICAL
    }
