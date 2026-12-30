package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.core.CcLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The devices in the card of the smart home. */
class HomeCardTest {
    @Test
    fun `there is always room for the button beside the devices`() {
        val found = CcLayout.sizes(CcLayout.HOME).associate { it.w to HomeTaps.devices(it.w) }
        assertEquals(mapOf(4 to 3, 3 to 3, 2 to 2), found)
    }

    @Test
    fun `a tap shows at once and stays until the device answers`() {
        val taps = HomeTaps()
        assertFalse(taps.shown("fan", false, 0L))
        taps.tap("fan", true, 100L)
        assertTrue("still the old answer", taps.shown("fan", false, 200L))
        assertFalse("others are as they were", taps.shown("lamp", false, 200L))
        assertTrue("the device has done it", taps.shown("fan", true, 900L))
        assertFalse("and is switched off elsewhere", taps.shown("fan", false, 950L))
    }

    @Test
    fun `a device that does not answer goes back`() {
        val taps = HomeTaps()
        taps.tap("fan", true, 0L)
        assertTrue(taps.shown("fan", false, HomeTaps.PATIENCE - 1))
        assertFalse(taps.shown("fan", false, HomeTaps.PATIENCE))
        assertFalse(taps.shown("fan", false, 1L))
    }
}
