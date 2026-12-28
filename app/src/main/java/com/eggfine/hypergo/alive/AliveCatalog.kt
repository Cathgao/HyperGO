package com.eggfine.hypergo.alive

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** The three looks every wallpaper has. The order matches the scene data. */
enum class AliveScene { AOD, KEYGUARD, UNLOCKED }

enum class AliveSeries(@StringRes val title: Int) {
    FLOWER(R.string.alive_flower),
    PHOENIX(R.string.alive_phoenix),
    COSMIC(R.string.alive_cosmic),
    BUBBLE(R.string.alive_bubble),
    MUSIC(R.string.alive_music),
    PHOTO(R.string.alive_photo),
    WORD(R.string.alive_word)
}

data class AliveWallpaper(val series: AliveSeries, val variant: Int, @StringRes val name: Int) {
    val id: String = series.name.lowercase() + "_" + variant

    /** What has to be fetched first: a flower is a film, and the words take their characters apart by strokes. */
    val pack: AlivePack? get() = when (series) {
        AliveSeries.FLOWER -> AlivePack.flower(variant)
        AliveSeries.WORD -> AlivePack.STROKES
        else -> null
    }
}

object AliveCatalog {
    val all: List<AliveWallpaper> = buildList {
        series(AliveSeries.FLOWER, 1 to R.string.alive_flower_1, 2 to R.string.alive_flower_2,
            3 to R.string.alive_flower_3, 4 to R.string.alive_flower_4)
        series(AliveSeries.PHOENIX, 1 to R.string.alive_phoenix_1, 2 to R.string.alive_phoenix_2,
            3 to R.string.alive_phoenix_3, 4 to R.string.alive_phoenix_4, 5 to R.string.alive_phoenix_5)
        series(AliveSeries.COSMIC, 1 to R.string.alive_cosmic_1, 3 to R.string.alive_cosmic_3,
            4 to R.string.alive_cosmic_4, 6 to R.string.alive_cosmic_6, 7 to R.string.alive_cosmic_7,
            8 to R.string.alive_cosmic_8, 9 to R.string.alive_cosmic_9, 10 to R.string.alive_cosmic_10,
            11 to R.string.alive_cosmic_11, 12 to R.string.alive_cosmic_12, 13 to R.string.alive_cosmic_13,
            14 to R.string.alive_cosmic_14, 15 to R.string.alive_cosmic_15)
        series(AliveSeries.BUBBLE, 1 to R.string.alive_bubble_1, 2 to R.string.alive_bubble_2,
            3 to R.string.alive_bubble_3, 4 to R.string.alive_bubble_4, 5 to R.string.alive_bubble_5)
        series(AliveSeries.MUSIC, 1 to R.string.alive_music_1, 2 to R.string.alive_music_2)
        series(AliveSeries.PHOTO, 1 to R.string.alive_photo)
        series(AliveSeries.WORD, 1 to R.string.alive_word)
    }

    val default: AliveWallpaper = all.first { it.series == AliveSeries.COSMIC }

    fun find(id: String?): AliveWallpaper = all.firstOrNull { it.id == id } ?: default

    fun of(series: AliveSeries): List<AliveWallpaper> = all.filter { it.series == series }

    private fun MutableList<AliveWallpaper>.series(series: AliveSeries, vararg items: Pair<Int, Int>) {
        items.forEach { (variant, name) -> add(AliveWallpaper(series, variant, name)) }
    }
}
