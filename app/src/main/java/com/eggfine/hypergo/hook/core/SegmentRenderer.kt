package com.eggfine.hypergo.hook.core

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/** Pixels per dp and per sp. The preview in the app passes smaller values than the status bar. */
data class SegmentScale(val dp: Float, val sp: Float)

/**
 * Turns a [SegmentText] into styled text for a `TextView` or a `StaticLayout`, so the status bar and
 * the preview in the app draw exactly the same thing.
 */
object SegmentRenderer {

    /** @param light how light the background is when it is drawn, see [colorOn] */
    fun build(
        text: SegmentText,
        now: Date,
        locale: Locale,
        battery: BatteryValues?,
        weather: WeatherValues?,
        scale: SegmentScale,
        typefaceOf: (base: Typeface?, weight: Int) -> Typeface? = ::weighted,
        light: () -> Float = { 0f }
    ): CharSequence {
        val out = SpannableStringBuilder()
        text.segments.forEachIndexed { index, segment ->
            val value = SegmentTokens.render(segment.text, now, locale, battery, weather)
            if (value.isNotEmpty()) {
                val start = out.length
                out.append(value)
                out.setSpan(SegmentSpan(segment, scale, typefaceOf, light), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (segment.lineBreak && index < text.segments.lastIndex) out.append('\n')
        }
        return out
    }

    fun weighted(base: Typeface?, weight: Int): Typeface? =
        if (weight <= 0) base else Typeface.create(base ?: Typeface.DEFAULT, weight.coerceIn(1, 1000), false)
}

/** Draws one segment with its own size, weight, colour, offset and background. */
private class SegmentSpan(
    private val segment: TextSegment,
    private val scale: SegmentScale,
    private val typefaceOf: (Typeface?, Int) -> Typeface?,
    private val light: () -> Float
) : ReplacementSpan() {
    private val own = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val background = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    private var typefaceKey: Typeface? = null
    private var typeface: Typeface? = null

    private fun configure(paint: Paint): Paint {
        own.set(paint)
        if (segment.sizeSp > 0f) own.textSize = segment.sizeSp * scale.sp
        if (segment.weight > 0) {
            if (typeface == null || typefaceKey !== paint.typeface) {
                typefaceKey = paint.typeface
                typeface = typefaceOf(paint.typeface, segment.weight)
            }
            own.typeface = typeface
        }
        if (segment.letterSpacing != 0f) own.letterSpacing = segment.letterSpacing
        // Digits of the same width keep the status bar from moving every second.
        own.fontFeatureSettings = "tnum"
        return own
    }

    private val padH: Float get() = if (segment.backgroundColor != null) segment.paddingHDp * scale.dp else 0f
    private val padV: Float get() = if (segment.backgroundColor != null) segment.paddingVDp * scale.dp else 0f

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        val p = configure(paint)
        if (fm != null) {
            val metrics = p.fontMetrics
            // The full ascent leaves room for accents that would push two lines apart.
            fm.ascent = -ceil(-metrics.ascent * TIGHT + padV).toInt()
            fm.descent = ceil(metrics.descent * TIGHT + padV).toInt()
            fm.top = fm.ascent
            fm.bottom = fm.descent
            fm.leading = 0
        }
        return ceil(p.measureText(text, start, end) + padH * 2f).toInt()
    }

    override fun draw(
        canvas: Canvas, text: CharSequence, start: Int, end: Int,
        x: Float, top: Int, y: Int, bottom: Int, paint: Paint
    ) {
        val p = configure(paint)
        val light = if (segment.hasColorsOnLight) light() else 0f
        segment.color?.let { p.color = colorOn(light, it, segment.colorOnLight) }
        val dx = x + segment.offsetXDp * scale.dp
        val dy = y + segment.offsetYDp * scale.dp
        segment.backgroundColor?.let { color ->
            val metrics = p.fontMetrics
            background.color = colorOn(light, color, segment.backgroundOnLight)
            box.set(
                dx,
                dy + metrics.ascent * TIGHT - padV,
                dx + p.measureText(text, start, end) + padH * 2f,
                dy + metrics.descent * TIGHT + padV
            )
            val radius = (segment.cornerDp * scale.dp).coerceAtMost(box.height() / 2f)
            canvas.drawRoundRect(box, radius, radius, background)
        }
        canvas.drawText(text, start, end, dx + padH, dy, p)
    }

    private companion object {
        const val TIGHT = 0.88f
    }
}
