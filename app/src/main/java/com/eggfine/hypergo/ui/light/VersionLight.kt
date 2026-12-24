package com.eggfine.hypergo.ui.light

import android.graphics.RuntimeShader
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.ui.VersionHistory
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow

/**
 * What tapping the version number does: each tap lights one edge of the logo, and the seventh opens
 * it. The digits of the version come out, and turn into those of an older version on a swipe.
 *
 * Outside the light this only holds the state of the menu, which Material 3 shows in its own way.
 */
@Stable
class VersionLight {
    var taps by mutableIntStateOf(0)
        private set
    var isOpen by mutableStateOf(false)
        private set

    /** Index in [VersionHistory.releases]; the newest one is last. */
    var selected by mutableIntStateOf(VersionHistory.releases.lastIndex)
        private set

    private var place = LightPlace.PAGE

    private var lit = 0f
    private var flash = 0f
    private var open = 0f
    private var kick = 0f
    private var kickSpeed = 0f
    private val pop = FloatArray(3)
    private val popSpeed = FloatArray(3)
    private var turnFrom = selected
    private var turnTo = selected
    private var turn = 1f
    private val tilt = FloatArray(2)
    private val wantedTilt = FloatArray(2)
    private var drag = 0f
    private var isHeld = false

    /** Whether there is anything to draw besides the plain logo. */
    internal val isVisible: Boolean
        get() = isOpen || taps > 0 || lit > 0f || open > 0f || abs(kick) > 0.001f || pop.any { it > 0f }

    /** Whether something moves apart from the light itself. */
    internal val isBusy: Boolean
        get() = isVisible && !(isOpen && open >= 1f && turn >= 1f && !isHeld && abs(drag) < 0.001f && pop.all { abs(it - 1f) < 0.002f })

    internal fun showOn(place: LightPlace) {
        this.place = place
    }

    /** Returns true when this tap opened the menu. */
    fun tap(): Boolean {
        if (isOpen) return false
        taps++
        flash = min(1f, 0.25f + taps * 0.12f)
        kickSpeed += 0.9f + taps * 0.12f
        if (taps >= TAPS_TO_OPEN) isOpen = true
        return isOpen
    }

    /** Puts out one edge after the taps stopped. */
    fun fade() {
        if (!isOpen && taps > 0) taps--
    }

    fun close() {
        isOpen = false
        taps = 0
        selected = VersionHistory.releases.lastIndex
        wantedTilt.fill(0f)
    }

    fun canTurn(by: Int): Boolean = selected + by in VersionHistory.releases.indices

    /** Goes to an older or newer version; returns false at either end. */
    fun turn(by: Int): Boolean {
        if (!canTurn(by)) return false
        selected += by
        return true
    }

    /** The finger is at [x] and [y], as parts of the picture. The digits lean towards it. */
    fun lean(x: Float, y: Float) {
        wantedTilt[0] = (x - 0.5f) * 0.022f
        wantedTilt[1] = (y - 0.4f) * 0.016f
    }

    fun hold(moved: Float) {
        isHeld = true
        drag = moved * 0.35f
    }

    fun letGo() {
        isHeld = false
        wantedTilt.fill(0f)
    }

    /** Jumps to where everything ends up, for phones with animations turned off. */
    internal fun settle() {
        lit = if (isOpen) EDGES else min(EDGES, taps.toFloat())
        flash = 0f
        open = if (isOpen) 1f else 0f
        kick = OPEN_KICK * open
        kickSpeed = 0f
        pop.fill(open)
        popSpeed.fill(0f)
        turnFrom = selected
        turnTo = selected
        turn = 1f
        tilt.fill(0f)
        drag = 0f
    }

    internal fun advance(seconds: Float) {
        if (!isVisible) return
        val dt = min(seconds, 0.04f)
        val edges = if (isOpen) EDGES else min(EDGES, taps.toFloat())
        lit = if (abs(edges - lit) < 0.03f) edges else lit + (edges - lit) * min(1f, dt * 13f)
        flash = (flash - dt * 1.6f).coerceAtLeast(0f)
        if (isOpen) {
            open = (open + dt / 0.80f).coerceAtMost(1f)
        } else if (pop[0] < 0.35f) {
            // The digits go first, then the logo closes behind them.
            open = (open - dt / 0.50f).coerceAtLeast(0f)
        }
        if (isOpen || open > 0.02f) {
            kick = OPEN_KICK * open * open * (1.6f - 0.6f * open)
            kickSpeed = 0f
        } else {
            kickSpeed += (-240f * kick - 15f * kickSpeed) * dt
            kick += kickSpeed * dt
            if (taps == 0 && abs(kick) < 0.001f && abs(kickSpeed) < 0.01f) kick = 0f
        }
        for (i in pop.indices) {
            val goal = if (isOpen && open > 0.10f + 0.09f * i) 1f else 0f
            val pull = if (goal > 0f) 120f else 200f
            val brake = if (goal > 0f) 14f else 28f
            popSpeed[i] += ((goal - pop[i]) * pull - popSpeed[i] * brake) * dt
            pop[i] = (pop[i] + popSpeed[i] * dt).coerceAtLeast(0f)
            if (goal == 0f && pop[i] < 0.004f) {
                pop[i] = 0f
                popSpeed[i] = 0f
            }
        }
        if (turn < 1f) {
            turn = min(1f, turn + dt / 0.55f)
        } else if (turnTo != selected) {
            turnFrom = turnTo
            turnTo = selected
            turn = 0f
        }
        if (!isHeld) drag *= exp(-dt * 12f)
        for (i in tilt.indices) tilt[i] += (wantedTilt[i] - tilt[i]) * min(1f, dt * 5f)
    }

    internal fun apply(shader: RuntimeShader, look: LightLook) {
        val effect = look.effect
        val isDark = look.isDark
        val turned = 1f - (1f - turn).pow(3)
        val from = VersionHistory.releases[turnFrom]
        val to = VersionHistory.releases[turnTo]
        shader.setFloatUniform("uLit", lit)
        shader.setFloatUniform("uFlash", flash)
        shader.setFloatUniform("uOpen", open)
        shader.setFloatUniform("uKick", kick)
        shader.setFloatUniform("uPop", pop)
        shader.setFloatUniform("uTilt", tilt[0] + drag, tilt[1])
        shader.setFloatUniform("uFrom", from.digits)
        shader.setFloatUniform("uTo", to.digits)
        shader.setFloatUniform("uTurn", turned)
        when (place) {
            LightPlace.PAGE -> shader.setFloatUniform("uSet", 0.505f, 0.572f, 0.925f, 0.43f)
            LightPlace.CARD -> shader.setFloatUniform("uSet", 0.505f, 0.287f, 0.90f, 0.40f)
        }
        shader.setFloatUniform(
            "uEdge",
            when {
                look.edge != null -> look.edge
                effect == LightEffect.FLOW -> color(0x2FD8F0)
                isDark -> color(0x25C8E8)
                else -> color(0x17B2D6)
            }
        )
        if (isDark && open > 0f) {
            // The digits stand lower than the logo, so the light may reach further down.
            val (end, fade) = when {
                place == LightPlace.PAGE -> 0.86f to 1.10f
                else -> 0.60f to 0.90f
            }
            val (startEnd, startFade) = when {
                place == LightPlace.PAGE -> 0.50f to 0.78f
                effect == LightEffect.REFRACTION -> 0.30f to 0.52f
                else -> 0.24f to 0.40f
            }
            shader.setFloatUniform(
                "uQuiet",
                -2f,
                -1f,
                startEnd + (end - startEnd) * open,
                startFade + (fade - startFade) * open
            )
        }
        if (effect == LightEffect.REFRACTION && open > 0f) {
            val logo = VersionHistory.palette(VersionHistory.releases.lastIndex, isDark)
            val old = VersionHistory.palette(turnFrom, isDark)
            val new = VersionHistory.palette(turnTo, isDark)
            // The logo keeps the colours of a light of the user, the digits have those of their version.
            for (name in listOf("uNear", "uSkyNear")) {
                shader.setFloatUniform(name, mix(look.value(name) ?: logo.first, mix(old.first, new.first, turned), open))
            }
            for (name in listOf("uFar", "uSkyFar")) {
                shader.setFloatUniform(name, mix(look.value(name) ?: logo.second, mix(old.second, new.second, turned), open))
            }
        }
    }

    private fun mix(a: FloatArray, b: FloatArray, part: Float) = FloatArray(a.size) { a[it] + (b[it] - a[it]) * part }

    companion object {
        const val TAPS_TO_OPEN = 7
        private const val EDGES = 6f
        private const val OPEN_KICK = 4f
    }
}
