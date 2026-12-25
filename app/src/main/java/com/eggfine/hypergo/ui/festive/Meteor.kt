package com.eggfine.hypergo.ui.festive

import kotlin.math.min
import kotlin.math.sin

/** All distances in dp. The same head and tail drive rendering and hit testing. */
internal class Meteor(private val index: Int, private val winter: Boolean) {
    var x = 0f
        private set
    var y = 0f
        private set
    var brightness = 0f
        private set
    val vx = if (winter) 54f else 69f
    val vy = if (winter) -54f else -38f
    var wishAt = -10f
        private set
    var wishX = 0f
        private set
    var wishY = 0f
        private set

    fun move(width: Float, height: Float, time: Float) {
        val h = min(height, 330f)
        val t = (time * (.225f + index * .027f) + index * .349f) % 1f
        x = width * (1.03f - t * .55f)
        y = h * (.16f + t * .68f + (index - 1) * .075f)
        brightness = sin(t * Math.PI.toFloat())
    }

    fun hit(px: Float, py: Float): Boolean {
        if (brightness < .15f) return false
        val ax = px - x
        val ay = py - y
        val t = ((ax * vx + ay * vy) / (vx * vx + vy * vy)).coerceIn(0f, .78f)
        val dx = ax - t * vx
        val dy = ay - t * vy
        return dx * dx + dy * dy <= 24f * 24f
    }

    fun wish(time: Float) {
        wishAt = time
        wishX = x
        wishY = y
    }
}
