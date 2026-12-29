package com.eggfine.hypergo.alive

import android.content.Context
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Whole designs at a touch: from three colours that go together, and by chance. */
internal object AliveIdeas {
    /** A new design of the user. Photos and words begin as they are in the wallpaper that is there for all. */
    suspend fun start(context: Context, from: AliveWallpaper, name: String): AliveDesign {
        val design = AliveDesign(AliveDesign.newId(), name, from.id)
        val settings = AliveSettings.of(context)
        return when (from.series) {
            // It has no colours of its own to start from.
            AliveSeries.MUSIC -> paint(design, MusicColors.random())
            AliveSeries.WORD -> design.copy(
                numbers = mapOf(WordSetup.STYLE to settings.int(WordSetup.STYLE), WordSetup.LAYOUT to settings.int(WordSetup.LAYOUT),
                    WordSetup.VERTICAL to settings.int(WordSetup.VERTICAL, 1)).mapValues { it.value.toFloat() },
                texts = mapOf(WordSetup.TEXT to settings.text(WordSetup.TEXT, WordSetup.DEFAULT_TEXT),
                    WordSetup.FONT to if (OriginalFiles.hasStrokes(context)) WordFont.ORIGINAL else WordFont.SANS)
            )
            AliveSeries.PHOTO -> withContext(Dispatchers.IO) {
                val setup = PhotoSetup.of(context)
                design.copy(
                    numbers = mapOf(PhotoSetup.AOD to setup.aod.toFloat(), PhotoSetup.LOCK to setup.lock.toFloat(), PhotoSetup.HOME to setup.home.toFloat(),
                        PhotoSetup.LOCK_COLOR to setup.lockColor.toFloat(), PhotoSetup.HOME_COLOR to setup.homeColor.toFloat(),
                        PhotoSetup.SHIFT to setup.shift, PhotoSetup.HOME_SHIFT to setup.homeShift),
                    texts = listOfNotNull(AliveFiles.keepPhoto(context, false)?.let { PhotoSetup.PHOTO to it },
                        AliveFiles.keepPhoto(context, true)?.let { PhotoSetup.HOME_PHOTO to it }).toMap()
                )
            }
            else -> design
        }
    }

    /** All colours anew from [palette]. */
    fun paint(design: AliveDesign, palette: IntArray): AliveDesign {
        val brush = Brush(palette)
        val colors = when (design.series) {
            AliveSeries.COSMIC -> brush.cosmic()
            AliveSeries.PHOENIX -> brush.phoenix()
            AliveSeries.BUBBLE -> brush.bubble()
            AliveSeries.WORD -> brush.word()
            AliveSeries.FLOW -> brush.flow()
            AliveSeries.RIBBON -> brush.ribbon()
            AliveSeries.PHOTO -> mapOf("play1" to palette[0], "play2" to palette[1], "play3" to palette[2], "flat_lock" to palette[0], "flat_home" to palette[0])
            else -> KnobTables.music.colors.mapIndexed { i, knob -> knob.key to palette[i] }.toMap()
        }
        return design.copy(colors = colors, ownScreens = false, ownNight = false, shuffle = false)
    }

    private class Brush(palette: IntArray) {
        private val a = palette[0]
        private val b = palette[1]
        private val c = palette[2]
        private val isLight = palette.map { MusicColors.hsl(it)[2] }.average() > .68

        private fun tone(color: Int, light: Float, least: Float = 0f): Int {
            val (h, s, l) = MusicColors.hsl(color)
            // Pale and dark colours have a high saturation by number only, and would glare in the middle.
            val same = s * (1f - abs(2f * l - 1f)) / (1f - abs(2f * light - 1f))
            return MusicColors.rgb(h, if (s < .06f) s else min(s, max(same, .35f)).coerceAtLeast(least), light)
        }

        /** Large areas side by side stay close in hue. The contrast is left to the lights. */
        private fun close(most: Float): Int {
            val (own, grey, _) = MusicColors.hsl(a)
            fun far(color: Int) = MusicColors.hsl(color).let { (h, s, _) -> if (s < .06f || grey < .06f) 0f else abs((h - own + 540f).mod(360f) - 180f) }
            return listOf(b, c).minBy(::far).takeIf { far(it) <= most } ?: a
        }

        private fun lively(color: Int): Int = MusicColors.hsl(color).let { (h, s, l) -> MusicColors.rgb(h, s, l.coerceIn(.35f, .8f)) }

        fun cosmic() =
            if (isLight) mapOf("back1" to tone(close(40f), .8f), "back2" to tone(a, .72f), "body" to tone(a, .74f), "line1" to lively(b),
                "line2" to lively(c), "line3" to lively(a), "shine" to tone(c, .96f))
            else mapOf("back1" to tone(a, .1f), "back2" to tone(close(40f), .45f), "body" to tone(a, .25f), "line1" to lively(b),
                "line2" to lively(a), "line3" to lively(c), "shine" to tone(c, .85f))

        /** The lines are the lit side of the face and the veils a second light on it, so most of them are dark. */
        fun phoenix() =
            if (isLight) mapOf("back1" to tone(close(40f), .72f), "back2" to tone(a, .72f), "body" to tone(c, .85f), "line1" to tone(a, .4f, .5f),
                "line2" to tone(b, .62f, .4f), "line3" to tone(c, .62f, .5f), "shine" to tone(b, .78f),
                "veil1" to tone(a, .4f), "veil2" to tone(b, .35f), "veil3" to tone(c, .6f), "veil4" to tone(a, .55f))
            else mapOf("back1" to tone(a, .02f), "back2" to tone(close(40f), .1f), "body" to tone(c, .8f), "line1" to tone(a, .17f, .6f),
                "line2" to tone(close(60f), .09f, .5f), "line3" to tone(b, .42f, .6f), "shine" to tone(c, .32f),
                "veil1" to tone(a, .13f), "veil2" to tone(c, .42f, .5f), "veil3" to tone(b, .6f, .5f), "veil4" to tone(a, .24f))

        fun bubble() = mapOf("back1" to lively(a), "back2" to lively(close(60f)), "back3" to lively(a)) + (0 until AliveKnobs.BALLS).flatMap { ball ->
            val turn = listOf(b, c, a)
            listOf("ball${ball}a" to tone(turn[ball], .82f, .7f), "ball${ball}b" to tone(turn[(ball + 1) % 3], .66f, .6f),
                "ball${ball}c" to tone(turn[(ball + 2) % 3], .68f, .6f))
        }

        fun flow() = mapOf("flow1" to lively(a), "flow2" to lively(close(70f)), "flow3" to lively(c), "flow4" to lively(b))

        fun ribbon() =
            if (isLight) mapOf("back1" to tone(a, .92f), "back2" to tone(close(40f), .78f), "line1" to tone(b, .9f), "line2" to tone(a, .72f, .4f), "line3" to tone(c, .6f, .4f))
            else mapOf("back1" to tone(a, .05f), "back2" to tone(close(40f), .13f), "line1" to tone(b, .62f, .6f), "line2" to tone(a, .58f, .6f), "line3" to tone(c, .66f, .5f))

        /** Strokes stand out from the ground, and the text can be read on black. */
        fun word(): Map<String, Int> {
            val near = close(60f)
            fun ground(color: Int) = MusicColors.hsl(color).let { (h, s, l) -> MusicColors.rgb(h, s, l.coerceIn(.3f, .8f)) }
            val light = listOf(a, near).map { MusicColors.hsl(ground(it))[2] }.average()
            fun stroke(color: Int, step: Float) = tone(color, if (light > .58f) .36f + step else .8f - step, .3f)
            return mapOf("back1" to ground(a), "back2" to ground(near), "back3" to tone(near, (MusicColors.hsl(ground(near))[2] + .1f).coerceAtMost(.82f)),
                "ink1" to tone(a, .68f), "ink2" to tone(b, .6f), "stroke1" to stroke(c, 0f), "stroke2" to stroke(b, .04f), "stroke3" to stroke(c, .1f))
        }
    }

    /** Another set of colours, and a shape that is a little different. [scenes] are those of the base, if it has any. */
    fun surprise(design: AliveDesign, scenes: List<FloatArray>?, random: Random = Random, clips: Boolean = false): AliveDesign {
        fun some(low: Float, high: Float) = low + (high - low) * random.nextFloat()
        // What the user wrote or placed stays.
        val numbers = LinkedHashMap(if (design.series == AliveSeries.PHOTO || design.series == AliveSeries.WORD) design.numbers else emptyMap())
        fun put(key: String, value: Float, scene: AliveScene = AliveScene.KEYGUARD) {
            val knob = AliveKnobs.number(design.series, key)
            numbers[knob.slot(scene)] = value.coerceIn(knob.range(scene))
        }
        fun near(key: String, by: Float, scene: AliveScene) = put(key, AliveKnobs.number(design.series, key).read(scenes!![scene.ordinal]) + some(-by, by), scene)
        when (design.series) {
            AliveSeries.COSMIC -> {
                // To one side, or a large one would hide its own edge.
                put(AliveKnobs.X, some(.38f, .85f) * if (random.nextBoolean()) 1f else -1f)
                put(AliveKnobs.Y, some(-.4f, .3f))
                put(AliveKnobs.SIZE, some(.75f, 1.4f))
                put(AliveKnobs.BUMPS, some(.4f, 1.7f))
                put(AliveKnobs.EDGE, some(.6f, 1.6f))
                put(AliveKnobs.WAVE, some(.5f, 2f))
                put(AliveKnobs.SPIN, some(.6f, 1.6f))
            }
            AliveSeries.PHOENIX -> {
                for (scene in listOf(AliveScene.KEYGUARD, AliveScene.UNLOCKED)) {
                    near(AliveKnobs.SIZE, .5f, scene)
                    near(AliveKnobs.X, .35f, scene)
                    near(AliveKnobs.Y, .2f, scene)
                }
                put(AliveKnobs.DEPTH, some(.6f, 1.4f))
                put(AliveKnobs.TWIST, some(.4f, 2.2f))
            }
            AliveSeries.BUBBLE -> for (scene in listOf(AliveScene.KEYGUARD, AliveScene.UNLOCKED)) for (ball in 0 until AliveKnobs.BALLS) {
                near(AliveKnobs.ofBall(ball, AliveKnobs.X), .28f, scene)
                near(AliveKnobs.ofBall(ball, AliveKnobs.Y), .16f, scene)
                near(AliveKnobs.ofBall(ball, AliveKnobs.SIZE), .14f, scene)
            }
            AliveSeries.FLOW -> {
                put(AliveKnobs.SCALE, some(.6f, 1.6f))
                put(AliveKnobs.CURVE, some(.5f, 1.6f))
                put(AliveKnobs.TURN, some(-80f, 80f))
                put(AliveKnobs.SHINE_FORCE, some(.3f, 1.6f))
            }
            AliveSeries.RIBBON -> {
                for (scene in listOf(AliveScene.KEYGUARD, AliveScene.UNLOCKED)) {
                    near(AliveKnobs.Y, .12f, scene)
                    near(AliveKnobs.SIZE, .2f, scene)
                    put(AliveKnobs.X, some(-2f, 2f), scene)
                    put(AliveKnobs.COUNT, random.nextInt(3, 9).toFloat(), scene)
                }
                put(AliveKnobs.WIDTH, some(.6f, 1.7f))
                put(AliveKnobs.WAVE, some(.6f, 1.8f))
                put(AliveKnobs.CURVE, some(.6f, 1.6f))
                put(AliveKnobs.TURN, some(-45f, 45f))
            }
            AliveSeries.MUSIC -> {
                put(AliveKnobs.BANDS, random.nextInt(3, 7).toFloat())
                put(AliveKnobs.CURVE, some(.5f, 1.6f))
            }
            AliveSeries.PHOTO -> {
                val shapes = if (clips) PhotoSetup.AOD_CLIPS.toList() else emptyList()
                put(PhotoSetup.AOD, (shapes + PhotoSetup.AOD_LENS).random(random).toFloat())
                put(PhotoSetup.LOCK, random.nextInt(PhotoSetup.LOCK_RODS, PhotoSetup.LOCK_FLAT).toFloat())
                put(PhotoSetup.HOME, (PhotoSetup.HOME_MOVING + PhotoSetup.HOME_BLUR).random(random).toFloat())
                put(AliveKnobs.ROD_WIDTH, some(.7f, 2.4f))
                put(AliveKnobs.ROD_FORCE, some(.6f, 1.8f))
                put(AliveKnobs.WAVE, some(.4f, 1.8f))
                put(AliveKnobs.GRAIN, some(.7f, 2f))
                put(AliveKnobs.FROST, some(.7f, 1.8f))
                put(AliveKnobs.BLUR, some(.7f, 2f))
                // The colours are those of the photo.
                return design.copy(numbers = numbers, colors = design.colors - setOf("play1", "play2", "play3"))
            }
            AliveSeries.WORD -> {
                put(WordSetup.LAYOUT, random.nextInt(10000).toFloat())
                put(AliveKnobs.PIECES, some(.85f, 1.25f))
            }
            else -> Unit
        }
        return paint(design, MusicColors.random(random)).copy(numbers = numbers)
    }
}
