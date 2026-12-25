package com.eggfine.hypergo.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import org.junit.Assert.*
import org.junit.Test

class FestivalTest {
    private fun check(expected: Festival?, time: String, birthday: String? = null) {
        val now = LocalDateTime.parse(if ('T' in time) time else time + "T12:00")
        assertEquals(time, expected, Festival.on(now, birthday?.let { MonthDay.parse("--$it") }))
    }

    @Test fun birthdays() {
        check(Festival.DEVELOPER_BIRTHDAY, "2027-08-11")
        check(Festival.BIRTHDAY, "2027-08-11", "08-11")
        check(Festival.BIRTHDAY, "2028-02-29", "02-29")
        check(null, "2027-02-28", "02-29")
        check(null, "2026-12-19")
        check(Festival.ANNIVERSARY, "2027-12-19")
        check(null, "2027-12-13T23:59", "12-13")
        check(Festival.BIRTHDAY, "2027-04-05", "04-05")
    }

    @Test fun movableDates() {
        check(Festival.LABA, "2027-01-15")
        check(Festival.LUNAR_EVE, "2027-02-05")
        check(Festival.SPRING_FESTIVAL, "2027-02-06")
        check(Festival.SPRING_FESTIVAL, "2027-02-08")
        check(Festival.LANTERN, "2027-02-20")
        check(Festival.EASTER, "2027-03-28")
        check(Festival.QINGMING, "2027-04-05")
        check(Festival.MOTHER, "2027-05-09")
        check(Festival.FATHER, "2027-06-20")
        check(Festival.THANKSGIVING, "2027-11-25")
        check(Festival.SOLSTICE, "2027-12-22")
        check(Festival.MID_AUTUMN, "2028-10-03")
        check(Festival.SPRING_FESTIVAL, "2029-02-14")
        check(Festival.EASTER, "2029-04-01")
        check(Festival.EID, "2026-03-20")
        check(Festival.EID, "2026-03-22")
        assertNotEquals(Festival.EID, Festival.on(LocalDate.parse("2026-03-23")))
    }

    @Test fun nightWindows() {
        check(null, "2027-08-12T19:59")
        check(Festival.PERSEIDS, "2027-08-12T20:00")
        check(Festival.PERSEIDS, "2027-08-13T04:59")
        check(null, "2027-08-13T05:00")
        check(null, "2027-12-13T23:59")
        check(Festival.GEMINIDS, "2027-12-14T00:00")
        check(null, "2027-12-14T05:00")
        check(null, "2027-12-14T19:59")
        check(Festival.GEMINIDS, "2027-12-14T20:00")
        check(Festival.GEMINIDS, "2027-12-15T04:59")
        check(null, "2027-12-15T05:00")
        assertEquals(500L, Festival.nextRefreshMillis(LocalDateTime.parse("2027-12-31T23:59:49.500")))
        assertEquals(900L, Festival.nextRefreshMillis(LocalDateTime.parse("2027-12-31T23:59:57.100")))
    }

    @Test fun candleAndCountdown() {
        for (year in 2027..2100) {
            val day = LocalDate.of(year, 12, 19)
            assertEquals(year - 2026, Festival.on(day)?.numberAt(day.atStartOfDay()))
        }
        val midnight = LocalDateTime.parse("2031-01-01T00:00")
        for (i in 0L..11L) {
            val time = midnight.minusSeconds(i)
            assertEquals(Festival.NEW_YEAR, Festival.on(time))
            assertEquals(if (i > 10) 0 else i.toInt(), Festival.NEW_YEAR.numberAt(time))
        }
        check(Festival.BIRTHDAY, "2030-12-31T23:59:59", "12-31")
    }

    @Test fun sameDay() {
        check(Festival.DEVELOPER_BIRTHDAY, "2043-08-11")
        check(Festival.BIRTHDAY, "2043-08-11", "08-11")
        check(Festival.QIXI, "2032-08-12T20:00")
        check(Festival.THANKSGIVING, "2029-11-22")
        check(Festival.QINGMING, "2042-04-04")
    }

    @Test fun galleryDates() {
        val schedule = Festival.previewDates(LocalDate.parse("2027-02-07"))
        assertEquals(LocalDate.parse("2027-02-06")..LocalDate.parse("2027-02-08"), schedule[Festival.SPRING_FESTIVAL])
        assertEquals(LocalDate.parse("2027-08-12")..LocalDate.parse("2027-08-13"), schedule[Festival.PERSEIDS])
        assertEquals(LocalDate.parse("2027-12-14")..LocalDate.parse("2027-12-15"), schedule[Festival.GEMINIDS])
        assertFalse(schedule.containsKey(Festival.BIRTHDAY))
        assertEquals(Festival.entries.toSet() - Festival.BIRTHDAY, schedule.keys)
        val january = Festival.previewDates(LocalDate.parse("2031-01-01"))
        assertEquals(LocalDate.parse("2030-12-31")..LocalDate.parse("2031-01-01"), january[Festival.NEW_YEAR])
        assertEquals(LocalDate.parse("2031-01-01"), january[Festival.LABA]?.start)
        val after = Festival.previewDates(LocalDate.parse("2031-01-02"))
        assertEquals(LocalDate.parse("2031-12-31"), after[Festival.NEW_YEAR]?.start)
    }

    @Test fun calendarCoverage() {
        val seen = mutableSetOf<Festival>()
        for (year in 2020..2100) {
            val dates = FestivalDates[year]!!
            assertEquals(31, dates.size)
            for (i in 0..23) LocalDate.of(year, i / 2 + 1, dates[i + 7])
            val first = LocalDate.of(year, 1, 1)
            repeat(first.lengthOfYear()) {
                val date = first.plusDays(it.toLong())
                val evening = Festival.candidates(date.atTime(21, 0))
                val morning = Festival.candidates(date.atTime(3, 0))
                assertEquals(evening.distinct(), evening)
                assertEquals(morning.distinct(), morning)
                val days = (evening + morning).distinct()
                if (year in 2027..2046 && days.size > 1) println("$date " + days.joinToString(" ") { it.art })
                seen += days
            }
        }
        assertEquals(Festival.entries.toSet() - Festival.BIRTHDAY, seen)
    }
}
