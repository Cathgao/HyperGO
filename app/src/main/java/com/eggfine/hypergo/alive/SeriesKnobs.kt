package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup

/** A colour that can be picked. [main] is where the scene has it, and [others] follow. */
internal class ColorKnob(
    val key: String, val main: Int, private val others: IntArray = IntArray(0),
    /** Black on the always-on display, or at most this light there. */
    val asleep: Float = 1f
) {
    val places: IntArray get() = intArrayOf(main) + others
}

/**
 * A number that can be set, for each screen or for all of them. Most are a share of the usual value.
 * [read] and [write] are for those that lie in a scene, and [usual] is the value of the others.
 */
internal class NumberKnob(
    val key: String, private val range: ClosedFloatingPointRange<Float>, val perScreen: Boolean = false,
    private val asleep: ClosedFloatingPointRange<Float> = range, val usual: Float = 1f,
    val read: (FloatArray) -> Float = { usual }, val write: (FloatArray, Float) -> Unit = { _, _ -> }
) {
    fun range(scene: AliveScene) = if (scene == AliveScene.AOD) asleep else range
    fun slot(scene: AliveScene) = AliveDesign.slot(key, scene.takeIf { perScreen }, false)
}

/** What can be changed about one series. [texts] are the names of its words with their longest length. */
internal class SeriesKnobs(val colors: List<ColorKnob>, val numbers: List<NumberKnob>, val texts: Map<String, Int> = emptyMap())

/** The places in the scenes are explained at the renderers. */
internal object KnobTables {
    /** The height that goes with a width of 1080, for what is not measured by the long side. */
    private const val TALL = 2340f

    private fun background(asleep: Float = 0f) = listOf(
        ColorKnob("back1", 25, intArrayOf(31, 37, 43), asleep), ColorKnob("back2", 28, intArrayOf(34, 40, 46), asleep)
    )

    // The light falls off with a power, so a small one makes it wide.
    private val shine = listOf(
        NumberKnob(AliveKnobs.SHINE_WIDTH, .4f..2.5f, write = { v, n -> v[22] /= n }),
        // Some scenes have none. More than usual is added instead of multiplied, so that it can be seen there, too.
        NumberKnob(AliveKnobs.SHINE_FORCE, 0f..2f, write = { v, n -> v[23] = if (n <= 1f) v[23] * n else v[23] + (n - 1f) * 1.2f })
    )

    val cosmic = SeriesKnobs(
        background() + listOf(ColorKnob("body", 5, asleep = .3f), ColorKnob("line1", 8), ColorKnob("line2", 11), ColorKnob("line3", 14), ColorKnob("shine", 17)),
        listOf(
            NumberKnob(AliveKnobs.X, -1f..1f, true, read = { it[0] }, write = { v, n -> v[0] = n }),
            NumberKnob(AliveKnobs.Y, -1f..1f, true, read = { it[1] }, write = { v, n -> v[1] = n }),
            NumberKnob(AliveKnobs.SIZE, .1f..2f, true, .1f..0.5f, read = { it[2] }, write = { v, n -> v[2] = n }),
            NumberKnob(AliveKnobs.SPIN, 0f..3f, write = { v, n -> v[3] *= n }),
            NumberKnob(AliveKnobs.BUMPS, 0f..2f, write = { v, n -> v[4] *= n }),
            NumberKnob(AliveKnobs.EDGE, .4f..2.5f, write = { v, n -> v[21] /= n }),
            NumberKnob(AliveKnobs.WAVE, 0f..2.5f, write = { v, n -> v[20] *= n })
        ) + shine
    )

    /**
     * The camera of the Phoenix sees 1440 times [v] 75 across, and the ball is 600 wide. Its size comes first and keeps
     * the ball where it is on the screen.
     */
    val phoenix = SeriesKnobs(
        background() + listOf(ColorKnob("body", 5), ColorKnob("line1", 8), ColorKnob("line2", 11), ColorKnob("line3", 14), ColorKnob("shine", 17),
            ColorKnob("veil1", 56), ColorKnob("veil2", 59), ColorKnob("veil3", 62), ColorKnob("veil4", 65)),
        listOf(
            NumberKnob(AliveKnobs.SIZE, .3f..4f, true, .15f..0.55f, read = { BALL / it[75] }, write = { v, n ->
                val next = BALL / n
                v[73] *= next / v[75]
                v[74] *= next / v[75]
                v[75] = next
            }),
            NumberKnob(AliveKnobs.X, -1.5f..1.5f, true, read = { it[74] / (1440f * it[75]) }, write = { v, n -> v[74] = n * 1440f * v[75] }),
            NumberKnob(AliveKnobs.Y, -1f..1f, true, read = { -it[73] / (1440f * it[75]) * 1080f / TALL }, write = { v, n -> v[73] = -n * 1440f * v[75] * TALL / 1080f }),
            NumberKnob(AliveKnobs.DEPTH, 0f..1.8f, write = { v, n -> v[52] *= n }),
            NumberKnob(AliveKnobs.TWIST, 0f..3f, write = { v, n -> v[51] *= n }),
            NumberKnob(AliveKnobs.EDGE, .4f..2.5f, write = { v, n -> v[21] /= n })
        ) + shine + NumberKnob(AliveKnobs.SPEED, 0f..2.5f)
    )
    private const val BALL = 600f / 1440f

    val bubble = SeriesKnobs(
        listOf(ColorKnob("back1", 0, intArrayOf(3, 18, 21), asleep = 0f), ColorKnob("back2", 6, intArrayOf(9, 24, 27), asleep = 0f),
            ColorKnob("back3", 12, intArrayOf(15, 30, 33, 36), asleep = 0f)) + (0 until AliveKnobs.BALLS).flatMap { ball ->
            val at = 40 + 36 * ball
            // The body takes the colour of the second light.
            listOf(ColorKnob("ball${ball}a", at + 9), ColorKnob("ball${ball}b", at + 18, intArrayOf(at + 4)), ColorKnob("ball${ball}c", at + 27))
        },
        (0 until AliveKnobs.BALLS).flatMap { ball ->
            val at = 40 + 36 * ball
            listOf(
                NumberKnob(AliveKnobs.ofBall(ball, AliveKnobs.X), -1f..1f, true, read = { (it[at] - 512f) / 1080f }, write = { v, n -> v[at] = n * 1080f + 512f }),
                NumberKnob(AliveKnobs.ofBall(ball, AliveKnobs.Y), -1f..1f, true, read = { (it[at + 1] - 1080f) / TALL }, write = { v, n -> v[at + 1] = n * TALL + 1080f }),
                NumberKnob(AliveKnobs.ofBall(ball, AliveKnobs.SIZE), .1f..1.5f, true, .1f..0.75f, read = { it[at + 3] / 1080f }, write = { v, n -> v[at + 3] = n * 1080f }),
                NumberKnob(AliveKnobs.ofBall(ball, AliveKnobs.OPACITY), 0f..1f, true, read = { it[at + 8] }, write = { v, n -> v[at + 8] = n })
            )
        } + listOf(NumberKnob(AliveKnobs.SPEED, 0f..3f), NumberKnob(AliveKnobs.SWAY, 0f..3f), NumberKnob(AliveKnobs.LEAN, 0f..2.5f))
    )

    val music = SeriesKnobs(
        (1..3).map { ColorKnob("band$it", (it - 1) * 3) },
        listOf(NumberKnob(AliveKnobs.BANDS, 3f..7f), NumberKnob(AliveKnobs.CURVE, 0f..1.8f), NumberKnob(AliveKnobs.SPEED, .2f..2.5f))
    )

    /** The effects are numbers, too. A colour without a place in a scene has the place -1. */
    val photo = SeriesKnobs(
        listOf("flat_lock", "flat_home", "play1", "play2", "play3").map { ColorKnob(it, -1) },
        listOf(
            NumberKnob(PhotoSetup.AOD, -1f..101f, usual = PhotoSetup.AOD_LENS.toFloat()),
            NumberKnob(PhotoSetup.LOCK, 0f..4f, usual = PhotoSetup.LOCK_RODS.toFloat()),
            NumberKnob(PhotoSetup.HOME, 0f..8f, usual = PhotoSetup.HOME_PLAIN.toFloat()),
            NumberKnob(PhotoSetup.LOCK_COLOR, 0f..5f, usual = 0f), NumberKnob(PhotoSetup.HOME_COLOR, 0f..5f, usual = 0f),
            NumberKnob(PhotoSetup.SHIFT, 0f..1f, usual = .5f), NumberKnob(PhotoSetup.HOME_SHIFT, 0f..1f, usual = .5f),
            NumberKnob(AliveKnobs.LIGHT, .3f..1f, true), NumberKnob(AliveKnobs.DIM, .1f..0.6f, usual = .4f),
            NumberKnob(AliveKnobs.LENS_SIZE, .6f..1.6f), NumberKnob(AliveKnobs.LENS_BLUR, 0f..2f), NumberKnob(AliveKnobs.LENS_SPIN, 0f..3f),
            NumberKnob(AliveKnobs.ROD_WIDTH, .5f..3f), NumberKnob(AliveKnobs.ROD_FORCE, 0f..3f), NumberKnob(AliveKnobs.WAVE, 0f..2.5f),
            NumberKnob(AliveKnobs.GRAIN, .4f..3f), NumberKnob(AliveKnobs.FROST, 0f..3f),
            NumberKnob(AliveKnobs.BLUR, .2f..3f), NumberKnob(AliveKnobs.SPEED, 0f..3f)
        ),
        mapOf(PhotoSetup.PHOTO to 12, PhotoSetup.HOME_PHOTO to 12)
    )

    val word = SeriesKnobs(
        listOf("back1", "back2", "back3", "ink1", "ink2", "stroke1", "stroke2", "stroke3").map { ColorKnob(it, -1) },
        listOf(
            NumberKnob(WordSetup.STYLE, 0f..13f, usual = 0f), NumberKnob(WordSetup.LAYOUT, 0f..9999f, usual = 0f), NumberKnob(WordSetup.VERTICAL, 0f..1f),
            NumberKnob(WordSetup.WEIGHT, 100f..900f, usual = 600f),
            NumberKnob(AliveKnobs.TEXT_SIZE, .4f..1.4f), NumberKnob(AliveKnobs.SPACING, 0f..1f, usual = 0f), NumberKnob(AliveKnobs.TEXT_Y, .15f..0.6f, usual = .322f),
            NumberKnob(AliveKnobs.PIECES, .5f..1.6f), NumberKnob(AliveKnobs.BLUR, 0f..2f), NumberKnob(AliveKnobs.LEAN, 0f..2.5f)
        ),
        mapOf(WordSetup.TEXT to 200, WordSetup.FONT to 24, WordSetup.FONT_NAME to 60)
    )

    private const val DEGREE = (Math.PI / 180).toFloat()

    val flow = SeriesKnobs(
        (1..4).map { ColorKnob("flow$it", (it - 1) * 3, asleep = .7f) },
        listOf(
            NumberKnob(AliveKnobs.X, -.8f..0.8f, true, read = { it[18] }, write = { v, n -> v[18] = n }),
            NumberKnob(AliveKnobs.Y, -.6f..0.6f, true, read = { it[19] }, write = { v, n -> v[19] = n }),
            NumberKnob(AliveKnobs.SIZE, .3f..2f, true, .15f..0.55f, read = { it[17] }, write = { v, n -> v[17] = n }),
            NumberKnob(AliveKnobs.SCALE, .4f..2.5f, write = { v, n -> v[12] /= n }),
            NumberKnob(AliveKnobs.CURVE, 0f..2f, write = { v, n -> v[13] *= n }),
            NumberKnob(AliveKnobs.TURN, -90f..90f, usual = 0f, write = { v, n -> v[14] += n * DEGREE }),
            NumberKnob(AliveKnobs.SHINE_FORCE, 0f..1.8f, write = { v, n -> v[15] *= n }),
            NumberKnob(AliveKnobs.SPEED, 0f..3f, write = { v, n -> v[20] *= n })
        )
    )

    val ribbon = SeriesKnobs(
        listOf(ColorKnob("back1", 0, asleep = 0f), ColorKnob("back2", 3, asleep = 0f)) + (1..3).map { ColorKnob("line$it", 3 + it * 3) },
        listOf(
            NumberKnob(AliveKnobs.X, -2f..2f, true, usual = 0f, read = { 0f }, write = { v, n -> v[25] -= n }),
            NumberKnob(AliveKnobs.Y, -.6f..0.6f, true, read = { it[21] }, write = { v, n -> v[21] = n }),
            NumberKnob(AliveKnobs.SIZE, .02f..1.6f, true, .02f..0.3f, read = { it[16] }, write = { v, n -> v[16] = n }),
            NumberKnob(AliveKnobs.COUNT, 1f..9f, true, 1f..5f, read = { it[15] }, write = { v, n -> v[15] = n }),
            NumberKnob(AliveKnobs.WIDTH, .3f..2.5f, write = { v, n -> v[17] *= n }),
            NumberKnob(AliveKnobs.WAVE, 0f..2.5f, write = { v, n -> v[18] *= n }),
            NumberKnob(AliveKnobs.CURVE, .3f..2.5f, write = { v, n -> v[19] *= n }),
            NumberKnob(AliveKnobs.TURN, -90f..90f, usual = 0f, write = { v, n -> v[20] += n * DEGREE }),
            NumberKnob(AliveKnobs.EDGE, 0f..1.25f, write = { v, n -> v[23] *= n }),
            NumberKnob(AliveKnobs.SPEED, 0f..3f, write = { v, n -> v[24] *= n })
        )
    )
}
