package com.leha.nova.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.roundedBg

internal fun Context.ink(id: Int) = ContextCompat.getColor(this,id)
internal fun Context.label(value: String, size: Float = 15f, color: Int = R.color.nova_text, medium: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size
        typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        setTextColor(ink(color))
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

internal fun View.action(color: Int = 0, radius: Int = 10, block: () -> Unit) {
    val ripple = if (color == context.ink(R.color.nova_primary)) 0x30ffffff else 0x2391a69d
    background = RippleDrawable(ColorStateList.valueOf(ripple), roundedBg(color,radius), roundedBg(-1,radius))
    isFocusable = true
    setOnClickListener { block() }
}

internal fun Context.link(value: String, primary: Boolean = false, block: () -> Unit) =
    label(value,14f,if (primary) R.color.nova_on_primary else R.color.nova_primary,true).apply {
        gravity = Gravity.CENTER
        setPadding(12.dp,0,12.dp,0)
        minHeight = 42.dp
        action(if (primary) ink(R.color.nova_primary) else 0, 12, block)
    }

internal fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
internal fun fill() = LinearLayout.LayoutParams(0,-2,1f)
internal fun LinearLayout.rule(inset: Int = 0) {
    addView(View(context).apply { setBackgroundColor(context.ink(R.color.nova_outline)) },
        LinearLayout.LayoutParams(-1,1.dp).apply { setMargins(inset.dp,0,inset.dp,0) })
}

internal fun Context.icon(id: Int, name: String, color: Int = R.color.nova_text, click: () -> Unit) =
    android.widget.ImageView(this).apply {
        setImageResource(id)
        imageTintList = ColorStateList.valueOf(ink(color))
        scaleType = android.widget.ImageView.ScaleType.CENTER
        contentDescription = name
        tooltipText = name
        minimumHeight = 42.dp
        action(block = click)
    }

internal fun Context.spaceTint(space: Int): Int {
    val tint = Profiles.color(space)
    val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    return if (night) androidx.core.graphics.ColorUtils.blendARGB(tint,-1,.52f) else tint
}
