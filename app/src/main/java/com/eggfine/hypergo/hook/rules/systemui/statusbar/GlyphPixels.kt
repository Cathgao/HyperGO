package com.eggfine.hypergo.hook.rules.systemui.statusbar

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The tools of NotificationGlyphs: plain arrays with one entry per pixel, row by row. Nothing here is from Android, so
 * that it runs in tests.
 */

/** The pixels of a picture as 0xAARRGGBB, without the alpha multiplied in. */
internal class GlyphPicture(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(width > 0 && height > 0 && pixels.size == width * height)
    }

    fun alpha(): FloatArray = FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
}

/** A part of a picture. It may reach out of it, where there is nothing. */
internal class GlyphBox(val left: Int, val top: Int, val width: Int, val height: Int) {
    val longSide: Int get() = max(width, height)
    val shortSide: Int get() = min(width, height)

    /** The smallest square around this, with this in its middle. */
    fun square(): GlyphBox = GlyphBox(left - (longSide - width) / 2, top - (longSide - height) / 2, longSide, longSide)
}

/** How pixels are weighed when a picture changes its size. */
internal enum class GlyphFilter(val reach: Double) {
    AREA(.5) {
        override fun weight(x: Double): Double = if (x > -.5 && x <= .5) 1.0 else 0.0
    },
    CUBIC(2.0) {
        override fun weight(x: Double): Double {
            val t = abs(x)
            return when {
                t < 1.0 -> (1.5 * t - 2.5) * t * t + 1.0
                t < 2.0 -> -.5 * (((t - 5.0) * t + 8.0) * t - 4.0)
                else -> 0.0
            }
        }
    },

    /** The sharpest one, for what is drawn in the end. */
    LANCZOS(3.0) {
        override fun weight(x: Double): Double = if (abs(x) < 3.0) sinc(x) * sinc(x / 3.0) else 0.0
    };

    abstract fun weight(x: Double): Double
}

private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

/** Which of [length] pixels go into each of [size] new ones, and how much. */
internal class GlyphWeights(length: Int, size: Int, filter: GlyphFilter) {
    val first = IntArray(size)
    val of: Array<FloatArray>

    init {
        val scale = length.toDouble() / size
        val stretch = max(scale, 1.0)
        val reach = filter.reach * stretch
        of = Array(size) { i ->
            val center = (i + .5) * scale
            val from = (center - reach + .5).toInt().coerceIn(0, length - 1)
            val to = (center + reach + .5).toInt().coerceIn(from + 1, length)
            first[i] = from
            val weights = DoubleArray(to - from) { filter.weight((from + it - center + .5) / stretch) }
            val sum = weights.sum()
            FloatArray(weights.size) { if (sum != 0.0) (weights[it] / sum).toFloat() else 1f / weights.size }
        }
    }
}

/** The part [box] of the [width] times [height] numbers that [value] gives, in the size [outWidth] times [outHeight]. */
internal inline fun resample(
    width: Int, height: Int, box: GlyphBox, outWidth: Int, outHeight: Int, filter: GlyphFilter, value: (Int) -> Float
): FloatArray {
    val across = GlyphWeights(box.width, outWidth, filter)
    val down = GlyphWeights(box.height, outHeight, filter)
    val rows = FloatArray(outWidth * box.height)
    for (y in 0 until box.height) {
        val row = box.top + y
        if (row < 0 || row >= height) continue
        for (x in 0 until outWidth) {
            val weights = across.of[x]
            val first = box.left + across.first[x]
            var sum = 0f
            for (k in weights.indices) {
                val column = first + k
                if (column in 0 until width) sum += weights[k] * value(row * width + column)
            }
            rows[y * outWidth + x] = sum
        }
    }
    val out = FloatArray(outWidth * outHeight)
    for (y in 0 until outHeight) {
        val weights = down.of[y]
        val first = down.first[y]
        for (x in 0 until outWidth) {
            var sum = 0f
            for (k in weights.indices) sum += weights[k] * rows[(first + k) * outWidth + x]
            out[y * outWidth + x] = sum
        }
    }
    return out
}

/** Colours in CIE Lab, where distances are about as large as they look. */
internal class LabColours(val l: FloatArray, val a: FloatArray, val b: FloatArray) {
    fun distance(i: Int, l: Float, a: Float, b: Float): Float {
        val dl = this.l[i] - l
        val da = this.a[i] - a
        val db = this.b[i] - b
        return sqrt(dl * dl + da * da + db * db)
    }
}

/** A square picture, taken apart into its alpha from 0 to 1 and its colours. */
internal class GlyphSheet(val alpha: FloatArray, val colours: LabColours) {
    companion object {
        private val LINEAR = FloatArray(256) {
            val c = it / 255f
            if (c <= .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)
        }

        private fun bend(x: Float): Float = if (x > .008856f) cbrt(x) else 7.787f * x + 16f / 116f

        /** The square [box] of [picture], [size] pixels wide. */
        fun of(picture: GlyphPicture, box: GlyphBox, size: Int): GlyphSheet {
            val pixels = picture.pixels
            val filter = if (box.width > size) GlyphFilter.AREA else GlyphFilter.CUBIC
            val alpha = resample(picture.width, picture.height, box, size, size, filter) { (pixels[it] ushr 24) / 255f }
            for (i in alpha.indices) alpha[i] = alpha[i].coerceIn(0f, 1f)
            // Weighed by the alpha, or else the colour of what cannot be seen would bleed into the edges.
            fun channel(shift: Int): IntArray {
                val sums = resample(picture.width, picture.height, box, size, size, filter) {
                    val pixel = pixels[it]
                    (pixel ushr 24) / 255f * ((pixel ushr shift) and 0xFF)
                }
                return IntArray(sums.size) { if (alpha[it] < .002f) 0 else (sums[it] / alpha[it]).roundToInt().coerceIn(0, 255) }
            }
            return GlyphSheet(alpha, lab(channel(16), channel(8), channel(0)))
        }

        private fun lab(red: IntArray, green: IntArray, blue: IntArray): LabColours {
            val l = FloatArray(red.size)
            val a = FloatArray(red.size)
            val b = FloatArray(red.size)
            for (i in red.indices) {
                val r = LINEAR[red[i]]
                val g = LINEAR[green[i]]
                val v = LINEAR[blue[i]]
                val x = bend((.4124f * r + .3576f * g + .1805f * v) / .9505f)
                val y = bend(.2126f * r + .7152f * g + .0722f * v)
                val z = bend((.0193f * r + .1192f * g + .9505f * v) / 1.089f)
                l[i] = 116f * y - 16f
                a[i] = 500f * (x - y)
                b[i] = 200f * (y - z)
            }
            return LabColours(l, a, b)
        }
    }
}

/** The number of the part that each pixel belongs to, from 1, or 0 for none. [sizes] goes by the same numbers. */
internal class GlyphParts(val of: IntArray, val sizes: IntArray) {
    val count: Int get() = sizes.size - 1
}

/** What can be done with masks and numbers of one size. Pixels are neighbours across their sides, not their corners. */
internal class GlyphGrid(val width: Int, val height: Int = width) {
    val size: Int = width * height

    /** Takes [times] pixels off the edges, also where they are those of the picture. */
    fun erode(mask: BooleanArray, times: Int = 1): BooleanArray {
        var now = mask
        repeat(times) {
            val next = BooleanArray(size)
            for (y in 1 until height - 1) for (i in y * width + 1 until (y + 1) * width - 1) {
                next[i] = now[i] && now[i - 1] && now[i + 1] && now[i - width] && now[i + width]
            }
            now = next
        }
        return now
    }

    fun dilate(mask: BooleanArray, times: Int = 1): BooleanArray {
        var now = mask
        repeat(times) {
            val next = BooleanArray(size)
            for (y in 0 until height) for (x in 0 until width) {
                val i = y * width + x
                next[i] = now[i] || x > 0 && now[i - 1] || x < width - 1 && now[i + 1] ||
                    y > 0 && now[i - width] || y < height - 1 && now[i + width]
            }
            now = next
        }
        return now
    }

    /** What of [mask] hangs together. */
    fun parts(mask: BooleanArray): GlyphParts {
        val of = IntArray(size)
        val sizes = arrayListOf(0)
        val queue = IntArray(size)
        for (start in 0 until size) {
            if (!mask[start] || of[start] != 0) continue
            val number = sizes.size
            var end = 1
            var at = 0
            queue[0] = start
            of[start] = number
            while (at < end) {
                val i = queue[at++]
                val x = i % width
                for (side in 0 until 4) {
                    val next = when (side) {
                        0 -> if (x > 0) i - 1 else -1
                        1 -> if (x < width - 1) i + 1 else -1
                        2 -> i - width
                        else -> if (i + width < size) i + width else -1
                    }
                    if (next >= 0 && mask[next] && of[next] == 0) {
                        of[next] = number
                        queue[end++] = next
                    }
                }
            }
            sizes += end
        }
        return GlyphParts(of, sizes.toIntArray())
    }

    /** [mask] together with its holes. */
    fun filled(mask: BooleanArray): BooleanArray {
        val gaps = parts(BooleanArray(size) { !mask[it] })
        val isOutside = BooleanArray(gaps.count + 1)
        for (x in 0 until width) {
            isOutside[gaps.of[x]] = true
            isOutside[gaps.of[size - 1 - x]] = true
        }
        for (y in 0 until height) {
            isOutside[gaps.of[y * width]] = true
            isOutside[gaps.of[(y + 1) * width - 1]] = true
        }
        // The mask itself.
        isOutside[0] = false
        return BooleanArray(size) { !isOutside[gaps.of[it]] }
    }

    fun bounds(mask: BooleanArray): GlyphBox? {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) for (x in 0 until width) if (mask[y * width + x]) {
            left = min(left, x)
            right = max(right, x)
            top = min(top, y)
            bottom = y
        }
        return if (right < 0) null else GlyphBox(left, top, right - left + 1, bottom - top + 1)
    }

    /** Where [values], blurred by [sigma] pixels, are more than a half. */
    fun smooth(values: FloatArray, sigma: Float): BooleanArray {
        val reach = (sigma * 2.6f).toInt() + 1
        val weights = FloatArray(2 * reach + 1) { exp(-(it - reach) * (it - reach) / (2f * sigma * sigma)) }
        val half = weights.sum() / 2f
        val rows = FloatArray(size)
        for (y in 0 until height) for (x in 0 until width) {
            var sum = 0f
            for (k in max(0, x - reach)..min(width - 1, x + reach)) sum += weights[k - x + reach] * values[y * width + k]
            rows[y * width + x] = sum
        }
        val out = BooleanArray(size)
        for (y in 0 until height) for (x in 0 until width) {
            var sum = 0f
            for (k in max(0, y - reach)..min(height - 1, y + reach)) sum += weights[k - y + reach] * rows[k * width + x]
            out[y * width + x] = sum > half * 2f * half
        }
        return out
    }

    /**
     * The middle of everything in [mask] that is thin: half of its width there, up to [limit], and 0 elsewhere. A pixel is
     * in the middle when what is closest to it and to its neighbour lies on opposite sides, not just around a corner.
     */
    fun ridges(mask: BooleanArray, limit: Float): FloatArray {
        val closest = closestOutside(mask)
        val out = FloatArray(size)
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (closest[i] < 0) continue
            for (side in 0 until 2) {
                if (if (side == 0) x == width - 1 else y == height - 1) continue
                val next = if (side == 0) i + 1 else i + width
                // The last pixel of a line that is one pixel wide has its opposite right behind it.
                if (closest[next] < 0) {
                    if (mask[next]) continue
                    val behind = if (side == 0) (if (x > 0) i - 1 else -1) else i - width
                    if (behind >= 0 && !mask[behind]) out[i] = .5f
                    continue
                }
                val ax = closest[i] % width - x
                val ay = closest[i] / width - y
                val bx = closest[next] % width - next % width
                val by = closest[next] / width - next / width
                val here = length(ax, ay)
                val there = length(bx, by)
                val half = (here + there) / 2f - .5f
                if (half <= limit && ax * bx + ay * by < -.6f * here * there) out[i] = max(half, .5f)
            }
        }
        return out
    }

    /** For every pixel in [mask] the closest one that is not, or nearly so, and -1 for all others. */
    private fun closestOutside(mask: BooleanArray): IntArray {
        val closest = IntArray(size) { if (mask[it]) -1 else it }
        fun take(i: Int, x: Int, y: Int, from: Int) {
            val other = closest[from]
            if (other < 0) return
            val now = closest[i]
            if (now < 0 || apart(other, x, y) < apart(now, x, y)) closest[i] = other
        }
        // Handed on from neighbour to neighbour, down and up again, and along every row in both directions.
        for (pass in 0 until 2) {
            val back = if (pass == 0) -width else width
            for (row in 0 until height) {
                val y = if (pass == 0) row else height - 1 - row
                for (x in 0 until width) {
                    val i = y * width + x
                    if (!mask[i]) continue
                    if (row > 0) {
                        take(i, x, y, i + back)
                        if (x > 0) take(i, x, y, i + back - 1)
                        if (x < width - 1) take(i, x, y, i + back + 1)
                    }
                    if (x > 0) take(i, x, y, i - 1)
                }
                for (x in width - 2 downTo 0) if (mask[y * width + x]) take(y * width + x, x, y, y * width + x + 1)
            }
        }
        for (i in closest.indices) if (!mask[i]) closest[i] = -1
        return closest
    }

    /** The square of how far pixel [i] is from [x] and [y]. */
    private fun apart(i: Int, x: Int, y: Int): Int {
        val dx = i % width - x
        val dy = i / width - y
        return dx * dx + dy * dy
    }

    /** Discs around all of [middles], as wide as [radius] makes of the number there. */
    inline fun discs(middles: FloatArray, radius: (Float) -> Float): BooleanArray {
        val out = BooleanArray(size)
        for (i in middles.indices) {
            if (middles[i] <= 0f) continue
            val r = radius(middles[i])
            val whole = r.toInt()
            for (dy in -whole..whole) for (dx in -whole..whole) {
                val x = i % width + dx
                val y = i / width + dy
                if (dx * dx + dy * dy <= r * r && x in 0 until width && y in 0 until height) out[y * width + x] = true
            }
        }
        return out
    }

    private fun length(x: Int, y: Int): Float = sqrt((x * x + y * y).toFloat())

    /** How much the colour changes around every pixel. */
    fun contrast(colours: LabColours): FloatArray {
        val l = blurred(colours.l)
        val a = blurred(colours.a)
        val b = blurred(colours.b)
        val out = FloatArray(size)
        for (y in 0 until height) for (x in 0 until width) {
            var most = 0f
            for (way in STEP_X.indices) {
                val from = near(x - STEP_X[way], y - STEP_Y[way])
                val to = near(x + STEP_X[way], y + STEP_Y[way])
                val dl = .9f * (l[from] - l[to])
                val da = a[from] - a[to]
                val db = b[from] - b[to]
                most = max(most, dl * dl + da * da + db * db)
            }
            out[y * width + x] = sqrt(most)
        }
        return out
    }

    private fun near(x: Int, y: Int): Int = y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)

    private fun blurred(values: FloatArray): FloatArray {
        val rows = FloatArray(size)
        for (y in 0 until height) for (x in 0 until width) {
            rows[y * width + x] = (values[near(x - 1, y)] + 2f * values[y * width + x] + values[near(x + 1, y)]) / 4f
        }
        return FloatArray(size) {
            val x = it % width
            val y = it / width
            (rows[near(x, y - 1)] + 2f * rows[it] + rows[near(x, y + 1)]) / 4f
        }
    }

    private companion object {
        val STEP_X = intArrayOf(2, 0, 2, -2)
        val STEP_Y = intArrayOf(0, 2, 2, 2)
    }
}

/** From 0 at [from] to 1 at [to], without a corner at either end. */
internal fun smoothStep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The number that [part] of [values] are below of, .5 being the median. */
internal fun percentile(values: FloatArray, part: Float): Float {
    if (values.isEmpty()) return 0f
    val sorted = values.sortedArray()
    val at = part * (sorted.size - 1)
    val low = at.toInt()
    val high = min(low + 1, sorted.size - 1)
    return sorted[low] + (sorted[high] - sorted[low]) * (at - low)
}

/** Those of [values] whose place passes [test]. */
internal inline fun pick(values: FloatArray, test: (Int) -> Boolean): FloatArray {
    val out = FloatArray(values.size)
    var count = 0
    for (i in values.indices) if (test(i)) out[count++] = values[i]
    return out.copyOf(count)
}
