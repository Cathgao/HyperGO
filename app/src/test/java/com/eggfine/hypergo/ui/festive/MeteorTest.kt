package com.eggfine.hypergo.ui.festive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteorTest {
    @Test fun headAndTailAreTouchableButNotTheWholeHero() {
        for (winter in listOf(true, false)) {
            val star = Meteor(0, winter)
            star.move(360f, 182f, 2f)
            assertTrue(star.hit(star.x, star.y))
            assertTrue(star.hit(star.x + star.vx * .6f, star.y + star.vy * .6f))
            assertFalse(star.hit(star.x, star.y + 42f))
            assertFalse(star.hit(15f, 70f))
            star.move(360f, 182f, 0f)
            assertFalse(star.hit(star.x, star.y))
        }
    }

    @Test fun aWishStaysWhereTheMeteorWasTapped() {
        val star = Meteor(1, false)
        star.move(380f, 720f, 1f)
        val x = star.x
        val y = star.y
        star.wish(1f)
        star.move(380f, 720f, 1.6f)
        assertEquals(x, star.wishX, .001f)
        assertEquals(y, star.wishY, .001f)
        assertTrue(star.x < x && star.y > y)
    }
}
