package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.hook.core.BatteryDetailPlace.AFTER_BATTERY
import com.eggfine.hypergo.hook.core.BatteryDetailPlace.AFTER_CLOCK
import com.eggfine.hypergo.hook.core.BatteryDetailPlace.BEFORE_BATTERY
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import com.eggfine.hypergo.ui.share.upgraded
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

    /** What [count] of an older version means with these settings. */
    private fun older(count: Int, vararg values: Pair<String, Any>) =
        stored("sb_bat_detail_left" to true, "sb_bat_detail_icons_after" to count, *values).batteryDetailBeforeIcon

    @Test
    fun `a number of icons becomes the icon that it most likely was`() {
        assertEquals("", older(0))
        assertEquals("wifi", older(1))
        assertEquals("the signal with one SIM card", "mobile", older(2))
        assertEquals("the signal with two SIM cards", "mobile", older(3))
        for (count in 4..9) assertEquals("$count depends on the icons that were there", "", older(count))
        for (count in 10..12) assertEquals("before all icons", "network_speed", older(count))
        for (count in listOf(-1, Int.MIN_VALUE)) assertEquals("", older(count))
    }

    @Test
    fun `a number of icons follows the order of the icons`() {
        val swapped = "sb_wifi_swap_mobile" to true
        assertEquals(listOf("mobile", "wifi", "wifi"), (1..3).map { older(it, swapped) })
        val order = arrayOf<Pair<String, Any>>("sb_icon_order_en" to true, "sb_icon_order_list" to "mobile,network_speed,wifi,bluetooth")
        assertEquals(listOf("wifi", "mobile", "mobile", "", "mobile"), listOf(1, 2, 3, 4, 12).map { older(it, *order) })
        assertEquals("only the signal is left", listOf("mobile", "", ""), (1..3).map { older(it, "sb_icon_hide_sb" to "wifi") })
        assertEquals("both are in the battery icon", listOf("", "", ""), (1..3).map { older(it, "sb_fused_icon" to true) })
    }

    @Test
    fun `the number only counts until an icon is stored`() {
        assertEquals("", older(2, "sb_bat_detail_before_icon" to ""))
        assertEquals("zen", older(2, "sb_bat_detail_before_icon" to "zen"))
        val upgraded = configOf(mapOf("sb_bat_detail_left" to true, "sb_bat_detail_icons_after" to 2))
        assertEquals("mobile", upgraded.toValues()["sb_bat_detail_before_icon"])
        assertEquals(upgraded, configOf(upgraded.toValues()))
        // Later changes of the order do not choose another icon.
        assertEquals("mobile", configOf(upgraded.toValues() + ("sb_wifi_swap_mobile" to true)).statusBar.batteryDetailBeforeIcon)
    }

    @Test
    fun `an icon that this version does not offer is next to the battery`() {
        assertEquals("", stored("sb_bat_detail_before_icon" to "something").batteryDetailBeforeIcon)
        assertEquals("", stored("sb_bat_detail_before_icon" to "handle").batteryDetailBeforeIcon)
    }

    @Test
    fun `every icon on offer has a name and a place`() {
        val offered = StatusBarCatalog.batteryDetailIcons
        assertEquals(offered, StatusBarCatalog.systemIconOrder.filter { it in offered })
        for (slot in offered) assertEquals(slot, StatusBarCatalog.allIconSlots.single { it.slot == slot }.labelRes, StatusBarCatalog.labelOfBatteryDetailIcon(slot))
        assertEquals(StatusBarCatalog.systemIconOrder.distinct(), StatusBarCatalog.systemIconOrder)
    }

    @Test
    fun `a code of an older version brings its icon along`() {
        val shared = upgraded(mapOf("sb_bat_detail_en" to true, "sb_bat_detail_left" to true, "sb_bat_detail_icons_after" to 2))
        assertFalse("sb_bat_detail_icons_after" in shared)
        for (mine in listOf("", "zen")) {
            val current = ConfigSnapshot(statusBar = StatusBarConfig(batteryDetailBeforeIcon = mine))
            val draft = Sharing.preview(SharedConfig(values = shared), current)
            assertEquals("mobile", draft.result.statusBar.batteryDetailBeforeIcon)
            assertEquals(BEFORE_BATTERY, draft.result.statusBar.batteryDetailPlace)
        }
        val plain = mapOf<String, Any>("sb_bat_detail_left" to true)
        assertEquals(plain, upgraded(plain))
    }

    @Test
    fun `a backup of an older version brings its icon along`() {
        val older = ConfigSnapshot(statusBar = StatusBarConfig(batteryDetailEnabled = true, batteryDetailLeftSide = true)).toValues() -
            "sb_bat_detail_before_icon" + ("sb_bat_detail_icons_after" to 1)
        val current = ConfigSnapshot(statusBar = StatusBarConfig(batteryDetailBeforeIcon = "zen"))
        val draft = Sharing.preview(BackupContent(older, 0L), current)
        assertEquals("wifi", draft.result.statusBar.batteryDetailBeforeIcon)
        assertEquals("the number is not kept as something else", null, draft.backup)
        // A backup of today still has the number if that was never cleared from the phone.
        val today = Sharing.preview(BackupContent(older + ("sb_bat_detail_before_icon" to "mobile"), 0L), current)
        assertEquals("mobile", today.result.statusBar.batteryDetailBeforeIcon)
    }
}
