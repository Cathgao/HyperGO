package com.eggfine.hypergo.ui.screens

import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.screens.modules.CONTROL_CENTER_ROWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A row that is opened from elsewhere is only found when the page knows which of its tabs has it. */
class NotificationTabsTest {
    private val page = File("src/main/java/com/eggfine/hypergo/ui/screens/modules/IslandAndHomePages.kt").readText()
        .substringAfter("fun NotificationsAndControlCenterPage(").substringBefore("\n}\n")

    private fun rows(tab: String): Set<Int> = Regex("""title = stringResource\(R\.string\.(\w+)\)""").findAll(tab)
        .map { R.string::class.java.getField(it.groupValues[1]).getInt(null) }.toSet()

    private val notifications = rows(page.substringAfter("if (tab == 0) {").substringBefore("\n        } else {\n"))
    private val controlCenter = rows(page.substringAfter("\n        } else {\n"))

    @Test
    fun `the list of rows in the second tab is what is drawn there`() {
        assertEquals(controlCenter, CONTROL_CENTER_ROWS)
        assertEquals(emptySet<Int>(), notifications intersect CONTROL_CENTER_ROWS)
    }

    @Test
    fun `each setting of the page is in one of the tabs`() {
        val settings = SettingCatalog.entries.filter { it.page == HyperGoSubPage.NOTIF_CONTROL_CENTER }.map { it.titleRes }.toSet()
        assertTrue(settings.isNotEmpty())
        assertEquals(emptySet<Int>(), settings - notifications - controlCenter)
    }
}
