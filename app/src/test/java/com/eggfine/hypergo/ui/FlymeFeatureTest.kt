package com.eggfine.hypergo.ui

import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.ui.screens.modules.ramp
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.*
import org.junit.Test

class FlymeFeatureTest {
    @Test fun everyCatalogEntryCanBeOpenedInItsOwnSection() {
        val pages = SettingCatalog.onPage(HyperGoSubPage.FLYME).map(::flymeDestination).toSet()
        // The wallpapers, icons and sounds keep their choices themselves and have no entry among the module settings.
        assertEquals(HyperGoSubPage.entries.filter { it.flymeDetail }.toSet() - setOf(HyperGoSubPage.FLYME_ALIVE, HyperGoSubPage.FLYME_ALIVE_ALL, HyperGoSubPage.FLYME_ALIVE_AUTO, HyperGoSubPage.FLYME_ICONS,
            HyperGoSubPage.FLYME_TONES, HyperGoSubPage.FLYME_TONE_MESSAGE, HyperGoSubPage.FLYME_TONE_MAIL, HyperGoSubPage.FLYME_TONE_CALENDAR, HyperGoSubPage.FLYME_TONE_OTHER), pages)
        assertEquals(10, pages.size)
    }

    @Test fun flymeFollowsTheFourCardsAndExistingShortcutsStillResolve() {
        val page = HyperGoSubPage.FLYME
        assertEquals(HomeCategory.FLYME, HomeCategory.entries[4])
        assertEquals(page, HomeCategory.FLYME.page)
        assertFalse(page in HomeCategory.innerPages)
        assertTrue(page in HomeCategory.settingPages)
        assertTrue(page in HomeCategory.shortcutPages)
        assertEquals(PinnedItem.Page(page), PinnedItem.fromKey("page:FLYME"))
    }

    @Test fun sharedMbackCountsOnceInTheFeatureGrid() {
        val state = HyperGoUiState(system = SystemModulesConfig(
            gestureNav = GestureNavConfig(mBackEnabled = true),
            flyme = FlymeConfig(corners = true, hover = true, light = true, index = true)))
        assertEquals(5, state.activeCount(HomeCategory.FLYME))
        assertEquals(0, state.activeCount(HomeCategory.HOME_GESTURES))
        assertEquals(1, state.activeCounts[HyperGoSubPage.GESTURE_BAR])
    }

    @Test fun flightEasingStopsAtTheEdges() {
        assertEquals(0f, ramp(.1f, .2f, .8f), 0f)
        assertEquals(.5f, ramp(.5f, .2f, .8f), .001f)
        assertEquals(1f, ramp(1f, .2f, .8f), 0f)
    }
}
