package com.eggfine.hypergo.ui.screens.statusbar

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.SegmentTokens.Content
import com.eggfine.hypergo.ui.catalog.half
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Puts into words what the segments of a custom text show. Their code is only for those who open it. */
internal class SegmentNames(
    private val locale: Locale,
    private val dayText: (MonthDay) -> String,
    private val str: (Int, Array<out Any>) -> String
) {
    /** What [text] shows, like "Date and weekday". Words without a token are their own name. */
    fun nameOf(text: String): String {
        if (text.isBlank()) return str(R.string.segment_empty)
        val names = SegmentTokens.contentOf(text).map(::nameOf).distinct().ifEmpty {
            // Nothing in it changes, so any time will do.
            return if (hasUnclosedToken(text)) str(R.string.segment_unknown) else SegmentTokens.render(text, Date(0L), locale, null).trim()
        }
        if (names.size == 1) return names.single()
        val later = names.drop(1).map(::insideASentence)
        return str(R.string.segment_names_and, (names.take(1) + later.dropLast(1)).joinToString(str(R.string.list_separator)), later.last())
    }

    /** How the segment at [index] looks, `null` if it is like the text around it. */
    fun styleOf(text: SegmentText, index: Int): String? {
        val segment = text.segments[index]
        return listOfNotNull(
            str(R.string.segment_line, 1 + text.segments.take(index).count { it.lineBreak }).takeIf { text.lineCount > 1 },
            segment.sizeSp.takeIf { it > 0f }?.let { str(R.string.segment_size, half(it).toString().removeSuffix(".0")) },
            when (val weight = segment.weight) {
                0 -> null
                in BOLD..1000 -> str(R.string.segment_bold)
                else -> "${str(R.string.segment_weight)} $weight"
            },
            str(R.string.segment_own_color).takeIf { segment.color != null },
            str(R.string.segment_background).takeIf { segment.backgroundColor != null }
        ).ifEmpty { null }?.let { (it.take(1) + it.drop(1).map(::insideASentence)).joinToString(str(R.string.list_separator)) }
    }

    private fun nameOf(content: Content): String = when (content) {
        is Content.Named -> str(NAMED.getValue(content.token))
        is Content.Field -> str(FIELDS[SegmentTokens.DATE_FIELDS.indexOf(content.letters)])
        is Content.Days -> nameOf(content)
        Content.Invalid -> str(R.string.segment_unknown)
    }

    private fun nameOf(days: Content.Days): String {
        HOLIDAYS[days]?.let { return str(it) }
        if (days.day == 0) return str(R.string.token_days)
        if (days.isLunar) return str(R.string.token_days_until_lunar, "${days.month}/${days.day}")
        // Nothing stops anyone from counting down to June 31.
        val day = runCatching { MonthDay.of(days.month, days.day) }.getOrNull() ?: return str(R.string.token_days)
        return str(R.string.token_days_until, dayText(day))
    }

    /** The names start with a capital letter. English and French write it only at the start, German keeps it, others have none. */
    private fun insideASentence(name: String): String =
        if (locale.language in setOf("en", "fr") && name.getOrNull(1)?.isLowerCase() == true) name.replaceFirstChar { it.lowercase(locale) } else name

    private fun str(@StringRes id: Int, vararg values: Any): String = str.invoke(id, values)

    internal companion object {
        /** From here on the system draws its bold. */
        private const val BOLD = 600

        private val NAMED = mapOf(
            SegmentTokens.LUNAR to R.string.token_lunar,
            SegmentTokens.LUNAR_DAY to R.string.token_lunar_day,
            SegmentTokens.LUNAR_YEAR to R.string.token_lunar_year,
            SegmentTokens.ZODIAC to R.string.token_zodiac,
            SegmentTokens.SOLAR_TERM to R.string.token_solar_term,
            SegmentTokens.SHICHEN to R.string.token_shichen,
            SegmentTokens.BATTERY to R.string.token_battery,
            SegmentTokens.TEMPERATURE to R.string.token_temperature,
            SegmentTokens.POWER to R.string.token_power,
            SegmentTokens.CURRENT to R.string.token_current,
            SegmentTokens.VOLTAGE to R.string.token_voltage,
            SegmentTokens.WEATHER to R.string.token_weather,
            SegmentTokens.WEATHER_TEMPERATURE to R.string.token_weather_temperature,
            SegmentTokens.WEATHER_HIGH to R.string.token_weather_high,
            SegmentTokens.WEATHER_LOW to R.string.token_weather_low
        )

        /** In the order of [SegmentTokens.DATE_FIELDS]. */
        private val FIELDS = listOf(
            R.string.token_time, R.string.token_seconds, R.string.token_period, R.string.token_date,
            R.string.token_weekday, R.string.token_day_of_year, R.string.token_week, R.string.token_time_zone
        )

        private val HOLIDAYS = mapOf(
            Content.Days(isLunar = true, 1, 1) to R.string.token_days_spring_festival,
            Content.Days(isLunar = true, 8, 15) to R.string.token_days_mid_autumn,
            Content.Days(isLunar = true, 12, 0) to R.string.token_days_new_year_eve,
            Content.Days(isLunar = false, 10, 1) to R.string.token_days_national_day,
            Content.Days(isLunar = false, 1, 1) to R.string.token_days_new_year
        )

        fun of(resources: Resources, locale: Locale) = SegmentNames(
            locale,
            dayText = { it.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMd"), locale)) },
            str = { id, values -> resources.getString(id, *values) }
        )
    }
}

@Composable
internal fun rememberSegmentNames(): SegmentNames {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(resources, locale) { SegmentNames.of(resources, locale) }
}
