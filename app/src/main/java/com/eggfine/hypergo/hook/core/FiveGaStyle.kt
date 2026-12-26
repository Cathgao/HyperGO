package com.eggfine.hypergo.hook.core

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect

/** Only style the A of an actual 5G Advanced label. Never rewrite the operator's network type. */
data class FiveGaStyle(
    val enabled: Boolean = false,
    val size: Int = 75,
    val width: Int = 85,
    val lift: Int = 0,
    val spacing: Int = 0
) {
    companion object {
        val SIZE = 50..100
        val WIDTH = 50..130
        val LIFT = 0..100
        val SPACING = 0..30
        private val letterBounds = ThreadLocal.withInitial { Rect() }

        fun isAdvanced(label: String) = when (label) {
            "5GA", "5G-A", "5G‑A", "5G A" -> true
            else -> false
        }
    }

    fun matches(label: String) = enabled && isAdvanced(label)

    private val scaleY get() = size / 100f
    private val scaleX get() = scaleY * width / 100f

    internal fun suffixWidth(advance: Float, em: Float) = advance * scaleX + em * spacing / 100f
    internal fun rise(capHeight: Float) = capHeight * (1f - scaleY) * lift / 100f

    fun measure(label: String, paint: Paint): Float {
        if (!matches(label)) return paint.measureText(label)
        return paint.measureText(label, 0, label.lastIndex) + suffixWidth(paint.measureText("A"), paint.textSize)
    }

    /** Keep the host's paint (including its typeface, tint and textScaleX) untouched. */
    fun draw(canvas: Canvas, label: String, x: Float, baseline: Float, paint: Paint) {
        if (!matches(label)) {
            canvas.drawText(label, x, baseline, paint)
            return
        }
        val anchor = when (paint.textAlign) {
            Paint.Align.CENTER -> .5f
            Paint.Align.RIGHT -> 1f
            else -> 0f
        }
        val prefix = paint.measureText(label, 0, label.lastIndex)
        val a = paint.measureText("A")
        val left = x - anchor * (prefix + suffixWidth(a, paint.textSize))
        canvas.drawText(label, 0, label.lastIndex, left + prefix * anchor, baseline, paint)
        val cap = if (lift == 0) 0f else {
            val bounds = letterBounds.get()!!
            paint.getTextBounds("A", 0, 1, bounds)
            -bounds.top.toFloat()
        }
        val saved = canvas.save()
        try {
            canvas.translate(left + prefix + paint.textSize * spacing / 100f, baseline - rise(cap))
            canvas.scale(scaleX, scaleY)
            canvas.drawText("A", anchor * a, 0f, paint)
        } finally {
            canvas.restoreToCount(saved)
        }
    }
}
