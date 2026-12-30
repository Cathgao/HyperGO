package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveScene.*
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.Track
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.Shaders
import com.eggfine.hypergo.alive.gl.Shapes
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What the planet and the Phoenix share: a two-colour background that changes while the body turns.
 *
 * Scene values: 0 place x, 1 place y, 2 size, 3 turning speed, 4 bumps, 5 body, 8 line 1, 11 line 2,
 * 14 line 3, 17 shine, 20 spread, 21 line width, 22 shine width, 23 shine strength, 24 opacity,
 * 25 to 48 four pairs of background colours, one pair for every quarter turn.
 */
internal abstract class TurningRenderer(scenes: List<FloatArray>) : SceneRenderer(scenes) {
    private val background by lazy { GlProgram(Shaders.SCREEN_VERTEX, Shaders.GRADIENT) }
    private val pair = FloatArray(6)
    private var clock = 0f
    protected var angle = 0f
        private set

    /** Runs back and forth so that the numbers stay small enough for the shader. */
    protected val time: Float get() = if (clock < 3600f) clock else 7200f - clock

    /** How fast the surface changes, as a share of the usual. */
    protected open val pace: Float get() = 1f

    override val evenly: IntRange? get() = 0..4

    override fun awakeSeconds(scene: AliveScene) = 5f

    override fun advance(seconds: Float, speed: Float): Boolean {
        val moving = step(seconds)
        clock = (clock + seconds * speed * pace) % 7200f
        angle = (angle + seconds * speed * 30f * v[3]) % 360f
        return moving
    }

    protected fun drawBackground() {
        val quarter = (angle / 90f).toInt().coerceIn(0, 3)
        val t = angle / 90f - quarter
        for (i in 0 until 6) pair[i] = v[25 + quarter * 6 + i] * (1 - t) + v[25 + (quarter + 1) % 4 * 6 + i] * t
        background.use()
        background.set3("uFrom", pair)
        background.set3("uTo", pair, 3)
        screen.draw()
    }

    protected fun body(program: GlProgram) = program.run {
        set("uTime", time)
        set("uNoise", v[4])
        set3("uBase", v, 5)
        set3("uLine1", v, 8)
        set3("uLine2", v, 11)
        set3("uLine3", v, 14)
        set3("uShine", v, 17)
        set("uSpread", v[20])
        set("uLineWidth", v[21])
        set("uShineWidth", v[22])
        set("uShineForce", v[23])
        set("uAlpha", v[24])
    }

    override fun delete() {
        background.delete()
        super.delete()
    }
}

/** A planet with an uneven surface and light on its edge. */
internal class CosmicRenderer(scenes: List<FloatArray>) : TurningRenderer(scenes) {
    private val planet = GlProgram(Shaders.COSMIC_VERTEX, Shaders.COSMIC_FRAGMENT)
    private val ball = Shapes.ball(96, 160).mesh()

    override fun framesPerSecond(speed: Float, moving: Boolean) = if (moving) 120 else (40 + 40 * speed).toInt()

    override fun draw() {
        drawBackground()
        val short = min(width, height).toFloat()
        val long = max(width, height).toFloat()
        val turn = Math.toRadians(angle.toDouble())
        val s = sin(turn).toFloat()
        val c = cos(turn).toFloat()
        planet.use()
        planet.set("uTurn", s, c)
        planet.set("uEye", 1000f * c, 0f, -1000f * s)
        planet.set("uPlace", v[0] * short, v[1] * long, 0f, v[2] * short * .85f)
        planet.set("uView", width / 2f, height / 2f, long * 4f)
        body(planet)
        solidly { culling { blending { ball.draw() } } }
    }

    override fun tracks(from: AliveScene, to: AliveScene): List<Track> = when (from to to) {
        AOD to KEYGUARD -> all(
            Track(0..1, 1200, Ease.cubic(.15f, .06f, .21f, 1f)), Track(2..2, 1200, Ease.cubic(.48f, .05f, .21f, 1f)),
            Track(5..24, 700), Track(25..48, 1617, Ease.cubic(.15f, .46f, .42f, 1f))
        )
        AOD to UNLOCKED -> all(
            Track(0..2, 950, Ease.cubic(.52f, .01f, .21f, .99f)), Track(5..24, 1000),
            Track(25..48, 1200, Ease.cubic(.33f, 0f, .67f, 1f))
        )
        KEYGUARD to AOD -> Ease.cubic(.52f, .01f, .21f, .99f).let { ease ->
            all(Track(0..2, 700, ease), Track(5..24, 700, ease), Track(25..48, 700, ease))
        }
        KEYGUARD to UNLOCKED -> all(
            Track(0..1, 450, Ease.cubic(.33f, 0f, .67f, 1f)), Track(2..2, 433, Ease.cubic(.34f, .03f, .16f, 1f), 317),
            Track(5..48, 1000)
        )
        UNLOCKED to AOD -> Ease.cubic(.08f, .42f, .23f, 1.02f).let { ease ->
            all(Track(0..2, 600, ease), Track(5..24, 600, ease), Track(25..48, 0))
        }
        else -> all(Track(0..2, 1000), Track(5..48, 1000))
    }

    private fun all(vararg tracks: Track) = tracks.asList() + Track(3..4, 1000)

    override fun delete() {
        planet.delete()
        ball.delete()
        super.delete()
    }
}
