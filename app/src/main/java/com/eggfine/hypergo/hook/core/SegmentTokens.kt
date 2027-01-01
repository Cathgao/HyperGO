package com.eggfine.hypergo.hook.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.icu.util.ChineseCalendar
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** What the battery tokens show. */
data class BatteryValues(
    val level: Int,
    val temperatureC: Float,
    val voltageV: Float,
    /** `null` if the phone does not report it, which is not the same as 0. */
    val currentMa: Float?,
    val charging: Boolean
) {
    val watts: Float? get() = currentMa?.let { BatteryText.watts(it, voltageV) }

    companion object {
        /**
         * Reads the sticky battery broadcast and the current sensor; cheap enough to do every few seconds.
         * [currentRatio] is the setting for the unit of the current, see [BatteryCurrent.milliamps].
         */
        fun read(context: Context, currentRatio: Int): BatteryValues? {
            val intent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull() ?: return null
            val max = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val millivolts = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            return BatteryValues(
                level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / max,
                temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
                voltageV = BatteryText.volts(millivolts),
                currentMa = BatteryCurrent.read(context, intent)?.milliamps(currentRatio),
                charging = BatteryText.isCharging(status)
            )
        }
    }
}

/**
 * The tokens of a [TextSegment], written in braces:
 *
 * - any date pattern of [SimpleDateFormat]: `{HH:mm}`, `{M/d}`, `{EEEE}`
 * - `{lunar}`, `{lunar_day}` (without the month), `{lunar_year}`, `{zodiac}`, `{term}` (solar term), `{shichen}` (traditional hour)
 * - `{days:10-01}` days until a date, `{days:L01-01}` until a lunar one, `{days:L12-last}` New Year's Eve
 * - `{battery}`, `{temp}`, `{volt}`, `{current}`, `{power}`: numbers without a unit
 * - `{weather}` in words, `{weather_temp}`, `{weather_high}`, `{weather_low}` with a degree sign
 *
 * Those of the battery and the weather may have nothing to show, see [shown].
 */
object SegmentTokens {
    const val LUNAR = "lunar"
    const val LUNAR_DAY = "lunar_day"
    const val LUNAR_YEAR = "lunar_year"
    const val ZODIAC = "zodiac"
    const val SOLAR_TERM = "term"
    const val SHICHEN = "shichen"
    const val BATTERY = "battery"
    const val TEMPERATURE = "temp"
    const val VOLTAGE = "volt"
    const val CURRENT = "current"
    const val POWER = "power"
    const val WEATHER = "weather"
    const val WEATHER_TEMPERATURE = "weather_temp"
    const val WEATHER_HIGH = "weather_high"
    const val WEATHER_LOW = "weather_low"
    private const val DAYS_PREFIX = "days:"

    private val TOKEN = Regex("\\{([^{}]*)\\}")
    private val DAYS = Regex("(L?)(\\d{2})-(\\d{2}|last)")
    private val BATTERY_TOKENS = setOf(BATTERY, TEMPERATURE, VOLTAGE, CURRENT, POWER)
    private val WEATHER_TOKENS = setOf(WEATHER, WEATHER_TEMPERATURE, WEATHER_HIGH, WEATHER_LOW)
    private val NAMED = BATTERY_TOKENS + WEATHER_TOKENS + setOf(LUNAR, LUNAR_DAY, LUNAR_YEAR, ZODIAC, SOLAR_TERM, SHICHEN)

    /** How often a text has to be refreshed. */
    enum class Pace { MINUTE, SENSOR, SECOND }

    fun paceOf(text: SegmentText): Pace {
        val tokens = text.segments.flatMap { tokensOf(it.text) }
        return when {
            tokens.any { it !in NAMED && !it.startsWith(DAYS_PREFIX) && patternHas(it, 's') } -> Pace.SECOND
            tokens.any { it in BATTERY_TOKENS } -> Pace.SENSOR
            else -> Pace.MINUTE
        }
    }

    /** Of [shown], which is there instead of [text]. A value of the battery that is missing in it can be back any time. */
    fun paceOf(text: SegmentText, shown: SegmentText): Pace = maxOf(paceOf(shown), if (needsBattery(text)) Pace.SENSOR else Pace.MINUTE)

    fun needsBattery(text: SegmentText): Boolean =
        text.segments.any { segment -> tokensOf(segment.text).any { it in BATTERY_TOKENS } }

    fun needsWeather(text: SegmentText): Boolean = text.segments.any { needsWeather(it.text) }

    fun needsWeather(text: String): Boolean = tokensOf(text).any { it in WEATHER_TOKENS }

    fun invalidTokens(text: String): List<String> = tokensOf(text).filterNot(::isValid)

    private fun tokensOf(text: String): List<String> = TOKEN.findAll(text).map { it.groupValues[1] }.toList()

    /** What a token stands for, to name it in words. */
    internal sealed interface Content {
        /** One of the tokens with a name, like [BATTERY]. */
        data class Named(val token: String) : Content

        /** [letters] of a date pattern that say the same, see [DATE_FIELDS]. */
        data class Field(val letters: String) : Content

        /** Days until a date. [day] is 0 for the last one of the month. */
        data class Days(val isLunar: Boolean, val month: Int, val day: Int) : Content

        data object Invalid : Content
    }

    internal const val HOUR = "HhKk"
    internal const val MINUTE = "m"
    internal const val SECOND = "sS"
    internal const val HALF_OF_DAY = "abB"
    internal const val YEAR = "GyY"
    internal const val MONTH = "ML"
    internal const val DAY = "dF"
    internal const val WEEKDAY = "Euc"
    internal const val DAY_OF_YEAR = "D"
    internal const val WEEK = "wW"
    internal const val TIME_ZONE = "zZX"

    /** The letters of a date pattern, those together that say the same. */
    internal val DATE_FIELDS = listOf(HOUR, MINUTE, SECOND, HALF_OF_DAY, YEAR, MONTH, DAY, WEEKDAY, DAY_OF_YEAR, WEEK, TIME_ZONE)

    /** What the tokens of [text] stand for in the order they are read, everything once. Empty if it is nothing but words. */
    internal fun contentOf(text: String): List<Content> = tokensOf(text).flatMap { token ->
        when {
            !isValid(token) -> listOf(Content.Invalid)
            token in NAMED -> listOf(Content.Named(token))
            token.startsWith(DAYS_PREFIX) -> parseDays(token.removePrefix(DAYS_PREFIX))!!.let { listOf(Content.Days(it.lunar, it.month, it.day)) }
            else -> DATE_FIELDS.mapNotNull { letters -> token.positionOf(letters)?.let { it to Content.Field(letters) } }.sortedBy { it.first }.map { it.second }
        }
    }.distinct()

    /** Where a date pattern has the first of [letters] outside of quotes. */
    private fun String.positionOf(letters: String): Int? {
        var quoted = false
        for ((index, c) in withIndex()) {
            if (c == '\'') quoted = !quoted else if (c in letters && !quoted) return index
        }
        return null
    }

    private fun isValid(token: String): Boolean = when {
        token in NAMED -> true
        token.startsWith(DAYS_PREFIX) -> parseDays(token.removePrefix(DAYS_PREFIX)) != null
        token.isBlank() -> false
        else -> runCatching { SimpleDateFormat(token, Locale.ROOT) }.isSuccess
    }

    /** Whether a date pattern contains [letter] outside of quotes. */
    private fun patternHas(pattern: String, letter: Char): Boolean = pattern.positionOf("$letter") != null

    /** For texts that cannot show the weather: its tokens stay as they were typed, like any other that is unknown. */
    fun render(text: String, now: Date, locale: Locale, battery: BatteryValues?): String =
        fill(withoutMissing(text) { it !in WEATHER_TOKENS && isMissing(it, battery, null) }, now, locale, battery, null)

    /** Without what is missing of [battery] and [weather]. */
    fun render(text: String, now: Date, locale: Locale, battery: BatteryValues?, weather: WeatherValues?): String =
        fill(withoutMissing(text) { isMissing(it, battery, weather) }, now, locale, battery, weather)

    private fun fill(text: String, now: Date, locale: Locale, battery: BatteryValues?, weather: WeatherValues?): String =
        TOKEN.replace(text) { match ->
            val token = match.groupValues[1]
            weatherValue(token, weather) ?: value(token, now, locale, battery) ?: match.value
        }

    // region Missing values

    /**
     * [text] without the segments that have nothing to say while the weather or a value of the battery is not known. A line
     * that loses all of its segments goes as well.
     */
    fun shown(text: SegmentText, battery: BatteryValues?, weather: WeatherValues?): SegmentText {
        val isMissing = { token: String -> isMissing(token, battery, weather) }
        val kept = mutableListOf<TextSegment>()
        // Of a missing value that the segment before ended with. It can have a segment of its own, to be smaller for example.
        var unit: Regex? = null
        for (segment in text.segments) {
            val unitEnd = unit?.matchAt(segment.text, 0)?.let { it.range.last + 1 } ?: 0
            val rest = if (unitEnd > 0) segment.copy(text = segment.text.substring(unitEnd)) else segment
            unit = if (segment.lineBreak) null else openUnit(segment.text, isMissing)
            if (!saysNothing(rest.text, isMissing) && (unitEnd == 0 || rest.text.isNotBlank())) kept += rest
            else if (segment.lineBreak && kept.lastOrNull()?.lineBreak == false) kept += kept.removeAt(kept.lastIndex).copy(lineBreak = true)
        }
        return if (kept == text.segments) text else text.copy(segments = kept)
    }

    /** What surrounds the weather says nothing without it. Words next to a value of the battery can be anything, so they stay. */
    private fun saysNothing(text: String, isMissing: (String) -> Boolean): Boolean {
        val tokens = tokensOf(text)
        if (tokens.isEmpty() || !tokens.all(isMissing)) return false
        return tokens.all { it in WEATHER_TOKENS } || withoutMissing(text, isMissing).none { it.isLetterOrDigit() }
    }

    /** The unit to expect after [text], if that ends with a missing value. */
    private fun openUnit(text: String, isMissing: (String) -> Boolean): Regex? {
        val last = TOKEN.findAll(text).lastOrNull() ?: return null
        val token = last.groupValues[1]
        return UNITS[token]?.takeIf { text.substring(last.range.last + 1).isBlank() && isMissing(token) }
    }

    private fun isMissing(token: String, battery: BatteryValues?, weather: WeatherValues?): Boolean = when (token) {
        in BATTERY_TOKENS -> batteryValue(token, battery) == null
        in WEATHER_TOKENS -> weatherValue(token, weather) == null
        else -> false
    }

    private fun batteryValue(token: String, battery: BatteryValues?): String? = when (token) {
        BATTERY -> battery?.level?.toString()
        TEMPERATURE -> battery?.let { "%.1f".format(Locale.ROOT, it.temperatureC) }
        VOLTAGE -> battery?.let { "%.2f".format(Locale.ROOT, it.voltageV) }
        CURRENT -> battery?.currentMa?.let { abs(it).toInt().toString() }
        POWER -> battery?.watts?.let { "%.1f".format(Locale.ROOT, it) }
        else -> null
    }

    private fun weatherValue(token: String, weather: WeatherValues?): String? = when (token) {
        WEATHER -> weather?.condition
        WEATHER_TEMPERATURE -> weather?.temperature?.let { "$it°" }
        WEATHER_HIGH -> weather?.high?.let { "$it°" }
        WEATHER_LOW -> weather?.low?.let { "$it°" }
        else -> null
    }

    /** Stands for a value that is not there. */
    private const val GAP = "\u0000"
    private const val OPENING = "(（[【「"
    private const val CLOSING = ")）]】」"
    private const val BETWEEN = """[\s·•|/\\,，、;；~–—:：-]*"""
    private val GAP_IN_BRACKETS = Regex("""[(（\[【「]$BETWEEN(?:$GAP$BETWEEN)+[)）\]】」]""")
    private val GAPS = Regex("""($BETWEEN)(?:$GAP$BETWEEN)+""")
    private val COLON = Regex("[:：]")

    /** How the units of the battery values are written behind them. Those of the weather are part of the value. */
    private val UNITS = mapOf(
        BATTERY to "[%％]",
        TEMPERATURE to "℃|°C?|度",
        VOLTAGE to "V|伏特?",
        CURRENT to "mA|毫安",
        POWER to "W(?:atts?)?|瓦特?"
    ).mapValues { (_, unit) -> Regex("""\s*(?:$unit)(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE) }

    /**
     * Takes the tokens without a value out of [text], and their units. What stood between two values stays only while there is
     * one on either side, and a colon only in front of what it announced. The others are still tokens here, as a value can
     * begin with what looks like a separator: the minus of a temperature.
     */
    private fun withoutMissing(text: String, isMissing: (String) -> Boolean): String {
        val marked = StringBuilder()
        var from = 0
        for (match in TOKEN.findAll(text)) {
            val token = match.groupValues[1]
            if (!isMissing(token)) continue
            marked.append(text, from, match.range.first).append(GAP)
            val end = match.range.last + 1
            from = UNITS[token]?.matchAt(text, end)?.let { it.range.last + 1 } ?: end
        }
        if (marked.isEmpty()) return text
        marked.append(text, from, text.length)
        val open = GAP_IN_BRACKETS.replace(marked) { GAP }
        return GAPS.replace(open) { gap ->
            val previous = open.getOrNull(gap.range.first - 1)
            val next = open.getOrNull(gap.range.last + 1)
            if (previous == null || next == null || previous in OPENING || next in CLOSING) ""
            else {
                val before = COLON.replace(gap.groupValues[1], "")
                val after = COLON.replace(gap.value.substringAfterLast(GAP), "")
                // A sign says more than the space that a colon leaves.
                (if (before.isBlank() && '\n' !in before && after.isNotBlank()) after else before)
                    .ifEmpty { after }
                    .ifEmpty { if (COLON.containsMatchIn(gap.value)) " " else "" }
            }
        }
    }

    // endregion

    // A shade date is a SimpleDateFormat pattern with optional calendar fields. Quoted
    // literals keep their normal meaning and the calendar fields only emit Chinese text.
    private val calendarField = Regex("""'[^']*'|\{(lunar|lunar_day|lunar_year|zodiac|term|shichen)\}""")

    internal fun dateHasSeconds(pattern: String) = 's' in pattern && 's' in calendarField.replace(pattern, "")

    internal fun hasLunarDate(pattern: String) = calendarField.findAll(pattern).any { it.groups[1]?.value == LUNAR }

    internal fun toggleLunarDate(pattern: String, defaultPattern: String, enabled: Boolean): String {
        if (enabled == hasLunarDate(pattern)) return pattern
        if (enabled) return pattern.ifBlank { defaultPattern }.trimEnd() + " {lunar}"
        return calendarField.replace(pattern) { if (it.groups[1]?.value == LUNAR) "" else it.value }.trim()
    }

    /** What every pattern of the clock page comes to, `null` for an invalid or empty one. Quoted spaces are a text like any other. */
    internal fun patternText(pattern: String, now: Date, locale: Locale): String? = if (pattern.isBlank()) null else runCatching {
        val normalized = pattern.replace("\\n", "\n")
        val expanded = if ('{' !in normalized) normalized else calendarField.replace(normalized) { match ->
            val field = match.groups[1]?.value
            if (field == null) match.value else value(field, now, locale, null).orEmpty()
        }
        format(expanded, now, locale)
    }.getOrNull()

    /** A field like the solar term is empty on most days, and so is what was typed around it. */
    internal fun dateText(pattern: String, now: Date, locale: Locale): String? = patternText(pattern, now, locale)?.trim()?.takeIf { it.isNotEmpty() }

    /** Whether [patternText] can make something of [pattern]. */
    internal fun isPattern(pattern: String): Boolean = pattern.isNotBlank() && runCatching {
        SimpleDateFormat(calendarField.replace(pattern) { if (it.groups[1] == null) it.value else "" }, Locale.ROOT)
    }.isSuccess

    /** [pattern] as the text of a segment. Braces do not nest there, so its calendar fields stand between the other tokens. */
    internal fun inBraces(pattern: String): String {
        val text = StringBuilder()
        var from = 0
        fun close(to: Int) {
            val part = pattern.substring(from, to)
            text.append(if (part.isBlank()) part else "{$part}")
        }
        for (field in calendarField.findAll(pattern)) {
            if (field.groups[1] == null) continue
            close(field.range.first)
            text.append(field.value)
            from = field.range.last + 1
        }
        close(pattern.length)
        return text.toString()
    }

    private val NESTED = Regex("""\{((?:[^{}]*\{[^{}]*\})+[^{}]*)\}""")

    /** Takes apart what an older version stored with one brace around a whole pattern. Other braces are text. */
    internal fun withoutNesting(text: String): String = if ('{' !in text) text else NESTED.replace(text) { match ->
        val pattern = match.groupValues[1]
        val rest = calendarField.replace(pattern, "")
        if (isPattern(pattern) && rest.any { it in 'a'..'z' || it in 'A'..'Z' }) inBraces(pattern) else match.value
    }

    private fun value(token: String, now: Date, locale: Locale, battery: BatteryValues?): String? = when (token) {
        LUNAR -> lunarDate(now)
        LUNAR_DAY -> lunarDay(lunar(now))
        LUNAR_YEAR -> lunarYear(now)
        ZODIAC -> zodiac(now)
        SOLAR_TERM -> solarTerm(now)
        SHICHEN -> shichen(now)
        in BATTERY_TOKENS -> batteryValue(token, battery).orEmpty()
        else -> if (token.startsWith(DAYS_PREFIX)) {
            parseDays(token.removePrefix(DAYS_PREFIX))?.let { daysUntil(it, now).toString() }
        } else {
            format(token, now, locale)
        }
    }

    private val formats = object : LinkedHashMap<String, SimpleDateFormat>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SimpleDateFormat>?) = size > 24
    }

    /** Keeps the formatter, but follows the time zone of the phone. */
    internal fun format(pattern: String, now: Date, locale: Locale): String? = synchronized(formats) {
        val zone = TimeZone.getDefault()
        runCatching {
            formats.getOrPut("${locale.toLanguageTag()}|$pattern") { SimpleDateFormat(pattern, locale) }
                .apply { if (timeZone != zone) timeZone = zone }
                .format(now)
        }.getOrNull()
    }

    // region Chinese calendar

    private const val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
    private const val ANIMALS = "鼠牛虎兔龙蛇马羊猴鸡狗猪"
    private const val DIGITS = "一二三四五六七八九十"
    private const val LUNAR_MONTHS = "正二三四五六七八九十冬腊"

    /** Starts at the spring equinox, where the longitude of the sun is 0°. */
    private val SOLAR_TERMS = listOf(
        "春分", "清明", "谷雨", "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋", "处暑", "白露",
        "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰"
    )

    private fun lunar(now: Date) = ChineseCalendar(now)

    private fun lunarDate(now: Date): String {
        val calendar = lunar(now)
        val leap = if (calendar.get(ChineseCalendar.IS_LEAP_MONTH) == 1) "闰" else ""
        return leap + lunarDate(calendar.get(android.icu.util.Calendar.MONTH) + 1, calendar.get(android.icu.util.Calendar.DAY_OF_MONTH))
    }

    private fun lunarDay(calendar: ChineseCalendar): String = lunarDay(calendar.get(android.icu.util.Calendar.DAY_OF_MONTH))

    private fun lunarDay(day: Int): String = when {
        day <= 10 -> "初" + DIGITS[day - 1]
        day < 20 -> "十" + DIGITS[day - 11]
        day == 20 -> "二十"
        day < 30 -> "廿" + DIGITS[day - 21]
        else -> "三十"
    }

    /** Like "五月初五", with both numbers from 1. */
    internal fun lunarDate(month: Int, day: Int): String = LUNAR_MONTHS[month - 1] + "月" + lunarDay(day)

    private fun lunarYear(now: Date): String {
        val year = lunar(now).get(android.icu.util.Calendar.YEAR) - 1
        return "${STEMS[year % 10]}${BRANCHES[year % 12]}"
    }

    private fun zodiac(now: Date): String =
        ANIMALS[(lunar(now).get(android.icu.util.Calendar.YEAR) - 1) % 12].toString()

    private fun shichen(now: Date): String {
        val hour = Calendar.getInstance().apply { time = now }.get(Calendar.HOUR_OF_DAY)
        return "${BRANCHES[(hour + 1) / 2 % 12]}时"
    }

    /** The term that starts today, or the one we are in. */
    private fun solarTerm(now: Date): String {
        val endOfDay = Calendar.getInstance().apply {
            time = now
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
        }.timeInMillis
        return SOLAR_TERMS[floor(sunLongitude(endOfDay) / 15.0).toInt().mod(24)]
    }

    /** Apparent longitude of the sun in degrees, accurate to about 0.01° (Meeus, chapter 25). */
    private fun sunLongitude(millis: Long): Double {
        val t = (millis / 86_400_000.0 + 2_440_587.5 - 2_451_545.0) / 36_525.0
        val mean = 280.46646 + 36_000.76983 * t + 0.0003032 * t * t
        val anomaly = Math.toRadians(357.52911 + 35_999.05029 * t)
        val center = (1.914602 - 0.004817 * t) * sin(anomaly) + 0.019993 * sin(2 * anomaly) + 0.000289 * sin(3 * anomaly)
        val node = Math.toRadians(125.04 - 1_934.136 * t)
        return (mean + center - 0.00569 - 0.00478 * sin(node)).mod(360.0)
    }

    // endregion

    // region Countdowns

    private data class Target(val lunar: Boolean, val month: Int, val day: Int)

    /** The day of [Target] that stands for the last day of the month. */
    private const val LAST_DAY = 0

    private fun parseDays(spec: String): Target? {
        val match = DAYS.matchEntire(spec) ?: return null
        val (lunar, month, day) = match.destructured
        val isLunar = lunar.isNotEmpty()
        val m = month.toInt()
        val d = if (day == "last") LAST_DAY else day.toInt()
        if (m !in 1..12 || d > (if (isLunar) 30 else 31) || (d == LAST_DAY && day != "last")) return null
        return Target(isLunar, m, d)
    }

    @Volatile
    private var countdowns: Pair<Long, MutableMap<Target, Int>> = -1L to HashMap()

    private fun daysUntil(target: Target, now: Date): Int {
        val noon = Calendar.getInstance().apply {
            time = now
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = noon.timeInMillis
        synchronized(this) {
            if (countdowns.first != today) countdowns = today to HashMap()
            return countdowns.second.getOrPut(target) {
                // Lunar years have up to 385 days; February 29 can be eight years away.
                val limit = if (target.lunar) 800 else 3000
                (0..limit).firstOrNull { days ->
                    val day = (noon.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, days) }
                    matches(target, day)
                } ?: 0
            }
        }
    }

    private fun matches(target: Target, day: Calendar): Boolean {
        if (!target.lunar) {
            val dayOfMonth = if (target.day == LAST_DAY) day.getActualMaximum(Calendar.DAY_OF_MONTH) else target.day
            return day.get(Calendar.MONTH) + 1 == target.month && day.get(Calendar.DAY_OF_MONTH) == dayOfMonth
        }
        if (target.day == LAST_DAY) {
            val next = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            return matches(Target(true, target.month % 12 + 1, 1), next)
        }
        val calendar = lunar(day.time)
        return calendar.get(ChineseCalendar.IS_LEAP_MONTH) == 0 &&
            calendar.get(android.icu.util.Calendar.MONTH) + 1 == target.month &&
            calendar.get(android.icu.util.Calendar.DAY_OF_MONTH) == target.day
    }

    // endregion
}
