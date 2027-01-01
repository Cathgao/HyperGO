package com.eggfine.hypergo.ui

import androidx.compose.runtime.saveable.SaverScope
import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedPlaceTest {
    /** What the next process gets of it. */
    private fun SavedStateHandle.afterRestart() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun `the tab and the open pages are there again`() {
        val place = Place(HyperGoTab.FEATURES, listOf(HyperGoSubPage.STATUS_BAR, HyperGoSubPage.BATTERY))
        val saved = SavedStateHandle().also { it.place = place }
        assertEquals(place, saved.afterRestart().place)

        // Going back to the tab is saved as well.
        saved.place = place.copy(pages = emptyList())
        assertEquals(Place(HyperGoTab.FEATURES), saved.afterRestart().place)
    }

    @Test
    fun `the app starts at home without a saved place`() = assertEquals(Place(HyperGoTab.HOME), SavedStateHandle().place)

    @Test
    fun `names of another version are left out`() {
        val saved = SavedStateHandle(mapOf("tab" to "GONE", "pages" to arrayListOf("STATUS_BAR", "GONE", "BATTERY")))
        assertEquals(Place(HyperGoTab.HOME, listOf(HyperGoSubPage.STATUS_BAR, HyperGoSubPage.BATTERY)), saved.place)
    }

    @Test
    fun `a page whose draft is gone does not come back empty`() {
        for (page in listOf(HyperGoSubPage.LIGHT_WORKSHOP, HyperGoSubPage.SHARE_SETTINGS, HyperGoSubPage.IMPORT_SETTINGS)) {
            val saved = SavedStateHandle().also { it.place = Place(HyperGoTab.SETTINGS, listOf(HyperGoSubPage.APPEARANCE, page)) }
            assertEquals(Place(HyperGoTab.SETTINGS, listOf(HyperGoSubPage.APPEARANCE)), saved.afterRestart().place)
        }
    }

    @Test
    fun `a choice is kept by its name`() {
        val saver = nameSaver<HyperGoSubPage>()
        val scope = SaverScope { true }
        assertEquals("BATTERY", with(saver) { scope.save(HyperGoSubPage.BATTERY) })
        assertNull(with(saver) { scope.save(null) })
        assertEquals(HyperGoSubPage.BATTERY, saver.restore("BATTERY"))
        assertNull(saver.restore("GONE"))
    }
}
