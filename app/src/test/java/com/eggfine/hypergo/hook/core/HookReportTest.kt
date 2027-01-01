package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.hook.core.HookReport.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class HookReportTest {
    private fun feature() = HookReport.record(ID) { it }

    /** What ReflectHelper does for each hook. */
    private fun place(count: Int) = repeat(count) { HookReport.placed(HookReport.current) }

    @After
    fun clear() = HookReport.clear()

    @Test
    fun `hooks that come later count as well`() {
        HookReport.record(ID) { place(0) }
        HookReport.setState(ID, State.OFF)
        HookReport.recordLate(ID) { place(2) }
        assertEquals(State.WORKING, feature().state)
        assertEquals(2, feature().hooks)

        HookReport.failed(feature(), "a_hook", IllegalStateException())
        assertEquals(State.FAILED, feature().state)
        assertEquals(2, feature().hooks)
    }

    @Test
    fun `they add to those from the start and hide no failure`() {
        HookReport.record(ID) { place(3) }
        HookReport.setState(ID, State.WORKING, 3)
        HookReport.failed(feature(), "a_hook", IllegalStateException(), isStopped = true)
        HookReport.recordLate(ID) { place(1) }
        assertEquals(State.STOPPED, feature().state)
        assertEquals(4, feature().hooks)
    }

    @Test
    fun `finding nothing later changes nothing`() {
        HookReport.record(ID) { place(0) }
        HookReport.setState(ID, State.OFF)
        HookReport.recordLate(ID) { place(0) }
        assertEquals(State.OFF, feature().state)
        assertEquals(0, feature().hooks)
    }

    private companion object {
        const val ID = "a_feature"
    }
}
