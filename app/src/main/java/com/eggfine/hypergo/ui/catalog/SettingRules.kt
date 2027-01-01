package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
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
    /** Rows within the affected ones that still work. */
    private val except: List<Int> = emptyList(),
    /** The row of the affected setting offers the other one as well, so it is only paused once it has a value of its own. */
    val isSameRow: Boolean = false,
    /** Where the affected rows are shown, for the pages within that of Flyme. */
    val noticePage: HyperGoSubPage = page,
    /** Whether the other setting can be turned right there, so that nothing may come and go above it. */
    val ownerIsOnPage: Boolean = ownerPage == page,
    private val affected: ConfigSnapshot.() -> List<Int>?
) {
    /** The titles of the affected rows, empty for the whole page; `null` while the rule does not apply. */
    fun rows(config: ConfigSnapshot): List<Int>? = config.affected()

    fun affects(entry: SettingEntry, config: ConfigSnapshot): Boolean {
        if (entry.page != page || entry.titleRes in except) return false
        val rows = rows(config) ?: return false
        return rows.isEmpty() || entry.titleRes in rows || entry.isWithin(rows)
    }

    val owner: SettingEntry get() = SettingCatalog.entries.first { it.page == ownerPage && it.titleRes == ownerTitle }

    /** Whether it is about all of the page or about more [rows] than should each repeat it. */
    fun isSaidOnce(rows: List<Int>): Boolean = rows.isEmpty() || rows.size > MAX_ROW_NOTES

    /** Whether that is said above the page. The other setting says it itself where it is on the same page. */
    fun isAboutPage(rows: List<Int>): Boolean = !ownerIsOnPage && isSaidOnce(rows)

    /** What it says above the page, in its own words if it has some. */
    @StringRes
    internal fun noticeText(rows: List<Int>): Int = when {
        rowText != effect.rowText -> rowText
        rows.isEmpty() -> R.string.rule_paused_page
        else -> R.string.rule_paused_grey
    }

    fun notice(resources: Resources, rows: List<Int>): String = resources.getString(noticeText(rows), resources.getString(ownerTitle))

    /** What it says in one of the rows. */
    fun rowNote(resources: Resources): String = resources.getString(rowText, resources.getString(ownerTitle))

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
            except = listOf(R.string.small_screen_background, R.string.small_screen_color)
        ) { listOf(R.string.small_screen).takeIf { system.flyme.hover } },

        // The look has a size of its own.
        SettingRule(HyperGoSubPage.FLYME, HyperGoSubPage.FLYME, R.string.fly_window_look, noticePage = HyperGoSubPage.FLYME_WINDOWS) {
            listOf(R.string.fly_scale).takeIf { system.flyme.windowLook && system.flyme.windowScale > 0 }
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
        SettingRule(HyperGoSubPage.WIFI, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) { wholePage("wifi" in statusBar.slotsInFusedIcon) },
        SettingRule(HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            wholePage("mobile" in statusBar.slotsInFusedIcon)
        },
        SettingRule(HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            TYPE_ROWS.takeIf { "mobile" in statusBar.slotsInFusedIcon }
        },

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
        SettingRule(
            HyperGoSubPage.UPDATER, HyperGoSubPage.UPDATER, R.string.block_silent_sota_component_updates,
            effect = RuleEffect.INCLUDED
        ) { listOf(R.string.filter_sota_by_package_name).takeIf { system.updater.blockSotaUpdates } }
    )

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
                val used = SettingCatalog.entries.filter { rule.affects(it, config) && it.isInUse(config) }
                used.filterNot { entry -> entry.isWithin(used.map { it.titleRes }) }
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
            resources.getString(R.string.rule_will_pause_line, names, resources.getString(rule.ownerTitle))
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
    private val TYPE_ROWS = listOf(
        R.string.standalone_network_type_icon, R.string.move_network_type_right_signal, R.string.type_font,
        R.string.type_font_weight, R.string.font_width, R.string.type_font_size, R.string.vertical_offset
    )
}

private fun List<Int>.names(resources: Resources): String =
    joinToString(resources.getString(R.string.list_separator)) { resources.getString(it) }
