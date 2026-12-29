package com.eggfine.hypergo.hook.core

import android.graphics.Typeface
import java.io.File

/** The font in [file] with the settings [axes] such as `'wght' 400`, or else with [weight]. */
internal fun typefaceOf(file: File?, weight: Int, axes: String?): Typeface? {
    if (file == null || !file.canRead()) return null
    return runCatching {
        val builder = Typeface.Builder(file)
        if (!axes.isNullOrBlank()) builder.setFontVariationSettings(axes)
        else if (weight >= 100) builder.setFontVariationSettings("'wght' $weight")
        builder.build()
    }.getOrNull() ?: runCatching {
        val base = Typeface.createFromFile(file)
        if (weight >= 100) Typeface.create(base, weight, false) else base
    }.getOrNull()
}
