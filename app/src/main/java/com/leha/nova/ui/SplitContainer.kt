/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.leha.nova.core.dp
import kotlin.math.abs

enum class SplitLayout(val panes: Int) {
    SINGLE(1), DUAL_V(2), DUAL_H(2), TRIPLE(3), QUAD(4);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: SINGLE
    }
}

/**
 * Lays out up to four panes and lets the user drag the dividers to change the ratio.
 * DUAL_V: side by side · DUAL_H: stacked · TRIPLE: one left, two right · QUAD: 2×2 grid.
 */
class SplitContainer(context: Context) : ViewGroup(context) {

    var expanded = -1
        set(value) { field = value; requestLayout(); invalidate() }
    var layoutMode = SplitLayout.SINGLE
        set(value) { field = value; requestLayout(); invalidate() }

    var ratioX = 0.5f
        private set
    var ratioY = 0.5f
        private set
    var onRatioChanged: ((Float, Float) -> Unit)? = null

    private val divider = 6.dp
    private val grabSlop = 10.dp
    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint()
    private val ratioPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 14.dp.toFloat()
    }
    private var dragX = false
    private var dragY = false

    init {
        setWillNotDraw(false)
    }

    fun setColors(line: Int, grip: Int) {
        linePaint.color = line
        gripPaint.color = grip
        invalidate()
    }

    fun setRatios(x: Float, y: Float) {
        ratioX = x.coerceIn(0.15f, 0.85f)
        ratioY = y.coerceIn(0.15f, 0.85f)
        requestLayout()
        invalidate()
    }

    private val hasX get() = layoutMode == SplitLayout.DUAL_V || layoutMode == SplitLayout.TRIPLE || layoutMode == SplitLayout.QUAD
    private val hasY get() = layoutMode == SplitLayout.DUAL_H || layoutMode == SplitLayout.TRIPLE || layoutMode == SplitLayout.QUAD

    private fun splitX(w: Int) = (w * ratioX).toInt()
    private fun splitY(h: Int) = (h * ratioY).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        for (i in 0 until childCount) {
            val r = rectFor(i, w, h)
            val child = getChildAt(i)
            if (r == null) { child.visibility = View.GONE; continue }
            child.visibility = View.VISIBLE
            child.measure(
                MeasureSpec.makeMeasureSpec(r.width().toInt().coerceAtLeast(0), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(r.height().toInt().coerceAtLeast(0), MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        for (i in 0 until childCount) {
            val rect = rectFor(i, w, h) ?: continue
            getChildAt(i).layout(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
        }
    }

    private fun rectFor(index: Int, w: Int, h: Int): RectF? {
        if (index >= layoutMode.panes) return null
        if (expanded >= 0) return if (expanded == index) RectF(0f,0f,w.toFloat(),h.toFloat()) else null
        val sx = splitX(w)
        val sy = splitY(h)
        val half = divider / 2f
        return when (layoutMode) {
            SplitLayout.SINGLE -> RectF(0f, 0f, w.toFloat(), h.toFloat())
            SplitLayout.DUAL_V -> if (index == 0) RectF(0f, 0f, sx - half, h.toFloat()) else RectF(sx + half, 0f, w.toFloat(), h.toFloat())
            SplitLayout.DUAL_H -> if (index == 0) RectF(0f, 0f, w.toFloat(), sy - half) else RectF(0f, sy + half, w.toFloat(), h.toFloat())
            SplitLayout.TRIPLE -> when (index) {
                0 -> RectF(0f, 0f, sx - half, h.toFloat())
                1 -> RectF(sx + half, 0f, w.toFloat(), sy - half)
                else -> RectF(sx + half, sy + half, w.toFloat(), h.toFloat())
            }
            SplitLayout.QUAD -> when (index) {
                0 -> RectF(0f, 0f, sx - half, sy - half)
                1 -> RectF(sx + half, 0f, w.toFloat(), sy - half)
                2 -> RectF(0f, sy + half, sx - half, h.toFloat())
                else -> RectF(sx + half, sy + half, w.toFloat(), h.toFloat())
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (expanded >= 0 || layoutMode == SplitLayout.SINGLE) return
        val w = width.toFloat()
        val h = height.toFloat()
        val sx = splitX(width).toFloat()
        val sy = splitY(height).toFloat()
        val half = divider / 2f
        val gripLen = 36.dp.toFloat()
        val gripW = 4.dp.toFloat()
        if (hasX) {
            val top = if (layoutMode == SplitLayout.DUAL_V || layoutMode == SplitLayout.TRIPLE || layoutMode == SplitLayout.QUAD) 0f else 0f
            canvas.drawRect(sx - half, top, sx + half, h, linePaint)
            val cy = if (layoutMode == SplitLayout.QUAD) sy / 2f else h / 2f
            canvas.drawRoundRect(RectF(sx - gripW / 2, cy - gripLen / 2, sx + gripW / 2, cy + gripLen / 2), gripW, gripW, gripPaint)
        }
        if (hasY) {
            val left = if (layoutMode == SplitLayout.TRIPLE) sx + half else 0f
            canvas.drawRect(left, sy - half, w, sy + half, linePaint)
            val cx = if (layoutMode == SplitLayout.TRIPLE) (sx + w) / 2f else if (layoutMode == SplitLayout.QUAD) sx / 2f else w / 2f
            canvas.drawRoundRect(RectF(cx - gripLen / 2, sy - gripW / 2, cx + gripLen / 2, sy + gripW / 2), gripW, gripW, gripPaint)
        }
        if (dragX || dragY) {
            val caption = listOfNotNull(if (dragX) "${(ratioX*100).toInt()}%" else null,
                if (dragY) "${(ratioY*100).toInt()}%" else null).joinToString(" × ")
            val radius = ratioPaint.measureText(caption)/2 + 12.dp
            val x = w/2
            canvas.drawRoundRect(x-radius, 12.dp.toFloat(), x+radius, 46.dp.toFloat(),
                15.dp.toFloat(),15.dp.toFloat(), Paint().apply { color = 0xe62b405a.toInt() })
            canvas.drawText(caption,x,34.dp.toFloat(),ratioPaint)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (expanded >= 0 || layoutMode == SplitLayout.SINGLE) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val sx = splitX(width)
            val sy = splitY(height)
            dragX = hasX && abs(ev.x - sx) < grabSlop
            dragY = hasY && abs(ev.y - sy) < grabSlop && (layoutMode != SplitLayout.TRIPLE || ev.x > sx)
            if (dragX || dragY) {
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!dragX && !dragY) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (dragX) ratioX = (ev.x / width).coerceIn(0.15f, 0.85f)
                if (dragY) ratioY = (ev.y / height).coerceIn(0.15f, 0.85f)
                requestLayout()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragX = false
                dragY = false
                invalidate()
                onRatioChanged?.invoke(ratioX, ratioY)
            }
        }
        return true
    }
}
