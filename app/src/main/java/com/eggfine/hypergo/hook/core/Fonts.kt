package com.eggfine.hypergo.hook.core

import android.graphics.Typeface
import java.io.File

/** Where HyperOS keeps its fonts, of which the first one there is counts. The preview has to look in the same places as the status bar. */
internal object SystemFontPaths {
    val MI_SANS = listOf(
        "/system/fonts/MiSansVF.ttf",
        "/product/fonts/MiSansVF.ttf",
        "/system/fonts/MiSans-VF.ttf",
        "/system/fonts/MiLanProVF.ttf",
        "/system/fonts/RobotoFlex-Regular.ttf"
    )
    val MI_SANS_CONDENSED = listOf(
        "/product/fonts/MiSansCondensed2T.ttf",
        "/system/fonts/MiSansCondensed2T.ttf"
    )
    val ROBOTO_FLEX = listOf(
        "/system/fonts/RobotoFlex-Regular.ttf",
        "/product/fonts/RobotoFlex-Regular.ttf"
    )
    val MI_SANS_ROUNDED = listOf(
        "/product/fonts/MiSansRoundedF.ttf",
        "/system/fonts/MiSansRoundedF.ttf"
    )
}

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
