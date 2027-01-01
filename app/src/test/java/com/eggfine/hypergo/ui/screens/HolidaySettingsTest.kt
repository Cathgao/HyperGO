package com.eggfine.hypergo.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.Month
import java.time.MonthDay

class HolidaySettingsTest {
    @Test
    fun aDayThatTheMonthDoesNotHaveBecomesItsLast() {
        assertEquals(MonthDay.of(2, 29), MonthDay.of(1, 31).withMonth(2))
        // The day wheel was still turning while the month changed.
        assertEquals(MonthDay.of(2, 29), MonthDay.of(2, 3).onDay(31))
        assertEquals(MonthDay.of(4, 30), MonthDay.of(4, 3).onDay(31))
        for (month in Month.entries) for (day in 1..month.maxLength()) assertEquals(MonthDay.of(month, day), MonthDay.of(month, 1).onDay(day))
    }

    /** Its own style would show in the middle of the page. */
    @Test
    fun noPageUsesTheWheelOfAndroid() {
        val found = File("src/main/java/com/eggfine/hypergo/ui").walkTopDown().filter { it.extension == "kt" && "android.widget.NumberPicker" in it.readText() }
        assertEquals(emptyList<File>(), found.toList())
    }
}
