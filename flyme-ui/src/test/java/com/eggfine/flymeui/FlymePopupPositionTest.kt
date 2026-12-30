package com.eggfine.flymeui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class FlymePopupPositionTest {
    private val popup = FlymePopupPosition(inset = 14, top = 32, bottom = 25)
    private fun at(y: Int, dir: LayoutDirection = LayoutDirection.Ltr) = popup.calculatePosition(
        IntRect(16, y, 364, y + 56), IntSize(380, 820), dir, IntSize(260, 377)
    )

    @Test fun belowWhenSpaceAllows() {
        assertEquals(IntOffset(104, 142), at(100))
        assertEquals(IntOffset(16, 142), at(100, LayoutDirection.Rtl))
    }

    @Test fun aboveWhenNearNavigationBar() {
        assertEquals(IntOffset(104, 317), at(680))
    }

    @Test fun constrainedWindowKeepsTheMenuVisible() {
        val result = popup.calculatePosition(
            IntRect(5, 110, 221, 167), IntSize(226, 280), LayoutDirection.Ltr, IntSize(222, 222)
        )
        assertEquals(IntOffset(0, 32), result)
    }
}
