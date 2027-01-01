package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** The status bar and its preview each had their own copy of these. Both are kept here to show that one will do. */
class BatteryTextTest {
    private val readings = (-70_000..70_000) + List(100_000) { Random(it).nextInt() } + listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, Int.MAX_VALUE)

    private fun milliampsOfHook(rawNow: Int, ratio: Int) = when (ratio) {
        1 -> rawNow.toFloat()
        2 -> rawNow / 1000.0f
        else -> if (abs(rawNow) > 20_000) rawNow / 1000.0f else rawNow.toFloat()
    }

    private fun milliampsOfToken(raw: Int) = if (abs(raw) > 20_000) raw / 1000f else raw.toFloat()

    @Test
    fun `the current is what it was for every reading and every setting`() {
        for (raw in readings) {
            for (ratio in -1..3) assertEquals(milliampsOfHook(raw, ratio), BatteryText.milliamps(raw, ratio), 0f)
            assertEquals(milliampsOfToken(raw), BatteryText.milliamps(raw), 0f)
        }
        assertEquals(3456f, BatteryText.milliamps(3_456_000), 0f)
        assertEquals(-320f, BatteryText.milliamps(-320), 0f)
    }

    @Test
    fun `voltage and power are what they were`() {
        for (raw in readings) {
            val before = if (raw > 100) raw / 1000.0f else raw.toFloat()
            assertEquals(before, BatteryText.volts(raw), 0f)
            assertEquals(abs(raw / 7f) * 4.321f / 1000.0f, BatteryText.watts(raw / 7f, 4.321f), 0f)
        }
        assertEquals(14.9334f, BatteryText.watts(-3456f, BatteryText.volts(4321)), 0.0001f)
    }

    private fun textOfHook(values: List<String>, sb: StatusBarConfig): String {
        val parts = values.toMutableList()
        if (sb.batteryDetailReverse) parts.reverse()
        return if (sb.batteryDetailDualRow && parts.size >= 2) {
            val splitIdx = (parts.size + 1) / 2
            parts.take(splitIdx).joinToString(" ") + "\n" + parts.drop(splitIdx).joinToString(" ")
        } else {
            parts.joinToString(" ")
        }
    }

    private fun linesOfPreview(values: List<String>, config: StatusBarConfig): List<String> {
        val parts = if (config.batteryDetailReverse) values.reversed() else values
        return if (config.batteryDetailDualRow && parts.size >= 2) {
            val split = (parts.size + 1) / 2
            listOf(parts.take(split).joinToString(" "), parts.drop(split).joinToString(" "))
        } else {
            listOf(parts.joinToString(" "))
        }
    }

    @Test
    fun `the values are in the same lines`() {
        val all = listOf("3456mA", "14.9W", "38.7℃")
        for (mask in 1..7) for (twoLines in listOf(false, true)) for (reverse in listOf(false, true)) {
            val parts = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
            val config = StatusBarConfig(batteryDetailDualRow = twoLines, batteryDetailReverse = reverse)
            val lines = BatteryText.lines(parts, config)
            assertEquals(textOfHook(parts, config), lines.joinToString("\n"))
            assertEquals(linesOfPreview(parts, config), lines)
        }
        assertEquals(listOf("38.7℃ 14.9W", "3456mA"), BatteryText.lines(all, StatusBarConfig(batteryDetailReverse = true)))
    }

    private fun weightBefore(config: StatusBarConfig): Int? {
        val explicitWeight = when {
            config.fontWeightBattery >= 100 -> config.fontWeightBattery
            config.fontWeightNetSpeed >= 100 -> config.fontWeightNetSpeed
            config.fontWeightClock >= 100 -> config.fontWeightClock
            else -> 0
        }
        return if (config.fontEnabled && (explicitWeight >= 100 || config.fontMode != 0)) {
            if (explicitWeight >= 100) explicitWeight else if (config.batteryDetailBold) 700 else 630
        } else {
            null
        }
    }

    @Test
    fun `the weight is what it was`() {
        val weights = listOf(-1, 0, 99, 100, 450, 900, 1000)
        val switches = listOf(false, true)
        for (enabled in switches) for (bold in switches) for (mode in 0..2) for (battery in weights) for (speed in weights) for (clock in weights) {
            val config = StatusBarConfig(
                fontEnabled = enabled, batteryDetailBold = bold, fontMode = mode,
                fontWeightBattery = battery, fontWeightNetSpeed = speed, fontWeightClock = clock
            )
            assertEquals(weightBefore(config), BatteryText.weight(config))
        }
        assertNull(BatteryText.weight(StatusBarConfig(fontWeightBattery = 500)))
        assertEquals(630, BatteryText.weight(StatusBarConfig(fontEnabled = true, fontMode = 1)))
    }
}
