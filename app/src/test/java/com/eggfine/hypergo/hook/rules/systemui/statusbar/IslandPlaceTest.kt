package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandPlaceTest {
    @Test
    fun `an island only covers what it reaches into`() {
        assertFalse("before it", IslandPlace.covers(400, 680, left = 150, right = 390))
        assertFalse("up to it", IslandPlace.covers(400, 680, left = 150, right = 400))
        assertTrue("a part", IslandPlace.covers(300, 780, left = 150, right = 390))
        assertTrue("all of it", IslandPlace.covers(140, 940, left = 150, right = 390))
    }

    @Test
    fun `it is the same on the right, where the clock is in Arabic`() {
        assertFalse(IslandPlace.covers(400, 680, left = 690, right = 930))
        assertTrue(IslandPlace.covers(300, 780, left = 690, right = 930))
    }
}
