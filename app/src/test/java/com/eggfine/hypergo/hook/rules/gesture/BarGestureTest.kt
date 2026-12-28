package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_DOUBLE_TAP
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_HOLD
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_SWIPE_DOWN
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_TAP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarGestureTest {
    private val all = setOf(BAR_TAP, BAR_DOUBLE_TAP, BAR_HOLD, BAR_SWIPE_DOWN)
    private fun gesture() = BarGesture(slop = 24f, swipe = 22f)

    private fun BarGesture.tap(at: Long, wanted: Set<KeyTrigger>, x: Float = 600f): List<KeyTrigger?> =
        listOf(down(x, 100f, at, wanted), up(x + 3f, 101f, at + 60))

    @Test fun aTapIsAtOnceWithoutADoubleTapToWaitFor() {
        assertEquals(listOf(null, BAR_TAP), gesture().tap(0, setOf(BAR_TAP, BAR_HOLD)))
    }

    @Test fun aTapWaitsOnlyForASecondOne() {
        val gesture = gesture()
        assertEquals(listOf(null, null), gesture.tap(0, all))
        assertEquals(310L, gesture.deadline)
        assertNull(gesture.timeout(309))
        assertEquals(BAR_TAP, gesture.timeout(310))
        assertEquals(BarGesture.NEVER, gesture.deadline)
        assertNull(gesture.timeout(2000))
    }

    @Test fun twoTapsAreOneDoubleTapAndAThirdStartsAnew() {
        val gesture = gesture()
        gesture.tap(0, all)
        assertEquals(listOf(null, BAR_DOUBLE_TAP), gesture.tap(200, all))
        assertEquals(listOf(null, null), gesture.tap(400, all))
        assertEquals(BAR_TAP, gesture.timeout(2000))
    }

    @Test fun aSecondTapTooLateOrTooFarAwayLeavesTheFirstOne() {
        val late = gesture()
        late.tap(0, all)
        assertEquals(BAR_TAP, late.down(600f, 100f, 900, all))
        val far = gesture()
        far.tap(0, all)
        assertEquals(BAR_TAP, far.down(900f, 100f, 200, all))
        val elsewhere = gesture()
        elsewhere.tap(0, all)
        assertEquals(BAR_TAP, elsewhere.leave())
        assertNull(elsewhere.leave())
    }

    @Test fun onlyADoubleTapMeansNothingForASingleOne() {
        val gesture = gesture()
        gesture.tap(0, setOf(BAR_DOUBLE_TAP))
        assertNull(gesture.timeout(1000))
    }

    @Test fun holdingCountsWhileTheFingerRestsAndOnlyOnce() {
        val gesture = gesture()
        gesture.down(600f, 100f, 0, all)
        assertNull(gesture.move(610f, 104f))
        assertEquals(BAR_HOLD, gesture.timeout(300))
        assertNull(gesture.up(610f, 104f, 700))
        assertNull(gesture.timeout(5000))
        // The timer can be late on a busy thread.
        val late = gesture()
        late.down(600f, 100f, 0, all)
        assertEquals(BAR_HOLD, late.up(600f, 100f, 350))
        // Without an action of its own, holding is neither a tap nor anything else here.
        val native = gesture()
        native.down(600f, 100f, 0, setOf(BAR_TAP))
        assertNull(native.up(600f, 100f, 600))
    }

    @Test fun aSwipeDownIsNotATapAndUpwardsBelongsToTheLauncher() {
        val gesture = gesture()
        gesture.down(600f, 100f, 0, all)
        assertNull(gesture.move(601f, 115f))
        assertEquals(BAR_SWIPE_DOWN, gesture.move(603f, 126f))
        assertNull(gesture.up(603f, 130f, 120))
        val up = gesture()
        up.down(600f, 100f, 0, all)
        assertNull(up.move(600f, 60f))
        assertNull(up.move(600f, 140f))
        assertNull(up.up(600f, 100f, 100))
        assertEquals(BarGesture.NEVER, up.deadline)
        val sideways = gesture()
        sideways.down(600f, 100f, 0, all)
        assertNull(sideways.move(660f, 130f))
        assertNull(sideways.timeout(300))
        val unused = gesture()
        unused.down(600f, 100f, 0, setOf(BAR_TAP))
        assertNull(unused.move(600f, 140f))
        assertNull(unused.up(600f, 140f, 100))
    }
}
