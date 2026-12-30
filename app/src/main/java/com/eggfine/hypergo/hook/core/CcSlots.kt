package com.eggfine.hypergo.hook.core

/** A round switch in a card: its middle, from the upper start corner of the card, and how wide it is. In dp. */
data class CcSlot(val x: Float, val y: Float, val size: Float)

/**
 * Where the switches of a group are. A card of two by two has four large ones. With more tiles than that the last quarter is
 * for up to four small ones, as people know it from other phones.
 */
object CcSlots {
    /** From one cell of the panel to the next, and what is left free between two cards */
    const val CELL = 85.5f
    private const val GAP = 14f
    private const val ROW = CELL - GAP

    fun width(size: CcSize) = size.w * CELL - GAP
    fun height(size: CcSize) = size.h * CELL - GAP

    fun room(size: CcSize): Int = when {
        size.w == 2 && size.h == 2 -> 7
        size.h == 1 -> maxOf(size.w, if (size.w < 4) size.w + 1 else 4)
        else -> size.w * size.h
    }

    fun place(size: CcSize, count: Int): List<CcSlot> {
        val n = count.coerceIn(0, room(size))
        if (n == 0) return emptyList()
        if (size.w == 2 && size.h == 2) return block(n)
        if (size.h == 1) return row(size.w, n)
        // In the middle of the cells, so that they stand above the tiles below the card.
        return List(n) { CcSlot(ROW / 2 + it % size.w * CELL, ROW / 2 + it / size.w * CELL, 58f) }
    }

    private fun block(n: Int): List<CcSlot> {
        val side = 2 * CELL - GAP
        val near = INSET + LARGE / 2
        val far = side - near
        val large = listOf(CcSlot(near, near, LARGE), CcSlot(far, near, LARGE), CcSlot(near, far, LARGE), CcSlot(far, far, LARGE))
        if (n <= 4) return large.take(n)
        val from = side - INSET - LARGE + SMALL / 2
        val to = side - INSET - SMALL / 2
        return large.take(3) + listOf(CcSlot(from, from, SMALL), CcSlot(to, from, SMALL), CcSlot(from, to, SMALL), CcSlot(to, to, SMALL)).take(n - 3)
    }

    private fun row(cells: Int, n: Int): List<CcSlot> {
        val wide = cells * CELL - GAP
        val middle = ROW / 2
        if (n < cells) return List(n) { CcSlot(wide * (it + .5f) / n, middle, 54f) }
        // As many as cells: each one in the middle of its cell. One more: closer together, and smaller.
        val size = if (n == cells) 54f else if (cells == 2) 44f else 50f
        val first = if (n == cells) middle else size / 2 + 8.5f
        val step = (wide - 2 * first) / (n - 1)
        return List(n) { CcSlot(first + it * step, middle, size) }
    }

    private const val INSET = 13f
    private const val LARGE = 60f
    private const val SMALL = 26f
}
