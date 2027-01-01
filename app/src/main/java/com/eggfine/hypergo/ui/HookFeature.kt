package com.eggfine.hypergo.ui

import com.eggfine.hypergo.ui.HyperGoSubPage.*
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot

/** The pages with the settings of each hook strategy, the most telling one first. */
private val PAGES_OF_STRATEGY: Map<String, List<HyperGoSubPage>> = mapOf(
    "statusbar_battery" to listOf(BATTERY, BATTERY_INFO, FONT),
    "statusbar_mobile_type_and_visibility" to listOf(MOBILE, NETWORK_TYPE),
    "statusbar_real_signal_level" to listOf(MOBILE),
    "statusbar_clock_and_font" to listOf(CLOCK, FONT),
    "statusbar_dual_row" to listOf(DUAL_ROW),
    "statusbar_island_and_strong_toast" to listOf(HYPERISLAND),
    "statusbar_fused_icon" to listOf(FUSED_ICON),
    "statusbar_icon_tuner_and_order" to listOf(ICON_VISIBILITY, ICON_ARRANGEMENT),
    "statusbar_left_and_compound" to listOf(ICON_ARRANGEMENT),
    "statusbar_network_speed" to listOf(NET_SPEED, FONT),
    "statusbar_notification_lines" to listOf(LAYOUT),
    "statusbar_notif_max_number" to listOf(LAYOUT),
    "statusbar_notif_glyph" to listOf(FLYME, LAYOUT),
    "shade_wallpaper" to listOf(FLYME),
    "shade_lock_wallpaper" to listOf(FLYME),
    "shade_cards" to listOf(FLYME),
    "statusbar_region_sampling" to listOf(LAYOUT),
    "statusbar_stacked_mobile_icon" to listOf(STACKED_SIGNAL, NETWORK_TYPE),
    "statusbar_tap_gesture" to listOf(TAP_GESTURES),
    "statusbar_row_layout" to listOf(LAYOUT, CLOCK),
    "statusbar_row_margins" to listOf(LAYOUT),
    "statusbar_icon_extras" to listOf(DUAL_ROW, BATTERY_INFO),
    "statusbar_wifi_icon" to listOf(WIFI),
    "systemui_gesture_and_nav" to listOf(GESTURE_BAR, BACK_GESTURE, RECENTS, FLYME),
    "flyme_gestures" to listOf(FLYME),
    "flyme_light_launch" to listOf(FLYME),
    "flyme_window_look" to listOf(FLYME),
    "flyme_window_look_ui" to listOf(FLYME),
    "alive_wallpaper_keyguard" to listOf(FLYME_ALIVE),
    "alive_wallpaper_freeze" to listOf(FLYME_ALIVE),
    "alive_wallpaper_aod" to listOf(FLYME_ALIVE),
    "alive_wallpaper_home_colors" to listOf(FLYME_ALIVE),
    "gesture_bar_lift" to listOf(GESTURE_BAR),
    "ai_key" to listOf(AI_KEY),
    "small_screen" to listOf(SMALL_SCREEN, FLYME),
    "systemui_live_updates_island4" to listOf(HYPERISLAND),
    "plugin_island4_and_flashlight" to listOf(HYPERISLAND, LOCK_PRIVACY),
    "miui_notification_ai_and_focus" to listOf(HYPERISLAND),
    "cellular_detail_fiveg" to listOf(NOTIF_CONTROL_CENTER),
    "systemui_notif_and_cc" to listOf(NOTIF_CONTROL_CENTER),
    "media_card" to listOf(NOTIF_CONTROL_CENTER),
    "plugin_control_center" to listOf(NOTIF_CONTROL_CENTER, CC_LAYOUT, FLYME),
    "home_recents_clear_button" to listOf(RECENTS),
    "system_freeform_window" to listOf(FLOATING_WINDOWS),
    "fw_wireless_adb_keep_alive" to listOf(WIRELESS_DEBUGGING),
    "settings_wireless_adb_keep_alive" to listOf(WIRELESS_DEBUGGING),
    "system_corepatch_and_install" to listOf(INSTALL, BROWSER),
    "system_display_security_and_perf" to listOf(DISPLAY_SOUND, LOCK_PRIVACY, BACKGROUND, APP_STORE, RECENTS, NOTIF_CONTROL_CENTER),
    "system_app_refresh_rate" to listOf(DISPLAY_SOUND),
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
    "screenshot_status_bar" to listOf(LOCK_PRIVACY),
    "xiaomi_market_purify" to listOf(APP_STORE, ADS),
    "system_updater_control" to listOf(UPDATER),
    "mi_browser_purify" to listOf(BROWSER, ADS),
    "download_provider_purify" to listOf(BROWSER),
    "download_ui_purify" to listOf(BROWSER),
    "theme_manager_enhance" to listOf(THEMES, ADS),
    "theme_keep_imports" to listOf(THEMES, FLYME_ICONS),
    "video_wallpaper_loop" to listOf(THEMES),
    "guard_provider_privacy" to listOf(ANTI_FRAUD),
    "joyose_cloud_control" to listOf(ANTI_FRAUD),
    "mi_trust_service_privacy" to listOf(ANTI_FRAUD),
    "miui_analytics_telemetry" to listOf(ANTI_FRAUD),
    "security_center_network_assistant" to listOf(ADS, PERMISSIONS),
    "security_center_power_ranking" to listOf(BACKGROUND),
    "security_center_clean_and_power" to listOf(ADS, PERMISSIONS, INSTALL, BACKGROUND, LOCK_PRIVACY, NOTIF_CONTROL_CENTER),
    "security_center_privacy_and_ui" to listOf(ANTI_FRAUD, PERMISSIONS, HYPERISLAND),
    "security_add_toolbox_clean" to listOf(ADS),
    "mms_optimization" to listOf(CALLS_MESSAGES, ADS),
    "contacts_ad_blocker" to listOf(ADS),
    "phone_modem_unlock" to listOf(SIM_NFC),
    "incallui_clean_and_enhance" to listOf(CALLS_MESSAGES),
    "telecom_mmi_and_clean" to listOf(CALLS_MESSAGES),
    "flyme_ring" to listOf(FLYME_RINGS),
    "flyme_tone" to listOf(FLYME_TONES),
    "flyme_tone_clock" to listOf(FLYME_TONES),
    "lock_screen_keypad" to listOf(LOCK_PRIVACY),
    "lock_screen_slide" to listOf(LOCK_PRIVACY),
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
    "share_app_from_launcher" to listOf(HOME_ICONS),
    "rename_app_icons" to listOf(HOME_ICONS),
    "intent_resolver_share_tuner" to listOf(SHARE_SEARCH),
    "text_menu_hidden_apps" to listOf(SHARE_SEARCH),
    "quick_search_box_engines" to listOf(SHARE_SEARCH),
    "settings_channel_notification" to listOf(NOTIF_CONTROL_CENTER),
    "settings_my_device" to listOf(MY_DEVICE),
    "system_settings_integration" to listOf(SYSTEM_SETTINGS, DISPLAY_SOUND, PERMISSIONS)
)

/** Parts that only serve the others. They have no page, and nobody needs to read about them. */
internal val PARTS_WITHOUT_PAGE = setOf(
    "system_bridge",
    "key_actions",
    "bar_touches",
    "touched_window",
    "home_native_config_bridge",
    "flyme_icons",
    "flyme_ring_bridge",
    "flyme_window_look_sidebar"
)

/** The pages whose settings the feature with this ID takes care of. */
fun pagesOf(featureId: String): List<HyperGoSubPage> = PAGES_OF_STRATEGY[featureId].orEmpty()

/** The list of pages for a feature without any, by the app it works in, so that what goes wrong with it is still seen. */
internal fun listOfPagesFor(packageName: String): HyperGoSubPage = when (packageName) {
    "com.android.systemui" -> STATUS_BAR
    "com.miui.home" -> HOME_GESTURES
    "com.miui.securitycenter" -> PRIVACY
    "system", "com.android.settings", "com.android.phone" -> SYSTEM
    else -> APPS
}

/**
 * What a feature is for, where it shares its page with others and is always installed, so that it follows a change
 * right away. Such a feature may find nothing without anybody missing it. For every other one, a setting in use on
 * one of its pages says enough.
 */
private val PURPOSE_OF_STRATEGY: Map<String, ConfigSnapshot.() -> Boolean> = mapOf(
    "statusbar_notification_lines" to { statusBar.notifTwoLines },
    "statusbar_notif_max_number" to { statusBar.notifMaxIcons != 0 || statusBar.notifTwoLines },
    "statusbar_notif_glyph" to { statusBar.notifGlyphs || statusBar.notifPlainIcons },
    "statusbar_region_sampling" to { statusBar.regionSamplingMode != 0 },
    "statusbar_row_layout" to { statusBar.rowScale != 1f || statusBar.rowOffsetYDp != 0f || statusBar.centerShadeClock },
    "shade_wallpaper" to { system.notifCc.shadeWallpaper },
    "shade_lock_wallpaper" to { system.notifCc.shadeWallpaper },
    "shade_cards" to { system.notifCc.shadeCards },
    "media_card" to { system.notifCc.changesMediaCard },
    "flyme_light_launch" to { system.flyme.light },
    "flyme_gestures" to { system.flymeForButtons.run { windowLogic || panels || light } },
    "small_screen" to { system.oneHanded.enabled || system.flymeForButtons.hover },
    "miui_notification_ai_and_focus" to { system.island4.unlockAiNotifSummaryAndFocus },
    "systemui_live_updates_island4" to { system.island4.run { unlockAiNotifSummaryAndFocus || bridgeProgressToIsland } },
    "plugin_island4_and_flashlight" to {
        system.island4.run { unlockAiNotifSummaryAndFocus || bridgeProgressToIsland || enhanceIslandGestures || lockscreenFlashlightAutoOn }
    },
    "share_app_from_launcher" to { system.shareSearchNfc.shareAppFromLauncher },
    "rename_app_icons" to { system.shareSearchNfc.appIconNames.isNotEmpty() },
    "text_menu_hidden_apps" to { system.shareSearchNfc.textMenuHiddenPackages.isNotEmpty() },
    "personalassistant_subscreen_lyric" to {
        system.subScreen.run { enableLiveBoardAndLyric || unlockAllAppsAndPin || paUnlockUnlimitedWidgets }
    },
    "phone_modem_unlock" to { system.commModem.run { needsPhoneRestart() || phoneDisableNonDataSimFiveG } },
    "system_app_refresh_rate" to { system.framework.appRefreshRateOn },
    "settings_channel_notification" to { system.settingsStorage.moreChannelOptions }
)

internal val featuresWithPurpose: Set<String> get() = PURPOSE_OF_STRATEGY.keys

/** Whether the settings ask for what the feature with this ID does, as far as that is known. */
fun isWanted(featureId: String, config: ConfigSnapshot): Boolean = PURPOSE_OF_STRATEGY[featureId]?.invoke(config) ?: true
