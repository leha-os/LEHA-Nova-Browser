/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.InputType
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.pressFeedback
import com.leha.nova.core.roundedBg
import com.leha.nova.core.themeColor
import kotlin.math.abs

/** Omnibox with configurable buttons. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AddressBar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSubmit(text: String)
        fun onButton(id: String, view: View)
        fun onButtonLongPress(id: String, view: View): Boolean
        fun onSecurityClick(view: View)
        fun onSwipeTabs(direction: Int)
        fun onEditingChanged(editing: Boolean, text: String)
    }

    var listener: Listener? = null
    val input = EditText(context)
    private val profile = context.label("",14f,medium=true).apply {
        gravity = Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        setOnClickListener { Profiles.show(context as com.leha.nova.BrowserActivity) }
    }
    fun setProfile(id: Int) {
        profile.text = Profiles.initial(id)
        profile.contentDescription = "Hồ sơ · "+Profiles.title(id)
        profile.background = roundedBg(Profiles.color(id),22)
    }
    private val security = ImageView(context)
    private val shieldCount = TextView(context)
    private val pill = LinearLayout(context)
    private val buttons = HashMap<String, View>()
    private var tabCountView: TextView? = null
    var swipeEnabled = true

    private val iconTint get() = ColorStateList.valueOf(context.themeColor(android.R.attr.textColorPrimary))
    private val surface get() = context.themeColor(com.google.android.material.R.attr.colorSurfaceVariant)

    init {
        orientation = HORIZONTAL
        isFocusableInTouchMode = true
        gravity = Gravity.CENTER_VERTICAL
        setPadding(6.dp, 4.dp, 6.dp, 4.dp)
        setBackgroundColor(context.themeColor(com.google.android.material.R.attr.colorSurface))

        pill.orientation = HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.background = roundedBg(surface, 14)
        pill.setPadding(10.dp, 0, 10.dp, 0)

        security.setImageResource(R.drawable.ic_shield)
        security.imageTintList = iconTint
        security.setPadding(2.dp, 2.dp, 2.dp, 2.dp)
        security.setOnClickListener { listener?.onSecurityClick(it) }
        security.contentDescription = context.getString(R.string.adblock)
        shieldCount.textSize = 10f
        shieldCount.setTypeface(null, Typeface.BOLD)
        shieldCount.setTextColor(ContextCompat.getColor(context, R.color.nova_primary))
        shieldCount.setOnClickListener { listener?.onSecurityClick(it) }

        input.setSingleLine()
        input.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft && !input.hasFocus()) setUrl(rawUrl)
        }
        input.textSize = 15f
        input.background = null
        input.hint = context.getString(R.string.address_hint)
        input.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
        input.setSelectAllOnFocus(true)
        input.setPadding(6.dp, 0, 0, 0)
        input.setOnEditorActionListener { v, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                listener?.onSubmit(v.text.toString())
                true
            } else false
        }
        input.setOnFocusChangeListener { _, has ->
            profile.visibility = if (has) GONE else VISIBLE
            buttons.values.forEach { (it.parent as? View)?.visibility = if (has) GONE else VISIBLE }
            if (has) {
                if (input.text.toString() != rawUrl) input.setText(rawUrl)
                input.selectAll()
            } else setUrl(rawUrl)
            listener?.onEditingChanged(has, input.text.toString())
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (input.hasFocus()) listener?.onEditingChanged(true, s?.toString().orEmpty())
            }
        })

        val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (!swipeEnabled || input.hasFocus() || e1 == null) return false
                val dx = e2.x - e1.x
                if (abs(dx) > 80.dp && abs(vx) > abs(vy) * 1.5f) {
                    listener?.onSwipeTabs(if (dx < 0) 1 else -1)
                    return true
                }
                return false
            }
        })
        input.setOnTouchListener { _, e -> gestures.onTouchEvent(e) && !input.hasFocus() }

        pill.addView(security, LayoutParams(26.dp, 26.dp))
        pill.addView(shieldCount, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pill.addView(input, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }

    fun build(buttonIds: Collection<String>, heightMode: String) {
        removeAllViews()
        buttons.clear()
        tabCountView = null
        val h = when (heightMode) { "small" -> 44; "tall" -> 60; else -> 52 }.dp
        layoutParams = (layoutParams ?: LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)).apply { height = h }
        minimumHeight = h
        val capacity = ((resources.configuration.screenWidthDp.dp - 220.dp) / ((h - 10.dp).coerceAtMost(46.dp) + 4.dp)).coerceAtLeast(1)
        val priority = listOf("menu","tabs","home","newtab","reload") + com.leha.nova.data.Prefs.ALL_BUTTONS
        val visible = priority.distinct().filter { it == "menu" || it in buttonIds }.take(capacity)
        val order = com.leha.nova.data.Prefs.ALL_BUTTONS.filter { it in visible }
        val leading = order.filter { it == "home" || it == "back" || it == "forward" }
        val trailing = order - leading.toSet()
        addView(profile,LayoutParams(32.dp,32.dp).apply { marginStart=3.dp; marginEnd=3.dp })
        leading.forEach { addButton(it, h) }
        (pill.parent as? ViewGroup)?.removeView(pill)
        addView(pill, LayoutParams(0, h - 12.dp, 1f).apply { marginStart = 4.dp; marginEnd = 4.dp })
        trailing.forEach { addButton(it, h) }
    }

    private fun addButton(id: String, barHeight: Int) {
        val size = (barHeight - 10.dp).coerceAtMost(46.dp)
        val view: View = if (id == "tabs") {
            TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.nova_text))
                background = roundedBg(0, 6, ContextCompat.getColor(context, R.color.nova_text), 2)
                text = "1"
                tabCountView = this
            }
        } else {
            ImageView(context).apply {
                setImageResource(iconFor(id))
                imageTintList = iconTint
                scaleType = ImageView.ScaleType.CENTER
                background = null
            }
        }
        view.contentDescription = context.getString(labelFor(id))
        view.setOnClickListener { listener?.onButton(id, it) }
        view.setOnLongClickListener { listener?.onButtonLongPress(id, it) ?: false }
        view.pressFeedback()
        val frame = FrameLayout(context)
        frame.setOnClickListener { view.performClick() }
        frame.isFocusable = false
        frame.addView(view, FrameLayout.LayoutParams(if (id == "tabs") 23.dp else size, if (id == "tabs") 23.dp else size, Gravity.CENTER))
        addView(frame, LayoutParams(size + 2.dp, size).apply { marginStart = 1.dp; marginEnd = 1.dp })
        buttons[id] = view
    }

    fun setTabCount(n: Int, incognito: Boolean) {
        tabCountView?.text = if (n > 99) "99" else n.toString()
        tabCountView?.alpha = if (incognito) 0.7f else 1f
    }

    private var rawUrl = ""
    fun setUrl(text: String) {
        rawUrl = text
        if (input.hasFocus()) return
        val uri = android.net.Uri.parse(text)
        val host = uri.host
        val display = if (uri.scheme in listOf("http","https") && host != null)
            host + if (uri.port > 0) ":${uri.port}" else "" else text
        // Keep the end of the hostname visible even with a narrow toolbar.
        val available = input.width - input.compoundPaddingLeft - input.compoundPaddingRight - 2.dp
        val compact = if (available <= 0) display else android.text.TextUtils.ellipsize(
            display, input.paint, available.toFloat(), android.text.TextUtils.TruncateAt.START
        ).toString()
        if (input.text.toString() != compact) {
            input.setText(compact)
            input.setSelection(0)
        }
        input.contentDescription = text.ifBlank { input.hint.toString() }
    }

    fun setSecurity(secure: Boolean, home: Boolean, blocked: Int, adblockOn: Boolean) {
        val res = when {
            home -> R.drawable.ic_search
            adblockOn -> R.drawable.ic_shield
            secure -> R.drawable.ic_lock
            else -> R.drawable.ic_info
        }
        security.setImageResource(res)
        shieldCount.text = if (!home && adblockOn && blocked > 0) (if (blocked > 999) "999+" else blocked.toString()) else ""
        shieldCount.visibility = View.GONE
        security.contentDescription = context.getString(R.string.adblock) + " " + shieldCount.text
        security.alpha = if (adblockOn || home) 1f else 0.8f
    }

    fun setEnabledButton(id: String, enabled: Boolean) {
        buttons[id]?.alpha = if (enabled) 1f else 0.35f
    }

    fun setActiveButton(id: String, active: Boolean) {
        (buttons[id] as? ImageView)?.imageTintList = if (active)
            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.nova_primary)) else iconTint
    }

    fun buttonView(id: String): View? = buttons[id]

    fun clearEditing() {
        requestFocus()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
    }

    fun focusInput() {
        input.requestFocus()
        input.selectAll()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0)
    }

    companion object {
        fun iconFor(id: String) = when (id) {
            "home" -> R.drawable.ic_home
            "back" -> R.drawable.ic_back
            "forward" -> R.drawable.ic_forward
            "reload" -> R.drawable.ic_refresh
            "newtab" -> R.drawable.ic_add
            "ai" -> R.drawable.ic_sparkle
            "split" -> R.drawable.ic_split
            "shield" -> R.drawable.ic_shield
            "menu" -> R.drawable.ic_more
            else -> R.drawable.ic_info
        }

        fun labelFor(id: String) = when (id) {
            "home" -> R.string.btn_home
            "back" -> R.string.btn_back
            "forward" -> R.string.btn_forward
            "reload" -> R.string.btn_reload
            "newtab" -> R.string.btn_newtab
            "tabs" -> R.string.btn_tabs
            "ai" -> R.string.btn_ai
            "split" -> R.string.btn_split
            "shield" -> R.string.btn_shield
            else -> R.string.btn_menu
        }
    }
}
