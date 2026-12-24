package com.eggfine.hypergo.hook.core

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.ceil

/** The title of the "My device" page as text, for the page itself and for its preview. */
class DeviceTitle(
    private val look: MyDeviceConfig,
    private val density: Float,
    private val isDark: Boolean,
    /** The system blends the title with the background, for which it has to be white. */
    private val isBlended: Boolean,
    maxWidth: Float
) {
    private val lines: List<String> = linesOf(look.titleText, look.titleTwoLines)
    private val effect = look.titleEffect
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, look.titleWeight, false)
        textSize = SIZE_DP * density * look.titleScale * if (look.titleLayout == MyDeviceConfig.LAYOUT_LOW) LOW_SCALE else 1f
    }

    /** Room for the shadow, on every side. */
    val margin: Float = if (effect == MyDeviceConfig.EFFECT_GLASS) 14f * density else 0f
    private val textWidth: Float
    private val ascent: Float
    private val lineHeight: Float
    val width: Int
    val height: Int

    /** Whether the picture changes with time. */
    val isMoving: Boolean get() = effect == MyDeviceConfig.EFFECT_SHEEN || effect == MyDeviceConfig.EFFECT_RISE

    /** Whether the letters have all arrived, after which nothing changes any more. */
    fun isFinished(seconds: Float): Boolean = effect == MyDeviceConfig.EFFECT_RISE && seconds > 3f

    /** Drawn over the text in its colours. */
    private val sheen: Paint?
    private val sheenPlace = Matrix()

    init {
        val widest = lines.maxOf { paint.measureText(it) }
        val room = maxWidth - margin * 2f
        if (widest > room) paint.textSize *= room / widest
        textWidth = lines.maxOf { paint.measureText(it) }
        ascent = -paint.fontMetrics.ascent
        lineHeight = (paint.fontMetrics.descent - paint.fontMetrics.ascent) * LINE_HEIGHT
        width = ceil(textWidth + margin * 2f).toInt().coerceAtLeast(1)
        height = ceil(paint.fontMetrics.descent - paint.fontMetrics.ascent + lineHeight * (lines.size - 1) + margin * 2f).toInt()

        val start = look.titleColorStart or OPAQUE
        val end = look.titleColorEnd or OPAQUE
        val ink = if (isDark) Color.WHITE else Color.BLACK
        when (effect) {
            MyDeviceConfig.EFFECT_GRADIENT, MyDeviceConfig.EFFECT_SHEEN ->
                paint.shader = LinearGradient(margin, 0f, margin + textWidth, 0f, start, end, Shader.TileMode.CLAMP)

            MyDeviceConfig.EFFECT_OUTLINE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f * density
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = ink
            }

            MyDeviceConfig.EFFECT_GLASS -> {
                paint.color = Color.argb(if (isDark) 0x7A else 0xB8, 255, 255, 255)
                paint.setShadowLayer(9f * density, 0f, 3.5f * density, Color.argb(if (isDark) 0x70 else 0x48, 0, 0, 0))
            }

            // White is what the blending expects; it turns that into the colour of the background.
            else -> paint.color = if (isBlended) Color.WHITE else (ink and 0xFFFFFF) or (0xBD shl 24)
        }
        sheen = if (effect == MyDeviceConfig.EFFECT_SHEEN) {
            Paint(paint).apply {
                shader = LinearGradient(
                    0f, 0f, textWidth * SHEEN_WIDTH, textWidth * SHEEN_WIDTH * 0.3f,
                    intArrayOf(0x00FFFFFF, 0xE6FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP
                )
            }
        } else {
            null
        }
    }

    /** @param seconds since the page was opened */
    fun draw(canvas: Canvas, seconds: Float) {
        sheen?.let {
            // Passes in the first half of each round and is out of sight in the other.
            val t = (seconds / SHEEN_SECONDS % 1f) * 2f
            sheenPlace.setTranslate(margin + textWidth * (-SHEEN_WIDTH * 1.2f + t * (1f + SHEEN_WIDTH * 1.4f)), 0f)
            it.shader.setLocalMatrix(sheenPlace)
        }
        var letter = 0
        lines.forEachIndexed { index, line ->
            val x = margin + if (isStartAligned) 0f else (textWidth - paint.measureText(line)) / 2f
            val y = margin + ascent + lineHeight * index
            if (effect != MyDeviceConfig.EFFECT_RISE) {
                canvas.drawText(line, x, y, paint)
                if (sheen != null) canvas.drawText(line, x, y, sheen)
                return@forEachIndexed
            }
            val alpha = paint.alpha
            var at = 0
            while (at < line.length) {
                val next = line.offsetByCodePoints(at, 1)
                val t = ((seconds - 0.15f - letter * 0.045f) / RISE_SECONDS).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                paint.alpha = (alpha * eased).toInt()
                canvas.drawText(line, at, next, x + paint.measureText(line, 0, at), y + (1f - eased) * 14f * density, paint)
                at = next
                letter++
            }
            paint.alpha = alpha
        }
    }

    private val isStartAligned: Boolean
        get() = look.titleLayout == MyDeviceConfig.LAYOUT_START || look.titleLayout == MyDeviceConfig.LAYOUT_LOW

    companion object {
        private const val SIZE_DP = 38f
        private const val LOW_SCALE = 1.5f
        private const val LINE_HEIGHT = 0.86f
        private const val SHEEN_SECONDS = 4.5f

        /** Of the text. */
        private const val SHEEN_WIDTH = 0.5f
        private const val RISE_SECONDS = 0.65f
        private const val OPAQUE = 0xFF000000.toInt()

        /** Two lines break at the space that is closest to the middle. */
        fun linesOf(text: String, twoLines: Boolean): List<String> {
            val line = text.trim()
            val space = line.indices.filter { line[it] == ' ' }.minByOrNull { abs(it - line.length / 2) }
            return if (twoLines && space != null) listOf(line.take(space).trim(), line.drop(space).trim()) else listOf(line)
        }
    }
}
