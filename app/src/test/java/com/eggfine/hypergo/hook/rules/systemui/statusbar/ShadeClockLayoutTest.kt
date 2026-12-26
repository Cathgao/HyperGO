package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.shadeDatePattern
import com.eggfine.hypergo.hook.core.shadeTimePattern
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ShadeClockLayout.Box
import org.junit.Assert.*
import org.junit.Test

class ShadeClockLayoutTest {
    @Test fun portraitDateAboveTimeInBothDirections() {
        for (rtl in listOf(false, true)) for (width in listOf(320, 393, 420)) {
            val clock = Box(if (rtl) width - 26 - 158 else 26, 42, 158, 62)
            val date = Box(if (rtl) width - 28 - 92 else 28, 98, 92, 17)
            val layout = requireNotNull(ShadeClockLayout.fit(width, 34, 115, 26, 2f, clock, date, rtl))
            val start = if (rtl) clock.left + clock.width else clock.left
            val center = start + (clock.centerX - start) * layout.time.scale + layout.time.x
            assertEquals(width * .5f, center, .001f)
            assertEquals(width * .5f, date.centerX + layout.date.x, .001f)
            assertTrue(date.top + layout.date.y >= 34f)
            val top = clock.centerY + layout.time.y - clock.height * layout.time.scale / 2f
            assertEquals(top - 2f, date.top + layout.date.y + date.height, .001f)
            assertEquals(115f, top + clock.height * layout.time.scale, .001f)
        }
    }

    @Test fun occupiedEdgesAndCompactHeadersKeepTheStockLayout() {
        val clock = Box(26, 44, 190, 60)
        val date = Box(28, 99, 118, 16)
        fun fit(width: Int, inset: Int, top: Int = 32, time: Box = clock) =
            ShadeClockLayout.fit(width, top, 115, inset, 2f, time, date, false)
        assertNull(fit(360, 120))
        assertNull(fit(360, 26, top = 82))
        assertNull(fit(360, 26, time = clock.copy(width = 0)))
        assertNull(fit(360, 26, time = clock.copy(width = 500)))
        assertEquals(180f / 190, fit(360, 90)!!.time.scale, .001f)
    }

    @Test fun dualCarrierDoesNotForceLongClockBackToTheLeft() {
        // #22: 13:22:53, two carrier labels on the stock date row, 1280 px wide.
        for (rtl in listOf(false, true)) {
            val time = Box(if (rtl) 566 else 95, 175, 619, 118)
            val date = Box(if (rtl) 881 else 97, 327, 302, 36)
            val carrier = Box(if (rtl) 90 else 852, 327, 338, 36)
            val result = requireNotNull(ShadeClockLayout.fit(
                1280, 140, 412, 95, 6f, time, date, rtl, listOf(carrier)
            ))
            val pivot = if (rtl) time.right else time.left
            assertEquals(640f, pivot + (time.centerX - pivot) * result.time.scale + result.time.x, .01f)
            assertEquals(640f, date.centerX + result.date.x, .01f)
            assertTrue(result.moveCarrierWithDate)
            assertTrue(date.top + result.date.y >= 140)
            assertTrue(carrier.bottom + result.date.y < time.centerY + result.time.y - time.height * result.time.scale / 2)
        }
    }

    @Test fun longLunarDateAndTimeCanFitAboveButNeverCoverTheCarrier() {
        val time = Box(95, 175, 619, 118)
        val date = Box(97, 327, 560, 36)
        val carrier = Box(852, 327, 338, 36)
        fun fit(top: Int) = ShadeClockLayout.fit(1280, top, 412, 95, 6f, time, date, false, listOf(carrier))
        val good = requireNotNull(fit(140))
        assertFalse(good.moveCarrierWithDate)
        assertTrue(time.centerY + good.time.y + time.height * good.time.scale / 2 <= carrier.top - 6f)
        assertTrue(date.top + good.date.y >= 140)
        assertNull(fit(290))
    }

    @Test fun compactHeaderKeepsLongLunarDateAndTwoCarriersApart() {
        // 125dp header, 10dp bottom padding, fixed 64dp clock and a 17dp date at 3.5x.
        for (rtl in listOf(false, true)) {
            val time = Box(95, 115, 619, 224)
            val date = Box(97, 310, 560, 61)
            val carrier = Box(if (rtl) 90 else 852, 310, 338, 61)
            val layout = requireNotNull(ShadeClockLayout.fit(
                1280, 140, 403, 91, 7f, time, date, rtl, listOf(carrier)
            ))
            val edge = requireNotNull(layout.carrierEdge)
            assertEquals(if (rtl) carrier.left else carrier.right, edge)
            assertTrue(layout.date.scale in .84f..1f)
            assertEquals(640f, date.centerX + layout.date.x, .01f)
            val used = (date.width / 2f + carrier.width) * layout.date.scale
            assertTrue(used + 14f <= kotlin.math.abs(640f - edge) + .01f)
        }
    }

    @Test fun privacyChipOnlyReservesItsOwnRow() {
        val time = Box(26, 42, 190, 60)
        val date = Box(28, 99, 96, 16)
        fun fit(privacy: Box) = ShadeClockLayout.fit(360, 32, 115, 26, 2f, time, date, false, privacy = privacy)
        assertNotNull(fit(Box(235, 32, 108, 15)))
        assertNull(fit(Box(200, 32, 143, 83)))
    }

    @Test fun collapsedClockStartsAtItsNativePositionAndDoesNotOvershoot() {
        for (start in listOf(.50f, ShadeClockLayout.SWAP)) {
            val values = (0..100).map { ShadeClockLayout.progress(it / 100f, start) }
            assertTrue(values.take(51).all { it == 0f })
            assertTrue(values.zipWithNext().all { it.first <= it.second })
            assertEquals(1f, values.last(), 0f)
        }
    }

    @Test fun movingDateNeverCrossesTheClockCenter() {
        val time = Box(26, 43, 155, 60)
        val date = Box(28, 97, 96, 18)
        val layout = requireNotNull(ShadeClockLayout.fit(360, 34, 115, 26, 2f, time, date, false))
        for (frame in 0..100) {
            val expansion = frame / 100f
            val part = ShadeClockLayout.progress(expansion, ShadeClockLayout.SWAP)
            val clockCenter = time.centerY + layout.time.y * part
            val dateTop = date.top + layout.dateY(expansion, part)
            assertTrue(clockCenter < dateTop || clockCenter > dateTop + date.height)
        }
        assertEquals(layout.date.y, layout.dateY(1f, 1f), .001f)
    }

    @Test fun settingSurvivesRoundTripIndependentlyOfStatusBarStyle() {
        val original = StatusBarConfig.fromPreferences(MapPreferences(emptyMap()))
        assertFalse(original.centerShadeClock)
        val enabled = original.copy(centerShadeClock = true)
        val values = collectValues(enabled::writeTo)
        assertEquals(true, values[PrefKeys.CENTER_SHADE_CLOCK])
        val read = StatusBarConfig.fromPreferences(MapPreferences(values))
        assertTrue(read.centerShadeClock)
        assertFalse(read.clockEnabled)
        assertEquals(original.activeFeatureCount() + 1, read.activeFeatureCount())
        assertTrue(read.withClockStyle(true, true).withClockStyle(false, true).centerShadeClock)
    }

    @Test fun segmentsAndControlCenterCannotReplaceTheNotificationClock() {
        val sb = StatusBarConfig(
            centerShadeClock = true, clockEnabled = true, clockSegmentsEnabled = true,
            clockSegments = "{HH:mm:ss}", clockPatternStatusBar = "HH", clockPatternCcDate = "EEEE",
            clockPatternBig = "HH:mm:ss", clockPatternDate = "MMM d"
        )
        assertEquals("", sb.shadeTimePattern(true))
        assertEquals("", sb.shadeDatePattern)
        val geek = sb.copy(clockGeekMode = true)
        assertEquals("HH:mm:ss", geek.shadeTimePattern(true))
        assertEquals("MMM d", geek.shadeDatePattern)
        assertEquals("h:mm:ss a", sb.copy(clockShowSeconds = true, clockShowAmPm = true).shadeTimePattern(false))
        assertEquals("", geek.copy(clockEnabled = false).shadeTimePattern(true))
    }

    @Test fun customShadeDateWorksWithoutClockModeAndFallsBackToPriorPattern() {
        val format = "M月d日 E {lunar}"
        val clock = StatusBarConfig(centerShadeClock = true, centerShadeDatePattern = format)
        val read = StatusBarConfig.fromPreferences(MapPreferences(collectValues(clock::writeTo)))
        assertEquals(format, read.shadeDatePattern)
        assertFalse(read.clockEnabled)
        assertEquals("", read.copy(centerShadeClock = false).shadeDatePattern)
        val geek = read.copy(clockEnabled = true, clockGeekMode = true, clockPatternDate = "EEE")
        assertEquals(format, geek.shadeDatePattern)
        assertEquals("EEE", geek.copy(centerShadeClock = false).shadeDatePattern)
        assertEquals("EEE", geek.copy(centerShadeDatePattern = "").shadeDatePattern)
    }
}
