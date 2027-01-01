package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.changesShadeClock
import com.eggfine.hypergo.hook.core.shadeDatePattern
import com.eggfine.hypergo.hook.core.shadeTimePattern
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ShadeClockLayout.Box
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ShadeClockLayout.Obstacle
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
        // Less room: the date gets smaller and shares the row, and only then there is no place at all.
        val tight = requireNotNull(fit(290))
        assertTrue(tight.moveCarrierWithDate && tight.date.scale < 1f)
        assertNull(fit(310))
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

    @Test fun compactHeaderWithTallInsetKeepsBothLinesCentered() {
        for (labels in listOf(emptyList(), listOf(Box(236, 89, 98, 17)))) {
            val clock = Box(26, 31, 174, 64)
            val date = Box(26, 89, 158, 17)
            for (top in 44..50) {
                val fit = requireNotNull(ShadeClockLayout.fit(360, top, 115, 26, 2f, clock, date, false, labels))
                assertEquals(180f, clock.left + clock.width * fit.time.scale / 2 + fit.time.x, .01f)
                assertEquals(180f, date.centerX + fit.date.x, .01f)
                assertTrue(date.top + fit.date.y >= top - .01f)
            }
        }
    }

    @Test fun separateCarrierChildrenCanShareTheDateRow() {
        val time = Box(26, 42, 174, 64)
        val date = Box(28, 89, 152, 17)
        val sim = listOf(Box(235, 90, 43, 15), Box(282, 92, 2, 10), Box(289, 90, 45, 15))
        val placed = requireNotNull(ShadeClockLayout.fit(360, 44, 115, 26, 2f, time, date, false, sim))
        assertEquals(334, placed.carrierEdge)
        val left = 334f - (334 - 235) * placed.date.scale
        assertTrue(left > 180f + date.width * placed.date.scale / 2)
    }

    @Test fun shadeScaleIsIndependentAndClampedOnImport() {
        val original = StatusBarConfig(centerShadeClock = true, centerShadeClockScale = 1.2f)
        val saved = collectValues(original::writeTo)
        assertEquals(1.2f, StatusBarConfig.fromPreferences(MapPreferences(saved)).centerShadeClockScale, 0f)
        for ((value, expected) in listOf(.1f to .7f, 4f to 1.3f, Float.NaN to 1f)) {
            val read = StatusBarConfig.fromPreferences(MapPreferences(mapOf(PrefKeys.SHADE_CLOCK_SCALE to value)))
            assertEquals(expected, read.centerShadeClockScale, 0f)
        }
        val clock = Box(26, 42, 130, 42)
        val date = Box(28, 96, 96, 16)
        fun placed(size: Float) = requireNotNull(
            ShadeClockLayout.fit(390, 32, 115, 26, 2f, clock, date, false, size = size)
        )
        assertTrue(placed(.7f).time.scale < placed(1f).time.scale)
        assertTrue(placed(1f).time.scale < placed(1.3f).time.scale)
        for (scale in listOf(.7f, 1f, 1.3f)) {
            val target = placed(scale)
            assertEquals(195f, clock.left + clock.width * target.time.scale / 2 + target.time.x, .01f)
            assertTrue(date.top + target.date.y >= 32)
        }
    }

    @Test fun smallerDateComesBeforeGivingUp() {
        // A two-line date below a tall status bar: 125dp header, 48dp digits.
        val clock = Box(26, 53, 190, 38)
        val date = Box(28, 81, 300, 34)
        fun fit(top: Int) = ShadeClockLayout.fit(360, top, 115, 26, 2f, clock, date, false)
        assertEquals(1f, fit(44)!!.date.scale, 0f)
        val small = requireNotNull(fit(54))
        assertTrue(small.date.scale in .72f..<1f)
        val dateHeight = date.height * small.date.scale
        val dateTop = date.centerY + small.date.y - dateHeight / 2
        val timeTop = clock.centerY + small.time.y - clock.height * small.time.scale / 2
        assertTrue("$dateTop", dateTop >= 54f - .01f)
        assertEquals(timeTop - 2f, dateTop + dateHeight, .01f)
        assertEquals(180f, date.centerX + small.date.x, .01f)
        assertNull(fit(66))
    }

    @Test fun dateSizeStaysSteadyAtTheLimit() {
        val clock = Box(26, 53, 130, 38)
        val chip = Box(284, 50, 50, 20)
        var last = 1f
        fun size(width: Int): Float =
            requireNotNull(ShadeClockLayout.fit(360, 44, 115, 26, 2f, clock, Box(28, 98, width, 17), false, privacy = chip, lastDateSize = last))
                .dateSize.also { last = it }
        // 200 is just as wide as the room beside the chip allows.
        assertEquals(1f, size(199), 0f)
        val small = size(201)
        assertEquals(.93f, small, .001f)
        for (width in listOf(199, 201, 200, 199)) assertEquals(small, size(width), 0f)
        assertEquals("with room to spare it is back", 1f, size(196), 0f)
        for (width in listOf(197, 199)) assertEquals(1f, size(width), 0f)
        assertTrue(size(225) < small)
        assertEquals(small, size(208), 0f)
    }

    @Test fun smallerDateStaysClearOfThePrivacyChip() {
        val clock = Box(26, 53, 130, 38)
        val date = Box(28, 98, 220, 17)
        fun fit(chip: Box?) = ShadeClockLayout.fit(360, 44, 115, 26, 2f, clock, date, false, privacy = chip)
        assertEquals(1f, fit(null)!!.date.scale, 0f)
        val placed = requireNotNull(fit(Box(284, 50, 50, 20)))
        assertTrue(placed.date.scale < 1f)
        assertTrue(180f + date.width * placed.date.scale / 2 + 4f <= 284f)
    }

    @Test fun saysWhatIsInTheWay() {
        val clock = Box(26, 53, 190, 38)
        val date = Box(28, 98, 96, 17)
        fun why(top: Int = 44, time: Box = clock, day: Box = date, sim: List<Box> = emptyList(), chip: Box? = null): Obstacle {
            assertNull(ShadeClockLayout.fit(360, top, 115, 26, 2f, time, day, false, sim, chip))
            return ShadeClockLayout.obstacle(360, top, 115, 26, 2f, time, day, false, sim, chip, 1f)
        }
        assertEquals(Obstacle.PRIVACY, why(chip = Box(200, 44, 134, 71)))
        assertEquals(Obstacle.TIME, why(time = clock.copy(width = 450)))
        assertEquals(Obstacle.HEIGHT, why(top = 90))
        assertEquals(Obstacle.DATE, why(top = 66, day = Box(28, 81, 300, 34)))
        // Nothing fits above the carrier here, nor between the edges, so both have to share the row.
        assertEquals(Obstacle.DATE, why(top = 60, day = date.copy(width = 300), sim = listOf(Box(244, 98, 90, 17))))
        assertEquals(Obstacle.CARRIER, why(top = 60, sim = listOf(Box(154, 98, 180, 17))))
        for (each in Obstacle.entries) assertEquals(each, Obstacle.of(each.code))
        assertNull(Obstacle.of(""))
    }

    @Test fun otherSizeWithoutCenteringKeepsTheStartEdgeAndTheRows() {
        for (rtl in listOf(false, true)) for (size in listOf(.7f, .85f, 1.15f, 1.3f)) {
            val clock = Box(if (rtl) 360 - 26 - 130 else 26, 53, 130, 38)
            val date = Box(if (rtl) 360 - 28 - 96 else 28, 98, 96, 17)
            val layout = requireNotNull(ShadeClockLayout.resize(360, 44, 26, 2f, clock, date, rtl, size = size))
            assertFalse(layout.isCentered)
            assertEquals(size, layout.time.scale, .001f)
            // SystemUI scales about the start edge, so nothing has to move sideways.
            assertEquals(0f, layout.time.x, 0f)
            assertEquals(ShadeClockLayout.Shift(0f, 0f), layout.date)
            val middle = clock.centerY + layout.time.y
            val half = clock.height * size / 2
            assertTrue(middle - half >= 44f - .01f && middle + half <= 96.01f)
        }
    }

    @Test fun otherSizeOnlyGrowsIntoFreeSpace() {
        val clock = Box(26, 53, 130, 38)
        val date = Box(28, 98, 96, 17)
        fun scale(top: Int = 44, time: Box = clock, chip: Box? = null, size: Float = 1.3f) =
            ShadeClockLayout.resize(360, top, 26, 2f, time, date, false, privacy = chip, size = size)?.time?.scale
        assertNull(scale(size = 1f))
        assertNull(scale(size = Float.NaN))
        assertEquals(44f / 38, scale(top = 52)!!, .001f)
        assertNull(scale(top = 60))
        assertEquals(308f / 280, scale(time = clock.copy(width = 280))!!, .001f)
        assertEquals(154f / 130, scale(chip = Box(184, 50, 150, 20))!!, .001f)
        // Smaller always fits.
        assertEquals(.7f, scale(top = 60, size = .7f)!!, 0f)
    }

    @Test fun otherSizeGrowsSteadilyWithTheShade() {
        for (size in listOf(.7f, 1.3f)) {
            // NotificationHeaderExpandController: from 14dp to 48dp, in a straight line.
            val scales = (0..100).map { it / 100f }.map { (14f / 48 + (1 - 14f / 48) * it) * ShadeClockLayout.resizeFactor(it, size) }
            assertEquals(14f / 48, scales.first(), .001f)
            assertEquals(size, scales.last(), .001f)
            assertTrue(scales.zipWithNext().all { (a, b) -> b > a && b - a < .015f })
        }
    }

    @Test fun headerIsLeftAloneByDefault() {
        assertFalse(StatusBarConfig().changesShadeClock)
        assertTrue(StatusBarConfig(centerShadeClockScale = 1.1f).changesShadeClock)
        assertEquals(1, StatusBarConfig(centerShadeClockScale = 1.1f).activeFeatureCount() - StatusBarConfig().activeFeatureCount())
    }
}
