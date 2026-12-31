package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationLinesTest {
    @Test fun secondLineStartsAfterWhatIsBelowTheClock() {
        // #80: a date that is wider than the clock above it. Icons start at 120, the date ends at 200.
        assertEquals(92, NotificationLines.indent(contentFrom = 10, contentWidth = 190f, gap = 12, iconsFrom = 120, iconsScale = 1f))
        // Nothing in front of the icons in the first row, clock and date below them.
        assertEquals(302, NotificationLines.indent(contentFrom = 0, contentWidth = 290f, gap = 12, iconsFrom = 0, iconsScale = 1f))
    }

    @Test fun narrowContentLeavesBothLinesAligned() {
        assertEquals(0, NotificationLines.indent(contentFrom = 10, contentWidth = 80f, gap = 12, iconsFrom = 120, iconsScale = 1f))
    }

    @Test fun smallerFirstRowNeedsMoreOfItsOwnPixels() {
        // Icons that start at 120 are drawn at 60; the date ends at 100, which is 200 for them.
        assertEquals(80, NotificationLines.indent(contentFrom = 0, contentWidth = 100f, gap = 0, iconsFrom = 120, iconsScale = .5f))
    }

    @Test fun linesOfTheSameLengthShareTheIcons() {
        assertEquals(3 to 2, NotificationLines.split(count = 5, width = 100f, secondWidth = 100f, step = 10f))
        assertEquals(10 to 10, NotificationLines.split(count = 30, width = 100f, secondWidth = 100f, step = 10f))
        assertEquals(1 to 0, NotificationLines.split(count = 1, width = 100f, secondWidth = 100f, step = 10f))
    }

    @Test fun shortSecondLineLeavesTheRestToTheFirst() {
        assertEquals(7 to 2, NotificationLines.split(count = 9, width = 100f, secondWidth = 20f, step = 10f))
        assertEquals(10 to 2, NotificationLines.split(count = 30, width = 100f, secondWidth = 20f, step = 10f))
        assertEquals(6 to 0, NotificationLines.split(count = 6, width = 100f, secondWidth = 0f, step = 10f))
        assertEquals(6 to 0, NotificationLines.split(count = 6, width = 100f, secondWidth = -150f, step = 10f))
        assertEquals(0 to 0, NotificationLines.split(count = 6, width = -5f, secondWidth = -5f, step = 10f))
    }
}
