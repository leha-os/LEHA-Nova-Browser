/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.tools

import android.annotation.SuppressLint
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.fadeUpIn
import com.leha.nova.core.themeColor

/** In-page find bar. */
@SuppressLint("ViewConstructor")
class FindBar(private val activity: BrowserActivity) : LinearLayout(activity) {
    private val input = EditText(activity)
    private val counter = TextView(activity)
    val isOpen get() = visibility == View.VISIBLE

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(10.dp, 6.dp, 6.dp, 6.dp)
        setBackgroundColor(activity.themeColor(com.google.android.material.R.attr.colorSurfaceVariant))
        elevation = 8f
        input.hint = activity.getString(R.string.find_in_page)
        input.setSingleLine()
        input.textSize = 16f
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                activity.currentTab()?.webView?.findAllAsync(s?.toString().orEmpty())
            }
        })
        input.setOnEditorActionListener { _, _, _ -> activity.currentTab()?.webView?.findNext(true); true }
        counter.textSize = 13f
        counter.setPadding(8.dp, 0, 8.dp, 0)
        addView(input, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(counter)
        addView(icon(R.drawable.ic_up) { activity.currentTab()?.webView?.findNext(false) })
        addView(icon(R.drawable.ic_down) { activity.currentTab()?.webView?.findNext(true) })
        addView(icon(R.drawable.ic_close) { close() })
        visibility = View.GONE
    }

    private fun icon(res: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(res)
        imageTintList = android.content.res.ColorStateList.valueOf(context.themeColor(android.R.attr.textColorPrimary))
        setPadding(10.dp, 10.dp, 10.dp, 10.dp)
        setOnClickListener { onClick() }
        layoutParams = LayoutParams(44.dp, 44.dp)
    }

    fun open() {
        val wv = activity.currentTab()?.webView ?: return
        wv.setFindListener { active, count, _ ->
            counter.text = if (count == 0) "0/0" else "${active + 1}/$count"
        }
        visibility = View.VISIBLE
        fadeUpIn()
        input.requestFocus()
        (context.getSystemService(InputMethodManager::class.java)).showSoftInput(input, 0)
    }

    fun close() {
        activity.currentTab()?.webView?.clearMatches()
        input.setText("")
        counter.text = ""
        (context.getSystemService(InputMethodManager::class.java)).hideSoftInputFromWindow(input.windowToken, 0)
        visibility = View.GONE
    }
}
