package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.flymeDestination

/** What becomes of a setting while the other one of a rule is on, from what matters most in a row. */
enum class RuleEffect(@StringRes val labelRes: Int, @StringRes val rowText: Int, @StringRes val countText: Int) {
    /** It does nothing. */
    PAUSED(R.string.rule_paused, R.string.rule_paused_row, R.string.rule_paused_count),

    /** The other one does the same and more. */
    INCLUDED(R.string.rule_included, R.string.rule_included_row, R.string.rule_included_count),

    /** It only works in some places, which the rule can say itself. */
    PARTIAL(R.string.rule_partial, R.string.rule_partial_row, R.string.rule_partial_count),

    /** Both show the same. */
    REPEATED(R.string.rule_repeated, R.string.rule_repeated_row, R.string.rule_repeated);

    /** Whether the row of the setting makes no difference. */
    val isIdle: Boolean get() = this == PAUSED || this == INCLUDED
}

/**
 * One setting that takes the place of others, or makes them needless, for as long as it is on. Which of the two gives way
 * is fixed here, as it follows from what the hooks do; nothing is ever changed in the settings of the user.
 */
class SettingRule internal constructor(
    /** The page of what is affected. */
    val page: HyperGoSubPage,
    /** Where the other setting is found, by the page and title it has in the catalog. */
    val ownerPage: HyperGoSubPage,
    @StringRes val ownerTitle: Int,
    /** `false` where the page itself already shows it in the row. */
    val hasNotice: Boolean = true,
    val effect: RuleEffect = RuleEffect.PAUSED,
    /** What an affected row says, with the name of the other setting. */
    @StringRes val rowText: Int = effect.rowText,
    /** The same for a number of rows, as the other setting says it. */
    @StringRes val countText: Int = effect.countText,
    /** In place of [rowText] above a page of which some rows still work. It can name them. */
    @StringRes private val partText: Int? = null,
    /** Rows within the affected ones that still work. */
    private val except: ConfigSnapshot.() -> List<Int> = { emptyList() },
    /** The row of the affected setting offers the other one as well, so it is only paused once it has a value of its own. */
    val isSameRow: Boolean = false,
    /** Where the affected rows are shown, for the pages within that of Flyme. */
    val noticePage: HyperGoSubPage = page,
    /** Whether the other setting can be turned right there, so that nothing may come and go above it. */
    val ownerIsOnPage: Boolean = ownerPage == page,
    /** The other way round: it is while the owner is off that the rule applies. [rowText] has to say so. */
    private val isOwnerOff: Boolean = false,
    private val affected: ConfigSnapshot.() -> List<Int>?
) {
    /** The titles of the affected rows, empty for the whole page; `null` while the rule does not apply. */
    fun rows(config: ConfigSnapshot): List<Int>? = config.affected()

    fun affects(entry: SettingEntry, config: ConfigSnapshot): Boolean {
        if (entry.page != page || entry.titleRes in config.except()) return false
        val rows = rows(config) ?: return false
        return rows.isEmpty() || entry.titleRes in rows || entry.isWithin(rows)
    }

    val owner: SettingEntry get() = SettingCatalog.entries.first { it.page == ownerPage && it.titleRes == ownerTitle }

    /** Whether it is about all of the page or about more [rows] than should each repeat it. */
    fun isSaidOnce(rows: List<Int>): Boolean = rows.isEmpty() || rows.size > MAX_ROW_NOTES

    /** Whether that is said above the page. The other setting says it itself where it is on the same page. */
    fun isAboutPage(rows: List<Int>): Boolean = !ownerIsOnPage && isSaidOnce(rows)

    /**
     * Whether a row of [rows] has a line for it. Rows that are pale say enough where there are many, but one that still works
     * in some places looks like any other.
     */
    fun isSaidInRows(rows: List<Int>): Boolean = rows.isNotEmpty() && !isAboutPage(rows) && !(effect.isIdle && isSaidOnce(rows))

    /** What else can be used on [page]. */
    internal fun unaffected(config: ConfigSnapshot): List<SettingEntry> = SettingCatalog.entries.filter {
        it.page == page && it.closedGate(config) == null && !affects(it, config) && SettingRules.pausing(it, config) == null
    }.outermost()

    /** What it says above the page, in its own words if it has some. Only if nothing [isLeft] may it speak of the whole page. */
    @StringRes
    internal fun noticeText(isLeft: Boolean): Int {
        val own = rowText.takeIf { it != effect.rowText }
        return if (isLeft) partText ?: own ?: R.string.rule_paused_grey else own ?: R.string.rule_paused_page
    }

    fun notice(resources: Resources, config: ConfigSnapshot): String {
        val left = unaffected(config)
        return resources.getString(noticeText(left.isNotEmpty()), resources.getString(ownerTitle), left.map { it.titleRes }.names(resources))
    }

    /** What it says in one of the rows. */
    fun rowNote(resources: Resources): String = resources.getString(rowText, resources.getString(ownerTitle))

    /** What it does to [names], where something else turns the owner on or off. */
    internal fun line(resources: Resources, names: String): String =
        resources.getString(if (isOwnerOff) R.string.rule_will_pause_line_off else R.string.rule_will_pause_line, names, resources.getString(ownerTitle))

    private companion object {
        /** A page with more of them would only repeat itself. */
        const val MAX_ROW_NOTES = 5
    }
}

/**
 * Every pair of settings of which one replaces or repeats the other. Pages, search, pinned rows, the counts on the home page, imports
 * and presets all ask here, so they cannot disagree.
 */
object SettingRules {
    val all: List<SettingRule> = listOf(
        // Both start with a swipe down on the gesture bar. What is behind the screen is the same for both.
        SettingRule(
            HyperGoSubPage.SMALL_SCREEN, HyperGoSubPage.FLYME, R.string.fly_hover, hasNotice = false,
            except = { listOf(R.string.small_screen_background, R.string.small_screen_color) }
        ) { listOf(R.string.small_screen).takeIf { system.flyme.hover } },

        // The look has a size of its own, which its row says before anybody moves the slider.
        SettingRule(HyperGoSubPage.FLYME, HyperGoSubPage.FLYME, R.string.fly_window_look, noticePage = HyperGoSubPage.FLYME_WINDOWS) {
            listOf(R.string.fly_scale).takeIf { system.flyme.windowLook }
        },

        // mBack draws a bar of its own in place of this one, and has its own gestures.
        SettingRule(HyperGoSubPage.GESTURE_BAR, HyperGoSubPage.FLYME, R.string.mback_title, ownerIsOnPage = true) {
            BAR_ROWS.takeIf { system.gestureNav.mBackEnabled }
        },

        // CcGrid takes the layout of Flyme before any other.
        SettingRule(HyperGoSubPage.CC_LAYOUT, HyperGoSubPage.FLYME, R.string.fly_cc_on, hasNotice = false) { wholePage(system.notifCc.ccFlyme) },
        SettingRule(HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.FLYME, R.string.fly_cc_on, hasNotice = false) {
            TILE_ROWS.takeIf { system.notifCc.ccFlyme }
        },
        SettingRule(HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.CC_LAYOUT, R.string.cc_layout_on, hasNotice = false) {
            TILE_ROWS.takeIf { system.notifCc.ccLayoutOn && !system.notifCc.ccFlyme }
        },

        // One row chooses between them, so that it needs no notice.
        SettingRule(HyperGoSubPage.LAYOUT, HyperGoSubPage.FLYME, R.string.fly_glyphs, hasNotice = false, isSameRow = true) {
            listOf(R.string.notif_icon_look).takeIf { statusBar.notifGlyphs }
        },

        // The icon is drawn in place of the battery, in the control centre as well, and only keeps its padding.
        SettingRule(HyperGoSubPage.BATTERY, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            BATTERY_ROWS.takeIf { statusBar.fusedIconEnabled }
        },
        SettingRule(
            HyperGoSubPage.WIFI, HyperGoSubPage.FUSED_ICON, R.string.fused_icon,
            // It still moves the mobile signal, unless that is in there as well.
            except = { listOf(R.string.swap_mobile_network_and_wifi_positions).filter { "mobile" !in statusBar.slotsInFusedIcon } }
        ) { wholePage("wifi" in statusBar.slotsInFusedIcon) },
        SettingRule(HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            wholePage("mobile" in statusBar.slotsInFusedIcon)
        },
        SettingRule(HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            TYPE_ROWS.takeIf { "mobile" in statusBar.slotsInFusedIcon }
        },

        // Both places have the same sizes, but not always a battery that they are for.
        SettingRule(
            HyperGoSubPage.BATTERY, HyperGoSubPage.BATTERY, R.string.status_bar_battery_style,
            effect = RuleEffect.PARTIAL, rowText = R.string.rule_battery_control_center
        ) { statusBar.run { onlyIn(batteryStyleControlCenter, batteryStyleStatusBar) } },
        SettingRule(
            HyperGoSubPage.BATTERY, HyperGoSubPage.BATTERY, R.string.control_center_battery_style,
            effect = RuleEffect.PARTIAL, rowText = R.string.rule_battery_status_bar
        ) { statusBar.run { onlyIn(batteryStyleStatusBar, batteryStyleControlCenter) } },

        // The zones of the two rows say where each icon is.
        SettingRule(HyperGoSubPage.ICON_ARRANGEMENT, HyperGoSubPage.DUAL_ROW, R.string.dual_row_status_bar) {
            listOf(R.string.enable_left_side_status_icon_area).takeIf { statusBar.dualRowEnabled }
        },
        SettingRule(
            HyperGoSubPage.ICON_ARRANGEMENT, HyperGoSubPage.DUAL_ROW, R.string.dual_row_status_bar,
            effect = RuleEffect.PARTIAL, rowText = R.string.rule_icon_order
        ) { listOf(R.string.enable_custom_icon_order).takeIf { statusBar.dualRowEnabled } },
        SettingRule(HyperGoSubPage.WIFI, HyperGoSubPage.DUAL_ROW, R.string.dual_row_status_bar) {
            listOf(R.string.swap_mobile_network_and_wifi_positions).takeIf { statusBar.dualRowEnabled }
        },

        SettingRule(HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.STACKED_SIGNAL, R.string.enable_stacked_signal_icon) {
            listOf(R.string.standalone_network_type_icon).takeIf { statusBar.stackedSignalEnabled && "mobile" !in statusBar.slotsInFusedIcon }
        },

        // The segments are the whole clock of the status bar, but not the one of the shade.
        SettingRule(
            HyperGoSubPage.CLOCK, HyperGoSubPage.CLOCK, R.string.clock_segments,
            effect = RuleEffect.PARTIAL, rowText = R.string.rule_clock_segments, countText = R.string.rule_clock_count
        ) {
            when {
                !statusBar.showsClockSegments -> null
                statusBar.clockGeekMode -> listOf(R.string.advanced_mode)
                else -> listOf(R.string.show_seconds, R.string.leading_zero_hours, R.string.show_am_pm)
            }
        },

        SettingRule(HyperGoSubPage.CLOCK, HyperGoSubPage.CLOCK, R.string.clock_segments) {
            listOf(R.string.fixed_width_prevent_jitter, R.string.font_size).takeIf { statusBar.showsClockSegments }
        },

        // The date of a centred clock comes first. Another clock may still have the other one.
        SettingRule(
            HyperGoSubPage.CLOCK, HyperGoSubPage.CLOCK, R.string.shade_date_format,
            effect = RuleEffect.PARTIAL, rowText = R.string.rule_centered_date
        ) {
            listOf(R.string.date_format).takeIf {
                statusBar.centerShadeClock && statusBar.centerShadeDatePattern.isNotBlank() && statusBar.clockEnabled && statusBar.clockGeekMode
            }
        },

        SettingRule(HyperGoSubPage.BATTERY_INFO, HyperGoSubPage.DUAL_ROW, R.string.dual_row_status_bar, effect = RuleEffect.REPEATED) {
            repeatedValues(statusBar)
        },
        SettingRule(
            HyperGoSubPage.DUAL_ROW, HyperGoSubPage.BATTERY_INFO, R.string.show_live_battery_info_in_status,
            effect = RuleEffect.REPEATED
        ) { listOf(R.string.dual_row_content).takeIf { repeatedValues(statusBar) != null } },

        // The other options work inside the installer of Xiaomi, which is not used then.
        SettingRule(HyperGoSubPage.PACKAGE_INSTALLER, HyperGoSubPage.INSTALL, R.string.use_native_android_installer) {
            wholePage(system.framework.useNativePackageInstaller)
        },
        SettingRule(HyperGoSubPage.ADS, HyperGoSubPage.INSTALL, R.string.use_native_android_installer) {
            listOf(R.string.block_ads_and_recommendations_on_install).takeIf { system.framework.useNativePackageInstaller }
        },

        SettingRule(
            HyperGoSubPage.RECENTS, HyperGoSubPage.LOCK_PRIVACY, R.string.allow_screenshots_and_recording_on_protected,
            effect = RuleEffect.INCLUDED
        ) { listOf(R.string.remove_privacy_mask_on_recents_cards).takeIf { system.framework.disableFlagSecure } },
        // The launcher has no Java code, so nothing else can hide the button.
        SettingRule(
            HyperGoSubPage.RECENTS, HyperGoSubPage.RECENTS, R.string.enable_zero_dex_launcher_native_hook,
            rowText = R.string.rule_needs, isOwnerOff = true
        ) { listOf(R.string.hide_clear_all_button_in_recents).takeIf { !system.gestureNav.enableZeroDexNativeHomePatch } },
        SettingRule(
            HyperGoSubPage.UPDATER, HyperGoSubPage.UPDATER, R.string.block_silent_sota_component_updates,
            effect = RuleEffect.INCLUDED
        ) { listOf(R.string.filter_sota_by_package_name).takeIf { system.updater.blockSotaUpdates } },

        // Both let every app through the two checks for small windows.
        SettingRule(
            HyperGoSubPage.HYPERISLAND, HyperGoSubPage.HYPERISLAND, R.string.enhance_hyperisland_switching_and_gestures,
            effect = RuleEffect.INCLUDED
        ) { listOf(R.string.unlock_floating_windows_media_island).takeIf { system.island4.enhanceIslandGestures } },

        // Mi Share and the fixed places are parts of the share sheet of Xiaomi, which is not even set up then.
        SettingRule(HyperGoSubPage.SHARE_SEARCH, HyperGoSubPage.SHARE_SEARCH, R.string.use_clean_aosp_share_sheet) {
            listOf(R.string.block_pinned_ask_xiaoai_rear_display, R.string.hide_mi_share).takeIf { system.shareSearchNfc.shareUseAospStyle }
        },

        // Where the fused icon has the signal, nothing else shows the type.
        SettingRule(HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.NETWORK_TYPE, R.string.hide_network_type_5g_4g) {
            STACKED_TYPE_ROWS.takeIf { hidesType }
        },
        SettingRule(HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.NETWORK_TYPE, R.string.hide_network_type_5g_4g) {
            typeRows.takeIf { hidesType }
        }
    ) + iconRules(
        HyperGoSubPage.WIFI, "wifi", R.string.wifi_icon,
        // It still moves the mobile signal.
        except = listOf(R.string.swap_mobile_network_and_wifi_positions)
    ) { wholePage("wifi" !in statusBar.slotsInFusedIcon) } + iconRules(HyperGoSubPage.MOBILE, "mobile", R.string.mobile_signal) {
        // The fused icon goes by the same cards, for their levels and for the type.
        wholePage(!(statusBar.fusedIconEnabled && statusBar.fusedIconStyle.showsSignal) && !statusBar.hasTypeInFusedIcon)
    } + iconRules(HyperGoSubPage.STACKED_SIGNAL, "mobile", R.string.mobile_signal) {
        wholePage("mobile" !in statusBar.slotsInFusedIcon)
    } + iconRules(HyperGoSubPage.NETWORK_TYPE, "mobile", R.string.mobile_signal) {
        // The names of the types may be shown elsewhere as well.
        (listOf(R.string.hide_network_type_5g_4g) + typeRows).takeIf { "mobile" !in statusBar.slotsInFusedIcon }
    } + iconRules(HyperGoSubPage.NET_SPEED, "network_speed", R.string.network_speed) { wholePage(true) } +
        iconRules(HyperGoSubPage.ICON_VISIBILITY, "alarm_clock", R.string.alarm) { listOf(R.string.show_alarm_only_before_it_rings) }

    private val ConfigSnapshot.hidesType: Boolean get() = statusBar.mobileHideType && "mobile" !in statusBar.slotsInFusedIcon

    /** It stands there whether or not the icons of the system are hidden, and whatever hides the type in those. */
    private val StatusBarConfig.hasTypeInFusedIcon: Boolean get() = fusedIconEnabled && fusedIconStyle.showsType

    /** What nobody sees without the signal icon or without its type. The fused icon only takes over the "A" of 5GA. */
    private val ConfigSnapshot.typeRows: List<Int>
        get() = TYPE_ROWS + R.string.hide_network_type_on_wifi + listOf(R.string.five_ga_style).filter { !statusBar.hasTypeInFusedIcon }

    /** What is set for the icon [slot] cannot be seen while it is hidden, or only in Control Center if it still shows there. */
    private fun iconRules(
        page: HyperGoSubPage,
        slot: String,
        @StringRes title: Int,
        except: List<Int> = emptyList(),
        affected: ConfigSnapshot.() -> List<Int>?
    ): List<SettingRule> {
        fun ConfigSnapshot.rows(isInControlCenter: Boolean) =
            affected().takeIf { StatusIconRules.isHidden(statusBar, slot) && isInControlCenter == slot !in statusBar.hiddenControlCenterSlots }
        // The page of the icons need not say where they are.
        val offText = if (page == HyperGoSubPage.ICON_VISIBILITY) R.string.rule_needs else R.string.rule_icon_off
        return listOf(
            SettingRule(
                page, HyperGoSubPage.ICON_VISIBILITY, title, rowText = offText, partText = R.string.rule_icon_off_grey,
                except = { except }, isOwnerOff = true
            ) { rows(isInControlCenter = false) },
            SettingRule(
                page, HyperGoSubPage.ICON_VISIBILITY, title, effect = RuleEffect.PARTIAL, rowText = R.string.rule_icon_off_status_bar,
                partText = R.string.rule_icon_off_status_bar_except, except = { except }, isOwnerOff = true
            ) { rows(isInControlCenter = true) }
        )
    }

    /** What the battery [style] has a use for and the [other] one has not. The fused icon has neither. */
    private fun StatusBarConfig.onlyIn(style: Int, other: Int): List<Int>? {
        if (fusedIconEnabled) return null
        return NUMBER_ROWS.filterKeys { it(BatteryVisualStyle.fromCode(style)) && !it(BatteryVisualStyle.fromCode(other)) }.values.flatten().ifEmpty { null }
    }

    /** The battery values that a text of the two rows shows as well. */
    internal fun repeatedValues(statusBar: StatusBarConfig): List<Int>? {
        if (!statusBar.dualRowEnabled || !statusBar.batteryDetailEnabled) return null
        val texts = statusBar.dualRowLayout.texts.values
        fun isThere(token: String) = texts.any { "{$token" in it }
        return listOfNotNull(
            // The text always has the temperature of the battery.
            R.string.temperature_c.takeIf {
                statusBar.batteryDetailShowTemp && statusBar.batteryDetailTempSource == BatteryTempSource.BATTERY.code &&
                    isThere(SegmentTokens.TEMPERATURE)
            },
            R.string.current_ma.takeIf { statusBar.batteryDetailShowCurrent && isThere(SegmentTokens.CURRENT) },
            R.string.power_w.takeIf { statusBar.batteryDetailShowPower && isThere(SegmentTokens.POWER) }
        ).ifEmpty { null }
    }

    /** The rule that keeps [entry] from doing anything at the moment, if any. */
    fun pausing(entry: SettingEntry, config: ConfigSnapshot): SettingRule? =
        all.firstOrNull { it.effect == RuleEffect.PAUSED && it.affects(entry, config) }

    /** What to say about [entry] where it stands alone. A paused setting comes first, and one that repeats another still works. */
    fun labelOf(entry: SettingEntry, config: ConfigSnapshot): RuleEffect? =
        if (isShownPaused(entry, config)) RuleEffect.PAUSED
        else RuleEffect.INCLUDED.takeIf { all.any { it.effect == RuleEffect.INCLUDED && it.affects(entry, config) } }

    /** Whether to call [entry] paused where it stands alone. */
    fun isShownPaused(entry: SettingEntry, config: ConfigSnapshot): Boolean =
        pausing(entry, config)?.let { !it.isSameRow || entry.isModified(config) } == true

    /** What to say on [page], with the rows it is about. */
    fun noticesOn(page: HyperGoSubPage, config: ConfigSnapshot): List<Pair<SettingRule, List<Int>>> =
        all.filter { it.noticePage == page && it.hasNotice }.mapNotNull { rule -> rule.rows(config)?.let { rule to it } }

    /** The settings on [page] that are affected, each with the rule that says most about it. */
    fun affectedOn(page: HyperGoSubPage, config: ConfigSnapshot): Map<SettingEntry, SettingRule> {
        val rules = noticesOn(page, config).map { it.first }
        if (rules.isEmpty()) return emptyMap()
        return SettingCatalog.entries.mapNotNull { entry ->
            rules.filter { it.affects(entry, config) }.minByOrNull { it.effect }?.let { entry to it }
        }.toMap()
    }

    /**
     * What the switches on [page] do to other settings, by the title of the switch. On the same page those are the rows
     * that say so themselves. Elsewhere only what the user has in use counts, as the others make no difference.
     */
    fun causedOn(page: HyperGoSubPage, config: ConfigSnapshot): Map<Int, Map<SettingRule, List<SettingEntry>>> {
        val caused = LinkedHashMap<Int, MutableMap<SettingRule, List<SettingEntry>>>()
        // What is shown twice works in both places.
        for (rule in all) if (rule.effect != RuleEffect.REPEATED) {
            val rows = rule.rows(config) ?: continue
            val isHere = rule.ownerIsOnPage && rule.noticePage == page
            if (!isHere && rule.owner.shownOn != page) continue
            val affected = if (isHere) {
                SettingCatalog.entries.filter { it.page == rule.page && it.titleRes in rows && it.closedGate(config) == null }
            } else {
                SettingCatalog.entries.filter { rule.affects(it, config) && it.isInUse(config) }.outermost()
            }
            if (affected.isNotEmpty()) caused.getOrPut(rule.ownerTitle) { LinkedHashMap() }[rule] = affected
        }
        return caused
    }

    /** The settings of Flyme have pages of their own. */
    private val SettingEntry.shownOn: HyperGoSubPage get() = if (page == HyperGoSubPage.FLYME) flymeDestination(this) else page

    /** What the user has in use in [after] and what will do nothing there, unless it was like that in [before]. */
    fun newlyPaused(before: ConfigSnapshot, after: ConfigSnapshot): Map<SettingRule, List<SettingEntry>> {
        val paused = LinkedHashMap<SettingRule, MutableList<SettingEntry>>()
        for (entry in SettingCatalog.entries) {
            if (!entry.isInUse(after)) continue
            val rule = pausing(entry, after) ?: continue
            if (entry.isInUse(before) && pausing(entry, before) != null) continue
            paused.getOrPut(rule) { mutableListOf() } += entry
        }
        return paused
    }

    /** [newlyPaused] in words, a line for each rule; empty when there is nothing to say. */
    fun newlyPausedText(resources: Resources, before: ConfigSnapshot, after: ConfigSnapshot): String =
        newlyPaused(before, after).map { (rule, entries) ->
            val isPage = rule.rows(after).isNullOrEmpty()
            val names = if (isPage) resources.getString(rule.page.titleRes) else entries.map { it.titleRes }.distinct().names(resources)
            rule.line(resources, names)
        }.joinToString("\n")

    /** Switches in use in [before] that are off in [after], which the user would not expect of something that turns settings on. */
    fun turnedOff(before: ConfigSnapshot, after: ConfigSnapshot): List<SettingEntry> =
        SettingCatalog.entries.filter { entry -> entry.isInUse(before) && entry.switch?.run { isOn(before) && !isOn(after) } == true }

    /** [turnedOff] in words, with the page of each switch; empty when there is nothing to say. */
    fun turnedOffText(resources: Resources, before: ConfigSnapshot, after: ConfigSnapshot): String =
        turnedOff(before, after).groupBy { it.page }.map { (page, entries) ->
            resources.getString(R.string.setting_group_value, resources.getString(page.titleRes), entries.map { it.titleRes }.names(resources))
        }.joinToString("\n")

    private fun wholePage(applies: Boolean): List<Int>? = if (applies) emptyList() else null

    private val TILE_ROWS = listOf(R.string.cc_edit_tile_widths, R.string.tiles_per_row)
    private val BAR_ROWS = listOf(
        R.string.hide_bottom_gesture_bar, R.string.gesture_bar_lift, R.string.gesture_bar_bounce,
        R.string.custom_gesture_bar_size_and_opacity, R.string.custom_gesture_bar_colors
    )
    private val BATTERY_ROWS = listOf(
        R.string.status_bar_battery_style, R.string.control_center_battery_style, R.string.hide_charging_bolt,
        R.string.swap_icon_and_percentage, R.string.percent_sign_percent, R.string.battery_icon_size,
        R.string.scale_inner_percentage_with_icon, R.string.outside_percentage_font_size,
        R.string.inside_percentage_font_size, R.string.percent_sign_vertical_offset
    )
    private val NUMBER_ROWS = mapOf(
        BatteryVisualStyle::hasIconAndNumber to listOf(R.string.swap_icon_and_percentage),
        BatteryVisualStyle::hasNumberInside to listOf(R.string.scale_inner_percentage_with_icon, R.string.inside_percentage_font_size),
        BatteryVisualStyle::hasNumberOutside to listOf(
            R.string.percent_sign_percent, R.string.outside_percentage_font_size, R.string.percent_sign_vertical_offset
        )
    )
    private val TYPE_ROWS = listOf(
        R.string.standalone_network_type_icon, R.string.move_network_type_right_signal, R.string.type_font,
        R.string.type_font_weight, R.string.font_width, R.string.type_font_size, R.string.vertical_offset
    )
    private val STACKED_TYPE_ROWS = listOf(
        R.string.small_built_in_network_type, R.string.large_standalone_network_type, R.string.hide_type_when_disconnected
    )
}

/** Without what belongs to a switch that is listed as well. What belongs to a choice was still set by itself. */
private fun List<SettingEntry>.outermost(): List<SettingEntry> {
    val switches = filter { it.switch != null }.map { it.titleRes }
    return filterNot { it.isWithin(switches) }
}

private fun List<Int>.names(resources: Resources): String =
    joinToString(resources.getString(R.string.list_separator)) { resources.getString(it) }
