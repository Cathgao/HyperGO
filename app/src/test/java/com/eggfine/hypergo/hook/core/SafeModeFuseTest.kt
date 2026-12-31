package com.eggfine.hypergo.hook.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** When a hook that fails is turned off, and when it has to be left alone. */
class SafeModeFuseTest {
    @Before
    fun setUp() = SafeModeFuse.updatePolicy(true, 3)

    @After
    fun tearDown() {
        SafeModeFuse.updatePolicy(false, 3)
        SafeModeFuse.updatePolicy(true, 3)
    }

    @Test
    fun `the third failure within the time turns it off`() {
        assertFalse(SafeModeFuse.count("clock", 0))
        assertFalse(SafeModeFuse.count("clock", 10_000))
        assertFalse(SafeModeFuse.isTripped("clock"))
        assertTrue(SafeModeFuse.count("clock", 20_000))
        assertTrue(SafeModeFuse.isTripped("clock"))
    }

    @Test
    fun `what fails every time stops however slow it is`() {
        val hour = 3_600_000L
        assertFalse(SafeModeFuse.count("clock", 0))
        assertFalse(SafeModeFuse.count("clock", hour))
        assertTrue(SafeModeFuse.count("clock", 2 * hour))
    }

    @Test
    fun `a task that fails now and then goes on, one that fails every minute stops`() {
        val rest = SafeModeFuse.TASK_REST_MS
        for (index in 0L..9L) assertFalse(SafeModeFuse.count("task", index * rest, rest))
        assertFalse(SafeModeFuse.count("ticker", 0, rest))
        assertFalse(SafeModeFuse.count("ticker", 60_000, rest))
        assertTrue(SafeModeFuse.count("ticker", 120_000, rest))
        assertFalse(SafeModeFuse.count("edge", 0, rest))
        assertFalse(SafeModeFuse.count("edge", rest - 1, rest))
        assertTrue(SafeModeFuse.count("edge", 2 * (rest - 1), rest))
    }

    @Test
    fun `what works in between only stops when it fails often`() {
        for (index in 0L..50L) {
            assertFalse(SafeModeFuse.count("clock", index * SafeModeFuse.SPAN_MS / 2))
            SafeModeFuse.succeeded("clock")
        }
        SafeModeFuse.succeeded("clock")
        assertFalse(SafeModeFuse.count("battery", 0))
        SafeModeFuse.succeeded("battery")
        assertFalse(SafeModeFuse.count("battery", 100))
        SafeModeFuse.succeeded("battery")
        assertTrue(SafeModeFuse.count("battery", 200))
    }

    @Test
    fun `a failure outside of the hooks is written down now and then`() {
        assertTrue(SafeModeFuse.mayLog("clock", 1_000))
        assertFalse(SafeModeFuse.mayLog("clock", 60_999))
        assertTrue(SafeModeFuse.mayLog("battery", 60_999))
        assertTrue(SafeModeFuse.mayLog("clock", 61_000))
    }

    @Test
    fun `others go on, also those of the same feature`() {
        repeat(3) { SafeModeFuse.count("clock", it * 1_000L) }
        SafeModeFuse.count("battery", 2_000)
        assertFalse(SafeModeFuse.isTripped("battery"))
        assertFalse(SafeModeFuse.isStopped("clock"))
        assertFalse(SafeModeFuse.isStopped(null))
    }

    @Test
    fun `it says so only once`() {
        repeat(3) { SafeModeFuse.count("clock", it.toLong()) }
        assertFalse(SafeModeFuse.count("clock", 4))
    }

    @Test
    fun `nothing is turned off while the protection is off`() {
        SafeModeFuse.updatePolicy(false, 3)
        repeat(9) { assertFalse(SafeModeFuse.count("clock", it.toLong())) }
        SafeModeFuse.updatePolicy(true, 3)
        assertFalse(SafeModeFuse.isTripped("clock"))
        assertFalse(SafeModeFuse.count("clock", 10))
    }

    @Test
    fun `the first failure is too old at the end of the time`() {
        val span = SafeModeFuse.SPAN_MS
        FailureWindow(span).run {
            assertFalse(add(0, 3))
            assertFalse(add(1, 3))
            assertTrue(add(span - 1, 3))
        }
        FailureWindow(span).run {
            assertFalse(add(0, 3))
            assertFalse(add(1, 3))
            assertFalse(add(span, 3))
            assertFalse("the second one is too old by now", add(span + 1, 3))
        }
    }

    @Test
    fun `now and then is never too much`() {
        val window = FailureWindow(SafeModeFuse.SPAN_MS)
        for (index in 0L..200L) assertFalse(window.add(index * SafeModeFuse.SPAN_MS / 2, 3))
    }

    @Test
    fun `a clock that goes back starts over`() {
        val window = FailureWindow(SafeModeFuse.SPAN_MS)
        window.add(50_000, 3)
        window.add(50_001, 3)
        assertFalse(window.add(10, 3))
        assertFalse(window.add(11, 3))
        assertTrue(window.add(12, 3))
    }

    @Test
    fun `it counts as far as it is asked to`() {
        val window = FailureWindow(1_000)
        assertEquals(List(FailureWindow.MAX - 1) { false } + true + true, List(FailureWindow.MAX + 1) { window.add(it.toLong(), FailureWindow.MAX) })
        assertTrue(FailureWindow(1_000).add(0, 1))
    }
}
