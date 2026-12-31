package com.eggfine.hypergo.hook.rules.systemui.media

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import android.widget.ProgressBar
import com.eggfine.hypergo.hook.core.MediaProgress
import com.eggfine.hypergo.hook.core.ReflectHelper
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** The shape of the wave, without anything of Android. All in dp. */
internal object Wave {
    const val LENGTH = 26f
    const val HEIGHT = 2.1f

    /** How far it moves in a second. */
    const val SPEED = 15f

    /** Both ends lie on the line, so that it begins at its start and meets the dot. */
    private const val EASE = 9f

    /** How far the wave is from its line at [x] of [width], for a swing of 0 to 1. */
    fun offset(x: Float, width: Float, moved: Float, swing: Float): Float {
        if (swing <= 0f || width <= 0f) return 0f
        val ends = (min(x, width - x) / EASE).coerceIn(0f, 1f)
        val soft = ends * ends * (3f - 2f * ends)
        return HEIGHT * swing * soft * sin((x - moved) / LENGTH * 2.0 * PI).toFloat()
    }

    /** One step from [value] towards 0 or 1. */
    fun towards(value: Float, isOn: Boolean, millis: Long, whole: Float): Float {
        val step = millis / whole
        return if (isOn) min(1f, value + step) else (value - step).coerceAtLeast(0f)
    }
}

/**
 * Draws the progress of the song in place of HyperOS. It only asks for the next frame from within a frame, so nothing runs
 * while the card is out of sight.
 */
internal class ProgressLine(var style: Int) {
    var isPlaying = false
    var ink = -1

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private var last = 0L
    private var moved = 0f
    private var swing = 0f
    private var grip = 0f

    fun draw(bar: ProgressBar, canvas: Canvas) {
        val density = bar.resources.displayMetrics.density
        val inset = (ReflectHelper.getFieldValue<Int>(bar, "mProgressPaddingOffset") ?: 0).toFloat()
        val width = (bar.width - 2 * inset) / density
        if (width <= 0) return
        val isHeld = ReflectHelper.getFieldValue<Boolean>(bar, "mIsDragging") == true
        val isMoving = advance(bar, isHeld)
        val done = (bar.progress - bar.min).toFloat() / (bar.max - bar.min).coerceAtLeast(1) * width

        val saved = canvas.save()
        if (bar.layoutDirection == View.LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, bar.width / 2f, 0f)
        canvas.translate(inset, bar.paddingTop + (bar.height - bar.paddingTop - bar.paddingBottom) / 2f)
        canvas.scale(density, density)
        line(canvas, done.coerceIn(0f, width), width, bar.isEnabled)
        canvas.restoreToCount(saved)
        if (isMoving) bar.postInvalidateOnAnimation()
    }

    /** Moves everything on to this frame, and says whether there is more to come. */
    private fun advance(bar: View, isHeld: Boolean): Boolean {
        val now = SystemClock.uptimeMillis()
        val millis = (now - last).coerceIn(0, 40)
        last = now
        val waves = style == MediaProgress.WAVE && isPlaying && !isHeld && bar.isEnabled
        if (!ValueAnimator.areAnimatorsEnabled()) {
            swing = 0f
            grip = if (isHeld) 1f else 0f
            return false
        }
        swing = Wave.towards(swing, waves, millis, 320f)
        grip = Wave.towards(grip, isHeld, millis, 140f)
        if (swing > 0f) moved = (moved + millis * Wave.SPEED / 1000f) % Wave.LENGTH
        return swing > 0f || waves || grip != if (isHeld) 1f else 0f
    }

    /** A song that cannot be moved, such as a radio, only has the empty line. */
    private fun line(canvas: Canvas, done: Float, width: Float, hasDot: Boolean) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = dimmed(TRACK)
        canvas.drawLine(if (hasDot) done else 0f, 0f, width, 0f, paint)
        if (!hasDot) return
        paint.color = ink
        if (swing > 0f) {
            path.rewind()
            path.moveTo(0f, 0f)
            var x = 1f
            while (x < done) {
                path.lineTo(x, Wave.offset(x, done, moved, swing))
                x += 1f
            }
            path.lineTo(done, 0f)
            canvas.drawPath(path, paint)
        } else {
            canvas.drawLine(0f, 0f, done, 0f, paint)
        }
        paint.style = Paint.Style.FILL
        canvas.drawCircle(done, 0f, 4.5f + 2.5f * grip, paint)
    }

    private fun dimmed(share: Float): Int = ((ink ushr 24) * share).toInt() shl 24 or (ink and 0xFFFFFF)

    private companion object {
        const val TRACK = 0.2f
    }
}
