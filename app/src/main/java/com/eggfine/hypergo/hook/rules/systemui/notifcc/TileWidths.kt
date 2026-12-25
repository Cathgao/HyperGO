package com.eggfine.hypergo.hook.rules.systemui.notifcc

import kotlin.math.roundToInt

internal object TileWidths {
    fun span(grid: Int, columns: Int, width: Int): Int {
        if (columns <= 0 || grid < columns) return 1
        return grid / columns * width.coerceIn(1, columns)
    }

    fun dragged(start: Int, dx: Float, cell: Float, columns: Int, rtl: Boolean): Int {
        val offset = if (cell > 0f) ((if (rtl) -dx else dx) / cell).roundToInt() else 0
        return (start + offset).coerceIn(1, columns)
    }
}
