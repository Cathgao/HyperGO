package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.FeatureReport
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.ProcessReport
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.ui.HyperGoSubPage.*
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog

/** The pages with the settings of each hook strategy, the most telling one first. */
private val PAGES_OF_STRATEGY: Map<String, List<HyperGoSubPage>> = mapOf(
    "statusbar_battery" to listOf(BATTERY, BATTERY_INFO, FONT),
    "statusbar_mobile_type_and_visibility" to listOf(MOBILE, NETWORK_TYPE),
    "statusbar_clock_and_font" to listOf(CLOCK, FONT),
    "statusbar_dual_row" to listOf(DUAL_ROW),
    "statusbar_island_and_strong_toast" to listOf(HYPERISLAND),
    "statusbar_fused_icon" to listOf(FUSED_ICON),
    "statusbar_icon_tuner_and_order" to listOf(ICON_VISIBILITY, ICON_ARRANGEMENT),
    "statusbar_left_and_compound" to listOf(ICON_ARRANGEMENT),
    "statusbar_network_speed" to listOf(NET_SPEED, FONT),
    "statusbar_notification_lines" to listOf(LAYOUT),
    "statusbar_notif_max_number" to listOf(LAYOUT),
    "statusbar_region_sampling" to listOf(LAYOUT),
    "statusbar_stacked_mobile_icon" to listOf(STACKED_SIGNAL, NETWORK_TYPE),
    "statusbar_tap_gesture" to listOf(TAP_GESTURES),
    "statusbar_row_layout" to listOf(LAYOUT),
    "statusbar_icon_extras" to listOf(DUAL_ROW, BATTERY_INFO),
    "statusbar_wifi_icon" to listOf(WIFI),
    "systemui_gesture_and_nav" to listOf(GESTURE_BAR, BACK_GESTURE, RECENTS),
    "gesture_bar_lift" to listOf(GESTURE_BAR),
    "small_screen" to listOf(SMALL_SCREEN),
    "systemui_live_updates_island4" to listOf(HYPERISLAND),
    "plugin_island4_and_flashlight" to listOf(HYPERISLAND, NOTIF_CONTROL_CENTER),
    "miui_notification_ai_and_focus" to listOf(HYPERISLAND),
    "systemui_notif_and_cc" to listOf(NOTIF_CONTROL_CENTER),
    "plugin_control_center" to listOf(NOTIF_CONTROL_CENTER),
    "home_recents_clear_button" to listOf(RECENTS),
    "system_freeform_window" to listOf(FLOATING_WINDOWS),
    "fw_wireless_adb_keep_alive" to listOf(WIRELESS_DEBUGGING),
    "settings_wireless_adb_keep_alive" to listOf(WIRELESS_DEBUGGING),
    "system_corepatch_and_install" to listOf(INSTALL),
    "system_display_security_and_perf" to listOf(DISPLAY_SOUND, LOCK_PRIVACY, BACKGROUND, APP_STORE, RECENTS, NOTIF_CONTROL_CENTER),
    "powerkeeper_thermal_and_bg" to listOf(BACKGROUND),
    "util_system_ime_fullscreen_bar" to listOf(KEYBOARD),
    "util_miui_phrase_clipboard_limits" to listOf(KEYBOARD),
    "hyper_ai_contentcatcher" to listOf(HYPER_AI),
    "hyper_ai_voiceassist" to listOf(HYPER_AI),
    "hyper_ai_aicr" to listOf(HYPER_AI),
    "hyper_ai_aiservice" to listOf(HYPER_AI),
    "ecosystem_voicetrigger" to listOf(HYPER_AI),
    "ecosystem_contentextension" to listOf(HYPER_AI, SHARE_SEARCH),
    "bt_extension_island_airpods_auracast" to listOf(BLUETOOTH_AUDIO),
    "audiomonitor_voip_dist_audio" to listOf(BLUETOOTH_AUDIO, CALLS_MESSAGES),
    "milink_apple_watch_cast_lebo" to listOf(HYPER_CONNECT),
    "mirror_connect_os4_unlock" to listOf(HYPER_CONNECT),
    "hyperphone_apple_relay_ai_summary" to listOf(HYPER_CONNECT),
    "xiaomi_mis_connect_unlock" to listOf(HYPER_CONNECT),
    "carwith_4_unlock" to listOf(CARWITH, HYPER_CONNECT),
    "subscreen_center_enhance" to listOf(REAR_DISPLAY),
    "personalassistant_subscreen_lyric" to listOf(REAR_DISPLAY, RECENTS),
    "package_installer_purify" to listOf(PACKAGE_INSTALLER, ADS),
    "xiaomi_market_purify" to listOf(APP_STORE, ADS),
    "system_updater_control" to listOf(UPDATER),
    "mi_browser_purify" to listOf(BROWSER, ADS),
    "download_provider_purify" to listOf(BROWSER),
    "download_ui_purify" to listOf(BROWSER),
    "theme_manager_enhance" to listOf(THEMES, ADS),
    "video_wallpaper_loop" to listOf(THEMES),
    "guard_provider_privacy" to listOf(ANTI_FRAUD),
    "joyose_cloud_control" to listOf(ANTI_FRAUD),
    "mi_trust_service_privacy" to listOf(ANTI_FRAUD),
    "miui_analytics_telemetry" to listOf(ANTI_FRAUD),
    "security_center_clean_and_power" to listOf(ADS, PERMISSIONS, BACKGROUND, LOCK_PRIVACY, NOTIF_CONTROL_CENTER),
    "security_center_privacy_and_ui" to listOf(ANTI_FRAUD, PERMISSIONS, HYPERISLAND),
    "security_add_toolbox_clean" to listOf(ADS),
    "mms_optimization" to listOf(CALLS_MESSAGES, ADS),
    "contacts_ad_blocker" to listOf(ADS),
    "phone_modem_unlock" to listOf(SIM_NFC),
    "incallui_clean_and_enhance" to listOf(CALLS_MESSAGES),
    "telecom_mmi_and_clean" to listOf(CALLS_MESSAGES),
    "ecosystem_nfc" to listOf(SIM_NFC),
    "ecosystem_tsmclient" to listOf(SIM_NFC),
    "ecosystem_simactivate" to listOf(SIM_NFC),
    "util_miui_passwords_totp_sync" to listOf(FILES_BACKUP),
    "util_mifido_unlock_passkeys" to listOf(LOCK_PRIVACY),
    "util_cloudservice_unlock_sync" to listOf(FILES_BACKUP),
    "util_miui_backup_unlock" to listOf(FILES_BACKUP),
    "util_miui_huanji_unlock" to listOf(FILES_BACKUP),
    "external_storage_unlock" to listOf(FILES_BACKUP),
    "file_explorer_enhance" to listOf(FILES_BACKUP),
    "photopicker_reroute" to listOf(FILES_BACKUP),
    "util_remote_controller_ads" to listOf(ADS),
    "util_barrage_enhance" to listOf(NOTIF_CONTROL_CENTER),
    "intent_resolver_share_tuner" to listOf(SHARE_SEARCH),
    "quick_search_box_engines" to listOf(SHARE_SEARCH),
    "settings_channel_notification" to listOf(NOTIF_CONTROL_CENTER),
    "settings_my_device" to listOf(MY_DEVICE),
    "system_settings_integration" to listOf(SYSTEM_SETTINGS, DISPLAY_SOUND, PERMISSIONS)
)

/** The pages whose settings the feature with this ID takes care of. */
fun pagesOf(featureId: String): List<HyperGoSubPage> = PAGES_OF_STRATEGY[featureId].orEmpty()

/** A feature that does not do what its settings promise. */
data class HookProblem(
    val process: ProcessReport,
    val feature: FeatureReport,
    val page: HyperGoSubPage?
)

/**
 * What the user should know about. Some strategies always look for their place, so one that finds
 * nothing only matters when a setting of it is in use.
 */
fun HookReports.problems(config: ConfigSnapshot): List<HookProblem> {
    val active = SettingCatalog.activeCounts(config)
    return processes.flatMap { process ->
        process.features.mapNotNull { feature ->
            val pages = pagesOf(feature.id)
            val inUse = pages.filter { (active[it] ?: 0) > 0 }
            val isProblem = when (feature.state) {
                HookReport.State.NOT_FOUND -> inUse.isNotEmpty()
                HookReport.State.FAILED, HookReport.State.STOPPED -> true
                HookReport.State.WORKING, HookReport.State.OFF -> false
            }
            if (isProblem) HookProblem(process, feature, inUse.firstOrNull() ?: pages.firstOrNull()) else null
        }
    }
}
