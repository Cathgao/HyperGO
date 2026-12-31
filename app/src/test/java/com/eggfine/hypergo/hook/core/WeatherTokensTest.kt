package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.Locale

class WeatherTokensTest {
    private val sunny = WeatherValues("晴", temperature = 23, high = 27, low = -8)
    private val noon = Date(1_767_182_400_000L)

    private fun render(text: String, weather: WeatherValues?) = SegmentTokens.render(text, noon, Locale.ROOT, null, weather)
    private fun shown(code: String, weather: WeatherValues?) = SegmentCodec.encode(SegmentTokens.shown(SegmentCodec.decode(code).text, weather))
    private fun read(vararg columns: Pair<String, String?>) = WeatherValues.of { columns.toMap()[it] }

    @Test
    fun `tokens show the weather`() {
        assertEquals("晴 23° (-8°/27°)", render("{weather} {weather_temp} ({weather_low}/{weather_high})", sunny))
        val code = "{HH:mm}\n{weather} {weather_temp} | size=9 color=#FF8800"
        val result = SegmentCodec.decode(code)
        assertTrue(result.errors.isEmpty())
        assertEquals("a code can be shared", code, SegmentCodec.encode(result.text))
        assertEquals(listOf("weather_wind"), SegmentTokens.invalidTokens("{weather_wind}"))
    }

    @Test
    fun `the weather needs neither the battery nor a faster clock`() {
        val text = SegmentCodec.decode("{HH:mm} {weather}").text
        assertTrue(SegmentTokens.needsWeather(text))
        assertFalse(SegmentTokens.needsBattery(text))
        assertEquals(SegmentTokens.Pace.MINUTE, SegmentTokens.paceOf(text))
        assertFalse(SegmentTokens.needsWeather(SegmentCodec.decode("{HH:mm} weather {temp}").text))
    }

    @Test
    fun `a value that is missing takes what surrounds it along`() {
        val year = render("{yyyy}", null)
        for (code in listOf(
            "{yyyy} · {weather}", "{weather} | {yyyy}", "{yyyy} {weather} {weather_temp}", "{weather_low}/{weather_high}, {yyyy}",
            "{yyyy} ({weather_low}–{weather_high})", "{yyyy}{weather}", "{weather}{yyyy}", "{yyyy}（{weather}，{weather_temp}）"
        )) assertEquals(code, year, render(code, null))
        assertEquals("a · b", render("a · {weather} · b", null))
        assertEquals("a b", render("a{weather} b", null))
        assertEquals("a b", render("a {weather}b", null))
        assertEquals("only what is missing", "晴 23°", render("{weather} {weather_temp} {weather_low}/{weather_high}", sunny.copy(high = null, low = null)))
        assertEquals("nothing else is touched", " - $year / ", render(" - {yyyy} / ", null))
    }

    @Test
    fun `segments about the weather go while it is unknown`() {
        val clock = "{HH:mm} | size=15"
        assertEquals("$clock\n{EEE}", shown("$clock\n天气 {weather} | bg=#FF000000\n{EEE}", null))
        val mixed = SegmentCodec.decode("{EEE} {weather}\n{weather}!").text
        assertSame(mixed, SegmentTokens.shown(mixed, sunny))
        assertEquals("{EEE} {weather}", shown("{EEE} {weather}\n{weather}!", null))
        assertEquals("a text of its own stays", "weather", shown("weather\n{weather}", null))
        assertTrue(SegmentTokens.shown(SegmentCodec.decode("{weather}\n{weather_temp}").text, null).segments.isEmpty())
        assertEquals("{weather_temp}", shown("{weather}\n{weather_temp}", sunny.copy(condition = null)))
    }

    @Test
    fun `lines stay as they were`() {
        // The segment that ended the line is gone, not the line.
        assertEquals("{HH:mm} | br\n{EEE}", shown("{HH:mm}\n{weather} | br\n{EEE}", null))
        // A line of its own leaves no empty one behind, wherever it was.
        assertEquals("{HH:mm} | br\n{EEE}", shown("{HH:mm} | br\n{weather} | br\n{EEE}", null))
        assertEquals("{HH:mm}", shown("{weather} | br\n{HH:mm}", null))
        val below = SegmentTokens.shown(SegmentCodec.decode("{HH:mm} | br\n{weather}\n{weather_temp}").text, null)
        assertEquals(1, below.lineCount)
        assertEquals(1, below.segments.size)
    }

    @Test
    fun `columns of the weather app`() {
        assertEquals(
            WeatherValues("多云", 25, 31, 22),
            read("description" to " 多云 ", "temperature" to "25℃", "tmphighs" to "31", "tmplows" to "22", "temperature_unit" to "1")
        )
        assertEquals("the unit of the app", 77, read("temperature" to "77℉")?.temperature)
        assertEquals(-3, read("temperature" to "-3℃")?.temperature)
        assertEquals(WeatherValues(null, 0, null, null), read("temperature" to "0℃", "description" to "", "tmphighs" to "3", "tmplows" to null))
        assertEquals("not a range", WeatherValues(null, 5, null, null), read("temperature" to "5℃", "tmphighs" to "-1000", "tmplows" to "2"))
        assertNull("no temperature, no weather", read("description" to "晴", "temperature" to "", "tmphighs" to "0", "tmplows" to "0"))
        assertNull(read())
    }
}
