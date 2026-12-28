package com.eggfine.hypergo.ui.tribute

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.eggfine.hypergo.alive.AliveScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** The curves that Flyme uses most: things that arrive, that arrive with life, and that only change. */
internal val Arrive = CubicBezierEasing(.35f, .56f, .2f, 1f)
internal val Alive = CubicBezierEasing(.33f, 1.07f, .19f, 1f)
internal val Even = CubicBezierEasing(.33f, 0f, .67f, 1f)

/** The blue of a finger in the guides of Flyme. */
internal val FINGER = Color(0xFF2878FF)

internal enum class Feel { TICK, TAP, PRESS, DONE }

/** The small phone that the features are shown on. All lengths are in dp of the real screen. */
internal class Craft(
    val w: Float, val h: Float, val scope: CoroutineScope, val icons: Map<String, ImageBitmap>,
    val words: Map<Int, String>, val era: Era, val wallpaper: (AliveScene) -> Unit, val feel: (Feel) -> Unit, val sound: (Tone) -> Unit
)

/**
 * One feature that can be tried out. It draws itself and answers to a finger, no matter whether that is the user's
 * or the blue one that shows how it goes.
 */
internal abstract class Trick(protected val c: Craft) {
    protected val w = c.w
    protected val h = c.h
    var done by mutableStateOf(false)
        protected set

    /** What the wallpaper shows at the start. */
    open val scene: AliveScene get() = AliveScene.UNLOCKED

    /** Whether it moves on its own, so that it has to be drawn again all the time. */
    open val breathes get() = false

    open fun down(x: Float, y: Float) = Unit
    open fun move(x: Float, y: Float) = Unit
    open fun up(x: Float, y: Float) = Unit

    /** Two fingers are now [by] times as far apart as when they came. */
    open fun pinch(by: Float) = Unit
    open fun release() = Unit
    abstract suspend fun show(hand: Hand)
    abstract fun DrawScope.draw(clock: Float)

    protected fun go(block: suspend CoroutineScope.() -> Unit): Job = c.scope.launch(block = block)
    protected fun value(start: Float = 0f) = Animatable(start)
    protected fun finish(after: Long = 0) = go { delay(after); if (!done) { c.feel(Feel.DONE); done = true } }
    protected suspend fun Animatable<Float, *>.to(goal: Float, millis: Int = 420, curve: Easing = Arrive) { animateTo(goal, tween(millis, easing = curve)) }

    // ---- What Flyme looks like ----

    protected val full = Rect(0f, 0f, w, h)

    /** What the older phones have under their screen. The home screen ends above it. */
    protected open val foot get() = 0f

    /** Four columns, the lines of that time under what stood over them, and the dock. */
    protected fun cell(i: Int): Offset {
        val h = h - foot
        val dock = h - if (foot > 0f) 50f else 82f
        if (i >= 20) { val n = c.era.desk.keys.count { it >= 20 }; return Offset(14f + (w - 28f) * (i - 20 + .5f) / n, dock) }
        val top = if (c.era.head == null) (if (foot > 0f) 40f else 92f) else 172f
        val rows = c.era.rows
        // A few lines stay together over the dock, as they did.
        val pitch = minOf((dock - 58f - top) / rows, 124f)
        return Offset(14f + (w - 28f) * (i % 4 + .5f) / 4, dock - 58f - pitch * (rows - i / 4 - .5f))
    }

    /** The place of an icon on the home screen. */
    protected fun spot(name: String) = c.era.desk.entries.first { it.value == name }.key
    protected fun nearestCell(x: Float, y: Float) = c.era.desk.keys.minBy { (cell(it) - Offset(x, y)).getDistanceSquared() }
    protected fun around(center: Offset, size: Float) = Rect(center, size / 2)

    protected fun DrawScope.icon(name: String, at: Offset, size: Float = 56f, alpha: Float = 1f, corner: Float = c.era.corner) {
        if (alpha <= 0f) return
        val box = around(at, size)
        val own = if (c.era.number == 0) null else AgeIcons.find(c.era.number, name)
        if (own != null || c.era.number in AgeIcons.leaves && name == "calendar") return original(own, box, alpha)
        val picture = c.icons[name]
        val shape = Path().apply { addRoundRect(RoundRect(box, CornerRadius(size * corner))) }
        if (picture == null) return drawPath(shape, Color(0xffd9dce2), alpha)
        clipPath(shape) {
            drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(box.left.toInt(), box.top.toInt()),
                IntSize(kotlin.math.ceil(size).toInt() + 1, kotlin.math.ceil(size).toInt() + 1), alpha)
        }
    }

    /** Square ones stood a little back, so that they did not look larger than the round ones. */
    private fun DrawScope.original(name: String?, box: Rect, alpha: Float) {
        val art = if (name != null) AgeIcons.art(name) else leaf ?: return
        val back = if (name == null && c.era.number > 2 || name != null && AgeIcons.fills(name)) .92f else 1f
        val size = box.width * back
        if (alpha < 1f) drawContext.canvas.saveLayer(box.inflate(box.width * .1f), LayerPaint.apply { this.alpha = alpha })
        withTransform({ translate(box.center.x - size / 2, box.center.y - size / 2); scale(size / 100f, size / 100f, Offset.Zero) }) {
            if (back == 1f) art() else clipPath(OUTLINE.apply { reset(); addRoundRect(RoundRect(0f, 0f, 100f, 100f, CornerRadius(c.era.corner * 100f))) }) { art() }
        }
        if (alpha < 1f) drawContext.canvas.restore()
    }
    private val leaf by lazy { AgeIcons.leaf(c.era.number)?.art() }

    protected fun DrawScope.desk(alpha: Float = 1f, except: Int = -1, pop: (Int) -> Float = { 1f }) {
        if (alpha <= 0f) return
        c.era.head?.let { faded(alpha * pop(1).coerceIn(0f, 1f)) { it(w, h) } }
        c.era.desk.forEach { (i, name) ->
            if (i == except) return@forEach
            val v = pop(i)
            if (v > 0f) icon(name, cell(i), ICON * (.72f + .28f * v), (alpha * v).coerceIn(0f, 1f))
        }
    }

    /** Draws something as one picture that lets through what is behind it. */
    protected fun DrawScope.faded(alpha: Float, draw: DrawScope.() -> Unit) {
        if (alpha <= 0f) return
        if (alpha < 1f) drawContext.canvas.saveLayer(full, LayerPaint.apply { this.alpha = alpha })
        draw()
        if (alpha < 1f) drawContext.canvas.restore()
    }

    /** Icons that come in from the middle outwards. */
    protected fun wave(v: Float, i: Int): Float {
        val far = (cell(i) - Offset(w / 2, h * .55f)).getDistance() / h
        return Alive.transform(((v * 1.6f - far * 1.1f)).coerceIn(0f, 1f))
    }

    protected fun DrawScope.block(x: Float, y: Float, width: Float, height: Float, color: Color = GREY, corner: Float = 6f, alpha: Float = 1f) =
        drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(corner), alpha = alpha)

    /** An app as the guides of Flyme draw it: a light page with quiet blocks. [turn] picks one of three pages. */
    protected fun DrawScope.page(box: Rect, corner: Float, turn: Int = 0, alpha: Float = 1f, shadow: Float = 0f, night: Boolean = false, strip: Boolean = c.era.strip) {
        if (alpha <= 0f || box.width <= 1f) return
        if (shadow > 0f) for (i in 1..6) drawRoundRect(Color.Black, box.topLeft - Offset(i * 3f, i * 3f - 8f),
            Size(box.width + i * 6f, box.height + i * 6f), CornerRadius(corner + i * 3f), alpha = .022f * shadow * alpha)
        val shape = Path().apply { addRoundRect(RoundRect(box, CornerRadius(corner))) }
        drawPath(shape, if (night) Color(0xFF18191C) else Color(0xFFFAFAFB), alpha)
        clipPath(shape) {
            withTransform({ translate(box.left, box.top); scale(box.width / w, box.width / w, Offset.Zero) }) { blocks(turn, alpha, night); if (strip && box.width >= w - 1f) drawRect(Color.Black, Offset.Zero, Size(w, 30f), alpha) }
        }
    }

    private fun DrawScope.blocks(turn: Int, alpha: Float, night: Boolean) {
        val grey = if (night) Color(0xFF2C2D32) else GREY
        val soft = if (night) Color(0xFF233252) else SOFT
        val m = 24f
        val across = w - 2 * m
        block(m, 58f, 96f, 20f, if (night) Color(0xFF3B3C42) else DARK, 6f, alpha)
        when (turn) {
            0 -> {
                block(m, 100f, across, 168f, grey, 18f * c.era.round, alpha)
                for (i in 0..3) block(m + (across - 58f) / 3 * i, 292f, 58f, 58f, grey, 18f * c.era.round, alpha)
                for (i in 0..3) row(m, 384f + i * 98f, across, alpha, grey)
            }
            1 -> for (i in 0..7) row(m, 104f + i * 92f, across, alpha, grey)
            else -> {
                val side = (across - 16f) / 2
                for (i in 0..5) block(m + (side + 16f) * (i % 2), 100f + (side * 1.18f + 16f) * (i / 2), side, side * 1.18f, if (i % 3 == 0) soft else grey, 18f * c.era.round, alpha)
            }
        }
    }

    private fun DrawScope.row(x: Float, y: Float, across: Float, alpha: Float, grey: Color) {
        block(x, y, 66f, 66f, grey, 18f * c.era.round, alpha)
        block(x + 84f, y + 12f, across * .52f, 14f, grey, 7f, alpha)
        block(x + 84f, y + 40f, across * .34f, 14f, grey, 7f, alpha)
    }

    /** The clock and what belongs to it, [shift] away from its place. */
    protected fun DrawScope.clockFace(alpha: Float, shift: Float = 0f) = faded(alpha.coerceIn(0f, 1f)) { withTransform({ translate(0f, shift) }) { c.era.face(this, w, h) } }

    protected fun DrawScope.glyph(kind: Glyph, at: Offset, color: Color, size: Float = 22f) = drawGlyph(kind, at, color, size)

    protected fun DrawScope.dot(at: Offset, clock: Float, alpha: Float = 1f, press: Float = 0f) = breathingDot(at, clock, alpha, press)

    protected fun DrawScope.text(value: String, x: Float, y: Float, size: Float, color: Color, thin: Boolean = false, brush: android.graphics.Shader? = null) =
        drawIntoCanvas {
            val paint = Pens.of(if (thin) Pens.light else Pens.medium, size, color)
            paint.shader = brush
            it.nativeCanvas.drawText(value, x, y - (paint.ascent() + paint.descent()) / 2, paint)
        }

    protected fun mix(a: Rect, b: Rect, t: Float) = Rect(a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t,
        a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t)

    /** An icon that grows into its app, as every app of Flyme opens. */
    protected fun DrawScope.opening(name: String, from: Offset, t: Float, turn: Int = 0, goal: Rect = full, corner: Float = 0f, size: Float = 56f) {
        val r = size * c.era.corner
        val box = mix(around(from, size), goal, t)
        page(box, r + (corner - r) * t, turn, (t * 3f).coerceAtMost(1f), if (corner > 0f) t else 1f - t)
        if (t < .5f) icon(name, box.center, box.width.coerceAtMost(box.height), 1f - t * 2f)
    }

    protected companion object {
        val GREY = Color(0xFFE6E7EB)
        val DARK = Color(0xFFD3D5DB)
        val SOFT = Color(0xFFD9E5FC)
        const val ICON = 56f
        private val LayerPaint by lazy { androidx.compose.ui.graphics.Paint() }
        private val OUTLINE by lazy { Path() }
    }
}

/** For the texts that belong to a picture. */
internal object Pens {
    val narrow: Typeface by lazy { Typeface.create("sans-serif-condensed", Typeface.NORMAL) }
    val medium: Typeface by lazy { Typeface.create(Typeface.DEFAULT, 500, false) }
    val bold: Typeface by lazy { Typeface.create(Typeface.DEFAULT, 700, false) }
    /** The numerals of the opening film are this thin. */
    val light: Typeface by lazy { Typeface.create(Typeface.DEFAULT, 300, false) }
    private val paint by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }

    fun of(face: Typeface, size: Float, color: Color): Paint = paint.apply {
        typeface = face
        textSize = size
        shader = null
        this.color = color.toArgb()
    }
}

/** The dot under the screen of the older phones. */
internal fun DrawScope.breathingDot(at: Offset, clock: Float, alpha: Float = 1f, press: Float = 0f) {
    if (alpha <= 0f) return
    val breath = .5f + .5f * sin(clock * 2f * PI.toFloat() / 3.2f)
    val glow = 34f + 10f * breath + 16f * press
    drawCircle(Brush.radialGradient(listOf(Color.White.copy((.20f + .22f * breath + .3f * press) * alpha), Color.Transparent), at, glow), glow, at)
    drawCircle(Color.White.copy(alpha), 6.5f + 1.5f * press, at)
}

/** Some of the apps that Flyme drew new icons for, all of them older than Flyme 4. */
internal val DRAWN = listOf(
    "com.tencent.mm", "com.tencent.mobileqq", "com.eg.android.AlipayGphone", "com.taobao.taobao",
    "com.sina.weibo", "com.netease.cloudmusic", "tv.danmaku.bili", "com.zhihu.android",
    "com.baidu.BaiduMap", "com.autonavi.minimap", "com.jingdong.app.mall", "com.sankuai.meituan",
    "com.netease.newsreader.activity", "com.xingin.xhs", "com.tencent.qqmusic", "com.youku.phone",
    "com.sdu.didi.psnger", "com.douban.frodo", "com.qiyi.video", "com.dianping.v1",
    "com.UCMobile", "com.coolapk.market", "com.tmall.wireless", "com.ximalaya.ting.android"
)

/** The blue finger. It does to a [Trick] what a real one would. */
internal class Hand(private val trick: () -> Trick?) {
    val place = Animatable(Offset.Zero, Offset.VectorConverter)
    val shown = Animatable(0f)
    /** Where the stroke began, for its trail. */
    var start by mutableStateOf(Offset.Zero)
        private set

    suspend fun down(x: Float, y: Float) {
        place.snapTo(Offset(x, y))
        start = place.value
        shown.animateTo(1f, tween(160, easing = Even))
        trick()?.down(x, y)
    }

    suspend fun to(x: Float, y: Float, millis: Int, curve: Easing = CubicBezierEasing(.4f, 0f, .3f, 1f)) {
        place.animateTo(Offset(x, y), tween(millis, easing = curve)) { trick()?.move(value.x, value.y) }
    }

    /** Follows the points at an even pace. */
    suspend fun along(points: List<Offset>, millis: Int) {
        val run = Animatable(0f)
        run.animateTo(1f, tween(millis, easing = LinearEasing)) {
            val at = value * (points.size - 1)
            val i = at.toInt().coerceAtMost(points.size - 2)
            val p = points[i] + (points[i + 1] - points[i]) * (at - i)
            trail(p)
        }
    }

    private var pending = Offset.Zero
    private fun trail(p: Offset) {
        pending = p
        trick()?.move(p.x, p.y)
        following = p
    }

    /** Set while the finger draws instead of gliding. */
    var following by mutableStateOf<Offset?>(null)
        private set

    suspend fun up() {
        val p = following ?: place.value
        if (following != null) { place.snapTo(p); following = null; start = p }
        trick()?.up(p.x, p.y)
        shown.animateTo(0f, tween(220, easing = Even))
    }

    /** The second finger lies opposite to the first, seen from here. */
    var twin by mutableStateOf<Offset?>(null)
        private set

    /** Two fingers around [middle], which go from [near] to [far]. */
    suspend fun pinch(middle: Offset, near: Offset, far: Offset, millis: Int) {
        place.snapTo(middle + near)
        start = place.value
        twin = middle
        shown.animateTo(1f, tween(200, easing = Even))
        trick()?.down(place.value.x, place.value.y)
        place.animateTo(middle + far, tween(millis, easing = CubicBezierEasing(.4f, 0f, .3f, 1f))) {
            trick()?.pinch((value - middle).getDistance() / near.getDistance())
        }
        delay(140)
        trick()?.release()
        shown.animateTo(0f, tween(220, easing = Even))
        twin = null
    }

    suspend fun tap(x: Float, y: Float, hold: Long = 60) {
        down(x, y)
        delay(hold)
        up()
    }

    suspend fun hide() {
        following = null
        twin = null
        shown.snapTo(0f)
    }
}

internal enum class Glyph { BACK, MENU, SEARCH, SHARE, PLUS, HEART, STAR, WIFI, BLUETOOTH, DATA, TORCH, ROTATE, PLANE, MOON, SOUND, FINGERPRINT, PHONE, MESSAGE, LOCK, UP, SYNC, SATELLITE, BRIGHT, SHAKE, PEN, RUBBER }

internal fun DrawScope.drawGlyph(kind: Glyph, at: Offset, color: Color, size: Float) {
    val u = size / 24f
    fun p(x: Float, y: Float) = at + Offset((x - 12f) * u, (y - 12f) * u)
    val line = Stroke(1.9f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    fun lines(points: List<Offset>, close: Boolean = false) = drawPath(Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        if (close) close()
    }, color, style = line)
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float) =
        drawArc(color, from, sweep, false, p(x - r, y - r), Size(2 * r * u, 2 * r * u), style = line)
    when (kind) {
        Glyph.BACK -> lines(listOf(p(14.5f, 5f), p(8f, 12f), p(14.5f, 19f)))
        Glyph.MENU -> for (y in listOf(5.5f, 12f, 18.5f)) drawCircle(color, 1.7f * u, p(12f, y))
        Glyph.SEARCH -> { arc(10.8f, 10.8f, 6f, 0f, 360f); lines(listOf(p(15.4f, 15.4f), p(19.5f, 19.5f))) }
        Glyph.SHARE -> { lines(listOf(p(12f, 15f), p(12f, 4.5f))); lines(listOf(p(8f, 8.2f), p(12f, 4.2f), p(16f, 8.2f))); lines(listOf(p(5f, 12.5f), p(5f, 19.5f), p(19f, 19.5f), p(19f, 12.5f))) }
        Glyph.PLUS -> { lines(listOf(p(12f, 4.5f), p(12f, 19.5f))); lines(listOf(p(4.5f, 12f), p(19.5f, 12f))) }
        Glyph.HEART -> drawPath(Path().apply {
            val a = p(12f, 19.6f); moveTo(a.x, a.y)
            fun c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) { val q = p(x1, y1); val r = p(x2, y2); val s = p(x, y); cubicTo(q.x, q.y, r.x, r.y, s.x, s.y) }
            c(4f, 14f, 3.6f, 10f, 4f, 8.6f); c(5f, 4.4f, 10.4f, 4f, 12f, 7.6f); c(13.6f, 4f, 19f, 4.4f, 20f, 8.6f); c(20.4f, 10f, 20f, 14f, 12f, 19.6f)
        }, color, style = line)
        Glyph.STAR -> lines(List(10) { val r = if (it % 2 == 0) 8.6f else 3.9f; val a = (-90f + it * 36f) * PI.toFloat() / 180f; p(12f + r * kotlin.math.cos(a), 12.6f + r * sin(a)) }, close = true)
        Glyph.WIFI -> { arc(12f, 18f, 11.5f, -135f, 90f); arc(12f, 18f, 7f, -135f, 90f); drawCircle(color, 1.8f * u, p(12f, 17.6f)) }
        Glyph.BLUETOOTH -> lines(listOf(p(7f, 8f), p(16.5f, 16f), p(12f, 20f), p(12f, 4f), p(16.5f, 8f), p(7f, 16f)))
        Glyph.DATA -> { lines(listOf(p(8.5f, 19f), p(8.5f, 5.5f), p(5f, 9f))); lines(listOf(p(15.5f, 5f), p(15.5f, 18.5f), p(19f, 15f))) }
        Glyph.TORCH -> { lines(listOf(p(7.5f, 4.5f), p(16.5f, 4.5f), p(16.5f, 8f), p(14f, 11.5f), p(14f, 19.5f), p(10f, 19.5f), p(10f, 11.5f), p(7.5f, 8f)), close = true); lines(listOf(p(12f, 13.6f), p(12f, 15.4f))) }
        Glyph.ROTATE -> { arc(12f, 12f, 7.4f, -60f, 280f); lines(listOf(p(12.4f, 3.2f), p(15.8f, 5.6f), p(13.2f, 8.8f))) }
        Glyph.PLANE -> lines(listOf(p(12f, 3.4f), p(13.6f, 5f), p(13.6f, 9.6f), p(20.6f, 14f), p(20.6f, 15.8f), p(13.6f, 13.8f), p(13.6f, 18f), p(15.8f, 20.2f), p(8.2f, 20.2f), p(10.4f, 18f), p(10.4f, 13.8f), p(3.4f, 15.8f), p(3.4f, 14f), p(10.4f, 9.6f), p(10.4f, 5f)), close = true)
        Glyph.MOON -> drawPath(Path().apply {
            val a = p(19.4f, 14.4f); moveTo(a.x, a.y)
            fun c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) { val q = p(x1, y1); val r = p(x2, y2); val s = p(x, y); cubicTo(q.x, q.y, r.x, r.y, s.x, s.y) }
            c(12f, 17f, 6.6f, 10.6f, 9.8f, 4.4f); c(3.6f, 6f, 2.4f, 14.4f, 7.4f, 18f); c(11.8f, 21.2f, 17.6f, 19.4f, 19.4f, 14.4f); close()
        }, color, style = line)
        Glyph.SOUND -> { lines(listOf(p(4f, 9.4f), p(7.6f, 9.4f), p(12.4f, 5f), p(12.4f, 19f), p(7.6f, 14.6f), p(4f, 14.6f)), close = true); arc(12f, 12f, 5f, -40f, 80f); arc(12f, 12f, 8.6f, -40f, 80f) }
        Glyph.PHONE -> drawPath(Path().apply {
            fun c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) { val q = p(x1, y1); val r = p(x2, y2); val s = p(x, y); cubicTo(q.x, q.y, r.x, r.y, s.x, s.y) }
            val a = p(5.2f, 5.2f); moveTo(a.x, a.y)
            c(6.6f, 3.4f, 8.4f, 3.6f, 9.2f, 5.2f); c(10.2f, 7.4f, 10.4f, 8.4f, 8.6f, 9.8f); c(9.6f, 12.4f, 11.4f, 14.2f, 14.2f, 15.4f); c(15.6f, 13.6f, 16.6f, 13.8f, 18.8f, 14.8f); c(20.4f, 15.6f, 20.6f, 17.4f, 18.8f, 18.8f)
            c(13.6f, 21.6f, 2.4f, 10.4f, 5.2f, 5.2f); close()
        }, color)
        Glyph.MESSAGE -> lines(listOf(p(4f, 5f), p(20f, 5f), p(20f, 16.4f), p(11.6f, 16.4f), p(8f, 20f), p(8f, 16.4f), p(4f, 16.4f)), close = true)
        Glyph.LOCK -> { lines(listOf(p(5f, 11f), p(19f, 11f), p(19f, 20f), p(5f, 20f)), close = true); lines(listOf(p(8f, 11f), p(8f, 7.4f))); arc(12f, 7.6f, 4f, 180f, 180f); lines(listOf(p(16f, 7.4f), p(16f, 11f))) }
        Glyph.UP -> for (y in listOf(11f, 17f)) lines(listOf(p(4.6f, y), p(12f, y - 6f), p(19.4f, y)))
        Glyph.SYNC -> { arc(12f, 12f, 7.4f, 200f, 130f); arc(12f, 12f, 7.4f, 20f, 130f); lines(listOf(p(18.6f, 5.4f), p(18.8f, 9.2f), p(15f, 9.2f))); lines(listOf(p(5.4f, 18.6f), p(5.2f, 14.8f), p(9f, 14.8f))) }
        Glyph.SATELLITE -> { lines(listOf(p(5f, 8f), p(16f, 19f))); drawArc(color, 45f, 180f, false, p(2.7f, 5.7f), Size(15.6f * u, 15.6f * u), style = line); arc(12f, 12f, 4f, -90f, 90f); arc(12f, 12f, 8f, -90f, 90f) }
        Glyph.BRIGHT -> { drawCircle(color, 4.6f * u, at, style = line); for (i in 0..7) { val a = i * PI.toFloat() / 4; drawLine(color, at + Offset(kotlin.math.cos(a), sin(a)) * (7.6f * u), at + Offset(kotlin.math.cos(a), sin(a)) * (9.8f * u), 1.9f * u, StrokeCap.Round) } }
        Glyph.SHAKE -> { lines(listOf(p(8.4f, 5f), p(15.6f, 5f), p(15.6f, 19f), p(8.4f, 19f)), close = true); for (x in listOf(5.2f, 18.8f)) lines(listOf(p(x, 8f), p(x, 16f))) }
        Glyph.PEN -> lines(listOf(p(5f, 8f), p(15f, 5f), p(7f, 12f), p(19f, 9.4f), p(9f, 19f)))
        Glyph.RUBBER -> { lines(listOf(p(9f, 5f), p(19f, 5f), p(14.6f, 19f), p(4.6f, 19f)), close = true); lines(listOf(p(6.4f, 13.4f), p(16.4f, 13.4f))) }
        Glyph.FINGERPRINT -> { for (i in 0..3) arc(12f, 13f, 2.2f + i * 2.5f, 180f - i * 8f, 180f + i * 16f); lines(listOf(p(12f, 13f), p(12f, 18.5f))); lines(listOf(p(16.7f, 14f), p(16.2f, 18.8f))); lines(listOf(p(7.3f, 14f), p(7.6f, 17.6f))) }
    }
}
