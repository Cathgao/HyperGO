package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.Sharing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What moved to another page is still found by what an older version stored or shared. */
class MovedSettingsTest {
    private val moved = mapOf(
        "icon_ignore_sys_hide" to R.string.ignore_system_icon_hiding,
        "layout_show_alarm_only_before_it_rings" to R.string.show_alarm_only_before_it_rings
    )

    @Test
    fun `a pinned row opens the page where the setting is now`() {
        for ((id, title) in moved) {
            val item = PinnedItem.fromKey(id) as PinnedItem.Setting
            assertEquals(id, HyperGoSubPage.ICON_VISIBILITY, item.page)
            assertEquals(id, item.page, SettingCatalog.entries.single { it.titleRes == title }.page)
            assertEquals("it is stored as before", id, item.key)
        }
        assertTrue((PinnedItem.fromKey("icon_ignore_sys_hide") as PinnedItem.Setting).feature.switch != null)
    }

    @Test
    fun `a code of the page where it was still sets it`() {
        val older = SharedConfig(pages = setOf("LAYOUT"), values = mapOf("sb_ignore_sys_hide" to true, "sb_alarm_pre_ring_h" to 3))
        val draft = Sharing.preview(older, ConfigSnapshot())
        assertEquals(moved.values.toSet(), draft.changes.map { it.titleRes }.toSet())
        assertTrue(draft.imported.statusBar.ignoreSysIconHide)
        assertEquals(3, draft.imported.statusBar.alarmPreRingHours)
    }
}
