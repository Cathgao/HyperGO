package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.Shaders
import kotlin.math.abs
import kotlin.math.sign

/** Coloured bands that fold over each other. They only move while music is playing. */
internal class MusicRenderer(private var look: MusicLook, private var tempo: Float = 1f, private var colors: () -> FloatArray) : AliveRenderer() {
    private val program = GlProgram(Shaders.SCREEN_VERTEX, Shaders.music(look.bands, look.shades))
    private var palette = colors()
    private var before = palette
    private var blend = 1f
    private var playing = false

    private var hue = 0f
    private var zoom = 0f
    private var shift = 0f
    private val bend = FloatArray(look.bands)
    private val swell = FloatArray(look.bands)
    private val curve = FloatArray(look.bands * 4)
    private val width1 = FloatArray(look.bands)
    private val mixed = FloatArray(palette.size)

    private var scene: AliveScene? = null
    private var night = 0f
    private var nightGoal = 0f
    /** Time since the last push in ms, or negative when the bands flow evenly. */
    private var push = -1f
    private var pushLong = false

    /** The same wallpaper with other numbers, at once. Another number of bands needs another program. */
    fun take(look: MusicLook, tempo: Float, colors: () -> FloatArray, isNew: Boolean): Boolean {
        if (look.bands != this.look.bands || look.shades != this.look.shades) return false
        this.look = look
        this.tempo = tempo
        this.colors = colors
        if (isNew) {
            palette = colors()
            before = palette
            blend = 1f
        }
        return true
    }

    override val slowDown get() = if (scene == AliveScene.AOD) .5f else if (scene == AliveScene.UNLOCKED) 2f else 3f

    override fun awakeSeconds(scene: AliveScene) = if (!playing) .4f else when (scene) {
        AliveScene.AOD -> .5f
        AliveScene.KEYGUARD -> 8f
        AliveScene.UNLOCKED -> 7.5f
    }

    override fun still(scene: AliveScene) = !playing

    override fun framesPerSecond(speed: Float, moving: Boolean) = 90

    override fun playing(playing: Boolean) {
        if (playing && !this.playing) {
            for (i in palette.indices) mixed[i] = before[i] + (palette[i] - before[i]) * blend
            before = mixed.copyOf()
            palette = colors()
            blend = 0f
        }
        this.playing = playing
    }

    override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        nightGoal = if (dark) 1f else 0f
        if (!animate) night = nightGoal
        val last = this.scene
        this.scene = scene
        push = -1f
        if (animate && last != null && last != scene) {
            if (scene == AliveScene.UNLOCKED) { push = 0f; pushLong = true }
            if (last == AliveScene.UNLOCKED && scene == AliveScene.KEYGUARD) { push = 0f; pushLong = false }
        }
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        night += (nightGoal - night).coerceIn(-seconds / .3f, seconds / .3f)
        blend = (blend + seconds / .8f).coerceAtMost(1f)
        var lively = 0f
        var climb = -look.calm[2]
        if (push >= 0f) {
            push += seconds * 1000f
            val total = if (pushLong) 2500f else 900f
            val t = (push / total).coerceAtMost(1f)
            lively = 1f - abs(2f * t - 1f)
            climb = if (pushLong) {
                // Up with the finger, to rest, and then slowly down again.
                val split = 1700f / 2500f
                val way = split + (-1f - split) * t
                val pace = if (way > 0f) look.lively[2] * .7f * (1f - STOP.at((t / split).coerceIn(0f, 1f)))
                else look.calm[2] * ((t - split) / (1f - split)).coerceIn(0f, 1f)
                sign(way) * pace
            } else -(look.lively[2] + (look.calm[2] - look.lively[2]) * t)
            if (t >= 1f) push = -1f
        }
        val step = seconds * speed * .05f * tempo
        fun pace(i: Int) = look.calm[i] + (look.lively[i] - look.calm[i]) * lively
        hue = (hue + pace(0) * step).mod(1f)
        zoom = (zoom + pace(1) * step).mod(2f)
        shift = (shift + climb * step).mod(1f)
        for (i in bend.indices) {
            bend[i] = (bend[i] + pace(3 + i) * step).mod(2f)
            swell[i] = (swell[i] + pace(3 + look.bands + i) * step).mod(2f)
        }
        return blend < 1f || night != nightGoal
    }

    override fun draw() {
        for (i in 0 until look.bands) {
            val t = abs(bend[i] - 1f)
            for (k in 0..3) {
                val n = i * 4 + k
                // The tables hold how far a point hangs below the middle of its band.
                curve[n] = (i + .5f) / look.bands - (look.near[n] + (look.far[n] - look.near[n]) * t)
            }
            val w = abs(swell[i] - 1f)
            width1[i] = look.nearWidth[i] + (look.farWidth[i] - look.nearWidth[i]) * w
        }
        for (i in palette.indices) mixed[i] = before[i] + (palette[i] - before[i]) * blend
        program.use()
        program.set4("uCurve", curve, 0, look.bands)
        program.set1("uWidth", width1)
        program.set("uCenter", hue, (hue + 1f / 3f) % 1f, (hue + 2f / 3f) % 1f)
        program.set3("uColor", mixed, 0, mixed.size / 3)
        program.set("uZoom", 1f + (.95f - 1f) * abs(zoom - 1f))
        program.set("uShift", shift)
        program.set("uDark", night)
        screen.draw()
    }

    override fun delete() {
        program.delete()
        super.delete()
    }

    private companion object {
        val STOP = Ease.cubic(.36f, .01f, .38f, 1f)
    }
}

/** Paces are: colour, zoom, climb, then one per band for the bend and one per band for the width. */
internal class MusicLook private constructor(
    val bands: Int, val shades: Int, val near: FloatArray, val far: FloatArray,
    val nearWidth: FloatArray, val farWidth: FloatArray, val calm: FloatArray, val lively: FloatArray
) {
    /** With another number of bands, and bent more or less. They always fill the screen. */
    fun with(count: Int?, curve: Float): MusicLook {
        val n = count ?: bands
        if (n == bands && curve == 1f) return this
        val share = bands.toFloat() / n
        fun points(from: FloatArray) = FloatArray(n * 4) { from[it / 4 % bands * 4 + it % 4] * share * curve }
        fun widths(from: FloatArray) = FloatArray(n) { from[it % bands] * share }
        fun paces(from: FloatArray) = FloatArray(3 + 2 * n) {
            when {
                it < 3 -> from[it]
                it < 3 + n -> from[3 + (it - 3) % bands]
                else -> from[3 + bands + (it - 3 - n) % bands]
            }
        }
        return MusicLook(n, shades, points(near), points(far), widths(nearWidth), widths(farWidth), paces(calm), paces(lively))
    }

    companion object {
        fun of(variant: Int) = if (variant == 2) FLAT else SHADED

        val SHADED = MusicLook(
            4, 2,
            floatArrayOf(.09f, -.07f, .25f, .24f, -.08f, -.02f, -.05f, .11f, -.04f, .16f, .24f, .22f, .15f, .18f, .03f, .24f),
            floatArrayOf(0f, .19f, .18f, .13f, -.05f, .09f, .11f, .07f, .04f, .13f, .17f, .14f, .09f, .186f, .19f, .09f),
            floatArrayOf(.25f, .25f, .1891f, .2203f), floatArrayOf(.203f, .249f, .182f, .19f),
            floatArrayOf(2f, 1.8f, .7f, 2.5f, 2.3f, 2.2f, 2.6f, 1.614f, 1.857f, 1.708f, 1.953f),
            floatArrayOf(5f, 6.7f, 11.7f, 2.8f, 3f, 3.6f, 4f, 3f, 3.4f, 3.8f, 4.2f)
        )
        val FLAT = MusicLook(
            5, 1,
            floatArrayOf(-.06f, -.06f, .13f, .09f, -.09f, -.03f, -.08f, .09f, -.14f, -.01f, .096f, .08f, 0f, .03f, -.07f, .09f,
                -.06f, -.07f, .04f, .05f),
            floatArrayOf(0f, .12f, .17f, .02f, -.06f, .06f, .05f, .04f, -.06f, -.09f, .15f, .09f, -.09f, .02f, .03f, 0f,
                -.03f, .14f, .04f, .01f),
            floatArrayOf(.2f, .1692f, .185f, .2f, .1734f), floatArrayOf(.2f, .1969f, .171f, .2f, .1833f),
            floatArrayOf(2f, 1.8f, .8f, 2f, 2f, 1.681f, 1.837f, 2f, 1.972f, 1.932f, 1.877f, 1.934f, 1.925f),
            floatArrayOf(5f, 6.7f, 11.7f, 2.8f, 3f, 3.6f, 4f, 4.4f, 3f, 3.4f, 3.8f, 4.2f, 4.6f)
        )
    }
}
