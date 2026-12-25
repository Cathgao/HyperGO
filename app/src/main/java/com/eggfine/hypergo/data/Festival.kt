package com.eggfine.hypergo.data

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

enum class Festival(
    val art: String,
    @StringRes val greetingRes: Int,
    val term: Int = -1,
    @StringRes val titleRes: Int = greetingRes
) {
    NEW_YEAR("newyear", R.string.festive_newyear, titleRes = R.string.festive_label_newyear),
    LUNAR_EVE("eve", R.string.festive_lunar_eve, titleRes = R.string.festive_label_eve),
    SPRING_FESTIVAL("spring", R.string.festive_spring, titleRes = R.string.festive_label_spring),
    LANTERN("lantern", R.string.festive_lantern, titleRes = R.string.festive_label_lantern),
    VALENTINE("valentine", R.string.festive_valentine, titleRes = R.string.festive_label_valentine),
    WOMEN("women", R.string.festive_women, titleRes = R.string.festive_label_women),
    QINGMING("qingming", 0, titleRes = R.string.festive_label_qingming),
    LABOUR("labour", R.string.festive_labour, titleRes = R.string.festive_label_labour),
    MOTHER("mother", R.string.festive_mother, titleRes = R.string.festive_label_mother),
    CHILD("child", R.string.festive_child, titleRes = R.string.festive_label_child),
    DRAGON_BOAT("dragon", R.string.festive_dragon, titleRes = R.string.festive_label_dragon),
    FATHER("father", R.string.festive_father, titleRes = R.string.festive_label_father),
    QIXI("qixi", R.string.festive_qixi, titleRes = R.string.festive_label_qixi),
    TEACHER("teacher", R.string.festive_teacher, titleRes = R.string.festive_label_teacher),
    MID_AUTUMN("moon", R.string.festive_moon, titleRes = R.string.festive_label_moon),
    NATIONAL("national", R.string.festive_national, titleRes = R.string.festive_label_national),
    CHONGYANG("chongyang", R.string.festive_chongyang, titleRes = R.string.festive_label_chongyang),
    CODER("coder", R.string.festive_coder, titleRes = R.string.festive_label_coder),
    HALLOWEEN("halloween", R.string.festive_halloween, titleRes = R.string.festive_label_halloween),
    SOLSTICE("solstice", R.string.festive_solstice, titleRes = R.string.festive_label_solstice),
    CHRISTMAS_EVE("xmaseve", R.string.festive_eve, titleRes = R.string.festive_label_xmaseve),
    CHRISTMAS("christmas", R.string.festive_christmas, titleRes = R.string.festive_label_christmas),
    LABA("laba", R.string.festive_laba, titleRes = R.string.festive_label_laba),
    BIRTHDAY("birthday", R.string.festive_birthday, titleRes = R.string.festive_label_birthday),
    DEVELOPER_BIRTHDAY("developer", R.string.festive_developer, titleRes = R.string.festive_label_developer),
    ANNIVERSARY("anniversary", R.string.festive_anniversary, titleRes = R.string.festive_label_anniversary),
    APRIL_FOOLS("fools", R.string.festive_fools, titleRes = R.string.festive_label_fools),
    EID("eid", R.string.festive_eid, titleRes = R.string.festive_label_eid),
    EASTER("easter", R.string.festive_easter, titleRes = R.string.festive_label_easter),
    THANKSGIVING("thanks", R.string.festive_thanks, titleRes = R.string.festive_label_thanks),
    PERSEIDS("perseids", R.string.festive_perseids, titleRes = R.string.festive_label_perseids),
    GEMINIDS("geminids", R.string.festive_geminids, titleRes = R.string.festive_label_geminids),
    TERM_00("term0", R.string.festive_term0, 0),
    TERM_01("term1", R.string.festive_term1, 1),
    TERM_02("term2", R.string.festive_term2, 2),
    TERM_03("term3", R.string.festive_term3, 3),
    TERM_04("term4", R.string.festive_term4, 4),
    TERM_05("term5", R.string.festive_term5, 5),
    TERM_07("term7", R.string.festive_term7, 7),
    TERM_08("term8", R.string.festive_term8, 8),
    TERM_09("term9", R.string.festive_term9, 9),
    TERM_10("term10", R.string.festive_term10, 10),
    TERM_11("term11", R.string.festive_term11, 11),
    TERM_12("term12", R.string.festive_term12, 12),
    TERM_13("term13", R.string.festive_term13, 13),
    TERM_14("term14", R.string.festive_term14, 14),
    TERM_15("term15", R.string.festive_term15, 15),
    TERM_16("term16", R.string.festive_term16, 16),
    TERM_17("term17", R.string.festive_term17, 17),
    TERM_18("term18", R.string.festive_term18, 18),
    TERM_19("term19", R.string.festive_term19, 19),
    TERM_20("term20", R.string.festive_term20, 20),
    TERM_21("term21", R.string.festive_term21, 21),
    TERM_22("term22", R.string.festive_term22, 22);

    val isTree get() = this == CHRISTMAS || this == CHRISTMAS_EVE
    val isShower get() = this == PERSEIDS || this == GEMINIDS
    val changesMark get() = term < 0 && !isShower
    val hasCapy get() = changesMark && this != QINGMING

    /** The numeral on a candle or in the last ten seconds of New Year's Eve. */
    internal fun numberAt(now: LocalDateTime): Int = when {
        this == ANNIVERSARY -> (now.year - 2026).coerceAtLeast(0)
        this == NEW_YEAR && now.monthValue == 12 && now.dayOfMonth == 31 ->
            (86400 - now.toLocalTime().toSecondOfDay()).takeIf { it in 1..10 } ?: 0
        else -> 0
    }

    companion object {
        fun on(date: LocalDate): Festival? = on(date.atStartOfDay())

        fun on(now: LocalDateTime, birthday: MonthDay? = null): Festival? =
            candidates(now, birthday).firstOrNull()

        /** In priority order. A local birthday never changes the calendar for anyone else. */
        internal fun candidates(now: LocalDateTime, birthday: MonthDay? = null) = buildList {
            val date = now.toLocalDate()
            val month = date.monthValue
            val day = date.dayOfMonth
            val md = month * 100 + day
            if (md == 1213) return@buildList
            if (birthday == MonthDay.from(date)) add(BIRTHDAY)
            if (md == 811) add(DEVELOPER_BIRTHDAY)
            if (md == 1219 && date.year > 2026) add(ANNIVERSARY)

            val year = FestivalDates[date.year]
            val term = if (year == null) -1 else (month * 2 - 2..month * 2 - 1).firstOrNull {
                year[7 + it] == day
            } ?: -1
            if (term == 6) add(QINGMING)
            // Keep the final countdown and its midnight fireworks together even on Laba.
            if (md == 1231 || md == 101) add(NEW_YEAR)
            if (year != null) {
                val since = date.dayOfYear - LocalDate.of(date.year, year[0] / 100, year[0] % 100).dayOfYear
                when (since) {
                    -1 -> add(LUNAR_EVE)
                    in 0..2 -> add(SPRING_FESTIVAL)
                    14 -> add(LANTERN)
                }
                when (md) {
                    year[1] -> add(DRAGON_BOAT)
                    year[2] -> add(QIXI)
                    year[3] -> add(MID_AUTUMN)
                    year[4] -> add(CHONGYANG)
                    year[5], year[6] -> add(LABA)
                }
            }
            if (md in 1001..1003) add(NATIONAL)
            if (md == 1224) add(CHRISTMAS_EVE)
            if (md in 1225..1226) add(CHRISTMAS)
            if (isEid(date)) add(EID)
            if (month in 3..4 && date == easter(date.year)) add(EASTER)
            if (term == 23) add(SOLSTICE)
            when (md) {
                214 -> add(VALENTINE)
                308 -> add(WOMEN)
                501 -> add(LABOUR)
                601 -> add(CHILD)
                910 -> add(TEACHER)
                1024 -> add(CODER)
                1031 -> add(HALLOWEEN)
                401 -> add(APRIL_FOOLS)
            }
            if (date.dayOfWeek == DayOfWeek.SUNDAY) {
                if (month == 5 && day in 8..14) add(MOTHER)
                if (month == 6 && day in 15..21) add(FATHER)
            }
            if (date.dayOfWeek == DayOfWeek.THURSDAY && month == 11 && day in 22..28) add(THANKSGIVING)
            if (md == 812 && now.hour >= 20 || md == 813 && now.hour < 5) add(PERSEIDS)
            if (md == 1214 && (now.hour < 5 || now.hour >= 20) || md == 1215 && now.hour < 5) add(GEMINIDS)
            if (term >= 0) entries.firstOrNull { it.term == term }?.let { add(it) }
        }

        /** Gregorian windows for the preview. Include the start of a three-day event already in progress.
         * This is deliberately independent of birthdays stored on the device and of priority ties.
         */
        internal fun previewDates(today: LocalDate): Map<Festival, ClosedRange<LocalDate>> {
            val result = mutableMapOf<Festival, ClosedRange<LocalDate>>()
            for (i in -2L..400L) {
                val date = today.plusDays(i)
                // A meteor shower can occur on both sides of midnight.
                val evening = candidates(date.atTime(21, 0))
                val days = if (date.monthValue == 8 || date.monthValue == 12) {
                    (evening + candidates(date.atTime(3, 0))).distinct()
                } else evening
                for (day in days) {
                    val prev = result[day]
                    when {
                        prev == null -> result[day] = date..date
                        prev.endInclusive.plusDays(1) == date -> result[day] = prev.start..date
                        prev.endInclusive < today -> result[day] = date..date
                    }
                }
            }
            return result.filterValues { it.endInclusive >= today }
        }

        /** No second-by-second timer outside the countdown. Recheck wall-clock changes at least once a minute. */
        internal fun nextRefreshMillis(now: LocalDateTime): Long {
            val seconds = when {
                now.monthValue != 12 || now.dayOfMonth != 31 || now.hour != 23 || now.minute != 59 -> 60 - now.second
                now.second < 50 -> 50 - now.second
                else -> 1
            }
            return seconds * 1000L - now.nano / 1_000_000
        }

        private fun isEid(date: LocalDate) = try {
            val hijri = HijrahDate.from(date) // Umm al-Qura
            hijri.get(ChronoField.MONTH_OF_YEAR) == 10 && hijri.get(ChronoField.DAY_OF_MONTH) <= 3
        } catch (_: DateTimeException) {
            false // Outside the device's Umm al-Qura table.
        }

        // Gregorian computus (Meeus/Jones/Butcher).
        private fun easter(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val g = (b - (b + 8) / 25 + 1) / 3
            val h = (19 * a + b - b / 4 - g + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val n = h + l - 7 * m + 114
            return LocalDate.of(year, n / 31, n % 31 + 1)
        }
    }
}
