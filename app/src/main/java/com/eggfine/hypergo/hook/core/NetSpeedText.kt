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

    private fun format(pattern: String, value: Double) = String.format(Locale.US, pattern, value)
}
