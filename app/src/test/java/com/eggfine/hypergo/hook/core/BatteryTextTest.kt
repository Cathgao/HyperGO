package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale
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

    /** As the first reading of all. */
    private fun first(raw: Int) = BatteryCurrent(raw, CurrentUnit().isMicro(raw, isUnplugged = true, now = 0))

    @Test
    fun `the first current is what it was for every reading and every setting`() {
        for (raw in readings) if (raw != Int.MIN_VALUE) {
            for (ratio in -1..3) assertEquals(milliampsOfHook(raw, ratio), first(raw).milliamps(ratio), 0f)
        }
        assertEquals(3456f, first(3_456_000).milliamps(0), 0f)
        assertEquals(-320f, first(-320).milliamps(0), 0f)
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

    private fun valuesOfHook(rawNow: Int, volts: Float, tempC: Float?, sb: StatusBarConfig, locale: Locale): List<String> {
        val currentMa = milliampsOfHook(rawNow, sb.batteryDetailCurrentRatio)
        val displayMa = if (sb.batteryDetailPositiveCurrent) abs(currentMa) else currentMa
        val watts = BatteryText.watts(currentMa, volts)
        val parts = mutableListOf<String>()
        if (sb.batteryDetailShowCurrent) {
            val unit = if (sb.batteryDetailHideUnit) "" else "mA"
            parts.add("${displayMa.toInt()}$unit")
        }
        if (sb.batteryDetailShowPower) {
            val unit = if (sb.batteryDetailHideUnit) "" else "W"
            parts.add("%.1f%s".format(locale, watts, unit))
        }
        if (sb.batteryDetailShowTemp && tempC != null) {
            val unit = if (sb.batteryDetailHideUnit) "" else "℃"
            val tStr = if (sb.batteryDetailDecimalTemp) "%.1f".format(locale, tempC) else "${tempC.toInt()}"
            parts.add("$tStr$unit")
        }
        return parts
    }

    /** Every choice of the settings that decide which values are shown and how each is written. */
    private val choices = (0 until 64).flatMap { bits ->
        fun on(bit: Int) = bits and (1 shl bit) != 0
        (0..2).map { ratio ->
            StatusBarConfig(
                batteryDetailShowCurrent = on(0), batteryDetailShowPower = on(1), batteryDetailShowTemp = on(2),
                batteryDetailHideUnit = on(3), batteryDetailPositiveCurrent = on(4), batteryDetailDecimalTemp = on(5),
                batteryDetailCurrentRatio = ratio
            )
        }
    }

    @Test
    fun `the values are what they were where the phone reports the current`() {
        for (config in choices) for (locale in listOf(Locale.US, Locale.GERMANY)) for (temperature in listOf(null, 38.74f, -3.2f)) {
            for (raw in listOf(0, 1, -320, 20_000, 20_001, -3_456_000, Int.MAX_VALUE, Int.MIN_VALUE + 1)) {
                val reported = BatteryCurrent.reported(raw)
                assertEquals(raw, reported)
                assertEquals(
                    valuesOfHook(raw, 4.321f, temperature, config, locale),
                    BatteryText.values(config, first(reported!!), 4.321f, temperature, locale)
                )
            }
        }
        val all = StatusBarConfig(batteryDetailShowTemp = true, batteryDetailShowCurrent = true, batteryDetailShowPower = true)
        assertEquals(listOf("3456mA", "14.9W", "38.7℃"), BatteryText.values(all, first(-3_456_000), 4.321f, 38.74f, Locale.US))
    }

    @Test
    fun `current and power are left out where the phone does not report the current`() {
        val before = StatusBarConfig(batteryDetailPositiveCurrent = false)
        assertEquals("-2147483648mA", valuesOfHook(Int.MIN_VALUE, 4.321f, null, before, Locale.US).first())
        for (answer in listOf(Int.MIN_VALUE, null)) {
            val reported = BatteryCurrent.reported(answer)
            assertNull(reported)
            for (config in choices) {
                val temperatureOnly = config.copy(batteryDetailShowCurrent = false, batteryDetailShowPower = false)
                assertEquals(
                    BatteryText.values(temperatureOnly, first(-320), 4.321f, 38.74f, Locale.US),
                    BatteryText.values(config, null, 4.321f, 38.74f, Locale.US)
                )
            }
        }
    }

    @Test
    fun `a temperature that cannot be read is left out`() {
        for (config in choices) for (temperature in listOf(null, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(
                BatteryText.values(config.copy(batteryDetailShowTemp = false), first(-320), 4.321f, 38.74f, Locale.US),
                BatteryText.values(config, first(-320), 4.321f, temperature, Locale.US)
            )
        }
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

    /** 1 unknown, 2 charging, 3 discharging, 4 not charging although it may be plugged in, 5 full. */
    @Test
    fun `only charging and full count as charging`() {
        assertEquals(listOf(2, 5), (-1..6).filter(BatteryText::isCharging))
    }
}
