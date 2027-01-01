package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * The menu of a small window: mz_caption_menu_layout of Flyme 12.7, 48 dp high with half of that as its corners. Flyme has three
 * entries on 176 dp, this one up to six, so each gets a square. What they do is only said by a screen reader.
 */
internal open class FlymeWindowMenu(context: Context) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val dark = resources.configuration.isNightModeActive

    init {
        background = GradientDrawable().apply {
            setColor(if (dark) 0xFF1C1C1E.toInt() else Color.WHITE)
            cornerRadius = CELL_DP / 2f * dp
        }
        elevation = 10f * dp
    }

    val size get() = (CELL_DP * dp).toInt()

    fun add(sign: WindowSign, label: String, run: () -> Unit) {
        addView(ImageView(context).apply {
            setImageDrawable(WindowSignDrawable(sign, if (dark) Color.WHITE else Color.BLACK, (ICON_DP * dp).toInt()))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = label
            background = StateListDrawable().apply {
                setExitFadeDuration(FADE_MS)
                addState(intArrayOf(android.R.attr.state_pressed), InsetDrawable(GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    color = ColorStateList.valueOf(if (dark) 0x29FFFFFF else 0x14000000)
                }, (4 * dp).toInt()))
            }
            setOnClickListener { run() }
        }, LayoutParams(size, size))
    }

    private companion object {
        const val CELL_DP = 48
        const val ICON_DP = 24
        const val FADE_MS = 150
    }
}

internal enum class WindowSign { MUTE, UNMUTE, RESTORE, EDGE_LEFT, EDGE_RIGHT, MINI, FULL, CLOSE }

/**
 * Lines of 1.83 in a square of 24 with blunt ends, like the three icons of Flyme. Full, mini and close have their proportions;
 * Flyme has none for the others.
 */
internal class WindowSignDrawable(sign: WindowSign, colour: Int, private val size: Int) : Drawable() {
    private val lines = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = colour
        strokeWidth = 1.83f
        strokeJoin = Paint.Join.ROUND
    }

    init {
        when (sign) {
            WindowSign.FULL -> for (right in listOf(false, true)) for (low in listOf(false, true)) {
                fun x(v: Float) = if (right) 24f - v else v
                fun y(v: Float) = if (low) 24f - v else v
                lines.moveTo(x(4.67f), y(10.2f))
                lines.lineTo(x(4.67f), y(6.6f))
                lines.quadTo(x(4.67f), y(4.67f), x(6.6f), y(4.67f))
                lines.lineTo(x(10.2f), y(4.67f))
            }
            WindowSign.MINI -> {
                lines.addRoundRect(12.9f, 3.75f, 18.4f, 9.25f, .5f, .5f, Path.Direction.CW)
                lines.moveTo(9.9f, 3.75f)
                lines.lineTo(7.4f, 3.75f)
                lines.quadTo(5.6f, 3.75f, 5.6f, 5.55f)
                lines.lineTo(5.6f, 18.45f)
                lines.quadTo(5.6f, 20.25f, 7.4f, 20.25f)
                lines.lineTo(16.6f, 20.25f)
                lines.quadTo(18.4f, 20.25f, 18.4f, 18.45f)
                lines.lineTo(18.4f, 12.7f)
            }
            WindowSign.CLOSE -> {
                lines.moveTo(5.6f, 5.6f)
                lines.lineTo(18.4f, 18.4f)
                lines.moveTo(18.4f, 5.6f)
                lines.lineTo(5.6f, 18.4f)
            }
            WindowSign.RESTORE -> {
                lines.addArc(4.9f, 4.9f, 19.1f, 19.1f, 215f, 290f)
                lines.moveTo(5.5f, 3.9f)
                lines.lineTo(5.5f, 8.6f)
                lines.lineTo(10.2f, 8.6f)
            }
            WindowSign.EDGE_LEFT, WindowSign.EDGE_RIGHT -> {
                fun x(v: Float) = if (sign == WindowSign.EDGE_LEFT) 24f - v else v
                lines.moveTo(x(19.3f), 4.5f)
                lines.lineTo(x(19.3f), 19.5f)
                lines.moveTo(x(3.9f), 12f)
                lines.lineTo(x(15.2f), 12f)
                lines.moveTo(x(10.4f), 7.1f)
                lines.lineTo(x(15.3f), 12f)
                lines.lineTo(x(10.4f), 16.9f)
            }
            WindowSign.MUTE, WindowSign.UNMUTE -> {
                lines.moveTo(12.4f, 4.9f)
                lines.lineTo(7.7f, 8.9f)
                lines.lineTo(4.2f, 8.9f)
                lines.lineTo(4.2f, 15.1f)
                lines.lineTo(7.7f, 15.1f)
                lines.lineTo(12.4f, 19.1f)
                lines.close()
                if (sign == WindowSign.MUTE) {
                    lines.moveTo(15.7f, 9.4f)
                    lines.lineTo(20.9f, 14.6f)
                    lines.moveTo(20.9f, 9.4f)
                    lines.lineTo(15.7f, 14.6f)
                } else {
                    lines.addArc(11.6f, 8.2f, 17.2f, 15.8f, -60f, 120f)
                    lines.addArc(10f, 4.9f, 21f, 19.1f, -55f, 110f)
                }
            }
        }
    }

    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        canvas.drawPath(lines, paint)
        canvas.restoreToCount(saved)
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
