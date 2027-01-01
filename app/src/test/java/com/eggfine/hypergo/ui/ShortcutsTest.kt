package com.eggfine.hypergo.ui

import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.screens.tileNote
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        // The list of the Flyme features has none of its own, so only all of it can be pinned.
        assertEquals(emptyList<Any>(), FeatureSearchIndex.onPage(HyperGoSubPage.FLYME))
    }

    @Test
    fun `a pinned setting belongs to the page that offers it`() {
        for (page in HomeCategory.settingPages) for (feature in FeatureSearchIndex.onPage(page)) {
            assertEquals(feature.id, page, PinnedItem.Setting(feature).page)
        }
        val pages = mapOf(
            "nav_mback" to HyperGoSubPage.FLYME_MBACK, "fly_index" to HyperGoSubPage.FLYME_INDEX,
            "fly_cc" to HyperGoSubPage.FLYME_CC, "fly_glyphs" to HyperGoSubPage.FLYME_SHADE, "sb_row_scale" to HyperGoSubPage.LAYOUT
        )
        for ((id, page) in pages) assertEquals(id, page, PinnedItem.fromKey(id)?.page)
    }

    @Test
    fun `the Flyme pages count their own settings`() {
        val system = SystemModulesConfig(
            gestureNav = GestureNavConfig(mBackEnabled = true),
            flyme = FlymeConfig(corners = true, cornerSize = 60, index = true)
        )
        val counts = HyperGoUiState(system = system).activeCounts
        assertEquals(1, counts[HyperGoSubPage.FLYME_MBACK])
        assertEquals(2, counts[HyperGoSubPage.FLYME_CORNER])
        assertEquals(1, counts[HyperGoSubPage.FLYME_INDEX])
        assertEquals(0, counts[HyperGoSubPage.FLYME_HOVER])
        assertEquals(4, counts[HyperGoSubPage.FLYME])
    }

    @Test
    fun `the tile of a Flyme page says so once`() {
        assertEquals("Flyme", tileNote(HyperGoSubPage.FLYME_CC, "Control center"))
        assertNull(tileNote(HyperGoSubPage.FLYME_RINGS, "Flyme ringtones"))
        assertNull(tileNote(HyperGoSubPage.NOTIF_CONTROL_CENTER, "Control center"))
    }
}
