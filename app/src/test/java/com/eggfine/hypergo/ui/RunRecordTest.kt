package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FeatureError
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunRecordTest {
    private val clock = StatusBarConfig(clockEnabled = true)
    private val recents = SystemModulesConfig().let { it.copy(gestureNav = it.gestureNav.copy(hideRecentsClearButton = true)) }

    private fun feature(id: String, state: State, hooks: Int = 0) = FeatureReport(
        id, state, hooks, emptyList(), if (state == State.FAILED) listOf(FeatureError(if (hooks == 0) "install" else "a_hook", "Exception", 1)) else emptyList()
    )

    private fun process(vararg features: FeatureReport, name: String = SYSTEM_UI, started: Long = 100, isAlive: Boolean = true) =
        ProcessReport(name, name, 1, BuildConfig.VERSION_CODE, started, started, false, features.toList(), emptyList(), isAlive)

    private fun state(
        vararg processes: ProcessReport,
        statusBar: StatusBarConfig = clock,
        system: SystemModulesConfig = SystemModulesConfig(),
        paused: List<PausedTarget> = emptyList(),
        launcher: Boolean = false
    ) = HyperGoUiState(
        statusBar = statusBar,
        system = system,
        framework = FrameworkStatus(isBound = true, apiVersion = REQUIRED_API),
        frameworkChecked = true,
        hookReports = HookReports(processes.toList(), emptyList(), paused),
        nativeHomeFuseTripped = launcher
    )

    @Test
    fun `a feature that found nothing is told on the home page and on its page`() {
        val state = state(process(feature(CLOCK, State.NOT_FOUND)))
        assertEquals(ModuleStatus.TRIPPED, state.status)
        assertEquals(1, state.notWorkingCount)
        assertEquals(0, state.trippedCount)
        assertTrue(state.mayNotWork(HyperGoSubPage.CLOCK))
        assertEquals(HyperGoSubPage.CLOCK, state.runRecord?.problemOn(HyperGoSubPage.CLOCK)?.page)
    }

    @Test
    fun `pages without a setting in use say nothing`() {
        val reports = process(feature(CLOCK, State.NOT_FOUND))
        assertFalse(state(reports).mayNotWork(HyperGoSubPage.FONT))
        val untouched = state(reports, statusBar = StatusBarConfig())
        assertFalse(untouched.mayNotWork(HyperGoSubPage.CLOCK))
        assertEquals(ModuleStatus.ACTIVE, untouched.status)
    }

    @Test
    fun `nothing is said while HyperGO is off or what runs is unknown`() {
        val state = state(process(feature(CLOCK, State.NOT_FOUND)))
        assertFalse(state.copy(moduleEnabled = false).mayNotWork(HyperGoSubPage.CLOCK))
        assertFalse(state.copy(framework = FrameworkStatus()).mayNotWork(HyperGoSubPage.CLOCK))
        assertFalse(state.copy(hookReports = null).mayNotWork(HyperGoSubPage.CLOCK))
    }

    @Test
    fun `errors now and then are not the same as having no effect`() {
        val sometimes = state(process(feature(CLOCK, State.FAILED, hooks = 3)))
        assertEquals(ModuleStatus.ACTIVE, sometimes.status)
        assertFalse(sometimes.mayNotWork(HyperGoSubPage.CLOCK))
        assertEquals(1, sometimes.runRecord?.problems?.size)

        val atStart = state(process(feature(CLOCK, State.FAILED, hooks = 0)))
        assertEquals(1, atStart.notWorkingCount)
        assertTrue(atStart.mayNotWork(HyperGoSubPage.CLOCK))
    }

    @Test
    fun `an error now and then does not hide what has no effect on the same page`() {
        val state = state(process(feature(CLOCK, State.FAILED, hooks = 3), feature(ROW, State.NOT_FOUND)))
        assertEquals(1, state.notWorkingCount)
        assertEquals(State.NOT_FOUND, state.runRecord?.problemOn(HyperGoSubPage.CLOCK)?.state)
    }

    @Test
    fun `what has no effect is listed before what fails now and then`() {
        val state = state(
            process(feature(ICONS, State.FAILED, hooks = 3), feature(CLOCK, State.NOT_FOUND)),
            statusBar = clock.copy(batteryDetailEnabled = true)
        )
        assertEquals(listOf(HyperGoSubPage.CLOCK, HyperGoSubPage.BATTERY_INFO), state.runRecord?.problems?.map { it.page })
    }

    @Test
    fun `the home page counts the rows and cards of the run record`() {
        val state = state(
            process(feature(CLOCK, State.STOPPED), feature(ROW, State.STOPPED)),
            paused = listOf(PausedTarget("com.android.mms", 1, 3, "")), launcher = true
        )
        // Both features are one row, as they are on the same page.
        assertEquals(1, state.runRecord?.stopped?.size)
        assertEquals(3, state.notWorkingCount)
        assertEquals(state.notWorkingCount, state.trippedCount)
    }

    @Test
    fun `a stopped launcher counts without reports and is told where it matters`() {
        val state = state(system = recents, launcher = true)
        assertTrue(state.mayNotWork(HyperGoSubPage.RECENTS))
        assertFalse(state.mayNotWork(HyperGoSubPage.CLOCK))
        assertFalse(state(launcher = true).mayNotWork(HyperGoSubPage.RECENTS))
        assertEquals(1, state.copy(hookReports = null).notWorkingCount)
    }

    @Test
    fun `the pages of a paused app say so`() {
        val state = state(paused = listOf(PausedTarget(SYSTEM_UI, 1, 3, "")))
        assertTrue(state.mayNotWork(HyperGoSubPage.CLOCK))
        assertFalse(state.mayNotWork(HyperGoSubPage.WIFI))
    }

    @Test
    fun `a hook that fails later is no failure at the start`() {
        val late = FeatureReport(CLOCK, State.FAILED, 0, emptyList(), listOf(FeatureError("clock_text", "Exception", 1)))
        assertEquals(0, state(process(late)).notWorkingCount)
    }

    @Test
    fun `only new reports tell how a restart went`() {
        fun count(process: ProcessReport) =
            RunRecord.notWorkingAfterRestart(HookReports(listOf(process)), ConfigSnapshot(clock), setOf(SYSTEM_UI), 200)
        val broken = feature(CLOCK, State.NOT_FOUND)
        assertNull(count(process(broken, started = 100)))
        assertNull(count(process(broken, started = 300, isAlive = false)))
        assertNull(count(process(broken, started = 300, name = "com.android.mms")))
        assertEquals(1, count(process(broken, started = 300)))
        assertEquals(0, count(process(feature(CLOCK, State.WORKING, hooks = 2), started = 300)))
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val CLOCK = "statusbar_clock_and_font"
        const val ROW = "statusbar_row_layout"
        const val ICONS = "statusbar_icon_extras"
    }
}
