package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.MusicColors.rgb
import com.eggfine.hypergo.alive.scene.MusicLook

/**
 * What the user can change about the wallpapers that are drawn from numbers, and how their scenes follow.
 * The places in the scenes are explained at the renderers.
 */
internal object AliveKnobs {
    val SERIES = listOf(AliveSeries.COSMIC, AliveSeries.PHOENIX, AliveSeries.BUBBLE, AliveSeries.MUSIC, AliveSeries.PHOTO, AliveSeries.WORD,
        AliveSeries.FLOW, AliveSeries.RIBBON)

    /** In the order in which they are drawn. */
    const val BALLS = 3

    const val X = "x"
    const val Y = "y"
    const val SIZE = "size"
    const val OPACITY = "opacity"
    const val SPIN = "spin"
    const val BUMPS = "bumps"
    const val DEPTH = "depth"
    const val TWIST = "twist"
    const val EDGE = "edge"
    const val WAVE = "wave"
    const val SHINE_WIDTH = "shine_width"
    const val SHINE_FORCE = "shine_force"
    const val SPEED = "speed"
    const val SWAY = "sway"
    const val LEAN = "lean"
    const val BANDS = "bands"
    const val CURVE = "curve"
    const val LIGHT = "light"
    const val DIM = "dim"
    const val LENS_SIZE = "lens_size"
    const val LENS_BLUR = "lens_blur"
    const val LENS_SPIN = "lens_spin"
    const val ROD_WIDTH = "rod_width"
    const val ROD_FORCE = "rod_force"
    const val GRAIN = "grain"
    const val FROST = "frost"
    const val BLUR = "blur"
    const val TEXT_SIZE = "text_size"
    const val TEXT_Y = "text_y"
    const val SPACING = "spacing"
    const val PIECES = "pieces"
    const val SCALE = "scale"
    const val TURN = "turn"
    const val COUNT = "count"
    const val WIDTH = "width"

    /** The name of a number that each ball has. */
    fun ofBall(ball: Int, key: String) = "ball$ball$key"

    fun of(series: AliveSeries): SeriesKnobs? = when (series) {
        AliveSeries.COSMIC -> KnobTables.cosmic
        AliveSeries.PHOENIX -> KnobTables.phoenix
        AliveSeries.BUBBLE -> KnobTables.bubble
        AliveSeries.MUSIC -> KnobTables.music
        AliveSeries.PHOTO -> KnobTables.photo
        AliveSeries.WORD -> KnobTables.word
        AliveSeries.FLOW -> KnobTables.flow
        AliveSeries.RIBBON -> KnobTables.ribbon
        AliveSeries.FLOWER -> null
    }

    fun colors(series: AliveSeries): List<ColorKnob> = of(series)?.colors.orEmpty()
    fun numbers(series: AliveSeries): List<NumberKnob> = of(series)?.numbers.orEmpty()
    fun number(series: AliveSeries, key: String): NumberKnob = numbers(series).first { it.key == key }

    /** Whether the series is made of scenes, which is lists of numbers. */
    fun hasScenes(series: AliveSeries) = colors(series).any { it.main >= 0 } && series != AliveSeries.MUSIC

    /** [scenes] are those of the base: three for the day and three for the night. */
    fun scenes(design: AliveDesign, scenes: List<FloatArray>): List<FloatArray> = List(scenes.size) { n ->
        val scene = AliveScene.entries[n % 3]
        val out = scenes[n].copyOf()
        for (knob in colors(design.series)) {
            val picked = design.pick(knob.key, scene, n >= 3) ?: continue
            val from = colorAt(scenes[picked.scene.ordinal + if (picked.night) 3 else 0], knob.main)
            for (place in knob.places) {
                var color = adapt(picked.color, from, colorAt(scenes[n], place))
                if (scene == AliveScene.AOD) color = atMost(color, knob.asleep)
                color.rgb().copyInto(out, place)
            }
        }
        for (knob in numbers(design.series)) design.numbers[knob.slot(scene)]?.let { knob.write(out, it.coerceIn(knob.range(scene))) }
        out
    }

    /** What a colour of the design looks like in a scene, or for music what it is. */
    fun colorAt(scene: FloatArray, place: Int): Int = ((scene[place] * 255f + .5f).toInt().coerceIn(0, 255) shl 16) or
        ((scene[place + 1] * 255f + .5f).toInt().coerceIn(0, 255) shl 8) or (scene[place + 2] * 255f + .5f).toInt().coerceIn(0, 255)

    /** [picked] was chosen where the original is [from]. This is how it looks where the original is [to]. */
    fun adapt(picked: Int, from: Int, to: Int): Int {
        val a = MusicColors.hsl(from)[2]
        val b = MusicColors.hsl(to)[2]
        if (a == b) return picked
        val (h, s, l) = MusicColors.hsl(picked)
        return rgb(h, s, (if (b < a) l * b / a else 1f - (1f - l) * (1f - b) / (1f - a)).coerceIn(0f, 1f))
    }

    private fun atMost(color: Int, light: Float): Int {
        val (h, s, l) = MusicColors.hsl(color)
        return if (l <= light) color else rgb(h, s, light)
    }

    private fun rgb(h: Float, s: Float, l: Float) = MusicColors.rgb(h, s, l)

    // Music has no scenes

    fun musicLook(design: AliveDesign?, variant: Int): MusicLook = MusicLook.of(variant).with(
        design?.numbers?.get(BANDS)?.toInt(), design?.numbers?.get(CURVE) ?: 1f)

    /** The three colours of the bands, or `null` for a new set every time. */
    fun musicColors(design: AliveDesign?): IntArray? {
        if (design == null || design.shuffle) return null
        return IntArray(3) { design.colors[KnobTables.music.colors[it].key] ?: return null }
    }

    /** Leaves out what does not exist or is out of range, as a stored or shared design may hold anything. */
    fun clean(design: AliveDesign): AliveDesign? {
        if (design.series !in SERIES) return null
        val places = listOf(null) + AliveScene.entries
        val slots = colors(design.series).flatMapTo(HashSet()) { knob -> places.flatMap { listOf(AliveDesign.slot(knob.key, it, false), AliveDesign.slot(knob.key, it, true)) } }
        val ranges = HashMap<String, ClosedFloatingPointRange<Float>>()
        for (knob in numbers(design.series)) for (scene in AliveScene.entries.reversed()) ranges[knob.slot(scene)] =
            if (knob.perScreen) knob.range(scene) else knob.range(AliveScene.UNLOCKED)
        return design.copy(
            colors = design.colors.filterKeys(slots::contains).mapValues { it.value and 0xffffff },
            numbers = design.numbers.filter { (key, value) -> key in ranges && value.isFinite() }.mapValues { (key, value) -> value.coerceIn(ranges.getValue(key)) },
            texts = of(design.series)!!.texts.mapNotNull { (key, most) -> design.texts[key]?.let { AliveFiles.cleanText(key, it, most) }?.let { key to it } }.toMap()
        )
    }
}
