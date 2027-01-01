package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportSummaryTest {
    private val aod = AodState.describe("OS4.0.10.0.XBLCNXM") { if (it == "doze_always_on") "1" else null }

    private fun summary(reports: HookReports?, aod: String = this.aod) =
        ReportExporter.summary(FrameworkStatus(), reports, listOf("com.android.systemui：demo"), "没看到", aod, hasLog = false).lines()

    /** It is wanted most when something did not start, so it must not depend on the answer of the system. */
    @Test
    fun `the always-on display is described with and without an answer of the system`() {
        for (reports in listOf(null, HookReports())) {
            val lines = summary(reports)
            val start = lines.indexOf("息屏状态（导出时系统里的值）")
            assertEquals(aod.lines(), lines.subList(start + 1, start + 5))
            assertEquals("", lines[start + 5])
        }
    }

    @Test
    fun `what was there before is still there, in the same order`() {
        fun without(reports: HookReports?) = summary(reports).toMutableList().apply {
            val start = indexOf("息屏状态（导出时系统里的值）")
            subList(start, start + 6).clear()
        }
        val starts = listOf("HyperGO ", "手机：", "系统：", "框架：", "没勾选的作用域：无", "改同样应用的其他模块（", "日志：无 Root，未包含", "")
        fun check(lines: List<String>, rest: List<String>) {
            starts.forEachIndexed { at, start -> assertTrue(lines[at], lines[at].startsWith(start)) }
            assertEquals(rest, lines.drop(starts.size))
        }
        check(without(null), listOf("system_server 没有应答：没勾选系统框架，或更新后还没重启手机。", ""))
        check(without(HookReports()), listOf("需要留意（1）", "- com.android.systemui：demo", "", "运行过的进程（0）", ""))
    }
}
