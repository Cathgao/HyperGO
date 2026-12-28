package com.eggfine.hypergo.ui.search

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import java.text.Normalizer

/**
 * A row that search can find. [titleRes] is the title of the row on [targetPage] and [sectionRes] the
 * group it is in, if the catalog names one, so that the page can scroll to it and highlight it.
 * Boolean entries can also be switched right in the results.
 */
data class SearchableFeature(
    /** Also stored when the user pins the row to the home page, so it has to stay the same. */
    val id: String,
    @StringRes val titleRes: Int,
    val targetPage: HyperGoSubPage,
    /** Other words to find it by. Details of a larger setting have none and are found by their title. */
    @StringRes val keywordsRes: Int? = null,
    @StringRes val sectionRes: Int? = null,
    @StringRes val titleArgRes: Int? = null,
    val getStatusBarBool: ((StatusBarConfig) -> Boolean)? = null,
    val setStatusBarBool: ((StatusBarConfig, Boolean) -> StatusBarConfig)? = null,
    val getSystemBool: ((SystemModulesConfig) -> Boolean)? = null,
    val setSystemBool: ((SystemModulesConfig, Boolean) -> SystemModulesConfig)? = null
) {
    fun title(resources: Resources): String {
        return if (titleArgRes == null) {
            resources.getString(titleRes)
        } else {
            resources.getString(titleRes, resources.getString(titleArgRes))
        }
    }

    /** Where the row is, as shown below its title. */
    fun place(resources: Resources): String {
        val page = resources.getString(targetPage.titleRes)
        return sectionRes?.let { resources.getString(R.string.setting_group_value, page, resources.getString(it)) } ?: page
    }

    /** How well the row fits [tokens]: 0 when its title has all of them, 1 when it matches otherwise, `null` if it does not. */
    internal fun rank(tokens: List<String>, resources: Resources): Int? {
        val title = foldForSearch(title(resources))
        if (tokens.all { it in title }) return 0
        // The details of a setting would bury the others if the name of their page were enough.
        if (keywordsRes == null && tokens.none { it in title }) return null
        val rest = foldForSearch(listOfNotNull(place(resources), keywordsRes?.let(resources::getString)).joinToString(" "))
        return if (tokens.all { it in title || it in rest }) 1 else null
    }
}

private val combiningMarks = Regex("\\p{Mn}+")
private val whitespace = Regex("\\s+")

/** Lets a query match without its accents or Arabic hamzas, which are often left out when typing. */
private fun foldForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()

object FeatureSearchIndex {
    private fun toggleMarketTab(
        config: SystemModulesConfig,
        tag: String,
        hidden: Boolean
    ): SystemModulesConfig {
        val next = config.market.hiddenTabs.toMutableSet()
        if (hidden) next.add(tag) else next.remove(tag)
        return config.copy(market = config.market.copy(hiddenTabs = next))
    }

    val allFeatures: List<SearchableFeature> = listOf(
        // LAYOUT
        SearchableFeature(
            id = "sb_row_scale",
            titleRes = R.string.row_size,
            keywordsRes = R.string.search_kw_sb_row_scale,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "sb_row_offset_y",
            titleRes = R.string.row_vertical_position,
            keywordsRes = R.string.search_kw_sb_row_offset_y,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "notif_two_lines",
            titleRes = R.string.notif_two_lines,
            keywordsRes = R.string.search_kw_notif_two_lines,
            targetPage = HyperGoSubPage.LAYOUT,
            getStatusBarBool = { it.notifTwoLines },
            setStatusBarBool = { c, v -> c.copy(notifTwoLines = v) }
        ),
        SearchableFeature(
            id = "notif_plain_icons",
            titleRes = R.string.notif_plain_icons,
            keywordsRes = R.string.search_kw_notif_plain_icons,
            targetPage = HyperGoSubPage.LAYOUT,
            getStatusBarBool = { it.notifPlainIcons },
            setStatusBarBool = { c, v -> c.copy(notifPlainIcons = v) }
        ),
        SearchableFeature(
            id = "flyme_suite",
            titleRes = R.string.fly_title,
            keywordsRes = R.string.search_kw_flyme,
            targetPage = HyperGoSubPage.FLYME
        ),
        SearchableFeature(
            id = "alive_wallpaper",
            titleRes = R.string.alive_title,
            keywordsRes = R.string.search_kw_alive,
            targetPage = HyperGoSubPage.FLYME_ALIVE
        ),
        SearchableFeature(
            id = "flyme_icons",
            titleRes = R.string.fly_icons,
            keywordsRes = R.string.search_kw_flyme_icons,
            targetPage = HyperGoSubPage.FLYME_ICONS
        ),
        SearchableFeature(
            id = "fly_corner",
            titleRes = R.string.fly_corner,
            targetPage = HyperGoSubPage.FLYME,
            getSystemBool = { it.flyme.corners },
            setSystemBool = { c, v -> c.copy(flyme = c.flyme.copy(corners = v)) }
        ),
        SearchableFeature(
            id = "fly_index",
            titleRes = R.string.fly_index,
            targetPage = HyperGoSubPage.FLYME,
            getSystemBool = { it.flyme.index },
            setSystemBool = { c, v -> c.copy(flyme = c.flyme.copy(index = v)) }
        ),
        SearchableFeature(
            id = "fly_light",
            titleRes = R.string.fly_light,
            targetPage = HyperGoSubPage.FLYME,
            getSystemBool = { it.flyme.light },
            setSystemBool = { c, v -> c.copy(flyme = c.flyme.copy(light = v)) }
        ),
        SearchableFeature(
            id = "fly_hover",
            titleRes = R.string.fly_hover,
            targetPage = HyperGoSubPage.FLYME,
            getSystemBool = { it.flyme.hover },
            setSystemBool = { c, v -> c.copy(flyme = c.flyme.copy(hover = v)) }
        ),
        SearchableFeature(
            id = "nav_mback",
            titleRes = R.string.mback_title,
            keywordsRes = R.string.search_kw_mback,
            targetPage = HyperGoSubPage.FLYME,
            getSystemBool = { it.gestureNav.mBackEnabled },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(mBackEnabled = v)) }
        ),
        SearchableFeature(
            id = "gesture_bar_lift",
            titleRes = R.string.gesture_bar_lift,
            keywordsRes = R.string.search_kw_gesture_bar_lift,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.gestureBarLift },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(gestureBarLift = v)) }
        ),
        SearchableFeature(
            id = "gesture_bar_bounce",
            titleRes = R.string.gesture_bar_bounce,
            keywordsRes = R.string.search_kw_gesture_bar_bounce,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.gestureBarBounce },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(gestureBarBounce = v)) }
        ),
        SearchableFeature(
            id = "hide_mi_share",
            titleRes = R.string.hide_mi_share,
            keywordsRes = R.string.search_kw_hide_mi_share,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareHideMiShare },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareHideMiShare = v)) }
        ),
        SearchableFeature(
            id = "sb_dual_row",
            titleRes = R.string.dual_row_status_bar,
            keywordsRes = R.string.search_kw_sb_dual_row,
            targetPage = HyperGoSubPage.DUAL_ROW,
            getStatusBarBool = { it.dualRowEnabled },
            setStatusBarBool = { c, v -> c.copy(dualRowEnabled = v) }
        ),
        SearchableFeature(
            id = "fused_icon",
            titleRes = R.string.fused_icon,
            keywordsRes = R.string.search_kw_fused_icon,
            targetPage = HyperGoSubPage.FUSED_ICON,
            getStatusBarBool = { it.fusedIconEnabled },
            setStatusBarBool = { c, v -> c.copy(fusedIconEnabled = v) }
        ),
        SearchableFeature(
            id = "fused_performance_color",
            titleRes = R.string.fused_performance_color,
            targetPage = HyperGoSubPage.FUSED_ICON
        ),
        SearchableFeature(
            id = "clock_segments",
            titleRes = R.string.clock_segments,
            keywordsRes = R.string.search_kw_clock_segments,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockSegmentsEnabled },
            setStatusBarBool = { c, v -> c.copy(clockSegmentsEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_ignore_sys_hide",
            titleRes = R.string.ignore_system_icon_hiding,
            keywordsRes = R.string.search_kw_icon_ignore_sys_hide,
            targetPage = HyperGoSubPage.LAYOUT,
            getStatusBarBool = { it.ignoreSysIconHide },
            setStatusBarBool = { c, v -> c.copy(ignoreSysIconHide = v) }
        ),
        SearchableFeature(
            id = "notif_max_icons",
            titleRes = R.string.maximum_notification_icons,
            keywordsRes = R.string.search_kw_notif_max_icons,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "layout_show_alarm_only_before_it_rings",
            titleRes = R.string.show_alarm_only_before_it_rings,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "sb_region_sampling",
            titleRes = R.string.adaptive_light_dark_sampling,
            keywordsRes = R.string.search_kw_sb_region_sampling,
            targetPage = HyperGoSubPage.LAYOUT
        ),

        // ICON_ARRANGEMENT
        SearchableFeature(
            id = "icon_order",
            titleRes = R.string.enable_custom_icon_order,
            keywordsRes = R.string.search_kw_icon_order,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            getStatusBarBool = { it.iconCustomOrderEnabled },
            setStatusBarBool = { c, v -> c.copy(iconCustomOrderEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_arrangement_move_invisible_icons_forward_automatically",
            titleRes = R.string.move_invisible_icons_forward_automatically,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            getStatusBarBool = { it.iconAutoMoveInvisible },
            setStatusBarBool = { c, v -> c.copy(iconAutoMoveInvisible = v) }
        ),
        SearchableFeature(
            id = "icon_arrangement_adjust_icon_order",
            titleRes = R.string.adjust_icon_order,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT
        ),
        SearchableFeature(
            id = "left_container",
            titleRes = R.string.enable_left_side_status_icon_area,
            keywordsRes = R.string.search_kw_left_container,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            getStatusBarBool = { it.leftContainerEnabled },
            setStatusBarBool = { c, v -> c.copy(leftContainerEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_arrangement_only_when_unlocked",
            titleRes = R.string.only_when_unlocked,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            getStatusBarBool = { it.leftContainerUnlockedOnly },
            setStatusBarBool = { c, v -> c.copy(leftContainerUnlockedOnly = v) }
        ),
        SearchableFeature(
            id = "compound_icon",
            titleRes = R.string.merge_into_one_slot,
            keywordsRes = R.string.search_kw_compound_icon,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            getStatusBarBool = { it.compoundIconEnabled },
            setStatusBarBool = { c, v -> c.copy(compoundIconEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_arrangement_combined_icon_priority",
            titleRes = R.string.combined_icon_priority,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT
        ),

        // TAP_GESTURES
        SearchableFeature(
            id = "tap_gestures_tap_empty_area",
            titleRes = R.string.tap_empty_area,
            targetPage = HyperGoSubPage.TAP_GESTURES
        ),
        SearchableFeature(
            id = "sb_tap_gesture",
            titleRes = R.string.double_tap_empty_area,
            keywordsRes = R.string.search_kw_sb_tap_gesture,
            targetPage = HyperGoSubPage.TAP_GESTURES
        ),

        // CLOCK
        SearchableFeature(
            id = "center_shade_clock",
            titleRes = R.string.center_shade_clock,
            keywordsRes = R.string.search_kw_center_shade_clock,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.centerShadeClock },
            setStatusBarBool = { c, v -> c.copy(centerShadeClock = v) }
        ),
        SearchableFeature(
            id = "clock_en",
            titleRes = R.string.custom_status_bar_clock,
            keywordsRes = R.string.search_kw_clock_en,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockEnabled },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = v) }
        ),
        SearchableFeature(
            id = "clock_geek",
            titleRes = R.string.advanced_mode,
            keywordsRes = R.string.search_kw_clock_geek,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockGeekMode },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockGeekMode = v) }
        ),
        SearchableFeature(
            id = "clock_sec",
            titleRes = R.string.show_seconds,
            keywordsRes = R.string.search_kw_clock_sec,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockShowSeconds },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowSeconds = v) }
        ),
        SearchableFeature(
            id = "clock_zero",
            titleRes = R.string.leading_zero_hours,
            keywordsRes = R.string.search_kw_clock_zero,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockLeadingZero },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockLeadingZero = v) }
        ),
        SearchableFeature(
            id = "clock_ampm",
            titleRes = R.string.show_am_pm,
            keywordsRes = R.string.search_kw_clock_ampm,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockShowAmPm },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowAmPm = v) }
        ),
        SearchableFeature(
            id = "clock_fixed_width_prevent_jitter",
            titleRes = R.string.fixed_width_prevent_jitter,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockFixedWidth },
            setStatusBarBool = { c, v -> c.copy(clockFixedWidth = v) }
        ),
        SearchableFeature(
            id = "clock_disable_transition_animation",
            titleRes = R.string.disable_transition_animation,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockDisableAnim },
            setStatusBarBool = { c, v -> c.copy(clockDisableAnim = v) }
        ),
        SearchableFeature(
            id = "clock_fix_color",
            titleRes = R.string.fix_light_dark_color_issues,
            keywordsRes = R.string.search_kw_clock_fix_color,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockFixColor },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockFixColor = v) }
        ),
        SearchableFeature(
            id = "clock_hide_tablet_date_clock",
            titleRes = R.string.hide_tablet_date_clock,
            targetPage = HyperGoSubPage.CLOCK,
            getStatusBarBool = { it.clockHidePadDate },
            setStatusBarBool = { c, v -> c.copy(clockHidePadDate = v) }
        ),
        SearchableFeature(
            id = "clock_status_bar_time",
            titleRes = R.string.status_bar_time,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_large_notification_shade_clock",
            titleRes = R.string.large_notification_shade_clock,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "shade_clock_size",
            titleRes = R.string.shade_clock_size,
            keywordsRes = R.string.search_kw_center_shade_clock,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "shade_date_format",
            titleRes = R.string.shade_date_format,
            keywordsRes = R.string.token_lunar,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_date_format",
            titleRes = R.string.date_format,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_landscape_time",
            titleRes = R.string.landscape_time,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_control_center_date",
            titleRes = R.string.control_center_date,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_size",
            titleRes = R.string.font_size,
            keywordsRes = R.string.search_kw_clock_size,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_two_line_alignment",
            titleRes = R.string.two_line_alignment,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_line_spacing",
            titleRes = R.string.line_spacing,
            targetPage = HyperGoSubPage.CLOCK
        ),

        // FONT
        SearchableFeature(
            id = "font_vf",
            titleRes = R.string.enable_variable_font,
            keywordsRes = R.string.search_kw_font_vf,
            targetPage = HyperGoSubPage.FONT,
            getStatusBarBool = { it.fontEnabled },
            setStatusBarBool = { c, v -> c.copy(fontEnabled = v) }
        ),
        SearchableFeature(
            id = "font_font_source",
            titleRes = R.string.font_source,
            targetPage = HyperGoSubPage.FONT
        ),
        SearchableFeature(
            id = "font_weight_status_bar_time",
            titleRes = R.string.status_bar_time,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_status_bar_date",
            titleRes = R.string.status_bar_date,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_large_notification_shade_time",
            titleRes = R.string.large_notification_shade_time,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_control_center_date",
            titleRes = R.string.control_center_date,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_lock_screen_carrier",
            titleRes = R.string.lock_screen_carrier,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_mobile_network_type",
            titleRes = R.string.mobile_network_type,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_battery_percentage",
            titleRes = R.string.battery_percentage,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_network_speed",
            titleRes = R.string.network_speed,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),

        // MOBILE
        SearchableFeature(
            id = "mobile_only_data_sim",
            titleRes = R.string.show_only_data_sim,
            keywordsRes = R.string.search_kw_mobile_only_data_sim,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileOnlyDataSim },
            setStatusBarBool = { c, v -> c.copy(mobileOnlyDataSim = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_sim_1",
            titleRes = R.string.hide_sim_1,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideSim1 },
            setStatusBarBool = { c, v -> c.copy(mobileHideSim1 = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_sim_2",
            titleRes = R.string.hide_sim_2,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideSim2 },
            setStatusBarBool = { c, v -> c.copy(mobileHideSim2 = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_on_wifi",
            titleRes = R.string.mobile_hide_on_wifi,
            keywordsRes = R.string.search_kw_mobile_hide_on_wifi,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideOnWifi },
            setStatusBarBool = { c, v -> c.copy(mobileHideOnWifi = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_no_sim_icon",
            titleRes = R.string.hide_no_sim_icon,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideNoSim },
            setStatusBarBool = { c, v -> c.copy(mobileHideNoSim = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_act",
            titleRes = R.string.hide_data_activity_arrows,
            keywordsRes = R.string.search_kw_mobile_hide_act,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideActivity },
            setStatusBarBool = { c, v -> c.copy(mobileHideActivity = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_roaming_icon",
            titleRes = R.string.hide_roaming_icon,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideRoam },
            setStatusBarBool = { c, v -> c.copy(mobileHideRoam = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_small_roaming_badge",
            titleRes = R.string.hide_small_roaming_badge,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideSmallRoam },
            setStatusBarBool = { c, v -> c.copy(mobileHideSmallRoam = v) }
        ),
        SearchableFeature(
            id = "mobile_block_all_roaming_indicators",
            titleRes = R.string.block_all_roaming_indicators,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileDisableGlobalRoam },
            setStatusBarBool = { c, v -> c.copy(mobileDisableGlobalRoam = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_volte",
            titleRes = R.string.hide_volte,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideVolte },
            setStatusBarBool = { c, v -> c.copy(mobileHideVolte = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_volte_no_service_icon",
            titleRes = R.string.hide_volte_no_service_icon,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideVolteNoService },
            setStatusBarBool = { c, v -> c.copy(mobileHideVolteNoService = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_vowifi",
            titleRes = R.string.hide_vowifi,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideVowifi },
            setStatusBarBool = { c, v -> c.copy(mobileHideVowifi = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_hd",
            titleRes = R.string.hide_hd_call_icon,
            keywordsRes = R.string.search_kw_mobile_hide_hd,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideHd },
            setStatusBarBool = { c, v -> c.copy(mobileHideHd = v) }
        ),

        // STACKED_SIGNAL
        SearchableFeature(
            id = "stacked_sig",
            titleRes = R.string.enable_stacked_signal_icon,
            keywordsRes = R.string.search_kw_stacked_sig,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalEnabled },
            setStatusBarBool = { c, v -> c.copy(stackedSignalEnabled = v) }
        ),
        SearchableFeature(
            id = "stacked_signal_icon_style",
            titleRes = R.string.icon_style,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_scale",
            titleRes = R.string.scale,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_foreground_opacity",
            titleRes = R.string.foreground_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_background_opacity",
            titleRes = R.string.background_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_no_service_opacity",
            titleRes = R.string.no_service_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_small_built_in_network_type",
            titleRes = R.string.small_built_in_network_type,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalShowSmallType },
            setStatusBarBool = { c, v -> c.copy(stackedSignalShowSmallType = v) }
        ),
        SearchableFeature(
            id = "stacked_signal_large_standalone_network_type",
            titleRes = R.string.large_standalone_network_type,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalShowLargeType },
            setStatusBarBool = { c, v -> c.copy(stackedSignalShowLargeType = v) }
        ),
        SearchableFeature(
            id = "stacked_signal_large_text_vertical_offset",
            titleRes = R.string.large_text_vertical_offset,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_hide_type_when_disconnected",
            titleRes = R.string.hide_type_when_disconnected,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalHideDisconnected },
            setStatusBarBool = { c, v -> c.copy(stackedSignalHideDisconnected = v) }
        ),

        // NETWORK_TYPE
        SearchableFeature(
            id = "mobile_standalone",
            titleRes = R.string.standalone_network_type_icon,
            keywordsRes = R.string.search_kw_mobile_standalone,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "mobile_swap",
            titleRes = R.string.move_network_type_right_signal,
            keywordsRes = R.string.search_kw_mobile_swap,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            getStatusBarBool = { it.mobileSwapTypeSignal },
            setStatusBarBool = { c, v -> c.copy(mobileSwapTypeSignal = v) }
        ),
        SearchableFeature(
            id = "network_type_hide_network_type_5g_4g",
            titleRes = R.string.hide_network_type_5g_4g,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            getStatusBarBool = { it.mobileHideType },
            setStatusBarBool = { c, v -> c.copy(mobileHideType = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_type_wifi",
            titleRes = R.string.hide_network_type_on_wifi,
            keywordsRes = R.string.search_kw_mobile_hide_type_wifi,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            getStatusBarBool = { it.mobileHideTypeOnWifi },
            setStatusBarBool = { c, v -> c.copy(mobileHideTypeOnWifi = v, stackedSignalHideOnWifi = v) }
        ),
        SearchableFeature(
            id = "mobile_5g_text",
            titleRes = R.string.custom_network_type_text,
            keywordsRes = R.string.search_kw_mobile_5g_text,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            getStatusBarBool = { it.mobileCustomTypeEnabled },
            setStatusBarBool = { c, v -> c.copy(mobileCustomTypeEnabled = v) }
        ),
        SearchableFeature(
            id = "network_type_5ga",
            titleRes = R.string.five_ga_style,
            keywordsRes = R.string.five_ga_summary,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            getStatusBarBool = { it.fiveGa.enabled },
            setStatusBarBool = { c, v -> c.copy(fiveGa = c.fiveGa.copy(enabled = v)) }
        ),
        SearchableFeature(
            id = "network_type_edit_15_item_mapping",
            titleRes = R.string.edit_15_item_mapping,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font",
            titleRes = R.string.type_font,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font_weight",
            titleRes = R.string.type_font_weight,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_font_width",
            titleRes = R.string.font_width,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font_size",
            titleRes = R.string.type_font_size,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_vertical_offset",
            titleRes = R.string.vertical_offset,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),

        // WIFI
        SearchableFeature(
            id = "wifi_custom",
            titleRes = R.string.custom_wifi_icon,
            keywordsRes = R.string.search_kw_wifi_custom,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_icon_scale",
            titleRes = R.string.icon_scale,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_std",
            titleRes = R.string.wifi_standard_badge_5_6_7,
            keywordsRes = R.string.search_kw_wifi_std,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_standard_mapping_table",
            titleRes = R.string.standard_mapping_table,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_act",
            titleRes = R.string.hide_wifi_activity_arrows,
            keywordsRes = R.string.search_kw_wifi_act,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiHideActivity },
            setStatusBarBool = { c, v -> c.copy(wifiHideActivity = v) }
        ),
        SearchableFeature(
            id = "wifi_move_activity_arrows_right",
            titleRes = R.string.move_activity_arrows_right,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiActivityRight },
            setStatusBarBool = { c, v -> c.copy(wifiActivityRight = v) }
        ),
        SearchableFeature(
            id = "wifi_hide_icon_without_network",
            titleRes = R.string.hide_icon_without_network,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiHideUnavailable },
            setStatusBarBool = { c, v -> c.copy(wifiHideUnavailable = v) }
        ),
        SearchableFeature(
            id = "wifi_swap_mobile",
            titleRes = R.string.swap_mobile_network_and_wifi_positions,
            keywordsRes = R.string.search_kw_wifi_swap_mobile,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiSwapMobile },
            setStatusBarBool = { c, v -> c.copy(wifiSwapMobile = v) }
        ),

        // NET_SPEED
        SearchableFeature(
            id = "netspeed_en",
            titleRes = R.string.custom_network_speed,
            keywordsRes = R.string.search_kw_netspeed_en,
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedEnabled },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = v) }
        ),
        SearchableFeature(
            id = "net_speed_display_style",
            titleRes = R.string.display_style,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_unit_format",
            titleRes = R.string.unit_format,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_two_line_alignment",
            titleRes = R.string.two_line_alignment,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_refresh_interval",
            titleRes = R.string.refresh_interval,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_font_scale",
            titleRes = R.string.font_scale,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_swap_value_and_direction_icon",
            titleRes = R.string.swap_value_and_direction_icon,
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedSwapIcon },
            setStatusBarBool = { c, v -> c.copy(netSpeedSwapIcon = v) }
        ),
        SearchableFeature(
            id = "netspeed_autohide",
            titleRes = R.string.hide_at_low_speed,
            keywordsRes = R.string.search_kw_netspeed_autohide,
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedAutoHide },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = true, netSpeedAutoHide = v) }
        ),
        SearchableFeature(
            id = "net_speed_low_speed_threshold",
            titleRes = R.string.low_speed_threshold,
            targetPage = HyperGoSubPage.NET_SPEED
        ),

        // BATTERY
        SearchableFeature(
            id = "bat_style",
            titleRes = R.string.status_bar_battery_style,
            keywordsRes = R.string.search_kw_bat_style,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_control_center_battery_style",
            titleRes = R.string.control_center_battery_style,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_hide_chg",
            titleRes = R.string.hide_charging_bolt,
            keywordsRes = R.string.search_kw_bat_hide_chg,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryHideChargingIcon },
            setStatusBarBool = { c, v -> c.copy(batteryHideChargingIcon = v) }
        ),
        SearchableFeature(
            id = "battery_swap_icon_and_percentage",
            titleRes = R.string.swap_icon_and_percentage,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batterySwapIconPercent },
            setStatusBarBool = { c, v -> c.copy(batterySwapIconPercent = v) }
        ),
        SearchableFeature(
            id = "battery_percent_sign_percent",
            titleRes = R.string.percent_sign_percent,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale",
            titleRes = R.string.battery_icon_size,
            keywordsRes = R.string.search_kw_bat_icon_scale,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale_inside",
            titleRes = R.string.scale_inner_percentage_with_icon,
            keywordsRes = R.string.search_kw_bat_icon_scale_inside,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryIconScaleWithInsideText },
            setStatusBarBool = { c, v -> c.copy(batteryIconScaleWithInsideText = v) }
        ),
        SearchableFeature(
            id = "battery_outside_percentage_font_size",
            titleRes = R.string.outside_percentage_font_size,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_inside_percentage_font_size",
            titleRes = R.string.inside_percentage_font_size,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_percent_sign_vertical_offset",
            titleRes = R.string.percent_sign_vertical_offset,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.BATTERY
        ),

        // BATTERY_INFO
        SearchableFeature(
            id = "bat_detail",
            titleRes = R.string.show_live_battery_info_in_status,
            keywordsRes = R.string.search_kw_bat_detail,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailEnabled },
            setStatusBarBool = { c, v -> c.copy(batteryDetailEnabled = v) }
        ),
        SearchableFeature(
            id = "battery_info_temperature_c",
            titleRes = R.string.temperature_c,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailShowTemp },
            setStatusBarBool = { c, v -> c.copy(batteryDetailShowTemp = v) }
        ),
        SearchableFeature(
            id = "battery_info_temp_source",
            titleRes = R.string.temperature_source,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_current_ma",
            titleRes = R.string.current_ma,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailShowCurrent },
            setStatusBarBool = { c, v -> c.copy(batteryDetailShowCurrent = v) }
        ),
        SearchableFeature(
            id = "battery_info_power_w",
            titleRes = R.string.power_w,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailShowPower },
            setStatusBarBool = { c, v -> c.copy(batteryDetailShowPower = v) }
        ),
        SearchableFeature(
            id = "battery_info_only_while_charging",
            titleRes = R.string.only_while_charging,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailChargingOnly },
            setStatusBarBool = { c, v -> c.copy(batteryDetailChargingOnly = v) }
        ),
        SearchableFeature(
            id = "battery_info_two_line_display",
            titleRes = R.string.two_line_display,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailDualRow },
            setStatusBarBool = { c, v -> c.copy(batteryDetailDualRow = v) }
        ),
        SearchableFeature(
            id = "battery_info_show_left_battery",
            titleRes = R.string.show_left_battery,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailLeftSide },
            setStatusBarBool = { c, v -> c.copy(batteryDetailLeftSide = v) }
        ),
        SearchableFeature(
            id = "battery_info_reverse_order",
            titleRes = R.string.reverse_order,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailReverse },
            setStatusBarBool = { c, v -> c.copy(batteryDetailReverse = v) }
        ),
        SearchableFeature(
            id = "battery_info_always_show_current_as_positive",
            titleRes = R.string.always_show_current_as_positive,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailPositiveCurrent },
            setStatusBarBool = { c, v -> c.copy(batteryDetailPositiveCurrent = v) }
        ),
        SearchableFeature(
            id = "battery_info_current_scale_correction",
            titleRes = R.string.current_scale_correction,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_show_temperature_decimals",
            titleRes = R.string.show_temperature_decimals,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailDecimalTemp },
            setStatusBarBool = { c, v -> c.copy(batteryDetailDecimalTemp = v) }
        ),
        SearchableFeature(
            id = "battery_info_hide_units",
            titleRes = R.string.hide_units,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailHideUnit },
            setStatusBarBool = { c, v -> c.copy(batteryDetailHideUnit = v) }
        ),
        SearchableFeature(
            id = "battery_info_bold_text",
            titleRes = R.string.bold_text,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailBold },
            setStatusBarBool = { c, v -> c.copy(batteryDetailBold = v) }
        ),
        SearchableFeature(
            id = "battery_info_fixed_width",
            titleRes = R.string.fixed_width,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            getStatusBarBool = { it.batteryDetailFixedWidth },
            setStatusBarBool = { c, v -> c.copy(batteryDetailFixedWidth = v) }
        ),
        SearchableFeature(
            id = "battery_info_refresh_interval",
            titleRes = R.string.refresh_interval,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_font_size",
            titleRes = R.string.font_size,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),

        // HYPERISLAND
        SearchableFeature(
            id = "island_always_on",
            titleRes = R.string.keep_hyperisland_always,
            keywordsRes = R.string.search_kw_island_always_on,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getStatusBarBool = { it.islandAlwaysOn },
            setStatusBarBool = { c, v -> c.copy(islandAlwaysOn = v) }
        ),
        SearchableFeature(
            id = "hyperisland_always_on_width",
            titleRes = R.string.always_on_width,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "hyperisland_always_on_height",
            titleRes = R.string.always_on_height,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "hyperisland_top_vertical_adjustment",
            titleRes = R.string.top_vertical_adjustment,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "island_wl",
            titleRes = R.string.unlock_hyperisland_focus_notification_allowlist,
            keywordsRes = R.string.search_kw_island_wl,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getStatusBarBool = { it.islandUnlockWhitelist },
            setStatusBarBool = { c, v -> c.copy(islandUnlockWhitelist = v) }
        ),
        SearchableFeature(
            id = "island_media_mw",
            titleRes = R.string.unlock_floating_windows_media_island,
            keywordsRes = R.string.search_kw_island_media_mw,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getStatusBarBool = { it.islandUnlockMediaMiniWindow },
            setStatusBarBool = { c, v -> c.copy(islandUnlockMediaMiniWindow = v) }
        ),
        SearchableFeature(
            id = "island_hide_toast",
            titleRes = R.string.hide_status_toasts,
            keywordsRes = R.string.search_kw_island_hide_toast,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getStatusBarBool = { it.hideStrongToast },
            setStatusBarBool = { c, v -> c.copy(hideStrongToast = v) }
        ),
        SearchableFeature(
            id = "isl4_bridge_progress",
            titleRes = R.string.show_third_party_progress_and_live,
            keywordsRes = R.string.search_kw_isl4_bridge_progress,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getSystemBool = { it.island4.bridgeProgressToIsland },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(bridgeProgressToIsland = v)) }
        ),
        SearchableFeature(
            id = "isl4_ai_focus",
            titleRes = R.string.unlock_focus_notifications_and_ai_summaries,
            keywordsRes = R.string.search_kw_isl4_ai_focus,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getSystemBool = { it.island4.unlockAiNotifSummaryAndFocus },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(unlockAiNotifSummaryAndFocus = v)) }
        ),
        SearchableFeature(
            id = "isl4_gestures",
            titleRes = R.string.enhance_hyperisland_switching_and_gestures,
            keywordsRes = R.string.search_kw_isl4_gestures,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getSystemBool = { it.island4.enhanceIslandGestures },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(enhanceIslandGestures = v)) }
        ),
        SearchableFeature(
            id = "sec_screen_share_island",
            titleRes = R.string.hide_screen_sharing_island,
            keywordsRes = R.string.search_kw_sec_screen_share_island,
            targetPage = HyperGoSubPage.HYPERISLAND,
            getSystemBool = { it.security.hideScreenShareIsland },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(hideScreenShareIsland = v)) }
        ),

        // NOTIF_CONTROL_CENTER
        SearchableFeature(
            id = "ncc_auto_expand",
            titleRes = R.string.expand_notifications_automatically,
            keywordsRes = R.string.search_kw_ncc_auto_expand,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.autoExpandNotifications },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(autoExpandNotifications = v)) }
        ),
        SearchableFeature(
            id = "ncc_disable_fold",
            titleRes = R.string.dont_fold_unimportant_and_older_notifications,
            keywordsRes = R.string.search_kw_ncc_disable_fold,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.disableHistoryNotifFold },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(disableHistoryNotifFold = v)) }
        ),
        SearchableFeature(
            id = "ncc_pull_freeform",
            titleRes = R.string.pull_down_notifications_into_floating_window,
            keywordsRes = R.string.search_kw_ncc_pull_freeform,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.allowNotifPullDownFreeform },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(allowNotifPullDownFreeform = v)) }
        ),
        SearchableFeature(
            id = "ncc_max_count",
            titleRes = R.string.remove_notification_count_limits,
            keywordsRes = R.string.search_kw_ncc_max_count,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.unlockNotifMaxCount },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(unlockNotifMaxCount = v)) }
        ),
        SearchableFeature(
            id = "ncc_mute_screen_on",
            titleRes = R.string.mute_notifications_while_using_phone,
            keywordsRes = R.string.search_kw_ncc_mute_screen_on,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.muteNotifWhenScreenOn },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(muteNotifWhenScreenOn = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_edit",
            titleRes = R.string.hide_edit_button_in_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_edit,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideEditButton && !it.notifCc.ccEditTileWidths },
            setSystemBool = { c, v ->
                c.copy(notifCc = c.notifCc.copy(ccHideEditButton = v, ccEditTileWidths = !v && c.notifCc.ccEditTileWidths))
            }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_carrier",
            titleRes = R.string.hide_carrier_name_in_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_carrier,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideCarrierLabels },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccHideCarrierLabels = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_edit_tile_widths",
            titleRes = R.string.cc_edit_tile_widths,
            keywordsRes = R.string.search_kw_ncc_cc_edit_tile_widths,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccEditTileWidths },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccEditTileWidths = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_tile_cols",
            titleRes = R.string.tiles_per_row,
            keywordsRes = R.string.search_kw_ncc_cc_tile_cols,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "ncc_cc_bright_vol_pct",
            titleRes = R.string.show_brightness_and_volume_percentages,
            keywordsRes = R.string.search_kw_ncc_cc_bright_vol_pct,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccShowBrightnessAndVolumePct },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccShowBrightnessAndVolumePct = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_5g_toggle",
            titleRes = R.string.show_5g_toggle_in_mobile_data_detail,
            keywordsRes = R.string.search_kw_ncc_cc_5g_toggle,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccShow5gDetailToggle },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccShow5gDetailToggle = v)) }
        ),
        SearchableFeature(
            id = "sec_bubble_wl",
            titleRes = R.string.unlock_bubble_notification_allowlist,
            keywordsRes = R.string.search_kw_sec_bubble_wl,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.security.unlockBubbleWhitelist },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockBubbleWhitelist = v)) }
        ),
        SearchableFeature(
            id = "notif_control_center_hide_displaying_over_other_apps_notifications",
            titleRes = R.string.hide_displaying_over_other_apps_notifications,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.framework.hideOverlayAlertNotification },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(hideOverlayAlertNotification = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_apps",
            titleRes = R.string.unlock_barrage_notification_allowlist,
            keywordsRes = R.string.search_kw_utl_barrage_apps,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.utilitiesIme.barrageUnlockAllApps },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_noclick",
            titleRes = R.string.make_barrage_notifications_non_clickable,
            keywordsRes = R.string.search_kw_utl_barrage_noclick,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.utilitiesIme.barrageNonClickable },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageNonClickable = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_len",
            titleRes = R.string.maximum_barrage_text_length,
            keywordsRes = R.string.search_kw_utl_barrage_len,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "isl4_flashlight_auto",
            titleRes = R.string.turn_on_flashlight_as_soon,
            keywordsRes = R.string.search_kw_isl4_flashlight_auto,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.island4.lockscreenFlashlightAutoOn },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(lockscreenFlashlightAutoOn = v)) }
        ),

        // GESTURE_BAR
        SearchableFeature(
            id = "nav_hide_bar",
            titleRes = R.string.hide_bottom_gesture_bar,
            keywordsRes = R.string.search_kw_nav_hide_bar,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.hideGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_hide_freeform_bar",
            titleRes = R.string.hide_floating_window_gesture_bar,
            keywordsRes = R.string.search_kw_nav_hide_freeform_bar,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.hideFreeformGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideFreeformGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_bar_height_dp",
            titleRes = R.string.custom_navigation_bar_height,
            keywordsRes = R.string.search_kw_nav_bar_height_dp,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "nav_custom_size",
            titleRes = R.string.custom_gesture_bar_size_and_opacity,
            keywordsRes = R.string.search_kw_nav_custom_size,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.customGestureBarSize },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarSize = v)) }
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_width",
            titleRes = R.string.gesture_bar_width,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_thickness",
            titleRes = R.string.gesture_bar_thickness,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_opacity",
            titleRes = R.string.gesture_bar_opacity,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "nav_custom_color",
            titleRes = R.string.custom_gesture_bar_colors,
            keywordsRes = R.string.search_kw_nav_custom_color,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            getSystemBool = { it.gestureNav.customGestureBarColorEnabled },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarColorEnabled = v)) }
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_color_on_dark_backgrounds",
            titleRes = R.string.gesture_bar_color_on_dark_backgrounds,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_color_on_light_backgrounds",
            titleRes = R.string.gesture_bar_color_on_light_backgrounds,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),

        SearchableFeature(
            id = "gesture_bar_tap",
            titleRes = R.string.mback_tap,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_double_tap",
            titleRes = R.string.key_double_tap,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_hold",
            titleRes = R.string.mback_hold,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_swipe_down",
            titleRes = R.string.key_swipe_down,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),

        // AI_KEY
        SearchableFeature(
            id = "ai_key_press",
            titleRes = R.string.key_press,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),
        SearchableFeature(
            id = "ai_key_double_press",
            titleRes = R.string.key_double_tap,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),
        SearchableFeature(
            id = "ai_key_hold",
            titleRes = R.string.mback_hold,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),

        // BACK_GESTURE
        SearchableFeature(
            id = "nav_edge_back_land",
            titleRes = R.string.disable_edge_back_in_landscape_full,
            keywordsRes = R.string.search_kw_nav_edge_back_land,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            getSystemBool = { it.gestureNav.disableEdgeBackInLandscape },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableEdgeBackInLandscape = v)) }
        ),
        SearchableFeature(
            id = "nav_fix_pred_back",
            titleRes = R.string.fix_predictive_back_triggering_too_early,
            keywordsRes = R.string.search_kw_nav_fix_pred_back,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            getSystemBool = { it.gestureNav.fixPredictiveBackTravel },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(fixPredictiveBackTravel = v)) }
        ),
        SearchableFeature(
            id = "nav_back_haptic",
            titleRes = R.string.back_gesture_haptics,
            keywordsRes = R.string.search_kw_nav_back_haptic,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),
        SearchableFeature(
            id = "nav_custom_back_zone",
            titleRes = R.string.custom_back_gesture_area,
            keywordsRes = R.string.search_kw_nav_custom_back_zone,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            getSystemBool = { it.gestureNav.customBackGestureZone },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customBackGestureZone = v)) }
        ),
        SearchableFeature(
            id = "back_gesture_edge_trigger_width",
            titleRes = R.string.edge_trigger_width,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),
        SearchableFeature(
            id = "back_gesture_inactive_area_at_top",
            titleRes = R.string.inactive_area_at_top,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),

        // RECENTS
        SearchableFeature(
            id = "nav_snapshot_mask",
            titleRes = R.string.remove_privacy_mask_on_recents_cards,
            keywordsRes = R.string.search_kw_nav_snapshot_mask,
            targetPage = HyperGoSubPage.RECENTS,
            getSystemBool = { it.gestureNav.disableTaskSnapshotMask },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableTaskSnapshotMask = v)) }
        ),
        SearchableFeature(
            id = "nav_hidden_recents",
            titleRes = R.string.hide_recents_cards_selected_apps,
            keywordsRes = R.string.search_kw_nav_hidden_recents,
            targetPage = HyperGoSubPage.RECENTS
        ),
        SearchableFeature(
            id = "nav_hide_recents_clear",
            titleRes = R.string.hide_clear_all_button_in_recents,
            keywordsRes = R.string.search_kw_nav_hide_recents_clear,
            targetPage = HyperGoSubPage.RECENTS,
            getSystemBool = { it.gestureNav.hideRecentsClearButton },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideRecentsClearButton = v)) }
        ),
        SearchableFeature(
            id = "nav_zero_dex_native",
            titleRes = R.string.enable_zero_dex_launcher_native_hook,
            keywordsRes = R.string.search_kw_nav_zero_dex_native,
            targetPage = HyperGoSubPage.RECENTS,
            getSystemBool = { it.gestureNav.enableZeroDexNativeHomePatch },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(enableZeroDexNativeHomePatch = v)) }
        ),
        SearchableFeature(
            id = "sub_pa_widgets",
            titleRes = R.string.remove_app_vault_widget_limit,
            keywordsRes = R.string.search_kw_sub_pa_widgets,
            targetPage = HyperGoSubPage.RECENTS,
            getSystemBool = { it.subScreen.paUnlockUnlimitedWidgets },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(paUnlockUnlimitedWidgets = v)) }
        ),

        // SMALL_SCREEN
        SearchableFeature(
            id = "small_screen",
            titleRes = R.string.small_screen,
            keywordsRes = R.string.search_kw_small_screen,
            targetPage = HyperGoSubPage.SMALL_SCREEN,
            getSystemBool = { it.oneHanded.enabled },
            setSystemBool = { c, v -> c.copy(oneHanded = c.oneHanded.copy(enabled = v)) }
        ),

        // FLOATING_WINDOWS
        SearchableFeature(
            id = "fw_force_freeform",
            titleRes = R.string.allow_floating_windows_for_all_apps,
            keywordsRes = R.string.search_kw_fw_force_freeform,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            getSystemBool = { it.framework.forceFreeform },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(forceFreeform = v)) }
        ),
        SearchableFeature(
            id = "set_more_channel_options",
            titleRes = R.string.more_notification_category_options,
            keywordsRes = R.string.search_kw_more_channel_options,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.settingsStorage.moreChannelOptions },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(moreChannelOptions = v)) }
        ),
        SearchableFeature(
            id = "fw_freeform_limit",
            titleRes = R.string.remove_floating_window_limit,
            keywordsRes = R.string.search_kw_fw_freeform_limit,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            getSystemBool = { it.framework.unlockFreeformLimit },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockFreeformLimit = v)) }
        ),
        SearchableFeature(
            id = "fw_freeform_pin",
            titleRes = R.string.keep_docked_floating_windows_running,
            keywordsRes = R.string.search_kw_fw_freeform_pin,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            getSystemBool = { it.framework.keepPinnedFreeformActive },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(keepPinnedFreeformActive = v)) }
        ),

        // HYPER_AI
        SearchableFeature(
            id = "hai_recognize_bl",
            titleRes = R.string.remove_xiaoai_screen_recognition_blocklist,
            keywordsRes = R.string.search_kw_hai_recognize_bl,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockRecognizeBlacklist },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockRecognizeBlacklist = v)) }
        ),
        SearchableFeature(
            id = "hai_writing_memory",
            titleRes = R.string.open_ai_writing_and_device_memory,
            keywordsRes = R.string.search_kw_hai_writing_memory,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockGlobalAiWritingAndMemory },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockGlobalAiWritingAndMemory = v)) }
        ),
        SearchableFeature(
            id = "hai_voice_offline",
            titleRes = R.string.allow_recording_wake_word_offline,
            keywordsRes = R.string.search_kw_hai_voice_offline,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.voiceTriggerOfflineEnroll },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(voiceTriggerOfflineEnroll = v)) }
        ),
        SearchableFeature(
            id = "hai_no_watermark",
            titleRes = R.string.remove_hyperai_and_beta_watermarks,
            keywordsRes = R.string.search_kw_hai_no_watermark,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.removeAllAiWatermarks },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(removeAllAiWatermarks = v)) }
        ),
        SearchableFeature(
            id = "hai_any_browser",
            titleRes = R.string.use_any_browser_ai_search,
            keywordsRes = R.string.search_kw_hai_any_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.openAiLinksInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(openAiLinksInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_portal_browser",
            titleRes = R.string.open_taplus_links_in_any_browser,
            keywordsRes = R.string.search_kw_hai_portal_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.portalOpenInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(portalOpenInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_aivs_folder",
            titleRes = R.string.redirect_aivs_cache_folder,
            keywordsRes = R.string.search_kw_hai_aivs_folder,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.redirectAivsFolder },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(redirectAivsFolder = v)) }
        ),
        SearchableFeature(
            id = "hai_xiaoai_search_url",
            titleRes = R.string.super_xiaoai_custom_search_url,
            keywordsRes = R.string.search_kw_hai_xiaoai_search_url,
            targetPage = HyperGoSubPage.HYPER_AI
        ),

        // BLUETOOTH_AUDIO
        SearchableFeature(
            id = "con_bt_island",
            titleRes = R.string.unlock_bluetooth_pairing_pop_up_allowlist,
            keywordsRes = R.string.search_kw_con_bt_island,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockIslandPopupWhitelist },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockIslandPopupWhitelist = v)) }
        ),
        SearchableFeature(
            id = "con_bt_airpods",
            titleRes = R.string.better_airpods_battery_and_announcements,
            keywordsRes = R.string.search_kw_con_bt_airpods,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btEnhanceAirPodsAndHeadset },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btEnhanceAirPodsAndHeadset = v)) }
        ),
        SearchableFeature(
            id = "con_bt_auracast",
            titleRes = R.string.unlock_auracast_broadcast_audio,
            keywordsRes = R.string.search_kw_con_bt_auracast,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockAuracast },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockAuracast = v)) }
        ),
        SearchableFeature(
            id = "con_bt_dist_audio",
            titleRes = R.string.bluetooth_mic_and_cross_device_audio,
            keywordsRes = R.string.search_kw_con_bt_dist_audio,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.voipUnlockBtAndDistAudio },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockBtAndDistAudio = v)) }
        ),

        // HYPER_CONNECT
        SearchableFeature(
            id = "con_hc_apple_watch",
            titleRes = R.string.unlock_apple_watch_notification_allowlist,
            keywordsRes = R.string.search_kw_con_hc_apple_watch,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockAppleWatchNotifFilter },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockAppleWatchNotifFilter = v)) }
        ),
        SearchableFeature(
            id = "con_hc_apple_relay",
            titleRes = R.string.better_apple_call_relay_and_ai,
            keywordsRes = R.string.search_kw_con_hc_apple_relay,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcEnhanceAppleRelayAndAiSummary },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcEnhanceAppleRelayAndAiSummary = v)) }
        ),
        SearchableFeature(
            id = "con_hc_mirror",
            titleRes = R.string.unlock_screen_handoff_and_pc_clipboard,
            keywordsRes = R.string.search_kw_con_hc_mirror,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockMirrorCastAndClipboard },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockMirrorCastAndClipboard = v)) }
        ),
        SearchableFeature(
            id = "con_hc_lebo",
            titleRes = R.string.block_lebo_casting_junk_folder,
            keywordsRes = R.string.search_kw_con_hc_lebo,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcBlockLeboJunkFiles },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcBlockLeboJunkFiles = v)) }
        ),

        // CARWITH
        SearchableFeature(
            id = "con_carwith_apps",
            titleRes = R.string.unlock_in_car_app_allowlist,
            keywordsRes = R.string.search_kw_con_carwith_apps,
            targetPage = HyperGoSubPage.CARWITH,
            getSystemBool = { it.connectAudio.carWithUnlockAllApps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_model",
            titleRes = R.string.bypass_car_model_blocklist_and_cloud,
            keywordsRes = R.string.search_kw_con_carwith_model,
            targetPage = HyperGoSubPage.CARWITH,
            getSystemBool = { it.connectAudio.carWithBypassModelAndCloud },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithBypassModelAndCloud = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_fps",
            titleRes = R.string.unlock_high_resolution_and_frame_rate,
            keywordsRes = R.string.search_kw_con_carwith_fps,
            targetPage = HyperGoSubPage.CARWITH,
            getSystemBool = { it.connectAudio.carWithUnlockResAndFps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockResAndFps = v)) }
        ),

        // REAR_DISPLAY
        SearchableFeature(
            id = "sub_unlock_apps",
            titleRes = R.string.unlock_rear_display_app_allowlist,
            keywordsRes = R.string.search_kw_sub_unlock_apps,
            targetPage = HyperGoSubPage.REAR_DISPLAY,
            getSystemBool = { it.subScreen.unlockAllAppsAndPin },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(unlockAllAppsAndPin = v)) }
        ),
        SearchableFeature(
            id = "sub_live_board",
            titleRes = R.string.unlock_live_rear_dashboard_and_lyrics,
            keywordsRes = R.string.search_kw_sub_live_board,
            targetPage = HyperGoSubPage.REAR_DISPLAY,
            getSystemBool = { it.subScreen.enableLiveBoardAndLyric },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(enableLiveBoardAndLyric = v)) }
        ),
        SearchableFeature(
            id = "sub_timeout",
            titleRes = R.string.custom_rear_display_timeout_seconds,
            keywordsRes = R.string.search_kw_sub_timeout,
            targetPage = HyperGoSubPage.REAR_DISPLAY
        ),

        // INSTALL
        SearchableFeature(
            id = "fw_corepatch_digest",
            titleRes = R.string.disable_apk_digest_verification,
            keywordsRes = R.string.search_kw_fw_corepatch_digest,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.corePatchDisableDigestVerify },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchDisableDigestVerify = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_downgrade",
            titleRes = R.string.allow_downgrade_installs,
            keywordsRes = R.string.search_kw_fw_corepatch_downgrade,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.corePatchAllowDowngrade },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowDowngrade = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_sign",
            titleRes = R.string.allow_installs_with_different_signature,
            keywordsRes = R.string.search_kw_fw_corepatch_sign,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.corePatchAllowMismatchedSign },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowMismatchedSign = v)) }
        ),
        SearchableFeature(
            id = "install_bypass_permission_and_shared_signature_checks",
            titleRes = R.string.bypass_permission_and_shared_signature_checks,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.corePatchBypassPermissionSign },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchBypassPermissionSign = v)) }
        ),
        SearchableFeature(
            id = "install_remove_low_target_sdk_limit",
            titleRes = R.string.remove_low_target_sdk_limit,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.corePatchBypassMinSdk },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchBypassMinSdk = v)) }
        ),
        SearchableFeature(
            id = "fw_native_installer",
            titleRes = R.string.use_native_android_installer,
            keywordsRes = R.string.search_kw_fw_native_installer,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.useNativePackageInstaller },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(useNativePackageInstaller = v)) }
        ),
        SearchableFeature(
            id = "install_allow_uninstalling_or_clearing_protected_system",
            titleRes = R.string.allow_uninstalling_or_clearing_protected_system,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.allowUninstallProtectedApps },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(allowUninstallProtectedApps = v)) }
        ),
        SearchableFeature(
            id = "install_bypass_adb_and_shell_install_checks",
            titleRes = R.string.bypass_adb_and_shell_install_checks,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.bypassShellInstallCheck },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(bypassShellInstallCheck = v)) }
        ),
        SearchableFeature(
            id = "install_disable_forced_app_link_domain_verification",
            titleRes = R.string.disable_forced_app_link_domain_verification,
            targetPage = HyperGoSubPage.INSTALL,
            getSystemBool = { it.framework.disableDomainVerification },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableDomainVerification = v)) }
        ),

        // PACKAGE_INSTALLER
        SearchableFeature(
            id = "pkg_ext_info",
            titleRes = R.string.show_full_app_info_on_install,
            keywordsRes = R.string.search_kw_pkg_ext_info,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.showExtendedApkInfo },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(showExtendedApkInfo = v)) }
        ),
        SearchableFeature(
            id = "pkg_safe",
            titleRes = R.string.turn_off_pure_mode_and_risk,
            keywordsRes = R.string.search_kw_pkg_safe,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableRiskAndSafeMode },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableRiskAndSafeMode = v)) }
        ),
        SearchableFeature(
            id = "pkg_count_limit",
            titleRes = R.string.remove_frequent_install_limit,
            keywordsRes = R.string.search_kw_pkg_count_limit,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableInstallCountLimit },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableInstallCountLimit = v)) }
        ),
        SearchableFeature(
            id = "pkg_cloud_scan",
            titleRes = R.string.skip_cloud_security_scan,
            keywordsRes = R.string.search_kw_pkg_cloud_scan,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableCloudVirusScan },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableCloudVirusScan = v)) }
        ),
        SearchableFeature(
            id = "pkg_offline",
            titleRes = R.string.fast_install_by_faking_offline,
            keywordsRes = R.string.search_kw_pkg_offline,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.pretendOfflineInstall },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(pretendOfflineInstall = v)) }
        ),
        SearchableFeature(
            id = "package_installer_treat_every_install_as_system_app",
            titleRes = R.string.treat_every_install_as_system_app,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.treatAllAsSystemApp },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(treatAllAsSystemApp = v)) }
        ),
        SearchableFeature(
            id = "pkg_spoof_source",
            titleRes = R.string.custom_installer_package_name,
            keywordsRes = R.string.search_kw_pkg_spoof_source,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER
        ),

        // ADS
        SearchableFeature(
            id = "mkt_splash",
            titleRes = R.string.skip_splash_ads,
            keywordsRes = R.string.search_kw_mkt_splash,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.page_app_store,
            getSystemBool = { it.market.skipSplashAd },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(skipSplashAd = v)) }
        ),
        SearchableFeature(
            id = "mkt_ads",
            titleRes = R.string.clean_up_search_and_recommendation_ads,
            keywordsRes = R.string.search_kw_mkt_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.page_app_store,
            getSystemBool = { it.market.blockPageAndSearchAds },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockPageAndSearchAds = v)) }
        ),
        SearchableFeature(
            id = "pkg_ads",
            titleRes = R.string.block_ads_and_recommendations_on_install,
            keywordsRes = R.string.search_kw_pkg_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.package_installer,
            getSystemBool = { it.packageInstaller.disableAdsAndRecommend },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableAdsAndRecommend = v)) }
        ),
        SearchableFeature(
            id = "brw_splash_ads",
            titleRes = R.string.skip_splash_screen_and_block_ads,
            keywordsRes = R.string.search_kw_brw_splash_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.xiaomi_browser,
            getSystemBool = { it.browser.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "thm_splash_ads",
            titleRes = R.string.skip_splash_screen_and_remove_themes,
            keywordsRes = R.string.search_kw_thm_splash_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.themes,
            getSystemBool = { it.themeManager.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "sec_clean_home",
            titleRes = R.string.clean_up_home_page_cards,
            keywordsRes = R.string.search_kw_sec_clean_home,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            getSystemBool = { it.security.cleanSecurityHomeCards },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSecurityHomeCards = v)) }
        ),
        SearchableFeature(
            id = "sec_skip_splash",
            titleRes = R.string.skip_security_splash_screen,
            keywordsRes = R.string.search_kw_sec_skip_splash,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            getSystemBool = { it.security.skipSecuritySplash },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipSecuritySplash = v)) }
        ),
        SearchableFeature(
            id = "sec_sidebar_toolbox",
            titleRes = R.string.clean_up_sidebar_game_and_video,
            keywordsRes = R.string.search_kw_sec_sidebar_toolbox,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            getSystemBool = { it.security.cleanSidebarGameVideoToolbox },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSidebarGameVideoToolbox = v)) }
        ),
        SearchableFeature(
            id = "sec_na_ads",
            titleRes = R.string.block_network_assistant_ads,
            keywordsRes = R.string.search_kw_sec_na_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            getSystemBool = { it.security.networkAssistantBlockAds },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(networkAssistantBlockAds = v)) }
        ),
        SearchableFeature(
            id = "com_mms_ads",
            titleRes = R.string.block_promo_cards_and_bottom_menu,
            keywordsRes = R.string.search_kw_com_mms_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.messages_and_contacts,
            getSystemBool = { it.commModem.mmsBlockAdsAndButtons },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsBlockAdsAndButtons = v)) }
        ),
        SearchableFeature(
            id = "com_contacts_ads",
            titleRes = R.string.block_carrier_store_ads_in_contacts,
            keywordsRes = R.string.search_kw_com_contacts_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.messages_and_contacts,
            getSystemBool = { it.commModem.contactsBlockAds },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(contactsBlockAds = v)) }
        ),
        SearchableFeature(
            id = "utl_remote_ads",
            titleRes = R.string.block_splash_and_feed_ads,
            keywordsRes = R.string.search_kw_utl_remote_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.mi_remote,
            getSystemBool = { it.utilitiesIme.remoteControllerBlockAds },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(remoteControllerBlockAds = v)) }
        ),

        // APP_STORE
        SearchableFeature(
            id = "mkt_upd_dialog",
            titleRes = R.string.block_update_pop_ups_and_auto,
            keywordsRes = R.string.search_kw_mkt_upd_dialog,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.blockUpdateDialog },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "mkt_hide_sec",
            titleRes = R.string.hide_app_security_check,
            keywordsRes = R.string.search_kw_mkt_hide_sec,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.hideAppSecurityCheck },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(hideAppSecurityCheck = v)) }
        ),
        SearchableFeature(
            id = "mkt_bg_monitor",
            titleRes = R.string.stop_background_install_uninstall_monitoring,
            keywordsRes = R.string.search_kw_mkt_bg_monitor,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.blockBgAppMonitor },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockBgAppMonitor = v)) }
        ),
        SearchableFeature(
            id = "app_store_block_promotional_icon_changes",
            titleRes = R.string.block_promotional_icon_changes,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.disableCustomizeIcon },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(disableCustomizeIcon = v)) }
        ),
        SearchableFeature(
            id = "mkt_blur",
            titleRes = R.string.force_bottom_bar_blur,
            keywordsRes = R.string.search_kw_mkt_blur,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.forceBottomBarBlur },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(forceBottomBarBlur = v)) }
        ),
        SearchableFeature(
            id = "mkt_spoof_device",
            titleRes = R.string.app_store_device_spoofing,
            keywordsRes = R.string.search_kw_mkt_spoof_device,
            targetPage = HyperGoSubPage.APP_STORE
        ),
        SearchableFeature(
            id = "mkt_tab_shortplay",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.short_dramas,
            keywordsRes = R.string.search_kw_mkt_tab_shortplay,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.hiddenTabs.contains("shortplay") },
            setSystemBool = { c, v -> toggleMarketTab(c, "shortplay", v) }
        ),
        SearchableFeature(
            id = "fw_stop_force_store",
            titleRes = R.string.stop_forced_jumps_xiaomi_app_store,
            keywordsRes = R.string.search_kw_fw_stop_force_store,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.framework.stopForceMiStoreAndDownload },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(stopForceMiStoreAndDownload = v)) }
        ),
        SearchableFeature(
            id = "mkt_tab_game",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.games,
            keywordsRes = R.string.search_kw_mkt_tab_game,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.hiddenTabs.contains("game") },
            setSystemBool = { c, v -> toggleMarketTab(c, "game", v) }
        ),
        SearchableFeature(
            id = "mkt_tab_agent",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.ai_agents,
            keywordsRes = R.string.search_kw_mkt_tab_agent,
            targetPage = HyperGoSubPage.APP_STORE,
            getSystemBool = { it.market.hiddenTabs.contains("agent") },
            setSystemBool = { c, v -> toggleMarketTab(c, "agent", v) }
        ),

        // UPDATER
        SearchableFeature(
            id = "upd_ota",
            titleRes = R.string.disable_ota_validation_local_packages,
            keywordsRes = R.string.search_kw_upd_ota,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.disableOtaValidate },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(disableOtaValidate = v)) }
        ),
        SearchableFeature(
            id = "upd_block",
            titleRes = R.string.block_new_version_pop_ups,
            keywordsRes = R.string.search_kw_upd_block,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockAutoUpdateDialog },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockAutoUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "upd_sota",
            titleRes = R.string.block_silent_sota_component_updates,
            keywordsRes = R.string.search_kw_upd_sota,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockSotaUpdates },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockSotaUpdates = v)) }
        ),
        SearchableFeature(
            id = "upd_sota_filter",
            titleRes = R.string.filter_sota_by_package_name,
            keywordsRes = R.string.search_kw_upd_sota_filter,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_mod_device",
            titleRes = R.string.spoof_device_codename_mod_device,
            keywordsRes = R.string.search_kw_upd_mod_device,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_android",
            titleRes = R.string.spoof_android_version,
            keywordsRes = R.string.search_kw_upd_spoof_android,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_os",
            titleRes = R.string.spoof_hyperos_xms_version,
            keywordsRes = R.string.search_kw_upd_spoof_os,
            targetPage = HyperGoSubPage.UPDATER
        ),

        // BROWSER
        SearchableFeature(
            id = "brw_block_upd",
            titleRes = R.string.disable_in_app_update_checks,
            keywordsRes = R.string.search_kw_brw_block_upd,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.blockUpdateCheck },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(blockUpdateCheck = v)) }
        ),
        SearchableFeature(
            id = "brw_simple_header",
            titleRes = R.string.hide_simple_home_page_header,
            keywordsRes = R.string.search_kw_brw_simple_header,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.hideSimpleHomeHeader },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(hideSimpleHomeHeader = v)) }
        ),
        SearchableFeature(
            id = "brw_search_sel",
            titleRes = R.string.restore_search_picks_switch,
            keywordsRes = R.string.search_kw_brw_search_sel,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.restoreSearchSelection },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(restoreSearchSelection = v)) }
        ),
        SearchableFeature(
            id = "brw_client_hints",
            titleRes = R.string.sync_client_hints_when_switching_ua,
            keywordsRes = R.string.search_kw_brw_client_hints,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.syncClientHintsUa },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(syncClientHintsUa = v)) }
        ),
        SearchableFeature(
            id = "brw_back_blacklist",
            titleRes = R.string.fix_back_button_and_disable_url,
            keywordsRes = R.string.search_kw_brw_back_blacklist,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.fixBackKeyAndDisableBlacklist },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(fixBackKeyAndDisableBlacklist = v)) }
        ),
        SearchableFeature(
            id = "brw_debug_pre",
            titleRes = R.string.enable_legacy_debug_and_staging_menu,
            keywordsRes = R.string.search_kw_brw_debug_pre,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.enableDebugAndPreRelease },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(enableDebugAndPreRelease = v)) }
        ),
        SearchableFeature(
            id = "dl_block_xldir",
            titleRes = R.string.block_xldownload_folder,
            keywordsRes = R.string.search_kw_dl_block_xldir,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.downloads.blockXlDownloadDir },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(blockXlDownloadDir = v)) }
        ),
        SearchableFeature(
            id = "dl_hide_xunlei",
            titleRes = R.string.hide_xunlei_branding,
            keywordsRes = R.string.search_kw_dl_hide_xunlei,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.downloads.hideXunleiBrand },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(hideXunleiBrand = v)) }
        ),
        SearchableFeature(
            id = "dl_full_url",
            titleRes = R.string.always_show_full_download_link,
            keywordsRes = R.string.search_kw_dl_full_url,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.downloads.showFullDownloadUrl },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(showFullDownloadUrl = v)) }
        ),

        // MY_DEVICE
        SearchableFeature(
            id = "my_device",
            titleRes = R.string.my_device_custom,
            keywordsRes = R.string.search_kw_my_device,
            targetPage = HyperGoSubPage.MY_DEVICE,
            getSystemBool = { it.myDevice.enabled },
            setSystemBool = { c, v -> c.copy(myDevice = c.myDevice.copy(enabled = v)) }
        ),

        // FONT_WORKSHOP
        SearchableFeature(
            id = "font_workshop",
            titleRes = R.string.page_font_workshop,
            keywordsRes = R.string.search_kw_font_workshop,
            targetPage = HyperGoSubPage.FONT_WORKSHOP
        ),

        // THEMES
        SearchableFeature(
            id = "thm_guest_limit",
            titleRes = R.string.remove_free_download_limit_when_signed,
            keywordsRes = R.string.search_kw_thm_guest_limit,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.unlockFreeAndGuestLimit },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockFreeAndGuestLimit = v)) }
        ),
        SearchableFeature(
            id = "thm_local_import",
            titleRes = R.string.restore_local_theme_import_button,
            keywordsRes = R.string.search_kw_thm_local_import,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.restoreLocalThemeImport },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(restoreLocalThemeImport = v)) }
        ),
        SearchableFeature(
            id = "thm_ai_wallpaper",
            titleRes = R.string.unlock_ai_wallpaper_creation,
            keywordsRes = R.string.search_kw_thm_ai_wallpaper,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.unlockAiWallpaperEntry },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockAiWallpaperEntry = v)) }
        ),
        SearchableFeature(
            id = "thm_old_ver",
            titleRes = R.string.support_legacy_theme_packages,
            keywordsRes = R.string.search_kw_thm_old_ver,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.bypassOldThemeVersionCheck },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(bypassOldThemeVersionCheck = v)) }
        ),
        SearchableFeature(
            id = "thm_loop_lock_video",
            titleRes = R.string.loop_lock_screen_video_wallpaper,
            keywordsRes = R.string.search_kw_thm_loop_lock_video,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.loopLockVideoWallpaper },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(loopLockVideoWallpaper = v)) }
        ),
        SearchableFeature(
            id = "thm_loop_home_video",
            titleRes = R.string.loop_home_screen_video_wallpaper,
            keywordsRes = R.string.search_kw_thm_loop_home_video,
            targetPage = HyperGoSubPage.THEMES,
            getSystemBool = { it.themeManager.loopHomeVideoWallpaper },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(loopHomeVideoWallpaper = v)) }
        ),

        // ANTI_FRAUD
        SearchableFeature(
            id = "sec_xsof_db",
            titleRes = R.string.block_writes_anti_fraud_database,
            keywordsRes = R.string.search_kw_sec_xsof_db,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockXsofFraudDb },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofFraudDb = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_monitor",
            titleRes = R.string.disable_screenshot_call_and_screen_recording,
            keywordsRes = R.string.search_kw_sec_xsof_monitor,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockXsofSensorMonitor },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofSensorMonitor = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_query",
            titleRes = R.string.reject_external_xsof_risk_queries,
            keywordsRes = R.string.search_kw_sec_xsof_query,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.denyXsofExternalQuery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(denyXsofExternalQuery = v)) }
        ),
        SearchableFeature(
            id = "anti_fraud_disable_payment_page_monitoring_and_anti",
            titleRes = R.string.disable_payment_page_monitoring_and_anti,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockPayAndAntiFraudMonitor },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockPayAndAntiFraudMonitor = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_upload",
            titleRes = R.string.block_silent_uploads_apks_and_app,
            keywordsRes = R.string.search_kw_sec_guard_upload,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockGuardApkUpload },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardApkUpload = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_push",
            titleRes = R.string.block_remote_push_commands_and_environment,
            keywordsRes = R.string.search_kw_sec_guard_push,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockGuardPushAndRootReport },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardPushAndRootReport = v)) }
        ),
        SearchableFeature(
            id = "sec_joyose",
            titleRes = R.string.disable_joyose_cloud_control_and_scheduled,
            keywordsRes = R.string.search_kw_sec_joyose,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockJoyoseCloudControl },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockJoyoseCloudControl = v)) }
        ),
        SearchableFeature(
            id = "sec_mitrust",
            titleRes = R.string.block_mitrustservice_status_reports,
            keywordsRes = R.string.search_kw_sec_mitrust,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockMiTrustDeviceStatus },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiTrustDeviceStatus = v)) }
        ),
        SearchableFeature(
            id = "sec_analytics",
            titleRes = R.string.block_xiaomi_analytics_and_onetrack_telemetry,
            keywordsRes = R.string.search_kw_sec_analytics,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            getSystemBool = { it.security.blockMiuiAnalytics },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiuiAnalytics = v)) }
        ),

        // PERMISSIONS
        SearchableFeature(
            id = "sec_countdown",
            titleRes = R.string.skip_5_s_10_s_high,
            keywordsRes = R.string.search_kw_sec_countdown,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.skipHighRiskCountdown },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipHighRiskCountdown = v)) }
        ),
        SearchableFeature(
            id = "sec_usb_a11y",
            titleRes = R.string.skip_usb_install_blocking_and_accessibility,
            keywordsRes = R.string.search_kw_sec_usb_a11y,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.bypassUsbInstallAndA11yGuard },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(bypassUsbInstallAndA11yGuard = v)) }
        ),
        SearchableFeature(
            id = "sec_chain_dialog",
            titleRes = R.string.block_app_launch_confirmation_dialogs,
            keywordsRes = R.string.search_kw_sec_chain_dialog,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.removeChainLaunchDialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeChainLaunchDialog = v)) }
        ),
        SearchableFeature(
            id = "set_high_risk",
            titleRes = R.string.unlock_restricted_settings,
            keywordsRes = R.string.search_kw_set_high_risk,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.settingsStorage.quickGrantHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(quickGrantHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "set_direct_jump",
            titleRes = R.string.jump_straight_high_risk_permission_pages,
            keywordsRes = R.string.search_kw_set_direct_jump,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.settingsStorage.directJumpHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(directJumpHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "sec_malware_notif",
            titleRes = R.string.block_malicious_app_found_notifications,
            keywordsRes = R.string.search_kw_sec_malware_notif,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.blockMalwareAppNotification },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMalwareAppNotification = v)) }
        ),
        SearchableFeature(
            id = "sec_report_btn",
            titleRes = R.string.remove_report_button_from_app_info,
            keywordsRes = R.string.search_kw_sec_report_btn,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.removeAppInfoReportButton },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeAppInfoReportButton = v)) }
        ),
        SearchableFeature(
            id = "sec_score_100",
            titleRes = R.string.lock_security_score_at_100,
            keywordsRes = R.string.search_kw_sec_score_100,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.lockSecurityScore100 },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(lockSecurityScore100 = v)) }
        ),
        SearchableFeature(
            id = "sec_app_info_geek",
            titleRes = R.string.advanced_app_info_and_tap_launch,
            keywordsRes = R.string.search_kw_sec_app_info_geek,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.enhanceAppInfoGeekDetails },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(enhanceAppInfoGeekDetails = v)) }
        ),
        SearchableFeature(
            id = "sec_sys_app_net",
            titleRes = R.string.network_and_power_control_system_apps,
            keywordsRes = R.string.search_kw_sec_sys_app_net,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.unlockSystemAppNetworkAndBattery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockSystemAppNetworkAndBattery = v)) }
        ),
        SearchableFeature(
            id = "sec_na_offline",
            titleRes = R.string.bypass_network_assistant_offline,
            keywordsRes = R.string.search_kw_sec_na_offline,
            targetPage = HyperGoSubPage.PERMISSIONS,
            getSystemBool = { it.security.networkAssistantBypassOffline },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(networkAssistantBypassOffline = v)) }
        ),

        // LOCK_PRIVACY
        SearchableFeature(
            id = "fw_strong_auth",
            titleRes = R.string.disable_72_hour_lock_screen_password,
            keywordsRes = R.string.search_kw_fw_strong_auth,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.framework.disableStrongAuthTimeout },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableStrongAuthTimeout = v)) }
        ),
        SearchableFeature(
            id = "sec_applock_pin",
            titleRes = R.string.shuffle_app_lock_keypad,
            keywordsRes = R.string.search_kw_sec_applock_pin,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.security.appLockShufflePin },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(appLockShufflePin = v)) }
        ),
        SearchableFeature(
            id = "utl_mifido_passkey",
            titleRes = R.string.unlock_mi_fido_passkeys_third_party,
            keywordsRes = R.string.search_kw_utl_mifido_passkey,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.utilitiesIme.miFidoUnlockPasskeys },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(miFidoUnlockPasskeys = v)) }
        ),
        SearchableFeature(
            id = "screenshot_hide_status_bar",
            titleRes = R.string.screenshot_hide_status_bar,
            keywordsRes = R.string.search_kw_screenshot_hide_status_bar,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.utilitiesIme.hideStatusBarInScreenshots },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(hideStatusBarInScreenshots = v)) }
        ),
        SearchableFeature(
            id = "fw_flag_secure",
            titleRes = R.string.allow_screenshots_and_recording_on_protected,
            keywordsRes = R.string.search_kw_fw_flag_secure,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.framework.disableFlagSecure },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableFlagSecure = v)) }
        ),
        SearchableFeature(
            id = "fw_clip_toast",
            titleRes = R.string.hide_clipboard_paste_notices,
            keywordsRes = R.string.search_kw_fw_clip_toast,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            getSystemBool = { it.framework.disableClipboardToast },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableClipboardToast = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_clip_wl",
            titleRes = R.string.packages_allowed_read_clipboard_in_background,
            keywordsRes = R.string.search_kw_fw_bg_clip_wl,
            targetPage = HyperGoSubPage.LOCK_PRIVACY
        ),

        // DISPLAY_SOUND
        SearchableFeature(
            id = "fw_all_rot",
            titleRes = R.string.allow_360_screen_rotation,
            keywordsRes = R.string.search_kw_fw_all_rot,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            getSystemBool = { it.framework.allowAllRotations },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(allowAllRotations = v)) }
        ),
        SearchableFeature(
            id = "fw_rot_suggest",
            titleRes = R.string.rotation_suggestion_button_in_corner,
            keywordsRes = R.string.search_kw_fw_rot_suggest,
            targetPage = HyperGoSubPage.DISPLAY_SOUND
        ),
        SearchableFeature(
            id = "fw_adv_blur",
            titleRes = R.string.force_advanced_materials_everywhere,
            keywordsRes = R.string.search_kw_fw_adv_blur,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            getSystemBool = { it.framework.forceAdvancedTextureBlur },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(forceAdvancedTextureBlur = v)) }
        ),
        SearchableFeature(
            id = "fw_force_dark",
            titleRes = R.string.unlock_forced_dark_mode_allowlist,
            keywordsRes = R.string.search_kw_fw_force_dark,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            getSystemBool = { it.framework.unlockForceDarkWhitelist },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockForceDarkWhitelist = v)) }
        ),
        SearchableFeature(
            id = "set_never_sleep",
            titleRes = R.string.unlock_never_screen_timeout_option,
            keywordsRes = R.string.search_kw_set_never_sleep,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            getSystemBool = { it.settingsStorage.unlockNeverSleepOption },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockNeverSleepOption = v)) }
        ),
        SearchableFeature(
            id = "fw_vol_steps",
            titleRes = R.string.custom_media_volume_steps,
            keywordsRes = R.string.search_kw_fw_vol_steps,
            targetPage = HyperGoSubPage.DISPLAY_SOUND
        ),
        SearchableFeature(
            id = "fw_high_vol_warn",
            titleRes = R.string.disable_high_volume_warning,
            keywordsRes = R.string.search_kw_fw_high_vol_warn,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            getSystemBool = { it.framework.disableHighVolumeWarning },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableHighVolumeWarning = v)) }
        ),

        // BACKGROUND
        SearchableFeature(
            id = "fw_thermal",
            titleRes = R.string.remove_thermal_process_kills_and_frame,
            keywordsRes = R.string.search_kw_fw_thermal,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.framework.disableThermalKillAndLimit },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableThermalKillAndLimit = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_kill",
            titleRes = R.string.stop_automatic_background_kills,
            keywordsRes = R.string.search_kw_fw_bg_kill,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.framework.disableBackgroundAutoKill },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableBackgroundAutoKill = v)) }
        ),
        SearchableFeature(
            id = "fw_non_thermal_dim",
            titleRes = R.string.stop_non_thermal_screen_dimming,
            keywordsRes = R.string.search_kw_fw_non_thermal_dim,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.framework.disableNonThermalDimming },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableNonThermalDimming = v)) }
        ),
        SearchableFeature(
            id = "fw_nav_charge",
            titleRes = R.string.remove_navigation_charging_limit,
            keywordsRes = R.string.search_kw_fw_nav_charge,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.framework.unlockNavChargingCutoff },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockNavChargingCutoff = v)) }
        ),
        SearchableFeature(
            id = "background_disable_background_wake_up_chain_tracking",
            titleRes = R.string.disable_background_wake_up_chain_tracking,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.framework.disableWakePathTrack },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableWakePathTrack = v)) }
        ),
        SearchableFeature(
            id = "sec_low_bat_20",
            titleRes = R.string.hide_20_percent_low_battery_dialog,
            keywordsRes = R.string.search_kw_sec_low_bat_20,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.security.hideLowBattery20Dialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(hideLowBattery20Dialog = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_screen",
            titleRes = R.string.show_screen_usage_and_screen,
            keywordsRes = R.string.search_kw_sec_bat_screen,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.security.showBatteryScreenUsage },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryScreenUsage = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_hidden",
            titleRes = R.string.show_hidden_apps_and_system_usage,
            keywordsRes = R.string.search_kw_sec_bat_hidden,
            targetPage = HyperGoSubPage.BACKGROUND,
            getSystemBool = { it.security.showBatteryHiddenAndSystem },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryHiddenAndSystem = v)) }
        ),

        // WIRELESS_DEBUGGING
        SearchableFeature(
            id = "fw_adb_wifi_keep_alive",
            titleRes = R.string.keep_wireless_debugging_alive,
            keywordsRes = R.string.search_kw_fw_adb_wifi_keep_alive,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING,
            getSystemBool = { it.framework.adbWifiKeepAlive },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiKeepAlive = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_wifi_auto_boot",
            titleRes = R.string.start_wireless_debugging_on_boot,
            keywordsRes = R.string.search_kw_fw_adb_wifi_auto_boot,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING,
            getSystemBool = { it.framework.adbWifiAutoStartOnBoot },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiAutoStartOnBoot = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_fixed_port",
            titleRes = R.string.fixed_wireless_debugging_port_root,
            keywordsRes = R.string.search_kw_fw_adb_fixed_port,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),
        SearchableFeature(
            id = "wireless_debugging_custom_fixed_port",
            titleRes = R.string.custom_fixed_port,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),
        SearchableFeature(
            id = "fw_adb_wifi_static_ip",
            titleRes = R.string.static_ip_current_wifi_no_router,
            keywordsRes = R.string.search_kw_fw_adb_wifi_static_ip,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),

        // CALLS_MESSAGES
        SearchableFeature(
            id = "con_voip_all_rec",
            titleRes = R.string.unlock_voip_call_recording_all_apps,
            keywordsRes = R.string.search_kw_con_voip_all_rec,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.connectAudio.voipUnlockAllAppsRecording },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockAllAppsRecording = v)) }
        ),
        SearchableFeature(
            id = "tel_hide_crbt",
            titleRes = R.string.hide_video_ringback_tones_crbt,
            keywordsRes = R.string.search_kw_tel_hide_crbt,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.telecom.hideVideoCrbt },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(hideVideoCrbt = v)) }
        ),
        SearchableFeature(
            id = "tel_float_answer",
            titleRes = R.string.answer_from_banner_without_going_full,
            keywordsRes = R.string.search_kw_tel_float_answer,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.telecom.floatingAnswerNoFullScreen },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(floatingAnswerNoFullScreen = v)) }
        ),
        SearchableFeature(
            id = "tel_call_fwd_mmi",
            titleRes = R.string.allow_dialing_call_forwarding_mmi_codes,
            keywordsRes = R.string.search_kw_tel_call_fwd_mmi,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.telecom.allowCallForwardMmi },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(allowCallForwardMmi = v)) }
        ),
        SearchableFeature(
            id = "com_mms_otp",
            titleRes = R.string.copy_verification_codes_automatically,
            keywordsRes = R.string.search_kw_com_mms_otp,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.commModem.mmsAutoCopyOtp },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsAutoCopyOtp = v)) }
        ),
        SearchableFeature(
            id = "com_mms_fraud_tip",
            titleRes = R.string.hide_overseas_message_and_suspected_fraud,
            keywordsRes = R.string.search_kw_com_mms_fraud_tip,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            getSystemBool = { it.commModem.mmsDisableFraudTips },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsDisableFraudTips = v)) }
        ),

        // SIM_NFC
        SearchableFeature(
            id = "com_phone_menus",
            titleRes = R.string.unlock_hidden_network_types_and_nr,
            keywordsRes = R.string.search_kw_com_phone_menus,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.commModem.phoneUnlockNetworkMenus },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockNetworkMenus = v)) }
        ),
        SearchableFeature(
            id = "com_phone_vowifi",
            titleRes = R.string.unlock_smart_dual_sim_and_wifi,
            keywordsRes = R.string.search_kw_com_phone_vowifi,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.commModem.phoneUnlockSmartDualSimAndWlan },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockSmartDualSimAndWlan = v)) }
        ),
        SearchableFeature(
            id = "com_phone_dual_volte_data",
            titleRes = R.string.switch_data_automatically_during_volte_calls,
            keywordsRes = R.string.search_kw_com_phone_dual_volte_data,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.commModem.phoneDualSimVolteDataSwitch },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneDualSimVolteDataSwitch = v)) }
        ),
        SearchableFeature(
            id = "ssn_sim2_roam",
            titleRes = R.string.stop_sim_2_roaming_from_triggering,
            keywordsRes = R.string.search_kw_ssn_sim2_roam,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.shareSearchNfc.blockSim2RoamActivate },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(blockSim2RoamActivate = v)) }
        ),
        SearchableFeature(
            id = "ssn_nfc_screen_off",
            titleRes = R.string.use_nfc_with_screen_off,
            keywordsRes = R.string.search_kw_ssn_nfc_screen_off,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.shareSearchNfc.nfcScreenOffDetect },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcScreenOffDetect = v)) }
        ),
        SearchableFeature(
            id = "ssn_nfc_mute",
            titleRes = R.string.mute_nfc_tap_sound,
            keywordsRes = R.string.search_kw_ssn_nfc_mute,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.shareSearchNfc.nfcDisableTapSound },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcDisableTapSound = v)) }
        ),
        SearchableFeature(
            id = "ssn_tsm_auto_nfc",
            titleRes = R.string.turn_nfc_on_and_off,
            keywordsRes = R.string.search_kw_ssn_tsm_auto_nfc,
            targetPage = HyperGoSubPage.SIM_NFC,
            getSystemBool = { it.shareSearchNfc.tsmAutoToggleNfc },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(tsmAutoToggleNfc = v)) }
        ),

        // KEYBOARD
        SearchableFeature(
            id = "utl_ime_bar",
            titleRes = R.string.unlock_full_screen_keyboard_layout_third,
            keywordsRes = R.string.search_kw_utl_ime_bar,
            targetPage = HyperGoSubPage.KEYBOARD,
            getSystemBool = { it.utilitiesIme.imeUnlockFullScreenBar },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(imeUnlockFullScreenBar = v)) }
        ),
        SearchableFeature(
            id = "utl_phrase_clip",
            titleRes = R.string.remove_phrase_and_clipboard_limits,
            keywordsRes = R.string.search_kw_utl_phrase_clip,
            targetPage = HyperGoSubPage.KEYBOARD,
            getSystemBool = { it.utilitiesIme.phraseUnlockClipboardLimits },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(phraseUnlockClipboardLimits = v)) }
        ),

        // FILES_BACKUP
        SearchableFeature(
            id = "stg_android_data",
            titleRes = R.string.unlock_access_android_data_and_obb,
            keywordsRes = R.string.search_kw_stg_android_data,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            getSystemBool = { it.settingsStorage.unlockAndroidDataStorage },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockAndroidDataStorage = v)) }
        ),
        SearchableFeature(
            id = "stg_file_single_line",
            titleRes = R.string.single_line_file_names_and_long,
            keywordsRes = R.string.search_kw_stg_file_single_line,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            getSystemBool = { it.settingsStorage.fileExplorerSingleLineFolder },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(fileExplorerSingleLineFolder = v)) }
        ),
        SearchableFeature(
            id = "stg_photopicker",
            titleRes = R.string.bypass_system_photo_picker,
            keywordsRes = R.string.search_kw_stg_photopicker,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            getSystemBool = { it.settingsStorage.bypassPhotoPicker },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(bypassPhotoPicker = v)) }
        ),
        SearchableFeature(
            id = "utl_backup_huanji",
            titleRes = R.string.remove_app_limits_in_backup,
            keywordsRes = R.string.search_kw_utl_backup_huanji,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            getSystemBool = { it.utilitiesIme.backupAndHuanjiUnlockAll },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(backupAndHuanjiUnlockAll = v)) }
        ),
        SearchableFeature(
            id = "utl_cloud_totp",
            titleRes = R.string.complete_xiaomi_cloud_sync_list,
            keywordsRes = R.string.search_kw_utl_cloud_totp,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            getSystemBool = { it.utilitiesIme.cloudAndPasswordsUnlockSync },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(cloudAndPasswordsUnlockSync = v)) }
        ),

        // SHARE_SEARCH
        SearchableFeature(
            id = "ssn_share_xiaoai",
            titleRes = R.string.block_pinned_ask_xiaoai_rear_display,
            keywordsRes = R.string.search_kw_ssn_share_xiaoai,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareBlockPinnedXiaoaiAndPin },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareBlockPinnedXiaoaiAndPin = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_aosp",
            titleRes = R.string.use_clean_aosp_share_sheet,
            keywordsRes = R.string.search_kw_ssn_share_aosp,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareUseAospStyle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareUseAospStyle = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_pin_pkgs",
            titleRes = R.string.packages_pinned_in_share_sheet,
            keywordsRes = R.string.search_kw_ssn_share_pin_pkgs,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "share_search_packages_hidden_from_share_sheet",
            titleRes = R.string.packages_hidden_from_share_sheet,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_bing_google",
            titleRes = R.string.add_bing_and_google_search,
            keywordsRes = R.string.search_kw_ssn_search_bing_google,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.searchAddBingAndGoogle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(searchAddBingAndGoogle = v)) }
        ),
        SearchableFeature(
            id = "share_search_custom_search_engine_name",
            titleRes = R.string.custom_search_engine_name,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_custom",
            titleRes = R.string.custom_search_engine_url_template,
            keywordsRes = R.string.search_kw_ssn_search_custom,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),

        // SYSTEM_SETTINGS
        SearchableFeature(
            id = "set_entry",
            titleRes = R.string.show_hypergo_on_settings_home_page,
            keywordsRes = R.string.search_kw_set_entry,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            getSystemBool = { it.settingsStorage.injectSettingsEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(injectSettingsEntry = v)) }
        ),
        SearchableFeature(
            id = "system_settings_entry_title",
            titleRes = R.string.entry_title,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS
        ),
        SearchableFeature(
            id = "system_settings_entry_position",
            titleRes = R.string.entry_position,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS
        ),
        SearchableFeature(
            id = "set_wifi_pwd",
            titleRes = R.string.show_saved_wifi_passwords_in_plain,
            keywordsRes = R.string.search_kw_set_wifi_pwd,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            getSystemBool = { it.settingsStorage.showWifiPlaintextPassword },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(showWifiPlaintextPassword = v)) }
        ),
        SearchableFeature(
            id = "set_usb_nodialog",
            titleRes = R.string.usb_default_mode_without_dialog,
            keywordsRes = R.string.search_kw_set_usb_nodialog,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            getSystemBool = { it.settingsStorage.usbDefaultModeNoDialog },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(usbDefaultModeNoDialog = v)) }
        ),
        SearchableFeature(
            id = "set_google_debug",
            titleRes = R.string.restore_google_services_and_cellular_debug,
            keywordsRes = R.string.search_kw_set_google_debug,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            getSystemBool = { it.settingsStorage.restoreGoogleAndCellularDebugEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(restoreGoogleAndCellularDebugEntry = v)) }
        ),

        // SCOPE_HOT_RELOAD
        SearchableFeature(
            id = "eng_scope_hot",
            titleRes = R.string.allow_hot_reload_regular_app_scopes,
            keywordsRes = R.string.search_kw_eng_scope_hot,
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD
        ),

        // DIAGNOSTICS_LOGS
        SearchableFeature(
            id = "run_debug_log",
            titleRes = R.string.debug_log,
            keywordsRes = R.string.search_kw_run_debug_log,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),

        // ADVANCED_TOOLS
        SearchableFeature(
            id = "eng_diag",
            titleRes = R.string.enable_host_crash_fuse,
            keywordsRes = R.string.search_kw_eng_diag,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS,
            getSystemBool = { it.engineering.safeModeFuseEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(safeModeFuseEnabled = v)) }
        ),
        SearchableFeature(
            id = "diagnostics_logs_fuse_threshold",
            titleRes = R.string.fuse_threshold,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_dexkit_cache",
            titleRes = R.string.enable_cross_process_dexkit_disk_cache,
            keywordsRes = R.string.search_kw_eng_dexkit_cache,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS,
            getSystemBool = { it.engineering.dexKitCacheEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(dexKitCacheEnabled = v)) }
        ),
        SearchableFeature(
            id = "eng_dexkit_rebuild",
            titleRes = R.string.clear_and_rebuild_dexkit_cache,
            keywordsRes = R.string.search_kw_eng_dexkit_rebuild,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_native_home_probe",
            titleRes = R.string.view_full_launcher_native_probe_log,
            keywordsRes = R.string.search_kw_eng_native_home_probe,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_native_home_fuse_clear",
            titleRes = R.string.clear_launcher_native_fuse,
            keywordsRes = R.string.search_kw_eng_native_home_fuse_clear,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        )
    ) + iconSwitches()

    fun search(query: String, resources: Resources): List<SearchableFeature> {
        val tokens = foldForSearch(query).split(whitespace).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return allFeatures
            .mapNotNull { feature -> feature.rank(tokens, resources)?.let { feature to it } }
            .sortedBy { (_, rank) -> rank }
            .map { (feature, _) -> feature }
    }

    fun onPage(page: HyperGoSubPage): List<SearchableFeature> = allFeatures.filter { it.targetPage == page }

    fun byId(id: String): SearchableFeature? = allFeatures.firstOrNull { it.id == id }

    /** The switches that show or hide each icon in the status bar and in Control Center. */
    private fun iconSwitches(): List<SearchableFeature> =
        StatusBarCatalog.allIconSlots.map { icon ->
            SearchableFeature(
                id = "icon_status_bar_${icon.slot}",
                titleRes = icon.labelRes,
                targetPage = HyperGoSubPage.ICON_VISIBILITY,
                sectionRes = R.string.icon_place_status_bar,
                getStatusBarBool = { icon.slot !in it.hiddenStatusBarSlots },
                setStatusBarBool = { c, shown ->
                    c.copy(hiddenStatusBarSlots = if (shown) c.hiddenStatusBarSlots - icon.slot else c.hiddenStatusBarSlots + icon.slot)
                }
            )
        } + StatusBarCatalog.allIconSlots.map { icon ->
            SearchableFeature(
                id = "icon_control_center_${icon.slot}",
                titleRes = icon.labelRes,
                targetPage = HyperGoSubPage.ICON_VISIBILITY,
                sectionRes = R.string.icon_place_control_center,
                getStatusBarBool = { icon.slot !in it.hiddenControlCenterSlots },
                setStatusBarBool = { c, shown ->
                    c.copy(hiddenControlCenterSlots = if (shown) c.hiddenControlCenterSlots - icon.slot else c.hiddenControlCenterSlots + icon.slot)
                }
            )
        }
}
