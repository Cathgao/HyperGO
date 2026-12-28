package com.eggfine.hypergo.ui.tribute

import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.hook.rules.gesture.IndexGrid
import com.eggfine.hypergo.hook.rules.gesture.cornerPoints
import com.eggfine.hypergo.hook.rules.gesture.cornerSelection
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Flyme 6: the third axis. An icon rises before it spreads into its app. */
internal class LiftTrick(c: Craft) : Trick(c) {
    private val lift = value()
    private val open = value()
    private var chosen by mutableIntStateOf(6)
    private var busy = false

    override fun down(x: Float, y: Float) {
        if (busy) return
        chosen = nearestCell(x, y)
        c.feel(Feel.TICK)
        go { lift.to(1f, 220, Alive) }
    }
    override fun up(x: Float, y: Float) {
        if (busy) return
        busy = true
        go { delay(90); c.feel(Feel.TAP); launch { lift.to(0f, 520, Even) }; open.to(1f, 620); finish(700) }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        val at = cell(6)
        hand.down(at.x, at.y)
        delay(420)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        val name = c.era.desk.getValue(chosen)
        val at = cell(chosen)
        desk(1f - .5f * open.value, except = chosen)
        val up = lift.value
        for (i in 1..7) drawRoundRect(Color.Black, at + Offset(-28f - i * 3f, -28f - i * 3f + 12f * up), Size(56f + i * 6f, 56f + i * 6f), CornerRadius(56f * c.era.corner + i * 3f), alpha = .035f * up)
        opening(name, at - Offset(0f, 7f * up * (1f - open.value)), open.value, 1, size = 56f * (1f + .16f * up))
    }
}

/** Flyme 6: what is running lies side by side. */
internal class CardsTrick(c: Craft) : Trick(c) {
    private val open = value()
    private val shift = value()
    private val flick = value()
    private var start = Offset.Zero
    private var base = 0f
    private var way = 0
    private val gap = w * .70f
    private val names = listOf("music", "browser", "gallery")

    override fun down(x: Float, y: Float) { start = Offset(x, y); base = shift.value; way = 0 }
    override fun move(x: Float, y: Float) {
        val by = Offset(x, y) - start
        if (open.value < 1f) { if (start.y > h - 130f) go { open.snapTo((-by.y / (h * .42f)).coerceIn(0f, .98f)) }; return }
        if (way == 0 && by.getDistance() > 12f) way = if (abs(by.x) > abs(by.y)) 1 else 2
        if (way == 1) go { shift.snapTo((base - by.x / gap).coerceIn(-.25f, 2.25f)) }
        if (way == 2) go { flick.snapTo((-by.y / h).coerceIn(-.04f, 1f)) }
    }
    override fun up(x: Float, y: Float) {
        when {
            open.value < 1f -> go { if (open.value > .25f) { c.feel(Feel.TAP); open.to(1f, 380) } else open.to(0f, 280) }
            way == 1 -> { val goal = (if (x < start.x) kotlin.math.ceil(shift.value) else kotlin.math.floor(shift.value)).coerceIn(0f, 2f); c.feel(Feel.TICK); go { shift.to(goal, 460) } }
            way == 2 && flick.value > .12f -> go { c.feel(Feel.PRESS); flick.to(1f, 300); finish(500) }
            way == 2 -> go { flick.to(0f, 260) }
        }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        hand.down(w * .5f, h - 40f); hand.to(w * .5f, h * .52f, 520); hand.up()
        delay(420)
        hand.down(w * .78f, h * .5f); hand.to(w * .2f, h * .5f, 420); hand.up()
        delay(460)
        hand.down(w * .5f, h * .55f); hand.to(w * .5f, h * .24f, 300); hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        val t = open.value
        val small = around(Offset(w / 2, h * .49f), 1f).let { val s = .64f; Rect(Offset(w / 2, h * .49f) - Offset(w * s / 2, h * s / 2), Size(w * s, h * s)) }
        for (i in 2 downTo 0) {
            val x = (i - shift.value) * gap + if (i > 0 && t < 1f) (1f - t) * w * .5f else 0f
            val gone = if (abs(shift.value - i) < .5f) flick.value else 0f
            val goal = small.translate(x, -gone * h)
            val box = if (i == 0) mix(full, goal, t) else goal
            page(box, 26f * t, i, if (i == 0) 1f else t, t)
            icon(names[i], Offset(goal.left + 26f, small.top - 28f - gone * h), 30f, t * (1f - gone * 2f).coerceAtLeast(0f))
        }
    }
}

/** Flyme 7: along the edge to a letter, and sideways onto the app. */
internal class IndexTrick(c: Craft) : Trick(c) {
    private val shown = value()
    private val lift = value()
    private val open = value()
    private var group by mutableIntStateOf(2)
    private var picked by mutableIntStateOf(-1)
    private var active = false
    /** The apps of that home screen by the first letter of their Chinese names. */
    private val groups = listOf(
        "B" to listOf("notes"), "D" to listOf("phone"), "J" to listOf("calculator"), "L" to listOf("browser"), "R" to listOf("calendar"),
        "S" to listOf("settings", "clock", "video", "safe"), "T" to listOf("gallery"), "X" to listOf("message", "camera", "news"),
        "Y" to listOf("store", "game"), "Z" to listOf("theme")
    )
    private val pitch = 21f
    private val top = h * .5f - groups.size * pitch / 2
    private fun letterY(i: Int) = top + (i + .5f) * pitch
    private val grid get() = IndexGrid(w, h, 52f, true, groups[group].second.size, letterY(group))

    override fun down(x: Float, y: Float) {
        if (x < w - 60f || done) return
        active = true
        go { shown.to(1f, 200, Even) }
        move(x, y)
    }
    override fun move(x: Float, y: Float) {
        if (!active) return
        if (x > w - 34f) {
            pick(-1)
            val next = ((y - top) / pitch).toInt().coerceIn(groups.indices)
            if (next != group) { group = next; c.feel(Feel.TICK) }
        } else pick(grid.at(x, y, 0f))
    }
    private fun pick(i: Int) {
        if (i == picked) return
        picked = i
        if (i >= 0) c.feel(Feel.TICK)
        go { lift.snapTo(0f); if (i >= 0) lift.to(1f, 160, Alive) }
    }
    override fun up(x: Float, y: Float) {
        if (!active) return
        active = false
        if (picked >= 0) go { c.feel(Feel.TAP); open.to(1f, 600); finish(500) } else go { shown.to(0f, 200, Even) }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        hand.down(w - 12f, letterY(1))
        hand.to(w - 12f, letterY(7), 1150)
        delay(160)
        hand.to(w - 32f - 34f, letterY(7), 260)
        delay(260)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        val v = shown.value
        desk(1f - .82f * v)
        if (v <= 0f) return
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .28f * v)
        val g = grid
        val hide = (1f - open.value * 3f).coerceAtLeast(0f) * v
        groups.forEachIndexed { i, (letter, _) -> text(letter, w - 12f, letterY(i), 13f, Color.White.copy((if (i == group) 1f else .47f) * hide)) }
        g.letter?.let {
            drawCircle(Color.Black.copy(.5f * hide), 25f, Offset(it.x, it.y))
            text(groups[group].first, it.x, it.y, 32f, Color.White.copy(hide))
        }
        groups[group].second.forEachIndexed { i, name ->
            val p = g.icon(i)
            val up = if (i == picked) 14f * lift.value else 0f
            if (i == picked && open.value > 0f) return@forEachIndexed
            icon(name, Offset(p.x, p.y - up), 52f * if (i == picked) 1f + .08f * lift.value else 1f, hide)
        }
        if (picked >= 0 && open.value > 0f) g.icon(picked).let { opening(groups[group].second[picked], Offset(it.x, it.y - 14f), open.value, 2, size = 52f) }
    }
}

/** Flyme 8: always-on display, lock screen and home are one movement. */
internal class AliveTrick(c: Craft) : Trick(c) {
    override val scene get() = AliveScene.AOD
    private val lock = value()
    private val open = value()
    private var stage by mutableIntStateOf(0)
    private var from = Offset.Zero

    override fun down(x: Float, y: Float) { from = Offset(x, y) }
    override fun up(x: Float, y: Float) {
        if (stage == 0) {
            stage = 1
            c.wallpaper(AliveScene.KEYGUARD)
            c.feel(Feel.TAP)
            go { delay(150); lock.to(1f, 700, Even) }
        } else if (stage == 1 && from.y - y > 70f) {
            stage = 2
            c.wallpaper(AliveScene.UNLOCKED)
            c.feel(Feel.PRESS)
            c.sound(Tone.UNLOCK)
            go { launch { lock.to(0f, 260, Even) }; delay(120); open.to(1f, 900, LinearEasing); finish(1100) }
        }
    }
    override suspend fun show(hand: Hand) {
        delay(900)
        hand.tap(w / 2, h * .62f)
        delay(1500)
        hand.down(w / 2, h * .82f); hand.to(w / 2, h * .36f, 420); hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        desk(pop = { wave(open.value, it) })
        clockFace(lock.value, -40f * open.value)
        if (stage == 1) block(w / 2 - 56f, h - 18f, 112f, 5f, Color.White, 2.5f, lock.value * .9f)
    }
}

/** Flyme 8: a c on the dark screen turns the torch on. */
internal class TorchTrick(c: Craft) : Trick(c) {
    private val points = mutableStateListOf<Offset>()
    private val light = value()
    private val ink = value(1f)

    override fun down(x: Float, y: Float) { if (light.value > 0f) return; points.clear(); points += Offset(x, y); go { ink.snapTo(1f) } }
    override fun move(x: Float, y: Float) { if (light.value == 0f && points.isNotEmpty() && (points.last() - Offset(x, y)).getDistance() > 3f) points += Offset(x, y) }
    override fun up(x: Float, y: Float) {
        if (light.value > 0f) return
        if (isC(points)) go { c.feel(Feel.PRESS); launch { ink.to(0f, 420, Even) }; light.to(1f, 620, Even); finish(1100) }
        else go { ink.to(0f, 300, Even); points.clear() }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        val r = w * .2f
        val arc = List(41) { i -> val a = -(.24 + 1.52 * i / 40) * PI; Offset(w / 2 + r * cos(a).toFloat(), h * .5f + r * 1.12f * sin(a).toFloat()) }
        hand.down(arc[0].x, arc[0].y)
        hand.along(arc, 900)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        drawRect(Color.Black, Offset.Zero, Size(w, h))
        val v = light.value
        if (v > 0f) {
            drawRect(Brush.radialGradient(listOf(Color.White.copy(.95f * v), Color(0xFFDDE8FF).copy(.5f * v), Color(0xFF7C98D8).copy(.12f * v), Color.Transparent),
                Offset(w / 2, -40f), h * (.45f + .5f * v)), Offset.Zero, Size(w, h))
            glyph(Glyph.TORCH, Offset(w / 2, h * .62f), Color.White.copy(v), 64f)
        }
        if (points.size > 1) drawPath(Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        }, Color.White.copy(ink.value), style = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Starts on the right, goes round the left side and comes back below where it began. */
internal fun isC(p: List<Offset>): Boolean {
    if (p.size < 5) return false
    val left = p.minOf { it.x }
    val at = p.indexOfFirst { it.x == left }
    val tall = p.maxOf { it.y } - p.minOf { it.y }
    return tall > 50f && at in 1 until p.lastIndex && p.first().x - left > tall * .22f && p.last().x - left > tall * .22f &&
        p.last().y - p.first().y > tall * .35f
}

/** Flyme 8: from a corner of the foot onto an app, which opens as a small window. */
internal class CornerTrick(c: Craft) : Trick(c) {
    private val fan = value()
    private val open = value()
    private val lift = value()
    private var active = false
    private var from = Offset.Zero
    private var picked by mutableIntStateOf(-1)
    private val names = listOf("message", "notes", "video", "calculator", "browser", "gallery")
    private val spots = cornerPoints(w, h, 50f, names.size, true)
    private val window = Rect(Offset(w * .13f, h * .2f), Size(w * .74f, h * .56f))

    override fun down(x: Float, y: Float) { from = Offset(x, y); active = false }
    override fun move(x: Float, y: Float) {
        if (open.value > 0f) return
        if (!active && from.x > w - 90f && from.y > h - 110f && (Offset(x, y) - from).getDistance() > 36f) {
            active = true
            c.feel(Feel.TAP)
            go { fan.to(1f, 340, Alive) }
        }
        if (!active) return
        val i = cornerSelection(w, h, x, y, true, spots, 50f, 14f)
        if (i != picked) { picked = i; if (i >= 0) c.feel(Feel.TICK); go { lift.snapTo(0f); lift.to(1f, 150, Alive) } }
    }
    override fun up(x: Float, y: Float) {
        if (!active) return
        active = false
        if (picked >= 0) go { c.feel(Feel.PRESS); launch { fan.to(0f, 220, Even) }; open.to(1f, 560); finish(800) } else go { fan.to(0f, 220, Even) }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        hand.down(w - 16f, h - 16f)
        val p = spots[2]
        hand.to(p.x + 6f, p.y + 6f, 620)
        delay(320)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 1)
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .22f * maxOf(fan.value.coerceAtMost(1f), open.value))
        val corner = Offset(w, h)
        spots.forEachIndexed { i, p ->
            val v = fan.value
            if (v <= 0f || i == picked && open.value > 0f) return@forEachIndexed
            val at = corner + (Offset(p.x, p.y) - corner) * (.55f + .45f * v)
            if (i == picked) drawCircle(Color.White.copy(.35f * lift.value), 25f + 7f * lift.value, at)
            icon(names[i], at, 50f * (if (i == picked) 1f + .08f * lift.value else 1f), v.coerceIn(0f, 1f))
        }
        if (picked >= 0 && open.value > 0f) {
            opening(names[picked], spots[picked].let { Offset(it.x, it.y) }, open.value, 0, window, 24f, 50f)
            grip(window, open.value)
        }
    }
    private fun DrawScope.grip(box: Rect, alpha: Float) = block(box.center.x - 42f, box.bottom + 12f, 84f, 5f, Color.White, 2.5f, alpha)
}

/** Flyme 9: the small window floats when its grip is flicked up, and hides at the edge. */
internal class FloatTrick(c: Craft) : Trick(c) {
    private val small = value()
    private val hide = value()
    private var from = Offset.Zero
    private var base = Offset.Zero
    private var spot by mutableStateOf(Offset(w - w * .19f - 14f, h * .22f))
    private var dragging = 0
    private val window = Rect(Offset(w * .13f, h * .2f), Size(w * .74f, h * .56f))
    private val little = Size(w * .38f, w * .38f * window.height / window.width)

    override fun down(x: Float, y: Float) {
        from = Offset(x, y)
        base = spot
        dragging = when {
            small.value < .1f && y > window.bottom - 60f -> 1
            small.value > .9f && (Offset(x, y) - spot).getDistance() < little.height * .8f -> 2
            else -> 0
        }
        if (dragging > 0) c.feel(Feel.TICK)
    }
    override fun move(x: Float, y: Float) {
        if (dragging == 1) go { small.snapTo(((from.y - y) / (h * .45f)).coerceIn(0f, .8f)) }
        if (dragging == 2) spot = base + Offset(x, y) - from
    }
    override fun up(x: Float, y: Float) {
        if (dragging == 1) { val yes = from.y - y > 40f; if (yes) c.feel(Feel.TAP); go { small.to(if (yes) 1f else 0f, 460) } }
        if (dragging == 2) go {
            if (spot.x > w - little.width * .45f) { c.feel(Feel.PRESS); hide.to(1f, 380); finish(700) }
            else { val start = spot; val goal = Offset(w - little.width / 2 - 14f, spot.y.coerceIn(little.height * .6f, h * .8f)); value().run { animateTo(1f, androidx.compose.animation.core.tween(380, easing = Arrive)) { spot = start + (goal - start) * value } } }
        }
        dragging = 0
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.down(w / 2, window.bottom + 14f); hand.to(w / 2, h * .46f, 340); hand.up()
        delay(620)
        hand.down(spot.x, spot.y); hand.to(w - 18f, spot.y + 60f, 620); hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 1)
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .22f * (1f - small.value))
        val goal = Rect(spot - Offset(little.width / 2, little.height / 2), little).translate(hide.value * little.width, 0f)
        val box = mix(window, goal, small.value)
        page(box, 24f - 8f * small.value, 0, 1f - hide.value * .4f, 1f)
        block(box.center.x - 42f, box.bottom + 12f, 84f, 5f, Color.White, 2.5f, (1f - small.value * 2f).coerceAtLeast(0f))
        // A strip stays at the edge to bring it back.
        block(w - 7f - 3f * hide.value, spot.y - 34f, 5f, 68f, FINGER, 2.5f, hide.value)
    }
}

/** Flyme 10: hold the fingerprint and slide to an app. */
internal class PrintTrick(c: Craft) : Trick(c) {
    override val scene get() = AliveScene.KEYGUARD
    private val spot = Offset(w / 2, h * .82f)
    private val read = value()
    private val fan = value()
    private val open = value()
    private val lift = value()
    private var held: Job? = null
    private var picked by mutableIntStateOf(-1)
    private val names = listOf("com.meizu.mznfcpay", "com.meizu.media.camera", "com.android.browser", "com.meizu.media.music", "com.meizu.voiceassistant")
    private fun place(i: Int): Offset { val a = (200.0 + 35.0 * i) * PI / 180; return spot + Offset(cos(a).toFloat(), sin(a).toFloat()) * 138f }

    override fun down(x: Float, y: Float) {
        if (done || (Offset(x, y) - spot).getDistance() > 60f) return
        c.feel(Feel.TICK)
        held = go { read.to(1f, 420, Even); c.feel(Feel.PRESS); fan.to(1f, 380, Alive) }
    }
    override fun move(x: Float, y: Float) {
        if (fan.value < .4f || open.value > 0f) return
        val p = Offset(x, y)
        val i = names.indices.minBy { (place(it) - p).getDistance() }.takeIf { (place(it) - p).getDistance() < 48f } ?: -1
        if (i != picked) { picked = i; if (i >= 0) c.feel(Feel.TICK); go { lift.snapTo(0f); lift.to(1f, 160, Alive) } }
    }
    override fun up(x: Float, y: Float) {
        held?.cancel()
        if (picked >= 0) { c.wallpaper(AliveScene.UNLOCKED); c.sound(Tone.UNLOCK); go { c.feel(Feel.PRESS); launch { fan.to(0f, 240, Even) }; open.to(1f, 600); finish(700) } }
        else go { launch { fan.to(0f, 260, Even) }; read.to(0f, 260, Even) }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.down(spot.x, spot.y)
        delay(900)
        val p = place(3)
        hand.to(p.x, p.y, 420)
        delay(300)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        clockFace(1f - open.value * 2f)
        val v = 1f - open.value
        drawCircle(Color.White.copy((.10f + .16f * read.value) * v), 34f + 6f * read.value, spot)
        glyph(Glyph.FINGERPRINT, spot, Color.White.copy(.9f * v), 40f)
        names.forEachIndexed { i, name ->
            val f = fan.value
            if (f <= 0f || i == picked && open.value > 0f) return@forEachIndexed
            val at = spot + (place(i) - spot) * (.4f + .6f * f)
            if (i == picked) drawCircle(Color.White.copy(.35f * lift.value), 27f + 8f * lift.value, at)
            icon(name, at, 54f * (.6f + .4f * f) * (if (i == picked) 1f + .08f * lift.value else 1f), f.coerceIn(0f, 1f))
        }
        if (picked >= 0 && open.value > 0f) opening(names[picked], place(picked), open.value, 2, size = 54f)
    }
}

private val AICY = listOf(Color(0xFFFF9A2E), Color(0xFFFF4F7B), Color(0xFFB45CFF), Color(0xFF4C7DFF))
internal fun aicy(from: Float, to: Float) = LinearGradient(from, 0f, to, 0f, intArrayOf(0xFFFF6A5B.toInt(), 0xFFD65AC8.toInt(), 0xFF6E86FF.toInt()), null, Shader.TileMode.CLAMP)

/** Flyme AIOS: draw a circle round something and it is looked up. */
internal class CircleTrick(c: Craft) : Trick(c) {
    private val points = mutableStateListOf<Offset>()
    private val glow = value()
    private val card = value()
    private val side = (w - 64f) / 2
    private val target = Offset(24f + side + 16f + side / 2, 100f + (side * 1.18f + 16f) + side * .59f)

    override fun down(x: Float, y: Float) { if (glow.value > 0f) return; points.clear(); points += Offset(x, y); c.feel(Feel.TICK) }
    override fun move(x: Float, y: Float) { if (glow.value == 0f && points.isNotEmpty() && (points.last() - Offset(x, y)).getDistance() > 3f) points += Offset(x, y) }
    override fun up(x: Float, y: Float) {
        if (glow.value > 0f) return
        val round = points.size > 12 && (points.last() - points.first()).getDistance() < 110f && points.maxOf { it.x } - points.minOf { it.x } > 60f
        if (round) go { c.feel(Feel.PRESS); glow.to(1f, 420, Even); card.to(1f, 620, Alive); finish(1100) } else points.clear()
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        val ring = List(49) { i -> val a = (-.6 + 2.05 * i / 48) * PI; target + Offset(cos(a).toFloat() * side * .56f, sin(a).toFloat() * side * .60f) }
        hand.down(ring[0].x, ring[0].y)
        hand.along(ring, 1050)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 2)
        icon("com.meizu.media.camera", target, side * .62f)
        val g = glow.value
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .05f + .20f * g)
        if (points.size > 1) {
            val path = Path().apply { moveTo(points[0].x, points[0].y); for (i in 1 until points.size) lineTo(points[i].x, points[i].y) }
            val brush = Brush.linearGradient(AICY, target - Offset(side * .6f, side * .6f), target + Offset(side * .6f, side * .6f))
            for (i in 3 downTo 1) drawPath(path, brush, .10f, Stroke(9f + i * 8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, brush, style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val v = card.value
        if (v > 0f) withTransform({ translate(0f, (1f - v) * h * .42f) }) {
            val y = h * .62f
            drawRoundRect(Color.White, Offset(0f, y), Size(w, h * .5f), CornerRadius(30f))
            block(w / 2 - 20f, y + 12f, 40f, 5f, DARK, 2.5f)
            icon("com.meizu.media.camera", Offset(62f, y + 74f), 60f)
            block(108f, y + 54f, w * .44f, 14f, GREY, 7f)
            block(108f, y + 82f, w * .3f, 14f, GREY, 7f)
            for (i in 0..2) {
                val x = 24f + i * ((w - 48f - 24f) / 3 + 12f)
                drawRoundRect(Brush.linearGradient(AICY.map { it.copy(.16f) }, Offset(24f, y), Offset(w - 24f, y + 260f)), Offset(x, y + 128f), Size((w - 72f) / 3, 96f), CornerRadius(18f))
            }
        }
    }
}

/** Flyme AIOS 2: hold a picture and drop it on Aicy. */
internal class DropTrick(c: Craft) : Trick(c) {
    private val lift = value()
    private val pill = value()
    private val eat = value()
    private val card = value()
    private var by by mutableStateOf(Offset.Zero)
    private var from = Offset.Zero
    private var held: Job? = null
    private var holding = false
    private val home = Offset(w / 2, h * .36f)
    private val photo = Size(w * .62f, w * .74f)
    private val goal = Offset(w / 2, h * .82f)
    private val near get() = (home + by - goal).getDistance() < 130f

    override fun down(x: Float, y: Float) {
        if (done || eat.value > 0f || !Rect(home + by - Offset(photo.width / 2, photo.height / 2), photo).contains(Offset(x, y))) return
        from = Offset(x, y) - by
        held = go { delay(260); holding = true; c.feel(Feel.PRESS); c.sound(Tone.HOLD); launch { lift.to(1f, 300, Alive) }; pill.to(1f, 420, Alive) }
    }
    override fun move(x: Float, y: Float) {
        if (!holding) return
        val before = near
        by = Offset(x, y) - from
        if (near && !before) c.feel(Feel.TICK)
    }
    override fun up(x: Float, y: Float) {
        held?.cancel()
        if (!holding) return
        holding = false
        if (near) go { c.feel(Feel.TAP); eat.to(1f, 360); card.to(1f, 620, Alive); finish(1300) }
        else go { val start = by; launch { lift.to(0f, 300) }; launch { pill.to(0f, 260) }; value().animateTo(1f, androidx.compose.animation.core.tween(320, easing = Arrive)) { by = start * (1f - value) } }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        hand.down(home.x, home.y)
        delay(620)
        hand.to(goal.x, goal.y - 20f, 720)
        delay(220)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 1)
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .18f * lift.value)
        val e = eat.value
        val v = pill.value
        // The pill grows into the answer.
        if (v > 0f) {
            val k = card.value
            val start = Rect(goal - Offset(92f, 31f), Size(184f, 62f))
            val box = mix(start.translate(0f, (1f - v) * 160f), Rect(22f, h * .5f, w - 22f, h * .88f), k)
            for (i in 1..6) drawRoundRect(Color.Black, box.topLeft - Offset(i * 3f, i * 3f - 8f), Size(box.width + i * 6f, box.height + i * 6f), CornerRadius(31f + i * 3f), alpha = .02f)
            drawRoundRect(Color.White, box.topLeft, box.size, CornerRadius(31f - 3f * k))
            if (near || k > 0f) drawRoundRect(Brush.horizontalGradient(AICY, box.left, box.right), box.topLeft, box.size, CornerRadius(31f - 3f * k), style = Stroke(2.2f))
            icon("com.meizu.voiceassistant", Offset(box.left + 36f, if (k > 0f) box.top + 31f + 6f * k else box.center.y), 34f)
            text(c.words[R.string.fly_aicy].orEmpty(), box.left + 116f, if (k > 0f) box.top + 31f + 6f * k else box.center.y, 18f, Color.White, brush = aicy(box.left + 60f, box.left + 172f))
            for (i in 0..2) {
                val y = box.top + 78f + i * 70f
                if (y + 58f > box.bottom) break
                block(box.left + 18f, y, box.width - 36f, 58f, Color(0xFFF5F6FA), 16f, k)
                block(box.left + 34f, y + 16f, box.width * (.52f - .08f * i), 10f, DARK, 5f, k)
                block(box.left + 34f, y + 34f, box.width * (.34f + .05f * i), 10f, GREY, 5f, k)
            }
        }
        if (e < 1f) {
            val scale = (1f + .04f * lift.value) * (1f - .86f * e)
            val at = (home + by) + (goal - Offset(56f, 0f) - home - by) * e
            val box = Rect(at - Offset(photo.width * scale / 2, photo.height * scale / 2), photo * scale)
            for (i in 1..8) drawRoundRect(Color.Black, box.topLeft - Offset(i * 3f, i * 3f - 14f), Size(box.width + i * 6f, box.height + i * 6f), CornerRadius(24f + i * 3f), alpha = .022f * lift.value * (1f - e))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF8A4C), Color(0xFFFF4B3E)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(24f * scale), alpha = 1f - e * .6f)
            drawCircle(Color(0xFFFFC94A), box.width * .10f, Offset(box.right - box.width * .24f, box.top + box.height * .22f), alpha = 1f - e)
            drawPath(Path().apply {
                moveTo(box.left, box.bottom - box.height * .30f)
                quadraticTo(box.left + box.width * .3f, box.top + box.height * .34f, box.left + box.width * .56f, box.bottom - box.height * .26f)
                quadraticTo(box.left + box.width * .78f, box.top + box.height * .52f, box.right, box.bottom - box.height * .34f)
                lineTo(box.right, box.bottom - 24f * scale); quadraticTo(box.right, box.bottom, box.right - 24f * scale, box.bottom)
                lineTo(box.left + 24f * scale, box.bottom); quadraticTo(box.left, box.bottom, box.left, box.bottom - 24f * scale); close()
            }, Color(0xFFFFA45E), alpha = .9f * (1f - e))
        }
    }
}
