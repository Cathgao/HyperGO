package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Test

class NetSpeedTextTest {
    private val speeds = listOf(0L, 1L, 1023L, 1024L, 99_999L, 102_400L, 1_048_575L, 1_048_576L, 10_485_760L, 1_073_741_824L, Long.MAX_VALUE)

    @Test
    fun `the arrow stands before or after the speed`() {
        for (speed in speeds) for (unit in 0..4) for (arrow in listOf("↑", "↓", "▲", "▼", "△", "▽")) {
            val text = NetSpeedText.compact(speed, unit)
            assertEquals("$arrow$text", NetSpeedText.directional(speed, arrow, unit, arrowLast = false))
            assertEquals("$text$arrow", NetSpeedText.directional(speed, arrow, unit, arrowLast = true))
        }
        assertEquals("↑16.0K/s", NetSpeedText.directional(16L * 1024, "↑", 0, arrowLast = false))
        assertEquals("248KB▼", NetSpeedText.directional(248L * 1024, "▼", 2, arrowLast = true))
    }

    /** What both the status bar and its preview had in a table of their own. */
    @Test
    fun `every style has the sizes it had`() {
        val sizes = mapOf(
            NetworkSpeedStyle.DEFAULT to (8.8f to 6.8f),
            NetworkSpeedStyle.SINGLE_LINE to (11f to 6.8f),
            NetworkSpeedStyle.DUAL_ROW to (8.8f to 6.8f),
            NetworkSpeedStyle.SEPARATED to (8.2f to 8.2f),
            NetworkSpeedStyle.ARROW to (8.2f to 8.2f),
            NetworkSpeedStyle.FILLED_TRIANGLE to (8.2f to 8.2f),
            NetworkSpeedStyle.OUTLINE_TRIANGLE to (8.2f to 8.2f)
        )
        assertEquals(sizes, NetworkSpeedStyle.entries.associateWith { NetSpeedText.upperSp(it) to NetSpeedText.lowerSp(it) })
    }
}
