package com.eggfine.hypergo.ui.festive

import android.graphics.Canvas
import android.graphics.Path
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.ui.light.TreeShape
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** What the app looks like today, or `null` on an ordinary day. */
internal val LocalFestivity = staticCompositionLocalOf<Festivity?> { null }

/** A [festival] while it lasts: the mark, particles and Capy. A preview has nobody living in it. */
@Stable
internal class Festivity(val festival: Festival, val isPreview: Boolean, val art: FestivalArt?) {
    var opened by mutableStateOf(false)
        private set

    fun tap(animate: Boolean) {
        if (festival == Festival.QINGMING) return
        if (festival == Festival.APRIL_FOOLS && opened) return
        opened = true
        if (animate) scenery.chase()
    }

    /** Whether the arrows have changed shape. They do so once, soon after the app opens. */
    var isRaised by mutableStateOf(isPreview)
    private var currentNumber by mutableStateOf(0)
    var number: Int
        get() = currentNumber
        set(value) {
            if (currentNumber > 0 && value == 0 && festival == Festival.NEW_YEAR) scenery.chase()
            currentNumber = value
        }

    /** The tree behind the home page, for the themes where the light fills it. */
    var homeTree: TreeShape? = null

    val paint = SnowPaint()
    val scenery = Scenery(paint, isSettled = isPreview)
    val capy = CapyWorld(paint, scenery, art)
    val target = FestivalTarget()
    val weather = FestivalWeather(festival, art)
}

/** Everything that is drawn into the light: snow, the lights of the tree, its star, and the snow in the logo. */
internal class Scenery(private val paint: SnowPaint, isSettled: Boolean) {
    private class Flake(var x: Float, var y: Float, val depth: Float, val phase: Float)

    /** One of the snowflakes in the logo, and where it lies. */
    private class Grain(val homeX: Float, val homeY: Float, val size: Float) {
        var x = homeX
        var y = homeY
        var speedX = 0f
        var speedY = 0f
    }

    private val random = Random(24)
    private val flakes = List(64) {
        Flake(random.nextFloat(), random.nextFloat(), random.nextFloat().pow(1.6f), random.nextFloat() * 6.3f)
    }
    private val grains = List(90) {
        val y = (random.nextFloat() * 2f - 1f) * 0.17f
        Grain(-0.285f + random.nextFloat() * 0.07f * (1f - (y / 0.2f).pow(2)), y, 0.6f + random.nextFloat())
    }
    private val path = Path()
    var time = 3f
        private set

    /** Seconds since the tree stands. */
    var age = if (isSettled) 9f else 0f
        private set

    /** Seconds since the lights last ran up the tree. */
    var pulse = 9f
        private set
    private val flashes = FloatArray(LAMPS)

    fun settle() {
        age = 9f
        pulse = 9f
        flashes.fill(0f)
        for (grain in grains) grain.rest()
    }

    /** Lets the lights run from the bottom to the star. */
    fun chase() {
        pulse = 0f
    }

    fun shine() {
        pulse = 0.75f
    }

    fun flash(lamp: Int) {
        if (lamp in flashes.indices) flashes[lamp] = 1.3f
    }

    /** Throws up the snow in the logo. */
    fun whirl() {
        chase()
        for (grain in grains) {
            grain.speedX = 0.22f + random.nextFloat() * 0.34f
            grain.speedY = (random.nextFloat() - 0.5f) * 0.5f
        }
    }

    fun advance(seconds: Float, tree: TreeShape?, winter: Boolean = true) {
        time += seconds
        pulse += seconds
        if (!winter) return
        for (i in flashes.indices) flashes[i] = max(0f, flashes[i] - seconds)
        if (tree != null && tree.risen > 0.97f) age += seconds
        for (flake in flakes) {
            flake.y += seconds * (14f + 34f * flake.depth) / SNOW_HEIGHT
            if (flake.y > 1.03f) {
                flake.y = -0.03f
                flake.x = random.nextFloat()
            }
        }
        for (grain in grains) grain.advance(seconds)
    }

    private fun Grain.rest() {
        x = homeX
        y = homeY
        speedX = 0f
        speedY = 0f
    }

    private fun Grain.advance(seconds: Float) {
        if (speedX == 0f && speedY == 0f && x <= homeX) return
        speedX = (speedX - 0.16f * seconds) * (1f - 1.5f * seconds)
        speedY = speedY * (1f - 1.2f * seconds) + sin(time * 2f + size * 40f) * 0.10f * seconds
        x += speedX * seconds
        y += speedY * seconds
        // The logo gets wider towards the opening.
        val wide = if (x < -0.03f) mix(0.15f, 0.29f, ((x + 0.29f) / 0.26f).coerceIn(0f, 1f)) else 0.27f
        if (abs(y) > wide) {
            y = if (y > 0f) wide else -wide
            speedY *= -0.4f
        }
        if (x > 0.36f) speedX = -abs(speedX) * 0.2f
        if (x <= homeX) {
            x = homeX
            speedX = 0f
            speedY = 0f
        }
    }

    /**
     * Snow on a page or card of [width] and [height] dp. It is thinner where text stands, down to [textBottom],
     * and falls only while something [moves].
     */
    fun drawSnow(canvas: Canvas, width: Float, height: Float, strength: Float, textBottom: Float, moves: Boolean, isDark: Boolean) {
        if (!moves) return
        val count = if (height < 300f) flakes.size / 3 else flakes.size
        for (i in 0 until count) {
            val flake = flakes[i]
            val x = flake.x * width + sin(time * 0.55f + flake.phase) * (6f + 12f * flake.depth)
            val part = flake.y * SNOW_HEIGHT / height
            val y = part % 1.06f * height
            val calm = if (x < width * 0.56f && y < textBottom) 0.35f else 1f
            val alpha = strength * calm * (0.45f + 0.5f * flake.depth) * (1f - 0.55f * ((y / height - 0.35f) / 0.5f).coerceIn(0f, 1f))
            val radius = (3f + 8.5f * flake.depth) / 2f
            if (flake.depth < 0.5f) {
                paint.flake(canvas, x, y, radius, alpha, isDark)
            } else {
                val turn = Math.toDegrees((flake.phase + time * if (flake.phase > 3f) 0.25f else -0.25f).toDouble()).toFloat()
                paint.crystal(canvas, x, y, radius * 1.24f, turn, alpha, isDark)
            }
        }
    }

    /** The lights and the star. [unit] is the width in dp that [tree] is measured in. */
    fun drawLights(canvas: Canvas, tree: TreeShape, unit: Float, isDark: Boolean) {
        if (tree.risen < 0.5f || tree.shown <= 0.02f) return
        val size = tree.size * unit
        val start = age
        tree.forEachLamp { index, x, y, layer, isEnd ->
            val order = layer * 2 + if (isEnd) 0 else 1
            val lit = ((start - order * 0.13f) / 0.3f).coerceIn(0f, 1f) * tree.shown
            if (lit > 0f) {
                val wave = max(0f, 1f - abs(pulse * 5f - order - 0.6f) / 1.3f).coerceAtLeast(flashes[index])
                val bright = lit * (0.62f + 0.23f * sin(time * 1.7f + index * 2.1f) + 0.9f * wave)
                paint.lamp(
                    canvas, x * unit, y * unit, size * 0.02f, size * (0.06f + 0.045f * wave),
                    index % 3, lit, bright, isDark
                )
            }
        }
        val up = ((start - 0.75f) / 0.45f).coerceIn(0f, 1f)
        if (up <= 0f) return
        val x = tree.x(tree.starX, 0f) * unit
        val y = tree.y(tree.starX, 0f) * unit
        val shine = max(0f, 1f - abs(pulse - 1.25f) / 0.45f)
        paint.starGlow(canvas, x, y, size * (0.21f + 0.15f * shine + 0.015f * sin(time * 1.3f)), up * tree.shown * if (isDark) 0.9f else 0.75f)
        paint.star(canvas, x, y, size * 0.078f * overshoot(up) * (1f + 0.14f * shine) * tree.shown)
    }

    /** What has fallen into the logo. */
    fun drawBowl(canvas: Canvas, tree: TreeShape, unit: Float, isDark: Boolean) {
        val amount = (age / 1.2f).coerceIn(0f, 1f) * tree.risen * tree.logo * tree.shown
        if (amount <= 0.02f) return
        path.rewind()
        fun add(x: Float, y: Float) {
            val px = tree.x(x, y) * unit
            val py = tree.y(x, y) * unit
            if (path.isEmpty) path.moveTo(px, py) else path.lineTo(px, py)
        }
        add(-0.29f, -0.172f)
        for (i in 0..16) {
            val y = mix(-0.185f, 0.185f, i / 16f)
            add(-0.29f + (0.03f + 0.042f * (1f - (y / 0.185f).pow(2)) + 0.006f * sin(i * 1.9f)) * amount, y)
        }
        add(-0.29f, 0.172f)
        path.close()
        val size = tree.size * unit
        val bottom = tree.y(-0.29f, 0f) * unit
        paint.snow(canvas, path, bottom - size * 0.08f, bottom, isDark, amount)
        for (grain in grains) {
            val x = tree.x(grain.x, grain.y) * unit
            val y = tree.y(grain.x, grain.y) * unit
            val radius = size * 0.015f * grain.size
            if (grain.x > grain.homeX + 0.02f && !isDark) paint.flake(canvas, x, y, radius, amount, false) else paint.grain(canvas, x, y, radius, amount)
        }
    }

    private companion object {
        const val LAMPS = 10

        /** Speeds are meant for a page of this height, in dp. */
        const val SNOW_HEIGHT = 784f
    }
}
