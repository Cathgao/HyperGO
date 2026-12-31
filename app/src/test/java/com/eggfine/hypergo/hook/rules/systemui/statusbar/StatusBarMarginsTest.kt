package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarMarginsTest {
    @Test fun withoutAChangeTheSystemDecides() {
        for (system in listOf(0, 5, 80)) assertEquals(system, sideInset(system, 0, 36))
    }

    @Test fun aSideMovesOutUntilTheEdgeOrTheCamera() {
        assertEquals(50, sideInset(80, -30, 0))
        assertEquals(0, sideInset(80, -200, 0))
        assertEquals(36, sideInset(80, -72, 36))
        assertEquals(120, sideInset(130, -30, 120))
        assertEquals(110, sideInset(80, 30, 36))
    }

    @Test fun lessThanTheLeastOfTheSystemIsNotMadeMore() {
        assertEquals(10, sideInset(10, -6, 36))
        assertEquals(16, sideInset(10, 6, 36))
        assertEquals(0, sideInset(0, -6, 36))
    }

    /** Lays the three parts out like the horizontal `LinearLayout` of the system does. */
    @Test fun theCameraStaysWhereItIs() {
        val width = 1220
        val inset = 80
        val camera = 100
        for (leftOut in listOf(-60, -7, 0, 25, 80)) for (rightOut in listOf(-60, 0, 11, 80)) {
            val gaps = BlockGaps.of(leftOut, rightOut)
            assertTrue(gaps.left >= 0 && gaps.right >= 0)
            val block = (width - 2 * inset + leftOut + rightOut - camera - gaps.left - gaps.right) / 2f
            val cameraLeft = inset - leftOut + block + gaps.left
            assertEquals("$leftOut $rightOut", (width - camera) / 2f, cameraLeft, 0f)
            assertEquals("$leftOut $rightOut", (width - inset + rightOut).toFloat(), cameraLeft + camera + gaps.right + block, 0f)
        }
    }
}
