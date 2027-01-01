package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.FeatureError
import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.hook.HookRegistry
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The run record tells the user about each feature by its page, so every strategy has to be listed with one. */
class HookFeatureTest {
    private val packages = File("src/main/resources/META-INF/xposed/scope.list").readLines().map { it.trim() }.filter { it.isNotEmpty() }
    private val strategies = HookRegistry.system() + packages.flatMap(HookRegistry::of)

    @Test
    fun `every strategy is listed with its pages`() {
        assertTrue(strategies.size > 100)
        val missing = strategies.filter { !it.isInternal && it.id !in PARTS_WITHOUT_PAGE && pagesOf(it.id).isEmpty() }
        assertTrue(
            missing.joinToString("\n", "\n", "\n") {
                "${it.id} (${it.javaClass.simpleName}) is not in the run record: add it with its pages to PAGES_OF_STRATEGY in ui/HookFeature.kt"
            },
            missing.isEmpty()
        )
    }

    @Test
    fun `only parts that serve others have no page`() {
        // Without the bridge there is no report that could tell about it.
        val parts = strategies.filter { it.isInternal }.map { it.id } + "system_bridge"
        assertEquals("PARTS_WITHOUT_PAGE in ui/HookFeature.kt has the strategies with isInternal", parts.toSortedSet(), PARTS_WITHOUT_PAGE.toSortedSet())
        assertEquals("listed with a page as well", emptyList<String>(), parts.filter { pagesOf(it).isNotEmpty() })
    }

    private fun record(packageName: String, vararg features: FeatureReport, config: ConfigSnapshot = ConfigSnapshot()) =
        RunRecord.of(HookReports(listOf(ProcessReport(packageName, packageName, 1, 1, 0, 0, false, features.toList(), emptyList()))), config)

    private fun feature(id: String, state: State) = FeatureReport(id, state, 1, emptyList(), listOf(FeatureError("here", "what", 2)))

    @Test
    fun `a feature that nobody listed is still in the record`() {
        val failed = record("com.android.systemui", feature("statusbar_brand_new", State.FAILED)).problems.single()
        assertEquals(HyperGoSubPage.STATUS_BAR, failed.page)
        assertTrue(failed.details, "statusbar_brand_new" in failed.details)
        assertEquals(HyperGoSubPage.APPS, record("com.xiaomi.market", feature("new", State.NOT_FOUND)).problems.single().page)
        assertEquals(1, record("system", feature("new", State.WORKING)).workingCount)
    }

    @Test
    fun `parts that serve others stay out of the record`() {
        assertEquals(emptyList<RunRecord.PageState>(), record("system", feature("touched_window", State.FAILED)).apps.single().features)
    }

    @Test
    fun `the margins and the real signal level are found on their pages`() {
        val config = ConfigSnapshot().run { copy(statusBar = statusBar.copy(rowLeftMarginDp = 4f, mobileRealSignalLevel = true)) }
        val features = arrayOf(feature("statusbar_row_margins", State.WORKING), feature("statusbar_real_signal_level", State.NOT_FOUND))
        val record = record("com.android.systemui", *features, config = config)
        assertEquals(setOf(HyperGoSubPage.LAYOUT to State.WORKING, HyperGoSubPage.MOBILE to State.NOT_FOUND),
            record.apps.single().features.map { it.page to it.state }.toSet())
        assertEquals("not in use", 0, record("com.android.systemui", *features).problems.size)
    }
}
