package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.*
import org.junit.Test

class DualRowTransitionTest {
    @Test fun tallerHeaderCopyLandsAtRealBatteryHeightWithoutOvershoot() {
        for (measured in listOf(104f, 63f)) {
            var previous = 63f
            for (step in 0..100) {
                val scale = DualRowTransition.iconScale(step / 100f, 1f, 87f, 63f, measured)!!
                val height = measured * scale
                assertTrue(height >= previous - 0.001f && height <= 87.001f)
                previous = height
            }
            assertEquals(87f, previous, 0.001f)
        }
    }

    @Test fun neitherHeaderBatteryAppliesParentScaleTwice() {
        for (row in listOf(0.72f, 1.2f)) {
            for (p in listOf(0f, 0.25f, 0.5f, 1f)) {
                val outer = 1f + (row - 1f) * p
                for (measured in listOf(63f, 104f)) {
                    val scale = DualRowTransition.iconScale(p, row, 87f, 63f, measured)!!
                    assertEquals(63f * (1f - p) + 87f * row * p, measured * scale * outer, 0.001f)
                }
            }
        }
        assertNull(DualRowTransition.iconScale(1f, 1f, 0f, 63f, 104f))
    }

    @Test fun onlyTheVisiblePartOfTheFadeNeedsASnapshot() {
        assertEquals(0f, DualRowTransition.snapshotAlpha(1f))
        assertEquals(0f, DualRowTransition.snapshotAlpha(0.1f))
        assertEquals(0.5f, DualRowTransition.snapshotAlpha(0.05f))
        assertEquals(1f, DualRowTransition.snapshotAlpha(0f))
    }
}
