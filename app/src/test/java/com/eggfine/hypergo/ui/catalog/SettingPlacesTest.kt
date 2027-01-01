package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.flymeDestination
import com.eggfine.hypergo.ui.screens.modules.OTHER_WINDOW_SETTINGS
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.Sharing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Some settings went to the page where people look for them. What was pinned or shared before has to find them there. */
class SettingPlacesTest {
    /** [id] is what is stored of a pinned row, [key] what is in a backup or a code. */
    private class Moved(val title: Int, val id: String, val key: String, val value: Any, val from: HyperGoSubPage, val to: HyperGoSubPage)

    private val moved = listOf(
        Moved(R.string.rename_app_icons, "ssn_app_icon_names", "ssn_app_icon_names", "a.b\tOne", HyperGoSubPage.SHARE_SEARCH, HyperGoSubPage.HOME_ICONS),
        Moved(R.string.share_app_from_launcher, "ssn_share_app", "ssn_share_app_from_launcher", true, HyperGoSubPage.SHARE_SEARCH, HyperGoSubPage.HOME_ICONS),
        Moved(
            R.string.disable_forced_app_link_domain_verification, "install_disable_forced_app_link_domain_verification",
            "fw_disable_domain_verify", true, HyperGoSubPage.INSTALL, HyperGoSubPage.BROWSER
        ),
        Moved(R.string.turn_on_flashlight_as_soon, "isl4_flashlight_auto", "isl4_lockscreen_flashlight_auto_on", true, HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.LOCK_PRIVACY),
        Moved(
            R.string.skip_usb_install_blocking_and_accessibility, "sec_usb_a11y",
            "sec_bypass_usb_install_a11y", true, HyperGoSubPage.PERMISSIONS, HyperGoSubPage.INSTALL
        )
    )

    private fun entry(title: Int) = SettingCatalog.entries.single { it.titleRes == title }

    @Test
    fun `a pinned row opens the new page`() {
        for (one in moved) {
            val item = PinnedItem.fromKey(one.id) as PinnedItem.Setting
            assertEquals(one.id, one.title, item.feature.titleRes)
            assertEquals(one.id, one.to, item.page)
            assertEquals(one.id, one.to, entry(one.title).page)
            assertFalse(one.id, SettingCatalog.onPage(one.from).any { it.titleRes == one.title })
        }
        // The pages that they left can still be pinned.
        for (page in moved.map { it.from } - HyperGoSubPage.NOTIF_CONTROL_CENTER) assertEquals(page, PinnedItem.fromKey("page:${page.name}")?.page)
    }

    @Test
    fun `a code from before still sets them`() {
        for (one in moved) {
            val draft = Sharing.preview(SharedConfig(version = 16, pages = setOf(one.from.name), values = mapOf(one.key to one.value)), ConfigSnapshot())
            assertTrue(one.id, entry(one.title) in draft.changes)
        }
    }

    @Test
    fun `a whole page from before does not reset what has come to it since`() {
        // Nobody could share the page for icons before there was one.
        for (one in moved.filter { it.to != HyperGoSubPage.HOME_ICONS }) {
            val mine = entry(one.title).switch!!.turn(ConfigSnapshot(), true)
            fun isKept(version: Int, page: HyperGoSubPage) =
                entry(one.title).switch!!.isOn(Sharing.preview(SharedConfig(version = version, pages = setOf(page.name)), mine).result)
            assertTrue(one.id, isKept(16, one.to))
            assertFalse(one.id, isKept(17, one.to))
        }
    }

    @Test
    fun `sharing a page takes what is on it now`() {
        for (one in moved.filter { it.value == true }) {
            val config = entry(one.title).switch!!.turn(ConfigSnapshot(), true)
            assertEquals(one.id, listOf(entry(one.title)), Sharing.draft(config, one.to, emptyList()).entries)
            assertFalse(one.id, entry(one.title) in Sharing.draft(config, one.from, emptyList()).entries)
        }
        assertTrue(Sharing.canShare(HyperGoSubPage.HOME_ICONS))
        assertTrue(HyperGoSubPage.HOME_ICONS in HomeCategory.HOME_GESTURES.subPages)
    }

    @Test
    fun `the other settings for windows lead to their rows`() {
        for ((title, page) in OTHER_WINDOW_SETTINGS) {
            val entry = SettingCatalog.find(if (page.flymeDetail) HyperGoSubPage.FLYME else page, title, null, null)
            assertNotNull("$page", entry)
            assertEquals(page, if (page.flymeDetail) flymeDestination(entry!!) else entry!!.page)
        }
        assertTrue(OTHER_WINDOW_SETTINGS.none { it.second == HyperGoSubPage.FLOATING_WINDOWS })
    }
}
