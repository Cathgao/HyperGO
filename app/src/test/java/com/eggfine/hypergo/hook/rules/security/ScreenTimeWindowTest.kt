package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.rules.security.ScreenTimeWindow.Companion.HOUR
import org.junit.Assert.*
import org.junit.Test

class ScreenTimeWindowTest {
    @Test fun fullDayAndInclusiveHourSelectionAreClippedToNow() {
        val now = 100 * HOUR
        assertEquals(ScreenTimeWindow(now - 24 * HOUR, now), ScreenTimeWindow.forChart(0, Long.MAX_VALUE, now))
        assertEquals(ScreenTimeWindow(now - 4 * HOUR, now - 3 * HOUR),
            ScreenTimeWindow.forChart(now - 4 * HOUR, now - 4 * HOUR, now))
        assertNull(ScreenTimeWindow.forChart(now, now, now))
        assertNull(ScreenTimeWindow.forChart(43, 41, now))
    }

    @Test fun clipsOverlapsAtBothEndsAndIgnoresDuplicates() {
        val counter = ScreenTimeCounter(ScreenTimeWindow(100, 500))
        counter.record(5, true)
        counter.record(8, false)
        counter.record(70, true)
        counter.record(120, true)
        counter.record(150, false)
        counter.record(155, false)
        counter.record(400, true)
        counter.record(580, false)
        assertEquals(150L, counter.durationMillis())
    }

    @Test fun absentHistoryIsDifferentFromARecordedOffScreen() {
        val counter = ScreenTimeCounter(ScreenTimeWindow(100, 500))
        assertNull(counter.durationMillis())
        counter.record(5, false)
        assertEquals(0L, counter.durationMillis())
    }
}
