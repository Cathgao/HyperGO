package com.eggfine.hypergo.ui.tribute

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** What can be tried out. The title says what happens, [more] how or with what. */
internal enum class Ask(@StringRes val title: Int, @StringRes val more: Int, val make: (Craft) -> Trick) {
    NOTE(R.string.fly_age_note, R.string.fly_age_note_more, ::NoteTrick),
    SWITCHES(R.string.fly_age_switches, R.string.fly_age_switches_more, ::SwitchesTrick),
    WAKE(R.string.fly_age_wake, R.string.fly_age_wake_more, ::WakeTrick),
    SMART_BAR(R.string.fly_age_bar, R.string.fly_age_bar_more, ::SmartBarTrick),
    UNLOCK(R.string.fly_age_unlock, R.string.fly_age_unlock_more, ::UnlockTrick),
    HOVER(R.string.fly_age_hover, R.string.fly_age_hover_more, ::HoverTrick),
    SHADE(R.string.fly_age_shade, R.string.fly_age_shade_more, ::ShadeTrick),
    ICONS(R.string.fly_age_icons, R.string.fly_age_icons_more, ::IconsTrick),
    M_BACK(R.string.fly_age_mback, R.string.fly_age_mback_more, ::MBackTrick),
    PRESS(R.string.fly_age_press, R.string.fly_age_press_more, ::PressTrick),
    LIFT(R.string.fly_age_lift, R.string.fly_age_lift_more, ::LiftTrick),
    CARDS(R.string.fly_age_cards, R.string.fly_age_cards_more, ::CardsTrick),
    INDEX(R.string.fly_age_index, R.string.fly_age_index_more, ::IndexTrick),
    NIGHT(R.string.fly_age_night, R.string.fly_age_night_more, ::NightTrick),
    FACES(R.string.fly_age_faces, R.string.fly_age_faces_more, ::FaceTrick),
    ALIVE(R.string.fly_age_alive, R.string.fly_age_alive_more, ::AliveTrick),
    TORCH(R.string.fly_age_torch, R.string.fly_age_torch_more, ::TorchTrick),
    CORNER(R.string.fly_age_corner, R.string.fly_age_corner_more, ::CornerTrick),
    FLOAT(R.string.fly_age_float, R.string.fly_age_float_more, ::FloatTrick),
    WIDEN(R.string.fly_age_widen, R.string.fly_age_widen_more, ::WidenTrick),
    PRINT(R.string.fly_age_print, R.string.fly_age_print_more, ::PrintTrick),
    PINCH(R.string.fly_age_pinch, R.string.fly_age_pinch_more, ::PinchTrick),
    CIRCLE(R.string.fly_age_circle, R.string.fly_age_circle_more, ::CircleTrick),
    AURA(R.string.fly_age_aura, R.string.fly_age_aura_more, ::AuraTrick),
    DROP(R.string.fly_age_drop, R.string.fly_age_drop_more, ::DropTrick)
}

/**
 * One generation of Flyme. [mark] is the numeral of its opening, null for the one that had none, and [word] what its
 * makers called its idea, where they did. [era] is how it looked, [wallpaper] the Alive one behind it: there was none
 * before Flyme 8. [from] and [to] are the colours it is remembered in, and [tone] how
 * its phones rang.
 */
internal class Age(
    val name: String, val year: Int, val mark: String?, @StringRes val word: Int?, val era: Era, val wallpaper: String?,
    val from: Int, val to: Int, val tone: Tone, vararg val asks: Ask
) {
    val aios get() = name.startsWith("Flyme AIOS")
}

internal val AGES = listOf(
    Age("Flyme 1", 2012, "1", R.string.fly_age_word_1, Eras.one, null, 0xFF0A1246.toInt(), 0xFF2A8CAC.toInt(), Tone.CRYSTAL, Ask.NOTE, Ask.SWITCHES),
    Age("Flyme 2", 2012, "2", R.string.fly_age_word_2, Eras.two, null, 0xFF1B469E.toInt(), 0xFF7DB4EA.toInt(), Tone.DREAM, Ask.WAKE, Ask.SMART_BAR),
    Age("Flyme 3", 2013, "3", R.string.fly_age_word_3, Eras.three, null, 0xFF1A2F52.toInt(), 0xFF3D8C62.toInt(), Tone.DREAM, Ask.UNLOCK, Ask.HOVER),
    Age("Flyme 4", 2014, "4", null, Eras.four, null, 0xFF064C4C.toInt(), 0xFF0E9A62.toInt(), Tone.DREAM, Ask.SHADE, Ask.ICONS),
    Age("Flyme 5", 2015, "5", null, Eras.five, null, 0xFF0F4688.toInt(), 0xFF46A2DC.toInt(), Tone.FLYME, Ask.M_BACK, Ask.PRESS),
    Age("Flyme 6", 2016, "6", null, Eras.six, null, 0xFF3A44D8.toInt(), 0xFF28D0B4.toInt(), Tone.FLYME, Ask.LIFT, Ask.CARDS),
    Age("Flyme 7", 2018, "7", R.string.fly_age_word_7, Eras.seven, null, 0xFF0C1A1C.toInt(), 0xFF24687C.toInt(), Tone.FLYME, Ask.INDEX, Ask.NIGHT, Ask.FACES),
    Age("Flyme 8", 2019, "8", R.string.fly_age_word_8, Eras.eight, "bubble_1", 0xFF1E7BFF.toInt(), 0xFF36D5F7.toInt(), Tone.AWAITED, Ask.ALIVE, Ask.TORCH, Ask.CORNER),
    Age("Flyme 9", 2021, "9", null, Eras.nine, "bubble_4", 0xFFE0456F.toInt(), 0xFFFFA08A.toInt(), Tone.AWAITED, Ask.FLOAT, Ask.WIDEN),
    Age("Flyme 10", 2023, "10", null, Eras.nine, "cosmic_10", 0xFF7C84A8.toInt(), 0xFF5A78BE.toInt(), Tone.PIANO, Ask.PRINT, Ask.PINCH),
    Age("Flyme AIOS", 2024, null, null, Eras.nine, "cosmic_14", 0xFF2A1070.toInt(), 0xFF8A5CFF.toInt(), Tone.PASSION, Ask.CIRCLE),
    Age("Flyme AIOS 2", 2025, "2", null, Eras.nine, "music_1", 0xFFE8241A.toInt(), 0xFFFF9A0E.toInt(), Tone.PASSION, Ask.AURA, Ask.DROP)
)

/** Where the story is. It plays by itself, and every touch may lead it elsewhere. */
internal sealed interface Cue {
    /** The dot, alone in the dark. */
    data object Dot : Cue
    data class Open(val age: Int) : Cue
    data class Try(val age: Int, val step: Int) : Cue
    /** The generations run back to the first. */
    data object Back : Cue
    data object Rest : Cue

    fun next(): Cue = when (this) {
        Dot, Rest -> Open(0)
        is Open -> Try(age, 0)
        is Try -> if (step < AGES[age].asks.lastIndex) Try(age, step + 1) else if (age < AGES.lastIndex) Open(age + 1) else Back
        Back -> Rest
    }

    /** The one before, for a swipe back. A generation starts again before it gives way to the last one. */
    fun previous(): Cue = when (this) {
        Dot, Rest, Back -> this
        is Open -> Open((age - 1).coerceAtLeast(0))
        is Try -> if (step > 0) Try(age, step - 1) else Open((age - 1).coerceAtLeast(0))
    }
}

/** The number under a finger on the index of generations, whose middle is at [middle]. */
internal fun ageAt(y: Float, middle: Float, pitch: Float): Int =
    kotlin.math.floor((y - middle) / pitch + AGES.size / 2f).toInt().coerceIn(AGES.indices)
