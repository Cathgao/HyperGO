package com.eggfine.hypergo.hook.rules.systemui.media

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Makes the background of a media card out of a small copy of the cover: soft, a little more colourful, and dark enough
 * for white text. Works on plain pixels, away from the main thread.
 */
internal object CoverTones {
    /** The longer side of the copy. The card is about eleven times as wide, which softens it further. */
    const val SIZE = 96
    const val RADIUS = 5

    /** The most light that the bright parts of the cover may give, where white gives 1. White text then stands out about five to one. */
    private const val BRIGHTEST = 0.15f

    /** Even a dark cover becomes a little darker, so that text never stands on its details. */
    private const val MOST = 0.8f
    private const val COLOUR = 1.3f

    /** The light that each value of a channel gives. */
    private val light = FloatArray(256) { (it / 255f).pow(GAMMA) }

    /** Changes [pixels] in place. */
    fun prepare(pixels: IntArray, width: Int, height: Int) {
        flatten(pixels)
        blur(pixels, width, height, RADIUS)
        for (i in pixels.indices) pixels[i] = each(pixels[i]) { value, grey -> grey + (value - grey) * COLOUR }
        val share = share(pixels)
        for (i in pixels.indices) pixels[i] = each(pixels[i]) { value, _ -> value * share }
    }

    /** How much of its brightness the picture may keep. */
    fun share(pixels: IntArray): Float {
        val counts = IntArray(256)
        for (pixel in pixels) counts[(lightOf(pixel) * 255).roundToInt().coerceIn(0, 255)]++
        // A few bright spots do not count.
        var left = pixels.size / 20
        var level = 255
        while (level > 0 && left >= counts[level]) left -= counts[level--]
        return (BRIGHTEST * 255 / level.coerceAtLeast(1)).pow(1 / GAMMA).coerceAtMost(MOST)
    }

    private fun lightOf(pixel: Int): Float =
        0.2126f * light[pixel shr 16 and 0xFF] + 0.7152f * light[pixel shr 8 and 0xFF] + 0.0722f * light[pixel and 0xFF]

    /** Changes every channel of [pixel], also by how bright the pixel is as a whole. */
    private inline fun each(pixel: Int, change: (Float, Float) -> Float): Int {
        val red = pixel shr 16 and 0xFF
        val green = pixel shr 8 and 0xFF
        val blue = pixel and 0xFF
        val grey = 0.299f * red + 0.587f * green + 0.114f * blue
        return OPAQUE or (part(change(red.toFloat(), grey)) shl 16) or (part(change(green.toFloat(), grey)) shl 8) or part(change(blue.toFloat(), grey))
    }

    private fun part(value: Float): Int = value.roundToInt().coerceIn(0, 255)

    /** Puts black behind what is transparent. */
    private fun flatten(pixels: IntArray) {
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val alpha = pixel ushr 24
            if (alpha == 0xFF) continue
            fun part(shift: Int) = (pixel shr shift and 0xFF) * alpha / 255 shl shift
            pixels[i] = OPAQUE or part(16) or part(8) or part(0)
        }
    }

    /** Three boxes after one another are close to a round blur. */
    private fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        if (width < 2 || height < 2) return
        val other = IntArray(pixels.size)
        repeat(3) {
            smear(pixels, other, width, height, 1, width, radius)
            smear(other, pixels, height, width, width, 1, radius)
        }
    }

    /** Averages along [count] pixels that are [step] apart, on [lines] lines that are [stride] apart. The edges go on as they are. */
    private fun smear(from: IntArray, to: IntArray, count: Int, lines: Int, step: Int, stride: Int, radius: Int) {
        val size = 2 * radius + 1
        for (line in 0 until lines) {
            val start = line * stride
            fun at(i: Int) = from[start + i.coerceIn(0, count - 1) * step]
            var red = 0
            var green = 0
            var blue = 0
            for (i in -radius..radius) {
                val pixel = at(i)
                red += pixel shr 16 and 0xFF
                green += pixel shr 8 and 0xFF
                blue += pixel and 0xFF
            }
            for (i in 0 until count) {
                to[start + i * step] = OPAQUE or (red / size shl 16) or (green / size shl 8) or blue / size
                val gone = at(i - radius)
                val next = at(i + radius + 1)
                red += (next shr 16 and 0xFF) - (gone shr 16 and 0xFF)
                green += (next shr 8 and 0xFF) - (gone shr 8 and 0xFF)
                blue += (next and 0xFF) - (gone and 0xFF)
            }
        }
    }

    private const val GAMMA = 2.2f
    private const val OPAQUE = 0xFF shl 24
}
