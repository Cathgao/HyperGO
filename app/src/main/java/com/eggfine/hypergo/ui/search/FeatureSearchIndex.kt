package com.eggfine.hypergo.ui.search

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import java.text.Normalizer

/**
 * Searchable entry for global instant feature search across all 56 Pure HyperOS 4 scopes & 75 strategies.
 * `titleRes` is the same string resource as the row title inside `targetPage` so `openSubPageFromSearch`
 * can scroll to and highlight the matching item accurately. Boolean entries also expose inline toggles.
 */
data class SearchableFeature(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val groupLabelRes: Int,
    @StringRes val keywordsRes: Int,
    val targetPage: HyperGoSubPage,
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

    fun matches(query: String, resources: Resources): Boolean {
        val tokens = foldForSearch(query).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        val haystack = listOf(
            title(resources),
            resources.getString(groupLabelRes),
            resources.getString(keywordsRes)
        ).joinToString(" ").let(::foldForSearch)
        return tokens.all { haystack.contains(it) }
    }
}

private val combiningMarks = Regex("\\p{Mn}+")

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
        // === 1. 状态栏与超级岛：时钟与字体 ===
        SearchableFeature(
            id = "sb_row_scale",
            titleRes = R.string.row_size,
            groupLabelRes = R.string.row_size_and_position,
            keywordsRes = R.string.search_kw_sb_row_scale,
            targetPage = HyperGoSubPage.STATUSBAR_ROW
        ),
        SearchableFeature(
            id = "sb_row_offset_y",
            titleRes = R.string.row_vertical_position,
            groupLabelRes = R.string.row_size_and_position,
            keywordsRes = R.string.search_kw_sb_row_offset_y,
            targetPage = HyperGoSubPage.STATUSBAR_ROW
        ),
        SearchableFeature(
            id = "clock_en",
            titleRes = R.string.custom_status_bar_clock,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_en,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockEnabled },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = v) }
        ),
        SearchableFeature(
            id = "clock_sec",
            titleRes = R.string.show_seconds,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_sec,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockShowSeconds },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowSeconds = v) }
        ),
        SearchableFeature(
            id = "clock_zero",
            titleRes = R.string.leading_zero_hours,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_zero,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockLeadingZero },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockLeadingZero = v) }
        ),
        SearchableFeature(
            id = "clock_ampm",
            titleRes = R.string.show_am_pm,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_ampm,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockShowAmPm },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowAmPm = v) }
        ),
        SearchableFeature(
            id = "clock_geek",
            titleRes = R.string.advanced_mode,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_geek,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockGeekMode },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockGeekMode = v) }
        ),
        SearchableFeature(
            id = "clock_fix_color",
            titleRes = R.string.fix_light_dark_color_issues,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_fix_color,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockFixColor },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockFixColor = v) }
        ),
        SearchableFeature(
            id = "clock_size",
            titleRes = R.string.font_size,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_clock_size,
            targetPage = HyperGoSubPage.CLOCK_FONT
        ),
        SearchableFeature(
            id = "font_vf",
            titleRes = R.string.enable_variable_font,
            groupLabelRes = R.string.page_clock_font,
            keywordsRes = R.string.search_kw_font_vf,
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.fontEnabled },
            setStatusBarBool = { c, v -> c.copy(fontEnabled = v) }
        ),

        // === 1. 状态栏与超级岛：移动网络与 5G ===
        SearchableFeature(
            id = "mobile_5g_text",
            titleRes = R.string.custom_network_type_text,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_5g_text,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileCustomTypeEnabled },
            setStatusBarBool = { c, v -> c.copy(mobileCustomTypeEnabled = v) }
        ),
        SearchableFeature(
            id = "mobile_standalone",
            titleRes = R.string.standalone_network_type_icon,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_standalone,
            targetPage = HyperGoSubPage.MOBILE
        ),
        SearchableFeature(
            id = "mobile_swap",
            titleRes = R.string.move_network_type_right_signal,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_swap,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileSwapTypeSignal },
            setStatusBarBool = { c, v -> c.copy(mobileSwapTypeSignal = v) }
        ),
        SearchableFeature(
            id = "mobile_only_data_sim",
            titleRes = R.string.show_only_data_sim,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_only_data_sim,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileOnlyDataSim },
            setStatusBarBool = { c, v -> c.copy(mobileOnlyDataSim = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_type_wifi",
            titleRes = R.string.hide_network_type_on_wifi,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_hide_type_wifi,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideTypeOnWifi },
            setStatusBarBool = { c, v -> c.copy(mobileHideTypeOnWifi = v, stackedSignalHideOnWifi = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_act",
            titleRes = R.string.hide_data_activity_arrows,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_hide_act,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideActivity },
            setStatusBarBool = { c, v -> c.copy(mobileHideActivity = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_hd",
            titleRes = R.string.hide_hd_call_icon,
            groupLabelRes = R.string.mobile_network_and_5g,
            keywordsRes = R.string.search_kw_mobile_hide_hd,
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideHd },
            setStatusBarBool = { c, v -> c.copy(mobileHideHd = v) }
        ),

        // === 1. 状态栏与超级岛：双排信号、WLAN、电池、网速、排序、左移、常驻岛 ===
        SearchableFeature(
            id = "stacked_sig",
            titleRes = R.string.enable_stacked_signal_icon,
            groupLabelRes = R.string.stacked_signal_icon,
            keywordsRes = R.string.search_kw_stacked_sig,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalEnabled },
            setStatusBarBool = { c, v -> c.copy(stackedSignalEnabled = v) }
        ),
        SearchableFeature(
            id = "wifi_std",
            titleRes = R.string.wifi_standard_badge_5_6_7,
            groupLabelRes = R.string.wifi_icon,
            keywordsRes = R.string.search_kw_wifi_std,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_act",
            titleRes = R.string.hide_wifi_activity_arrows,
            groupLabelRes = R.string.wifi_icon,
            keywordsRes = R.string.search_kw_wifi_act,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiHideActivity },
            setStatusBarBool = { c, v -> c.copy(wifiHideActivity = v) }
        ),
        SearchableFeature(
            id = "wifi_swap_mobile",
            titleRes = R.string.swap_mobile_network_and_wifi_positions,
            groupLabelRes = R.string.wifi_icon,
            keywordsRes = R.string.search_kw_wifi_swap_mobile,
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiSwapMobile },
            setStatusBarBool = { c, v -> c.copy(wifiSwapMobile = v) }
        ),
        SearchableFeature(
            id = "wifi_custom",
            titleRes = R.string.custom_wifi_icon,
            groupLabelRes = R.string.wifi_icon,
            keywordsRes = R.string.search_kw_wifi_custom,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "bat_style",
            titleRes = R.string.status_bar_battery_style,
            groupLabelRes = R.string.battery,
            keywordsRes = R.string.search_kw_bat_style,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale",
            titleRes = R.string.battery_icon_size,
            groupLabelRes = R.string.battery,
            keywordsRes = R.string.search_kw_bat_icon_scale,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale_inside",
            titleRes = R.string.scale_inner_percentage_with_icon,
            groupLabelRes = R.string.battery,
            keywordsRes = R.string.search_kw_bat_icon_scale_inside,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryIconScaleWithInsideText },
            setStatusBarBool = { c, v -> c.copy(batteryIconScaleWithInsideText = v) }
        ),
        SearchableFeature(
            id = "bat_hide_chg",
            titleRes = R.string.hide_charging_bolt,
            groupLabelRes = R.string.battery,
            keywordsRes = R.string.search_kw_bat_hide_chg,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryHideChargingIcon },
            setStatusBarBool = { c, v -> c.copy(batteryHideChargingIcon = v) }
        ),
        SearchableFeature(
            id = "bat_detail",
            titleRes = R.string.show_live_battery_info_in_status,
            groupLabelRes = R.string.battery,
            keywordsRes = R.string.search_kw_bat_detail,
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryDetailEnabled },
            setStatusBarBool = { c, v -> c.copy(batteryDetailEnabled = v) }
        ),
        SearchableFeature(
            id = "netspeed_en",
            titleRes = R.string.custom_network_speed,
            groupLabelRes = R.string.network_speed,
            keywordsRes = R.string.search_kw_netspeed_en,
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedEnabled },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = v) }
        ),
        SearchableFeature(
            id = "netspeed_autohide",
            titleRes = R.string.hide_at_low_speed,
            groupLabelRes = R.string.network_speed,
            keywordsRes = R.string.search_kw_netspeed_autohide,
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedAutoHide },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = true, netSpeedAutoHide = v) }
        ),
        SearchableFeature(
            id = "notif_max_icons",
            titleRes = R.string.maximum_notification_icons,
            groupLabelRes = R.string.icon_visibility_and_order,
            keywordsRes = R.string.search_kw_notif_max_icons,
            targetPage = HyperGoSubPage.ICON_TUNER
        ),
        SearchableFeature(
            id = "icon_order",
            titleRes = R.string.enable_custom_icon_order,
            groupLabelRes = R.string.icon_visibility_and_order,
            keywordsRes = R.string.search_kw_icon_order,
            targetPage = HyperGoSubPage.ICON_TUNER,
            getStatusBarBool = { it.iconCustomOrderEnabled },
            setStatusBarBool = { c, v -> c.copy(iconCustomOrderEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_ignore_sys_hide",
            titleRes = R.string.ignore_system_icon_hiding,
            groupLabelRes = R.string.icon_visibility_and_order,
            keywordsRes = R.string.search_kw_icon_ignore_sys_hide,
            targetPage = HyperGoSubPage.ICON_TUNER,
            getStatusBarBool = { it.ignoreSysIconHide },
            setStatusBarBool = { c, v -> c.copy(ignoreSysIconHide = v) }
        ),
        SearchableFeature(
            id = "left_container",
            titleRes = R.string.enable_left_side_status_icon_area,
            groupLabelRes = R.string.left_side_and_combined_icons,
            keywordsRes = R.string.search_kw_left_container,
            targetPage = HyperGoSubPage.LEFT_COMPOUND,
            getStatusBarBool = { it.leftContainerEnabled },
            setStatusBarBool = { c, v -> c.copy(leftContainerEnabled = v) }
        ),
        SearchableFeature(
            id = "compound_icon",
            titleRes = R.string.merge_into_one_slot,
            groupLabelRes = R.string.left_side_and_combined_icons,
            keywordsRes = R.string.search_kw_compound_icon,
            targetPage = HyperGoSubPage.LEFT_COMPOUND,
            getStatusBarBool = { it.compoundIconEnabled },
            setStatusBarBool = { c, v -> c.copy(compoundIconEnabled = v) }
        ),
        SearchableFeature(
            id = "island_always_on",
            titleRes = R.string.keep_hyperisland_always,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_island_always_on,
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandAlwaysOn },
            setStatusBarBool = { c, v -> c.copy(islandAlwaysOn = v) }
        ),
        SearchableFeature(
            id = "island_wl",
            titleRes = R.string.unlock_hyperisland_focus_notification_allowlist,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_island_wl,
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandUnlockWhitelist },
            setStatusBarBool = { c, v -> c.copy(islandUnlockWhitelist = v) }
        ),
        SearchableFeature(
            id = "island_media_mw",
            titleRes = R.string.unlock_floating_windows_media_island,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_island_media_mw,
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandUnlockMediaMiniWindow },
            setStatusBarBool = { c, v -> c.copy(islandUnlockMediaMiniWindow = v) }
        ),
        SearchableFeature(
            id = "island_hide_toast",
            titleRes = R.string.hide_status_toasts,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_island_hide_toast,
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.hideStrongToast },
            setStatusBarBool = { c, v -> c.copy(hideStrongToast = v) }
        ),
        SearchableFeature(
            id = "sb_tap_gesture",
            titleRes = R.string.double_tap_empty_area,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_sb_tap_gesture,
            targetPage = HyperGoSubPage.ISLAND_GESTURE
        ),
        SearchableFeature(
            id = "sb_region_sampling",
            titleRes = R.string.adaptive_light_dark_sampling,
            groupLabelRes = R.string.always_on_hyperisland_and_gestures,
            keywordsRes = R.string.search_kw_sb_region_sampling,
            targetPage = HyperGoSubPage.ISLAND_GESTURE
        ),

        // === 1. 状态栏与超级岛：超级岛 4.0 与锁屏手电筒 ===
        SearchableFeature(
            id = "isl4_bridge_progress",
            titleRes = R.string.show_third_party_progress_and_live,
            groupLabelRes = R.string.hyperisland_4_0_and_lock_screen,
            keywordsRes = R.string.search_kw_isl4_bridge_progress,
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.bridgeProgressToIsland },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(bridgeProgressToIsland = v)) }
        ),
        SearchableFeature(
            id = "isl4_ai_focus",
            titleRes = R.string.unlock_focus_notifications_and_ai_summaries,
            groupLabelRes = R.string.hyperisland_4_0_and_lock_screen,
            keywordsRes = R.string.search_kw_isl4_ai_focus,
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.unlockAiNotifSummaryAndFocus },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(unlockAiNotifSummaryAndFocus = v)) }
        ),
        SearchableFeature(
            id = "isl4_gestures",
            titleRes = R.string.enhance_hyperisland_switching_and_gestures,
            groupLabelRes = R.string.hyperisland_4_0_and_lock_screen,
            keywordsRes = R.string.search_kw_isl4_gestures,
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.enhanceIslandGestures },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(enhanceIslandGestures = v)) }
        ),
        SearchableFeature(
            id = "isl4_flashlight_auto",
            titleRes = R.string.turn_on_flashlight_as_soon,
            groupLabelRes = R.string.hyperisland_4_0_and_lock_screen,
            keywordsRes = R.string.search_kw_isl4_flashlight_auto,
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.lockscreenFlashlightAutoOn },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(lockscreenFlashlightAutoOn = v)) }
        ),

        // === 2. 桌面、通知与控制中心：通知与控制中心 ===
        SearchableFeature(
            id = "ncc_auto_expand",
            titleRes = R.string.expand_notifications_automatically,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_auto_expand,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.autoExpandNotifications },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(autoExpandNotifications = v)) }
        ),
        SearchableFeature(
            id = "ncc_disable_fold",
            titleRes = R.string.dont_fold_unimportant_and_older_notifications,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_disable_fold,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.disableHistoryNotifFold },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(disableHistoryNotifFold = v)) }
        ),
        SearchableFeature(
            id = "ncc_pull_freeform",
            titleRes = R.string.pull_down_notifications_into_floating_window,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_pull_freeform,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.allowNotifPullDownFreeform },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(allowNotifPullDownFreeform = v)) }
        ),
        SearchableFeature(
            id = "ncc_max_count",
            titleRes = R.string.remove_notification_count_limits,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_max_count,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.unlockNotifMaxCount },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(unlockNotifMaxCount = v)) }
        ),
        SearchableFeature(
            id = "ncc_mute_screen_on",
            titleRes = R.string.mute_notifications_while_using_phone,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_mute_screen_on,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.muteNotifWhenScreenOn },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(muteNotifWhenScreenOn = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_edit",
            titleRes = R.string.hide_edit_button_in_control_center,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_edit,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideEditButton },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccHideEditButton = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_carrier",
            titleRes = R.string.hide_carrier_name_in_control_center,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_carrier,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideCarrierLabels },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccHideCarrierLabels = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_tile_cols",
            titleRes = R.string.tiles_per_row,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_tile_cols,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "ncc_cc_bright_vol_pct",
            titleRes = R.string.show_brightness_and_volume_percentages,
            groupLabelRes = R.string.notifications_and_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_bright_vol_pct,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccShowBrightnessAndVolumePct },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccShowBrightnessAndVolumePct = v)) }
        ),

        // === 2. 桌面、通知与控制中心：手势与最近任务 ===
        SearchableFeature(
            id = "nav_hide_bar",
            titleRes = R.string.hide_bottom_gesture_bar,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_hide_bar,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_hide_freeform_bar",
            titleRes = R.string.hide_floating_window_gesture_bar,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_hide_freeform_bar,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideFreeformGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideFreeformGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_bar_height_dp",
            titleRes = R.string.custom_navigation_bar_height,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_bar_height_dp,
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_custom_size",
            titleRes = R.string.custom_gesture_bar_size_and_opacity,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_custom_size,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customGestureBarSize },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarSize = v)) }
        ),
        SearchableFeature(
            id = "nav_custom_color",
            titleRes = R.string.custom_gesture_bar_colors,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_custom_color,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customGestureBarColorEnabled },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarColorEnabled = v)) }
        ),
        SearchableFeature(
            id = "nav_edge_back_land",
            titleRes = R.string.disable_edge_back_in_landscape_full,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_edge_back_land,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.disableEdgeBackInLandscape },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableEdgeBackInLandscape = v)) }
        ),
        SearchableFeature(
            id = "nav_fix_pred_back",
            titleRes = R.string.fix_predictive_back_triggering_too_early,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_fix_pred_back,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.fixPredictiveBackTravel },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(fixPredictiveBackTravel = v)) }
        ),
        SearchableFeature(
            id = "nav_back_haptic",
            titleRes = R.string.back_gesture_haptics,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_back_haptic,
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_custom_back_zone",
            titleRes = R.string.custom_back_gesture_area,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_custom_back_zone,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customBackGestureZone },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customBackGestureZone = v)) }
        ),
        SearchableFeature(
            id = "nav_snapshot_mask",
            titleRes = R.string.remove_privacy_mask_on_recents_cards,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_snapshot_mask,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.disableTaskSnapshotMask },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableTaskSnapshotMask = v)) }
        ),
        SearchableFeature(
            id = "nav_hidden_recents",
            titleRes = R.string.hide_recents_cards_selected_apps,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_hidden_recents,
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_hide_recents_clear",
            titleRes = R.string.hide_clear_all_button_in_recents,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_hide_recents_clear,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideRecentsClearButton },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideRecentsClearButton = v)) }
        ),
        SearchableFeature(
            id = "nav_zero_dex_native",
            titleRes = R.string.enable_zero_dex_launcher_native_hook,
            groupLabelRes = R.string.gestures_and_recents,
            keywordsRes = R.string.search_kw_nav_zero_dex_native,
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.enableZeroDexNativeHomePatch },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(enableZeroDexNativeHomePatch = v)) }
        ),

        // === 2. 桌面、通知与控制中心：妙享背屏与负一屏 ===
        SearchableFeature(
            id = "sub_unlock_apps",
            titleRes = R.string.unlock_rear_display_app_allowlist,
            groupLabelRes = R.string.rear_display_and_app_vault,
            keywordsRes = R.string.search_kw_sub_unlock_apps,
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.unlockAllAppsAndPin },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(unlockAllAppsAndPin = v)) }
        ),
        SearchableFeature(
            id = "sub_live_board",
            titleRes = R.string.unlock_live_rear_dashboard_and_lyrics,
            groupLabelRes = R.string.rear_display_and_app_vault,
            keywordsRes = R.string.search_kw_sub_live_board,
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.enableLiveBoardAndLyric },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(enableLiveBoardAndLyric = v)) }
        ),
        SearchableFeature(
            id = "sub_timeout",
            titleRes = R.string.custom_rear_display_timeout_seconds,
            groupLabelRes = R.string.rear_display_and_app_vault,
            keywordsRes = R.string.search_kw_sub_timeout,
            targetPage = HyperGoSubPage.SUB_SCREEN
        ),
        SearchableFeature(
            id = "sub_pa_widgets",
            titleRes = R.string.remove_app_vault_widget_limit,
            groupLabelRes = R.string.rear_display_and_app_vault,
            keywordsRes = R.string.search_kw_sub_pa_widgets,
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.paUnlockUnlimitedWidgets },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(paUnlockUnlimitedWidgets = v)) }
        ),

        // === 3. 澎湃 AI 与跨端互联：澎湃 AI 与传送门 ===
        SearchableFeature(
            id = "hai_recognize_bl",
            titleRes = R.string.remove_xiaoai_screen_recognition_blocklist,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_recognize_bl,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockRecognizeBlacklist },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockRecognizeBlacklist = v)) }
        ),
        SearchableFeature(
            id = "hai_writing_memory",
            titleRes = R.string.open_ai_writing_and_device_memory,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_writing_memory,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockGlobalAiWritingAndMemory },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockGlobalAiWritingAndMemory = v)) }
        ),
        SearchableFeature(
            id = "hai_voice_offline",
            titleRes = R.string.allow_recording_wake_word_offline,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_voice_offline,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.voiceTriggerOfflineEnroll },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(voiceTriggerOfflineEnroll = v)) }
        ),
        SearchableFeature(
            id = "hai_no_watermark",
            titleRes = R.string.remove_hyperai_and_beta_watermarks,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_no_watermark,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.removeAllAiWatermarks },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(removeAllAiWatermarks = v)) }
        ),
        SearchableFeature(
            id = "hai_any_browser",
            titleRes = R.string.use_any_browser_ai_search,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_any_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.openAiLinksInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(openAiLinksInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_portal_browser",
            titleRes = R.string.open_taplus_links_in_any_browser,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_portal_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.portalOpenInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(portalOpenInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_aivs_folder",
            titleRes = R.string.redirect_aivs_cache_folder,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_aivs_folder,
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.redirectAivsFolder },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(redirectAivsFolder = v)) }
        ),
        SearchableFeature(
            id = "hai_xiaoai_search_url",
            titleRes = R.string.super_xiaoai_custom_search_url,
            groupLabelRes = R.string.page_hyperai_taplus,
            keywordsRes = R.string.search_kw_hai_xiaoai_search_url,
            targetPage = HyperGoSubPage.HYPER_AI
        ),

        // === 3. 澎湃 AI 与跨端互联：蓝牙、CarWith、HyperConnect ===
        SearchableFeature(
            id = "con_bt_island",
            titleRes = R.string.unlock_bluetooth_pairing_pop_up_allowlist,
            groupLabelRes = R.string.bluetooth_and_audio,
            keywordsRes = R.string.search_kw_con_bt_island,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockIslandPopupWhitelist },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockIslandPopupWhitelist = v)) }
        ),
        SearchableFeature(
            id = "con_bt_airpods",
            titleRes = R.string.better_airpods_battery_and_announcements,
            groupLabelRes = R.string.bluetooth_and_audio,
            keywordsRes = R.string.search_kw_con_bt_airpods,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btEnhanceAirPodsAndHeadset },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btEnhanceAirPodsAndHeadset = v)) }
        ),
        SearchableFeature(
            id = "con_bt_auracast",
            titleRes = R.string.unlock_auracast_broadcast_audio,
            groupLabelRes = R.string.bluetooth_and_audio,
            keywordsRes = R.string.search_kw_con_bt_auracast,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockAuracast },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockAuracast = v)) }
        ),
        SearchableFeature(
            id = "con_bt_dist_audio",
            titleRes = R.string.bluetooth_mic_and_cross_device_audio,
            groupLabelRes = R.string.bluetooth_and_audio,
            keywordsRes = R.string.search_kw_con_bt_dist_audio,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.voipUnlockBtAndDistAudio },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockBtAndDistAudio = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_apps",
            titleRes = R.string.unlock_in_car_app_allowlist,
            groupLabelRes = R.string.carwith,
            keywordsRes = R.string.search_kw_con_carwith_apps,
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithUnlockAllApps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_model",
            titleRes = R.string.bypass_car_model_blocklist_and_cloud,
            groupLabelRes = R.string.carwith,
            keywordsRes = R.string.search_kw_con_carwith_model,
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithBypassModelAndCloud },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithBypassModelAndCloud = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_fps",
            titleRes = R.string.unlock_high_resolution_and_frame_rate,
            groupLabelRes = R.string.carwith,
            keywordsRes = R.string.search_kw_con_carwith_fps,
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithUnlockResAndFps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockResAndFps = v)) }
        ),
        SearchableFeature(
            id = "con_hc_apple_watch",
            titleRes = R.string.unlock_apple_watch_notification_allowlist,
            groupLabelRes = R.string.hyperconnect,
            keywordsRes = R.string.search_kw_con_hc_apple_watch,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockAppleWatchNotifFilter },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockAppleWatchNotifFilter = v)) }
        ),
        SearchableFeature(
            id = "con_hc_apple_relay",
            titleRes = R.string.better_apple_call_relay_and_ai,
            groupLabelRes = R.string.hyperconnect,
            keywordsRes = R.string.search_kw_con_hc_apple_relay,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcEnhanceAppleRelayAndAiSummary },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcEnhanceAppleRelayAndAiSummary = v)) }
        ),
        SearchableFeature(
            id = "con_hc_mirror",
            titleRes = R.string.unlock_screen_handoff_and_pc_clipboard,
            groupLabelRes = R.string.hyperconnect,
            keywordsRes = R.string.search_kw_con_hc_mirror,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockMirrorCastAndClipboard },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockMirrorCastAndClipboard = v)) }
        ),
        SearchableFeature(
            id = "con_hc_lebo",
            titleRes = R.string.block_lebo_casting_junk_folder,
            groupLabelRes = R.string.hyperconnect,
            keywordsRes = R.string.search_kw_con_hc_lebo,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcBlockLeboJunkFiles },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcBlockLeboJunkFiles = v)) }
        ),

        // === 4. 应用净化与下载 ===
        SearchableFeature(
            id = "pkg_ads",
            titleRes = R.string.block_ads_and_recommendations_on_install,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_ads,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableAdsAndRecommend },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableAdsAndRecommend = v)) }
        ),
        SearchableFeature(
            id = "pkg_ext_info",
            titleRes = R.string.show_full_app_info_on_install,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_ext_info,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.showExtendedApkInfo },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(showExtendedApkInfo = v)) }
        ),
        SearchableFeature(
            id = "pkg_safe",
            titleRes = R.string.turn_off_pure_mode_and_risk,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_safe,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableRiskAndSafeMode },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableRiskAndSafeMode = v)) }
        ),
        SearchableFeature(
            id = "pkg_count_limit",
            titleRes = R.string.remove_frequent_install_limit,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_count_limit,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableInstallCountLimit },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableInstallCountLimit = v)) }
        ),
        SearchableFeature(
            id = "pkg_cloud_scan",
            titleRes = R.string.skip_cloud_security_scan,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_cloud_scan,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableCloudVirusScan },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableCloudVirusScan = v)) }
        ),
        SearchableFeature(
            id = "pkg_offline",
            titleRes = R.string.fast_install_by_faking_offline,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_offline,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.pretendOfflineInstall },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(pretendOfflineInstall = v)) }
        ),
        SearchableFeature(
            id = "pkg_spoof_source",
            titleRes = R.string.custom_installer_package_name,
            groupLabelRes = R.string.package_installer,
            keywordsRes = R.string.search_kw_pkg_spoof_source,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER
        ),
        SearchableFeature(
            id = "mkt_splash",
            titleRes = R.string.skip_splash_ads,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_splash,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.skipSplashAd },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(skipSplashAd = v)) }
        ),
        SearchableFeature(
            id = "mkt_ads",
            titleRes = R.string.clean_up_search_and_recommendation_ads,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_ads,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockPageAndSearchAds },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockPageAndSearchAds = v)) }
        ),
        SearchableFeature(
            id = "mkt_upd_dialog",
            titleRes = R.string.block_update_pop_ups_and_auto,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_upd_dialog,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockUpdateDialog },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "mkt_hide_sec",
            titleRes = R.string.hide_app_security_check,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_hide_sec,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hideAppSecurityCheck },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(hideAppSecurityCheck = v)) }
        ),
        SearchableFeature(
            id = "mkt_bg_monitor",
            titleRes = R.string.stop_background_install_uninstall_monitoring,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_bg_monitor,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockBgAppMonitor },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockBgAppMonitor = v)) }
        ),
        SearchableFeature(
            id = "mkt_blur",
            titleRes = R.string.force_bottom_bar_blur,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_blur,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.forceBottomBarBlur },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(forceBottomBarBlur = v)) }
        ),
        SearchableFeature(
            id = "mkt_spoof_device",
            titleRes = R.string.app_store_device_spoofing,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_spoof_device,
            targetPage = HyperGoSubPage.MARKET
        ),
        SearchableFeature(
            id = "mkt_tab_shortplay",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.short_dramas,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_tab_shortplay,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("shortplay") },
            setSystemBool = { c, v -> toggleMarketTab(c, "shortplay", v) }
        ),
        SearchableFeature(
            id = "mkt_tab_game",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.games,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_tab_game,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("game") },
            setSystemBool = { c, v -> toggleMarketTab(c, "game", v) }
        ),
        SearchableFeature(
            id = "mkt_tab_agent",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.ai_agents,
            groupLabelRes = R.string.page_app_store,
            keywordsRes = R.string.search_kw_mkt_tab_agent,
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("agent") },
            setSystemBool = { c, v -> toggleMarketTab(c, "agent", v) }
        ),
        SearchableFeature(
            id = "upd_ota",
            titleRes = R.string.disable_ota_validation_local_packages,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_ota,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.disableOtaValidate },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(disableOtaValidate = v)) }
        ),
        SearchableFeature(
            id = "upd_block",
            titleRes = R.string.block_new_version_pop_ups,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_block,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockAutoUpdateDialog },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockAutoUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "upd_sota",
            titleRes = R.string.block_silent_sota_component_updates,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_sota,
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockSotaUpdates },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockSotaUpdates = v)) }
        ),
        SearchableFeature(
            id = "upd_sota_filter",
            titleRes = R.string.filter_sota_by_package_name,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_sota_filter,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_mod_device",
            titleRes = R.string.spoof_device_codename_mod_device,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_mod_device,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_android",
            titleRes = R.string.spoof_android_version,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_spoof_android,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_os",
            titleRes = R.string.spoof_hyperos_xms_version,
            groupLabelRes = R.string.page_system_update,
            keywordsRes = R.string.search_kw_upd_spoof_os,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "dl_block_xldir",
            titleRes = R.string.block_xldownload_folder,
            groupLabelRes = R.string.page_downloads,
            keywordsRes = R.string.search_kw_dl_block_xldir,
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.blockXlDownloadDir },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(blockXlDownloadDir = v)) }
        ),
        SearchableFeature(
            id = "dl_hide_xunlei",
            titleRes = R.string.hide_xunlei_branding,
            groupLabelRes = R.string.page_downloads,
            keywordsRes = R.string.search_kw_dl_hide_xunlei,
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.hideXunleiBrand },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(hideXunleiBrand = v)) }
        ),
        SearchableFeature(
            id = "dl_full_url",
            titleRes = R.string.always_show_full_download_link,
            groupLabelRes = R.string.page_downloads,
            keywordsRes = R.string.search_kw_dl_full_url,
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.showFullDownloadUrl },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(showFullDownloadUrl = v)) }
        ),
        SearchableFeature(
            id = "brw_splash_ads",
            titleRes = R.string.skip_splash_screen_and_block_ads,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_splash_ads,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "brw_block_upd",
            titleRes = R.string.disable_in_app_update_checks,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_block_upd,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.blockUpdateCheck },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(blockUpdateCheck = v)) }
        ),
        SearchableFeature(
            id = "brw_simple_header",
            titleRes = R.string.hide_simple_home_page_header,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_simple_header,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.hideSimpleHomeHeader },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(hideSimpleHomeHeader = v)) }
        ),
        SearchableFeature(
            id = "brw_search_sel",
            titleRes = R.string.restore_search_picks_switch,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_search_sel,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.restoreSearchSelection },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(restoreSearchSelection = v)) }
        ),
        SearchableFeature(
            id = "brw_client_hints",
            titleRes = R.string.sync_client_hints_when_switching_ua,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_client_hints,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.syncClientHintsUa },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(syncClientHintsUa = v)) }
        ),
        SearchableFeature(
            id = "brw_back_blacklist",
            titleRes = R.string.fix_back_button_and_disable_url,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_back_blacklist,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.fixBackKeyAndDisableBlacklist },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(fixBackKeyAndDisableBlacklist = v)) }
        ),
        SearchableFeature(
            id = "brw_debug_pre",
            titleRes = R.string.enable_legacy_debug_and_staging_menu,
            groupLabelRes = R.string.xiaomi_browser,
            keywordsRes = R.string.search_kw_brw_debug_pre,
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.enableDebugAndPreRelease },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(enableDebugAndPreRelease = v)) }
        ),
        SearchableFeature(
            id = "thm_splash_ads",
            titleRes = R.string.skip_splash_screen_and_remove_themes,
            groupLabelRes = R.string.themes,
            keywordsRes = R.string.search_kw_thm_splash_ads,
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "thm_guest_limit",
            titleRes = R.string.remove_free_download_limit_when_signed,
            groupLabelRes = R.string.themes,
            keywordsRes = R.string.search_kw_thm_guest_limit,
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.unlockFreeAndGuestLimit },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockFreeAndGuestLimit = v)) }
        ),
        SearchableFeature(
            id = "thm_local_import",
            titleRes = R.string.restore_local_theme_import_button,
            groupLabelRes = R.string.themes,
            keywordsRes = R.string.search_kw_thm_local_import,
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.restoreLocalThemeImport },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(restoreLocalThemeImport = v)) }
        ),
        SearchableFeature(
            id = "thm_ai_wallpaper",
            titleRes = R.string.unlock_ai_wallpaper_creation,
            groupLabelRes = R.string.themes,
            keywordsRes = R.string.search_kw_thm_ai_wallpaper,
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.unlockAiWallpaperEntry },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockAiWallpaperEntry = v)) }
        ),
        SearchableFeature(
            id = "thm_old_ver",
            titleRes = R.string.support_legacy_theme_packages,
            groupLabelRes = R.string.themes,
            keywordsRes = R.string.search_kw_thm_old_ver,
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.bypassOldThemeVersionCheck },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(bypassOldThemeVersionCheck = v)) }
        ),

        // === 5. 通信、隐私与安全：通话与 VoIP 录音 ===
        SearchableFeature(
            id = "con_voip_all_rec",
            titleRes = R.string.unlock_voip_call_recording_all_apps,
            groupLabelRes = R.string.calls_and_voip_recording,
            keywordsRes = R.string.search_kw_con_voip_all_rec,
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.connectAudio.voipUnlockAllAppsRecording },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockAllAppsRecording = v)) }
        ),
        SearchableFeature(
            id = "tel_hide_crbt",
            titleRes = R.string.hide_video_ringback_tones_crbt,
            groupLabelRes = R.string.calls_and_voip_recording,
            keywordsRes = R.string.search_kw_tel_hide_crbt,
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.hideVideoCrbt },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(hideVideoCrbt = v)) }
        ),
        SearchableFeature(
            id = "tel_float_answer",
            titleRes = R.string.answer_from_banner_without_going_full,
            groupLabelRes = R.string.calls_and_voip_recording,
            keywordsRes = R.string.search_kw_tel_float_answer,
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.floatingAnswerNoFullScreen },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(floatingAnswerNoFullScreen = v)) }
        ),
        SearchableFeature(
            id = "tel_call_fwd_mmi",
            titleRes = R.string.allow_dialing_call_forwarding_mmi_codes,
            groupLabelRes = R.string.calls_and_voip_recording,
            keywordsRes = R.string.search_kw_tel_call_fwd_mmi,
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.allowCallForwardMmi },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(allowCallForwardMmi = v)) }
        ),

        // === 5. 通信、隐私与安全：短信与通讯录 + 基带与双卡网络 ===
        SearchableFeature(
            id = "com_mms_ads",
            titleRes = R.string.block_promo_cards_and_bottom_menu,
            groupLabelRes = R.string.messages_and_contacts,
            keywordsRes = R.string.search_kw_com_mms_ads,
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsBlockAdsAndButtons },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsBlockAdsAndButtons = v)) }
        ),
        SearchableFeature(
            id = "com_mms_otp",
            titleRes = R.string.copy_verification_codes_automatically,
            groupLabelRes = R.string.messages_and_contacts,
            keywordsRes = R.string.search_kw_com_mms_otp,
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsAutoCopyOtp },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsAutoCopyOtp = v)) }
        ),
        SearchableFeature(
            id = "com_mms_fraud_tip",
            titleRes = R.string.hide_overseas_message_and_suspected_fraud,
            groupLabelRes = R.string.messages_and_contacts,
            keywordsRes = R.string.search_kw_com_mms_fraud_tip,
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsDisableFraudTips },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsDisableFraudTips = v)) }
        ),
        SearchableFeature(
            id = "com_contacts_ads",
            titleRes = R.string.block_carrier_store_ads_in_contacts,
            groupLabelRes = R.string.messages_and_contacts,
            keywordsRes = R.string.search_kw_com_contacts_ads,
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.contactsBlockAds },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(contactsBlockAds = v)) }
        ),
        SearchableFeature(
            id = "com_phone_menus",
            titleRes = R.string.unlock_hidden_network_types_and_nr,
            groupLabelRes = R.string.modem_and_dual_sim,
            keywordsRes = R.string.search_kw_com_phone_menus,
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneUnlockNetworkMenus },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockNetworkMenus = v)) }
        ),
        SearchableFeature(
            id = "com_phone_vowifi",
            titleRes = R.string.unlock_smart_dual_sim_and_wifi,
            groupLabelRes = R.string.modem_and_dual_sim,
            keywordsRes = R.string.search_kw_com_phone_vowifi,
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneUnlockSmartDualSimAndWlan },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockSmartDualSimAndWlan = v)) }
        ),
        SearchableFeature(
            id = "com_phone_dual_volte_data",
            titleRes = R.string.switch_data_automatically_during_volte_calls,
            groupLabelRes = R.string.modem_and_dual_sim,
            keywordsRes = R.string.search_kw_com_phone_dual_volte_data,
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneDualSimVolteDataSwitch },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneDualSimVolteDataSwitch = v)) }
        ),

        // === 5. 通信、隐私与安全：云控反诈与遥测 + 手机管家增强 ===
        SearchableFeature(
            id = "sec_xsof_db",
            titleRes = R.string.block_writes_anti_fraud_database,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_xsof_db,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockXsofFraudDb },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofFraudDb = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_monitor",
            titleRes = R.string.disable_screenshot_call_and_screen_recording,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_xsof_monitor,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockXsofSensorMonitor },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofSensorMonitor = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_query",
            titleRes = R.string.reject_external_xsof_risk_queries,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_xsof_query,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.denyXsofExternalQuery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(denyXsofExternalQuery = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_upload",
            titleRes = R.string.block_silent_uploads_apks_and_app,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_guard_upload,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockGuardApkUpload },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardApkUpload = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_push",
            titleRes = R.string.block_remote_push_commands_and_environment,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_guard_push,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockGuardPushAndRootReport },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardPushAndRootReport = v)) }
        ),
        SearchableFeature(
            id = "sec_joyose",
            titleRes = R.string.disable_joyose_cloud_control_and_scheduled,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_joyose,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockJoyoseCloudControl },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockJoyoseCloudControl = v)) }
        ),
        SearchableFeature(
            id = "sec_mitrust",
            titleRes = R.string.block_mitrustservice_status_reports,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_mitrust,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockMiTrustDeviceStatus },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiTrustDeviceStatus = v)) }
        ),
        SearchableFeature(
            id = "sec_analytics",
            titleRes = R.string.block_xiaomi_analytics_and_onetrack_telemetry,
            groupLabelRes = R.string.cloud_control_anti_fraud_and_telemetry,
            keywordsRes = R.string.search_kw_sec_analytics,
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockMiuiAnalytics },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiuiAnalytics = v)) }
        ),
        SearchableFeature(
            id = "sec_countdown",
            titleRes = R.string.skip_5_s_10_s_high,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_countdown,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.skipHighRiskCountdown },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipHighRiskCountdown = v)) }
        ),
        SearchableFeature(
            id = "sec_usb_a11y",
            titleRes = R.string.skip_usb_install_blocking_and_accessibility,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_usb_a11y,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.bypassUsbInstallAndA11yGuard },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(bypassUsbInstallAndA11yGuard = v)) }
        ),
        SearchableFeature(
            id = "sec_chain_dialog",
            titleRes = R.string.block_app_launch_confirmation_dialogs,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_chain_dialog,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.removeChainLaunchDialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeChainLaunchDialog = v)) }
        ),
        SearchableFeature(
            id = "sec_malware_notif",
            titleRes = R.string.block_malicious_app_found_notifications,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_malware_notif,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.blockMalwareAppNotification },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMalwareAppNotification = v)) }
        ),
        SearchableFeature(
            id = "sec_report_btn",
            titleRes = R.string.remove_report_button_from_app_info,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_report_btn,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.removeAppInfoReportButton },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeAppInfoReportButton = v)) }
        ),
        SearchableFeature(
            id = "sec_score_100",
            titleRes = R.string.lock_security_score_at_100,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_score_100,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.lockSecurityScore100 },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(lockSecurityScore100 = v)) }
        ),
        SearchableFeature(
            id = "sec_clean_home",
            titleRes = R.string.clean_up_home_page_cards,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_clean_home,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.cleanSecurityHomeCards },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSecurityHomeCards = v)) }
        ),
        SearchableFeature(
            id = "sec_skip_splash",
            titleRes = R.string.skip_security_splash_screen,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_skip_splash,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.skipSecuritySplash },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipSecuritySplash = v)) }
        ),
        SearchableFeature(
            id = "sec_sidebar_toolbox",
            titleRes = R.string.clean_up_sidebar_game_and_video,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_sidebar_toolbox,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.cleanSidebarGameVideoToolbox },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSidebarGameVideoToolbox = v)) }
        ),
        SearchableFeature(
            id = "sec_app_info_geek",
            titleRes = R.string.advanced_app_info_and_tap_launch,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_app_info_geek,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.enhanceAppInfoGeekDetails },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(enhanceAppInfoGeekDetails = v)) }
        ),
        SearchableFeature(
            id = "sec_sys_app_net",
            titleRes = R.string.network_and_power_control_system_apps,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_sys_app_net,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.unlockSystemAppNetworkAndBattery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockSystemAppNetworkAndBattery = v)) }
        ),
        SearchableFeature(
            id = "sec_bubble_wl",
            titleRes = R.string.unlock_bubble_notification_allowlist,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_bubble_wl,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.unlockBubbleWhitelist },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockBubbleWhitelist = v)) }
        ),
        SearchableFeature(
            id = "sec_applock_pin",
            titleRes = R.string.shuffle_app_lock_keypad,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_applock_pin,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.appLockShufflePin },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(appLockShufflePin = v)) }
        ),
        SearchableFeature(
            id = "sec_low_bat_20",
            titleRes = R.string.hide_20_percent_low_battery_dialog,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_low_bat_20,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.hideLowBattery20Dialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(hideLowBattery20Dialog = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_screen",
            titleRes = R.string.show_screen_usage_and_screen,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_bat_screen,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.showBatteryScreenUsage },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryScreenUsage = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_hidden",
            titleRes = R.string.show_hidden_apps_and_system_usage,
            groupLabelRes = R.string.page_security_app,
            keywordsRes = R.string.search_kw_sec_bat_hidden,
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.showBatteryHiddenAndSystem },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryHiddenAndSystem = v)) }
        ),

        // === 6. 系统框架与极客工具 ===
        SearchableFeature(
            id = "fw_corepatch_digest",
            titleRes = R.string.disable_apk_digest_verification,
            groupLabelRes = R.string.corepatch_and_app_installation,
            keywordsRes = R.string.search_kw_fw_corepatch_digest,
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchDisableDigestVerify },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchDisableDigestVerify = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_downgrade",
            titleRes = R.string.allow_downgrade_installs,
            groupLabelRes = R.string.corepatch_and_app_installation,
            keywordsRes = R.string.search_kw_fw_corepatch_downgrade,
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchAllowDowngrade },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowDowngrade = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_sign",
            titleRes = R.string.allow_installs_with_different_signature,
            groupLabelRes = R.string.corepatch_and_app_installation,
            keywordsRes = R.string.search_kw_fw_corepatch_sign,
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchAllowMismatchedSign },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowMismatchedSign = v)) }
        ),
        SearchableFeature(
            id = "fw_native_installer",
            titleRes = R.string.use_native_android_installer,
            groupLabelRes = R.string.corepatch_and_app_installation,
            keywordsRes = R.string.search_kw_fw_native_installer,
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.useNativePackageInstaller },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(useNativePackageInstaller = v)) }
        ),
        SearchableFeature(
            id = "fw_flag_secure",
            titleRes = R.string.allow_screenshots_and_recording_on_protected,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_flag_secure,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableFlagSecure },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableFlagSecure = v)) }
        ),
        SearchableFeature(
            id = "fw_strong_auth",
            titleRes = R.string.disable_72_hour_lock_screen_password,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_strong_auth,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableStrongAuthTimeout },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableStrongAuthTimeout = v)) }
        ),
        SearchableFeature(
            id = "fw_stop_force_store",
            titleRes = R.string.stop_forced_jumps_xiaomi_app_store,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_stop_force_store,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.stopForceMiStoreAndDownload },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(stopForceMiStoreAndDownload = v)) }
        ),
        SearchableFeature(
            id = "fw_all_rot",
            titleRes = R.string.allow_360_screen_rotation,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_all_rot,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.allowAllRotations },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(allowAllRotations = v)) }
        ),
        SearchableFeature(
            id = "fw_rot_suggest",
            titleRes = R.string.rotation_suggestion_button_in_corner,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_rot_suggest,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY
        ),
        SearchableFeature(
            id = "fw_adv_blur",
            titleRes = R.string.force_advanced_materials_everywhere,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_adv_blur,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.forceAdvancedTextureBlur },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(forceAdvancedTextureBlur = v)) }
        ),
        SearchableFeature(
            id = "fw_force_dark",
            titleRes = R.string.unlock_forced_dark_mode_allowlist,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_force_dark,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.unlockForceDarkWhitelist },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockForceDarkWhitelist = v)) }
        ),
        SearchableFeature(
            id = "fw_vol_steps",
            titleRes = R.string.custom_media_volume_steps,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_vol_steps,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY
        ),
        SearchableFeature(
            id = "fw_high_vol_warn",
            titleRes = R.string.disable_high_volume_warning,
            groupLabelRes = R.string.display_and_security_limits,
            keywordsRes = R.string.search_kw_fw_high_vol_warn,
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableHighVolumeWarning },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableHighVolumeWarning = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_wifi_keep_alive",
            titleRes = R.string.keep_wireless_debugging_alive,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_adb_wifi_keep_alive,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.adbWifiKeepAlive },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiKeepAlive = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_wifi_auto_boot",
            titleRes = R.string.start_wireless_debugging_on_boot,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_adb_wifi_auto_boot,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.adbWifiAutoStartOnBoot },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiAutoStartOnBoot = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_fixed_port",
            titleRes = R.string.fixed_wireless_debugging_port_root,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_adb_fixed_port,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "fw_adb_wifi_static_ip",
            titleRes = R.string.static_ip_current_wifi_no_router,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_adb_wifi_static_ip,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "fw_thermal",
            titleRes = R.string.remove_thermal_process_kills_and_frame,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_thermal,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableThermalKillAndLimit },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableThermalKillAndLimit = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_kill",
            titleRes = R.string.stop_automatic_background_kills,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_bg_kill,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableBackgroundAutoKill },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableBackgroundAutoKill = v)) }
        ),
        SearchableFeature(
            id = "fw_non_thermal_dim",
            titleRes = R.string.stop_non_thermal_screen_dimming,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_non_thermal_dim,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableNonThermalDimming },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableNonThermalDimming = v)) }
        ),
        SearchableFeature(
            id = "fw_nav_charge",
            titleRes = R.string.remove_navigation_charging_limit,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_nav_charge,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.unlockNavChargingCutoff },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockNavChargingCutoff = v)) }
        ),
        SearchableFeature(
            id = "fw_clip_toast",
            titleRes = R.string.hide_clipboard_paste_notices,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_clip_toast,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableClipboardToast },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableClipboardToast = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_clip_wl",
            titleRes = R.string.packages_allowed_read_clipboard_in_background,
            groupLabelRes = R.string.background_and_thermal_tuning,
            keywordsRes = R.string.search_kw_fw_bg_clip_wl,
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "set_entry",
            titleRes = R.string.show_hypergo_on_settings_home_page,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_entry,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.injectSettingsEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(injectSettingsEntry = v)) }
        ),
        SearchableFeature(
            id = "set_high_risk",
            titleRes = R.string.unlock_restricted_settings,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_high_risk,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.quickGrantHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(quickGrantHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "set_direct_jump",
            titleRes = R.string.jump_straight_high_risk_permission_pages,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_direct_jump,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.directJumpHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(directJumpHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "set_never_sleep",
            titleRes = R.string.unlock_never_screen_timeout_option,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_never_sleep,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.unlockNeverSleepOption },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockNeverSleepOption = v)) }
        ),
        SearchableFeature(
            id = "set_wifi_pwd",
            titleRes = R.string.show_saved_wifi_passwords_in_plain,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_wifi_pwd,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.showWifiPlaintextPassword },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(showWifiPlaintextPassword = v)) }
        ),
        SearchableFeature(
            id = "set_usb_nodialog",
            titleRes = R.string.usb_default_mode_without_dialog,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_usb_nodialog,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.usbDefaultModeNoDialog },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(usbDefaultModeNoDialog = v)) }
        ),
        SearchableFeature(
            id = "set_google_debug",
            titleRes = R.string.restore_google_services_and_cellular_debug,
            groupLabelRes = R.string.page_settings_app,
            keywordsRes = R.string.search_kw_set_google_debug,
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.restoreGoogleAndCellularDebugEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(restoreGoogleAndCellularDebugEntry = v)) }
        ),
        SearchableFeature(
            id = "stg_android_data",
            titleRes = R.string.unlock_access_android_data_and_obb,
            groupLabelRes = R.string.file_and_storage_limits,
            keywordsRes = R.string.search_kw_stg_android_data,
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.unlockAndroidDataStorage },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockAndroidDataStorage = v)) }
        ),
        SearchableFeature(
            id = "stg_file_single_line",
            titleRes = R.string.single_line_file_names_and_long,
            groupLabelRes = R.string.file_and_storage_limits,
            keywordsRes = R.string.search_kw_stg_file_single_line,
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.fileExplorerSingleLineFolder },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(fileExplorerSingleLineFolder = v)) }
        ),
        SearchableFeature(
            id = "stg_photopicker",
            titleRes = R.string.bypass_system_photo_picker,
            groupLabelRes = R.string.file_and_storage_limits,
            keywordsRes = R.string.search_kw_stg_photopicker,
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.bypassPhotoPicker },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(bypassPhotoPicker = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_xiaoai",
            titleRes = R.string.block_pinned_ask_xiaoai_rear_display,
            groupLabelRes = R.string.page_share_search,
            keywordsRes = R.string.search_kw_ssn_share_xiaoai,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareBlockPinnedXiaoaiAndPin },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareBlockPinnedXiaoaiAndPin = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_aosp",
            titleRes = R.string.use_clean_aosp_share_sheet,
            groupLabelRes = R.string.page_share_search,
            keywordsRes = R.string.search_kw_ssn_share_aosp,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareUseAospStyle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareUseAospStyle = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_pin_pkgs",
            titleRes = R.string.packages_pinned_in_share_sheet,
            groupLabelRes = R.string.page_share_search,
            keywordsRes = R.string.search_kw_ssn_share_pin_pkgs,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_bing_google",
            titleRes = R.string.add_bing_and_google_search,
            groupLabelRes = R.string.page_share_search,
            keywordsRes = R.string.search_kw_ssn_search_bing_google,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.searchAddBingAndGoogle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(searchAddBingAndGoogle = v)) }
        ),
        SearchableFeature(
            id = "ssn_search_custom",
            titleRes = R.string.custom_search_engine_url_template,
            groupLabelRes = R.string.page_share_search,
            keywordsRes = R.string.search_kw_ssn_search_custom,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_nfc_screen_off",
            titleRes = R.string.use_nfc_with_screen_off,
            groupLabelRes = R.string.nfc_and_roaming,
            keywordsRes = R.string.search_kw_ssn_nfc_screen_off,
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.nfcScreenOffDetect },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcScreenOffDetect = v)) }
        ),
        SearchableFeature(
            id = "ssn_nfc_mute",
            titleRes = R.string.mute_nfc_tap_sound,
            groupLabelRes = R.string.nfc_and_roaming,
            keywordsRes = R.string.search_kw_ssn_nfc_mute,
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.nfcDisableTapSound },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcDisableTapSound = v)) }
        ),
        SearchableFeature(
            id = "ssn_tsm_auto_nfc",
            titleRes = R.string.turn_nfc_on_and_off,
            groupLabelRes = R.string.nfc_and_roaming,
            keywordsRes = R.string.search_kw_ssn_tsm_auto_nfc,
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.tsmAutoToggleNfc },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(tsmAutoToggleNfc = v)) }
        ),
        SearchableFeature(
            id = "ssn_sim2_roam",
            titleRes = R.string.stop_sim_2_roaming_from_triggering,
            groupLabelRes = R.string.nfc_and_roaming,
            keywordsRes = R.string.search_kw_ssn_sim2_roam,
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.blockSim2RoamActivate },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(blockSim2RoamActivate = v)) }
        ),
        SearchableFeature(
            id = "utl_remote_ads",
            titleRes = R.string.block_splash_and_feed_ads,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_remote_ads,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.remoteControllerBlockAds },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(remoteControllerBlockAds = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_apps",
            titleRes = R.string.unlock_barrage_notification_allowlist,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_barrage_apps,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.barrageUnlockAllApps },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_noclick",
            titleRes = R.string.make_barrage_notifications_non_clickable,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_barrage_noclick,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.barrageNonClickable },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageNonClickable = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_len",
            titleRes = R.string.maximum_barrage_text_length,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_barrage_len,
            targetPage = HyperGoSubPage.UTILITIES_IME
        ),
        SearchableFeature(
            id = "utl_backup_huanji",
            titleRes = R.string.remove_app_limits_in_backup,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_backup_huanji,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.backupAndHuanjiUnlockAll },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(backupAndHuanjiUnlockAll = v)) }
        ),
        SearchableFeature(
            id = "utl_cloud_totp",
            titleRes = R.string.complete_xiaomi_cloud_sync_list,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_cloud_totp,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.cloudAndPasswordsUnlockSync },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(cloudAndPasswordsUnlockSync = v)) }
        ),
        SearchableFeature(
            id = "utl_mifido_passkey",
            titleRes = R.string.unlock_mi_fido_passkeys_third_party,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_mifido_passkey,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.miFidoUnlockPasskeys },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(miFidoUnlockPasskeys = v)) }
        ),
        SearchableFeature(
            id = "utl_ime_bar",
            titleRes = R.string.unlock_full_screen_keyboard_layout_third,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_ime_bar,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.imeUnlockFullScreenBar },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(imeUnlockFullScreenBar = v)) }
        ),
        SearchableFeature(
            id = "utl_phrase_clip",
            titleRes = R.string.remove_phrase_and_clipboard_limits,
            groupLabelRes = R.string.page_system_tools,
            keywordsRes = R.string.search_kw_utl_phrase_clip,
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.phraseUnlockClipboardLimits },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(phraseUnlockClipboardLimits = v)) }
        ),

        // === 工程与诊断 ===
        SearchableFeature(
            id = "eng_scope_hot",
            titleRes = R.string.allow_hot_reload_regular_app_scopes,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_scope_hot,
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD
        ),
        SearchableFeature(
            id = "eng_diag",
            titleRes = R.string.enable_host_crash_fuse,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_diag,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            getSystemBool = { it.engineering.safeModeFuseEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(safeModeFuseEnabled = v)) }
        ),
        SearchableFeature(
            id = "eng_dexkit_cache",
            titleRes = R.string.enable_cross_process_dexkit_disk_cache,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_dexkit_cache,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            getSystemBool = { it.engineering.dexKitCacheEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(dexKitCacheEnabled = v)) }
        ),
        SearchableFeature(
            id = "eng_dexkit_rebuild",
            titleRes = R.string.clear_and_rebuild_dexkit_cache,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_dexkit_rebuild,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "eng_native_home_probe",
            titleRes = R.string.view_full_launcher_native_probe_log,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_native_home_probe,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "eng_native_home_fuse_clear",
            titleRes = R.string.clear_launcher_native_fuse,
            groupLabelRes = R.string.engineering_and_diagnostics,
            keywordsRes = R.string.search_kw_eng_native_home_fuse_clear,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        )
    )

    fun search(query: String, resources: Resources): List<SearchableFeature> {
        if (query.isBlank()) return emptyList()
        return allFeatures.filter { it.matches(query, resources) }
    }
}
