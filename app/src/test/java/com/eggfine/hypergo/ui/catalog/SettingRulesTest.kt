package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.BatteryTempSource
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
    private val configs = listOf(hover, flymePanel, layout, glyphs, fused) + listOf(
        bar { copy(dualRowEnabled = true, batteryDetailEnabled = true, batteryDetailShowTemp = true, batteryDetailShowPower = true) },
        bar { copy(stackedSignalEnabled = true) },
        system { copy(flyme = flyme.copy(windowLook = true, windowScale = 60)) },
        bar { copy(clockEnabled = true, clockSegmentsEnabled = true) },
        bar { copy(clockEnabled = true, clockSegmentsEnabled = true, clockGeekMode = true) },
        system { copy(framework = framework.copy(useNativePackageInstaller = true, disableFlagSecure = true)) },
        system { copy(updater = updater.copy(blockSotaUpdates = true)) },
        system { copy(gestureNav = gestureNav.copy(mBackEnabled = true)) }
    )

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
        for (config in configs + everything) for (rule in SettingRules.all.filter { it.effect == RuleEffect.PAUSED }) {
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
    fun `two rows take the icons on the left with all that belongs to them`() {
        val both = bar { copy(dualRowEnabled = true, leftContainerEnabled = true, iconCustomOrderEnabled = true, wifiSwapMobile = true) }
        assertEquals(R.string.dual_row_status_bar, owner(HyperGoSubPage.ICON_ARRANGEMENT, R.string.enable_left_side_status_icon_area, both))
        assertEquals(R.string.dual_row_status_bar, owner(HyperGoSubPage.ICON_ARRANGEMENT, R.string.only_when_unlocked, both))
        assertEquals(R.string.dual_row_status_bar, owner(HyperGoSubPage.WIFI, R.string.swap_mobile_network_and_wifi_positions, both))
        assertNull("the order still counts for the others", owner(HyperGoSubPage.ICON_ARRANGEMENT, R.string.enable_custom_icon_order, both))
        assertEquals(1, SettingCatalog.activeCounts(both)[HyperGoSubPage.ICON_ARRANGEMENT])
    }

    @Test
    fun `only values that are shown twice are called repeated`() {
        val rule = SettingRules.all.single { it.page == HyperGoSubPage.BATTERY_INFO }
        fun rows(change: StatusBarConfig.() -> StatusBarConfig) = rule.rows(bar { copy(dualRowEnabled = true, batteryDetailEnabled = true).change() })
        val off: StatusBarConfig.() -> StatusBarConfig = { copy(batteryDetailShowTemp = false, batteryDetailShowPower = false, batteryDetailShowCurrent = true) }
        assertNull("the two rows have no current at first", rows(off))
        assertEquals(listOf(R.string.power_w), rows { off().copy(batteryDetailShowPower = true) })
        assertEquals(listOf(R.string.temperature_c), rows { off().copy(batteryDetailShowTemp = true) })
        assertNull("another temperature", rows { off().copy(batteryDetailShowTemp = true, batteryDetailTempSource = BatteryTempSource.CPU_MAX.code) })
        assertNull(rule.rows(bar { copy(batteryDetailEnabled = true, batteryDetailShowTemp = true) }))
    }

    @Test
    fun `what another setting includes still counts, but has no switch elsewhere`() {
        val both = system { copy(framework = framework.copy(disableFlagSecure = true), gestureNav = gestureNav.copy(disableTaskSnapshotMask = true)) }
        val mask = entry(HyperGoSubPage.RECENTS, R.string.remove_privacy_mask_on_recents_cards)
        assertNull(SettingRules.pausing(mask, both))
        assertEquals(RuleEffect.INCLUDED, SettingRules.labelOf(mask, both))
        assertTrue(mask.isActiveOn(HyperGoSubPage.RECENTS, both))
    }

    @Test
    fun `the preset with seconds shows them`() {
        val segments = bar { copy(clockEnabled = true, clockSegmentsEnabled = true) }
        val after = HyperGoPreset.GEEK_STATUSBAR.applyTo(segments).statusBar
        assertTrue(after.clockShowSeconds)
        assertFalse(after.hasClockStyle)
        assertEquals("the segments stay for later", segments.statusBar.clockSegments, after.clockSegments)
    }

    @Test
    fun `mBack pauses how the gesture bar looks and moves, with all that belongs to it`() {
        fun nav(mBack: Boolean) = system {
            copy(
                gestureNav = gestureNav.copy(
                    mBackEnabled = mBack, customGestureBarSize = true, gestureBarWidthScale = 1.5f, customGestureBarColorEnabled = true,
                    gestureBarLift = true, gestureBarBounce = true, customNavBarHeightDp = 20, hideFreeformGestureBar = true
                )
            )
        }
        val page = HyperGoSubPage.GESTURE_BAR
        fun active(config: ConfigSnapshot) = SettingCatalog.entries.filter { it.page == page && it.isActiveOn(page, config) }.map { it.titleRes }
        assertEquals(7, active(nav(mBack = false)).size)
        assertEquals(
            setOf(R.string.custom_navigation_bar_height, R.string.hide_floating_window_gesture_bar), active(nav(mBack = true)).toSet()
        )
        assertEquals(R.string.mback_title, owner(page, R.string.gesture_bar_width, nav(mBack = true)))
        assertEquals(listOf(R.string.mback_title), SettingRules.noticesOn(page, nav(mBack = true)).map { it.first.ownerTitle })
    }

    /** By the title of the switch: how many rows it affects in each way. */
    private fun caused(page: HyperGoSubPage, config: ConfigSnapshot) = SettingRules.causedOn(page, config).mapValues { (_, rules) ->
        rules.entries.groupBy({ it.key.effect }, { it.value.map { entry -> entry.titleRes } }).mapValues { it.value.flatten() }
    }

    @Test
    fun `the segments name the rows of their own page, used or not`() {
        val page = HyperGoSubPage.CLOCK
        val segments = bar { copy(clockEnabled = true, clockSegmentsEnabled = true) }
        val paused = listOf(R.string.fixed_width_prevent_jitter, R.string.font_size)
        val partial = listOf(R.string.show_seconds, R.string.leading_zero_hours, R.string.show_am_pm)
        assertEquals(mapOf(R.string.clock_segments to mapOf(RuleEffect.PARTIAL to partial, RuleEffect.PAUSED to paused)), caused(page, segments))

        val said = SettingRules.affectedOn(page, segments)
        assertEquals((paused + partial).toSet(), said.keys.map { it.titleRes }.toSet())
        assertEquals("only these look like it", paused.toSet(), said.filter { it.value.effect.isIdle }.keys.map { it.titleRes }.toSet())

        val geek = segments.copy(statusBar = segments.statusBar.copy(clockGeekMode = true))
        assertEquals(listOf(R.string.advanced_mode), caused(page, geek).getValue(R.string.clock_segments)[RuleEffect.PARTIAL])
        assertTrue(SettingRules.causedOn(page, untouched).isEmpty())
    }

    @Test
    fun `a switch names what it pauses on other pages once it is in use there`() {
        val page = HyperGoSubPage.FUSED_ICON
        assertTrue("nobody would miss anything", caused(page, fused).isEmpty())
        val used = fused.copy(statusBar = fused.statusBar.copy(batteryIconScale = 1.2f, stackedSignalEnabled = true, batteryPaddingStartDp = 3))
        assertEquals(
            "what belongs to the other signal icon is not counted again",
            mapOf(R.string.fused_icon to mapOf(RuleEffect.PAUSED to listOf(R.string.battery_icon_size, R.string.enable_stacked_signal_icon))),
            caused(page, used)
        )
        assertTrue("only the page of the switch says so", caused(HyperGoSubPage.DUAL_ROW, used).isEmpty())
    }

    @Test
    fun `mBack names the rows below it, and on the page of Flyme those in use`() {
        val config = system { copy(gestureNav = gestureNav.copy(mBackEnabled = true, gestureBarBounce = true)) }
        val here = caused(HyperGoSubPage.GESTURE_BAR, config).getValue(R.string.mback_title).getValue(RuleEffect.PAUSED)
        assertEquals(5, here.size)
        assertEquals(listOf(R.string.gesture_bar_bounce), caused(HyperGoSubPage.FLYME_MBACK, config).getValue(R.string.mback_title)[RuleEffect.PAUSED])
        val hidden = config.copy(system = config.system.copy(gestureNav = config.system.gestureNav.copy(hideGestureBar = true)))
        assertEquals(
            "the others are not there", listOf(R.string.hide_bottom_gesture_bar),
            caused(HyperGoSubPage.GESTURE_BAR, hidden).getValue(R.string.mback_title)[RuleEffect.PAUSED]
        )
    }

    @Test
    fun `nothing comes up above a switch that can be turned on the same page`() {
        val above = mutableSetOf<HyperGoSubPage>()
        for (config in configs) for (page in HyperGoSubPage.entries) for ((rule, rows) in SettingRules.noticesOn(page, config)) {
            if (!rule.isAboutPage(rows)) continue
            above += page
            assertFalse("${rule.ownerPage} on $page", rule.ownerIsOnPage)
        }
        assertEquals(
            "these are taken as a whole, from elsewhere",
            setOf(HyperGoSubPage.BATTERY, HyperGoSubPage.WIFI, HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.PACKAGE_INSTALLER), above
        )
    }

    @Test
    fun `what is above a page tells a whole page from some of its rows`() {
        fun above(page: HyperGoSubPage, config: ConfigSnapshot) =
            SettingRules.noticesOn(page, config).filter { it.first.isAboutPage(it.second) }.map { it.first.noticeText(it.second) }
        assertEquals(listOf(R.string.rule_paused_grey), above(HyperGoSubPage.BATTERY, fused))
        assertEquals(listOf(R.string.rule_paused_page), above(HyperGoSubPage.WIFI, fused))
        val order = bar { copy(dualRowEnabled = true) }
        assertEquals("the rows say it", emptyList<Int>(), above(HyperGoSubPage.ICON_ARRANGEMENT, order))
        val own = SettingRules.noticesOn(HyperGoSubPage.ICON_ARRANGEMENT, order).single { it.first.effect == RuleEffect.PARTIAL }.first
        assertEquals("a rule with words of its own keeps them", R.string.rule_icon_order, own.noticeText(emptyList()))
    }

    @Test
    fun `where a tap swaps the two, the row itself says so`() {
        assertTrue(SettingRules.affectedOn(HyperGoSubPage.SMALL_SCREEN, hover).isEmpty())
        assertTrue(SettingRules.affectedOn(HyperGoSubPage.CC_LAYOUT, flymePanel).isEmpty())
        val both = hover.copy(system = hover.system.copy(oneHanded = hover.system.oneHanded.copy(enabled = true)))
        assertEquals(listOf(R.string.small_screen), caused(HyperGoSubPage.FLYME_HOVER, both).getValue(R.string.fly_hover)[RuleEffect.PAUSED])
    }

    @Test
    fun `the preset with seconds says what it turns off`() {
        fun off(config: ConfigSnapshot) = SettingRules.turnedOff(config, HyperGoPreset.GEEK_STATUSBAR.applyTo(config)).map { it.titleRes }
        assertEquals(listOf(R.string.clock_segments), off(bar { copy(clockEnabled = true, clockSegmentsEnabled = true) }))
        assertEquals(emptyList<Int>(), off(untouched))
        assertEquals("they were not in use", emptyList<Int>(), off(bar { copy(clockSegmentsEnabled = true) }))
        for (preset in HyperGoPreset.entries - HyperGoPreset.GEEK_STATUSBAR) {
            val everything = SettingCatalog.entries.fold(untouched) { config, entry -> entry.switch?.turn?.invoke(config, true) ?: config }
            assertEquals(preset.name, emptyList<SettingEntry>(), SettingRules.turnedOff(everything, preset.applyTo(everything)))
        }
    }

    @Test
    fun `the preset with battery values leaves out those of the two rows`() {
        fun applied(change: StatusBarConfig.() -> StatusBarConfig) = HyperGoPreset.GEEK_STATUSBAR.applyTo(bar(change)).statusBar
        fun StatusBarConfig.values() = listOf(batteryDetailShowTemp, batteryDetailShowCurrent, batteryDetailShowPower)
        val plain = applied { this }
        assertTrue(plain.batteryDetailEnabled)
        assertEquals(listOf(true, true, true), plain.values())

        val rows = applied { copy(dualRowEnabled = true) }
        assertTrue(rows.batteryDetailEnabled)
        assertEquals("the two rows start with temperature and power", listOf(false, true, false), rows.values())
        assertNull(SettingRules.repeatedValues(rows))

        val own = applied { copy(dualRowEnabled = true, batteryDetailEnabled = true, batteryDetailShowPower = false) }
        assertEquals("what was there stays", listOf(true, true, false), own.values())

        val full = bar { copy(dualRowEnabled = true, dualRowLayoutCode = dualRowLayout.withText("t", "{temp} {current} {power}").encode()) }
        val nothingToAdd = HyperGoPreset.GEEK_STATUSBAR.applyTo(full).statusBar
        assertFalse(nothingToAdd.batteryDetailEnabled)
        assertEquals("ready for when it is turned on by hand", listOf(true, true, true), nothingToAdd.values())
    }

    @Test
    fun `the older weight of the network type counts until there is another`() {
        val old = StatusBarConfig(fontEnabled = true, fontWeightMobileType = 500)
        assertEquals(500, old.typeFontWeight)
        assertEquals(700, old.withTypeFontWeight(700).typeFontWeight)
        assertEquals(0, old.withTypeFontWeight(0).typeFontWeight)
        val reset = SettingCatalog.resetPage(HyperGoSubPage.NETWORK_TYPE, ConfigSnapshot(old)).statusBar
        assertEquals("resetting the page counts as well", 0, reset.typeFontWeight)
        assertEquals("it belongs to the other fonts", 0, old.copy(fontEnabled = false).typeFontWeight)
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
