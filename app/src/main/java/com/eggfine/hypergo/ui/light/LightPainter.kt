package com.eggfine.hypergo.ui.light

import android.graphics.RuntimeShader
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.eggfine.hypergo.data.LightEffect
import kotlin.math.cos
import kotlin.math.sin

/** Draws one effect and blends from one [LightLook] into the next. */
@Stable
internal class LightPainter(look: LightLook) {
    private val effect = look.effect
    private val stateShader = RuntimeShader(
        when (effect) {
            LightEffect.REFRACTION -> if (look.isFestive) LightShaders.REFRACT_FESTIVE else LightShaders.REFRACT_STATE
            LightEffect.FLOW -> if (look.isFestive) LightShaders.FLOW_FESTIVE else LightShaders.FLOW_STATE
        }
    )
    private val stateBrush = ShaderBrush(stateShader)

    // Only needed once the version number is tapped.
    private val versionShader by lazy(LazyThreadSafetyMode.NONE) {
        RuntimeShader(
            when (effect) {
                LightEffect.REFRACTION -> LightShaders.REFRACT_VERSION
                LightEffect.FLOW -> LightShaders.FLOW_VERSION
            }
        ).apply { setFloatUniform("uSpin", 1f, 0f) }
    }
    private val versionBrush by lazy(LazyThreadSafetyMode.NONE) { ShaderBrush(versionShader) }

    private val names = look.names
    private var from = look.values
    private var to = look
    private var goal = look.values
    private var fromForm = look.form
    private var goalForm = look.form
    private var fromSpeed = look.speed
    private var progress = 1f
    private var time = look.startTime

    /** How far the picture is moved, so that a page that is scrolled blends into one that is not. */
    private var fromScroll = 0f
    private var scroll = 0f

    /** Changes with every frame, so that only the drawing is repeated and nothing is composed again. */
    private var frame by mutableIntStateOf(0)

    /** The graphic comes and goes at its own pace, which is much faster than that of the colours. */
    private var graphicProgress = 1f
    private var graphicSeconds = LEAVE_SECONDS
    private var blendSeconds = BLEND_SECONDS
    private val at = names.indexOf("uAt")
    private val spin = names.indexOf("uSpin")
    private val show = names.indexOf("uShow")

    val isBlending: Boolean get() = progress < 1f || graphicProgress < 1f
    val isMoving: Boolean get() = to.speed > 0f

    fun show(look: LightLook, animate: Boolean) {
        if (look === to) return
        // The colours of day and night have too little in common to blend.
        if (animate && look.isDark == to.isDark) {
            val mix = eased()
            from = names.indices.map { blended(it, mixOf(it, mix)) }
            fromSpeed += (to.speed - fromSpeed) * mix
            fromScroll = scroll
            // Halfway into another blend the graphic that is closer to complete goes on.
            if (mix >= 0.5f) fromForm = goalForm
            progress = 0f
            // The tree takes its time to rise.
            blendSeconds = if (spin >= 0 && from[spin][0] != look.values[spin][0]) RISE_SECONDS else BLEND_SECONDS
        } else {
            progress = 1f
        }
        goal = look.values
        goalForm = look.form
        graphicProgress = 1f
        if (progress < 1f) moveGraphic(isCentered = to.isCentered || look.isCentered)
        to = look
        frame++
    }

    /**
     * One of the two pictures may have no graphic. The mark then dashes off the way its arrows point, and
     * comes back from behind; the logo in the middle of the page only steps back.
     */
    private fun moveGraphic(isCentered: Boolean) {
        fun beside(place: FloatArray, distance: Float) =
            if (isCentered) floatArrayOf(place[0], place[1], place[2] * STEP_BACK) else floatArrayOf(place[0] + distance, place[1], place[2])
        if (goal[show][0] == 0f) {
            goal = goal.toMutableList().also { it[at] = beside(from[at], LEAVE_DISTANCE) }
            goalForm = fromForm
            graphicProgress = 0f
            graphicSeconds = LEAVE_SECONDS
        } else if (from[show][0] < 0.99f) {
            // Halfway out it turns around where it is.
            if (from[show][0] < 0.01f) from = from.toMutableList().also { it[at] = beside(goal[at], -ENTER_DISTANCE) }
            fromForm = goalForm
            graphicProgress = 0f
            graphicSeconds = ENTER_SECONDS
        }
    }

    /** How far the value at [index] is on its way, when most others are at [mix]. */
    private fun mixOf(index: Int, mix: Float): Float {
        if ((index != at && index != show) || !isGraphicOnItsOwn) return mix
        val t = graphicProgress
        val isLeaving = goal[show][0] == 0f
        return when {
            // Slow to start and gone at full speed; the other way round when it arrives.
            isLeaving && index == at -> t * t
            isLeaving -> t * t * (3f - 2f * t)
            index == at -> 1f - (1f - t) * (1f - t) * (1f - t)
            else -> 1f - (1f - t) * (1f - t)
        }
    }

    /** Whether the graphic is fading, rather than turning into another one. */
    private val isGraphicOnItsOwn: Boolean get() = goal[show][0] == 0f || from[show][0] < 0.99f

    fun advance(seconds: Float, version: VersionLight?) {
        if (progress < 1f) progress = (progress + seconds / blendSeconds).coerceAtMost(1f)
        if (graphicProgress < 1f) graphicProgress = (graphicProgress + seconds / graphicSeconds).coerceAtMost(1f)
        time += seconds * (fromSpeed + (to.speed - fromSpeed) * eased())
        version?.advance(seconds)
        frame++
    }

    /** Repeats the drawing without moving on. */
    fun redraw() {
        frame++
    }

    /** [unit] is what the shader measures in, [start] where the graphic's own area begins. */
    fun DrawScope.draw(unit: Float, start: Float, scrolled: Float, version: VersionLight?) {
        frame
        val mix = eased()
        val showsVersion = version != null && version.isVisible
        val shader = if (showsVersion) versionShader else stateShader
        shader.setFloatUniform("uRes", unit, size.height)
        shader.setFloatUniform("uTime", time)
        scroll = if (mix < 1f) fromScroll + (scrolled / unit - fromScroll) * mix else scrolled / unit
        shader.setFloatUniform("uShift", -start / unit, scroll)
        names.forEachIndexed { i, name ->
            when {
                i == spin -> blended(i, mix)[0].let { shader.setFloatUniform(name, cos(it), sin(it)) }
                showsVersion && name in FESTIVE_ONLY -> Unit
                else -> shader.setFloatUniform(name, blended(i, mixOf(i, mix)))
            }
        }
        if (showsVersion) {
            version.apply(shader, to)
        } else if (spin < 0) {
            shader.setFloatUniform("uForm", fromForm, goalForm)
            shader.setFloatUniform("uMix", mix)
        }
        drawRect(if (showsVersion) versionBrush else stateBrush)
    }

    /** The tree as it is drawn right now, or `null` without a festival. */
    fun tree(): TreeShape? {
        if (spin < 0) return null
        val mix = eased()
        fun now(name: String): FloatArray? = names.indexOf(name).takeIf { it >= 0 }?.let { blended(it, mixOf(it, mix)) }
        return TreeShape(
            at = blended(at, mixOf(at, mix)),
            spin = blended(spin, mix)[0],
            tiers = List(3) { now("uT$it")!! },
            // Flowing colour always has the logo around the mark.
            logo = now("uHex")?.get(0) ?: 1f,
            shown = blended(show, mixOf(show, mix))[0]
        )
    }

    private fun eased(): Float {
        val left = 1f - progress
        return 1f - left * left * left
    }

    private fun blended(index: Int, mix: Float): FloatArray {
        val end = goal[index]
        if (mix >= 1f) return end
        val start = from[index]
        return FloatArray(end.size) { start[it] + (end[it] - start[it]) * mix }
    }

    private companion object {
        const val BLEND_SECONDS = 0.8f
        const val RISE_SECONDS = 1.3f
        const val STEP_BACK = 0.9f

        /** Not part of the shaders for the version number. */
        val FESTIVE_ONLY = setOf("uArt", "uT0", "uT1", "uT2", "uHex")

        // In widths of the screen.
        const val LEAVE_DISTANCE = 0.16f
        const val ENTER_DISTANCE = 0.10f
        const val LEAVE_SECONDS = 0.24f
        const val ENTER_SECONDS = 0.38f
    }
}
