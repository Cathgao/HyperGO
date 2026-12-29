package com.eggfine.hypergo.alive

import android.graphics.Typeface
import java.io.File

/** What the characters of a text wallpaper are drawn with. */
internal class WordFont(val family: String, val file: File?, val weight: Int) {
    /** The strokes of the original, which are a pack of their own. */
    val isOriginal: Boolean get() = family == ORIGINAL

    /** The letters and numerals of the original come from the system, too. */
    fun typeface(): Typeface = file?.let { typeface(it, weight) }
        ?: Typeface.create(Typeface.create(if (isOriginal) null else family, Typeface.NORMAL), weight, false)

    companion object {
        const val ORIGINAL = "strokes"
        const val SANS = "sans-serif"

        /** The families of the system that may look different from each other. */
        val FAMILIES = listOf(SANS, "serif", "monospace", "cursive")

        fun isKnown(family: String) = family == ORIGINAL || family in FAMILIES

        fun typeface(file: File, weight: Int?): Typeface? = runCatching {
            val builder = Typeface.Builder(file)
            // A font without this axis ignores it.
            if (weight != null) builder.setFontVariationSettings("'wght' $weight")
            builder.build()
        }.getOrNull()
    }
}
