package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.hook.core.BatteryDetailPlace.AFTER_BATTERY
import com.eggfine.hypergo.hook.core.BatteryDetailPlace.AFTER_CLOCK
import com.eggfine.hypergo.hook.core.BatteryDetailPlace.BEFORE_BATTERY
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryDetailPlaceTest {
    private fun stored(vararg values: Pair<String, Any>) = configOf(mapOf(*values)).statusBar

    @Test
    fun `what was stored before there was a third place means the same`() {
        assertEquals(AFTER_BATTERY, stored().batteryDetailPlace)
        assertEquals(AFTER_BATTERY, stored("sb_bat_detail_left" to false).batteryDetailPlace)
        assertEquals(BEFORE_BATTERY, stored("sb_bat_detail_left" to true).batteryDetailPlace)
    }

    @Test
    fun `every place survives being stored`() {
        for (from in BatteryDetailPlace.entries) for (to in BatteryDetailPlace.entries) {
            val chosen = StatusBarConfig().withBatteryDetailPlace(from).withBatteryDetailPlace(to)
            assertEquals(to, chosen.batteryDetailPlace)
            assertEquals(to, configOf(ConfigSnapshot(statusBar = chosen).toValues()).statusBar.batteryDetailPlace)
        }
    }

    @Test
    fun `beside the clock, the side of the battery is remembered for where there is no clock`() {
        val left = StatusBarConfig().withBatteryDetailPlace(BEFORE_BATTERY)
        assertTrue(left.withBatteryDetailPlace(AFTER_CLOCK).batteryDetailLeftSide)
        assertFalse(left.withBatteryDetailPlace(AFTER_BATTERY).withBatteryDetailPlace(AFTER_CLOCK).batteryDetailLeftSide)
    }
}
