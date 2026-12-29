package com.eggfine.hypergo.ui.catalog

import kotlin.math.roundToInt

/** The nearest half, for sliders that move in steps of 0.5. */
internal fun half(value: Float): Float = (value * 2f).roundToInt() / 2f

/** The nearest ten, for sliders that move in steps of 10. */
internal fun tens(value: Float): Int = (value / 10f).roundToInt() * 10
