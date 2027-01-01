package com.eggfine.hypergo.ui

import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What can be pinned to the home page, and what it lists as recently used. */
class ShortcutsTest {
    @Test
    fun `every page with settings can be pinned as a whole and is remembered`() {
        // HyperGO's own tools are on the settings tab.
        val tools = setOf(HyperGoSubPage.SCOPE_HOT_RELOAD, HyperGoSubPage.ADVANCED_TOOLS)
        assertEquals(tools, SettingCatalog.entries.map { it.page }.toSet() - HomeCategory.settingPages)
        for (page in listOf(HyperGoSubPage.HYPERISLAND, HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.CC_LAYOUT, HyperGoSubPage.FLYME_MBACK)) {
            assertEquals(PinnedItem.Page(page), PinnedItem.fromKey("page:$page"))
        }
        assertEquals(PinnedItem.Page(HyperGoSubPage.FLYME), PinnedItem.fromKey("flyme_suite"))
    }

    @Test
    fun `the presets are on the home page until a setting was changed`() {
        val fresh = HyperGoUiState()
        assertTrue(fresh.offersPresets)
        assertFalse(fresh.copy(statusBar = StatusBarConfig(clockEnabled = true)).offersPresets)
        // Back at the defaults, or changed by a version that did not take note of it.
        assertFalse(fresh.copy(hasChangedSettings = true).offersPresets)
    }

    @Test
    fun `no two of them have the same name`() {
        val names = HomeCategory.settingPages.groupBy { it.titleRes }.filterValues { it.size > 1 }
        assertTrue("$names", names.isEmpty())
    }

    @Test
    fun `a Flyme page is remembered instead of the list that leads to it`() {
        val recent = listOf(HyperGoSubPage.FLYME, HyperGoSubPage.CLOCK, HyperGoSubPage.FLYME_CORNER)
        assertEquals(
            listOf(HyperGoSubPage.FLYME_CORNER, HyperGoSubPage.CLOCK),
            recentAfter(HyperGoSubPage.FLYME_CORNER, recent)
        )
        assertEquals(listOf(HyperGoSubPage.CLOCK, HyperGoSubPage.FLYME, HyperGoSubPage.FLYME_CORNER), recentAfter(HyperGoSubPage.CLOCK, recent))
        assertEquals(10, recentAfter(HyperGoSubPage.ADS, HomeCategory.STATUS_BAR.subPages).size)
    }

    @Test
    fun `the settings of a Flyme page can be pinned there`() {
        assertEquals(listOf("nav_mback"), FeatureSearchIndex.onPage(HyperGoSubPage.FLYME_MBACK).map { it.id })
        assertEquals(listOf("fly_corner"), FeatureSearchIndex.onPage(HyperGoSubPage.FLYME_CORNER).map { it.id })
    }
}
