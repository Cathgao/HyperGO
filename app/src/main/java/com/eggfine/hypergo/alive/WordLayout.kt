package com.eggfine.hypergo.alive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** Where the characters stand while they still are text. All lengths are in pixels. */
internal class WordBlock(val size: Float, val width: Float, val height: Float, val x: FloatArray, val y: FloatArray)

/** A character is one text size wide and 4/3 text sizes high. */
internal object WordText {
    private const val TALL = 4f / 3f
    private const val COLUMN_GAP = .3f

    /** Vertical text sits a little closer than its boxes. */
    private const val PITCH = 1.125f

    /**
     * Finds the largest size that shows everything. [advance] is the width of each character in text
     * sizes, [space] the room after it within a line, and [breaks] tells after which characters a line
     * may end. Vertical columns run from right to left. A forced break has the value 2. [scale] changes how much room
     * there is, and [gap] is more room between characters in text sizes.
     */
    fun arrange(
        advance: FloatArray, space: FloatArray, breaks: IntArray, vertical: Boolean, dp: Float, scale: Float = 1f, gap: Float = 0f
    ): WordBlock {
        val wide = 220f * dp * scale
        val high = (if (vertical) 400f else 220f) * dp * scale
        var size = 150f * dp * scale
        // Within a line the gap is room after a character, which the last one of a line leaves out.
        val space = if (gap == 0f || vertical) space else FloatArray(space.size) { space[it] + gap }
        while (true) {
            val lines = wrap(advance, space, breaks, if (vertical) high / (size * (TALL + gap)) else wide / size, vertical)
            val fits = lines != null && if (vertical) lines.size * size + (lines.size - 1) * size * COLUMN_GAP <= wide + .5f
            else lines.size * size * TALL <= high + .5f
            if (fits || size <= 16f * dp) return place(lines ?: listOf(advance.indices), advance, space, size, vertical, PITCH + gap)
            size -= 2f * dp
        }
    }

    /** Null when a piece of text that must stay together is too long. */
    private fun wrap(advance: FloatArray, space: FloatArray, breaks: IntArray, room: Float, vertical: Boolean): List<IntRange>? {
        fun length(i: Int) = if (vertical) 1f else advance[i]
        val lines = ArrayList<IntRange>()
        var start = 0
        while (start < advance.size) {
            var end = start
            var last = -1
            var used = 0f
            while (end < advance.size) {
                used += length(end)
                if (used > room + .001f) break
                if (!vertical) used += space[end]
                if (breaks[end] > 0) last = end
                end++
                if (breaks[end - 1] == 2) break
            }
            if (end == advance.size) last = end - 1
            if (last < start) return null
            lines += start..last
            start = last + 1
        }
        // Three and one looks lost, two and two does not.
        val free = breaks.none { it != 1 }
        if (free && lines.size > 1) {
            val each = (advance.size + lines.size - 1) / lines.size
            return (advance.indices step each).map { it..min(it + each, advance.size) - 1 }
        }
        return lines
    }

    private fun place(lines: List<IntRange>, advance: FloatArray, space: FloatArray, size: Float, vertical: Boolean, pitch: Float): WordBlock {
        val x = FloatArray(advance.size)
        val y = FloatArray(advance.size)
        if (vertical) {
            val longest = lines.maxOf { it.count() }
            val width = (lines.size + (lines.size - 1) * COLUMN_GAP) * size
            lines.forEachIndexed { n, line ->
                line.forEachIndexed { k, i ->
                    x[i] = width - size - n * (1f + COLUMN_GAP) * size
                    y[i] = k * pitch * size - size / 6f
                }
            }
            return WordBlock(size, width, (longest * pitch - (pitch - PITCH)) * size, x, y)
        }
        fun length(line: IntRange) = (line.sumOf { (advance[it] + space[it]).toDouble() }.toFloat() - space[line.last]) * size
        val width = lines.maxOf(::length)
        lines.forEachIndexed { n, line ->
            var at = (width - length(line)) / 2f
            for (i in line) {
                x[i] = at
                y[i] = n * TALL * size
                at += (advance[i] + space[i]) * size
            }
        }
        return WordBlock(size, width, lines.size * TALL * size, x, y)
    }
}

/** One movable part. Width and height are in text sizes, [ink] is the share of the box it covers. */
internal class WordPart(val width: Float, val height: Float, val ink: Float) {
    val fill: Float get() = ink * (4f / 3f) / (width * height).coerceAtLeast(1e-4f)
    val aspect: Float get() = width / height.coerceAtLeast(1e-4f)

    fun like(other: WordPart) = abs(aspect - other.aspect) < .15f && abs(fill - other.fill) < .06f
}

/** What a place on the screen asks for. [rank] 1 takes the largest parts. */
internal class WordCell(val rank: Int, val ink: Float, val weight: Int, val points: List<FloatArray>)

/** The middle of a part, the text size it is drawn at, and its cell, or -1 outside the screen. */
internal class WordSpot(val x: Float, val y: Float, val size: Float, val cell: Int)

/**
 * Scatters the parts of a text over the screen: nine of them stay visible, the others fly out. The
 * same [random] gives the same picture.
 */
internal class WordScatter(
    private val width: Float, private val height: Float, private val dp: Float,
    private val cells: List<WordCell>, private val random: Random
) {
    private class Box(val left: Float, val top: Float, val width: Float, val height: Float)

    private val inside: List<Box> = List(cells.size) { i ->
        val row = height / 4f
        when (i) {
            in 0..3 -> Box((i % 2) * width / 2f, (i / 2) * row, width / 2f, row)
            in 4..6 -> Box((i - 4) * width / 3f, 2f * row, width / 3f, row)
            else -> Box((i - 7) * width / 2f, 3f * row, width / 2f, row)
        }
    }

    private val outside: List<Box> = buildList {
        val w = width / 2f
        val h = height / 4f
        for (row in -1..4) for (column in -2..3) {
            if (row in 0..3 && column in 0..1) continue
            add(Box(column * w, row * h, w, h))
        }
    }

    fun place(parts: List<WordPart>): List<WordSpot> {
        val cellOf = IntArray(parts.size) { -1 }
        val target = FloatArray(parts.size) { OUTSIDE_INK }
        choose(parts).forEachIndexed { cell, part ->
            if (part < 0) return@forEachIndexed
            cellOf[part] = cell
            target[part] = cells[cell].ink
        }
        val spots = parts.mapIndexed { i, part ->
            val cell = cellOf[i]
            val box = if (cell < 0) outside[random.nextInt(outside.size)] else inside[cell]
            val point = if (cell < 0) floatArrayOf(X[random.nextInt(X.size)], Y[random.nextInt(Y.size)])
            else cells[cell].points[random.nextInt(cells[cell].points.size)]
            settle(part, box, point, target[i], if (cell < 0) 0f else 16f * dp, cell)
        }.toMutableList()
        separate(parts, spots)
        return spots
    }

    /** The part for each cell, or -1. */
    private fun choose(parts: List<WordPart>): IntArray {
        val chosen = IntArray(cells.size) { -1 }
        if (parts.size < cells.size) {
            val left = parts.indices.shuffled(random).toMutableList()
            cells.indices.shuffled(random).sortedByDescending { cells[it].weight }.forEach { cell ->
                if (left.isNotEmpty()) chosen[cell] = left.removeAt(0)
            }
            return chosen
        }
        val sorted = parts.indices.sortedByDescending { parts[it].ink }
        val each = parts.size / cells.size
        val extra = parts.size % cells.size
        var start = 0
        val groups = List(cells.size) { n ->
            val size = each + if (n < extra) 1 else 0
            sorted.subList(start, start + size).also { start += size }
        }
        val used = BooleanArray(parts.size)
        for (cell in cells.indices.sortedBy { cells[it].rank }) {
            val rank = (cells[cell].rank - 1).coerceIn(groups.indices)
            var pool = groups[rank].filterNot { used[it] }
            if (groups[rank].size < 3) {
                pool = (pool + groups.getOrElse(rank - 1) { emptyList() } + groups.getOrElse(rank + 1) { emptyList() }).filterNot { used[it] }
            }
            if (pool.isEmpty()) pool = sorted.filterNot { used[it] }
            val fresh = if (parts.size <= cells.size) pool
            else pool.filter { part -> chosen.none { it >= 0 && parts[it].like(parts[part]) } }.ifEmpty { pool }
            val part = fresh[random.nextInt(fresh.size)]
            chosen[cell] = part
            used[part] = true
        }
        return chosen
    }

    private fun settle(part: WordPart, box: Box, point: FloatArray, ink: Float, spare: Float, cell: Int): WordSpot {
        var size = sqrt(ink * dp * dp / (part.ink.coerceAtLeast(1e-4f) * 4f / 3f))
        val roomX = box.width + 2f * spare
        val roomY = box.height + 2f * spare
        size = min(size, min(roomX / part.width, roomY / part.height))
        val halfX = part.width * size / 2f
        val halfY = part.height * size / 2f
        val x = (box.left + point[0] * box.width).coerceIn(box.left - spare + halfX, max(box.left - spare + halfX, box.left + box.width + spare - halfX))
        val y = (box.top + point[1] * box.height).coerceIn(box.top - spare + halfY, max(box.top - spare + halfY, box.top + box.height + spare - halfY))
        return WordSpot(x, y, size, cell)
    }

    /** Moves the visible parts apart, first downwards, then to the side, and at last the upper one up. */
    private fun separate(parts: List<WordPart>, spots: MutableList<WordSpot>) {
        val gap = 20f * dp
        val spare = 16f * dp
        val order = spots.indices.filter { spots[it].cell >= 0 }.sortedBy { spots[it].cell }
        for (n in order.indices) for (m in 0 until n) {
            val a = order[m]
            val b = order[n]
            val upper = spots[a]
            val here = spots[b]
            val reachX = (parts[a].width * upper.size + parts[b].width * here.size) / 2f + gap
            val reachY = (parts[a].height * upper.size + parts[b].height * here.size) / 2f + gap
            val overX = reachX - abs(here.x - upper.x)
            val overY = reachY - abs(here.y - upper.y)
            if (overX <= 0f || overY <= 0f) continue
            val box = inside[here.cell]
            val halfX = parts[b].width * here.size / 2f
            val halfY = parts[b].height * here.size / 2f
            val down = upper.y + reachY
            val side = upper.x + if (here.x >= upper.x) reachX else -reachX
            spots[b] = when {
                down + halfY <= box.top + box.height + spare -> WordSpot(here.x, down, here.size, here.cell)
                side - halfX >= box.left - spare && side + halfX <= box.left + box.width + spare ->
                    WordSpot(side, here.y, here.size, here.cell)
                else -> here
            }
            if (spots[b] === here) {
                val top = parts[a].height * upper.size / 2f - spare
                spots[a] = WordSpot(upper.x, max(min(upper.y, top), upper.y - overY), upper.size, upper.cell)
            }
        }
    }

    private companion object {
        const val OUTSIDE_INK = 3000f
        val X = floatArrayOf(.16f, .33f, .42f, .5f, .58f, .66f, .83f)
        val Y = floatArrayOf(.16f, .34f, .42f, .5f, .58f, .66f, .83f)
    }
}
