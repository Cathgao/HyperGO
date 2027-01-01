package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.font.FontWorkshop
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.TextSegment
import com.eggfine.hypergo.ui.designsystem.SliderNumbers
import com.eggfine.hypergo.ui.designsystem.zeroOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

class SliderNumbersTest {
    private val offset = SliderNumbers(-8f..8f, 0.5f, unit = "dp")
    private val size = SliderNumbers(1f..24f, 0.5f, default = 0f, unit = "sp")
    private val opacity = SliderNumbers(0.3f..1f, 0.05f, scale = 100f, default = 1f, unit = "%")
    private val padding = SliderNumbers(0f..24f, 1f, default = -1f, unit = "dp")
    private val weight = SliderNumbers(100f..900f, 10f, default = 0f)

    /** Each use of HyperGoSliderItem with its arguments. */
    private val calls = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
        val text = file.readText()
        Regex("""(?<!fun )HyperGoSliderItem\(""").findAll(text).map { found ->
            var depth = 1
            val end = (found.range.last + 1 until text.length).first { i ->
                when (text[i]) { '(' -> depth++; ')' -> depth-- }
                depth == 0
            }
            "${file.name}: ${text.substring(found.range.first, end)}"
        }
    }.toList()

    @Test
    fun `half steps stay on wide ranges`() {
        assertEquals("9.5", size.text(9.5f))
        assertEquals("-7.5", offset.text(-7.5f))
        assertEquals("-0.5", offset.text(-0.5f))
        assertEquals("0", offset.text(-0f))
        assertEquals("9", size.text(9f))
        assertEquals("6.5 ~ 14", SliderNumbers(6.5f..14f, 0.5f).rangeText())
    }

    @Test
    fun `a share is typed as the percentage that is shown`() {
        assertEquals("85", opacity.text(0.85f))
        assertEquals("30 ~ 100", opacity.rangeText())
        for (typed in listOf("85", "85%", " 85 % ", "85.0", "85％", "85٪")) assertEquals(typed, 0.85f, opacity.enter(typed)!!, 0f)
        assertEquals("102", SliderNumbers(0.7f..1.2f, 0.02f, 100f).text(1.02f))
    }

    @Test
    fun `other ways to write a number`() {
        for (typed in listOf("9.5", "9,5", "  9,5 ", "9.5sp", "9,5 SP", "٩٫٥", "٩،٥", "９．５", "+9.5", "\u200E9.5")) assertEquals(typed, 9.5f, size.enter(typed)!!, 0f)
        for (typed in listOf("-7.5", "-7,5 dp", "−7.5", "\u200F-7.5")) assertEquals(typed, -7.5f, offset.enter(typed)!!, 0f)
        assertEquals(-0.5f, offset.enter("-,5")!!, 0f)
        assertEquals(9f, size.enter("9.")!!, 0f)
        val time = SliderNumbers(200f..1000f, 1f, default = 0f, unit = "ms")
        for (typed in listOf("1000", "1,000", "1,000 ms", "١٬٠٠٠")) assertEquals(typed, 1000f, time.enter(typed)!!, 0f)
        assertEquals(500f, time.enter("500,0")!!, 0f)
        assertEquals("a decimal comma where there are decimals", 9.5f, size.enter("9,500")!!, 0f)
    }

    @Test
    fun `what is no number is refused`() {
        for (typed in listOf("", " ", "-", ".", "abc", "1.2.3", "1,000.5", "5f", "0x10", "1e3", "NaN", "Infinity", "--5", "85%", "9 5")) {
            assertNull(typed, size.enter(typed))
            assertFalse(typed, size.changes(typed))
        }
    }

    @Test
    fun `a number outside the range or between two steps is moved and announced`() {
        for ((typed, stored) in listOf("120" to 1f, "10" to 0.3f, "0.85" to 0.3f, "83" to 0.85f, "-85" to 0.3f, "9".repeat(60) to 1f)) {
            assertEquals(typed, stored, opacity.enter(typed)!!, 0f)
            assertTrue(typed, opacity.changes(typed))
        }
        for (typed in listOf("30", "85", "100", "85,0%")) assertFalse(typed, opacity.changes(typed))
        assertEquals(9.5f, size.enter("9.4")!!, 0f)
        assertEquals(460f, weight.enter("456")!!, 0f)
    }

    @Test
    fun `a thumb let go beside a step ends on it`() {
        val margin = SliderNumbers(-24f..24f, 0.5f, default = 0f, unit = "dp")
        for (at in listOf(-0.2f, 0.01f, 0.24f)) {
            assertEquals(0f, margin.snap(at), 0f)
            assertTrue(margin.isDefault(margin.snap(at)))
        }
        assertEquals(-0.5f, margin.snap(-0.3f), 0f)
        assertEquals(24f, margin.snap(25f), 0f)
    }

    @Test
    fun `the default is no place on the slider`() {
        for ((numbers, stored) in listOf(size to 0f, padding to -1f, weight to 0f)) {
            assertTrue(numbers.isUnset(stored))
            assertEquals("", numbers.text(stored))
            assertEquals(stored, numbers.place(stored), 0f)
            assertEquals(stored, numbers.snap(stored), 0f)
            assertEquals(stored, numbers.confirm(stored, "")!!, 0f)
        }
        assertEquals("0 ~ 24", padding.rangeText())
        assertFalse(padding.isUnset(0f))
        assertEquals("0", padding.text(0f))
        assertNull("an emptied box is no default", padding.confirm(5f, ""))
        // Who knows the old number may still type it.
        assertEquals(-1f, padding.enter("-1")!!, 0f)
        assertTrue(padding.changes("-1"))
        assertEquals(0f, padding.enter("-3")!!, 0f)
        // A default inside the range is an ordinary number.
        assertFalse(opacity.isUnset(0.1f))
        assertFalse(SliderNumbers(33.6f..66.7f, 1f, default = 33f).isUnset(33f))
        assertEquals("30", opacity.text(0.1f))
    }

    @Test
    fun `a value is written with its unit and no empty decimals`() {
        assertEquals("100%", opacity.withUnit(1f))
        assertEquals("0 dp", offset.withUnit(0f))
        assertEquals("-7.5 dp", offset.withUnit(-7.5f))
        assertEquals("13 sp", size.withUnit(13f))
        assertEquals("400", weight.withUnit(400f))
        assertEquals("1x", SliderNumbers(0.6f..1.6f, 0.05f, unit = "x").withUnit(1f))
        assertEquals("1.05x", SliderNumbers(0.6f..1.6f, 0.05f, unit = "x").withUnit(1.05f))
    }

    @Test
    fun `only the default counts as untouched`() {
        assertTrue(opacity.isDefault(1f) && !opacity.isDefault(0.95f))
        assertTrue(padding.isDefault(-1f) && !padding.isDefault(0f))
        assertTrue(SliderNumbers(-8f..8f, 0.5f, default = 0f).isDefault(-0f))
        assertFalse("without a default nothing is one", offset.isDefault(0f))
    }

    /** It says 100% (default) or System default itself, the same way on every page. */
    @Test
    fun `no slider writes its default in its own words`() {
        assertTrue(calls.any { "valueLabel" in it } && calls.any { "valueLabel" !in it })
        val own = calls.filter { Regex("""R\.string\.\w*default|%\.\d+f""").containsMatchIn(it) }
        assertEquals(emptyList<String>(), own)
    }

    @Test
    fun `a slider that goes both ways is filled from its zero`() {
        assertEquals(0.5f, zeroOf(-8f..8f)!!, 0f)
        assertEquals(0.3f, zeroOf(-6f..14f)!!, 0.0001f)
        for (range in listOf(0f..24f, 60f..120f, -8f..0f)) assertNull(zeroOf(range))
    }

    @Test
    fun `an untouched number is kept even between two steps`() {
        for ((numbers, stored) in listOf(size to 9.3f, offset to -7.4f, opacity to 0.83f, weight to 455f)) {
            assertEquals(stored, numbers.confirm(numbers.place(stored), numbers.text(stored))!!, 0f)
        }
        assertEquals(10f, size.confirm(9.3f, "10")!!, 0f)
    }

    /** Every slider with its range in plain numbers: what the box shows is what OK reads, and nothing else is stored. */
    @Test
    fun `every slider gives back what it shows`() {
        val range = Regex("""valueRange = (-?[\d.]+)f\.\.(-?[\d.]+)f""")
        fun String.number(name: String) = Regex("""\b$name = (-?[\d.]+)f""").find(this)?.let { it.groupValues[1].toFloat() }
        val plain = calls.filter { range.containsMatchIn(it) }
        assertTrue("${plain.size} of ${calls.size}", plain.size >= 55)
        for (call in plain) {
            val (start, end) = range.find(call)!!.destructured.let { (a, b) -> a.toFloat() to b.toFloat() }
            val step = call.number("step") ?: 1f
            val default = call.number("defaultValue")
            check(call, start..end, step, call.number("displayScale") ?: 1f, default)
        }
        fun ClosedFloatingPointRange<Float>.per(unit: Float) = (start / unit)..(endInclusive / unit)
        // The ranges that have a name.
        for ((range, unit) in listOf(LightShape.BEND to 0.01f, LightShape.SLOPE to 1 / 45f, LightShape.HEIGHT to 0.01f, LightShape.GAP to 0.0057f,
            LightShape.FOLDS to 0.0237f, LightShape.FOLD_DEPTH to 0.01f, LightShape.SPEED to 0.01f, FontWorkshop.SCALE_RANGE to 0.01f,
            FontWorkshop.OFFSET_RANGE to 0.01f, MyDeviceConfig.TITLE_SCALE_RANGE to 0.01f, MyDeviceConfig.SPEED_RANGE to 0.01f)) check("$range by $unit", range.per(unit), 1f)
        for (range in listOf(OneHandedConfig.SCALE, OneHandedConfig.MARGIN, CcLayout.CORNERS)) check("$range", range.first.toFloat()..range.last.toFloat(), 1f)
        for (range in listOf(TextSegment.SIZE_RANGE, TextSegment.CORNER_RANGE, TextSegment.PADDING_RANGE, TextSegment.OFFSET_RANGE)) check("$range", range, 0.5f)
        check("line spacing", SegmentText.LINE_SPACING_RANGE, 0.05f)
        check("letter spacing", TextSegment.SPACING_RANGE, 0.02f)
    }

    private fun check(name: String, range: ClosedFloatingPointRange<Float>, step: Float, scale: Float = 1f, default: Float? = null) {
        val numbers = SliderNumbers(range, step, scale, default)
        assertEquals(name, default != null && default < range.start, default != null && numbers.isUnset(default))
        for (i in 0..((range.endInclusive - range.start) / step).roundToInt()) {
            val value = numbers.snap(range.start + i * step)
            val shown = numbers.text(value)
            assertEquals(name, value, numbers.enter(shown)!!, 0f)
            assertFalse(name, numbers.changes(shown))
            val between = (range.start + (i + 0.3f) * step).coerceAtMost(range.endInclusive)
            assertEquals(name, between, numbers.confirm(between, numbers.text(between))!!, 0f)
        }
    }

    /** Without a step the box would offer other decimals than the row shows. */
    @Test
    fun `every slider names its step`() {
        assertTrue(calls.size > 60)
        assertEquals(emptyList<String>(), calls.filterNot { "isInteger = true" in it || "step = " in it })
    }
}
