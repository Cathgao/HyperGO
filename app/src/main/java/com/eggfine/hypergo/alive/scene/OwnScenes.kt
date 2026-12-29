package com.eggfine.hypergo.alive.scene

import com.eggfine.hypergo.alive.MusicColors
import com.eggfine.hypergo.alive.MusicColors.rgb

/** The scenes of the series that HyperGO adds. Each is a few colours, and everything else follows. */
internal object OwnScenes {
    private val FLOW = listOf(
        "FF8A5C FF5E7E 8E5BD9 FFC371", "5EC8F2 2F7FE0 BDEBE6 3FB7C9", "17C3A2 2C5FD8 7B4BE0 0E8FB0",
        "FFD3C4 FF9EAE FFE8D1 F6B6D9", "2F8F5B 8CC152 0F5E63 C9D86A", "1E2A35 35586A 101820 5E8C8A"
    ).map(::colors)

    /** The background from top to bottom, then the ribbons. */
    private val RIBBON = listOf(
        "0B0620 1C0B3E FF3D9A 8A4DFF 2FD0FF", "DCEBF7 A9CDEB FFFFFF 8FC4F0 5B97DB", "2A1206 5A2A0C FFB347 FF7A3C FFE29A",
        "EDE4FA C9B5EE B08CF0 8C6BDD F3C9EE", "050912 101B33 5E86D8 B8C7EA 2C4E9E", "E9EEE9 C4D4CB FFFFFF 9DBFAE D9C9A3"
    ).map(::colors)

    val FLOWS get() = FLOW.size
    val RIBBONS get() = RIBBON.size

    private fun colors(text: String) = text.split(' ').map { it.toInt(16) }

    fun flow(variant: Int): List<FloatArray> {
        val day = FLOW[variant - 1]
        val night = day.map(::late)
        // Each has folds of its own.
        val way = floatArrayOf(.35f, -.75f, 1.35f, -.2f, 2.2f, -1.3f)[variant - 1]
        val size = floatArrayOf(1.15f, .95f, 1.3f, .85f, 1.2f, 1.05f)[variant - 1]
        // Scale, bend, turn, sheen, light, radius, middle, pace.
        val asleep = floatArrayOf(1.5f, .6f, way, .4f, .6f, .39f, 0f, .31f, .7f)
        val lock = floatArrayOf(size, .55f, way, .55f, 1f, 2f, 0f, 0f, 1f)
        val home = floatArrayOf(size * .62f, .5f, way + .55f, .25f, 1f, 2f, 0f, 0f, .8f)
        return listOf(scene(day, asleep), scene(day, lock), scene(day, home), scene(night, asleep.copyOf().also { it[4] = .85f }), scene(night, lock), scene(night, home))
    }

    fun ribbon(variant: Int): List<FloatArray> {
        val day = RIBBON[variant - 1]
        val dark = MusicColors.hsl(day[0])[2] < .3f
        // Light backgrounds become dark at night, and dark ones a little darker.
        val night = day.take(2).map { darker(it, if (dark) .6f else .16f) } + day.drop(2).map { darker(it, if (dark) .7f else .55f) }
        val black = listOf(0, 0)
        // Each has waves of its own, and every other one leans the other way.
        val along = variant * 1.7f
        val lean = if (variant % 2 == 1) .32f else -.26f
        val solid = if (dark) .62f else .7f
        // Count, distance, thickness, waves, their length, turn, height, how solid, line, pace, shift.
        val asleep = floatArrayOf(3f, .07f, .035f, .035f, 3.4f, .12f, .05f, .5f, .75f, .7f, along)
        val lock = floatArrayOf(6f, .55f, .2f, .085f, 3f, lean, -.12f, solid, .8f, 1f, along)
        val home = floatArrayOf(5f, .95f, .42f, .14f, 2f, -lean * .8f, -.02f, solid * .8f, .3f, .8f, along + .9f)
        return listOf(scene(black + day.drop(2), asleep), scene(day, lock), scene(day, home), scene(black + night.drop(2), asleep), scene(night, lock), scene(night, home))
    }

    /** Towards a deep blue, as yellow would only turn to olive. */
    private fun late(color: Int): Int = intArrayOf(16, 8, 0).fold(0) { all, shift ->
        all or (((color shr shift and 255) * .38f + (0x10143c shr shift and 255) * .3f).toInt() shl shift)
    }

    private fun darker(color: Int, share: Float): Int = MusicColors.hsl(color).let { (h, s, l) -> MusicColors.rgb(h, s * .92f, l * share) }

    private fun scene(colors: List<Int>, shape: FloatArray) = colors.flatMap { it.rgb().asList() }.toFloatArray() + shape
}
