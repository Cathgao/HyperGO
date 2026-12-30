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

    private fun shown(sb: StatusBarConfig, data: Int = 7, sims: List<Int> = listOf(3, 7)) =
        MobileSignalRule.shown(sb, sims, data) { if (it == 3) 0 else 1 }

    @Test
    fun `an icon for both cards is drawn for those that are left`() {
        assertEquals(listOf(3, 7), shown(StatusBarConfig()))
        assertEquals("the second card takes over", listOf(7), shown(StatusBarConfig(mobileHideSim1 = true)))
        assertEquals(listOf(3), shown(StatusBarConfig(mobileHideSim2 = true)))
        assertEquals(emptyList<Int>(), shown(StatusBarConfig(mobileHideSim1 = true, mobileHideSim2 = true)))
        assertEquals(listOf(7), shown(StatusBarConfig(mobileOnlyDataSim = true)))
        assertEquals("after a change of the card", listOf(3), shown(StatusBarConfig(mobileOnlyDataSim = true), data = 3))
        assertEquals("while none is chosen", listOf(3, 7), shown(StatusBarConfig(mobileOnlyDataSim = true), data = -1))
    }

    @Test
    fun `the first card need not have the lowest number`() {
        val slots = { subId: Int -> if (subId == 7) 0 else 1 }
        assertEquals(listOf(3), MobileSignalRule.shown(StatusBarConfig(mobileHideSim1 = true), listOf(3, 7), 7, slots))
    }

    private fun signals(sb: StatusBarConfig, data: Int = 7) = StatusSignals.signalsOf(
        sims = listOf(3, 7), shown = shown(sb, data), dataId = data, slotOf = { if (it == 3) 0 else 1 },
        levels = mapOf(3 to 2, 7 to 4), types = mapOf(3 to "4G", 7 to "5G"), wifi = null
    )

    @Test
    fun `the fused icon has no hidden card`() {
        assertEquals(StatusSignals.Signals(2, 4, 4, null, "5G"), signals(StatusBarConfig()))
        assertEquals(StatusSignals.Signals(null, 4, 4, null, "5G"), signals(StatusBarConfig(mobileHideSim1 = true)))
        assertEquals("the card for data is hidden", StatusSignals.Signals(2, null, null, null, "4G"), signals(StatusBarConfig(mobileHideSim2 = true)))
        assertEquals(StatusSignals.Signals(2, null, 2, null, "4G"), signals(StatusBarConfig(mobileOnlyDataSim = true), data = 3))
        assertEquals(StatusSignals.Signals(), signals(StatusBarConfig(mobileHideSim1 = true, mobileHideSim2 = true)))
    }

    @Test
    fun `it is known when the card does not matter`() {
        assertFalse(MobileSignalRule.byCard(StatusBarConfig(mobileHideOnWifi = true)))
        assertTrue(MobileSignalRule.byCard(StatusBarConfig(mobileOnlyDataSim = true)))
    }
}
