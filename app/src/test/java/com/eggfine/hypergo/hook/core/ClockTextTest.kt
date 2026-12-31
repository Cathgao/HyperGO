package com.eggfine.hypergo.hook.core

import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockTextTest {
    private val now: Date = Calendar.getInstance().apply { clear(); set(2026, Calendar.MARCH, 5, 9, 5, 30) }.time

    @Test fun `every pattern knows the calendar fields and tells an invalid one`() {
        assertEquals("3/5 巳时", SegmentTokens.dateText("M/d {shichen}", now, Locale.US))
        assertEquals("09:05 巳时", SegmentTokens.patternText("HH:mm {shichen}", now, Locale.US))
        assertEquals(" 09:05", SegmentTokens.patternText(" HH:mm", now, Locale.US))
        assertNull(SegmentTokens.patternText("HH:mm bad", now, Locale.US))
        assertNull(SegmentTokens.dateText("M/d {nothing}", now, Locale.US))
    }
}
