package com.eggfine.hypergo.ui.light

import kotlin.math.cos
import kotlin.math.sin

/**
 * The Christmas tree the arrows turn into, measured like everything in [LightShaders].
 * In its own space it still points to the right: x goes from the foot to the star.
 */
internal class TreeShape(
    /** Centre and size. */
    val at: FloatArray,
    /** 0 while it is still arrows, a quarter turn when it stands. */
    val spin: Float,
    /** Tip, length of the arms and half their width, from the bottom to the top. */
    val tiers: List<FloatArray>,
    /** How much of the logo is around it; turned up, that is a bowl. */
    val logo: Float,
    val shown: Float
) {
    private val c = cos(spin)
    private val s = sin(spin)
    val size: Float get() = at[2]

    /** How far it has risen, from 0 to 1. */
    val risen: Float get() = s

    fun x(px: Float, py: Float): Float = at[0] + (c * px + s * py) * at[2]
    fun y(px: Float, py: Float): Float = at[1] + (c * py - s * px) * at[2]

    /** Calls [use] with the place of each light, its layer and whether it is at the end of an arm. */
    inline fun forEachLamp(use: (index: Int, x: Float, y: Float, layer: Int, isEnd: Boolean) -> Unit) {
        var index = 0
        tiers.forEachIndexed { layer, (tip, length) ->
            for (part in if (layer == 2) TOP_LAMPS else LAMPS) for (side in SIDES) {
                use(index++, x(tip - length * part, side * length * part), y(tip - length * part, side * length * part), layer, part == 1f)
            }
        }
    }

    /** Where the star is. */
    val starX: Float get() = tiers[2].let { it[0] + it[2] * 1.4f + 0.062f }

    /**
     * The way down on one [side], -1 or 1: points along the upper edge of the arms that stick out, as x and y.
     */
    fun slope(side: Float): List<FloatArray> = buildList {
        for (layer in 2 downTo 0) {
            val (tip, length, width) = tiers[layer]
            for (part in floatArrayOf(if (layer == 2) 0.1f else 0.85f, 1.05f)) {
                val px = tip - length * part + width * 0.72f
                val py = side * (length * part + width * 0.72f)
                add(floatArrayOf(x(px, py), y(px, py)))
            }
        }
    }

    companion object {
        private val SIDES = floatArrayOf(-1f, 1f)
        private val LAMPS = floatArrayOf(0.5f, 1f)
        private val TOP_LAMPS = floatArrayOf(1f)

        /** The arrows of the status or of the logo, and the tree that each of them becomes. */
        fun tiers(isLogo: Boolean, isRaised: Boolean): List<FloatArray> = when {
            isLogo && isRaised -> listOf(floatArrayOf(0.03f, 0.185f, 0.037f), floatArrayOf(0.17f, 0.145f, 0.037f), floatArrayOf(0.30f, 0.10f, 0.037f))
            isLogo -> listOf(floatArrayOf(0.08f, 0.17f, 0.052f), floatArrayOf(0.31f, 0.17f, 0.052f), floatArrayOf(0.31f, 0.17f, 0.052f))
            isRaised -> listOf(floatArrayOf(-0.06f, 0.24f, 0.048f), floatArrayOf(0.105f, 0.19f, 0.048f), floatArrayOf(0.27f, 0.135f, 0.048f))
            else -> listOf(floatArrayOf(-0.055f, 0.17f, 0.066f), floatArrayOf(0.175f, 0.17f, 0.066f), floatArrayOf(0.175f, 0.17f, 0.066f))
        }
    }
}
