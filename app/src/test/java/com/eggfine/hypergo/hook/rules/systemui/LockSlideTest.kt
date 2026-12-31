package com.eggfine.hypergo.hook.rules.systemui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LockSlideTest {
    // The pad of HyperOS in dp: 103 from one digit to the next, 78 from row to row. 0 is in the middle of the last row.
    private val xs = FloatArray(10) { if (it == 0) 103f else (it - 1) % 3 * 103f }
    private val ys = FloatArray(10) { if (it == 0) 234f else (it - 1) / 3 * 78f }
    private val radius = SlidePath.radius(xs, ys)

    /** Slides straight from digit to digit, seen every [step] dp, and says what comes after the first one. */
    private fun slide(vararg over: Int, step: Float = 9f, xs: FloatArray = this.xs, ys: FloatArray = this.ys): List<Int> {
        val path = SlidePath(xs, ys, radius, over[0], xs[over[0]], ys[over[0]])
        return over.toList().zipWithNext().flatMap { (a, b) ->
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val count = maxOf(1, (maxOf(abs(dx), abs(dy)) / step).toInt())
            (1..count).flatMap { path.move(xs[a] + dx * it / count, ys[a] + dy * it / count) }
        }
    }

    @Test
    fun `digits come in the order of the finger, also when it is only seen now and then`() {
        for (step in listOf(1f, 9f, 60f, 1000f)) {
            assertEquals(listOf(2, 3, 6, 5, 4), slide(1, 3, 6, 4, step = step))
            assertEquals(listOf(5, 9), slide(1, 9, step = step))
            assertEquals(listOf(8, 5, 2), slide(0, 2, step = step))
        }
    }

    @Test
    fun `a digit counts again after another one, but never twice in a row`() {
        assertEquals(listOf(2, 1, 2), slide(1, 2, 1, 2))
        val path = SlidePath(xs, ys, radius, 5, xs[5], ys[5])
        assertEquals(emptyList<Int>(), path.move(xs[5] + 45f, ys[5]))
        assertEquals(emptyList<Int>(), path.move(xs[5], ys[5]))
    }

    @Test
    fun `the finger can go between two digits`() {
        for ((from, to) in listOf(1 to 8, 1 to 6, 3 to 8, 7 to 2, 4 to 3, 9 to 2, 0 to 4, 0 to 6)) assertEquals("$from to $to", listOf(to), slide(from, to))
    }

    @Test
    fun `a tap that is not still, or slides off the digits, types nothing more`() {
        for (digit in 0..9) for ((dx, dy) in listOf(40f to 0f, -40f to 0f, 0f to 36f, 0f to -36f, 28f to 28f)) {
            assertEquals(emptyList<Int>(), SlidePath(xs, ys, radius, digit, xs[digit], ys[digit]).move(xs[digit] + dx, ys[digit] + dy))
        }
        assertEquals(emptyList<Int>(), SlidePath(xs, ys, radius, 1, 0f, 0f).move(-200f, -300f))
    }

    @Test
    fun `digits are found where they are shuffled to`() {
        val order = listOf(7, 0, 3, 1, 9, 5, 8, 2, 6, 4)
        val places = FloatArray(10) { xs[LockKeypad.USUAL[order.indexOf(it)]] } to FloatArray(10) { ys[LockKeypad.USUAL[order.indexOf(it)]] }
        assertEquals(listOf(0, 3), slide(7, 3, xs = places.first, ys = places.second))
        assertEquals(listOf(9, 6), slide(7, 6, xs = places.first, ys = places.second))
    }

    @Test
    fun `without a place for each digit there is nothing to slide over`() {
        assertEquals(0f, SlidePath.radius(FloatArray(10), FloatArray(10)))
        assertTrue(radius < 39f)
    }

    @Test
    fun `the line runs to each new digit and then goes away`() {
        val line = SlideLine()
        line.add(0f, 0f, 1000)
        assertFalse(line.isSeen(1000))
        line.add(100f, 0f, 1000)
        assertEquals(listOf(0f to 0f, 0f to 0f), line.points(1000))
        assertEquals(50f, line.points(1050).last().first, .01f)
        assertEquals(100f, line.points(1110).last().first, .01f)
        assertEquals(50f, line.points(1110).first().first, .01f)
        assertFalse(line.isSeen(1220))
        assertTrue(line.points(1220).isEmpty())
        // Two at once: the head turns the corner while the end is still on its way.
        line.add(100f, 80f, 2000)
        line.add(0f, 80f, 2000)
        assertEquals(100f to 80f, line.points(2100).last())
        assertEquals(36.4f, line.points(2100).first().second, .1f)
        assertEquals(3, line.points(2150).size)
        assertEquals(50f to 80f, line.points(2150).last())
        assertTrue(line.isSeen(2439))
        assertFalse(line.isSeen(2440))
    }

    @Test
    fun `it is off at first and needs the system interface to restart`() {
        val entry = SettingCatalog.entries.single { it.titleRes == R.string.slide_lock_screen_keypad }
        assertEquals(RestartScope.SYSTEM_UI, entry.scope)
        val switch = entry.switch!!
        assertFalse(switch.isOn(ConfigSnapshot()))
        val on = switch.turn(ConfigSnapshot(), true).system.security
        assertTrue(on.lockScreenSlidePin)
        assertFalse(on.lockScreenShufflePin)
    }
}
