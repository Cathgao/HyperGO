package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveScene.*
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.Track
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.GlTexture
import com.eggfine.hypergo.alive.gl.Shaders
import com.eggfine.hypergo.alive.gl.Shapes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A ball whose relief drifts into the outline of a face.
 *
 * Further scene values: 49 drift x and y, 51 twist, 52 depth, 53 twist drift x and y, 55 mask,
 * 56 four veil colours, 68 veil spread, width and two speeds, 72 camera, 75 camera size.
 */
internal class PhoenixRenderer(scenes: List<FloatArray>, override var pace: Float = 1f) : TurningRenderer(scenes) {
    private val face = GlProgram(Shaders.PHOENIX_VERTEX, Shaders.PHOENIX_FRAGMENT)
    private val ball = Shapes.ball(150, 300, 1.955f, Relief::coordinate).mesh()
    private val relief = GlTexture.of(Relief.picture(SIZE), SIZE, SIZE)

    fun take(scenes: List<FloatArray>, pace: Float) {
        this.pace = pace
        take(scenes)
    }

    override fun framesPerSecond(speed: Float, moving: Boolean) = if (moving) 120 else 55

    override fun draw() {
        drawBackground()
        val half = 720f * v[75]
        face.use()
        body(face)
        face.texture("uRelief", relief)
        face.set("uCamera", v[72], v[73], v[74], v[75])
        face.set("uDrift", v[49], v[50], v[53], v[54])
        face.set("uShape", v[51], v[52], v[55])
        face.set("uView", half, half * height / width)
        face.set3("uFlow", v, 56)
        face.set3("uFlow1", v, 59)
        face.set3("uFlow2", v, 62)
        face.set3("uFlow3", v, 65)
        face.set4("uFlowShape", v, 68)
        solidly { culling { blending { ball.draw() } } }
    }

    override fun tracks(from: AliveScene, to: AliveScene): List<Track> {
        val soft = Ease.cubic(.25f, .1f, .25f, 1f)
        val firm = Ease.cubic(.52f, .01f, .21f, .99f)
        return when (from to to) {
            AOD to KEYGUARD -> tracks(
                800, Ease.cubic(.25f, .03f, .24f, 1f), 1600, Ease.cubic(.15f, .46f, .42f, 1f),
                700, Ease.Standard, 800, soft, 1200, Ease.cubic(.15f, .06f, .21f, 1f)
            )
            AOD to UNLOCKED -> tracks(
                750, Ease.cubic(.25f, .03f, .24f, 1f), 1200, Ease.cubic(.33f, 0f, .67f, 1f),
                1000, Ease.Standard, 950, soft, 950, firm
            )
            KEYGUARD to AOD -> tracks(700, soft, 700, firm, 700, Ease.Standard, 700, soft, 700, firm)
            KEYGUARD to UNLOCKED -> tracks(
                500, soft, 1000, Ease.Standard, 1000, Ease.Standard, 800, soft, 433, Ease.cubic(.34f, .03f, .16f, 1f)
            )
            UNLOCKED to AOD -> Ease.cubic(.08f, .42f, .23f, 1.02f).let { quick ->
                tracks(850, Ease.cubic(.25f, .1f, .1f, 1f), 0, quick, 600, quick, 700, soft, 600, quick)
            }
            else -> tracks(500, soft, 1000, Ease.Standard, 1000, Ease.Standard, 1000, Ease.Standard, 1000, Ease.Standard)
        }
    }

    private fun tracks(
        camera: Int, cameraEase: Ease, back: Int, backEase: Ease, colors: Int, colorEase: Ease,
        veil: Int, veilEase: Ease, drift: Int, driftEase: Ease
    ) = listOf(
        Track(0..4, 1000), Track(5..24, colors, colorEase), Track(25..48, back, backEase),
        Track(49..55, drift, driftEase), Track(56..67, veil, veilEase), Track(68..71, 10),
        Track(72..75, camera, cameraEase)
    )

    override fun delete() {
        face.delete()
        ball.delete()
        relief.delete()
        super.delete()
    }

    private companion object {
        const val SIZE = 256
    }
}

/** The picture behind the face, as three smooth functions instead of a bitmap. */
internal object Relief {
    /** Ridge heights over half the picture. The other half repeats them. */
    private val ridges = floatArrayOf(
        .886f, .871f, .8f, .722f, .643f, .557f, .467f, .38f, .302f, .227f, .165f, .114f, .071f, .043f, .024f, .012f,
        .004f, .004f, .008f, .02f, .035f, .063f, .102f, .153f, .216f, .29f, .373f, .463f, .555f, .647f, .733f, .816f
    )

    /** How the relief rises from the edge to full height, in steps of 1/32 of the picture. */
    private val rise = floatArrayOf(0f, .173f, .333f, .482f, .616f, .733f, .831f, .914f, .973f, 1f)

    /** Slow waves that bend the ridges: cycles down, cycles across, then the two amplitudes. */
    private val waves = arrayOf(
        floatArrayOf(-3f, 1f, .0031f, -.0023f), floatArrayOf(-3f, 2f, -.0019f, -.002f),
        floatArrayOf(-2f, 1f, .0391f, .0083f), floatArrayOf(-2f, 2f, -.0006f, .0225f), floatArrayOf(-2f, 3f, .0009f, .0022f),
        floatArrayOf(-1f, 1f, .165f, .0152f), floatArrayOf(-1f, 2f, -.0034f, -.0406f), floatArrayOf(-1f, 3f, .0158f, .0012f),
        floatArrayOf(0f, 1f, .0225f, .0249f), floatArrayOf(0f, 2f, -.0014f, -.0106f), floatArrayOf(0f, 3f, -.0101f, -.0015f),
        floatArrayOf(1f, 0f, .0204f, .0056f), floatArrayOf(1f, 1f, -.0584f, -.061f), floatArrayOf(1f, 2f, .0443f, -.0303f),
        floatArrayOf(1f, 3f, -.0058f, .0059f), floatArrayOf(2f, 0f, -.002f, .1033f), floatArrayOf(2f, 1f, .0262f, -.018f),
        floatArrayOf(2f, 2f, .0106f, -.0044f), floatArrayOf(2f, 3f, .0008f, -.0012f), floatArrayOf(3f, 0f, .0058f, -.0134f),
        floatArrayOf(3f, 1f, .0069f, -.0012f)
    )

    fun ridge(down: Float): Float {
        val at = (down * 2f).mod(1f) * ridges.size
        val i = at.toInt()
        val t = at - i
        fun p(k: Int) = ridges[(i + k).mod(ridges.size)]
        // A smooth curve through the points, so that no crease shows on the face.
        return .5f * (2 * p(0) + (p(1) - p(-1)) * t + (2 * p(-1) - 5 * p(0) + 4 * p(1) - p(2)) * t * t +
            (3 * p(0) - p(-1) - 3 * p(1) + p(2)) * t * t * t)
    }

    fun bend(across: Float, down: Float): Float {
        var sum = .398f
        for ((y, x, a, b) in waves) {
            val phase = 2f * PI.toFloat() * (y * down + x * across)
            sum += a * cos(phase) - b * sin(phase)
        }
        return sum
    }

    fun mask(down: Float): Float {
        val at = minOf(down, 1f - down).coerceAtLeast(0f) * 32f
        val i = at.toInt()
        return if (i >= rise.lastIndex) 1f else rise[i] + (rise[i + 1] - rise[i]) * (at - i)
    }

    fun picture(size: Int): FloatArray {
        val out = FloatArray(size * size * 4)
        for (row in 0 until size) {
            val down = (row + .5f) / size
            val ridge = ridge(down)
            val mask = mask(down)
            for (column in 0 until size) {
                val at = (row * size + column) * 4
                out[at] = ridge
                out[at + 1] = bend((column + .5f) / size, down)
                out[at + 2] = mask
                out[at + 3] = 1f
            }
        }
        return out
    }

    /** Where a point of the ball looks into the picture: a disc that is slightly pulled to a square. */
    fun coordinate(far: Float, turn: Float): Pair<Float, Float> {
        val c4 = cos(4f * turn)
        val c8 = cos(8f * turn)
        val f2 = far * far
        val radius = far * (
            .280693f - .00042f * c4 - .000563f * c8 + f2 * (-.001449f - .004328f * c4 + .002162f * c8) +
                f2 * f2 * (.001286f - .000976f * c4 - .002115f * c8) + f2 * f2 * f2 * (-.0001f - .000177f * c4 + .000634f * c8)
            )
        return .5f + radius * cos(turn) to .5f + radius * sin(turn)
    }
}
