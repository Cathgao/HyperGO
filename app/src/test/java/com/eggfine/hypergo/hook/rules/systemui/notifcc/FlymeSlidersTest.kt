package com.eggfine.hypergo.hook.rules.systemui.notifcc

import org.junit.Assert.assertEquals
import org.junit.Test

/** The colours are `qs_slider_progress` and `qs_icon_bg_active_yellow` of Flyme 12.7. */
class FlymeSlidersTest {
    private val day = FlymeColors(dark = false)
    private val night = FlymeColors(dark = true)

    @Test
    fun `the volume is yellow while it is boosted and blue again afterwards`() {
        assertEquals(0xFFFFBE0A.toInt(), day.fill(isOff = false, isBoosted = true))
        assertEquals(0xFFF9BD4C.toInt(), night.fill(isOff = false, isBoosted = true))
        assertEquals(day.blue, day.fill(isOff = false, isBoosted = false))
        assertEquals(night.blue, night.fill(isOff = false, isBoosted = false))
    }

    @Test
    fun `a slider that cannot be used is grey in any case`() {
        for (colors in listOf(day, night)) for (isBoosted in listOf(false, true)) {
            assertEquals(colors.iconNone, colors.fill(isOff = true, isBoosted = isBoosted))
        }
    }
}
