/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.fadeUpIn
import com.leha.nova.core.pressFeedback
import com.leha.nova.core.roundedBg
import com.leha.nova.core.themeColor

/** Shared building blocks for bottom sheets (phones) and centred sheets (tablets). */
object SheetKit {

    fun create(
        activity: Activity,
        title: String? = null,
        scrollable: Boolean = true,
        fullHeight: Boolean = false,
        build: (content: LinearLayout, dialog: BottomSheetDialog) -> Unit,
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(activity)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 4.dp, 16.dp, 16.dp)
        }
        if (title != null) content.addView(titleView(activity, title))
        build(content, dialog)
        val root: View = if (scrollable) ScrollView(activity).apply {
            isFillViewport = true
            addView(content)
        } else content
        dialog.setContentView(root)
        val dm = activity.resources.displayMetrics
        val maxH = (dm.heightPixels * 0.85f).toInt()
        dialog.behavior.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
            maxHeight = maxH
            maxWidth = 640.dp
        }
        if (fullHeight) root.layoutParams?.height = maxH
        dialog.setOnShowListener {
            if (fullHeight) {
                dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.layoutParams?.height = maxH
            }
            content.fadeUpIn()
        }
        dialog.show()
        return dialog
    }

    fun titleView(ctx: Context, title: String) = TextView(ctx).apply {
        text = title
        textSize = 20f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ctx.themeColor(android.R.attr.textColorPrimary))
        setPadding(4.dp, 8.dp, 4.dp, 12.dp)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    fun sectionLabel(ctx: Context, text: String) = TextView(ctx).apply {
        this.text = text
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(ctx, R.color.nova_primary))
        setPadding(4.dp, 12.dp, 4.dp, 6.dp)
    }

    fun button(ctx: Context, text: String, primary: Boolean = false, onClick: (View) -> Unit): MaterialButton {
        val b = if (primary) MaterialButton(ctx) else MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.text = text
        b.isAllCaps = false
        b.textSize = 14f
        b.maxLines = 2
        b.strokeWidth = 0
        b.elevation = 0f
        b.stateListAnimator = null
        b.letterSpacing = 0f
        b.backgroundTintList = android.content.res.ColorStateList.valueOf(ctx.ink(if (primary) R.color.nova_primary else R.color.nova_surface_variant))
        b.setTextColor(ctx.ink(if (primary) R.color.nova_on_primary else R.color.nova_text))
        b.cornerRadius = 10.dp
        b.insetTop = 2.dp
        b.insetBottom = 2.dp
        b.setPadding(6.dp, 0, 6.dp, 0)
        b.minHeight = 48.dp
        b.setOnClickListener(onClick)
        return b
    }

    /** A grid of equal-width buttons. */
    fun buttonGrid(ctx: Context, columns: Int, items: List<Pair<String, (View) -> Unit>>, primaryIndex: Int = -1): GridLayout {
        val grid = GridLayout(ctx).apply { columnCount = columns; useDefaultMargins = false }
        items.forEachIndexed { i, (label, action) ->
            val b = button(ctx, label, i == primaryIndex, action)
            grid.addView(b, GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(3.dp, 3.dp, 3.dp, 3.dp)
            })
        }
        return grid
    }

    fun tileGrid(ctx: Context): GridLayout = GridLayout(ctx).apply {
        columnCount = when {
            resources.configuration.screenWidthDp >= 600 -> 3
            resources.configuration.fontScale > 1.35f -> 1
            else -> 2
        }
    }

    fun addTile(grid: GridLayout, label: String, active: Boolean = false, onClick: (View) -> Unit) {
        val ctx = grid.context
        grid.addView(TextView(ctx).apply {
            text = label
            textSize = 15f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = 48.dp
            setPadding(12.dp, 8.dp, 10.dp, 8.dp)
            background = roundedBg(ContextCompat.getColor(ctx, if (active) R.color.nova_primary_soft else R.color.nova_surface), 10)
            setTextColor(ContextCompat.getColor(ctx, if (active) R.color.nova_primary else R.color.nova_text))
            if (active) setTypeface(typeface, Typeface.BOLD)
            isSelected = active
            isFocusable = true
            setOnClickListener(onClick)
            pressFeedback()
        }, GridLayout.LayoutParams().apply {
            width = 0
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1f)
            rowSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL)
            setMargins(3.dp, 3.dp, 3.dp, 3.dp)
        })
    }

    fun textField(ctx: Context, hint: String, value: String = "", multiLine: Boolean = false): Pair<TextInputLayout, EditText> {
        val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputOutlinedStyle)
        til.hint = hint
        val et = TextInputEditText(til.context)
        et.setText(value)
        et.textSize = 16f
        if (multiLine) {
            et.minLines = 3
            et.maxLines = 8
            et.gravity = Gravity.TOP or Gravity.START
        } else et.setSingleLine()
        til.addView(et)
        til.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = 6.dp
        }
        return til to et
    }

    /** Dialog with text fields; [onOk] receives the field values. */
    fun inputDialog(
        activity: Activity, title: String, fields: List<Triple<String, String, Boolean>>,
        okText: String = activity.getString(R.string.save), onOk: (List<String>) -> Unit,
    ) {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 8.dp, 20.dp, 0)
        }
        val edits = fields.map { (hint, value, multi) ->
            val (til, et) = textField(activity, hint, value, multi)
            box.addView(til)
            et
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(ScrollView(activity).apply { addView(box) })
            .setPositiveButton(okText) { _, _ -> onOk(edits.map { it.text.toString() }) }
            .setNegativeButton(R.string.cancel, null)
            .show()
        edits.firstOrNull()?.requestFocus()
    }

    fun confirm(activity: Activity, title: String, message: String?, ok: String = activity.getString(R.string.ok), action: () -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .apply { if (message != null) setMessage(message) }
            .setPositiveButton(ok) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun lp(weight: Float = 1f) = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
        setMargins(3.dp, 3.dp, 3.dp, 3.dp)
    }
}
