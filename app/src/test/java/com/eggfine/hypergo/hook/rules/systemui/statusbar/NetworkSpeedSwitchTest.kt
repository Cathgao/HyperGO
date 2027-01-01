package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkSpeedSwitchTest {
    @Test
    fun `a custom speed is shown without the switch of the system`() {
        assertEquals(true, NetworkSpeedHookStrategy.switchFor(false, isCustom = true))
        assertEquals(true, NetworkSpeedHookStrategy.switchFor(true, isCustom = true))
    }

    @Test
    fun `otherwise the switch of the system counts`() {
        assertEquals(false, NetworkSpeedHookStrategy.switchFor(false, isCustom = false))
        assertEquals(true, NetworkSpeedHookStrategy.switchFor(true, isCustom = false))
    }

    @Test
    fun `what is no switch passes through`() {
        assertEquals(null, NetworkSpeedHookStrategy.switchFor(null, isCustom = true))
        assertEquals(0L, NetworkSpeedHookStrategy.switchFor(0L, isCustom = true))
    }
}
