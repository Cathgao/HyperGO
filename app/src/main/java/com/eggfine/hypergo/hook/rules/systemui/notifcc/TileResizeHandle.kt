package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import kotlin.math.abs

/** Only the corner owns this gesture. The rest of the tile retains its native drag and remove actions. */
@SuppressLint("ViewConstructor") // Added programmatically to the host tile, never inflated from XML.
internal class TileResizeHandle(
    context: Context,
    private val columns: Int,
    private val initial: Int,
    description: String,
    private val commit: (Int) -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var preview = initial
    private var downX = 0f
    private var cell = 0f
    private var dragging = false
    private var held = false

    init {
        contentDescription = description
        isFocusable = true
        isClickable = true
        setOnLongClickListener {
            held = true
            commit(1)
            true
        }
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override fun performClick(): Boolean {
        super.performClick()
        commit(initial % columns + 1)
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                cell = ((parent as? View)?.width ?: 0).toFloat() / initial
                dragging = false
                held = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                if (!held && (dragging || abs(dx) > slop)) {
                    cancelLongPress()
                    dragging = true
                    val next = TileWidths.dragged(initial, dx, cell, columns, isRtl())
                    if (next != preview) {
                        preview = next
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        invalidate()
                    }
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (dragging) {
                    isPressed = false
                    if (event.actionMasked == MotionEvent.ACTION_UP && preview != initial) commit(preview)
                    preview = initial
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun isRtl() = layoutDirection == LAYOUT_DIRECTION_RTL

    override fun onDraw(canvas: Canvas) {
        val d = density
        val x = if (isRtl()) 11f * d else width - 11f * d
        val y = height - 11f * d
        paint.style = Paint.Style.FILL
        paint.color = if (isPressed || dragging) 0xff266cff.toInt() else 0xd6293244.toInt()
        canvas.drawCircle(x, y, 10f * d, paint)
        paint.color = Color.WHITE
        paint.textSize = 11f * d
        paint.isFakeBoldText = true
        canvas.drawText(preview.toString(), x, y - (paint.ascent() + paint.descent()) / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * d
        paint.strokeCap = Paint.Cap.ROUND
        val r = 8f * d
        canvas.drawArc(x - r, y - r, x + r, y + r, if (isRtl()) 105f else 15f, 60f, false, paint)
    }
}
