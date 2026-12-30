package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileSignalRuleTest {
    /** Two cards, of which the second one is for data. */
    private fun hidden(sb: StatusBarConfig, data: Int = 7) =
        listOf(0 to 3, 1 to 7).filter { (slot, subId) -> MobileSignalRule.hides(sb, slot, subId, data) }.map { it.first }

    @Test
    fun `each switch is for its own card`() {
        assertEquals(emptyList<Int>(), hidden(StatusBarConfig()))
        assertEquals(listOf(0), hidden(StatusBarConfig(mobileHideSim1 = true)))
        assertEquals(listOf(1), hidden(StatusBarConfig(mobileHideSim2 = true)))
        assertEquals(listOf(0, 1), hidden(StatusBarConfig(mobileHideSim1 = true, mobileHideSim2 = true)))
    }

    @Test
    fun `only the card for data is left`() {
        val sb = StatusBarConfig(mobileOnlyDataSim = true)
        assertEquals(listOf(0), hidden(sb))
        assertEquals("after a change of the card", listOf(1), hidden(sb, data = 3))
        assertEquals("while none is chosen", emptyList<Int>(), hidden(sb, data = -1))
    }

    @Test
    fun `it is known when the card does not matter`() {
        assertFalse(MobileSignalRule.byCard(StatusBarConfig(mobileHideOnWifi = true)))
        assertTrue(MobileSignalRule.byCard(StatusBarConfig(mobileOnlyDataSim = true)))
    }
}
