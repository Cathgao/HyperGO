package com.eggfine.hypergo.ui.light

import android.graphics.RuntimeShader
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.eggfine.hypergo.data.LightEffect

/** Draws one effect and blends from one [LightLook] into the next. */
@Stable
internal class LightPainter(look: LightLook) {
    private val effect = look.effect
    private val stateShader = RuntimeShader(
        when (effect) {
            LightEffect.REFRACTION -> LightShaders.REFRACT_STATE
            LightEffect.FLOW -> LightShaders.FLOW_STATE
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
        )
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

    val isBlending: Boolean get() = progress < 1f
    val isMoving: Boolean get() = to.speed > 0f

    fun show(look: LightLook, animate: Boolean) {
        if (look === to) return
        // The colours of day and night have too little in common to blend.
        if (animate && look.isDark == to.isDark) {
            val mix = eased()
            from = names.indices.map { blended(it, mix) }
            fromSpeed += (to.speed - fromSpeed) * mix
            fromScroll = scroll
            // Halfway into another blend the graphic that is closer to complete goes on.
            if (mix >= 0.5f) fromForm = goalForm
            progress = 0f
        } else {
            progress = 1f
        }
        goal = look.values
        goalForm = look.form
        if (progress < 1f) keepGraphicInPlace()
        to = look
        frame++
    }

    /**
     * One of the two pictures may have no graphic. The other one's then fades where it is and steps back
     * a little, instead of crossing the screen on its way in or out.
     */
    private fun keepGraphicInPlace() {
        val at = names.indexOf("uAt")
        val show = names.indexOf("uShow")
        fun steppedBack(place: FloatArray) = floatArrayOf(place[0], place[1], place[2] * STEP_BACK)
        if (goal[show][0] == 0f) {
            goal = goal.toMutableList().also { it[at] = steppedBack(from[at]) }
            goalForm = fromForm
        } else if (from[show][0] < 0.01f) {
            from = from.toMutableList().also { it[at] = steppedBack(goal[at]) }
            fromForm = goalForm
        }
    }

    fun advance(seconds: Float, version: VersionLight?) {
        if (progress < 1f) progress = (progress + seconds / BLEND_SECONDS).coerceAtMost(1f)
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
        names.forEachIndexed { i, name -> shader.setFloatUniform(name, blended(i, mix)) }
        if (showsVersion) {
            version.apply(shader, to)
        } else {
            shader.setFloatUniform("uForm", fromForm, goalForm)
            shader.setFloatUniform("uMix", mix)
        }
        drawRect(if (showsVersion) versionBrush else stateBrush)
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
        const val STEP_BACK = 0.9f
    }
}
