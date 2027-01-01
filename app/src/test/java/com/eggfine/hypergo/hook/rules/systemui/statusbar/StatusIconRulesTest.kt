package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.DualRowPreset
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusIconRulesTest {
    private val active = setOf("bluetooth", "zen", "alarm_clock", "location", "nfc", "wifi", "mobile")
    private val byDefault = SystemHiddenIcons.parse(null)
    private val sb = StatusBarConfig()

    private fun shown(sb: StatusBarConfig, active: Set<String> = this.active, hidden: Set<String> = byDefault) =
        StatusIconRules.shown(sb, active, hidden)

    @Test
    fun `without an order of its own the status bar keeps that of the system`() {
        assertEquals(listOf("nfc", "location", "bluetooth", "zen", "mobile", "wifi"), shown(sb))
        assertEquals(listOf("wifi", "mobile"), shown(sb.copy(wifiSwapMobile = true), setOf("wifi", "mobile")))
    }

    @Test
    fun `the order of the user counts, with the rest after it`() {
        val own = sb.copy(iconCustomOrderEnabled = true, iconCustomOrder = listOf("wifi", "zen", "bluetooth"))
        assertEquals(listOf("wifi", "zen", "bluetooth", "nfc", "location", "mobile"), shown(own))
        assertEquals(listOf("mobile", "zen", "bluetooth", "nfc", "location", "wifi"), shown(own.copy(wifiSwapMobile = true)))
        assertEquals(shown(sb), shown(own.copy(iconCustomOrderEnabled = false)))
    }

    @Test
    fun `icons that are not active go first when that is on`() {
        val own = sb.copy(iconCustomOrderEnabled = true, iconCustomOrder = listOf("wifi", "zen", "bluetooth"), iconAutoMoveInvisible = true)
        val slots = listOf("bluetooth", "wifi", "zen")
        assertEquals(listOf("zen", "wifi", "bluetooth"), StatusIconRules.arranged(slots, null, own, { it != "zen" }) { it })
        assertEquals(listOf("wifi", "zen", "bluetooth"), StatusIconRules.arranged(slots, null, own.copy(iconAutoMoveInvisible = false), { it != "zen" }) { it })
    }

    @Test
    fun `nothing moves before the order of the system is known`() {
        val slots = listOf("zen", "bluetooth", "wifi")
        assertEquals(slots, StatusIconRules.arranged(slots, null, sb) { it })
        assertEquals(listOf("bluetooth", "wifi", "zen"), StatusIconRules.arranged(slots, listOf("bluetooth", "wifi"), sb) { it })
    }

    @Test
    fun `hidden icons stay away`() {
        assertEquals(listOf("nfc", "location", "mobile", "wifi"), shown(sb.copy(hiddenStatusBarSlots = setOf("zen", "bluetooth"))))
        assertEquals("the system hides the alarm", true, "alarm_clock" !in shown(sb))
        assertEquals(true, "alarm_clock" in shown(sb.copy(ignoreSysIconHide = true)))
        assertEquals(false, "alarm_clock" in shown(sb.copy(ignoreSysIconHide = true, hiddenStatusBarSlots = setOf("alarm_clock"))))
    }

    @Test
    fun `the group next to the clock shows what was put there`() {
        val left = sb.copy(leftContainerEnabled = true, leftContainerSlots = setOf("alarm_clock", "zen", "volume"), leftContainerBlockSlots = setOf("volume"))
        assertEquals(setOf("alarm_clock", "zen"), StatusIconRules.leftSlots(left))
        assertEquals(emptySet<String>(), StatusIconRules.leftSlots(left.copy(leftContainerEnabled = false)))
        assertEquals(true, "alarm_clock" in shown(left))
        assertEquals(true, "zen" in shown(left.copy(hiddenStatusBarSlots = setOf("zen"))))
    }

    @Test
    fun `merged icons share one place`() {
        val merged = sb.copy(compoundIconEnabled = true)
        assertEquals(listOf("nfc", "bluetooth", "zen", "mobile", "wifi"), shown(merged))
        assertEquals(listOf("nfc", "location", "bluetooth", "mobile", "wifi"), shown(merged.copy(compoundIconPriority = listOf("location", "zen", "volume", "alarm_clock"))))
        assertEquals(listOf("nfc", "location", "bluetooth", "mobile", "wifi"), shown(merged.copy(hiddenStatusBarSlots = setOf("zen"))))
    }

    @Test
    fun `two rows follow the order of their zones and hide the same icons`() {
        val rows = sb.copy(dualRowEnabled = true, dualRowLayoutCode = DualRowPreset.SPLIT_ICONS.layout.encode())
        assertEquals(rows.effectiveIconOrder.filter { it in active }, shown(rows))
        assertEquals(false, "zen" in shown(rows.copy(hiddenStatusBarSlots = setOf("zen"))))
    }

    @Test
    fun `the order of the system names what the page lists`() {
        val unknown = StatusBarCatalog.allIconSlots.map { it.slot } - StatusIconRules.SYSTEM_ORDER.toSet()
        // Not in the list of the system either.
        assertEquals(listOf("data_saver"), unknown)
    }

    @Test
    fun `notification icons`() {
        assertEquals(3, NotificationLines.limit(sb, 3))
        assertEquals(5, NotificationLines.limit(sb.copy(notifMaxIcons = 5), 1))
        assertEquals("turned off in the system", 0, NotificationLines.limit(sb.copy(notifMaxIcons = 5), 0))
        assertEquals("two lines show all", 24, NotificationLines.limit(sb.copy(notifTwoLines = true), 1))
        assertEquals(4, NotificationLines.limit(sb.copy(notifTwoLines = true, notifMaxIcons = 4), 1))
    }

    @Test
    fun `only connected devices that can really show are counted`() {
        val devices = StatusBarCatalog.allIconSlots.filter { it.categoryRes == R.string.hyperconnect_devices }.map { it.slot }
        fun count(sb: StatusBarConfig, inControlCenter: Boolean = false) = StatusIconRules.countShown(sb, devices, byDefault, inControlCenter)
        assertEquals(9, devices.size)
        assertEquals("the system hides the others", 2, count(sb))
        assertEquals(9, count(sb.copy(ignoreSysIconHide = true)))
        assertEquals(7, count(sb.copy(ignoreSysIconHide = true, hiddenStatusBarSlots = setOf("phone", "stereo", "wifi"))))
        assertEquals("next to the clock", 3, count(sb.copy(leftContainerEnabled = true, leftContainerSlots = setOf("phone"))))
        assertEquals("Control Center leaves them out", 1, count(sb.copy(ignoreSysIconHide = true), inControlCenter = true))
        assertEquals(0, count(sb.copy(hiddenControlCenterSlots = setOf("dist_compute")), inControlCenter = true))
        // Not one of the connected devices, and on the same list of the system.
        assertTrue("wireless_headset" in StatusBarCatalog.neverInControlCenter)
    }
}
