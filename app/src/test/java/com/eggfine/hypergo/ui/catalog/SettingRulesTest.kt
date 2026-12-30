package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingRulesTest {
    private val untouched = ConfigSnapshot()

    private fun bar(change: StatusBarConfig.() -> StatusBarConfig) = ConfigSnapshot(statusBar = StatusBarConfig().change())
    private fun system(change: SystemModulesConfig.() -> SystemModulesConfig) = ConfigSnapshot(system = SystemModulesConfig().change())
    private fun entry(page: HyperGoSubPage, title: Int) = SettingCatalog.entries.first { it.page == page && it.titleRes == title }
    private fun owner(page: HyperGoSubPage, title: Int, config: ConfigSnapshot) = SettingRules.pausing(entry(page, title), config)?.ownerTitle

    private val hover = system { copy(flyme = flyme.copy(hover = true)) }
    private val flymePanel = system { copy(notifCc = notifCc.copy(ccFlyme = true)) }
    private val layout = system { copy(notifCc = notifCc.copy(ccLayoutOn = true)) }
    private val glyphs = bar { copy(notifGlyphs = true, notifPlainIcons = true) }
    private val fused = bar { copy(fusedIconEnabled = true, fusedHidesOriginals = true) }

    /** One for each rule at least, so that a new rule has to come with its own. */
    private val configs = listOf(hover, flymePanel, layout, glyphs, fused)

    @Test
    fun `nothing is paused at first`() {
        assertEquals(emptyList<SettingRule>(), SettingRules.all.filter { it.rows(untouched) != null })
    }

    @Test
    fun `every rule applies at some time and names rows that exist`() {
        for (rule in SettingRules.all) {
            val rows = configs.mapNotNull { rule.rows(it) }
            val name = "${rule.ownerPage} on ${rule.page}"
            assertTrue(name, rows.isNotEmpty())
            for (row in rows.flatten()) assertNotNull(name, SettingCatalog.entries.firstOrNull { it.page == rule.page && it.titleRes == row })
            assertEquals(name, rule.ownerTitle, rule.owner.titleRes)
        }
    }

    @Test
    fun `no two settings pause each other`() {
        val everything = SettingCatalog.entries.fold(untouched) { config, entry -> entry.switch?.turn?.invoke(config, true) ?: config }
        for (config in configs + everything) for (rule in SettingRules.all) {
            var next: SettingRule? = rule.takeIf { it.rows(config) != null }
            val seen = mutableSetOf<SettingEntry>()
            while (next != null) {
                assertTrue("${rule.ownerPage} on ${rule.page}", seen.add(next.owner))
                next = SettingRules.pausing(next.owner, config)
            }
        }
    }

    @Test
    fun `hovering pauses the small screen with all that belongs to it`() {
        val both = hover.copy(system = hover.system.copy(oneHanded = hover.system.oneHanded.copy(enabled = true, keepOnSwitch = true)))
        assertEquals(R.string.fly_hover, owner(HyperGoSubPage.SMALL_SCREEN, R.string.small_screen, both))
        assertEquals(R.string.fly_hover, owner(HyperGoSubPage.SMALL_SCREEN, R.string.small_screen_keep, both))
        assertFalse(entry(HyperGoSubPage.SMALL_SCREEN, R.string.small_screen).isActiveOn(HyperGoSubPage.SMALL_SCREEN, both))
        assertNull("it is behind both", owner(HyperGoSubPage.SMALL_SCREEN, R.string.small_screen_background, both))
        assertTrue("the settings stay", both.system.oneHanded.enabled)
    }

    @Test
    fun `the choice of the Flyme icons does not call its own row paused`() {
        val look = entry(HyperGoSubPage.LAYOUT, R.string.notif_icon_look)
        assertFalse(SettingRules.isShownPaused(look, bar { copy(notifGlyphs = true) }))
        assertTrue(SettingRules.isShownPaused(look, glyphs))
    }

    @Test
    fun `the edit button is only needed while widths can be changed`() {
        fun editable(config: ConfigSnapshot) =
            config.system.notifCc.copy(ccEditTileWidths = true).ccTileWidthsEditable
        assertTrue(editable(ConfigSnapshot()))
        assertFalse(editable(layout))
        assertFalse(editable(flymePanel))
    }

    @Test
    fun `the panel of Flyme comes before a layout, and is what the tiles name`() {
        val both = flymePanel.copy(system = flymePanel.system.copy(notifCc = flymePanel.system.notifCc.copy(ccLayoutOn = true)))
        assertEquals(R.string.fly_cc_on, owner(HyperGoSubPage.CC_LAYOUT, R.string.cc_layout_on, both))
        assertEquals(R.string.fly_cc_on, owner(HyperGoSubPage.NOTIF_CONTROL_CENTER, R.string.tiles_per_row, both))
        assertEquals(R.string.cc_layout_on, owner(HyperGoSubPage.NOTIF_CONTROL_CENTER, R.string.tiles_per_row, layout))
    }

    @Test
    fun `the fused icon only takes what is in it`() {
        assertEquals(R.string.fused_icon, owner(HyperGoSubPage.BATTERY, R.string.status_bar_battery_style, fused))
        assertNull("it keeps the padding of the battery", owner(HyperGoSubPage.BATTERY, R.string.left_padding, fused))
        assertEquals(R.string.fused_icon, owner(HyperGoSubPage.STACKED_SIGNAL, R.string.enable_stacked_signal_icon, fused))
        val besides = fused.copy(statusBar = fused.statusBar.copy(fusedHidesOriginals = false))
        assertNull(owner(HyperGoSubPage.STACKED_SIGNAL, R.string.enable_stacked_signal_icon, besides))
        assertNull(owner(HyperGoSubPage.WIFI, R.string.custom_wifi_icon, besides))
        assertEquals(R.string.fused_icon, owner(HyperGoSubPage.BATTERY, R.string.status_bar_battery_style, besides))
    }

    @Test
    fun `an import says what it pauses, once`() {
        val small = system { copy(oneHanded = oneHanded.copy(enabled = true)) }
        val both = small.copy(system = small.system.copy(flyme = small.system.flyme.copy(hover = true)))
        val paused = SettingRules.newlyPaused(small, both)
        assertEquals(listOf(R.string.fly_hover), paused.keys.map { it.ownerTitle })
        assertEquals(listOf(R.string.small_screen), paused.values.single().map { it.titleRes })
        assertTrue("it was like that before", SettingRules.newlyPaused(both, both).isEmpty())
        assertTrue("nobody uses it", SettingRules.newlyPaused(untouched, hover).isEmpty())
    }

    @Test
    fun `a preset that brings something paused says so`() {
        val after = HyperGoPreset.IPHONE_ISLAND.applyTo(fused)
        val paused = SettingRules.newlyPaused(fused, after).keys.map { it.page }
        assertEquals(setOf(HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.WIFI), paused.toSet())
        assertTrue(SettingRules.newlyPaused(untouched, HyperGoPreset.IPHONE_ISLAND.applyTo(untouched)).isEmpty())
    }
}
