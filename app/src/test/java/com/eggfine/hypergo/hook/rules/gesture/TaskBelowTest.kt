package com.eggfine.hypergo.hook.rules.gesture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskBelowTest {
    @Test fun onlyAnotherTaskOnTopCounts() {
        val below = TaskBelow()
        below.remember(7)
        assertFalse("the same app goes on", below.isLeft(7))
        assertTrue("a call comes in", below.isLeft(9))
        below.remember(9)
        assertFalse("opened again over the other one", below.isLeft(9))
    }

    @Test fun aTaskThatNobodyKnowsClosesNothing() {
        val below = TaskBelow()
        below.remember(7)
        assertFalse(below.isLeft(null))
        assertTrue(below.isLeft(8))
        // The first one that can be told is taken for the one below.
        below.remember(null)
        assertFalse(below.isLeft(null))
        assertFalse(below.isLeft(3))
        assertFalse(below.isLeft(3))
        assertTrue(below.isLeft(4))
    }
}
