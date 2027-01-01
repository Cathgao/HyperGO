package com.eggfine.hypergo.hook.core

import kotlin.math.roundToInt

/**
 * [color] on a dark background, [onLight] on a light one, and a mix of both while the background changes over.
 * [light] goes from 0 to 1. Without [onLight] the colour is the same everywhere.
 */
internal fun colorOn(light: Float, color: Int, onLight: Int?): Int {
    if (onLight == null || !(light > 0f)) return color
    if (light >= 1f) return onLight
    var mixed = 0
    for (shift in 0..24 step 8) {
        val from = color ushr shift and 0xFF
        val to = onLight ushr shift and 0xFF
        mixed = mixed or ((from + (to - from) * light).roundToInt() shl shift)
    }
    return mixed
}
