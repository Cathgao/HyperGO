package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.Locale

class BatteryTokensTest {
    private val noon = Date(1_767_182_400_000L)
    private val unknown = battery(null)

    /** As [BatteryValues.read] makes it of what the system answers. */
    private fun battery(answer: Int?) = BatteryValues(
        level = 67, temperatureC = 31.5f, voltageV = 4f,
        currentMa = BatteryCurrent.reported(answer)?.let { BatteryCurrent(it, isMicro = true).milliamps(0) }, charging = false
    )

    private fun render(text: String, battery: BatteryValues?) = SegmentTokens.render(text, noon, Locale.ROOT, battery, null)
    private fun shown(code: String, battery: BatteryValues?) = SegmentCodec.encode(SegmentTokens.shown(SegmentCodec.decode(code).text, battery, null))

    /** What a custom text reads in the end, segment by segment as the status bar puts it together. */
    private fun read(code: String, battery: BatteryValues?): String = SegmentTokens.shown(SegmentCodec.decode(code).text, battery, null).let { text ->
        text.segments.mapIndexed { index, segment ->
            render(segment.text, battery) + if (segment.lineBreak && index < text.segments.lastIndex) "\n" else ""
        }.joinToString("")
    }

    @Test
    fun `only a current that is not reported is missing`() {
        assertNull(unknown.watts)
        assertEquals(unknown, battery(Int.MIN_VALUE))
        val text = "{current}mA {power}W"
        assertEquals("", render(text, unknown))
        assertEquals("0mA 0.0W", render(text, battery(0)))
        assertEquals("1000mA 4.0W", render(text, battery(1_000_000)))
        assertEquals("1000mA 4.0W", render(text, battery(-1_000_000)))
    }

    @Test
    fun `the layouts to start from leave the power out while it is unknown`() {
        val withPower = DualRowPreset.entries.associateWith { preset -> preset.layout.texts.values.filter { "{power}" in it } }.filterValues { it.isNotEmpty() }
        assertEquals(setOf(DualRowPreset.TIME_AND_NOTIFICATIONS, DualRowPreset.DATE_BELOW), withPower.keys)
        for (code in withPower.values.flatten()) {
            val readings = listOf(1_000_000, Int.MIN_VALUE, 0, null, -500_000).map { read(code, battery(it)) }
            assertEquals(listOf("31.5℃ 4.0W", "31.5℃", "31.5℃ 0.0W", "31.5℃", "31.5℃ 2.0W"), readings)
        }
    }

    @Test
    fun `a missing value takes its unit and what surrounds it along`() {
        for (code in listOf(
            "{temp}℃ {power}W", "{power}W {temp}℃", "{temp}℃{power}W", "{temp}℃ · {power} W", "{current}mA/{power}W {temp}℃", "{temp}℃ ({current} mA, {power} W)",
            "{temp}℃ | {power}w", "{temp}℃ {power}瓦", "{temp}℃，{power} 瓦特，{current}毫安", "{temp}℃ {power} watts", "{temp}℃ -{current}mA", "{power}，{temp}℃", "{temp}℃【{power}W】", "{temp}℃; {power}W；{current}mA"
        )) assertEquals(code, "31.5℃", render(code, unknown))
        assertEquals("67% 31.5℃", render("{battery}% {power}W {temp}℃", unknown))
        assertEquals("(31.5℃)", render("({temp}℃, {power}W)", unknown))
        assertEquals("（31.5℃）", render("（{current}mA {temp}℃）", unknown))
    }

    @Test
    fun `other text stays`() {
        assertEquals("功率 31.5℃", render("功率：{power}W {temp}℃", unknown))
        assertEquals("功率，温度 31.5℃", render("功率 {power}W，温度 {temp}℃", unknown))
        assertEquals("充电中", render("{power}W充电中", unknown))
        assertEquals("only a unit, not the beginning of a word", "31.5℃ Wi-Fi", render("{temp}℃ {power} Wi-Fi", unknown))
        assertEquals("only its own unit", "V 31.5℃", render("{power} V {temp}℃", unknown))
        assertEquals("W mA 4.00V", render("W mA {volt}V", unknown))
    }

    @Test
    fun `nothing of the battery leaves no units behind`() {
        assertEquals("", render("{battery}% {temp}℃ {volt}V {current}mA {power}W", null))
        assertEquals("", render("{temp}°C {temp}° {temp} 度 {battery} ％ {volt} 伏", null))
        assertTrue(SegmentTokens.shown(SegmentCodec.decode("{battery}%\n{temp}℃").text, null, null).segments.isEmpty())
    }

    @Test
    fun `texts without weather leave the power out as well`() {
        fun render(text: String, battery: BatteryValues?) = SegmentTokens.render(text, noon, Locale.ROOT, battery)
        assertEquals("31.5℃ {weather}", render("{temp}℃ {power}W {weather}", unknown))
        assertEquals("31.5℃ 0.0W {weather}", render("{temp}℃ {power}W {weather}", battery(0)))
    }

    @Test
    fun `segments with nothing but missing values go`() {
        val code = "{HH:mm} | size=15\n{power}W | bg=#FF000000\n{temp}℃"
        assertEquals("{HH:mm} | size=15\n{temp}℃", shown(code, unknown))
        val text = SegmentCodec.decode(code).text
        assertSame("a real zero is a value", text, SegmentTokens.shown(text, battery(0), null))
        assertEquals("words are not about the value only", "功率 {power}W", shown("功率 {power}W\n⚡{power}W\n({current}mA)", unknown))
        assertEquals("a line goes with its segments", "{HH:mm} | br", shown("{HH:mm} | br\n{power}W\n{current}mA", unknown))
        assertEquals("with the weather", "", shown("{weather} {power}W", unknown))
    }

    @Test
    fun `a unit with a segment of its own goes too`() {
        assertEquals("31.5℃ ", read("{temp}℃ \n{power} | size=9\nW | size=6", unknown))
        assertEquals("31.5℃ 4.0W", read("{temp}℃ \n{power} | size=9\nW | size=6", battery(1_000_000)))
        assertEquals("31.5℃", read("{power}\nW{temp}℃", unknown))
        assertEquals("the line stays", "{HH:mm} | br\n{temp}℃", shown("{HH:mm}\n{power}\nW | br\n{temp}℃", unknown))
        assertEquals("not in the next line", "W", shown("{power} | br\nW", unknown))
        assertEquals("not after another text", "功率{power}!\nW", shown("功率{power}!\nW", unknown))
    }

    @Test
    fun `a text that lost its values is still refreshed like one with values`() {
        fun pace(code: String) = SegmentCodec.decode(code).text.let { SegmentTokens.paceOf(it, SegmentTokens.shown(it, unknown, null)) }
        assertEquals("or the power would not come back before the next minute", SegmentTokens.Pace.SENSOR, pace("{power}W"))
        assertEquals(SegmentTokens.Pace.SENSOR, pace("{HH:mm}\n{power}W"))
        assertEquals(SegmentTokens.Pace.SECOND, pace("{HH:mm:ss}\n{power}W"))
        assertEquals("only what is shown has seconds", SegmentTokens.Pace.MINUTE, pace("{HH:mm}"))
    }
}
