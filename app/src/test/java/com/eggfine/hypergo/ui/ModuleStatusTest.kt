package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.RunningConfigStore
import com.eggfine.hypergo.data.RunningTargetInfo
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleStatusTest {
    private val own = BuildConfig.VERSION_CODE

    private fun process(name: String = "system", version: Int = own, isPaused: Boolean = false) =
        ProcessReport(name, name, 1, version, 0, 0, isPaused, emptyList(), emptyList())

    private fun paused(name: String) = PausedTarget(name, 0, 3, "")

    private fun target(name: String, version: Int = own) = RunningTargetInfo(1, 1000, name, "UP_TO_DATE", version.toLong())

    private fun status(
        reports: HookReports?,
        targets: List<RunningTargetInfo> = emptyList(),
        isAsked: Boolean = true,
        isSystemSelected: Boolean = true,
        wasEnabledAtBoot: Boolean = true
    ) = systemStatus(isAsked, reports, targets, isSystemSelected, wasEnabledAtBoot, own)

    @Test
    fun `nothing is claimed before the system had its chance to answer`() {
        assertEquals(ModuleStatus.CONNECTING, status(null, isAsked = false))
        assertEquals(ModuleStatus.CONNECTING, status(HookReports(listOf(process())), isAsked = false))
    }

    @Test
    fun `an answer of the same version is fine`() {
        assertNull(status(HookReports(listOf(process()))))
        assertNull(status(HookReports(listOf(process(), process("com.android.systemui"))), listOf(target("system"))))
        // What another app was started with says nothing about the system.
        assertNull(status(HookReports(listOf(process(), process("com.android.systemui", own - 1)))))
    }

    @Test
    fun `no answer means that the phone has to restart`() {
        assertEquals(ModuleStatus.WAITING, status(null))
        assertEquals(ModuleStatus.WAITING, status(null, listOf(target("com.android.systemui"))))
    }

    @Test
    fun `no answer means nothing when the system is not selected`() {
        assertNull(status(null, isSystemSelected = false))
        assertNull(status(null, listOf(target("com.android.systemui")), isSystemSelected = false))
    }

    @Test
    fun `an older version in the system is recognised by its report or by LSPosed`() {
        assertEquals(ModuleStatus.OUTDATED, status(HookReports(listOf(process(version = own - 1)))))
        for (name in listOf("system", "system_server", "android")) {
            assertEquals(ModuleStatus.OUTDATED, status(null, listOf(target(name, own - 1))))
        }
        // The report comes from the system itself.
        assertNull(status(HookReports(listOf(process())), listOf(target("system", own - 1))))
    }

    @Test
    fun `a version that cannot be read is not called old`() {
        assertNull(status(HookReports()))
        assertNull(status(HookReports(listOf(process(version = 0)))))
        assertNull(status(HookReports(listOf(process("com.android.systemui", own - 1)))))
        assertEquals(ModuleStatus.SILENT, status(null, listOf(target("system", 0))))
    }

    @Test
    fun `loaded without an answer is not the same as not loaded`() {
        assertEquals(ModuleStatus.SILENT, status(null, listOf(target("system"))))
    }

    @Test
    fun `a system that started while HyperGO was off only waits for a restart`() {
        assertEquals(ModuleStatus.WAITING, status(null, listOf(target("system")), wasEnabledAtBoot = false))
        assertEquals(ModuleStatus.WAITING, status(null, wasEnabledAtBoot = false))
        assertEquals(ModuleStatus.OUTDATED, status(null, listOf(target("system", own - 1)), wasEnabledAtBoot = false))
        assertFalse(RunningConfigStore.startedWith(SystemModulesConfig(), moduleEnabled = false).enabledAtBoot)
        assertTrue(RunningConfigStore.startedWith(SystemModulesConfig(), moduleEnabled = true).enabledAtBoot)
        val resumed = running.copy(
            framework = running.framework.copy(runningTargets = listOf(target("system"))),
            hookReports = null,
            // System UI has restarted since, which the system has not.
            running = RunningConfig(systemUiHooked = true, enabledAtBoot = false)
        )
        assertEquals(ModuleStatus.WAITING, resumed.status)
        assertEquals(ModuleStatus.SILENT, resumed.copy(running = RunningConfig()).status)
    }

    @Test
    fun `an older version over a newer one is not called an update`() {
        val newer = running.copy(hookReports = HookReports(listOf(process(version = own + 1))))
        assertEquals(ModuleStatus.OUTDATED, newer.status)
        assertTrue(newer.isSystemNewer)
        assertFalse(newer.copy(hookReports = HookReports(listOf(process(version = own - 1)))).isSystemNewer)
        assertFalse(running.isSystemNewer)
        assertEquals((own + 1).toLong(), systemVersion(null, listOf(target("com.android.systemui"), target("system", own + 1))))
        assertEquals(0L, systemVersion(null, emptyList()))
    }

    @Test
    fun `it says when HyperGO stopped itself and when it may run again`() {
        val stopped = HookReports(listOf(process(isPaused = true)), paused = listOf(paused("system")))
        assertEquals(ModuleStatus.STOPPED, status(stopped))
        // An update does not end the pause.
        assertEquals(ModuleStatus.STOPPED, status(stopped.copy(processes = listOf(process(version = own - 1, isPaused = true)))))
        assertEquals(ModuleStatus.WAITING, status(stopped.copy(paused = emptyList())))
        // Another app that is paused is counted, but does not stop the system.
        assertNull(status(HookReports(listOf(process()), paused = listOf(paused("com.android.systemui")))))
    }

    private val running = HyperGoUiState(
        framework = FrameworkStatus(isBound = true, apiVersion = REQUIRED_API, scopes = listOf("system")),
        frameworkChecked = true,
        hookReports = HookReports(listOf(process())),
        hookReportsRead = true
    )

    @Test
    fun `LSPosed and the main switch come before the system`() {
        assertEquals(ModuleStatus.ACTIVE, running.status)
        val waiting = running.copy(hookReports = null)
        assertEquals(ModuleStatus.WAITING, waiting.status)
        assertEquals(ModuleStatus.PAUSED, waiting.copy(moduleEnabled = false).status)
        assertEquals(ModuleStatus.INACTIVE, waiting.copy(framework = waiting.framework.copy(apiVersion = REQUIRED_API - 1)).status)
        assertEquals(ModuleStatus.INACTIVE, waiting.copy(framework = FrameworkStatus()).status)
        assertEquals(ModuleStatus.CONNECTING, waiting.copy(framework = FrameworkStatus(), frameworkChecked = false).status)
        assertEquals(ModuleStatus.CONNECTING, waiting.copy(hookReportsRead = false).status)
        assertEquals(ModuleStatus.TRIPPED, running.copy(nativeHomeFuseTripped = true).status)
        assertEquals(ModuleStatus.WAITING, waiting.copy(nativeHomeFuseTripped = true).status)
        assertEquals(ModuleStatus.ACTIVE, waiting.copy(framework = waiting.framework.copy(scopes = listOf("com.android.systemui"))).status)
        assertEquals(ModuleStatus.WAITING, waiting.copy(framework = waiting.framework.copy(scopes = listOf("android"))).status)
    }

    @Test
    fun `the setup stays at the restart until the system answers`() {
        assertEquals(0, running.copy(framework = FrameworkStatus()).setupStepsDone)
        assertEquals(2, running.copy(hookReports = null).setupStepsDone)
        assertNull(running.setupStepsDone)
        // Apps already run HyperGO, only the system waits: the scope was added later, or the pause was lifted.
        val apps = running.framework.copy(runningTargets = listOf(target("com.android.systemui")))
        val added = running.copy(framework = apps, hookReports = null)
        val lifted = running.copy(hookReports = HookReports(listOf(process(isPaused = true))))
        val switchedOn = running.copy(hookReports = null, running = RunningConfig(enabledAtBoot = false))
        for (state in listOf(added, lifted, switchedOn)) {
            assertEquals(ModuleStatus.WAITING, state.status)
            assertNull(state.setupStepsDone)
        }
        assertNull(running.copy(hookReportsRead = false).setupStepsDone)
        // Without a newer LSPosed none of the steps helps.
        assertNull(running.copy(framework = running.framework.copy(apiVersion = REQUIRED_API - 1)).setupStepsDone)
    }

    @Test
    fun `a call that gets lost is made again`() = runBlocking {
        var calls = 0
        assertEquals("answer", HookReports.askAgain(waitMs = 1) { if (++calls == 2) "answer" else null })
        assertEquals(2, calls)
        assertNull(HookReports.askAgain<String>(waitMs = 1) { calls++; null })
        assertEquals(4, calls)
        assertEquals("answer", HookReports.askAgain(waitMs = 60_000) { "answer" })
    }
}
