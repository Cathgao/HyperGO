package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FeatureError
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.data.RunningTargetInfo
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunRecordTest {
    private val clock = StatusBarConfig(clockEnabled = true)
    private val centered = clock.copy(centerShadeClock = true)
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
        hookReportsRead = true,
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
        val state = state(process(feature(CLOCK, State.FAILED, hooks = 3), feature(ROW, State.NOT_FOUND)), statusBar = centered)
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
            process(feature(CLOCK, State.STOPPED), feature(ROW, State.STOPPED)), statusBar = centered,
            paused = listOf(PausedTarget(MESSAGES, 1, 3, "")), launcher = true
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
    fun `what is not in use is listed but not counted`() {
        for (broken in listOf(feature(CLOCK, State.FAILED), feature(CLOCK, State.STOPPED))) {
            val state = state(process(broken), statusBar = StatusBarConfig())
            assertEquals(ModuleStatus.ACTIVE, state.status)
            assertEquals(0, state.notWorkingCount)
            assertFalse(state.mayNotWork(HyperGoSubPage.CLOCK))
            assertEquals(1, state.runRecord?.problems?.size)
        }
    }

    /** These always look for their place, and other settings of their page are in use. */
    @Test
    fun `a neighbour on the page does not make a feature wanted`() {
        fun count(id: String, config: ConfigSnapshot, state: State) =
            state(process(feature(id, state)), statusBar = config.statusBar, system = config.system).notWorkingCount

        val system = SystemModulesConfig()
        val pageInUse = mapOf(
            "settings_channel_notification" to ConfigSnapshot(system = system.copy(notifCc = system.notifCc.copy(autoExpandNotifications = true))),
            ROW to ConfigSnapshot(clock),
            "flyme_light_launch" to ConfigSnapshot(system = system.copy(flyme = system.flyme.copy(hover = true)))
        )
        val wanted = mapOf<String, ConfigSnapshot.() -> ConfigSnapshot>(
            "settings_channel_notification" to { copy(system = this.system.copy(settingsStorage = this.system.settingsStorage.copy(moreChannelOptions = true))) },
            ROW to { copy(statusBar = centered) },
            "flyme_light_launch" to { copy(system = this.system.copy(flyme = this.system.flyme.copy(light = true))) }
        )
        for ((id, config) in pageInUse) for (state in listOf(State.NOT_FOUND, State.FAILED)) {
            assertTrue(id, pagesOf(id).any { (SettingCatalog.activeCounts(config)[it] ?: 0) > 0 })
            assertEquals("$id $state", 0, count(id, config, state))
            assertEquals("$id $state", 1, count(id, wanted.getValue(id)(config), state))
        }
    }

    @Test
    fun `every known purpose belongs to a setting of its page`() {
        val on = SettingCatalog.entries.fold(ConfigSnapshot()) { config, entry -> entry.switch?.turn?.invoke(config, true) ?: config }
        val all = on.copy(
            statusBar = on.statusBar.copy(regionSamplingMode = 1),
            system = on.system.copy(shareSearchNfc = on.system.shareSearchNfc.copy(appIconNames = "a=b", textMenuHiddenPackages = "a"))
        )
        for (id in featuresWithPurpose) {
            assertTrue(id, pagesOf(id).isNotEmpty())
            assertFalse(id, isWanted(id, ConfigSnapshot()))
            assertTrue(id, isWanted(id, all))
        }
    }

    @Test
    fun `a hook that fails later is no failure at the start`() {
        val late = FeatureReport(CLOCK, State.FAILED, 0, emptyList(), listOf(FeatureError("clock_text", "Exception", 1)))
        assertEquals(0, state(process(late)).notWorkingCount)
    }

    @Test
    fun `the launcher is not stopped while the protection is off`() {
        val unprotected = recents.copy(engineering = recents.engineering.copy(safeModeFuseEnabled = false))
        assertEquals(1, state(system = recents, launcher = true).notWorkingCount)
        val state = state(system = unprotected, launcher = true)
        assertEquals(0, state.notWorkingCount)
        assertFalse(state.mayNotWork(HyperGoSubPage.RECENTS))
    }

    private fun afterRestart(
        vararg processes: ProcessReport, packages: Set<String> = setOf(SYSTEM_UI), running: List<String> = listOf(SYSTEM_UI), launcher: Boolean = false
    ): Int? {
        // As LSPosed knows them, with the process ID of the report where there is one.
        val targets = running.map { name -> RunningTargetInfo(processes.firstOrNull { it.processName == name }?.pid ?: 99, 0, name, "") }
        return RunRecord.notWorkingAfterRestart(HookReports(processes.toList(), targets), ConfigSnapshot(clock), packages, 200, launcher)
    }

    @Test
    fun `only new reports tell how a restart went`() {
        val broken = feature(CLOCK, State.NOT_FOUND)
        assertNull(afterRestart(process(broken, started = 100)))
        assertNull(afterRestart(process(broken, started = 300, isAlive = false)))
        assertNull(afterRestart(process(broken, started = 300, name = MESSAGES)))
        assertNull(afterRestart(process(broken, started = 300), running = emptyList()))
        assertEquals(1, afterRestart(process(broken, started = 300)))
        assertEquals(0, afterRestart(process(feature(CLOCK, State.WORKING, hooks = 2), started = 300)))
    }

    @Test
    fun `nothing is said before everything that runs has reported`() {
        val messages = process(name = MESSAGES, started = 300)
        val both = setOf(SYSTEM_UI, MESSAGES)
        assertNull(afterRestart(messages, packages = both, running = listOf(MESSAGES, SYSTEM_UI)))
        // Android starts System UI again, so it is only late.
        assertNull(afterRestart(messages, packages = both, running = listOf(MESSAGES)))
        // Other apps wait until somebody opens them.
        val systemUi = process(feature(CLOCK, State.WORKING, hooks = 2), started = 300)
        assertEquals(0, afterRestart(systemUi, packages = both))
        assertNull(afterRestart(systemUi, packages = both, running = listOf(SYSTEM_UI, "$MESSAGES:push")))
    }

    @Test
    fun `the launcher is never said to work`() {
        val fine = process(feature(CLOCK, State.WORKING, hooks = 2), started = 300)
        val broken = process(feature(CLOCK, State.NOT_FOUND), started = 300)
        val both = setOf(SYSTEM_UI, RunRecord.LAUNCHER)
        val running = listOf(SYSTEM_UI, RunRecord.LAUNCHER)
        assertNull(afterRestart(fine, packages = both, running = running))
        assertEquals(1, afterRestart(fine, packages = both, running = running, launcher = true))
        assertEquals(2, afterRestart(broken, packages = both, running = running, launcher = true))
        assertNull(afterRestart(packages = setOf(RunRecord.LAUNCHER)))
        assertEquals(1, afterRestart(packages = setOf(RunRecord.LAUNCHER), launcher = true))
        // It says nothing about a restart without the launcher.
        assertEquals(0, afterRestart(fine, launcher = true))
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val MESSAGES = "com.android.mms"
        const val CLOCK = "statusbar_clock_and_font"
        const val ROW = "statusbar_row_layout"
        const val ICONS = "statusbar_icon_extras"
    }
}
