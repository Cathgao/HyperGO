package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemIconExtrasTest {
    /** The icons that are [shown], in the order of the system, with the text among them as `|`. */
    private fun place(before: String, shown: String, config: StatusBarConfig = StatusBarConfig()): String {
        val icons = shown.split(' ').filter { it.isNotEmpty() }.sortedBy { config.iconPlaces.indexOf(it) }
        val at = SystemIconExtras.placeAmong(icons, config.copy(batteryDetailBeforeIcon = before).slotsAfterBatteryDetail)
        return (icons.take(at) + "|" + icons.drop(at)).joinToString(" ")
    }

    @Test
    fun `the text stands before the chosen icon`() {
        val shown = "network_speed bluetooth mobile wifi"
        assertEquals("network_speed bluetooth mobile wifi |", place("", shown))
        assertEquals("network_speed bluetooth mobile | wifi", place("wifi", shown))
        assertEquals("network_speed bluetooth | mobile wifi", place("mobile", shown))
        assertEquals("| network_speed bluetooth mobile wifi", place("network_speed", shown))
    }

    @Test
    fun `two SIM cards stay together`() = assertEquals("bluetooth | mobile mobile wifi", place("mobile", "bluetooth mobile mobile wifi"))

    @Test
    fun `other icons come and go without the text passing one`() {
        for (before in listOf("", "network_speed", "bluetooth", "zen", "mobile", "wifi")) {
            val all = listOf("network_speed", "alarm_clock", "bluetooth", "zen", "mobile", "wifi")
            val full = place(before, all.joinToString(" ")).split(' ')
            for (away in 0 until (1 shl all.size)) {
                val shown = all.filterIndexed { i, _ -> away shr i and 1 == 0 }
                assertEquals("$before $shown", full.filter { it == "|" || it in shown }.joinToString(" "), place(before, shown.joinToString(" ")))
            }
        }
    }

    @Test
    fun `without the chosen icon the text stays where that would be`() {
        assertEquals("bluetooth mobile |", place("wifi", "bluetooth mobile"))
        assertEquals("| bluetooth mobile", place("network_speed", "bluetooth mobile"))
        assertEquals("alarm_clock | mobile wifi", place("bluetooth", "alarm_clock mobile wifi"))
        assertEquals("|", place("wifi", ""))
    }

    @Test
    fun `an icon that the user hides or moves to the left keeps its place for the text`() {
        // Both are in the group at the top right, which does not show them.
        assertEquals("location | bluetooth mobile", place("alarm_clock", "location bluetooth mobile"))
    }

    @Test
    fun `merged icons count for the one that is shown`() {
        // Alarm, location, silent and do not disturb share one place, which is that of the one that is shown.
        assertEquals("| alarm_clock bluetooth mobile", place("alarm_clock", "alarm_clock bluetooth mobile"))
        assertEquals("| bluetooth zen mobile", place("alarm_clock", "bluetooth zen mobile"))
        assertEquals("bluetooth | zen mobile", place("zen", "bluetooth zen mobile"))
        assertEquals("alarm_clock bluetooth | mobile", place("zen", "alarm_clock bluetooth mobile"))
    }

    @Test
    fun `with Wi-Fi and signal inside the battery icon the text is next to that`() {
        assertEquals("network_speed bluetooth |", place("wifi", "network_speed bluetooth"))
        assertEquals("network_speed bluetooth |", place("mobile", "network_speed bluetooth"))
    }

    @Test
    fun `the chosen order of the icons counts`() {
        val order = StatusBarConfig(iconCustomOrderEnabled = true, iconCustomOrder = listOf("wifi", "mobile", "bluetooth", "zen"))
        assertEquals("| wifi mobile bluetooth", place("wifi", "wifi mobile bluetooth", order))
        assertEquals("| mobile bluetooth", place("wifi", "mobile bluetooth", order))
        assertEquals("wifi mobile bluetooth |", place("zen", "wifi mobile bluetooth", order))
        // What the order does not name comes after it.
        assertEquals("wifi zen | volume", place("volume", "wifi zen volume", order))

        val swapped = StatusBarConfig(wifiSwapMobile = true)
        assertEquals("bluetooth | wifi mobile", place("wifi", "bluetooth wifi mobile", swapped))
        assertEquals("bluetooth | mobile", place("wifi", "bluetooth mobile", swapped))
    }

    @Test
    fun `an icon in the second row leaves the text in the first`() {
        // What the system shows in the first row does not have the icons of the second.
        val config = StatusBarConfig(dualRowEnabled = true)
        assertEquals("wifi | mobile", place("mobile", "wifi mobile", config))
        assertEquals("| wifi mobile", place("bluetooth", "wifi mobile", config))
        assertEquals("wifi mobile |", place("airplane", "wifi mobile", config))
    }

    @Test
    fun `an unknown icon is no icon`() {
        assertEquals("mobile wifi |", place("something", "mobile wifi"))
        assertEquals(2, SystemIconExtras.placeAmong(listOf(null, null), listOf("wifi")))
    }
}
