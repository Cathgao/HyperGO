package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.DualRowPreset
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompoundIconTest {
    /** Until the user changes it in the system settings, which hides the alarm. */
    private val byDefault = SystemHiddenIcons.parse(null)
    private val merged = StatusBarConfig(compoundIconEnabled = true)

    private fun pick(sb: StatusBarConfig, vararg active: String, hidden: Set<String> = byDefault) =
        CompoundIcon.pick(sb, hidden) { it in active }

    @Test
    fun `the first active icon wins`() {
        assertEquals("zen", pick(merged, "zen", "volume", "location"))
        assertEquals("location", pick(merged, "location"))
        assertNull(pick(merged))
        assertEquals("location", pick(merged.copy(compoundIconPriority = listOf("location", "zen")), "zen", "location"))
    }

    @Test
    fun `an alarm that the system hides leaves the place to the next one`() {
        assertEquals("location", pick(merged, "alarm_clock", "location"))
        assertNull(pick(merged, "alarm_clock"))
        assertEquals("alarm_clock", pick(merged, "alarm_clock", "location", hidden = emptySet()))
        assertEquals("alarm_clock", pick(merged.copy(ignoreSysIconHide = true), "alarm_clock", "location"))
    }

    @Test
    fun `what the user hides is left out in any case`() {
        val sb = merged.copy(hiddenStatusBarSlots = setOf("zen", "alarm_clock"), ignoreSysIconHide = true)
        assertEquals("volume", pick(sb, "zen", "volume"))
        assertEquals("location", pick(sb, "zen", "alarm_clock", "location"))
    }

    @Test
    fun `the system hides nothing in the icon groups of HyperGO`() {
        val left = merged.copy(leftContainerEnabled = true)
        assertEquals("alarm_clock", pick(left, "alarm_clock", "location"))
        assertEquals("location", pick(left.copy(leftContainerSlots = setOf("zen")), "alarm_clock", "location"))
        assertEquals("location", pick(left.copy(leftContainerBlockSlots = setOf("alarm_clock")), "alarm_clock", "location"))

        fun rows(layout: DualRowLayout) = left.copy(dualRowEnabled = true, dualRowLayoutCode = layout.encode())
        assertEquals("others in the second row", "alarm_clock", pick(rows(DualRowPreset.SPLIT_ICONS.layout), "alarm_clock", "location"))
        val top = DualRowPreset.TIME_AND_NOTIFICATIONS.layout
        assertEquals("others at the top right", "location", pick(rows(top), "alarm_clock", "location"))
        assertEquals(RowZone.TOP_RIGHT, top.zoneOf(RowItem.Icon(RowItem.Icon.OTHERS)))
    }

    @Test
    fun `an empty list of the system is not the default one`() {
        assertEquals(emptySet<String>(), SystemHiddenIcons.parse(""))
        assertEquals(setOf("vpn", "nfc"), SystemHiddenIcons.parse("vpn,nfc,"))
        assertEquals(9, byDefault.size)
    }
}
