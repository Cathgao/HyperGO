package com.eggfine.hypergo.ui.festive

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.eggfine.hypergo.data.Festival
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

// A cancelled swipe must not leave several full atlases decoding at the same time.
private val decoding = Mutex()

/** Load the selected illustration off the UI thread. Ordinary days and the tree need no files. */
@Composable
internal fun rememberFestivity(day: Festival?, preview: Boolean = false, replay: Int = 0): Festivity? {
    if (day == null) return null
    val assets = LocalContext.current.assets
    val needsAtlas = day.changesMark && !day.isTree
    val art by produceState<FestivalArt?>(null, day) {
        value = if (!needsAtlas) null else decoding.withLock {
            withContext(Dispatchers.IO) { FestivalArt(assets, day) }
        }
    }
    val loaded = art?.takeIf { it.day == day }
    if (needsAtlas && loaded == null) return null
    return remember(day, loaded, preview, replay) { Festivity(day, preview, loaded) }
}

/** A stroke is sampled at corresponding points along an arrow and the final outline. */
private class Stroke(data: JSONObject, private val turn: Float) {
    private val angle = turn * (PI.toFloat() / 180f)
    private val c = cos(angle)
    private val s = sin(angle)
    private val paths = data.getJSONArray("paths").let { runs ->
        List(runs.length()) { i ->
            val run = runs.getJSONArray(i)
            IntArray(run.length()) { run.getInt(it) }
        }
    }
    private val radius = data.getInt("r") / 1000f
    private val solid = data.getInt("solid") != 0
    private val colors = data.getJSONArray("colors")
    private val near = Color.parseColor(colors.getString(0))
    private val far = Color.parseColor(colors.getString(1))
    private val gradient = LinearGradient(-.24f, -.3f, .19f, .32f, near, far, Shader.TileMode.CLAMP)
    private val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private var last = -1f
    private var lastLogo = false

    fun draw(canvas: Canvas, pen: Paint, progress: Float, logo: Boolean, ink: Int?) {
        if (progress != last || logo != lastLogo) {
            last = progress
            lastLogo = logo
            path.rewind()
            path.fillType = Path.FillType.EVEN_ODD
            for (points in paths) {
                val tip = (if (logo) .08f else -.055f) + .23f * points[0]
                for (i in 1 until points.size step 3) {
                    val y = (.5f - points[i] / 1000f) * .34f
                    val x = points[i + 1] / 1000f
                    val endY = points[i + 2] / 1000f
                    val x1 = mix(tip - abs(y), c * x - s * endY, progress)
                    val y1 = mix(y, s * x + c * endY, progress)
                    if (i == 1) path.moveTo(x1, y1) else path.lineTo(x1, y1)
                }
                if (solid) path.close()
            }
        }
        canvas.save()
        canvas.rotate(-turn * progress)
        pen.style = if (solid) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        pen.strokeWidth = mix(if (logo) .104f else .132f, radius * 2f, progress)
        pen.color = ink ?: Color.WHITE
        if (ink == null) pen.shader = gradient
        canvas.drawPath(path, pen)
        pen.shader = null
        canvas.restore()
    }
}

/**
 * See docs/design/festival-atlas.js for the sheet layout. The 448px detail layers and card borders are
 * separate from the outlines, so recolouring and morphing don't require per-frame textures.
 */
internal class FestivalArt(assets: AssetManager, val day: Festival, private val sample: Int = 1) {
    private companion object {
        const val TILE = 448
        const val FIRST_CLIP = 23
        const val CLIP_FRAMES = 36
        // The handle and all four blades in child.json meet above the centre of the tile.
        const val PINWHEEL_HUB_Y = -.06f
        const val HANDLE_STRIP = 64
    }
    private val base = "festivals/" + day.art
    private val data = assets.open("$base.json").bufferedReader().use { JSONObject(it.readText()) }
    private val atlas = assets.open("$base.webp").use {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        requireNotNull(BitmapFactory.decodeStream(it, null, options))
    }
    val sky = data.getJSONArray("sky").let {
        Color.parseColor(it.getString(0)) to Color.parseColor(it.getString(1))
    }
    private val layers = data.getJSONArray("layers").let { array ->
        List(array.length()) { Stroke(array.getJSONObject(it), data.getInt("spin").toFloat()) }
    }
    private val dp = 1f / data.getDouble("pixelsPerDp").toFloat()
    private val frames = data.getJSONArray("frames").let { entries ->
        Array(entries.length()) { i ->
            val frame = entries.getJSONArray(i)
            IntArray(6) { frame.getInt(it) }
        }
    }
    private val fit = data.getInt("fit") / 1000f
    private val particles = data.getInt("particles")
    val moves = data.getJSONArray("moves").let { array -> List(array.length()) { array.getString(it) } }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private var cutoutColor = 0
    private var cutout: android.graphics.PorterDuffColorFilter? = null
    private val src = Rect()
    private val dst = RectF()
    private val cake = if (day == Festival.DEVELOPER_BIRTHDAY) FestivalArt(assets, Festival.BIRTHDAY, sample = 2) else null
    private val gold by lazy { LinearGradient(0f, -190f, 50f, 260f, 0xFFFFE9AE.toInt(), 0xFFFFA73E.toInt(), Shader.TileMode.CLAMP) }
    private val skyBlue by lazy { LinearGradient(-75f, -170f, 80f, 250f, 0xFF486DE2.toInt(), 0xFF17A29C.toInt(), Shader.TileMode.CLAMP) }
    private val digits = Path()
    private var lastNumber = 0
    private var digitCount = 0
    private var digitWidth = 0f

    private fun tile(canvas: Canvas, x: Int, y: Int, w: Int, h: Int, alpha: Float = 1f) {
        src.set(x / sample, y / sample, (x + w) / sample, (y + h) / sample)
        pen.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        canvas.drawBitmap(atlas, src, dst, pen)
        pen.alpha = 255
    }

    fun particle(canvas: Canvas, index: Int, x: Float, y: Float, r: Float, alpha: Float, dark: Boolean) {
        dst.set(x - r, y - r, x + r, y + r)
        tile(canvas, TILE + index % particles * 64, if (dark) 768 else 704, 64, 64, alpha)
    }

    fun border(canvas: Canvas, ledge: Ledge, dark: Boolean) {
        val fill = (ledge.fill * 1.8f).coerceIn(0f, 1f)
        if (fill == 0f) return
        val height = min(27f, ledge.width * .12f) * (.35f + .65f * fill)
        dst.set(ledge.x, ledge.y - height, ledge.x + ledge.width, ledge.y + height)
        tile(canvas, TILE, if (dark) 576 else 448, 768, 128, fill * .88f)
    }

    /** Cropped frames retain the original offset from the feet. */
    fun companion(canvas: Canvas, mood: Mood, elapsed: Float, walked: Float, activity: Int?) {
        val index = when {
            activity != null -> FIRST_CLIP + activity * CLIP_FRAMES + (elapsed * 12).toInt() % CLIP_FRAMES
            mood == Mood.WALK -> 1 + (walked * .86f).toInt() % 8
            mood == Mood.WAVE -> 9 + (elapsed / .22f).toInt().coerceIn(0, 7)
            mood == Mood.SLEEP -> 17 + (elapsed / .42f).toInt() % 4
            mood == Mood.HELD -> 21
            mood == Mood.FALL -> 22
            else -> 0
        }
        val frame = frames[index]
        val left = frame[4] * dp
        val top = frame[5] * dp
        dst.set(left, top, left + frame[2] * dp, top + frame[3] * dp)
        tile(canvas, frame[0], frame[1], frame[2], frame[3])
    }

    private fun shape(canvas: Canvas, p: Float, logo: Boolean, dark: Boolean, ink: Int?, handle: Boolean = false) {
        // The costly normals, edge light and shadow are computed by the exporter once.
        // Only the short transition and recoloured marks need the vector paths at runtime.
        val glass = if (ink == null) ease((p - .8f) * 5f) else 0f
        if (glass < .999f) {
            if (glass > 0f) canvas.saveLayerAlpha(-.6f, -.6f, .6f, .6f, ((1f - glass) * 255).toInt())
            val first = if (day == Festival.CHILD && !handle) 1 else 0
            val end = if (handle) 1 else layers.size
            for (i in first until end) layers[i].draw(canvas, pen, p, logo, ink)
            if (glass > 0f) canvas.restore()
        }
        if (glass == 0f) return
        if (handle) {
            val halfWidth = HANDLE_STRIP * .5f / TILE
            val x = TILE * 3 - HANDLE_STRIP * (if (dark) 1 else 2)
            dst.set(-halfWidth, -.5f, halfWidth, .5f)
            tile(canvas, x, TILE, HANDLE_STRIP, TILE, glass)
        } else {
            dst.set(-.5f, -.5f, .5f, .5f)
            tile(canvas, if (dark) TILE else 0, 0, TILE, TILE, glass)
        }
    }

    private fun details(canvas: Canvas, p: Float, dark: Boolean, background: Int?) {
        if (p <= .87f) return
        if (background != null) {
            if (cutoutColor != background || cutout == null) {
                cutoutColor = background
                cutout = android.graphics.PorterDuffColorFilter(background, android.graphics.PorterDuff.Mode.SRC_IN)
            }
            pen.colorFilter = cutout
        }
        dst.set(-.5f, -.5f, .5f, .5f)
        tile(canvas, if (dark) 0 else 2 * TILE, if (dark) TILE else 0, TILE, TILE, (p - .87f) / .13f)
        pen.colorFilter = null
    }

    private fun openGift(canvas: Canvas, dark: Boolean, ink: Int?, time: Float, pulse: Float, background: Int?) {
        val lift = ease(pulse / .58f)
        val rise = ease((pulse - .19f) / .62f)
        if (rise > 0f) {
            canvas.save()
            canvas.translate(0f, .16f * (1f - rise))
            val scale = .73f * overshoot(rise)
            canvas.scale(scale, scale)
            cake?.draw(canvas, 1f, false, dark, ink, time, 9f, 0, false, background)
            canvas.restore()
        }
        if (rise < 1f) {
            // Separate the lid and base along the seam. Do not clip the emerging cake.
            for (lid in listOf(true, false)) {
                val visible = 1f - (if (lid) lift * lift else rise)
                if (visible <= 0f) continue
                canvas.save()
                if (lid) {
                    canvas.translate(.14f * lift, -.23f * lift)
                    canvas.rotate(25f * lift, 0f, -.05f)
                    canvas.clipRect(-.5f, -.5f, .5f, -.045f)
                } else {
                    canvas.translate(0f, .10f * rise)
                    canvas.clipRect(-.5f, -.045f, .5f, .5f)
                }
                canvas.saveLayerAlpha(-.5f, -.5f, .5f, .5f, (255 * visible).toInt())
                shape(canvas, 1f, false, dark, ink)
                details(canvas, 1f, dark, background)
                canvas.restore()
                canvas.restore()
            }
        }
        if (pulse < 1.1f) sparks(canvas, pulse / 1.1f, 0f, -.08f, .34f, ink)
    }

    private fun ease(t: Float): Float {
        val f = t.coerceIn(0f, 1f)
        return f * f * (3f - 2f * f)
    }

    fun draw(
        canvas: Canvas, progress: Float, logo: Boolean, dark: Boolean, ink: Int?,
        time: Float, pulse: Float, number: Int, opened: Boolean, materialBackground: Int? = null
    ) {
        canvas.save()
        val scale = mix(1f, fit * if (logo) .67f else 1f, progress)
        canvas.scale(scale, scale)
        if (logo) canvas.translate(0f, -.043f * progress)
        val bounce = sin(PI.toFloat() * (pulse / .62f).coerceIn(0f, 1f))
        val enlargement = 1f + .055f * bounce
        val pinwheel = day == Festival.CHILD
        if (!pinwheel) canvas.scale(enlargement, enlargement)
        val anniversary = day == Festival.ANNIVERSARY
        when {
            day == Festival.DEVELOPER_BIRTHDAY && opened -> {
                openGift(canvas, dark, ink, time, pulse, materialBackground)
            }
            number > 0 && (anniversary || day == Festival.NEW_YEAR) -> {
                // Android rounds advances at tiny text sizes. Build the outline in pixels
                // and only then scale to the unit square, so the 1 and 0 remain separate.
                if (number != lastNumber) {
                    lastNumber = number
                    val text = number.toString()
                    digitCount = text.length
                    pen.textSize = if (digitCount > 2) 370f else 520f
                    pen.isFakeBoldText = true
                    pen.textAlign = Paint.Align.LEFT
                    val width = pen.measureText(text)
                    digitWidth = width / digitCount / 1000f
                    digits.rewind()
                    pen.getTextPath(text, 0, digitCount, -width / 2f, if (anniversary) 250f else 190f, digits)
                }
                pen.style = Paint.Style.FILL
                pen.color = ink ?: Color.WHITE
                if (ink == null) pen.shader = if (dark) gold else skyBlue
                canvas.save()
                canvas.scale(.001f, .001f)
                canvas.drawPath(digits, pen)
                pen.shader = null
                canvas.restore()
                if (anniversary) {
                    for (i in 0 until digitCount) {
                        val x = (i - (digitCount - 1) / 2f) * digitWidth
                        val top = if (digitCount > 2) -.013f else -.12f
                        pen.color = ink ?: 0xFFAD733D.toInt()
                        pen.strokeWidth = .012f
                        canvas.drawLine(x, top, x, top - .06f, pen)
                        flame(canvas, x, top - .083f, time + i, ink)
                    }
                }
            }
            else -> {
                when (day) {
                    Festival.APRIL_FOOLS -> if (opened) canvas.rotate(180f * ease(pulse / .55f))
                    Festival.SPRING_FESTIVAL -> canvas.rotate(360f * ease(pulse / .92f))
                    Festival.FATHER, Festival.LANTERN, Festival.LABOUR -> canvas.rotate(3f * sin(time * 1.6f) + 13f * bounce)
                    Festival.LUNAR_EVE -> canvas.rotate(1.8f * sin(time * 1.5f) + 8f * bounce * sin(pulse * 28f), 0f, -.32f)
                    Festival.EASTER -> canvas.rotate(2.4f * sin(time * 1.6f) + 10f * bounce, 0f, .2f)
                    Festival.THANKSGIVING -> canvas.rotate(4f * sin(time * 1.25f) + 12f * bounce)
                    Festival.EID, Festival.MID_AUTUMN -> canvas.translate(0f, .011f * sin(time * 1.3f))
                    Festival.VALENTINE -> {
                        val beat = 1f + .024f * sin(time * 3.5f)
                        canvas.scale(beat, beat)
                    }
                    else -> Unit
                }
                if (pinwheel) {
                    // Keep the handle behind the blades and the cap in front. Only the blades
                    // spin and bounce, including during the transition to the glass texture.
                    shape(canvas, progress, logo, dark, ink, handle = true)
                    canvas.save()
                    val angle = time * 22f * ease(progress) + 360f * ease(pulse / 1.4f)
                    canvas.rotate(angle, 0f, PINWHEEL_HUB_Y)
                    canvas.scale(enlargement, enlargement, 0f, PINWHEEL_HUB_Y)
                    shape(canvas, progress, logo, dark, ink)
                    canvas.restore()
                } else {
                    shape(canvas, progress, logo, dark, ink)
                }
                details(canvas, progress, dark, materialBackground)
                if (progress > .88f) {
                    if (day == Festival.QINGMING || day == Festival.BIRTHDAY) {
                        if (day == Festival.QINGMING) {
                            flame(canvas, -.127f, -.24f, time, ink)
                            flame(canvas, .127f, -.165f, time + 2f, ink)
                        } else flame(canvas, 0f, -.318f, time * 3f, ink)
                    }
                    if (day == Festival.NEW_YEAR || day == Festival.NATIONAL) {
                        fireworks(canvas, time, pulse, ink)
                    } else if (day != Festival.QINGMING && day != Festival.APRIL_FOOLS && pulse < .95f) {
                        sparks(canvas, pulse / .95f, 0f, 0f, .38f, ink)
                    }
                }
            }
        }
        canvas.restore()
    }

    private val glow by lazy {
        RadialGradient(0f, 0f, 1f, 0xB3FFC45A.toInt(), 0x00FFC260, Shader.TileMode.CLAMP)
    }
    private val drop = Path().apply {
        moveTo(0f, -1.25f)
        cubicTo(-.24f, -.55f, -.71f, -.22f, -.56f, .45f)
        cubicTo(-.4f, 1.16f, .4f, 1.16f, .56f, .45f)
        cubicTo(.72f, -.25f, .18f, -.83f, 0f, -1.25f)
        close()
    }

    private fun flame(canvas: Canvas, x: Float, y: Float, time: Float, ink: Int?) {
        val quiet = day == Festival.QINGMING
        val height = (if (quiet) .029f else .046f) * (1f + (if (quiet) .04f else .10f) * sin(time))
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(height, height)
        canvas.rotate((if (quiet) 2f else 6f) * sin(1.27f * time), 0f, .85f)
        pen.style = Paint.Style.FILL
        if (ink == null) {
            canvas.save()
            canvas.scale(2.8f, 2.8f)
            pen.shader = glow
            pen.alpha = if (quiet) 100 else 210
            canvas.drawCircle(0f, 0f, 1f, pen)
            pen.shader = null
            canvas.restore()
        }
        pen.color = ink ?: if (quiet) 0xFFD7C8A8.toInt() else 0xFFFFB02F.toInt()
        canvas.drawPath(drop, pen)
        pen.color = 0xFFFFF6DC.toInt()
        canvas.translate(0f, .26f)
        canvas.scale(.52f, .58f)
        canvas.drawPath(drop, pen)
        canvas.restore()
    }

    private fun fireworks(canvas: Canvas, time: Float, pulse: Float, ink: Int?) {
        val elapsed = if (pulse < 2.4f) pulse else time % 4.8f
        sparks(canvas, elapsed / 1.48f, .05f, -.075f, .39f, ink)
        sparks(canvas, (elapsed - .52f) / 1.13f, -.215f, .20f, .21f, ink)
        if (pulse < 2.4f) sparks(canvas, (elapsed - .95f) / 1.35f, .22f, -.22f, .17f, ink)
    }

    private fun sparks(canvas: Canvas, q: Float, x: Float, y: Float, radius: Float, ink: Int?) {
        if (q !in 0f..1f) return
        val r = radius * (1f - (1f - q) * (1f - q))
        val fall = .135f * q * q
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = .009f
        for (i in 0..19) {
            pen.color = ink ?: when (i % 3) {
                0 -> 0xFFFFB94D.toInt()
                1 -> 0xFFFF829C.toInt()
                else -> 0xFF73BEDF.toInt()
            }
            pen.alpha = ((1f - q) * 245f).toInt()
            val angle = i * PI.toFloat() * .1f + radius * 6f
            val dx = r * cos(angle) * if (i % 2 == 0) 1f else .77f
            val dy = r * sin(angle) * if (i % 2 == 0) 1f else .77f
            canvas.drawLine(x + dx * .84f, y + dy * .84f + fall * .6f, x + dx, y + dy + fall, pen)
        }
    }
}
