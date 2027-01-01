package com.eggfine.hypergo.ui.designsystem

import androidx.activity.BackEventCompat
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackGestureTest {
    private val gesture = BackGesture<String>()

    /** Draws a frame whenever it is asked for one, and tells [seen] about the page before it. */
    private class Frames(private val seen: () -> Unit) : MonotonicFrameClock {
        private var time = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            seen()
            time += 16_000_000L
            return onFrame(time)
        }
    }

    @Test
    fun `a page that was let go of stays where the finger left it`() {
        gesture.follow("battery", 0.6f, BackEventCompat.EDGE_RIGHT)
        // The page below is the open one now, and was never moved by the gesture.
        assertEquals(0.6f, gesture.progressOf("battery"), 0f)
        assertTrue(gesture.isFromRight("battery"))
        assertEquals(0f, gesture.progressOf("home"), 0f)
        assertEquals(0f, gesture.progressOf(null), 0f)

        gesture.forget("battery")
        assertEquals(0f, gesture.progressOf("battery"), 0f)
        assertFalse(gesture.isFromRight("battery"))
    }

    @Test
    fun `a page that stays open goes back without a jump`() {
        gesture.follow("workshop", 0.8f, BackEventCompat.EDGE_LEFT)
        val seen = mutableListOf<Float>()
        runBlocking { withContext(Frames { seen += gesture.progressOf("workshop") }) { gesture.putBack("workshop") } }

        assertEquals(0.8f, seen.first(), 0f)
        assertTrue("$seen", seen.size > 5 && seen.zipWithNext().all { (a, b) -> a - b < 0.25f })
        assertEquals(0f, gesture.progressOf("workshop"), 0f)
    }

    @Test
    fun `there is nothing to put back without a gesture`() = runBlocking {
        gesture.putBack("clock")
        assertEquals(0f, gesture.progressOf("clock"), 0f)
    }
}
