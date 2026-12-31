package com.eggfine.hypergo.hook.core

import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockTextTest {
    private val now: Date = Calendar.getInstance().apply { clear(); set(2026, Calendar.MARCH, 5, 9, 5, 30) }.time
    private val on = StatusBarConfig(clockEnabled = true)

    private fun StatusBarConfig.at(is24Hour: Boolean) = statusBarTime(is24Hour, now, Locale.US)

    @Test fun `with 24 hours there always is a leading zero`() {
        for (zero in listOf(false, true)) for (period in listOf(false, true)) {
            val sb = on.copy(clockLeadingZero = zero, clockShowAmPm = period)
            assertEquals("09:05", sb.at(true))
            assertEquals("09:05:30", sb.copy(clockShowSeconds = true).at(true))
        }
        assertEquals("09:05", StatusBarConfig().at(true))
    }

    @Test fun `with 12 hours the zero is a choice`() {
        assertEquals("9:05", on.at(false))
        assertEquals("9:05:30", on.copy(clockShowSeconds = true).at(false))
        assertEquals("09:05", on.copy(clockLeadingZero = true).at(false))
        assertEquals("09:05:30 AM", on.copy(clockLeadingZero = true, clockShowSeconds = true, clockShowAmPm = true).at(false))
    }

    @Test fun `the second row and the shade agree with the status bar`() {
        val sb = on.copy(clockShowSeconds = true)
        assertEquals("{HH:mm:ss}", clockText(sb, true).segments.single().text)
        assertEquals("HH:mm:ss", sb.shadeTimePattern(true))
        assertEquals("HH:mm:ss", sb.statusBarTimePattern(true))
    }

    @Test fun `a pattern of its own is taken as it is, and an invalid one leaves the text of the system`() {
        val own = on.copy(clockGeekMode = true, clockPatternStatusBar = "H:mm\\nEEE")
        assertEquals("9:05\nThu", own.at(true))
        assertEquals("09:05", own.copy(clockPatternStatusBar = "bad").at(true))
        assertEquals("09:05", own.copy(clockPatternStatusBar = "").at(true))
    }

    @Test fun `every pattern knows the calendar fields and tells an invalid one`() {
        assertEquals("3/5 巳时", SegmentTokens.dateText("M/d {shichen}", now, Locale.US))
        assertEquals("09:05 巳时", SegmentTokens.patternText("HH:mm {shichen}", now, Locale.US))
        assertEquals(" 09:05", SegmentTokens.patternText(" HH:mm", now, Locale.US))
        assertNull(SegmentTokens.patternText("HH:mm bad", now, Locale.US))
        assertNull(SegmentTokens.dateText("M/d {nothing}", now, Locale.US))
    }

    private fun SegmentText.shown() = SegmentTokens.render(segments.single().text, now, Locale.US, null)

    @Test fun `away from the top left a pattern with calendar fields shows no braces`() {
        val sb = on.copy(clockGeekMode = true, clockPatternStatusBar = "HH:mm {shichen}")
        assertEquals("09:05 巳时", sb.at(true))
        assertEquals("09:05 巳时", clockText(sb, true).shown())
        assertEquals("巳时 09:05", clockText(sb.copy(clockPatternStatusBar = "{shichen} HH:mm"), true).shown())
        assertEquals("{HH:mm:ss}", SegmentTokens.inBraces("HH:mm:ss"))
    }

    @Test fun `the style of the clock starts with the pattern and stores no nested braces`() {
        val sb = on.copy(clockGeekMode = true, clockPatternStatusBar = "HH:mm {shichen}")
        assertEquals("{HH:mm }{shichen}", sb.withClockStyle(true, true).clockSegments)
        assertEquals("{HH:mm}", sb.copy(clockPatternStatusBar = "HH:mm {weather}").withClockStyle(true, true).clockSegments)
        assertEquals("{H:mm}", sb.copy(clockPatternStatusBar = "H:mm").withClockStyle(true, true).clockSegments)
    }

    @Test fun `nested braces that are stored already are taken apart, others stay a text`() {
        assertEquals("09:05 巳时", SegmentCodec.decode("{HH:mm {shichen}}").text.shown())
        for (text in listOf("{ {shichen} }", "{时辰 {shichen}}", "{HH:mm} {shichen}", "[{HH:mm}]", "{{battery}}")) {
            assertEquals(text, SegmentTokens.withoutNesting(text))
        }
    }

    @Test fun `patterns from before show what they always did`() {
        assertEquals(" ", SegmentTokens.patternText("' '", now, Locale.US))
        assertEquals(" ", on.copy(clockGeekMode = true, clockPatternStatusBar = "' '").at(true))
        assertEquals("  3/5 ", SegmentTokens.patternText("  M/d ", now, Locale.US))
        assertNull(SegmentTokens.patternText("  ", now, Locale.US))
        assertNull(SegmentTokens.dateText("' '", now, Locale.US))
    }

    @Test fun `only seconds need an update every second`() {
        assertEquals(false, SegmentTokens.dateHasSeconds("HH:mm {shichen}"))
        assertEquals(true, SegmentTokens.dateHasSeconds("HH:mm:ss {shichen}"))
    }
}
