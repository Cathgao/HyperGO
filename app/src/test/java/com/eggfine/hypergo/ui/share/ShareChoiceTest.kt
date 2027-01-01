package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.shownPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is ticked on the page for sharing, and which pages the receiver is asked to take over as a whole. */
class ShareChoiceTest {
    private val config = ConfigSnapshot(
        StatusBarConfig(dualRowEnabled = true, clockShowSeconds = true, notifGlyphs = true),
        SystemModulesConfig(
            gestureNav = GestureNavConfig(mBackEnabled = true, mBackWidth = 90),
            flyme = FlymeConfig(corners = true, cornerSize = 60, index = true, hover = true, drop = 50, ringOthers = true),
            oneHanded = OneHandedConfig(background = OneHandedConfig.BACKGROUND_COLOR, backgroundColor = 0x123456),
            connectAudio = SystemModulesConfig().connectAudio.copy(voipUnlockBtAndDistAudio = true)
        )
    )

    private fun draft(page: HyperGoSubPage?, config: ConfigSnapshot = this.config) = Sharing.draft(config, page, emptyList())

    /** Nothing but [entry], which is when a missing tick elsewhere cannot tell that the page is not meant as a whole. */
    private fun only(entry: SettingEntry) = entry.copyInto(ConfigSnapshot(), config)

    /** A tap on the mark of a group, which takes all of it or nothing. */
    private fun ShareDraft.tapGroup(page: HyperGoSubPage): ShareDraft {
        val group = entries.filter { it.shownPage == page }
        val takes = group.none { it in selected }
        return Sharing.choose(this, page, if (takes) selected + group else selected - group.toSet(), takes)
    }

    private fun ShareDraft.clear() = entries.filter { it in selected }.map { it.shownPage }.distinct().fold(this) { draft, page -> draft.tapGroup(page) }

    private val ShareDraft.pages get() = Sharing.create(this).pages

    @Test fun `ticking a single row never makes a whole page`() {
        for (page in HyperGoSubPage.entries.filter(Sharing::canShare) + null) {
            val empty = draft(page).clear()
            for (entry in empty.entries) {
                val one = Sharing.choose(empty, entry.shownPage, setOf(entry), false)
                assertEquals("$page ${entry.page} ${entry.titleRes}", emptySet<String>(), one.pages)

                for (alone in draft(page, only(entry)).entries) {
                    val off = Sharing.choose(draft(page, only(entry)), alone.shownPage, emptySet(), false)
                    val on = Sharing.choose(off, alone.shownPage, setOf(alone), false)
                    assertEquals("$page only ${entry.page} ${entry.titleRes}", emptySet<String>(), on.pages)
                }
            }
        }
    }

    @Test fun `one setting of Flyme leaves the other features of the receiver on`() {
        val size = draft(HyperGoSubPage.FLYME).entries.single { it.titleRes == R.string.fly_corner_size }
        val mine = ConfigSnapshot(system = SystemModulesConfig(flyme = FlymeConfig(corners = true, hover = true, light = true)))
        for (sender in listOf(config, only(size))) {
            val empty = draft(HyperGoSubPage.FLYME, sender).clear()
            val shared = Sharing.create(Sharing.choose(empty, size.shownPage, setOf(size), false))
            assertEquals(mine.system.flyme.copy(cornerSize = 60), Sharing.preview(shared, mine).result.system.flyme)
        }
    }

    @Test fun `a group that is ticked as a whole is a whole page again`() {
        assertEquals(setOf(HyperGoSubPage.FLYME.name), draft(HyperGoSubPage.FLYME).pages)
        for (page in listOf(HyperGoSubPage.FLYME, null)) {
            assertEquals(setOf(HyperGoSubPage.FLYME_CORNER.name), draft(page).clear().tapGroup(HyperGoSubPage.FLYME_CORNER).pages)
        }
        val dualRow = draft(HyperGoSubPage.DUAL_ROW)
        assertTrue(HyperGoSubPage.CLOCK.name in dualRow.pages)
        assertEquals(dualRow.pages, dualRow.tapGroup(HyperGoSubPage.CLOCK).tapGroup(HyperGoSubPage.CLOCK).pages)
    }

    @Test fun `a page that only lends a few rows is never whole`() {
        val lent = mapOf(
            HyperGoSubPage.FLYME_HOVER to HyperGoSubPage.SMALL_SCREEN,
            HyperGoSubPage.GESTURE_BAR to HyperGoSubPage.FLYME_MBACK,
            HyperGoSubPage.CALLS_MESSAGES to HyperGoSubPage.BLUETOOTH_AUDIO
        )
        for ((page, lender) in lent) {
            val draft = draft(page)
            assertTrue("$page", draft.entries.any { it.shownPage == lender })
            val again = draft.tapGroup(lender).tapGroup(lender)
            assertEquals(draft.selected, again.selected)
            assertEquals("$page", draft.pages, again.pages)
        }
    }
}
