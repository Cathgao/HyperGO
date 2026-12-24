package com.eggfine.hypergo.ui.festive

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What the snow, the lights of the tree and Capy are drawn with. Everything is measured in dp. */
internal class SnowPaint {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val place = RectF()
    private val starPath = Path()
    private val boxPath = Path()
    private val corners = FloatArray(8)

    /** By day snow is a pale blue, because white cannot be seen on a light page. */
    private val dayFlake by lazy { dot(0xBF70A0BE.toInt() to 0f, 0x9978A8C4.toInt() to 0.3f, 0x0082B0CA to 1f) }
    private val nightFlake by lazy { dot(Color.WHITE to 0f, 0xE6FFFFFF.toInt() to 0.35f, 0x00FFFFFF to 1f) }
    private val dayCrystal by lazy { crystal(0xCC6094B4.toInt()) }
    private val nightCrystal by lazy { crystal(0xE6FFFFFF.toInt()) }
    private val grain by lazy { dot(Color.WHITE to 0f, Color.WHITE to 0.6f, 0x00FFFFFF to 1f) }
    private val glows by lazy {
        LAMP_COLORS.map { dot(it to 0f, (it and 0xFFFFFF or 0xB0000000.toInt()) to 0.22f, (it and 0xFFFFFF) to 1f) }
    }
    private val starGlow by lazy { dot(0xCCFFD15C.toInt() to 0f, 0x55FFD15C to 0.35f, 0x00FFD15C to 1f) }

    fun flake(canvas: Canvas, x: Float, y: Float, radius: Float, alpha: Float, isDark: Boolean) =
        draw(canvas, if (isDark) nightFlake else dayFlake, x, y, radius, alpha)

    /** Snow in a heap, which is white even by day. */
    fun grain(canvas: Canvas, x: Float, y: Float, radius: Float, alpha: Float) = draw(canvas, grain, x, y, radius, alpha)

    fun crystal(canvas: Canvas, x: Float, y: Float, radius: Float, degrees: Float, alpha: Float, isDark: Boolean) {
        canvas.save()
        canvas.rotate(degrees, x, y)
        draw(canvas, if (isDark) nightCrystal else dayCrystal, x, y, radius, alpha)
        canvas.restore()
    }

    fun lamp(canvas: Canvas, x: Float, y: Float, radius: Float, glow: Float, color: Int, lit: Float, bright: Float, isDark: Boolean) {
        draw(canvas, glows[color], x, y, glow, bright.coerceIn(0f, 1f) * 0.85f)
        circle(canvas, x, y, radius, LAMP_COLORS[color], lit)
        if (!isDark && color == 2) ring(canvas, x, y, radius, 0x593C6E5A, 0.7f, lit)
        circle(canvas, x - radius * 0.3f, y - radius * 0.35f, radius * 0.3f, Color.WHITE, lit * 0.8f)
    }

    fun starGlow(canvas: Canvas, x: Float, y: Float, radius: Float, alpha: Float) = draw(canvas, starGlow, x, y, radius, alpha)

    fun star(canvas: Canvas, x: Float, y: Float, radius: Float) {
        if (radius <= 0f) return
        starPath.rewind()
        for (i in 0 until 10) {
            val angle = i * PI.toFloat() / 5f - PI.toFloat() / 2f
            val r = if (i % 2 == 1) radius * 0.52f else radius
            val px = x + cos(angle) * r
            val py = y + sin(angle) * r
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        val gold = LinearGradient(
            x - radius * 0.6f, y - radius, x + radius * 0.6f, y + radius,
            intArrayOf(0xFFFFF2C0.toInt(), 0xFFFFCB45.toInt(), 0xFFE8961C.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        fill.alpha = 255
        line.alpha = 255
        fill.shader = gold
        line.shader = gold
        line.strokeWidth = radius * 0.28f
        canvas.drawPath(starPath, line)
        canvas.drawPath(starPath, fill)
        fill.shader = null
        line.shader = null
    }

    /** Fills [path] as snow that lies between [top] and [bottom], with a little shadow below it. */
    fun snow(canvas: Canvas, path: Path, top: Float, bottom: Float, isDark: Boolean, alpha: Float = 1f) {
        val shade = if (isDark) 0x50000000 else 0x263E6880
        for (step in 2 downTo 1) {
            canvas.save()
            canvas.translate(0f, step * 1.1f)
            fill.color = shade
            fill.alpha = ((shade ushr 24) * alpha / step).toInt()
            canvas.drawPath(path, fill)
            canvas.restore()
        }
        fill.color = Color.WHITE
        fill.alpha = (alpha * 255).toInt()
        fill.shader = LinearGradient(
            0f, top, 0f, bottom.coerceAtLeast(top + 0.1f),
            if (isDark) NIGHT_SNOW else DAY_SNOW, floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fill)
        fill.shader = null
        fill.alpha = 255
    }

    fun box(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, color: Int) {
        fill.color = color
        canvas.drawRect(x, y, x + width, y + height, fill)
    }

    /** A box with round corners. */
    fun block(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, corner: Float, color: Int) {
        fill.color = color
        canvas.drawRoundRect(x, y, x + width, y + height, corner, corner, fill)
    }

    /** A box with corners of its own, from the top left one clockwise. */
    fun block(
        canvas: Canvas, x: Float, y: Float, width: Float, height: Float,
        topLeft: Float, topRight: Float, bottomRight: Float, bottomLeft: Float, color: Int
    ) {
        corners[0] = topLeft; corners[1] = topLeft; corners[2] = topRight; corners[3] = topRight
        corners[4] = bottomRight; corners[5] = bottomRight; corners[6] = bottomLeft; corners[7] = bottomLeft
        boxPath.rewind()
        boxPath.addRoundRect(x, y, x + width, y + height, corners, Path.Direction.CW)
        fill.color = color
        canvas.drawPath(boxPath, fill)
    }

    fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Float = 1f) {
        fill.color = color
        fill.alpha = ((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt()
        canvas.drawCircle(x, y, radius, fill)
        fill.alpha = 255
    }

    fun oval(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, color: Int) {
        fill.color = color
        place.set(x - width, y - height, x + width, y + height)
        canvas.drawOval(place, fill)
    }

    fun ring(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, width: Float, alpha: Float = 1f) {
        stroke(color, width, alpha)
        canvas.drawCircle(x, y, radius, line)
    }

    fun shape(canvas: Canvas, path: Path, color: Int) {
        fill.color = color
        canvas.drawPath(path, fill)
    }

    fun line(canvas: Canvas, path: Path, color: Int, width: Float) {
        stroke(color, width, 1f)
        canvas.drawPath(path, line)
    }

    private fun stroke(color: Int, width: Float, alpha: Float) {
        line.color = color
        line.alpha = ((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt()
        line.strokeWidth = width
    }

    private fun draw(canvas: Canvas, bitmap: Bitmap, x: Float, y: Float, radius: Float, alpha: Float) {
        if (alpha <= 0f || radius <= 0f) return
        picture.alpha = (alpha.coerceAtMost(1f) * 255).toInt()
        place.set(x - radius, y - radius, x + radius, y + radius)
        canvas.drawBitmap(bitmap, null, place, picture)
    }

    private fun dot(vararg stops: Pair<Int, Float>): Bitmap {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(
            32f, 32f, 32f,
            IntArray(stops.size) { stops[it].first }, FloatArray(stops.size) { stops[it].second }, Shader.TileMode.CLAMP
        )
        Canvas(bitmap).drawCircle(32f, 32f, 32f, paint)
        return bitmap
    }

    private fun crystal(color: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.translate(32f, 32f)
        repeat(6) {
            canvas.drawLine(0f, 0f, 0f, -27f, paint)
            canvas.drawLine(-8f, -23f, 0f, -15f, paint)
            canvas.drawLine(0f, -15f, 8f, -23f, paint)
            canvas.rotate(60f)
        }
        return bitmap
    }

    companion object {
        val LAMP_COLORS = listOf(0xFFF0483E.toInt(), 0xFFFFC247.toInt(), Color.WHITE)
        private val NIGHT_SNOW = intArrayOf(Color.WHITE, 0xFFE6EFF5.toInt(), 0xFFA7BFCE.toInt())
        private val DAY_SNOW = intArrayOf(Color.WHITE, 0xFFF6FAFC.toInt(), 0xFFABCBDB.toInt())
    }
}

internal fun mix(from: Float, to: Float, part: Float): Float = from + (to - from) * part

/** Goes a little too far and comes back. */
internal fun overshoot(part: Float): Float {
    val t = part.coerceIn(0f, 1f) - 1f
    return (1f + 2.7f * t * t * t + 1.7f * t * t).coerceAtLeast(0f)
}
