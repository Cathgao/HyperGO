package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveScene.*
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.Track
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.Shaders
import com.eggfine.hypergo.alive.gl.Shapes
import kotlin.math.asin
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Three glass balls in coloured light, in front of a gradient that slowly turns.
 *
 * Scene values: 0 and 18 six background colours each, 36 the colour of the corners, then 36 values
 * for each ball: 0 place, 3 size, 4 body, 8 opacity, and from 9, 18 and 27 a light with colour,
 * place, strength and reach.
 */
internal class BubbleRenderer(scenes: List<FloatArray>, private var pace: BubblePace = BubblePace()) : SceneRenderer(scenes) {
    private val strip = GlProgram(Shaders.STRIP_VERTEX, Shaders.STRIP_FRAGMENT)
    private val glass = GlProgram(Shaders.BUBBLE_VERTEX, Shaders.BUBBLE_FRAGMENT)
    private val sheet = Shapes.strip(100, 24.5f, 19.6f).mesh()
    private val ball = Shapes.ball(64, 96).mesh()
    private var flow = 106f
    private var phase = 0f
    private var drift = 0f
    private var goal = 0f
    private var lean = 0f
    private var leaning = false
    private val shift = FloatArray(3)

    override fun framesPerSecond(speed: Float, moving: Boolean) = if (moving || leaning) 60 else (20 + 20 * speed).toInt()

    fun take(scenes: List<FloatArray>, pace: BubblePace) {
        this.pace = pace
        take(scenes)
    }

    override fun tilt(x: Float, y: Float) {
        val turn = asin(x)
        goal = turn
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        val moving = motion.advance(seconds)
        val step = seconds * speed * .4f * pace.speed
        flow += step
        phase = (phase + step * .01f) % 1f
        drift += step
        val change = (goal - lean) * (seconds * 3f).coerceAtMost(1f)
        leaning = abs(change) > 1e-4f
        lean += change
        for (i in BALLS.indices) {
            if (leaning) shift[i] -= change * BALLS[i] * 700f * pace.lean else shift[i] -= shift[i] * seconds * .1f
        }
        return moving
    }

    override fun draw() {
        strip.use()
        val turn = 2f * PI.toFloat() * flow * .025f
        val angle = Math.toRadians(25.0 * (cos(turn) + 1f) * .5f * sign(cos(turn * .5f))).toFloat()
        strip.set("uTurn", sin(angle), cos(angle))
        val aspect = width.toFloat() / height
        val tall = 19.6f / sqrt(aspect * aspect + 1f) * (if (width < height) .937f else .7f) / 2f
        strip.set("uView", tall * aspect, tall)
        strip.set("uTime", flow)
        strip.set("uPhase", .65f - phase * 2f * PI.toFloat())
        strip.set("uSize", width.toFloat(), height.toFloat())
        strip.set3("uA", v, 0, 6)
        strip.set3("uB", v, 18, 6)
        strip.set4("uCorner", v, 36)
        sheet.draw()

        glass.use()
        glass.set("uView", 540f, 540f * height / width)
        culling { blending { for (i in BALLS.indices) drawBall(i) } }
    }

    private fun drawBall(i: Int) {
        val at = 40 + i * 36
        val s = BALLS[i]
        val x = v[at] + sin(drift * s * 3f + 4.2345f) * 56f * pace.sway + shift[i]
        val y = v[at + 1] + cos(drift * s * 3f + 35.7567f) * 56f * pace.sway
        glass.set("uPlace", x, y, v[at + 2], v[at + 3])
        glass.set4("uBody", v, at + 4)
        glass.set("uAlpha", v[at + 8])
        glass.set("uReach", v[at + 17], v[at + 26], v[at + 35])
        for (n in 0..2) {
            val light = at + 9 + n * 9
            glass.set4(COLORS[n], v, light)
            glass.set4(LIGHTS[n], v, light + 4)
        }
        ball.draw()
    }

    override fun tracks(from: AliveScene, to: AliveScene): List<Track> = when (from to to) {
        AOD to KEYGUARD -> arriving + back(833, Ease.cubic(.17f, .17f, .67f, 1f), 230) + third(300)
        AOD to UNLOCKED -> arriving + back(833, Ease.cubic(.17f, .17f, .67f, 1f), 230) + opening
        KEYGUARD to AOD, UNLOCKED to AOD ->
            ball(FIRST, 523, move = Track(0..1, 523, DROP), size = Track(0..0, 523), fade = Track(0..0, 261, CALM)) +
                ball(SECOND, 700, move = Track(0..1, 700, DROP), size = Track(0..0, 700, Ease.cubic(.52f, .07f, .21f, 1.01f))) +
                third(300) + back(523, CALM)
        KEYGUARD to UNLOCKED -> Ease.cubic(.4f, -.15f, .24f, 1.02f).let { swing ->
            ball(FIRST, 1883, move = Track(0..1, 1883, swing, via = floatArrayOf(1006f, 422f)),
                size = Track(0..0, 1883, Ease.cubic(.4f, .21f, .24f, .97f))) +
                ball(SECOND, 1883, 300, move = Track(0..1, 1883, swing), size = Track(0..0, 1883, swing)) +
                opening + back(1200)
        }
        else -> listOf(Track(0..147, 300))
    }

    private val arriving: List<Track>
        get() = ball(FIRST, 1400, 260, move = Track(0..1, 1400, DROP), fade = Track(0..0, 678, CALM, 322)) +
            ball(SECOND, 1400, move = Track(0..1, 1400, DROP), size = Track(0..0, 1400, Ease.cubic(.52f, .07f, .21f, .99f)))

    private val opening: List<Track>
        get() = ball(THIRD, 1850, size = Track(0..0, 1850, Ease.cubic(.4f, .15f, .24f, .98f)), fade = Track(0..0, 1850, CALM))

    private fun third(duration: Int) = ball(THIRD, duration)

    private fun back(duration: Int, ease: Ease = Ease.Standard, delay: Int = 0) = listOf(Track(0..39, duration, ease, delay))

    /** The colours and lights of a ball take [duration]. Place, size and opacity may differ. */
    private fun ball(
        first: Int, duration: Int, delay: Int = 0, move: Track = Track(0..1, duration),
        size: Track = Track(0..0, duration), fade: Track = Track(0..0, duration)
    ): List<Track> = listOf(
        Track(first..first + 1, move.duration, move.ease, move.delay + delay, move.via),
        Track(first + 2..first + 2, duration, delay = delay),
        Track(first + 3..first + 3, size.duration, size.ease, size.delay + delay),
        Track(first + 4..first + 7, duration, delay = delay),
        Track(first + 8..first + 8, fade.duration, fade.ease, fade.delay + delay),
        Track(first + 9..first + 35, duration, delay = delay)
    )

    override fun delete() {
        strip.delete()
        glass.delete()
        sheet.delete()
        ball.delete()
        super.delete()
    }

    private companion object {
        /** How fast each ball drifts, from back to front. */
        val BALLS = floatArrayOf(.3787f, .5767f, .2976f)
        const val FIRST = 40
        const val SECOND = 76
        const val THIRD = 112
        val DROP = Ease.cubic(.52f, .1f, .21f, .99f)
        val CALM = Ease.cubic(.33f, 0f, .67f, 1f)
        val COLORS = arrayOf("uColor1", "uColor2", "uColor3")
        val LIGHTS = arrayOf("uLight1", "uLight2", "uLight3")
    }
}

/** How fast and how far the balls drift, and how much they follow the phone, as shares of the usual. */
internal class BubblePace(val speed: Float = 1f, val sway: Float = 1f, val lean: Float = 1f)
