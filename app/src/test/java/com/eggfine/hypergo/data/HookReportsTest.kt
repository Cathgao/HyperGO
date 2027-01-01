package com.eggfine.hypergo.data

import com.eggfine.hypergo.hook.core.HookReport
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HookReportsTest {
    @After fun clear() = HookReport.clear()

    private fun read() = HookReports(listOf(HookReports.parseProcess(JSONObject(HookReport.toJson()))))

    @Test fun `a remark arrives at the app until it is taken back`() {
        HookReport.setState("a", HookReport.State.WORKING, 1)
        assertEquals("", read().remarkOf("a"))
        HookReport.remark("a", "date")
        assertEquals("date", read().remarkOf("a"))
        assertEquals(HookReport.State.WORKING, read().processes.single().features.single().state)
        HookReport.remark("a", null)
        assertEquals("", read().remarkOf("a"))
        assertFalse("remark" in HookReport.toJson())
        // Nobody else knows about it, and it does not add features of its own.
        HookReport.remark("b", "date")
        assertEquals("", read().remarkOf("b"))
        assertEquals(1, read().processes.single().features.size)
    }

    @Test fun `an app that ended has nothing to say`() {
        HookReport.setState("a", HookReport.State.WORKING, 1)
        HookReport.remark("a", "date")
        assertEquals("", HookReports(read().processes.map { it.copy(isAlive = false) }).remarkOf("a"))
    }
}
