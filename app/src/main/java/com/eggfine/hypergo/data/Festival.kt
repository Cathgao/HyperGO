package com.eggfine.hypergo.data

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import java.time.LocalDate
import java.time.Month

/** Days on which the app dresses up. */
enum class Festival(@StringRes val greetingRes: Int) {
    CHRISTMAS_EVE(R.string.festive_eve),
    CHRISTMAS(R.string.festive_christmas);

    companion object {
        /** What is celebrated on [date], by the clock of the phone. */
        fun on(date: LocalDate): Festival? = when {
            date.month != Month.DECEMBER -> null
            date.dayOfMonth == 24 -> CHRISTMAS_EVE
            date.dayOfMonth in 25..26 -> CHRISTMAS
            else -> null
        }
    }
}
