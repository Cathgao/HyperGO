package com.eggfine.hypergo.hook.core

import java.util.Locale

/** A network speed as the status bar and its preview write it: the number and its unit. */
internal object NetSpeedText {

    fun of(bytesPerSec: Long, unitStyle: Int): Pair<String, String> {
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        val (number, letter) = when {
            gb >= 1.0 -> format("%.1f", gb) to "G"
            mb >= 10.0 -> format("%.1f", mb) to "M"
            mb >= 1.0 -> format("%.2f", mb) to "M"
            kb >= 100.0 -> format("%.0f", kb) to "K"
            else -> format("%.1f", kb) to "K"
        }
        return number to when (unitStyle) {
            1 -> letter
            2 -> "${letter}B"
            3 -> "${letter}B/s"
            4 -> ""
            else -> "$letter/s"
        }
    }

    fun compact(bytesPerSec: Long, unitStyle: Int): String = of(bytesPerSec, unitStyle).let { (number, unit) -> number + unit }

    /** With an arrow for upload or download. */
    fun directional(bytesPerSec: Long, arrow: String, unitStyle: Int, arrowLast: Boolean): String {
        val speed = compact(bytesPerSec, unitStyle)
        return if (arrowLast) "$speed$arrow" else "$arrow$speed"
    }

    /** Size of the number, or of the upper line. */
    fun upperSp(style: NetworkSpeedStyle): Float = when (style) {
        NetworkSpeedStyle.SINGLE_LINE -> 11.0f
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 8.8f
    }

    /** Size of the unit, or of the lower line. */
    fun lowerSp(style: NetworkSpeedStyle): Float = when (style) {
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 6.8f
    }

    private fun format(pattern: String, value: Double) = String.format(Locale.US, pattern, value)
}
