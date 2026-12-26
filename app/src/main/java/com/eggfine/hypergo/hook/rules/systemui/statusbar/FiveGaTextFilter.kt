package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Canvas
import android.graphics.Paint
import android.text.InputFilter
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.widget.TextView
import com.eggfine.hypergo.hook.core.FiveGaStyle
import kotlin.math.ceil

/** Scoped to mobile_type_single. MIUI writes a fresh String here on every network change. */
private class FiveGaTextFilter(val style: FiveGaStyle) : InputFilter {
    override fun filter(
        source: CharSequence, start: Int, end: Int, dest: Spanned, dstart: Int, dend: Int
    ): CharSequence? {
        if (end - start !in 3..4 || dstart != 0 || dend != dest.length) return null
        val text = source.subSequence(start, end)
        val label = text.toString()
        if (!style.matches(label)) return null
        return SpannableString(text).apply {
            removeLabel()
            setSpan(Label(style, label), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}

private class Label(private val style: FiveGaStyle, private val label: String) : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return ceil(style.measure(label, paint)).toInt()
    }

    override fun draw(
        canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float,
        top: Int, y: Int, bottom: Int, paint: Paint
    ) = style.draw(canvas, label, x, y.toFloat(), paint)
}

private fun SpannableString.removeLabel() {
    getSpans(0, length, Label::class.java).forEach { removeSpan(it) }
}

internal fun TextView.applyFiveGa(style: FiveGaStyle) {
    val old = filters.firstOrNull { it is FiveGaTextFilter } as? FiveGaTextFilter
    if (old?.style == style.takeIf { it.enabled }) return
    val other = filters.filterNot { it is FiveGaTextFilter }
    filters = if (style.enabled) (other + FiveGaTextFilter(style)).toTypedArray() else other.toTypedArray()
    if (style.matches(text.toString()) || old?.style?.matches(text.toString()) == true) {
        text = SpannableString(text).apply { removeLabel() }
    }
}
