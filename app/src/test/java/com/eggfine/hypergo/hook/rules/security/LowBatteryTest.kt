package com.eggfine.hypergo.hook.rules.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowBatteryTest {
    private val strategy = SecurityCenterCleanAndPowerStrategy()

    /** PowerSaveService is declared for it, in Security 13.8.0 and 13.8.1. */
    @Test
    fun `the process that warns of a low battery is reached`() =
        assertTrue(strategy.matchesProcess("com.miui.securitycenter.remote"))

    @Test
    fun `the processes with pages are still reached and the others are left alone`() {
        for (process in listOf("com.miui.securitycenter", "com.miui.securitycenter:ui", "com.miui.securitycenter:cache")) {
            assertTrue(process, strategy.matchesProcess(process))
        }
        for (process in listOf("com.miui.securitycenter.power", "com.miui.securitycenter.bootaware", "com.miui.securityadd")) {
            assertFalse(process, strategy.matchesProcess(process))
        }
    }
}
