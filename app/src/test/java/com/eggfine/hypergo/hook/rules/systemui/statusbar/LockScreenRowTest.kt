package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarRowLayoutStrategy.Companion.scaleWithin
import org.junit.Assert.assertEquals
import org.junit.Test

class LockScreenRowTest {
    @Test fun theClockIsAsBigAsAfterUnlocking() {
        for (scale in listOf(0.6f, 0.9f, 1f, 1.15f, 1.4f)) assertEquals(scale, scaleWithin(scale, 130, 420), 0f)
    }

    @Test fun aLongCarrierNameStaysBesideTheCamera() {
        assertEquals(1.05f, scaleWithin(1.4f, 400, 420), 0.0001f)
        assertEquals(1f, scaleWithin(1.4f, 420, 420), 0f)
        // Never smaller than the system draws it, and smaller only when it was asked for.
        assertEquals(1f, scaleWithin(1.4f, 500, 420), 0f)
        assertEquals(0.8f, scaleWithin(0.8f, 500, 420), 0f)
    }

    @Test fun withoutACameraOrBeforeTheFirstLayoutNothingIsLimited() {
        assertEquals(1.4f, scaleWithin(1.4f, 400, null), 0f)
        assertEquals(1.4f, scaleWithin(1.4f, 0, 420), 0f)
    }
}
