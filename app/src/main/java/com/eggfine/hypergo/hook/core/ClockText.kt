package com.eggfine.hypergo.hook.core

/** What the status bar clock shows with [sb], for places where the system clock itself is not used. */
fun clockText(sb: StatusBarConfig, is24Hour: Boolean): SegmentText {
    if (sb.clockEnabled && sb.clockSegmentsEnabled && sb.clockSegmentText.segments.isNotEmpty()) return sb.clockSegmentText
    val pattern = when {
        !sb.clockEnabled -> if (is24Hour) "HH:mm" else "h:mm"
        sb.clockGeekMode && sb.clockPatternStatusBar.isNotBlank() -> sb.clockPatternStatusBar.replace("\\n", "\n")
        else -> quickClockPattern(sb, is24Hour)
    }
    val lines = pattern.split('\n').filter { it.isNotBlank() }
    return SegmentText(
        segments = lines.mapIndexed { index, line ->
            TextSegment(
                text = "{$line}",
                sizeSp = if (sb.clockEnabled && sb.clockCustomSizeSp >= 1f) sb.clockCustomSizeSp else 0f,
                lineBreak = index < lines.lastIndex
            )
        },
        align = if (sb.clockEnabled) sb.clockAlignMode else 0,
        lineSpacing = if (sb.clockEnabled) sb.clockLineSpacing else 1f
    )
}

/** The clock without its segments, for when all they show is weather that nobody knows: there is always a time. */
internal fun plainClockText(sb: StatusBarConfig, is24Hour: Boolean): SegmentText = clockText(sb.copy(clockSegmentsEnabled = false), is24Hour)

internal fun quickClockPattern(sb: StatusBarConfig, is24Hour: Boolean): String {
    val hour = when {
        is24Hour && sb.clockLeadingZero -> "HH"
        is24Hour -> "H"
        sb.clockLeadingZero -> "hh"
        else -> "h"
    }
    val seconds = if (sb.clockShowSeconds) ":ss" else ""
    val period = if (!is24Hour && sb.clockShowAmPm) " a" else ""
    return "$hour:mm$seconds$period"
}

/** Independent of the small clock's segment text, padding and font size. Empty keeps SystemUI's text. */
internal fun StatusBarConfig.shadeTimePattern(is24Hour: Boolean): String = when {
    !clockEnabled -> ""
    clockGeekMode -> clockPatternBig
    clockShowSeconds || clockLeadingZero || clockShowAmPm -> quickClockPattern(this, is24Hour)
    else -> ""
}

internal val StatusBarConfig.shadeDatePattern: String
    get() = when {
        centerShadeClock && centerShadeDatePattern.isNotBlank() -> centerShadeDatePattern
        clockEnabled && clockGeekMode -> clockPatternDate
        else -> ""
    }
