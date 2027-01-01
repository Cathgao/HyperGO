package com.eggfine.hypergo.ui

import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FeatureError
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.FrameworkStatus
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.data.RunningTargetInfo
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder

/** What the form for a problem is filled with. It goes into a public issue, by an address that must stay short. */
class ProblemFormTest {
    private val form = File("../.github/ISSUE_TEMPLATE/bug_report.yml").readText()
    private val system = ProcessReport("system", "system", 1, BuildConfig.VERSION_CODE, 100, 100, false, emptyList(), emptyList())

    private fun systemUi(vararg features: FeatureReport) = system.copy(packageName = SYSTEM_UI, processName = SYSTEM_UI, pid = 2, features = features.toList())
    private fun missing(id: String) = FeatureReport(id, State.NOT_FOUND, 0, listOf("com.example.Secret"), emptyList())

    private fun state(
        vararg processes: ProcessReport,
        config: SystemModulesConfig = SystemModulesConfig(),
        running: SystemModulesConfig = config,
        paused: List<PausedTarget> = emptyList()
    ) = HyperGoUiState(
        statusBar = StatusBarConfig(clockEnabled = true),
        system = config,
        running = RunningConfig(system = running, systemUiHooked = true),
        framework = FrameworkStatus(isBound = true, apiVersion = REQUIRED_API, scopes = listOf("system")),
        frameworkChecked = true,
        hookReportsRead = true,
        hookReports = HookReports(listOf(system) + processes, emptyList(), paused)
    )

    private fun HyperGoUiState.lines(problem: RunRecord.Problem? = null, missing: List<String>? = emptyList()) =
        statusForForm(problem, missing) { "title$it" }

    private fun address(status: List<String>, device: String = "Xiaomi 17 Pro", feature: String = "") =
        Project.problemAddress(device, "OS4.0.10.0.XBLCNXM", "LSPosed 2.2.3 (API 102)", feature, status)

    /** As a browser takes it apart. Fails when a character was cut in two. */
    private fun fields(address: String): Map<String, String> {
        assertFalse(address, Regex("%(?![0-9A-F]{2})").containsMatchIn(address))
        return address.substringAfter('?').split('&').associate {
            val value = URLDecoder.decode(it.substringAfter('='), "UTF-8")
            assertFalse(value, '\uFFFD' in value)
            it.substringBefore('=') to value
        }
    }

    @Test
    fun `every field is one of the form`() {
        val ids = Regex("""(?m)^ {4}id: (\w+)$""").findAll(form).mapTo(HashSet()) { it.groupValues[1] }
        val filled = fields(address(listOf("a"), feature = "b")) - "template"
        assertEquals(emptySet<String>(), filled.keys - ids)
        assertEquals(setOf("hypergo_version", "device", "os_version", "framework", "feature", "run_status"), filled.keys)
        // A list to choose from would only take its own texts, and a field without a name could not be found by the user.
        for (id in filled.keys) assertTrue(id, Regex("""- type: (input|textarea)\n    id: $id\n    attributes:\n      label: \S""").containsMatchIn(form))
    }

    @Test
    fun `text arrives as it is`() {
        val text = listOf("- 时钟：a+b & c=d #1 100%", "第二行 🎉")
        val filled = fields(address(text, feature = "时钟"))
        assertEquals(text.joinToString("\n"), filled["run_status"])
        assertEquals("时钟", filled["feature"])
        assertEquals("bug_report.yml", filled["template"])
        assertFalse("feature" in fields(address(text)))
    }

    @Test
    fun `the address stays short and is cut between lines`() {
        val lines = List(200) { "- 第 $it 项：找不到要改的地方🎉" }
        for (count in 0..lines.size) {
            val address = address(lines.take(count), device = "机".repeat(count) + "🎉".repeat(count), feature = "x🎉".repeat(count))
            assertTrue("$count: ${address.length}", address.length <= Project.MAX_FORM_ADDRESS)
            val sent = fields(address)["run_status"]?.lines().orEmpty()
            if (sent.size == count) assertEquals(lines.take(count), sent) else {
                assertEquals(lines.take(sent.size - 1), sent.dropLast(1))
                assertTrue(sent.last(), sent.last().startsWith("（太长"))
            }
        }
        assertTrue(address(lines).length > Project.MAX_FORM_ADDRESS - 200)
    }

    @Test
    fun `it says the same as the run record`() {
        val state = state(systemUi(missing(CLOCK), missing(WIFI)), paused = listOf(PausedTarget("com.miui.securitycenter", 1, 3, "why")))
            .copy(nativeHomeFuseTripped = true)
        val lines = state.lines()
        // The Wi-Fi icon is not in use, so nobody misses it.
        assertEquals(3, state.notWorkingCount)
        assertEquals(
            listOf(
                "没生效或停用的功能：3 项",
                "- 整个应用已暂停，崩溃 3 次（com.miui.securitycenter）",
                "- 桌面修改已停用（com.miui.home）",
                "- title${HyperGoSubPage.CLOCK.titleRes}：找不到要改的地方（$CLOCK，$SYSTEM_UI）"
            ),
            lines.takeLast(4)
        )
        assertEquals("运行状态：已激活", lines.first())
        assertTrue("没生效或停用的功能：无" in state().lines())
        assertTrue("没生效或停用的功能：系统没有应答，不知道" in state().copy(hookReports = null).lines())
    }

    @Test
    fun `a problem that is reported by itself comes before the others`() {
        // Not in use, and still somebody may ask about it.
        val state = state(systemUi(FeatureReport(WIFI, State.FAILED, 2, emptyList(), listOf(FeatureError("a_hook", "Exception", 4)))))
        val problem = state.runRecord!!.problems.single()
        assertEquals("反馈的这一项：title${HyperGoSubPage.WIFI.titleRes}：出错 4 次（$WIFI，$SYSTEM_UI）", state.lines(problem)[1])
        assertEquals("没生效或停用的功能：无", state.lines(problem).last())
    }

    @Test
    fun `restarts that are still to come are named`() {
        assertTrue("改了设置还没重启的：无" in state().lines())
        val plain = SystemModulesConfig()
        val changed = plain.copy(gestureNav = plain.gestureNav.copy(disableTaskSnapshotMask = !plain.gestureNav.disableTaskSnapshotMask))
        val line = state(config = changed, running = plain).lines().single { it.startsWith("改了设置还没重启的") }
        assertTrue(line, line.endsWith("（要重启手机）"))

        val updated = state().copy(hookReports = HookReports(listOf(system.copy(moduleVersion = BuildConfig.VERSION_CODE - 1))))
        assertEquals("运行状态：待重启手机，系统里还是另一个版本", updated.lines().first())
        val first = state().copy(hookReports = null)
        assertEquals("运行状态：待重启手机，系统里还没有运行", first.lines().first())
    }

    @Test
    fun `scopes that are not selected are named, a few of them`() {
        val scopes = SystemModuleCatalog.declaredScopes.map { it.first }
        fun line(missing: List<String>?) = state().lines(missing = missing).singleOrNull { it.startsWith("没勾选的作用域：") }
        assertEquals("没勾选的作用域：无", line(emptyList()))
        assertEquals("没勾选的作用域：$SYSTEM_UI、com.miui.home", line(listOf(SYSTEM_UI, "com.miui.home")))
        assertTrue(line(scopes)!!.endsWith(" 等 ${scopes.size} 个"))
        assertEquals("LSPosed did not say", null, line(null))
    }

    @Test
    fun `nothing in it is from the user`() {
        val plain = SystemModulesConfig()
        val config = plain.copy(
            framework = plain.framework.copy(appRefreshRateOn = true, appRefreshRates = "$APP:60"),
            shareSearchNfc = plain.shareSearchNfc.copy(appIconNames = "$APP\tSecret", sharePinnedPackages = APP)
        )
        val own = systemUi(missing(CLOCK), missing("rename_app_icons")).copy(packageName = APP, processName = APP, pid = 3)
        val state = state(systemUi(missing(CLOCK), missing("rename_app_icons")), own, config = config, running = plain, paused = listOf(PausedTarget(APP, 1, 2, "$APP Secret")))
            .run { copy(statusBar = statusBar.copy(notifGlyphSkip = APP), framework = framework.copy(runningTargets = listOf(RunningTargetInfo(3, 1, APP, "")))) }
        val record = state.runRecord!!
        assertTrue(record.problems.any { it.packageName == APP } && state.pendingChanges.isNotEmpty())
        for (problem in record.problems + null) {
            val text = state.lines(problem).joinToString("\n")
            assertFalse(text, APP in text || "Secret" in text)
            assertTrue(text, "其他应用" in text)
        }
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val CLOCK = "statusbar_clock_and_font"
        const val WIFI = "statusbar_wifi_icon"
        const val APP = "org.example.private"
    }
}
