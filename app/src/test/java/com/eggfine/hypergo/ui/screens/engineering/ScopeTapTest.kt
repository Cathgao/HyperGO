package com.eggfine.hypergo.ui.screens.engineering

import com.eggfine.hypergo.data.RestartTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class ScopeTapTest {
    private val selected = listOf("com.android.systemui", "system")

    @Test
    fun `a scope that is not selected is added, never restarted`() {
        assertEquals(ScopeTap.ADD, scopeTap("com.miui.home", selected))
        assertEquals(ScopeTap.ADD, scopeTap("system", emptyList()))
    }

    @Test
    fun `a selected app is only restarted after a question`() {
        assertEquals(ScopeTap.ASK_TO_RESTART, scopeTap("com.android.systemui", selected))
    }

    @Test
    fun `the system framework cannot be restarted, so nothing is asked`() {
        assertEquals(ScopeTap.RESTART, scopeTap("system", selected))
        assertEquals(ScopeTap.RESTART, scopeTap("system", listOf("android")))
    }

    @Test
    fun `restarting everything and both reboots ask first`() {
        assertEquals(
            listOf(RestartTarget.ALL_SCOPES, RestartTarget.SOFT_REBOOT, RestartTarget.REBOOT),
            RestartTarget.entries.filter { it.asksFirst }
        )
    }
}
