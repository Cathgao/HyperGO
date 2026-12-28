package com.eggfine.hypergo.ui.tribute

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.eggfine.hypergo.alive.AliveScene
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Flyme 1: draw into a note with the finger. */
internal class NoteTrick(c: Craft) : Trick(c) {
    private val strokes = mutableStateListOf<List<Offset>>()
    private var now by mutableStateOf<List<Offset>>(emptyList())
    private var length = 0f
    private var waiting: Job? = null

    override fun down(x: Float, y: Float) { waiting?.cancel(); now = listOf(Offset(x, y)); c.feel(Feel.TICK) }
    override fun move(x: Float, y: Float) {
        val p = Offset(x, y)
        val last = now.lastOrNull() ?: return
        val step = (p - last).getDistance()
        if (step < 2f) return
        length += step
        now = now + p
    }
    override fun up(x: Float, y: Float) {
        if (now.size > 1) strokes += now
        now = emptyList()
        if (length > 240f) waiting = finish(900)
    }

    /** The balloon of Flyme in one go, and its highlight. */
    override suspend fun show(hand: Hand) {
        val r = w * .24f
        val mid = Offset(w / 2, h * .5f)
        val outline = List(61) { i ->
            val a = PI / 2 + 2 * PI * i / 60
            val low = (sin(a).toFloat()).coerceAtLeast(0f)
            // Round above, narrowing to a point below.
            mid + Offset(cos(a).toFloat() * r * (1f - .30f * low), sin(a).toFloat() * r * (1f + .22f * low * low))
        }
        hand.down(outline[0].x, outline[0].y)
        hand.along(outline, 1500)
        hand.up()
        val shine = List(16) { i -> val a = PI * (1.12 + .30 * i / 15); mid + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * .72f) }
        hand.down(shine[0].x, shine[0].y)
        hand.along(shine, 380)
        hand.up()
    }

    override fun DrawScope.draw(clock: Float) {
        drawRect(Color(0xFFF4E9B1), Offset.Zero, Size(w, h))
        drawRect(Color.Black, Offset.Zero, Size(w, 30f))
        drawRect(Color(0xFFF0E3A4), Offset(0f, 30f), Size(w, 52f))
        drawLine(Color(0x1F5A4A10), Offset(0f, 82f), Offset(w, 82f), 1f)
        val tool = Color(0xFF6B6446)
        text("A", 34f, 56f, 25f, tool, thin = true)
        glyph(Glyph.PEN, Offset(86f, 56f), tool, 25f)
        glyph(Glyph.RUBBER, Offset(138f, 56f), tool, 23f)
        for (i in 0..2) drawCircle(tool, 2.2f, Offset(w - 42f + i * 9f, 56f))
        (strokes + listOf(now)).forEach { ink(it) }
    }

    private fun DrawScope.ink(points: List<Offset>) {
        if (points.size < 2) return
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                val mid = (points[i - 1] + points[i]) / 2f
                quadraticTo(points[i - 1].x, points[i - 1].y, mid.x, mid.y)
            }
            lineTo(points.last().x, points.last().y)
        }
        drawPath(path, Color(0xFF141414), style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Flyme 1: five switches lie over the notifications, each with a line under it that lights up. */
internal class SwitchesTrick(c: Craft) : Trick(c) {
    private val pull = value()
    private val on = mutableStateListOf(true, false, false, false, true)
    private val kinds = listOf(Glyph.WIFI, Glyph.DATA, Glyph.BLUETOOTH, Glyph.SATELLITE, Glyph.SYNC)
    private val tall = 190f
    private var start = Offset.Zero
    private var from = 0f
    private var changed = 0
    private fun place(i: Int) = Offset(w * (i + .5f) / 5, 116f)

    override fun down(x: Float, y: Float) { start = Offset(x, y); from = pull.value }
    override fun move(x: Float, y: Float) {
        if (from < .5f && start.y < h * .3f || from >= .5f && start.y - y > 24f) go { pull.snapTo((from + (y - start.y) / (tall * 1.4f)).coerceIn(0f, 1f)) }
    }
    override fun up(x: Float, y: Float) {
        if (pull.value > .9f && (Offset(x, y) - start).getDistance() < 18f) {
            val i = kinds.indices.minBy { (place(it) - start).getDistance() }
            if ((place(i) - start).getDistance() > 44f) return
            on[i] = !on[i]
            c.feel(Feel.TAP)
            if (++changed >= 2) finish(900)
        } else go { pull.to(if (pull.value > .3f && y >= start.y) 1f else 0f, 380) }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        hand.down(w * .5f, 14f)
        hand.to(w * .5f, tall * 1.5f, 480)
        hand.up()
        delay(420)
        place(2).let { hand.tap(it.x, it.y) }
        delay(260)
        place(1).let { hand.tap(it.x, it.y) }
    }
    override fun DrawScope.draw(clock: Float) {
        desk(1f - .55f * pull.value)
        withTransform({ translate(0f, (pull.value - 1f) * (tall + 2f)) }) {
            drawRect(Color(0xF2060708), Offset.Zero, Size(w, tall))
            drawRect(Color(0xFF191C1D), Offset(0f, 74f), Size(w, 82f))
            text(Faces.date(), 74f, 50f, 17f, Color(0xFFE8E8E8))
            for (i in kinds.indices) {
                glyph(kinds[i], place(i), if (on[i]) Color.White else Color(0xFF7C7F82), 27f)
                block(place(i).x - 6f, 140f, 12f, 2.4f, if (on[i]) Color(0xFF3FB4E0) else Color(0xFF4A4D50), 1f)
            }
            block(w / 2 - 20f, 169f, 40f, 2f, Color(0xFF3A3D40), 1f)
        }
    }
}

/** Flyme 2: two taps on the dot wake the screen. */
internal class WakeTrick(c: Craft) : Trick(c) {
    override val scene get() = AliveScene.KEYGUARD
    override val breathes get() = true
    private val lit = value()
    private val press = value()
    private val spot = Offset(w / 2, h - 46f)
    private var tapped = 0L
    private var at = Offset.Zero

    override fun down(x: Float, y: Float) {
        at = Offset(x, y)
        if ((at - spot).getDistance() > 90f) return
        c.feel(Feel.TAP)
        go { press.to(1f, 90, Even); press.to(0f, 260, Even) }
    }
    override fun up(x: Float, y: Float) {
        if ((at - spot).getDistance() > 90f || (Offset(x, y) - at).getDistance() > 30f || done) return
        val now = System.nanoTime() / 1_000_000
        if (now - tapped < 520) go { lit.to(1f, 620, Even); finish(700) } else tapped = now
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.tap(spot.x, spot.y)
        delay(40)
        hand.tap(spot.x, spot.y)
    }
    override fun DrawScope.draw(clock: Float) {
        clockFace(lit.value)
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = 1f - lit.value)
        drawRect(Color.Black, Offset(0f, h - 92f), Size(w, 92f))
        dot(spot, clock, press = press.value)
    }
}

/** Flyme 2: back, menu and what the app can do share one bar at the foot. */
internal class SmartBarTrick(c: Craft) : Trick(c) {
    override val foot get() = 88f
    override val breathes get() = true
    private val rise = value()
    private val turn = value()
    private val away = value()
    private val press = value()
    private var pressed by mutableIntStateOf(-1)
    private var page by mutableIntStateOf(0)
    private val y = h - 122f
    private fun x(i: Int) = w * (i + .5f) / 5
    private val sets = listOf(listOf(Glyph.SEARCH, Glyph.PLUS, Glyph.SHARE), listOf(Glyph.HEART, Glyph.STAR, Glyph.SHARE), listOf(Glyph.SOUND, Glyph.HEART, Glyph.SEARCH))

    init { go { delay(250); rise.to(1f, 520) } }

    override fun down(x: Float, y: Float) {
        if (abs(y - this.y) > 44f) return
        pressed = (x / w * 5).toInt().coerceIn(0, 4)
        c.feel(Feel.TAP)
        go { press.to(1f, 90, Even) }
    }
    override fun up(x: Float, y: Float) {
        val i = pressed
        go { press.to(0f, 220, Even); pressed = -1 }
        when {
            i in 1..3 && turn.value == 0f -> go { turn.to(1f, 460); page = (page + 1) % 3; turn.snapTo(0f) }
            i == 0 && !done -> go { away.to(1f, 460); finish(500) }
        }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.tap(x(2), y); delay(650)
        hand.tap(x(3), y); delay(650)
        hand.tap(x(0), y)
    }
    override fun DrawScope.draw(clock: Float) {
        desk(away.value)
        val shift = away.value * w
        val t = turn.value
        page(Rect(shift - t * w * .28f, 0f, shift - t * w * .28f + w, h), 0f, page, 1f, away.value)
        if (t > 0f) page(Rect(shift + (1f - t) * w, 0f, shift + (2f - t) * w, h), 0f, (page + 1) % 3, 1f, 1f - t)
        withTransform({ translate(shift, (1f - rise.value) * 60f) }) {
            drawRect(Color(0xFF0B0B0C), Offset(0f, h - 148f), Size(w, 62f))
            if (pressed >= 0) drawCircle(Color.White.copy(.16f * press.value), 26f, Offset(x(pressed), y))
            val ink = Color(0xFFC9CBCF)
            glyph(Glyph.BACK, Offset(x(0), y), ink, 25f)
            withTransform({ rotate(90f, Offset(x(4), y)) }) { glyph(Glyph.MENU, Offset(x(4), y), ink, 24f) }
            for (i in 0..2) {
                glyph(sets[page][i], Offset(x(i + 1), y - 18f * t), ink.copy(1f - t), 25f)
                if (t > 0f) glyph(sets[(page + 1) % 3][i], Offset(x(i + 1), y + 18f * (1f - t)), ink.copy(t), 25f)
            }
        }
        drawRect(Color.Black, Offset(0f, h - 88f), Size(w, 88f))
        dot(Offset(w / 2, h - 44f), clock)
    }
}

/** Flyme 3: up from the dot opens the phone. */
internal class UnlockTrick(c: Craft) : Trick(c) {
    override val foot get() = 88f
    override val scene get() = AliveScene.KEYGUARD
    override val breathes get() = true
    private val pull = value()
    private val open = value()
    private val spot = Offset(w / 2, h - 46f)
    private var from: Offset? = null

    override fun down(x: Float, y: Float) { if (!done && (Offset(x, y) - spot).getDistance() < 110f) { from = Offset(x, y); c.feel(Feel.TAP) } }
    override fun move(x: Float, y: Float) { from?.let { f -> go { pull.snapTo(((f.y - y) / h).coerceIn(0f, 1f)) } } }
    override fun up(x: Float, y: Float) {
        val f = from ?: return
        from = null
        if (f.y - y > 110f) {
            c.wallpaper(AliveScene.UNLOCKED)
            c.feel(Feel.PRESS)
            c.sound(Tone.UNLOCK)
            go { launch { pull.to(1f, 420) }; open.to(1f, 760, LinearEasing); finish(500) }
        } else go { pull.to(0f, 320) }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.down(spot.x, spot.y)
        hand.to(spot.x, h * .42f, 420)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        desk(pop = { wave(open.value, it) })
        val gone = (pull.value * 1.5f).coerceAtMost(1f)
        clockFace(1f - gone, -pull.value * h * .32f)
        drawRect(Color.Black, Offset(0f, h - 92f), Size(w, 92f))
        dot(spot, clock, press = pull.value.coerceAtMost(.6f))
    }
}

/** Flyme 3: a list that is pulled down waits there, so the thumb reaches its head. */
internal class HoverTrick(c: Craft) : Trick(c) {
    private val pull = value()
    private val on = value()
    private var from = 0f
    private var base = 0f
    private var back: Job? = null
    private val rest = h * .36f

    override fun down(x: Float, y: Float) { from = y; base = pull.value; back?.cancel() }
    override fun move(x: Float, y: Float) {
        val way = base + (y - from)
        go { pull.snapTo(if (way < rest) way.coerceAtLeast(0f) else rest + (way - rest) * .35f) }
    }
    override fun up(x: Float, y: Float) {
        if (abs(y - from) < 14f && pull.value > 20f && y in pull.value + 96f..pull.value + 190f) {
            c.feel(Feel.TAP)
            go { on.to(1f - on.value, 260, Even) }
            leave(900)
        } else if (pull.value > h * .14f) {
            c.feel(Feel.TICK)
            go { pull.to(rest, 420, Alive) }
            leave(3200)
        } else go { pull.to(0f, 300) }
    }
    private fun leave(after: Long) {
        back?.cancel()
        back = go { delay(after); pull.to(0f, 520); if (on.value > .5f) finish(300) else finish(300) }
    }
    override suspend fun show(hand: Hand) {
        delay(400)
        hand.down(w * .62f, h * .34f)
        hand.to(w * .60f, h * .72f, 620)
        hand.up()
        delay(620)
        hand.tap(w * .62f, rest + 142f)
    }
    override fun DrawScope.draw(clock: Float) {
        drawRect(Color(0xFFE9EAEE), Offset.Zero, Size(w, h))
        page(Rect(0f, pull.value, w, pull.value + h), 0f, 1, strip = false)
        // The line on top stays where it is.
        drawRect(Color.Black, Offset.Zero, Size(w, 30f))
        // The first line answers to the thumb.
        val y = pull.value + 137f
        block(w - 78f, y - 14f, 48f, 28f, Color(0xFFD9DADF), 14f)
        block(w - 78f, y - 14f, 48f, 28f, FINGER, 14f, on.value)
        drawCircle(Color.White, 11f, Offset(w - 64f + 20f * on.value, y))
    }
}

/** Flyme 4: the shade comes all the way down, and its switches are round: white when they are on. */
internal class ShadeTrick(c: Craft) : Trick(c) {
    private val pull = value()
    private var from = 0f
    private val on = mutableStateListOf(true, true, false, false, false, true, false, true, false, true)
    private val pops = List(10) { value(1f) }
    private val kinds = listOf(Glyph.WIFI, Glyph.DATA, Glyph.BLUETOOTH, Glyph.BRIGHT, Glyph.SOUND, Glyph.SHAKE, Glyph.PLANE, Glyph.ROTATE, Glyph.TORCH, Glyph.SATELLITE)
    private var changed = 0
    private var start = Offset.Zero
    private fun place(i: Int) = Offset(w * (.125f + .1875f * (i % 5)), 150f + 92f * (i / 5))

    override fun down(x: Float, y: Float) { start = Offset(x, y); from = pull.value }
    override fun move(x: Float, y: Float) {
        if (from < .5f && start.y < h * .3f || from >= .5f && start.y - y > 24f) go { pull.snapTo((from + (y - start.y) / (h * .78f)).coerceIn(0f, 1f)) }
    }
    override fun up(x: Float, y: Float) {
        val still = (Offset(x, y) - start).getDistance() < 18f
        if (pull.value > .9f && still) {
            val i = kinds.indices.minBy { (place(it) - start).getDistance() }
            if ((place(i) - start).getDistance() > 44f) return
            on[i] = !on[i]
            c.feel(Feel.TAP)
            go { pops[i].to(.84f, 90, Even); pops[i].to(1f, 320, Alive) }
            if (++changed >= 2) finish(900)
        } else go { pull.to(if (pull.value > .3f && y >= start.y) 1f else 0f, 420) }
    }
    override suspend fun show(hand: Hand) {
        delay(400)
        hand.down(w * .5f, 16f)
        hand.to(w * .5f, h * .74f, 560)
        hand.up()
        delay(420)
        place(2).let { hand.tap(it.x, it.y) }
        delay(240)
        place(8).let { hand.tap(it.x, it.y) }
    }
    override fun DrawScope.draw(clock: Float) {
        desk(1f - pull.value * .82f)
        val foot = pull.value * h
        if (foot <= 0f) return
        withTransform({ translate(0f, foot - h) }) {
            drawRect(Color(0xEB021A16), Offset.Zero, Size(w, h))
            text(Faces.date(), 86f, 78f, 19f, Color(0xFFDDE6E2))
            for (i in 0..2) { drawCircle(Color(0xFFA9B8B2), 2f, Offset(w - 46f, 70f + i * 7f)); drawLine(Color(0xFFA9B8B2), Offset(w - 40f, 70f + i * 7f), Offset(w - 26f, 70f + i * 7f), 3f) }
            for (y in listOf(104f, 292f)) drawLine(Color(0x24FFFFFF), Offset(20f, y), Offset(w - 20f, y), 1f)
            for (i in kinds.indices) {
                val at = place(i)
                drawCircle(if (on[i]) Color(0xFFD9DEDC) else Color(0xFF274039), 24f * pops[i].value, at)
                glyph(kinds[i], at, if (on[i]) Color(0xFF0C2620) else Color(0xFF06170F).copy(.85f), 26f * pops[i].value)
                block(at.x - 13f, at.y + 34f, 26f, 5f, Color.White, 2.5f, if (on[i]) .5f else .14f)
            }
        }
    }
}

/** Flyme 4: more than a thousand icons of other makers were drawn again. A finger turns them over. */
internal class IconsTrick(c: Craft) : Trick(c) {
    private val fresh = List(24) { value() }
    private val turned = BooleanArray(24)
    private var on = false
    private var last = Offset.Zero

    /** Six full lines, as on the second page of a home screen. */
    private fun tile(i: Int) = Offset(14f + (w - 28f) * (i % 4 + .5f) / 4, 60f + (h - 116f) / 6 * (i / 4 + .5f))

    override fun down(x: Float, y: Float) { on = true; last = Offset(x, y); wipe(last) }
    override fun move(x: Float, y: Float) {
        if (!on) return
        val to = Offset(x, y)
        val steps = ((to - last).getDistance() / 20f).toInt().coerceAtLeast(1)
        for (i in 1..steps) wipe(last + (to - last) * (i / steps.toFloat()))
        last = to
    }
    override fun up(x: Float, y: Float) { on = false }

    private fun wipe(at: Offset) {
        for (i in turned.indices) if (!turned[i] && (tile(i) - at).getDistance() < w * .15f) {
            turned[i] = true
            c.feel(Feel.TICK)
            go { fresh[i].to(1f, 460, Alive) }
        }
        if (turned.all { it }) finish(700)
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        // Down and up between the columns.
        val path = buildList {
            val left = w * .26f
            val right = w * .74f
            val top = tile(0).y
            val foot = tile(23).y
            add(Offset(left, top)); add(Offset(left, foot)); add(Offset(right, foot)); add(Offset(right, top))
        }.let { p -> List(61) { i -> val at = i / 60f * 3; val n = at.toInt().coerceAtMost(2); p[n] + (p[n + 1] - p[n]) * (at - n) } }
        hand.down(path[0].x, path[0].y)
        hand.along(path, 1900)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) = DRAWN.forEachIndexed { i, name ->
        val v = fresh[i].value
        val at = tile(i)
        if (v < 1f) old(i, at, 1f - v.coerceIn(0f, 1f))
        if (v > 0f) icon(name, at, 56f * (.6f + .4f * v), v.coerceIn(0f, 1f))
    }

    /** Every icon used to bring a shape and a size of its own. */
    private fun DrawScope.old(i: Int, at: Offset, alpha: Float) {
        val size = 44f + 5f * (i * 7 % 4)
        val box = around(at, size)
        val plate = PLATES[i * 5 % PLATES.size]
        when (i * 3 % 5) {
            0 -> drawCircle(plate, size / 2, at, alpha)
            1 -> drawRoundRect(plate, box.topLeft, box.size, CornerRadius(4f), alpha = alpha)
            2 -> drawRoundRect(plate, box.topLeft, box.size, CornerRadius(size * .42f), alpha = alpha)
            3 -> drawRoundRect(plate, box.topLeft + Offset(0f, size * .1f), Size(size, size * .8f), CornerRadius(9f), alpha = alpha)
            else -> withTransform({ rotate(45f, at) }) { drawRoundRect(plate, box.topLeft + Offset(size * .1f, size * .1f), Size(size * .8f, size * .8f), CornerRadius(7f), alpha = alpha) }
        }
        when (i % 3) {
            0 -> drawCircle(Color.White, size * .17f, at, alpha * .9f)
            1 -> drawCircle(Color.White, size * .2f, at, alpha * .9f, Stroke(size * .09f))
            else -> drawRoundRect(Color.White, at - Offset(size * .18f, size * .06f), Size(size * .36f, size * .12f), CornerRadius(3f), alpha = alpha * .9f)
        }
    }

    private companion object {
        val PLATES = listOf(Color(0xFF7FA38B), Color(0xFFB58A6B), Color(0xFF7C93B8), Color(0xFFB27C8C), Color(0xFF9A8DB5), Color(0xFFAFA06A), Color(0xFF6FA0A6))
    }
}

/** Flyme 5: one key. A touch goes back, a press goes home. */
internal class MBackTrick(c: Craft) : Trick(c) {
    override val foot get() = 88f
    private val top = value()
    private val home = value()
    private val press = value()
    private val touch = value()
    private val key = Offset(w / 2, h - 44f)
    private val photos = spot("gallery")
    private var held: Job? = null
    private var on = false

    override fun down(x: Float, y: Float) {
        on = (Offset(x, y) - key).getDistance() < 100f && !done
        if (!on) return
        c.feel(Feel.TICK)
        go { touch.to(1f, 120, Even) }
        held = go {
            delay(330)
            c.feel(Feel.PRESS)
            press.to(1f, 110, Even)
            launch { press.to(0f, 260, Even) }
            top.snapTo(top.value)
            home.to(1f, 560)
            finish(600)
        }
    }
    override fun up(x: Float, y: Float) {
        go { touch.to(0f, 260, Even) }
        if (!on || home.value > 0f || press.value > 0f) return
        held?.cancel()
        go { top.to(1f, 440) }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.tap(key.x, key.y, 40)
        delay(700)
        hand.down(key.x, key.y)
        delay(620)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        desk(home.value, except = photos)
        val t = home.value
        if (t < 1f) opening("gallery", cell(photos), 1f - t, 2)
        if (top.value < 1f && t == 0f) page(Rect(top.value * w, 0f, top.value * w + w, h), 0f, 0, 1f, 1f)
        if (t >= 1f) icon("gallery", cell(photos))
        drawRect(Color.Black, Offset(0f, h - 88f), Size(w, 88f))
        val shrink = 1f - .06f * press.value
        val size = Size(104f, 34f) * shrink
        drawRoundRect(Color.White.copy(.10f + .22f * touch.value), key - Offset(size.width / 2, size.height / 2), size, CornerRadius(size.height / 2))
        drawRoundRect(Color.White.copy(.75f), key - Offset(size.width / 2, size.height / 2), size, CornerRadius(size.height / 2), Stroke(1.8f))
    }
}
