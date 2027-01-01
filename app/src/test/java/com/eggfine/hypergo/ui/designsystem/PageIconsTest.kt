package com.eggfine.hypergo.ui.designsystem

import com.eggfine.hypergo.ui.HyperGoSubPage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pages are told apart by their icons in the pinned and recent ones, where any of them can stand next to each other. */
class PageIconsTest {
    private fun sharedBy(nameOf: (HyperGoSubPage) -> String) =
        HyperGoSubPage.entries.groupBy(nameOf).filterValues { it.size > 1 }

    @Test
    fun `no two pages have the same icon`() {
        assertEquals(emptyMap<String, Any>(), sharedBy { it.miuixIcon.name })
        assertEquals(emptyMap<String, Any>(), sharedBy { it.materialIcon.name })
    }

    /** Filled ones are only for the tab that is open. */
    @Test
    fun `pages have icons of lines`() {
        assertEquals(emptyList<HyperGoSubPage>(), HyperGoSubPage.entries.filter { it.miuixIcon.name.endsWith("Fill") })
        assertEquals(emptyList<HyperGoSubPage>(), HyperGoSubPage.entries.filterNot { it.materialIcon.name.startsWith("Outlined.") || it.materialIcon.name.startsWith("LineIcons.Wide.") })
        // Some of the outlined ones are filled all the same.
        val solid = setOf("Apps", "SignalCellularAlt", "StackedBarChart", "ViewCarousel").map { "Outlined.$it" }
        assertEquals(emptyList<HyperGoSubPage>(), HyperGoSubPage.entries.filter { it.materialIcon.name in solid })
    }
}
