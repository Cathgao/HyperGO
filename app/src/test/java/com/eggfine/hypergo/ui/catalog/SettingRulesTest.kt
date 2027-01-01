package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.FusedMiddle
import com.eggfine.hypergo.hook.core.FusedSlot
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

    private val iconsOff = bar { copy(hiddenStatusBarSlots = setOf("wifi", "mobile", "network_speed", "alarm_clock")) }

    /** One for each rule at least, so that a new rule has to come with its own. */
    private val configs = listOf(hover, flymePanel, layout, glyphs, fused) + listOf(
        bar { copy(dualRowEnabled = true, batteryDetailEnabled = true, batteryDetailShowTemp = true, batteryDetailShowPower = true) },
        bar { copy(stackedSignalEnabled = true) },
        system { copy(flyme = flyme.copy(windowLook = true, windowScale = 60)) },
        bar { copy(clockEnabled = true, clockSegmentsEnabled = true) },
        bar { copy(clockEnabled = true, clockSegmentsEnabled = true, clockGeekMode = true) },
        system { copy(framework = framework.copy(useNativePackageInstaller = true, disableFlagSecure = true)) },
        system { copy(updater = updater.copy(blockSotaUpdates = true)) },
        system { copy(gestureNav = gestureNav.copy(mBackEnabled = true)) },
        system { copy(island4 = island4.copy(enhanceIslandGestures = true), shareSearchNfc = shareSearchNfc.copy(shareUseAospStyle = true)) },
        bar { copy(mobileHideType = true) },
        system { copy(gestureNav = gestureNav.copy(enableZeroDexNativeHomePatch = false)) },
        bar { copy(batteryStyleStatusBar = BatteryVisualStyle.ICON_ONLY.code) },
        bar { copy(batteryStyleControlCenter = BatteryVisualStyle.ICON_ONLY.code) },
        bar { copy(clockEnabled = true, clockGeekMode = true, centerShadeClock = true, centerShadeDatePattern = "M/d") },
        iconsOff,
        iconsOff.copy(statusBar = iconsOff.statusBar.copy(hiddenControlCenterSlots = iconsOff.statusBar.hiddenStatusBarSlots))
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
    fun `what belongs to a choice was set by itself, and is counted with it`() {
        fun paused(change: StatusBarConfig.() -> StatusBarConfig) = caused(
            HyperGoSubPage.FUSED_ICON, fused.copy(statusBar = fused.statusBar.change())
        ).getValue(R.string.fused_icon).getValue(RuleEffect.PAUSED)
        assertEquals(
            listOf(R.string.status_bar_battery_style, R.string.inside_percentage_font_size),
            paused { copy(batteryStyleStatusBar = BatteryVisualStyle.PERCENT_INSIDE.code, batteryInsideSizeSp = 9f) }
        )
        assertEquals(
            listOf(R.string.wifi_standard_badge_5_6_7, R.string.standard_mapping_table),
            paused { copy(wifiStandardMode = 3, wifiStandardCustomMap = "7=8") }
        )
    }

    @Test
    fun `the fused icon leaves the swap alone while it has only one of the two`() {
        fun swapping(style: FusedIconStyle) = fused.copy(statusBar = fused.statusBar.copy(fusedIconCode = style.encode(), wifiSwapMobile = true))
        val onlyWifi = swapping(FusedIconStyle(top = FusedSlot.NONE, middle = FusedMiddle.WIFI, bottom = FusedSlot.NONE))
        assertEquals(setOf("wifi"), onlyWifi.statusBar.slotsInFusedIcon)
        val swap = R.string.swap_mobile_network_and_wifi_positions
        assertNull("the mobile signal moves", owner(HyperGoSubPage.WIFI, swap, onlyWifi))
        assertEquals(R.string.fused_icon, owner(HyperGoSubPage.WIFI, R.string.icon_scale, onlyWifi))
        assertEquals("there is nothing left to swap", R.string.fused_icon, owner(HyperGoSubPage.WIFI, swap, swapping(FusedIconStyle())))

        val rule = SettingRules.noticesOn(HyperGoSubPage.WIFI, onlyWifi).single().first
        assertEquals(listOf(swap), rule.unaffected(onlyWifi).map { it.titleRes })
        assertEquals("not the whole page", R.string.rule_paused_grey, rule.noticeText(isLeft = true))
    }

    @Test
    fun `a page whose icon is off does not say so about what still works`() {
        val everywhere = iconsOff.copy(statusBar = iconsOff.statusBar.copy(hiddenControlCenterSlots = iconsOff.statusBar.hiddenStatusBarSlots))
        fun above(page: HyperGoSubPage, config: ConfigSnapshot): Pair<Int, List<Int>> {
            val (rule, rows) = SettingRules.noticesOn(page, config).single()
            assertTrue("$page", rule.isAboutPage(rows))
            return rule.unaffected(config).map { it.titleRes }.let { rule.noticeText(it.isNotEmpty()) to it }
        }
        val name = R.string.custom_network_type_text
        assertEquals(R.string.rule_icon_off_grey to listOf(name), above(HyperGoSubPage.NETWORK_TYPE, everywhere))
        assertEquals("no row is pale then", R.string.rule_icon_off_status_bar_except to listOf(name), above(HyperGoSubPage.NETWORK_TYPE, iconsOff))
        val named = iconsOff.copy(statusBar = iconsOff.statusBar.copy(mobileCustomTypeEnabled = true))
        assertEquals("the switch stands for what belongs to it", listOf(name), above(HyperGoSubPage.NETWORK_TYPE, named).second)
        assertEquals(R.string.rule_icon_off to emptyList<Int>(), above(HyperGoSubPage.NET_SPEED, everywhere))
        assertEquals(R.string.rule_icon_off_status_bar to emptyList<Int>(), above(HyperGoSubPage.STACKED_SIGNAL, iconsOff))
        val twoRows = everywhere.copy(statusBar = everywhere.statusBar.copy(dualRowEnabled = true))
        val wifi = SettingRules.noticesOn(HyperGoSubPage.WIFI, twoRows).first { it.second.isEmpty() }.first
        assertTrue("the two rows place it", wifi.unaffected(twoRows).isEmpty())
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
            setOf(
                HyperGoSubPage.BATTERY, HyperGoSubPage.WIFI, HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.NETWORK_TYPE,
                HyperGoSubPage.PACKAGE_INSTALLER, HyperGoSubPage.MOBILE, HyperGoSubPage.NET_SPEED
            ), above
        )
    }

    @Test
    fun `what is above a page tells a whole page from some of its rows`() {
        fun above(page: HyperGoSubPage, config: ConfigSnapshot) =
            SettingRules.noticesOn(page, config).filter { it.first.isAboutPage(it.second) }.map { it.first.noticeText(it.first.unaffected(config).isNotEmpty()) }
        assertEquals(listOf(R.string.rule_paused_grey), above(HyperGoSubPage.BATTERY, fused))
        assertEquals(listOf(R.string.rule_paused_page), above(HyperGoSubPage.WIFI, fused))
        val order = bar { copy(dualRowEnabled = true) }
        assertEquals("the rows say it", emptyList<Int>(), above(HyperGoSubPage.ICON_ARRANGEMENT, order))
        val own = SettingRules.noticesOn(HyperGoSubPage.ICON_ARRANGEMENT, order).single { it.first.effect == RuleEffect.PARTIAL }.first
        assertEquals("a rule with words of its own keeps them", R.string.rule_icon_order, own.noticeText(isLeft = false))
    }

    @Test
    fun `a row that still works in some places says so, however many there are`() {
        val iconOnly = bar { copy(batteryStyleStatusBar = BatteryVisualStyle.ICON_ONLY.code) }
        val (partial, rows) = SettingRules.noticesOn(HyperGoSubPage.BATTERY, iconOnly).single()
        assertEquals(RuleEffect.PARTIAL, partial.effect)
        assertTrue("${rows.size}", partial.isSaidOnce(rows) && partial.isSaidInRows(rows))
        val (hidden, paused) = SettingRules.noticesOn(HyperGoSubPage.NETWORK_TYPE, bar { copy(mobileHideType = true) }).single()
        assertTrue("${paused.size}", hidden.effect.isIdle && hidden.isSaidOnce(paused))
        assertFalse("these are pale", hidden.isSaidInRows(paused))
    }

    @Test
    fun `a switch is above the rows it puts a line into, so it stays where it was tapped`() {
        val order = SettingCatalog.entries.withIndex().associate { (index, entry) -> (entry.page to entry.titleRes) to index }
        val pairs = mutableSetOf<Int>()
        for (config in configs) for (page in HyperGoSubPage.entries) for ((rule, rows) in SettingRules.noticesOn(page, config)) {
            if (rule.ownerPage != page || rule.owner.switch == null || !rule.isSaidInRows(rows)) continue
            pairs += rule.ownerTitle
            for (row in rows) order[page to row]?.let { assertTrue("$page ${rule.ownerTitle} $row", order.getValue(page to rule.ownerTitle) < it) }
        }
        assertTrue("$pairs", pairs.containsAll(listOf(R.string.use_clean_aosp_share_sheet, R.string.enable_zero_dex_launcher_native_hook)))
    }

    @Test
    fun `where a tap swaps the two, the row itself says so`() {
        assertTrue(SettingRules.affectedOn(HyperGoSubPage.SMALL_SCREEN, hover).isEmpty())
        assertTrue(SettingRules.affectedOn(HyperGoSubPage.CC_LAYOUT, flymePanel).isEmpty())
        val both = hover.copy(system = hover.system.copy(oneHanded = hover.system.oneHanded.copy(enabled = true)))
        assertEquals(listOf(R.string.small_screen), caused(HyperGoSubPage.FLYME_HOVER, both).getValue(R.string.fly_hover)[RuleEffect.PAUSED])
        assertEquals(listOf(R.string.notif_icon_look), caused(HyperGoSubPage.FLYME_SHADE, glyphs).getValue(R.string.fly_glyphs)[RuleEffect.PAUSED])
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
    fun `an icon that is hidden everywhere pauses its page, and one that Control Center still shows does not`() {
        val rows = listOf(
            HyperGoSubPage.WIFI to R.string.custom_wifi_icon, HyperGoSubPage.MOBILE to R.string.hide_sim_1,
            HyperGoSubPage.STACKED_SIGNAL to R.string.enable_stacked_signal_icon, HyperGoSubPage.NETWORK_TYPE to R.string.type_font_size,
            HyperGoSubPage.NET_SPEED to R.string.custom_network_speed, HyperGoSubPage.ICON_VISIBILITY to R.string.show_alarm_only_before_it_rings
        )
        val slots = iconsOff.statusBar.hiddenStatusBarSlots
        val everywhere = bar { copy(hiddenStatusBarSlots = slots, hiddenControlCenterSlots = slots) }
        val controlCenter = bar { copy(hiddenControlCenterSlots = slots) }
        for ((page, title) in rows) {
            val rule = SettingRules.pausing(entry(page, title), everywhere)
            assertEquals("$page", HyperGoSubPage.ICON_VISIBILITY, rule?.ownerPage)
            assertEquals("$page", listOf(RuleEffect.PAUSED), SettingRules.noticesOn(page, everywhere).map { it.first.effect })
            assertNull("$page", owner(page, title, iconsOff))
            assertEquals("$page", listOf(RuleEffect.PARTIAL), SettingRules.noticesOn(page, iconsOff).map { it.first.effect })
            assertTrue("$page", SettingRules.noticesOn(page, controlCenter).isEmpty())
        }
        assertEquals("the switch that brings it back", R.string.icon_place_status_bar, SettingRules.pausing(entry(HyperGoSubPage.WIFI, R.string.icon_scale), everywhere)?.owner?.groupRes)
        assertNull("the mobile signal moves", owner(HyperGoSubPage.WIFI, R.string.swap_mobile_network_and_wifi_positions, everywhere))
        assertNull("the name may be elsewhere", owner(HyperGoSubPage.NETWORK_TYPE, R.string.custom_network_type_text, everywhere))
    }

    @Test
    fun `a hidden icon pauses nothing where it is shown in another way`() {
        fun off(change: StatusBarConfig.() -> StatusBarConfig) = bar {
            copy(hiddenStatusBarSlots = iconsOff.statusBar.hiddenStatusBarSlots, hiddenControlCenterSlots = iconsOff.statusBar.hiddenStatusBarSlots).change()
        }
        val moved = off { copy(leftContainerEnabled = true, leftContainerSlots = setOf("network_speed")) }
        assertNull("the icons on the left are always there", owner(HyperGoSubPage.NET_SPEED, R.string.custom_network_speed, moved))
        val rows = moved.copy(statusBar = moved.statusBar.copy(dualRowEnabled = true))
        assertEquals(R.string.network_speed, owner(HyperGoSubPage.NET_SPEED, R.string.custom_network_speed, rows))
        val both = off { copy(fusedIconEnabled = true) }
        assertNull("the fused icon has the same cards", owner(HyperGoSubPage.MOBILE, R.string.hide_sim_1, both))
        assertEquals("it has the signal, hidden or not", R.string.fused_icon, owner(HyperGoSubPage.STACKED_SIGNAL, R.string.enable_stacked_signal_icon, both))
    }

    @Test
    fun `without the network type its looks do nothing`() {
        val off = bar { copy(mobileHideType = true, stackedSignalEnabled = true, stackedSignalShowLargeType = true) }
        for (title in listOf(R.string.small_built_in_network_type, R.string.large_standalone_network_type, R.string.large_text_vertical_offset)) {
            assertEquals(R.string.hide_network_type_5g_4g, owner(HyperGoSubPage.STACKED_SIGNAL, title, off))
        }
        assertNull(owner(HyperGoSubPage.STACKED_SIGNAL, R.string.scale, off))
        for (title in listOf(R.string.type_font, R.string.type_font_weight, R.string.type_font_size, R.string.five_ga_size)) {
            assertEquals(R.string.hide_network_type_5g_4g, owner(HyperGoSubPage.NETWORK_TYPE, title, off))
        }
        assertNull("it has to be turned off again", owner(HyperGoSubPage.NETWORK_TYPE, R.string.hide_network_type_5g_4g, off))
    }

    @Test
    fun `what the fused icon shows of the network type is never paused`() {
        val slots = setOf("mobile")
        val withType = FusedIconStyle()
        val onlyType = FusedIconStyle(top = FusedSlot.NONE, middle = FusedMiddle.TYPE, bottom = FusedSlot.NONE)
        val withoutType = FusedIconStyle(middle = FusedMiddle.LEVEL)
        assertTrue(withType.showsType && onlyType.showsType && !withoutType.showsType)
        assertFalse(onlyType.showsSignal)
        for (hidesOriginals in listOf(true, false)) for (hides in listOf<StatusBarConfig.() -> StatusBarConfig>(
            { copy(mobileHideType = true) },
            { copy(hiddenStatusBarSlots = slots) },
            { copy(hiddenStatusBarSlots = slots, hiddenControlCenterSlots = slots) }
        )) {
            fun fused(style: FusedIconStyle) =
                bar { copy(fusedIconEnabled = true, fusedHidesOriginals = hidesOriginals, fusedIconCode = style.encode()).hides() }
            fun says(page: HyperGoSubPage, title: Int, config: ConfigSnapshot) = SettingRules.all.filter { it.affects(entry(page, title), config) }
            for (style in listOf(withType, onlyType)) {
                for (title in listOf(R.string.five_ga_style, R.string.five_ga_size, R.string.five_ga_width)) {
                    assertTrue("$hidesOriginals $style", says(HyperGoSubPage.NETWORK_TYPE, title, fused(style)).isEmpty())
                }
                assertTrue("the type is that of a card", says(HyperGoSubPage.MOBILE, R.string.hide_sim_1, fused(style)).isEmpty())
                assertTrue("its font is another", says(HyperGoSubPage.NETWORK_TYPE, R.string.type_font, fused(style)).isNotEmpty())
            }
            if (!hidesOriginals) assertTrue(says(HyperGoSubPage.NETWORK_TYPE, R.string.five_ga_size, fused(withoutType)).isNotEmpty())
        }
    }

    @Test
    fun `small windows for every app include those for media`() {
        val both = ConfigSnapshot(
            StatusBarConfig(islandUnlockMediaMiniWindow = true),
            SystemModulesConfig().run { copy(island4 = island4.copy(enhanceIslandGestures = true)) }
        )
        val media = entry(HyperGoSubPage.HYPERISLAND, R.string.unlock_floating_windows_media_island)
        assertEquals(RuleEffect.INCLUDED, SettingRules.labelOf(media, both))
        assertNull(SettingRules.labelOf(media, both.copy(system = SystemModulesConfig())))
    }

    @Test
    fun `the native share sheet has no parts of Xiaomi to hide, but still has apps`() {
        val native = system { copy(shareSearchNfc = shareSearchNfc.copy(shareUseAospStyle = true, shareHideMiShare = true, sharePinnedPackages = "a.b")) }
        for (title in listOf(R.string.hide_mi_share, R.string.block_pinned_ask_xiaoai_rear_display)) {
            assertEquals(R.string.use_clean_aosp_share_sheet, owner(HyperGoSubPage.SHARE_SEARCH, title, native))
        }
        assertNull(owner(HyperGoSubPage.SHARE_SEARCH, R.string.packages_pinned_in_share_sheet, native))
        assertNull(owner(HyperGoSubPage.SHARE_SEARCH, R.string.packages_hidden_from_share_sheet, native))
    }

    @Test
    fun `the sizes of the battery say where they are for, and go away with nothing to change`() {
        val outside = R.string.outside_percentage_font_size
        val inside = R.string.inside_percentage_font_size
        fun styles(statusBar: BatteryVisualStyle, controlCenter: BatteryVisualStyle) =
            bar { copy(batteryStyleStatusBar = statusBar.code, batteryStyleControlCenter = controlCenter.code, batteryPercentSizeSp = 9f) }
        fun notes(config: ConfigSnapshot) = SettingRules.noticesOn(HyperGoSubPage.BATTERY, config).associate { it.first.ownerTitle to it.second.toSet() }
        fun isThere(title: Int, config: ConfigSnapshot) = entry(HyperGoSubPage.BATTERY, title).closedGate(config) == null

        val one = styles(BatteryVisualStyle.ICON_ONLY, BatteryVisualStyle.PERCENT_OUTSIDE)
        assertEquals(setOf(R.string.status_bar_battery_style), notes(one).keys)
        assertTrue(outside in notes(one).getValue(R.string.status_bar_battery_style))
        assertTrue(isThere(outside, one))
        assertFalse(isThere(inside, one))

        val two = styles(BatteryVisualStyle.PERCENT_INSIDE, BatteryVisualStyle.TEXT_ONLY)
        assertEquals(setOf(R.string.percent_sign_percent, outside, R.string.percent_sign_vertical_offset), notes(two)[R.string.status_bar_battery_style])
        assertEquals(setOf(R.string.scale_inner_percentage_with_icon, inside), notes(two)[R.string.control_center_battery_style])

        for (style in listOf(BatteryVisualStyle.ICON_ONLY, BatteryVisualStyle.TOP_LINE, BatteryVisualStyle.HIDDEN)) {
            val none = styles(style, style)
            assertTrue("$style", notes(none).isEmpty())
            for (title in listOf(outside, inside, R.string.swap_icon_and_percentage, R.string.percent_sign_percent)) assertFalse("$style", isThere(title, none))
            assertTrue("$style", isThere(R.string.left_padding, none))
            assertEquals("what does nothing is not counted", 2, SettingCatalog.activeCounts(none)[HyperGoSubPage.BATTERY])
        }
        assertTrue("the system decides", notes(styles(BatteryVisualStyle.DEFAULT, BatteryVisualStyle.DEFAULT)).isEmpty())
        val inFused = one.copy(statusBar = one.statusBar.copy(fusedIconEnabled = true))
        assertEquals("its own look comes first", setOf(R.string.fused_icon), notes(inFused).keys)
    }

    @Test
    fun `the scale of windows is said to do nothing before it is changed`() {
        val look = system { copy(flyme = flyme.copy(windowLook = true)) }
        assertEquals(listOf(R.string.fly_scale), SettingRules.noticesOn(HyperGoSubPage.FLYME_WINDOWS, look).single().second)
        assertTrue(SettingRules.noticesOn(HyperGoSubPage.FLYME_WINDOWS, untouched).isEmpty())
    }

    @Test
    fun `hiding the button in Recents needs the other switch`() {
        fun hides(isAllowed: Boolean) =
            system { copy(gestureNav = gestureNav.copy(hideRecentsClearButton = true, enableZeroDexNativeHomePatch = isAllowed)) }
        assertNull(owner(HyperGoSubPage.RECENTS, R.string.hide_clear_all_button_in_recents, hides(true)))
        assertEquals(R.string.enable_zero_dex_launcher_native_hook, owner(HyperGoSubPage.RECENTS, R.string.hide_clear_all_button_in_recents, hides(false)))
        assertNull(owner(HyperGoSubPage.RECENTS, R.string.remove_privacy_mask_on_recents_cards, hides(false)))
    }

    @Test
    fun `only with a date for the centred clock does the other one give way`() {
        fun notes(date: String, isCentered: Boolean = true) = SettingRules.noticesOn(
            HyperGoSubPage.CLOCK, bar { copy(clockEnabled = true, clockGeekMode = true, centerShadeClock = isCentered, centerShadeDatePattern = date) }
        ).filter { it.first.ownerTitle == R.string.shade_date_format }
        assertEquals(listOf(R.string.date_format), notes("M/d").single().second)
        assertTrue("the other one is used then", notes("").isEmpty())
        assertTrue(notes("M/d", isCentered = false).isEmpty())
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
