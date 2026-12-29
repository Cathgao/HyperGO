package com.eggfine.hypergo.hook.rules.gesture

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeptTouchTest {
    private val down = MotionEvent.ACTION_DOWN
    private val move = MotionEvent.ACTION_MOVE
    private val up = MotionEvent.ACTION_UP
    private val touch = KeptTouch()

    private fun isAgain(downTime: Long, action: Int, now: Long = downTime) = touch.isAgain(downTime, action, now) { true }

    @Test
    fun `nothing is held back before the bar was touched`() {
        assertFalse(isAgain(100, down))
        assertFalse(isAgain(100, up))
    }

    /** Times from a recording: down 532778, up 532852, sent again 533156. */
    @Test
    fun `the tap that the launcher sends again is held back as a whole`() {
        touch.keep(532778)
        assertTrue(isAgain(533156, down))
        assertTrue(isAgain(533156, move))
        assertTrue(isAgain(533156, up))
    }

    @Test
    fun `it may have the old down time`() {
        touch.keep(532778)
        assertTrue(isAgain(532778, down, now = 533156))
        assertTrue(isAgain(532778, up, now = 533156))
    }

    @Test
    fun `two quick taps are both held back`() {
        touch.keep(1000)
        touch.keep(1200)
        assertTrue(isAgain(1500, down))
        assertTrue(isAgain(1500, up))
        assertTrue(isAgain(1700, down))
        assertTrue(isAgain(1700, up))
    }

    @Test
    fun `touches much later or from somebody else go through as a whole`() {
        touch.keep(1000)
        assertFalse(isAgain(9000, down))
        assertFalse(isAgain(9000, up))
        assertFalse(touch.isAgain(1100, down, 1100) { false })
        assertFalse(isAgain(1100, up))
    }

    @Test
    fun `nobody is asked without need`() {
        var asked = 0
        val ask = { asked++; true }
        touch.isAgain(100, down, 100, ask)
        touch.keep(1000)
        touch.isAgain(9000, down, 9000, ask)
        touch.isAgain(1100, up, 1100, ask)
        assertEquals(0, asked)
        touch.isAgain(1100, down, 1100, ask)
        touch.isAgain(1100, up, 1110, ask)
        assertEquals(1, asked)
    }
}
