package com.eggfine.hypergo.ui.tribute

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.eggfine.hypergo.alive.AliveScene
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Flyme 5 on the PRO 6: an icon that is pressed harder brings a menu. */
internal class PressTrick(c: Craft) : Trick(c) {
    private val menu = value()
    private val open = value()
    private val push = value()
    private var chosen by mutableIntStateOf(6)
    private var row by mutableIntStateOf(-1)
    private var held: Job? = null
    private var busy = false
    private val rows = listOf(Glyph.PLUS, Glyph.SEARCH, Glyph.STAR)

    private fun card(): Rect {
        val at = cell(chosen)
        val wide = 190f
        val x = (at.x - wide / 2).coerceIn(16f, w - 16f - wide)
        val tall = 3 * 54f + 12f
        val y = if (at.y < h * .55f) at.y + 42f else at.y - 42f - tall
        return Rect(Offset(x, y), Size(wide, tall))
    }

    private fun rowAt(x: Float, y: Float) = card().let { if (menu.value > .5f && x in it.left..it.right && y in it.top + 6f..it.bottom - 6f) ((y - it.top - 6f) / 54f).toInt().coerceIn(0, 2) else -1 }

    override fun down(x: Float, y: Float) {
        if (busy) return
        if (menu.value > .5f) { row = rowAt(x, y); return }
        chosen = nearestCell(x, y)
        c.feel(Feel.TICK)
        go { push.to(1f, 260, Even) }
        held = go { delay(300); c.feel(Feel.PRESS); c.sound(Tone.HOLD); menu.to(1f, 380, Alive) }
    }
    override fun move(x: Float, y: Float) {
        val now = rowAt(x, y)
        if (now != row) { row = now; if (now >= 0) c.feel(Feel.TICK) }
    }
    override fun up(x: Float, y: Float) {
        if (busy) return
        go { push.to(0f, 220, Even) }
        if (menu.value <= .5f) { held?.cancel(); go { menu.to(0f, 160, Even) }; return }
        if (row >= 0) {
            busy = true
            go { c.feel(Feel.TAP); delay(80); launch { menu.to(0f, 240, Even) }; open.to(1f, 580); finish(700) }
        } else if ((Offset(x, y) - cell(chosen)).getDistance() > 60f) go { menu.to(0f, 220, Even) }
    }
    override suspend fun show(hand: Hand) {
        delay(450)
        val at = cell(6)
        hand.down(at.x, at.y)
        delay(820)
        val goal = card().let { Offset(it.left + 60f, it.top + 6f + 54f * 1.5f) }
        hand.to(goal.x, goal.y, 420)
        delay(240)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        val v = menu.value
        val at = cell(chosen)
        desk((1f - .72f * v.coerceIn(0f, 1f)) * (1f - .5f * open.value), except = chosen)
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .22f * v.coerceIn(0f, 1f))
        if (v > 0f) {
            val box = card()
            val from = Offset(at.x.coerceIn(box.left + 30f, box.right - 30f), if (box.top > at.y) box.top else box.bottom)
            withTransform({ scale(.55f + .45f * v, .55f + .45f * v, from) }) {
                val a = v.coerceIn(0f, 1f)
                for (i in 1..6) drawRoundRect(Color.Black, box.topLeft - Offset(i * 3f, i * 3f - 8f), Size(box.width + i * 6f, box.height + i * 6f), CornerRadius(18f + i * 3f), alpha = .022f * a)
                drawRoundRect(Color(0xFFFCFCFD), box.topLeft, box.size, CornerRadius(18f), alpha = a)
                rows.forEachIndexed { i, kind ->
                    val y = box.top + 6f + 54f * i
                    if (i == row) block(box.left + 6f, y, box.width - 12f, 54f, SOFT, 13f, a)
                    glyph(kind, Offset(box.left + 32f, y + 27f), Color(0xFF4A4D55).copy(a), 22f)
                    block(box.left + 58f, y + 21f, box.width * (.50f - .08f * i), 12f, if (i == row) FINGER.copy(.45f) else GREY, 6f, a)
                }
            }
        }
        opening(c.era.desk.getValue(chosen), at, open.value, 0, size = 56f * (1f - .10f * push.value + .06f * v))
    }
}

/** Flyme 7: the night comes to every app. */
internal class NightTrick(c: Craft) : Trick(c) {
    private val drop = value()
    private val night = value()
    private val turn = value()
    private val pop = value(1f)
    private var on by mutableStateOf(false)
    private val kinds = listOf(Glyph.WIFI, Glyph.BLUETOOTH, Glyph.DATA, Glyph.TORCH, Glyph.ROTATE, Glyph.PLANE, Glyph.SOUND, Glyph.MOON)
    private val lit = setOf(0, 2, 6)
    private fun place(i: Int) = Offset(w * (i % 4 + .5f) / 4 * .92f + w * .04f, 116f + 92f * (i / 4))
    private val tall = 278f

    init { go { delay(200); drop.to(1f, 520) } }

    override fun up(x: Float, y: Float) {
        if (on || (place(7) - Offset(x, y)).getDistance() > 46f) return
        on = true
        c.feel(Feel.TAP)
        go { pop.to(.84f, 90, Even); pop.to(1f, 320, Alive) }
        go {
            delay(160)
            launch { night.to(1f, 780, Even) }
            delay(420)
            drop.to(0f, 460)
            delay(240)
            // And the next app is dark as well.
            turn.to(1f, 520)
            finish(500)
        }
    }
    override suspend fun show(hand: Hand) { delay(900); place(7).let { hand.tap(it.x, it.y) } }
    override fun DrawScope.draw(clock: Float) {
        scene(false)
        val v = night.value
        if (v > 0f) clipPath(Path().apply { addOval(Rect(place(7), v * kotlin.math.hypot(w, h))) }) { scene(true) }
    }

    private fun DrawScope.scene(dark: Boolean) {
        val t = turn.value
        page(Rect(-t * w * .28f, 0f, w - t * w * .28f, h), 0f, 0, night = dark)
        if (t > 0f) page(Rect((1f - t) * w, 0f, (2f - t) * w, h), 0f, 2, shadow = 1f - t, night = dark)
        val d = drop.value
        if (d <= 0f) return
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .22f * d)
        withTransform({ translate(0f, (d - 1f) * (tall + 20f)) }) {
            drawRect(Color(0xF0202327), Offset(0f, -40f), Size(w, tall + 40f))
            text(Faces.date(), 86f, 46f, 18f, Color(0xFFE6E7E9))
            for (i in kinds.indices) {
                val lit = i in lit || i == 7 && on
                val r = 29f * if (i == 7) pop.value else 1f
                drawCircle(if (lit) Color(0xFFF2F2F3) else Color(0xFF3C4046), r, place(i))
                glyph(kinds[i], place(i), if (lit) Color(0xFF26292D) else Color(0xFFB9BCC2), r * .86f)
            }
        }
    }
}

/** Flyme 7: the camera kept the moments before, and each face can go back to its best one. */
internal class FaceTrick(c: Craft) : Trick(c) {
    private val pick = value()
    private var moment by mutableFloatStateOf(0f)
    private var sliding = false
    private val card = Rect(18f, h * .13f, w - 18f, h * .13f + (w - 36f) * 1.14f)
    private val r = card.width * .15f
    private val left = Offset(card.left + card.width * .30f, card.top + card.height * .47f)
    private val right = Offset(card.left + card.width * .68f, card.top + card.height * .42f)
    private val from = Offset(52f, h * .84f)
    private val to = Offset(w - 52f, h * .84f)

    override fun down(x: Float, y: Float) {
        if (pick.value > .5f && kotlin.math.abs(y - from.y) < 60f) { sliding = true; move(x, y) }
        else if ((Offset(x, y) - right).getDistance() < r * 1.7f) { c.feel(Feel.TAP); go { pick.to(1f, 360, Alive) } }
    }
    override fun move(x: Float, y: Float) {
        if (!sliding) return
        val next = ((x - from.x) / (to.x - from.x)).coerceIn(0f, 1f)
        // Ten moments, one tick for each.
        if ((next * 9).roundToInt() != (moment * 9).roundToInt()) c.feel(Feel.TICK)
        moment = next
    }
    override fun up(x: Float, y: Float) {
        if (!sliding) return
        sliding = false
        if (moment > .7f) finish(900)
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.tap(right.x, right.y)
        delay(560)
        hand.down(from.x, from.y)
        hand.to(to.x - (to.x - from.x) * .06f, to.y, 1100)
        delay(120)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        drawRect(Color(0xFF101114), Offset.Zero, Size(w, h))
        block(24f, 58f, 96f, 18f, Color(0xFF2B2C31), 6f)
        clipPath(Path().apply { addRoundRect(RoundRect(card, CornerRadius(20f))) }) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE0FF), Color(0xFFEAF4FF)), card.top, card.bottom), card.topLeft, card.size)
            drawCircle(Color(0xFFFFE08A), card.width * .08f, Offset(card.left + card.width * .14f, card.top + card.height * .14f))
            drawCircle(Color(0xFF9BD3A4), card.width * .62f, Offset(card.left + card.width * .1f, card.bottom + card.width * .42f))
            drawCircle(Color(0xFF86C793), card.width * .7f, Offset(card.right - card.width * .02f, card.bottom + card.width * .5f))
            person(left, Color(0xFFFF8A5B), Color(0xFF5A3B2E), 1f, false)
            person(right, Color(0xFF5B8CFF), Color(0xFF2B2B38), moment, true)
        }
        val v = pick.value
        if (v <= 0f) return
        val a = v.coerceIn(0f, 1f)
        drawCircle(Color.White.copy(a), r * (1.75f - .3f * v), right, style = Stroke(2.6f))
        for (i in 0..9) {
            val x = from.x + (to.x - from.x) * i / 9f
            block(x - 1.2f, from.y - 7f, 2.4f, 14f, Color.White, 1.2f, a * .34f)
        }
        block(from.x, from.y - 1.5f, (to.x - from.x) * moment, 3f, FINGER, 1.5f, a)
        val thumb = Offset(from.x + (to.x - from.x) * moment, from.y)
        drawCircle(Color.White.copy(a), 13f, thumb)
        drawCircle(FINGER.copy(a), 5f, thumb)
    }

    /** With [mood] 0 the eyes are closed, with 1 it is a smile. */
    private fun DrawScope.person(at: Offset, shirt: Color, hair: Color, mood: Float, long: Boolean) {
        val skin = Color(0xFFFFD9BD)
        if (long) drawRoundRect(hair, at - Offset(r * 1.12f, r * .9f), Size(r * 2.24f, r * 2.5f), CornerRadius(r))
        drawRoundRect(shirt, at + Offset(-r * 1.55f, r * 1.28f), Size(r * 3.1f, r * 5f), CornerRadius(r * 1.2f))
        drawRoundRect(skin, at + Offset(-r * .34f, r * .7f), Size(r * .68f, r * .86f), CornerRadius(r * .3f))
        drawCircle(hair, r * 1.1f, at - Offset(0f, r * .12f))
        drawOval(skin, at - Offset(r * .86f, r * .62f), Size(r * 1.72f, r * 1.72f))
        val ink = Color(0xFF3A2A25)
        val open = ((mood - .25f) / .5f).coerceIn(0f, 1f)
        for (side in listOf(-1f, 1f)) {
            val eye = at + Offset(side * r * .36f, r * .18f)
            if (open < .15f) drawArc(ink, 20f, 140f, false, eye - Offset(r * .14f, r * .14f), Size(r * .28f, r * .2f), style = Stroke(r * .06f, cap = StrokeCap.Round))
            else drawOval(ink, eye - Offset(r * .09f, r * .12f * open), Size(r * .18f, r * .24f * open))
            drawCircle(Color(0xFFFF9C8F).copy(.5f * mood), r * .15f, at + Offset(side * r * .56f, r * .48f))
        }
        val curve = -.06f + .30f * mood
        drawPath(Path().apply {
            moveTo(at.x - r * .30f, at.y + r * (.60f - curve * .3f))
            quadraticTo(at.x, at.y + r * (.60f + curve * 1.5f), at.x + r * .30f, at.y + r * (.60f - curve * .3f))
        }, ink, style = Stroke(r * .07f, cap = StrokeCap.Round))
    }
}

/** Flyme 9: the grip of the small window pulled down makes it fill the screen. */
internal class WidenTrick(c: Craft) : Trick(c) {
    private val t = value()
    private var from: Float? = null
    private val window = Rect(Offset(w * .13f, h * .17f), Size(w * .74f, h * .54f))

    override fun down(x: Float, y: Float) { if (!done && t.value < .5f && y > window.bottom - 60f) { from = y; c.feel(Feel.TICK) } }
    override fun move(x: Float, y: Float) { from?.let { f -> go { t.snapTo(((y - f) / (h * .5f)).coerceIn(0f, .7f)) } } }
    override fun up(x: Float, y: Float) {
        val f = from ?: return
        from = null
        if (y - f > 44f) go { c.feel(Feel.PRESS); t.to(1f, 460); finish(700) } else go { t.to(0f, 280) }
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.down(w / 2, window.bottom + 14f)
        hand.to(w / 2, h * .92f, 460)
        hand.up()
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 1)
        val v = t.value
        drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .22f)
        val box = mix(window, full, v)
        page(box, 24f * (1f - v), 0, 1f, 1f - v)
        block(box.center.x - 42f, box.bottom + 12f, 84f, 5f, Color.White, 2.5f, 1f - v)
    }
}

/** Flyme 10: two fingers give the floating window the size it should have. */
internal class PinchTrick(c: Craft) : Trick(c) {
    private var scale by mutableFloatStateOf(1f)
    private var base = 1f
    private val settle = value(1f)
    private val at = Offset(w / 2, h * .44f)

    override fun pinch(by: Float) {
        val next = (base * by).coerceIn(.8f, 2f)
        if ((next * 8).toInt() != (scale * 8).toInt()) c.feel(Feel.TICK)
        scale = next
    }
    override fun release() {
        val start = scale
        val goal = scale.coerceIn(1f, 1.85f)
        base = goal
        if (start != goal) go { settle.snapTo(0f); settle.animateTo(1f, androidx.compose.animation.core.tween(280, easing = Arrive)) { scale = start + (goal - start) * value } }
        if (goal > 1.35f) finish(800)
    }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.pinch(at, Offset(w * .10f, -h * .06f), Offset(w * .30f, -h * .21f), 820)
    }
    override fun DrawScope.draw(clock: Float) {
        page(full, 0f, 1)
        val size = Size(w * .42f, w * .42f * 1.72f) * scale
        val box = Rect(at - Offset(size.width / 2, size.height / 2), size)
        page(box, 18f, 0, 1f, 1f)
    }
}

/** Flyme AIOS 2: light flows from the key around the screen when Aicy is called. */
internal class AuraTrick(c: Craft) : Trick(c) {
    override val breathes get() = true
    private val flow = value()
    private val push = value()
    private val pill = value()
    private val key = Offset(w - 4f, h * .30f)
    private var on = false

    override fun down(x: Float, y: Float) {
        if (on || x < w - 80f || kotlin.math.abs(y - key.y) > 80f) return
        on = true
        c.feel(Feel.PRESS)
        go { push.to(1f, 140, Even) }
        go { delay(140); launch { delay(360); pill.to(1f, 560, Alive) }; flow.to(1f, 1250, androidx.compose.animation.core.CubicBezierEasing(.3f, 0f, .2f, 1f)); finish(1500) }
    }
    override fun up(x: Float, y: Float) { go { push.to(0f, 260, Even) } }
    override suspend fun show(hand: Hand) {
        delay(500)
        hand.down(key.x - 6f, key.y)
        delay(420)
        hand.up()
    }

    override fun DrawScope.draw(clock: Float) {
        desk(1f - .45f * flow.value)
        val v = flow.value
        drawRect(Color(0xFF0B0716), Offset.Zero, Size(w, h), alpha = .55f * v)
        block(w - 5f - 2f * push.value, key.y - 34f, 7f, 68f, Color.White, 3.5f, .85f * (1f - v))
        if (v > 0f) {
            val round = 44f
            // Starts at the key and runs both ways until the ends meet.
            val edge = Path().apply {
                moveTo(w, key.y)
                lineTo(w, h - round); quadraticTo(w, h, w - round, h)
                lineTo(round, h); quadraticTo(0f, h, 0f, h - round)
                lineTo(0f, round); quadraticTo(0f, 0f, round, 0f)
                lineTo(w - round, 0f); quadraticTo(w, 0f, w, round)
                lineTo(w, key.y)
            }
            val measure = PathMeasure().apply { setPath(edge, false) }
            val length = measure.length
            val lit = Path()
            measure.getSegment(0f, length * v / 2, lit, true)
            measure.getSegment(length * (1f - v / 2), length, lit, true)
            val breath = .5f + .5f * sin(clock * 2f * PI.toFloat() / 2.6f)
            val turn = clock * 46f
            val brush = Brush.sweepGradient(LIGHTS, Offset(w / 2, h / 2))
            for (i in 24 downTo 1) drawPath(lit, brush, .042f + .02f * breath, Stroke(i * (3.9f + 1.1f * breath), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(lit, brush, 1f, Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // A soft light wanders along with it.
            val a = turn * PI.toFloat() / 180f
            val spot = Offset(w / 2 + kotlin.math.cos(a) * w * .5f, h * .93f)
            drawRect(Brush.radialGradient(listOf(Color(0xFFB45CFF).copy(.42f * v), Color.Transparent), spot, w * .6f), Offset.Zero, Size(w, h))
        }
        val p = pill.value
        if (p > 0f) {
            val at = Offset(w / 2, h * .86f + (1f - p) * 120f)
            drawRoundRect(Color.White, at - Offset(74f, 30f), Size(148f, 60f), CornerRadius(30f), alpha = p.coerceIn(0f, 1f))
            icon("com.meizu.voiceassistant", at - Offset(42f, 0f), 34f, p.coerceIn(0f, 1f))
            text("Aicy", at.x + 18f, at.y, 21f, Color.White, brush = aicy(at.x - 14f, at.x + 48f))
        }
    }

    private companion object {
        /** Closes where it starts. */
        val LIGHTS = listOf(Color(0xFFFF4F7B), Color(0xFFFF9A2E), Color(0xFFFF4F7B), Color(0xFFB45CFF), Color(0xFF4C7DFF), Color(0xFF38C6FF), Color(0xFFB45CFF), Color(0xFFFF4F7B))
    }
}
