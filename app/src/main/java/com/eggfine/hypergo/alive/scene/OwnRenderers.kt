package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveScene.*
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.Track
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.GlTarget
import com.eggfine.hypergo.alive.gl.OwnShaders
import com.eggfine.hypergo.alive.gl.Shaders
import kotlin.math.max

/** Draws the plane of an own series into a smaller picture, which saves power and cannot be seen on soft colours. */
internal abstract class OwnRenderer(scenes: List<FloatArray>, shader: String, private val part: Float, private val pace: Int) : SceneRenderer(scenes) {
    private val plane = GlProgram(Shaders.SCREEN_VERTEX, shader)
    private val shown = GlProgram(Shaders.SCREEN_VERTEX, OwnShaders.SHOW)
    private var picture: GlTarget? = null
    private var clock = 0f

    override val neverRestsOnLock get() = false

    override fun awakeSeconds(scene: AliveScene) = if (scene == AOD) 3f else 8f

    override fun framesPerSecond(speed: Float, moving: Boolean) = if (moving) 120 else 60

    override fun resize(width: Int, height: Int) {
        if (width != this.width || height != this.height) {
            picture?.delete()
            picture = null
        }
        super.resize(width, height)
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        val moving = motion.advance(seconds)
        // Back and forth, so that the numbers stay small enough for the shader.
        clock = (clock + seconds * speed * v[pace]) % 7200f
        return moving
    }

    abstract fun fill(program: GlProgram)

    override fun draw() {
        val target = picture ?: GlTarget(max(1, (width * part).toInt()), max(1, (height * part).toInt())).also { picture = it }
        target.draw {
            plane.use()
            plane.set("uSize", width.toFloat(), height.toFloat())
            // Not from the very beginning, where all waves start together.
            plane.set("uTime", 40f + if (clock < 3600f) clock else 7200f - clock)
            fill(plane)
            screen.draw()
        }
        shown.use()
        shown.texture("uPicture", target.texture)
        screen.draw()
    }

    protected fun tracks(from: AliveScene, to: AliveScene, colors: IntRange, shape: IntRange): List<Track> {
        val soft = Ease.cubic(.33f, 0f, .67f, 1f)
        return when (from to to) {
            AOD to KEYGUARD -> listOf(Track(colors, 700, soft), Track(shape, 1400, Ease.cubic(.25f, .05f, .2f, 1f)))
            AOD to UNLOCKED -> listOf(Track(colors, 600, soft), Track(shape, 1100, Ease.cubic(.3f, .02f, .2f, 1f)))
            KEYGUARD to UNLOCKED, UNLOCKED to KEYGUARD -> listOf(Track(colors, 700, soft), Track(shape, 1000, Ease.cubic(.3f, .02f, .2f, 1f)))
            else -> listOf(Track(colors, 700, soft), Track(shape, 750, Ease.cubic(.45f, .02f, .2f, 1f)))
        }
    }

    override fun delete() {
        picture?.delete()
        plane.delete()
        shown.delete()
        super.delete()
    }
}

/**
 * Colours that flow. Scene values: 0, 3, 6, 9 the colours, 12 scale, 13 bend, 14 turn, 15 sheen, 16 light, 17 radius
 * of the pool they lie in, 18 and 19 its middle, 20 pace.
 */
internal class FlowRenderer(scenes: List<FloatArray>) : OwnRenderer(scenes, OwnShaders.FLOW, .5f, 20) {
    override fun fill(program: GlProgram) = program.run {
        set3("uOne", v, 0)
        set3("uTwo", v, 3)
        set3("uThree", v, 6)
        set3("uFour", v, 9)
        set("uShape", v[12], v[13], v[15], v[16])
        set("uPool", v[18], v[19], v[17], v[14])
    }

    override fun tracks(from: AliveScene, to: AliveScene) = tracks(from, to, 0..11, 12..20)
}

/**
 * Ribbons of light. Scene values: 0 and 3 the background from top to bottom, 6, 9, 12 the ribbons, 15 how many,
 * 16 how far apart, 17 thickness, 18 height of the waves, 19 how close together the waves are, 20 turn, 21 height on the
 * screen, 22 how solid, 23 the line on the edge, 24 pace, 25 shift to the side.
 */
internal class RibbonRenderer(scenes: List<FloatArray>) : OwnRenderer(scenes, OwnShaders.RIBBON, .75f, 24) {
    override fun fill(program: GlProgram) = program.run {
        set3("uTop", v, 0)
        set3("uFoot", v, 3)
        set3("uOne", v, 6)
        set3("uTwo", v, 9)
        set3("uThree", v, 12)
        set("uForm", v[15], v[16], v[17], v[18])
        set("uPlace", v[25], v[21], v[20], v[19])
        set("uForce", v[22], v[23])
    }

    override fun tracks(from: AliveScene, to: AliveScene) = tracks(from, to, 0..14, 15..25)
}
