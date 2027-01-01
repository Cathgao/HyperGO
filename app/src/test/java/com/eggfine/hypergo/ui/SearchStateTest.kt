package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchStateTest {
    private fun on(theme: AppTheme, tab: HyperGoTab) = HyperGoUiState(appearance = Appearance(theme), selectedTab = tab)

    @Test
    fun `closing the search leads back to where it was opened`() {
        for (theme in AppTheme.entries) for (tab in HyperGoTab.entries) {
            // The search bar opens once more when it is on screen.
            val searching = on(theme, tab).withSearch().withSearch().copy(searchQuery = "clock")
            assertTrue(searching.isSearching)
            assertEquals("$theme $tab", if (theme == AppTheme.GLASS) tab else HyperGoTab.FEATURES, searching.selectedTab)
            val closed = searching.withoutSearch()
            assertFalse(closed.isSearching)
            assertEquals("", closed.searchQuery)
            assertEquals("$theme $tab", tab, closed.selectedTab)
        }
    }

    @Test
    fun `a tab that was chosen during the search stays`() {
        val searching = on(AppTheme.CLASSIC, HyperGoTab.HOME).withSearch()
        assertEquals(HyperGoTab.ABOUT, searching.onTab(HyperGoTab.ABOUT).withoutSearch().selectedTab)
    }

    @Test
    fun `what the app itself offers needs no other app`() {
        val state = HyperGoUiState(installedApps = emptySet())
        assertEquals(R.string.not_installed, state.unavailable(HyperGoSubPage.UPDATER))
        val rows = FeatureSearchIndex.allFeatures.associateBy { it.id }
        for (id in listOf("app_update_search", "app_update_check")) assertNull(id, state.unavailable(rows.getValue(id)))
        assertEquals(R.string.not_installed, state.unavailable(rows.getValue("page:UPDATER")))
    }

    @Test
    fun `there is always a page to go to before anything is typed`() {
        val fresh = HyperGoUiState()
        assertEquals(emptyList<HyperGoSubPage>(), fresh.recentInSearch)
        assertEquals(RECENT_PAGES_ON_HOME, fresh.suggestedInSearch.size)
        // The home page leaves out what is pinned, as it is right above there.
        val recent = HomeCategory.STATUS_BAR.subPages
        val pinned = fresh.copy(recentPages = recent, pinned = recent.map(PinnedItem::Page))
        assertEquals(emptyList<HyperGoSubPage>(), pinned.recentOnHome + pinned.suggestedOnHome)
        assertEquals(recent.take(RECENT_PAGES_ON_HOME), pinned.recentInSearch)
        assertEquals(emptyList<HyperGoSubPage>(), pinned.suggestedInSearch)
    }
}
