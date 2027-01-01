package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.share.Sharing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages inside of Flyme, which share one page of the catalog. */
class FlymePagesTest {
    private val featurePages = HyperGoSubPage.entries.filter { it.flymeDetail && SettingCatalog.shownOn(it).isNotEmpty() }
    private val everything = ConfigSnapshot(
        StatusBarConfig(notifGlyphs = true),
        SystemModulesConfig(
            gestureNav = GestureNavConfig(mBackEnabled = true, mBackWidth = 90),
            flyme = FlymeConfig(
                corners = true, cornerSize = 60, leftApps = "a.b", index = true, indexSide = 2, hover = true, drop = 50, light = true,
                windowLogic = true, windowScale = 60, accent = 0x112233, haptics = false, ringOthers = true
            ),
            notifCc = SystemModulesConfig().notifCc.copy(shadeWallpaper = true, ccFlyme = true)
        )
    )

    @Test fun `every setting of Flyme is reset on exactly one page`() {
        for (entry in SettingCatalog.shareEntries.filter { it.page == HyperGoSubPage.FLYME }) {
            assertEquals("$entry ${entry.titleRes}", 1, featurePages.count { entry in SettingCatalog.shownOn(it) })
        }
        val all = featurePages.fold(everything) { config, page -> SettingCatalog.resetPage(page, config) }
        assertEquals(ConfigSnapshot(), all)
        assertEquals(ConfigSnapshot(), SettingCatalog.resetPage(HyperGoSubPage.FLYME, everything))
    }

    @Test fun `resetting one page leaves the others alone and can be undone`() {
        val after = SettingCatalog.resetPage(HyperGoSubPage.FLYME_CORNER, everything)
        assertEquals(everything.system.flyme.copy(corners = false, cornerSize = 44, leftApps = ""), after.system.flyme)
        assertEquals(everything.system.copy(flyme = after.system.flyme), after.system)
        assertEquals(everything.statusBar, after.statusBar)
        // Something else has been changed until the undo.
        val later = after.copy(system = after.system.copy(flyme = after.system.flyme.copy(dim = 30)))
        assertEquals(
            everything.copy(system = everything.system.copy(flyme = everything.system.flyme.copy(dim = 30))),
            undoConfig(everything, after, later, keepsEdits = true)
        )
    }

    @Test fun `the background that the page for pulling down shows is reset with it`() {
        val config = ConfigSnapshot(system = SystemModulesConfig(
            flyme = FlymeConfig(hover = true),
            oneHanded = OneHandedConfig(scale = 60, background = OneHandedConfig.BACKGROUND_COLOR, backgroundColor = 0x123456)
        ))
        assertEquals(SystemModulesConfig(oneHanded = OneHandedConfig(scale = 60)), SettingCatalog.resetPage(HyperGoSubPage.FLYME_HOVER, config).system)
    }

    @Test fun `a page is shared without the rest of Flyme`() {
        assertTrue(featurePages.all(Sharing::canShare))
        assertFalse(Sharing.canShare(HyperGoSubPage.FLYME_ICONS))
        val draft = Sharing.draft(everything, HyperGoSubPage.FLYME_STYLE, emptyList())
        assertEquals(setOf(R.string.fly_accent, R.string.mback_haptics), draft.entries.mapTo(HashSet()) { it.titleRes })
        val shared = Sharing.create(draft)
        assertEquals(setOf(HyperGoSubPage.FLYME_STYLE.name), shared.pages)

        // The whole page is taken over, with what is at its default there, and nothing of the other pages.
        val mine = ConfigSnapshot(system = SystemModulesConfig(flyme = FlymeConfig(corners = true, cornerSize = 50, iconSize = 50)))
        assertEquals(
            FlymeConfig(corners = true, cornerSize = 50, accent = 0x112233, haptics = false),
            Sharing.preview(shared, mine).result.system.flyme
        )
    }

    @Test fun `changed settings are listed by the page that shows them`() {
        val pages = SettingCatalog.modified(everything).map { it.shownPage }.distinct()
        assertEquals(featurePages.toSet(), pages.toSet())
        assertFalse(HyperGoSubPage.FLYME in pages)
    }
}
