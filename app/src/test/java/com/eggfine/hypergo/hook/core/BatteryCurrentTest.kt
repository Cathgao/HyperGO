package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.Locale

class BatteryCurrentTest {
    /** A phone that shows its battery at 4 V, every three seconds as the texts in the status bar do. */
    private class Phone(var isUnplugged: Boolean = false) {
        private val unit = CurrentUnit()
        var now = 1_000L

        fun read(raw: Int, afterMs: Long = 3_000) = BatteryCurrent(raw, unit.isMicro(raw, isUnplugged, now.also { now += afterMs }))

        fun knowsMicro() = apply { repeat(CurrentUnit.READINGS_TO_KNOW) { read(1_000_000) } }

        /** The power as the hardware info, the two rows and the other texts work it out. They have to agree. */
        fun power(raw: Int, ratio: Int = 0): String {
            val current = read(raw)
            val config = StatusBarConfig(batteryDetailShowPower = true, batteryDetailShowTemp = false, batteryDetailShowCurrent = false, batteryDetailCurrentRatio = ratio)
            val values = BatteryValues(level = 67, temperatureC = 31.5f, voltageV = 4f, currentMa = current.milliamps(ratio), charging = false)
            val texts = DualRowPreset.entries.flatMap { it.layout.texts.values }.filter { "{power}" in it }.map { code ->
                SegmentCodec.decode(code).text.segments.joinToString("") { SegmentTokens.render(it.text, Date(0), Locale.ROOT, values, null) }.substringAfter("℃ ")
            }
            assertEquals(2, texts.size)
            return (texts + SegmentTokens.render("{power}W", Date(0), Locale.ROOT, values) + BatteryText.values(config, current, 4f, 31.5f, Locale.ROOT)).distinct().single()
        }
    }

    private val falling = listOf(1_000_000, 20_001, 20_000, 19_999, 15_000, 0)
    private val rightPower = listOf("4.0W", "0.1W", "0.1W", "0.1W", "0.1W", "0.0W")

    @Test
    fun `the chosen unit holds for every reading`() {
        for (sign in listOf(1, -1)) for (isUnplugged in listOf(true, false)) for (phone in listOf(Phone(isUnplugged), Phone(isUnplugged).knowsMicro())) {
            assertEquals(rightPower, falling.map { phone.power(sign * it, ratio = 2) })
            assertEquals("4.0W", phone.power(sign * 1_000, ratio = 1))
            assertEquals("60.0W", phone.power(sign * 15_000, ratio = 1))
            assertEquals("100.0W", phone.power(sign * 25_000, ratio = 1))
        }
    }

    @Test
    fun `a small current does not change a unit that is known`() {
        for (sign in listOf(1, -1)) for (isUnplugged in listOf(true, false)) {
            val phone = Phone().knowsMicro().also { it.isUnplugged = isUnplugged }
            assertEquals(rightPower, falling.map { phone.power(sign * it) })
            assertEquals(rightPower.reversed(), falling.reversed().map { phone.power(sign * it) })
        }
    }

    @Test
    fun `a full battery at the charger does not change it in hours`() {
        val phone = Phone().knowsMicro()
        repeat(5_000) { assertEquals("0.1W", phone.power(if (it % 2 == 0) 15_000 else -15_000)) }
    }

    @Test
    fun `with nothing but small readings they count as milliamperes`() {
        val phone = Phone()
        repeat(100) { assertEquals("60.0W", phone.power(15_000)) }
        assertEquals("until the user chooses the unit", "0.1W", phone.power(15_000, ratio = 2))
        assertEquals("or the phone is used", "4.0W", phone.knowsMicro().power(1_000_000))
        assertEquals("0.1W", phone.power(15_000))
    }

    @Test
    fun `a phone with milliamperes keeps them`() {
        val phone = Phone(isUnplugged = true)
        fun use() = repeat(200) { assertFalse(phone.read(-(it * 37 % 4_000)).isMicro) }
        use()
        phone.isUnplugged = false
        for (raw in listOf(1_000, 6_000, 12_000, 20_000)) assertEquals(raw.toFloat(), phone.read(raw).milliamps(0), 0f)
        repeat(50) { phone.read(25_000) }
        assertEquals("nothing that a charger can deliver tells of microamperes", 15_000f, phone.read(15_000).milliamps(0), 0f)
        use()
    }

    @Test
    fun `strange readings now and then do not change the unit`() {
        val phone = Phone(isUnplugged = true)
        repeat(100) {
            repeat(CurrentUnit.READINGS_TO_KNOW - 1) { phone.read(Int.MAX_VALUE) }
            assertEquals("12.0W", phone.power(3_000))
        }
    }

    @Test
    fun `one value that several texts read is one reading`() {
        val phone = Phone()
        repeat(20) { phone.read(1_000_000, afterMs = 50) }
        assertFalse(phone.read(15_000).isMicro)
    }

    @Test
    fun `a wrong unit does not stay`() {
        val phone = Phone().knowsMicro()
        phone.isUnplugged = true
        repeat(CurrentUnit.READINGS_TO_DOUBT - 1) { assertTrue(phone.read(-3_000).isMicro) }
        assertEquals("12.0W", phone.power(-3_000))
        assertEquals("12.0W", phone.power(-3_000))
    }

    @Test
    fun `a night with the screen off does not change it`() {
        val phone = Phone(isUnplugged = true).knowsMicro()
        repeat(600) { assertTrue(phone.read(-15_000, afterMs = 60_000).isMicro) }
        assertEquals("0.1W", phone.power(-15_000))
    }

    @Test
    fun `charging with the screen off is enough to know`() {
        val phone = Phone()
        repeat(CurrentUnit.READINGS_TO_KNOW) { phone.read(3_000_000, afterMs = 60_000) }
        assertEquals("0.1W", phone.power(15_000))
    }

    @Test
    fun `it also works for the text that is updated the least`() {
        val phone = Phone(isUnplugged = true)
        repeat(CurrentUnit.READINGS_TO_KNOW) { phone.read(-1_000_000, afterMs = 10_000) }
        repeat(CurrentUnit.READINGS_TO_DOUBT - 1) { assertTrue(phone.read(-3_000, afterMs = 10_000).isMicro) }
        assertFalse(phone.read(-3_000, afterMs = 10_000).isMicro)
    }

    @Test
    fun `a larger reading ends the doubt`() {
        val phone = Phone(isUnplugged = true).knowsMicro()
        repeat(20) {
            repeat(CurrentUnit.READINGS_TO_DOUBT - 1) { phone.read(-15_000) }
            assertEquals("0.1W", phone.power(-20_001))
        }
        repeat(1_000) { assertEquals("a zero tells nothing", "0.0W", phone.power(0)) }
        assertEquals("0.1W", phone.power(-15_000))
    }

    @Test
    fun `an extreme reading is no trouble`() {
        for (raw in listOf(Int.MAX_VALUE, -Int.MAX_VALUE)) assertTrue(Phone().read(raw).isMicro)
    }
}
