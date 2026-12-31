package com.eggfine.hypergo.hook.core

/** How the progress of the song is drawn in the media card. */
object MediaProgress {
    const val SYSTEM = 0

    /** A thin line with a small dot. */
    const val LINE = 1

    /** The played part runs in waves while the music plays. */
    const val WAVE = 2

    fun clean(raw: Int): Int = if (raw in SYSTEM..WAVE) raw else SYSTEM
}
