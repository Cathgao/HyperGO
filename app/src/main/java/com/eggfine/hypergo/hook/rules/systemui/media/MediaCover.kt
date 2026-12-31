package com.eggfine.hypergo.hook.rules.systemui.media

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.SystemClock
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** Prepares covers on a thread of its own, which ends when there is nothing to do. */
internal class CoverMaker(private val main: Handler) {
    private val worker = ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue()) { Thread(it, "HyperGO-cover") }
        .apply { allowCoreThreadTimeOut(true) }

    /** Hands the background to [use] on the main thread, or `null` if the picture cannot be read. */
    fun make(cover: Bitmap, use: (Bitmap?) -> Unit) {
        worker.execute {
            val made = runCatching { prepare(cover) }.getOrNull()
            main.post { use(made) }
        }
    }

    private fun prepare(cover: Bitmap): Bitmap {
        val share = CoverTones.SIZE.toFloat() / max(cover.width, cover.height)
        val width = (cover.width * share).roundToInt().coerceAtLeast(1)
        val height = (cover.height * share).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(cover, width, height, true)
        // The pixels of a picture that only the graphics chip has cannot be read.
        val readable = if (small.config == Bitmap.Config.HARDWARE) small.copy(Bitmap.Config.ARGB_8888, false) else small
        val pixels = IntArray(width * height)
        readable.getPixels(pixels, 0, width, 0, 0, width, height)
        CoverTones.prepare(pixels, width, height)
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}

/** What lies on top of one another while it fades in, the lowest first. Without anything of Android. */
internal class Fades<T : Any>(private val millis: Float) {
    private class Entry<T>(val item: T, val since: Long?)

    private val entries = ArrayList<Entry<T>>()
    val last: T? get() = entries.lastOrNull()?.item
    val isMoving get() = entries.size > 1

    /** The first one is there at once. One that is still on its way when the next comes goes on below it. */
    fun add(item: T, now: Long) {
        // Out of sight nothing asks for the shares, while one song follows another.
        settle(now, true)
        entries += Entry(item, now.takeIf { entries.isNotEmpty() })
    }

    fun clear() = entries.clear()

    /** Hands all that can be seen to [use], with shares of 0 to 1. */
    fun each(now: Long, isAnimated: Boolean, use: (T, Float) -> Unit) {
        settle(now, isAnimated)
        for (entry in entries) use(entry.item, share(entry, now, isAnimated))
    }

    /** Drops what is covered altogether. */
    private fun settle(now: Long, isAnimated: Boolean) =
        entries.subList(0, entries.indexOfLast { share(it, now, isAnimated) >= 1f }.coerceAtLeast(0)).clear()

    private fun share(entry: Entry<T>, now: Long, isAnimated: Boolean): Float =
        if (entry.since == null || !isAnimated) 1f else ((now - entry.since) / millis).coerceIn(0f, 1f)
}

/** Fills the card with a prepared cover, and fades from one to the next. */
internal class CoverDrawable(private val corner: () -> Float) : Drawable() {
    private class Layer(val picture: Bitmap) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            .apply { shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

        /** Fills [area] and cuts off what is too much, as many above as below. */
        fun fit(area: Rect) {
            val scale = max(area.width().toFloat() / picture.width, area.height().toFloat() / picture.height)
            paint.shader.setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(area.exactCenterX() - picture.width * scale / 2, area.exactCenterY() - picture.height * scale / 2)
            })
        }
    }

    private val shade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    /** The first cover does not fade in, as the text on it turns white at once. */
    private val layers = Fades<Layer>(FADE)

    fun show(picture: Bitmap) {
        if (layers.last?.picture === picture) return
        layers.add(Layer(picture).also { it.fit(bounds) }, SystemClock.uptimeMillis())
        invalidateSelf()
    }

    /** The next cover comes up on its own instead of taking over from one that is long gone. */
    fun forget() = layers.clear()

    override fun onBoundsChange(bounds: Rect) {
        layers.each(SystemClock.uptimeMillis(), true) { layer, _ -> layer.fit(bounds) }
        shade.shader = LinearGradient(0f, bounds.top.toFloat(), 0f, bounds.bottom.toFloat(), 0, SHADE shl 24, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (layers.last == null) return
        val radius = corner()
        layers.each(SystemClock.uptimeMillis(), ValueAnimator.areAnimatorsEnabled()) { layer, share ->
            fill(canvas, radius, layer.paint, (share * 255).roundToInt())
        }
        fill(canvas, radius, shade, 255)
        if (layers.isMoving) invalidateSelf()
    }

    private fun fill(canvas: Canvas, radius: Float, paint: Paint, alpha: Int) {
        paint.alpha = alpha
        canvas.drawRoundRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(), radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val FADE = 420f

        /** The black at the lower edge, where the buttons and the progress are. */
        const val SHADE = 0x33
    }
}
