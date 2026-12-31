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
}
