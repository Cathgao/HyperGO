package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.rules.systemui.statusbar.WeatherPace.Companion.QUIET_MS
import com.eggfine.hypergo.hook.rules.systemui.statusbar.WeatherPace.Companion.REFRESH_MS
import com.eggfine.hypergo.hook.rules.systemui.statusbar.WeatherPace.Companion.SETTLE_MS
import com.eggfine.hypergo.hook.rules.systemui.statusbar.WeatherPace.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherPaceTest {
    @Test
    fun `read at once, then every half hour`() {
        val pace = WeatherPace()
        assertEquals(0L, pace.untilDue(5_000L))
        pace.onRead(5_000L, Result.NEW, wasTold = false)
        assertEquals(REFRESH_MS, pace.untilDue(5_000L))
        assertEquals("the phone was asleep", 0L, pace.untilDue(5_000L + 9 * REFRESH_MS))
    }

    @Test
    fun `a change is read soon, but not every few seconds`() {
        val pace = WeatherPace()
        pace.onRead(0L, Result.NEW, wasTold = false)
        assertEquals(QUIET_MS - 10_000L, pace.afterChange(10_000L))
        assertEquals(SETTLE_MS, pace.afterChange(REFRESH_MS / 2))
        // Reads that were due anyway say nothing about the changes that are reported.
        repeat(9) { pace.onRead(0L, Result.SAME, wasTold = false) }
        assertEquals(QUIET_MS, pace.afterChange(0L))
    }

    @Test
    fun `an app that reports every read as a change is soon left alone`() {
        val pace = WeatherPace()
        var now = 0L
        var reads = 0
        while (now < 24 * 60 * 60_000L) {
            pace.onRead(now, Result.SAME, wasTold = true)
            reads++
            now += minOf(pace.afterChange(now), pace.untilDue(now))
        }
        assertTrue("$reads reads a day", reads < 60)
        pace.onRead(now, Result.NEW, wasTold = true)
        assertEquals("back to normal", QUIET_MS, pace.afterChange(now))
    }

    @Test
    fun `without an answer it waits longer every time`() {
        val pace = WeatherPace()
        val waits = (1..8).map { pace.onRead(0L, Result.FAILED, wasTold = false); pace.untilDue(0L) }
        assertEquals(waits.sorted(), waits)
        assertEquals(2 * QUIET_MS, waits.first())
        assertEquals(REFRESH_MS, waits.last())
        pace.onRead(0L, Result.NEW, wasTold = false)
        pace.onRead(0L, Result.FAILED, wasTold = false)
        assertEquals(2 * QUIET_MS, pace.untilDue(0L))
    }
}
