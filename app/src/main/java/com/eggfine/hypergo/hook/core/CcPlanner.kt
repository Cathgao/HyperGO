package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.ccapi.CcPlan

/** One item of the control centre, in the order of its list. [height] is what it needs with its margins, in pixels. */
internal class CcEntry(val place: Place, val height: Int, val key: String = "", val size: CcSize = CcSize(1, 1)) {
    enum class Place {
        /** Above the grid, with a row of its own. */
        HEAD,
        /** A card, or a tile that is wider than one cell. */
        CARD,
        /** Fills the cells that are left. */
        TILE,
        /** Below the grid, with a row of its own. */
        TAIL
    }
}

/** Turns a layout and the items that are there into places on the screen. */
internal object CcPlanner {
    /** Contents of HyperOS that come before this one are cards. This one has the small tiles, and what follows belongs below them. */
    private const val TILES = 100

    /**
     * Flyme's grid of eight by four for a phone on its side: the upper four rows, which are the cards, are the left half,
     * and the tiles below them are the right one. HyperOS has them the other way round. Each list keeps its own head and foot.
     */
    fun <T> sides(left: List<T>, right: List<T>, added: List<T>, priority: (T) -> Int): Pair<List<T>, List<T>> {
        fun head(list: List<T>) = list.filter { priority(it) <= 0 }
        fun foot(list: List<T>) = list.filter { priority(it) == Int.MAX_VALUE }
        val (cards, tiles) = (left + right).filter { priority(it) in 1..<Int.MAX_VALUE }.sortedBy(priority).partition { priority(it) < TILES }
        return head(left) + added + cards + foot(left) to head(right) + tiles + foot(right)
    }

    /** The list ends with empty room. Where all else fits into [height] that is no reason to scroll. */
    fun fit(plan: CcPlan, entries: List<CcEntry>, height: Int) {
        if (entries.lastOrNull()?.place != CcEntry.Place.TAIL) return
        if (plan.top[entries.lastIndex] <= height) plan.height = minOf(plan.height, height)
    }

    fun plan(entries: List<CcEntry>, layout: CcLayout, width: Int, cell: Int, rtl: Boolean): CcPlan {
        val plan = CcPlan(entries.size)
        val spots = arrayOfNulls<CcCell>(entries.size)
        // Cards that are away for now, as on the lock screen, keep their place. Otherwise the tiles would jump about.
        val taken = layout.cells.toMutableList()
        for ((i, e) in entries.withIndex()) {
            if (e.place != CcEntry.Place.CARD) continue
            spots[i] = layout[e.key] ?: CcLayout.firstFree(taken, e.size, layout.rows).let { (x, y) ->
                CcCell(e.key, x, y, e.size.w, e.size.h).also { taken += it }
            }
        }
        val used = BooleanArray((taken.maxOfOrNull { it.bottom } ?: 0) * CcLayout.COLUMNS)
        for (c in taken) for (y in c.y until c.bottom) for (x in c.x until c.right) used[y * CcLayout.COLUMNS + x] = true
        var next = 0
        for ((i, e) in entries.withIndex()) {
            if (e.place != CcEntry.Place.TILE) continue
            while (next < used.size && used[next]) next++
            spots[i] = CcCell(e.key, next % CcLayout.COLUMNS, next / CcLayout.COLUMNS, 1, 1)
            next++
        }

        val rows = spots.maxOfOrNull { it?.bottom ?: 0 } ?: 0
        val heights = IntArray(rows)
        for ((i, spot) in spots.withIndex()) {
            if (spot == null) continue
            if (spot.h == 1) heights[spot.y] = maxOf(heights[spot.y], entries[i].height, cell)
            else for (y in spot.y until spot.bottom) heights[y] = maxOf(heights[y], cell)
        }

        var y = 0
        var line = 0
        fun bar(i: Int) {
            plan.left[i] = 0
            plan.right[i] = width
            plan.top[i] = y
            y += entries[i].height
            plan.bottom[i] = y
            plan.row[i] = line++
        }
        for ((i, e) in entries.withIndex()) if (e.place == CcEntry.Place.HEAD) bar(i)
        // A row in which nobody is does not leave a gap, and does not count as one that is seen either.
        val tops = IntArray(rows + 1)
        val lines = IntArray(rows)
        for (r in 0 until rows) {
            tops[r] = y
            lines[r] = line
            y += heights[r]
            if (heights[r] > 0) line++
        }
        tops[rows] = y
        for ((i, spot) in spots.withIndex()) {
            if (spot == null) continue
            val start = spot.x * width / CcLayout.COLUMNS
            val end = spot.right * width / CcLayout.COLUMNS
            plan.left[i] = if (rtl) width - end else start
            plan.right[i] = if (rtl) width - start else end
            plan.top[i] = tops[spot.y]
            plan.bottom[i] = tops[spot.bottom]
            plan.row[i] = lines[spot.y]
            plan.exact[i] = true
        }
        for ((i, e) in entries.withIndex()) if (e.place == CcEntry.Place.TAIL) bar(i)
        plan.height = y
        return plan
    }
}
