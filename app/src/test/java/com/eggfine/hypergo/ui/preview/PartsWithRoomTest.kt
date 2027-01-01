package com.eggfine.hypergo.ui.preview

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Test

class PartsWithRoomTest {
    private fun shown(space: Int, vararg widths: Int, kept: List<Int> = emptyList()) =
        partsWithRoom(kept, widths.indices - kept.toSet(), space, 4) { part, _ -> widths[part] }

    @Test
    fun `what has no room is left out, and so is all behind it`() {
        assertEquals(listOf(0, 1, 2), shown(68, 20, 20, 20))
        assertEquals(listOf(0, 1), shown(67, 20, 20, 20))
        assertEquals(listOf(0), shown(50, 20, 40, 5))
        assertEquals(emptyList<Int>(), shown(10, 20, 5))
        assertEquals(listOf(0, 1, 2), shown(Constraints.Infinity, 20, 4000, 20))
    }

    @Test
    fun `a part without content takes no gap`() {
        assertEquals(listOf(0, 2), shown(44, 20, 0, 20))
        assertEquals(listOf(1, 2), shown(44, 0, 20, 20))
        assertEquals(emptyList<Int>(), shown(44, 0))
    }

    @Test
    fun `what is kept stays, whatever is next to it`() {
        assertEquals(listOf(2, 0), shown(50, 20, 20, 20, kept = listOf(2)))
        assertEquals(listOf(1, 2), shown(50, 60, 20, 20, kept = listOf(1, 2)))
        assertEquals(listOf(0, 1), shown(10, 20, 20, 5, kept = listOf(0, 1)))
    }

    @Test
    fun `what is optional leaves its space to those behind it`() {
        val widths = listOf(20, 60, 20, 60, 5)
        assertEquals(listOf(0, 2), partsWithRoom(listOf(0), listOf(1, 2, 3, 4), 50, 4, { it == 1 }) { part, _ -> widths[part] })
    }

    @Test
    fun `each part is told how much space is left for it`() {
        val left = mutableListOf<Int>()
        partsWithRoom(listOf(2), listOf(0, 1), 100, 4) { part, space -> left += space; (part + 1) * 10 }
        assertEquals(listOf(100, 66, 52), left)
    }

    @Test
    fun `the battery and its values come first, then the signals, and the notifications last`() {
        val shares = listOf(null, RowShare.SIGNAL, null, RowShare.KEPT, RowShare.KEPT)
        assertEquals(listOf(4, 3) to listOf(1, 2, 0), turnsOf(shares, isAtStart = false, isSecondRow = false))
        // A text after the battery has its place before the icons get theirs.
        assertEquals(listOf(2, 1) to listOf(0), turnsOf(listOf(null, RowShare.KEPT_GROUP, RowShare.KEPT), isAtStart = false, isSecondRow = false))
        val left = listOf(RowShare.KEPT, RowShare.NOTIFICATIONS, RowShare.SHRINKS, null)
        assertEquals(listOf(0) to listOf(2, 3, 1), turnsOf(left, isAtStart = true, isSecondRow = false))
    }

    @Test
    fun `in the second row only the place counts`() {
        val shares = listOf(RowShare.SIGNAL, RowShare.KEPT, null)
        assertEquals(emptyList<Int>() to listOf(2, 1, 0), turnsOf(shares, isAtStart = false, isSecondRow = true))
        assertEquals(emptyList<Int>() to listOf(1, 0), turnsOf(listOf(RowShare.NOTIFICATIONS, null), isAtStart = true, isSecondRow = true))
    }
}
