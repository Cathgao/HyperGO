package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/**
 * Shared preference keys for all Pure HyperOS 4 / Android 17 System, AI, Connect, App & Engineering modules.
 * Persisted in the same `PrefKeys.REMOTE_PREFS_GROUP` ("hypergo_prefs").
 */
object SystemPrefKeys {
    // === PackageInstaller (com.miui.packageinstaller) ===
    const val PKG_DISABLE_ADS = "pkg_disable_ads"
    const val PKG_DISABLE_RISK_SAFE = "pkg_disable_risk_safe"
    const val PKG_DISABLE_COUNT_LIMIT = "pkg_disable_count_limit"
    const val PKG_DISABLE_CLOUD_SCAN = "pkg_disable_cloud_scan"
    const val PKG_PRETEND_OFFLINE = "pkg_pretend_offline"
    const val PKG_TREAT_AS_SYSTEM = "pkg_treat_as_system"
    const val PKG_SHOW_EXTENDED_INFO = "pkg_show_extended_info"
    const val PKG_SPOOF_SOURCE = "pkg_spoof_source"

    // === Market (com.xiaomi.market) ===
    const val MKT_SKIP_SPLASH = "mkt_skip_splash"
    const val MKT_BLOCK_ADS = "mkt_block_ads"
    const val MKT_BLOCK_UPDATE_DIALOG = "mkt_block_update_dialog"
    const val MKT_HIDE_APP_SECURITY = "mkt_hide_app_security"
    const val MKT_DISABLE_CUSTOM_ICON = "mkt_disable_custom_icon"
    const val MKT_FORCE_BOTTOM_BLUR = "mkt_force_bottom_blur"
    const val MKT_HIDDEN_TABS = "mkt_hidden_tabs"
    const val MKT_SPOOF_DEVICE = "mkt_spoof_device"
    const val MKT_BLOCK_BG_APP_MONITOR = "mkt_block_bg_app_monitor"

    // === System Updater (com.android.updater) ===
    const val UPD_DISABLE_OTA_VALIDATE = "upd_disable_ota_validate"
    const val UPD_ALLOW_OLDER_PATCH = "upd_allow_older_patch"
    const val UPD_BLOCK_AUTO_UPDATE = "upd_block_auto_update"
    const val UPD_BLOCK_SOTA = "upd_block_sota"
    const val UPD_SPOOF_MOD_DEVICE = "upd_spoof_mod_device"
    const val UPD_SOTA_FILTER_PACKAGES = "upd_sota_filter_packages"
    const val UPD_SPOOF_ANDROID_VERSION = "upd_spoof_android_version"
    const val UPD_SPOOF_OS_VERSION = "upd_spoof_os_version"

    // === Downloads (com.android.providers.downloads & .ui) ===
    const val DL_BLOCK_XL_DIR = "dl_block_xl_dir"
    const val DL_HIDE_XUNLEI_BRAND = "dl_hide_xunlei_brand"
    const val DL_SHOW_FULL_URL = "dl_show_full_url"

    // === Xiaomi Browser (com.android.browser) ===
    const val BRW_SKIP_SPLASH_ADS = "brw_skip_splash_ads"
    const val BRW_BLOCK_UPDATE_CHECK = "brw_block_update_check"
    const val BRW_HIDE_SIMPLE_HOME_HEADER = "brw_hide_simple_home_header"
    const val BRW_RESTORE_SEARCH_SELECTION = "brw_restore_search_selection"
    const val BRW_SYNC_CLIENT_HINTS_UA = "brw_sync_client_hints_ua"
    const val BRW_FIX_BACK_DISABLE_BLACKLIST = "brw_fix_back_disable_blacklist"
    const val BRW_ENABLE_DEBUG_PRERELEASE = "brw_enable_debug_prerelease"

    // === Theme Manager (com.android.thememanager) ===
    const val THM_SKIP_SPLASH_ADS = "thm_skip_splash_ads"
    const val THM_UNLOCK_FREE_GUEST_LIMIT = "thm_unlock_free_guest_limit"
    const val THM_RESTORE_LOCAL_IMPORT = "thm_restore_local_import"
    const val THM_UNLOCK_AI_WALLPAPER = "thm_unlock_ai_wallpaper"
    const val THM_LOOP_LOCK_VIDEO = "thm_loop_lock_video"
    const val THM_LOOP_HOME_VIDEO = "thm_loop_home_video"
    const val THM_BYPASS_OLD_VERSION_CHECK = "thm_bypass_old_version_check"

    // === InCallUI & Telecom (com.android.incallui & com.android.server.telecom) ===
    const val TEL_HIDE_VIDEO_CRBT = "tel_hide_video_crbt"
    const val TEL_FLOATING_ANSWER_NO_FULLSCREEN = "tel_floating_answer_no_fullscreen"
    const val TEL_ALLOW_CALL_FORWARD_MMI = "tel_allow_call_forward_mmi"

    // === SubScreen Rear Display & PersonalAssistant (subscreencenter + personalassistant) ===
    const val SUB_UNLOCK_ALL_APPS_PIN = "sub_unlock_all_apps_pin"
    const val SUB_CUSTOM_DISPLAY_TIMEOUT_SEC = "sub_custom_display_timeout_sec"
    const val SUB_ENABLE_LIVE_BOARD_LYRIC = "sub_enable_live_board_lyric"
    const val SUB_PA_UNLOCK_UNLIMITED_WIDGETS = "sub_pa_unlock_unlimited_widgets"

    // === Island 4.0 & Lockscreen Flashlight (systemui + miui.notification + miui.systemui.plugin) ===
    const val ISL4_BRIDGE_PROGRESS_TO_ISLAND = "isl4_bridge_progress_to_island"
    const val ISL4_UNLOCK_AI_NOTIF_SUMMARY_FOCUS = "isl4_unlock_ai_notif_summary_focus"
    const val ISL4_ENHANCE_ISLAND_GESTURES = "isl4_enhance_island_gestures"
    const val ISL4_LOCKSCREEN_FLASHLIGHT_AUTO_ON = "isl4_lockscreen_flashlight_auto_on"

    // === Notification Center & Control Center 4.0 (systemui + miui.systemui.plugin) ===
    const val NCC_AUTO_EXPAND_NOTIFS = "ncc_auto_expand_notifs"
    const val NCC_DISABLE_HISTORY_FOLD = "ncc_disable_history_fold"
    const val NCC_ALLOW_NOTIF_PULL_FREEFORM = "ncc_allow_notif_pull_freeform"
    const val NCC_UNLOCK_NOTIF_MAX_COUNT = "ncc_unlock_notif_max_count"
    const val NCC_MUTE_NOTIF_SCREEN_ON = "ncc_mute_notif_screen_on"
    const val NCC_MEDIA_COVER = "ncc_media_cover"
    const val NCC_MEDIA_PROGRESS = "ncc_media_progress"
    const val NCC_MEDIA_HIDE_OUTPUT = "ncc_media_hide_output"
    const val NCC_CC_HIDE_EDIT_BUTTON = "ncc_cc_hide_edit_button"
    const val NCC_CC_HIDE_CARRIER_LABELS = "ncc_cc_hide_carrier_labels"
    const val NCC_CC_HIDE_AFTER_TAP = "ncc_cc_hide_after_tap"
    const val NCC_CC_EDIT_TILE_WIDTHS = "ncc_cc_edit_tile_widths"
    const val NCC_CC_CUSTOM_TILE_COLUMNS = "ncc_cc_custom_tile_columns"
    const val NCC_CC_SHOW_BRIGHTNESS_VOLUME_PCT = "ncc_cc_show_brightness_volume_pct"
    const val NCC_CC_BRIGHTNESS_ICON_AUTO = "ncc_cc_brightness_icon_auto"
    const val NCC_CC_SHOW_5G_DETAIL_TOGGLE = "ncc_cc_show_5g_detail_toggle"
    const val NCC_CC_LAYOUT_ON = "ncc_cc_layout_on"
    const val NCC_CC_LAYOUT = "ncc_cc_layout"
    const val NCC_CC_CORNER = "ncc_cc_corner"
    const val NCC_CC_TILE_SQUARE = "ncc_cc_tile_square"
    const val NCC_CC_TOP_BUTTONS = "ncc_cc_top_buttons"
    const val NCC_CC_HOME_DEVICES = "ncc_cc_home_devices"
    const val NCC_CC_FLYME = "ncc_cc_flyme"
    const val NCC_SHADE_WALLPAPER = "ncc_shade_wallpaper"
    const val NCC_SHADE_WALLPAPER_FADE = "ncc_shade_wallpaper_fade"
    const val NCC_CC_FLYME_NO_LABELS = "ncc_cc_flyme_no_labels"

    // === HyperOS 4 AI, VoiceTrigger & Portal (aicr + aiservice + contentcatcher + voiceassist + voicetrigger + contentextension) ===
    const val HAI_UNLOCK_RECOGNIZE_BLACKLIST = "hai_unlock_recognize_blacklist"
    const val HAI_UNLOCK_GLOBAL_WRITING_MEMORY = "hai_unlock_global_writing_memory"
    const val HAI_REMOVE_ALL_AI_WATERMARKS = "hai_remove_all_ai_watermarks"
    const val HAI_OPEN_LINKS_ANY_BROWSER = "hai_open_links_any_browser"
    const val HAI_XIAOAI_CUSTOM_SEARCH_URL = "hai_xiaoai_custom_search_url"
    const val HAI_REDIRECT_AIVS_FOLDER = "hai_redirect_aivs_folder"
    const val HAI_VOICE_TRIGGER_OFFLINE_ENROLL = "hai_voice_trigger_offline_enroll"
    const val HAI_PORTAL_OPEN_ANY_BROWSER = "hai_portal_open_any_browser"

    // === Bluetooth, VoIP Recording, CarWith 4.0 & HyperConnect 4.0 ===
    const val CON_BT_UNLOCK_ISLAND_POPUP = "con_bt_unlock_island_popup"
    const val CON_BT_ENHANCE_AIRPODS_HEADSET = "con_bt_enhance_airpods_headset"
    const val CON_BT_UNLOCK_AURACAST = "con_bt_unlock_auracast"
    const val CON_VOIP_UNLOCK_ALL_APPS_REC = "con_voip_unlock_all_apps_rec"
    const val CON_VOIP_UNLOCK_BT_DIST_AUDIO = "con_voip_unlock_bt_dist_audio"
    const val CON_CARWITH_UNLOCK_ALL_APPS = "con_carwith_unlock_all_apps"
    const val CON_CARWITH_BYPASS_MODEL_CLOUD = "con_carwith_bypass_model_cloud"
    const val CON_CARWITH_UNLOCK_RES_FPS = "con_carwith_unlock_res_fps"
    const val CON_HC_UNLOCK_AW_NOTIF_FILTER = "con_hc_unlock_aw_notif_filter"
    const val CON_HC_UNLOCK_MIRROR_CAST_CLIP = "con_hc_unlock_mirror_cast_clip"
    const val CON_HC_BLOCK_LEBO_JUNK = "con_hc_block_lebo_junk"
    const val CON_HC_ENHANCE_APPLE_RELAY_AI = "con_hc_enhance_apple_relay_ai"

    // === Share Sheet, Global Search, NFC, TSM & SIM Roaming ===
    const val SSN_SHARE_APP_FROM_LAUNCHER = "ssn_share_app_from_launcher"
    const val SSN_APP_ICON_NAMES = "ssn_app_icon_names"
    const val SSN_SHARE_BLOCK_PINNED_XIAOAI = "ssn_share_block_pinned_xiaoai"
    const val SSN_SHARE_USE_AOSP_STYLE = "ssn_share_use_aosp_style"
    const val SSN_SHARE_HIDE_MI_SHARE = "ssn_share_hide_mi_share"
    const val SSN_SHARE_PINNED_PACKAGES = "ssn_share_pinned_packages"
    const val SSN_SHARE_HIDDEN_PACKAGES = "ssn_share_hidden_packages"
    const val SSN_TEXT_MENU_HIDDEN_PACKAGES = "ssn_text_menu_hidden_packages"
    const val SSN_SEARCH_ADD_BING_GOOGLE = "ssn_search_add_bing_google"
    const val SSN_SEARCH_CUSTOM_ENGINE_NAME = "ssn_search_custom_engine_name"
    const val SSN_SEARCH_CUSTOM_ENGINE_URL = "ssn_search_custom_engine_url"
    const val SSN_NFC_SCREEN_OFF_DETECT = "ssn_nfc_screen_off_detect"
    const val SSN_NFC_DISABLE_TAP_SOUND = "ssn_nfc_disable_tap_sound"
    const val SSN_TSM_AUTO_TOGGLE_NFC = "ssn_tsm_auto_toggle_nfc"
    const val SSN_BLOCK_SIM2_ROAM_ACTIVATE = "ssn_block_sim2_roam_activate"

    // === Messaging, Contacts & Modem (com.android.mms + com.android.contacts + com.android.phone) ===
    const val COM_MMS_BLOCK_ADS_BUTTONS = "com_mms_block_ads_buttons"
    const val COM_MMS_AUTO_COPY_OTP = "com_mms_auto_copy_otp"
    const val COM_MMS_DISABLE_FRAUD_TIPS = "com_mms_disable_fraud_tips"
    const val COM_CONTACTS_BLOCK_ADS = "com_contacts_block_ads"
    const val COM_PHONE_UNLOCK_NETWORK_MENUS = "com_phone_unlock_network_menus"
    const val COM_PHONE_UNLOCK_SMART_DUAL_SIM_WLAN = "com_phone_unlock_smart_dual_sim_wlan"
    const val COM_PHONE_DUAL_SIM_VOLTE_DATA_SWITCH = "com_phone_dual_sim_volte_data_switch"
    const val COM_PHONE_DISABLE_NON_DATA_SIM_5G = "com_phone_disable_non_data_sim_5g"

    // === Utilities & IME (remotecontroller, barrage, backup, huanji, cloudservice, passwords, fido, phrase, system) ===
    const val UTL_REMOTE_BLOCK_ADS = "utl_remote_block_ads"
    const val UTL_BARRAGE_UNLOCK_ALL_APPS = "utl_barrage_unlock_all_apps"
    const val UTL_BARRAGE_NON_CLICKABLE = "utl_barrage_non_clickable"
    const val UTL_BARRAGE_MAX_LENGTH = "utl_barrage_max_length"
    const val UTL_BACKUP_HUANJI_UNLOCK_ALL = "utl_backup_huanji_unlock_all"
    const val UTL_CLOUD_PASSWORDS_UNLOCK_SYNC = "utl_cloud_passwords_unlock_sync"
    const val UTL_SCREENSHOT_HIDE_STATUS_BAR = "utl_screenshot_hide_status_bar"
    const val UTL_MIFIDO_UNLOCK_PASSKEYS = "utl_mifido_unlock_passkeys"
    const val UTL_IME_UNLOCK_FULLSCREEN_BAR = "utl_ime_unlock_fullscreen_bar"
    const val UTL_PHRASE_UNLOCK_CLIPBOARD_LIMITS = "utl_phrase_unlock_clipboard_limits"

    // === Cloud Control, Anti-Fraud, Security Center, SecurityAdd & Telemetry ===
    const val SEC_BLOCK_XSOF_DB = "sec_block_xsof_db"
    const val SEC_BLOCK_XSOF_MONITOR = "sec_block_xsof_monitor"
    const val SEC_DENY_XSOF_QUERY = "sec_deny_xsof_query"
    const val SEC_BLOCK_PAY_ANTIFRAUD = "sec_block_pay_antifraud"
    const val SEC_BLOCK_GUARD_UPLOAD = "sec_block_guard_upload"
    const val SEC_BLOCK_GUARD_PUSH_ROOT = "sec_block_guard_push_root"
    const val SEC_BLOCK_JOYOSE_CLOUD = "sec_block_joyose_cloud"
    const val SEC_BLOCK_MITRUST = "sec_block_mitrust"
    const val SEC_BLOCK_ANALYTICS = "sec_block_analytics"
    const val SEC_SKIP_COUNTDOWN = "sec_skip_countdown"
    const val SEC_BLOCK_MALWARE_NOTIF = "sec_block_malware_notif"
    const val SEC_REMOVE_REPORT_BTN = "sec_remove_report_btn"
    const val SEC_LOCK_SCORE_100 = "sec_lock_score_100"
    const val SEC_CLEAN_HOME_CARDS = "sec_clean_home_cards"
    const val SEC_SKIP_SPLASH = "sec_skip_splash"
    const val SEC_SHOW_BATTERY_SCREEN_USAGE = "sec_show_battery_screen_usage"
    const val SEC_SHOW_BATTERY_HIDDEN_SYSTEM = "sec_show_battery_hidden_system"
    const val SEC_REMOVE_CHAIN_LAUNCH_DIALOG = "sec_remove_chain_launch_dialog"
    const val SEC_UNLOCK_BUBBLE_WHITELIST = "sec_unlock_bubble_whitelist"
    const val SEC_UNLOCK_SYS_APP_NET_BATTERY = "sec_unlock_sys_app_net_battery"
    const val SEC_ENHANCE_APP_INFO_GEEK = "sec_enhance_app_info_geek"
    const val SEC_HIDE_LOW_BATTERY_20_DIALOG = "sec_hide_low_battery_20_dialog"
    const val SEC_CLEAN_SIDEBAR_GAME_VIDEO = "sec_clean_sidebar_game_video"
    const val SEC_APPLOCK_SHUFFLE_PIN = "sec_applock_shuffle_pin"
    const val SEC_LOCK_SCREEN_SHUFFLE_PIN = "sec_lock_screen_shuffle_pin"
    const val SEC_LOCK_SCREEN_SLIDE_PIN = "sec_lock_screen_slide_pin"
    const val SEC_BYPASS_USB_INSTALL_A11Y = "sec_bypass_usb_install_a11y"
    const val SEC_HIDE_SCREEN_SHARE_ISLAND = "sec_hide_screen_share_island"
    const val SEC_NA_BYPASS_OFFLINE = "sec_na_bypass_offline"
    const val SEC_NA_BLOCK_ADS = "sec_na_block_ads"

    // === System Framework: CorePatch, Install, Display, Perf ===
    const val FW_COREPATCH_DIGEST = "fw_corepatch_digest"
    const val FW_COREPATCH_DOWNGRADE = "fw_corepatch_downgrade"
    const val FW_COREPATCH_SIGN = "fw_corepatch_sign"
    const val FW_COREPATCH_PERM_SIGN = "fw_corepatch_perm_sign"
    const val FW_COREPATCH_MIN_SDK = "fw_corepatch_min_sdk"
    const val FW_USE_NATIVE_INSTALLER = "fw_use_native_installer"
    const val FW_ALLOW_UNINSTALL_PROTECTED = "fw_allow_uninstall_protected"
    const val FW_BYPASS_SHELL_INSTALL = "fw_bypass_shell_install"
    const val FW_DISABLE_DOMAIN_VERIFY = "fw_disable_domain_verify"
    const val FW_DISABLE_FLAG_SECURE = "fw_disable_flag_secure"
    const val FW_DISABLE_STRONG_AUTH = "fw_disable_strong_auth"
    const val FW_ALLOW_ALL_ROTATIONS = "fw_allow_all_rotations"
    const val FW_FORCE_ADVANCED_TEXTURE = "fw_force_advanced_texture"
    const val FW_HIDE_OVERLAY_NOTIF = "fw_hide_overlay_notif"
    const val FW_UNLOCK_FORCE_DARK_WHITELIST = "fw_unlock_force_dark_whitelist"
    const val FW_ROTATION_SUGGESTION_MODE = "fw_rotation_suggestion_mode"
    const val FW_APP_REFRESH_RATE_ON = "fw_app_refresh_rate_on"
    const val FW_APP_REFRESH_RATES = "fw_app_refresh_rates"
    const val FW_STOP_FORCE_MISTORE_DOWNLOAD = "fw_stop_force_mistore_download"
    const val FW_CUSTOM_MEDIA_VOLUME_STEPS = "fw_custom_media_volume_steps"
    const val FW_DISABLE_HIGH_VOLUME_WARNING = "fw_disable_high_volume_warning"
    const val FW_DISABLE_THERMAL_LIMIT = "fw_disable_thermal_limit"
    const val FW_DISABLE_BG_KILL = "fw_disable_bg_kill"
    const val FW_DISABLE_CLIPBOARD_TOAST = "fw_disable_clipboard_toast"
    const val FW_DISABLE_WAKEPATH = "fw_disable_wakepath"
    const val FW_DISABLE_NON_THERMAL_DIMMING = "fw_disable_non_thermal_dimming"
    const val FW_UNLOCK_NAV_CHARGING_CUTOFF = "fw_unlock_nav_charging_cutoff"
    const val FW_BG_CLIPBOARD_READ_WHITELIST = "fw_bg_clipboard_read_whitelist"
    const val FW_ADB_WIFI_KEEP_ALIVE = "fw_adb_wifi_keep_alive"
    const val FW_ADB_WIFI_AUTO_START_ON_BOOT = "fw_adb_wifi_auto_start_on_boot"
    const val FW_ADB_FIXED_TCP_PORT_ENABLED = "fw_adb_fixed_tcp_port_enabled"
    const val FW_ADB_FIXED_TCP_PORT = "fw_adb_fixed_tcp_port"
    const val FW_UNLOCK_FREEFORM_LIMIT = "fw_unlock_freeform_limit"
    const val FW_KEEP_PINNED_FREEFORM_ACTIVE = "fw_keep_pinned_freeform_active"
    const val FW_FORCE_FREEFORM = "fw_force_freeform"

    // === Gesture, Navigation & Recents (com.android.systemui + system + com.miui.home) ===
    const val NAV_HIDE_GESTURE_BAR = "nav_hide_gesture_bar"
    const val NAV_MBACK = "nav_mback"
    const val NAV_MBACK_TAP = "nav_mback_tap"
    const val NAV_MBACK_HOLD = "nav_mback_hold"
    const val NAV_MBACK_HAPTICS = "nav_mback_haptics"
    const val NAV_MBACK_HOLD_MS = "nav_mback_hold_ms"
    const val NAV_MBACK_WIDTH = "nav_mback_width"
    const val NAV_CUSTOM_BAR_SIZE = "nav_custom_bar_size"
    const val NAV_BAR_WIDTH_SCALE = "nav_bar_width_scale"
    const val NAV_BAR_HEIGHT_SCALE = "nav_bar_height_scale"
    const val NAV_BAR_ALPHA = "nav_bar_alpha"
    const val NAV_DISABLE_EDGE_BACK_LAND = "nav_disable_edge_back_land"
    const val NAV_DISABLE_SNAPSHOT_MASK = "nav_disable_snapshot_mask"
    const val NAV_HIDE_RECENTS_CLEAR_BTN = "nav_hide_recents_clear_btn"
    const val NAV_HIDE_FREEFORM_GESTURE_BAR = "nav_hide_freeform_gesture_bar"
    const val NAV_GESTURE_BAR_BOUNCE = "nav_gesture_bar_bounce"
    const val OH_ENABLED = "oh_small_screen"
    const val OH_SCALE = "oh_scale"
    const val OH_SIDE = "oh_side"
    const val OH_MARGIN = "oh_margin"
    const val OH_BACKGROUND = "oh_background"
    const val OH_BACKGROUND_COLOR = "oh_background_color"
    const val OH_KEEP_ON_SWITCH = "oh_keep_on_switch"
    const val NAV_GESTURE_BAR_LIFT = "nav_gesture_bar_lift"
    const val NAV_GESTURE_BAR_LIFT_DP = "nav_gesture_bar_lift_dp"
    const val NAV_CUSTOM_BAR_HEIGHT_DP = "nav_custom_bar_height_dp"
    const val NAV_CUSTOM_BAR_COLOR_ENABLED = "nav_custom_bar_color_enabled"
    const val NAV_BAR_LIGHT_COLOR_HEX = "nav_bar_light_color_hex"
    const val NAV_BAR_DARK_COLOR_HEX = "nav_bar_dark_color_hex"
    const val NAV_CUSTOM_BACK_ZONE = "nav_custom_back_zone"
    const val NAV_BACK_WIDTH_SCALE = "nav_back_width_scale"
    const val NAV_BACK_TOP_LIMIT_RATIO = "nav_back_top_limit_ratio"
    const val NAV_BACK_HAPTIC_MODE = "nav_back_haptic_mode"
    const val NAV_FIX_PREDICTIVE_BACK_TRAVEL = "nav_fix_predictive_back_travel"
    const val NAV_HIDDEN_RECENTS_PACKAGES = "nav_hidden_recents_packages"
    const val NAV_ENABLE_ZERO_DEX_NATIVE_PATCH = "nav_enable_zero_dex_native_patch_v2"

    // === Settings & Storage (settings, externalstorage, fileexplorer, photopicker) ===
    const val SET_INJECT_ENTRY = "set_inject_entry"
    const val SET_ENTRY_TITLE = "set_entry_title"
    const val SET_ENTRY_POSITION = "set_entry_position"
    const val SET_QUICK_GRANT_HIGH_RISK = "set_quick_grant_high_risk"
    const val SET_DIRECT_JUMP_HIGH_RISK = "set_direct_jump_high_risk"
    const val SET_UNLOCK_NEVER_SLEEP = "set_unlock_never_sleep"
    const val SET_SHOW_WIFI_PLAINTEXT_PWD = "set_show_wifi_plaintext_pwd"
    const val SET_USB_DEFAULT_NO_DIALOG = "set_usb_default_no_dialog"
    const val SET_MORE_CHANNEL_OPTIONS = "set_more_channel_options"
    const val SET_RESTORE_GOOGLE_CELLULAR_DEBUG = "set_restore_google_cellular_debug"
    const val STG_UNLOCK_ANDROID_DATA = "stg_unlock_android_data"
    const val STG_FILE_SINGLE_LINE = "stg_file_single_line"
    const val STG_BYPASS_PHOTOPICKER = "stg_bypass_photopicker"

    // === Engineering / Module Self Capabilities ===
    const val ENG_HIDE_LAUNCHER_ICON = "eng_hide_launcher_icon"
    const val ENG_ENABLE_HOT_RELOAD = "eng_enable_hot_reload"
    const val ENG_SAFE_MODE_FUSE = "eng_safe_mode_fuse"
    const val ENG_SAFE_MODE_THRESHOLD = "eng_safe_mode_threshold"
    const val ENG_DEXKIT_CACHE_ENABLED = "eng_dexkit_cache_enabled"
    const val ENG_DEXKIT_CACHE_EPOCH = "eng_dexkit_cache_epoch"
}

data class MarketTabOption(val tag: String, @StringRes val labelRes: Int)

object SystemModuleCatalog {
    val marketBottomTabs: List<MarketTabOption> = listOf(
        MarketTabOption("shortplay", R.string.short_dramas),
        MarketTabOption("game", R.string.games),
        MarketTabOption("rank", R.string.rankings_charts),
        MarketTabOption("agent", R.string.ai_agents),
        MarketTabOption("welfare", R.string.rewards),
        MarketTabOption("discover", R.string.discover_categories),
        MarketTabOption("mine", R.string.market_tab_me)
    )

    val declaredScopes: List<Pair<String, Int>> = listOf(
        "system" to R.string.system_framework_corepatch_security_and_background,
        "com.android.systemui" to R.string.system_ui_status_bar_notifications,
        "com.miui.home" to R.string.system_launcher_and_recents,
        "com.miui.packageinstaller" to R.string.package_installer,
        "com.miui.screenshot" to R.string.scope_screenshot,
        "com.xiaomi.market" to R.string.page_app_store,
        "com.android.updater" to R.string.app_system_updates,
        "com.android.providers.downloads" to R.string.download_service,
        "com.android.providers.downloads.ui" to R.string.scope_downloads_ui,
        "com.miui.securitycenter" to R.string.security_and_xsof_anti_fraud,
        "com.miui.guardprovider" to R.string.guardprovider_security_service,
        "com.xiaomi.joyose" to R.string.joyose_cloud_control_service,
        "com.xiaomi.trustservice" to R.string.mitrustservice_security_service,
        "com.miui.analytics" to R.string.xiaomi_analytics_telemetry,
        "com.miui.powerkeeper" to R.string.battery_performance_and_thermal_control,
        "com.android.incallui" to R.string.in_call_screen,
        "com.android.server.telecom" to R.string.telecom_phone_service,
        "com.android.browser" to R.string.xiaomi_browser,
        "com.android.thememanager" to R.string.themes,
        "com.miui.miwallpaper" to R.string.wallpaper_service,
        "com.android.settings" to R.string.settings_entry_injection_and_permissions,
        "com.android.externalstorage" to R.string.external_storage_android_data_access,
        "com.android.fileexplorer" to R.string.app_file_manager,
        "com.android.photopicker" to R.string.photo_picker,
        "com.xiaomi.subscreencenter" to R.string.rear_display_center,
        "com.miui.personalassistant" to R.string.app_vault_left_most_home_page,
        "com.miui.notification" to R.string.notification_management_and_focus_notifications,
        "miui.systemui.plugin" to R.string.system_ui_plugin_control_center,
        "com.xiaomi.aicr" to R.string.hyperai_engine,
        "com.xiaomi.aiservice" to R.string.xiaomi_ai_service,
        "com.miui.contentcatcher" to R.string.content_capture_and_screen_recognition,
        "com.miui.voiceassist" to R.string.app_super_xiaoai,
        "com.android.mms" to R.string.app_messages,
        "com.android.contacts" to R.string.contacts_and_dialer,
        "com.android.phone" to R.string.phone_and_modem_services,
        "com.duokan.phone.remotecontroller" to R.string.mi_remote,
        "com.xiaomi.barrage" to R.string.barrage_notifications,
        "com.miui.backup" to R.string.xiaomi_backup,
        "com.miui.huanji" to R.string.mi_mover,
        "com.miui.cloudservice" to R.string.xiaomi_cloud,
        "com.miui.passwords" to R.string.xiaomi_password_manager,
        "com.fido.asm" to R.string.mi_fido_passkeys,
        "com.miui.phrase" to R.string.frequent_phrases_and_clipboard,
        "com.xiaomi.bluetooth" to R.string.bluetooth_extension_and_hyperisland_pop_ups,
        "com.miui.audiomonitor" to R.string.ai_call_recording_and_audio_monitor,
        "com.miui.carlink" to R.string.carwith,
        "com.milink.service" to R.string.milink_cross_device_service,
        "com.xiaomi.mirror" to R.string.screen_mirroring_and_handoff,
        "com.xiaomi.phone" to R.string.hyperos_call_relay_service,
        "com.xiaomi.mis" to R.string.xiaomi_cross_device_framework,
        "com.miui.securityadd" to R.string.security_components_and_toolbox,
        "com.android.intentresolver" to R.string.system_share_sheet,
        "com.android.quicksearchbox" to R.string.app_global_search,
        "com.android.nfc" to R.string.nfc_service,
        "com.miui.tsmclient" to R.string.xiaomi_smart_card,
        "com.xiaomi.simactivate.service" to R.string.xiaomi_sim_activation_service,
        "com.miui.voicetrigger" to R.string.voice_wake_up_service,
        "com.miui.contentextension" to R.string.xiaomi_taplus
    )
}

data class PackageInstallerConfig(
    val disableAdsAndRecommend: Boolean = false,
    val disableRiskAndSafeMode: Boolean = false,
    val disableInstallCountLimit: Boolean = false,
    val disableCloudVirusScan: Boolean = false,
    val pretendOfflineInstall: Boolean = false,
    val treatAllAsSystemApp: Boolean = false,
    val showExtendedApkInfo: Boolean = false,
    val spoofInstallerSource: String = ""
) {
    fun isAnyActive(): Boolean = disableAdsAndRecommend || disableRiskAndSafeMode ||
        disableInstallCountLimit || disableCloudVirusScan || pretendOfflineInstall ||
        treatAllAsSystemApp || showExtendedApkInfo || spoofInstallerSource.isNotBlank()
}

data class MarketConfig(
    val skipSplashAd: Boolean = false,
    val blockPageAndSearchAds: Boolean = false,
    val blockUpdateDialog: Boolean = false,
    val hideAppSecurityCheck: Boolean = false,
    val disableCustomizeIcon: Boolean = false,
    val forceBottomBarBlur: Boolean = false,
    val hiddenTabs: Set<String> = emptySet(),
    val spoofMarketDevice: String = "",
    val blockBgAppMonitor: Boolean = false
) {
    fun isAnyActive(): Boolean = skipSplashAd || blockPageAndSearchAds || blockUpdateDialog ||
        hideAppSecurityCheck || disableCustomizeIcon || forceBottomBarBlur ||
        hiddenTabs.isNotEmpty() || spoofMarketDevice.isNotBlank() || blockBgAppMonitor
}

data class UpdaterConfig(
    val disableOtaValidate: Boolean = false,
    val allowOlderPatch: Boolean = false,
    val blockAutoUpdateDialog: Boolean = false,
    val blockSotaUpdates: Boolean = false,
    val spoofModDevice: String = "",
    val sotaFilterPackages: String = "",
    val spoofAndroidVersion: String = "",
    val spoofOsVersion: String = ""
) {
    fun isAnyActive(): Boolean = disableOtaValidate || allowOlderPatch || blockAutoUpdateDialog ||
        blockSotaUpdates || spoofModDevice.isNotBlank() ||
        sotaFilterPackages.isNotBlank() || spoofAndroidVersion.isNotBlank() || spoofOsVersion.isNotBlank()
}

data class DownloadsConfig(
    val blockXlDownloadDir: Boolean = false,
    val hideXunleiBrand: Boolean = false,
    val showFullDownloadUrl: Boolean = false
) {
}

data class TelecomConfig(
    val hideVideoCrbt: Boolean = false,
    val floatingAnswerNoFullScreen: Boolean = false,
    val allowCallForwardMmi: Boolean = false
) {
    fun isAnyActive(): Boolean = hideVideoCrbt || floatingAnswerNoFullScreen || allowCallForwardMmi
}

data class BrowserConfig(
    val skipSplashAndAds: Boolean = false,
    val blockUpdateCheck: Boolean = false,
    val hideSimpleHomeHeader: Boolean = false,
    val restoreSearchSelection: Boolean = false,
    val syncClientHintsUa: Boolean = false,
    val fixBackKeyAndDisableBlacklist: Boolean = false,
    val enableDebugAndPreRelease: Boolean = false
) {
    fun isAnyActive(): Boolean = skipSplashAndAds || blockUpdateCheck ||
        hideSimpleHomeHeader || restoreSearchSelection || syncClientHintsUa ||
        fixBackKeyAndDisableBlacklist || enableDebugAndPreRelease
}

data class ThemeManagerConfig(
    val skipSplashAndAds: Boolean = false,
    val unlockFreeAndGuestLimit: Boolean = false,
    val restoreLocalThemeImport: Boolean = false,
    val unlockAiWallpaperEntry: Boolean = false,
    val bypassOldThemeVersionCheck: Boolean = false,
    val loopLockVideoWallpaper: Boolean = false,
    val loopHomeVideoWallpaper: Boolean = false
) {
    fun isAnyActive(): Boolean = skipSplashAndAds || unlockFreeAndGuestLimit ||
        restoreLocalThemeImport || unlockAiWallpaperEntry || bypassOldThemeVersionCheck

    /** Runs in the wallpaper service, not in Themes. */
    fun isVideoLoopActive(): Boolean = loopLockVideoWallpaper || loopHomeVideoWallpaper
}

data class SubScreenConfig(
    val unlockAllAppsAndPin: Boolean = false,
    val customDisplayTimeoutSec: Int = 0,
    val enableLiveBoardAndLyric: Boolean = false,
    val paUnlockUnlimitedWidgets: Boolean = false
) {
    fun isAnyActive(): Boolean = unlockAllAppsAndPin || customDisplayTimeoutSec > 0 ||
        enableLiveBoardAndLyric || paUnlockUnlimitedWidgets
}

data class Island4AndFlashlightConfig(
    val bridgeProgressToIsland: Boolean = false,
    val unlockAiNotifSummaryAndFocus: Boolean = false,
    val enhanceIslandGestures: Boolean = false,
    val lockscreenFlashlightAutoOn: Boolean = false
) {
    fun isAnyActive(): Boolean = bridgeProgressToIsland || unlockAiNotifSummaryAndFocus ||
        enhanceIslandGestures || lockscreenFlashlightAutoOn
}

private fun normalizeZeroOrRange(raw: Int, minVal: Int, maxVal: Int): Int {
    return if (raw <= 0) 0 else raw.coerceIn(minVal, maxVal)
}

data class NotifAndControlCenterConfig(
    val autoExpandNotifications: Boolean = false,
    val disableHistoryNotifFold: Boolean = false,
    val allowNotifPullDownFreeform: Boolean = false,
    val unlockNotifMaxCount: Boolean = false,
    val muteNotifWhenScreenOn: Boolean = false,
    /** The cover of the song behind the media card, among the notifications and in the island. */
    val mediaCover: Boolean = false,
    /** One of [MediaProgress]. */
    val mediaProgress: Int = MediaProgress.SYSTEM,
    val mediaHideOutput: Boolean = false,
    val ccHideEditButton: Boolean = false,
    val ccHideCarrierLabels: Boolean = false,
    /** A tap on a tile that can be used closes the control centre. */
    val ccHideAfterTap: Boolean = false,
    val ccEditTileWidths: Boolean = false,
    val ccCustomTileColumns: Int = 0,
    val ccShowBrightnessAndVolumePct: Boolean = false,
    /** A tap on the icon of the brightness slider switches the automatic brightness. */
    val ccBrightnessIconAuto: Boolean = false,
    val ccShow5gDetailToggle: Boolean = false,
    val ccLayoutOn: Boolean = false,
    /** Written by `CcLayout`, and kept while it is off. */
    val ccLayout: String = "",
    /** How round the cards and sliders are in dp, where HyperOS has 24. At 36 the ones of one row are capsules. */
    val ccCorner: Int = 24,
    val ccTileSquare: Boolean = false,
    /** The buttons for editing and for the power menu above the status icons */
    val ccTopButtons: Boolean = false,
    /** The first devices of the smart home panel in the card that opens it */
    val ccHomeDevices: Boolean = false,
    /** The control centre of Flyme, which has a layout of its own. */
    val ccFlyme: Boolean = false,
    val ccFlymeNoLabels: Boolean = false,
    /** The wallpaper of the lock screen behind the notifications. It follows the finger, or only fades in. */
    val shadeWallpaper: Boolean = false,
    val shadeWallpaperFade: Boolean = false
) {
    /** The module puts the cards of the control centre in their places. */
    val ccArranged get() = ccLayoutOn || ccFlyme

    val changesMediaCard get() = mediaCover || mediaProgress != MediaProgress.SYSTEM || mediaHideOutput

    /** Widths are changed in the editor, which needs its button; an arranged panel does not use it. */
    val ccTileWidthsEditable get() = ccEditTileWidths && !ccArranged

    fun isAnyActive(): Boolean = autoExpandNotifications || disableHistoryNotifFold ||
        allowNotifPullDownFreeform || unlockNotifMaxCount || muteNotifWhenScreenOn || changesMediaCard ||
        ccHideEditButton || ccHideCarrierLabels || ccHideAfterTap || ccEditTileWidths || ccCustomTileColumns > 0 ||
        ccShowBrightnessAndVolumePct || ccBrightnessIconAuto || ccShow5gDetailToggle || ccLayoutOn || ccFlyme || shadeWallpaper

    fun writeTo(editor: SharedPreferences.Editor) {
        editor.putBoolean(SystemPrefKeys.NCC_AUTO_EXPAND_NOTIFS, autoExpandNotifications)
        editor.putBoolean(SystemPrefKeys.NCC_DISABLE_HISTORY_FOLD, disableHistoryNotifFold)
        editor.putBoolean(SystemPrefKeys.NCC_ALLOW_NOTIF_PULL_FREEFORM, allowNotifPullDownFreeform)
        editor.putBoolean(SystemPrefKeys.NCC_UNLOCK_NOTIF_MAX_COUNT, unlockNotifMaxCount)
        editor.putBoolean(SystemPrefKeys.NCC_MUTE_NOTIF_SCREEN_ON, muteNotifWhenScreenOn)
        editor.putBoolean(SystemPrefKeys.NCC_MEDIA_COVER, mediaCover)
        editor.putInt(SystemPrefKeys.NCC_MEDIA_PROGRESS, mediaProgress)
        editor.putBoolean(SystemPrefKeys.NCC_MEDIA_HIDE_OUTPUT, mediaHideOutput)
        editor.putBoolean(SystemPrefKeys.NCC_CC_HIDE_EDIT_BUTTON, ccHideEditButton)
        editor.putBoolean(SystemPrefKeys.NCC_CC_HIDE_CARRIER_LABELS, ccHideCarrierLabels)
        editor.putBoolean(SystemPrefKeys.NCC_CC_HIDE_AFTER_TAP, ccHideAfterTap)
        editor.putBoolean(SystemPrefKeys.NCC_CC_EDIT_TILE_WIDTHS, ccEditTileWidths)
        editor.putInt(SystemPrefKeys.NCC_CC_CUSTOM_TILE_COLUMNS, ccCustomTileColumns)
        editor.putBoolean(SystemPrefKeys.NCC_CC_SHOW_BRIGHTNESS_VOLUME_PCT, ccShowBrightnessAndVolumePct)
        editor.putBoolean(SystemPrefKeys.NCC_CC_BRIGHTNESS_ICON_AUTO, ccBrightnessIconAuto)
        editor.putBoolean(SystemPrefKeys.NCC_CC_SHOW_5G_DETAIL_TOGGLE, ccShow5gDetailToggle)
        editor.putBoolean(SystemPrefKeys.NCC_CC_LAYOUT_ON, ccLayoutOn)
        editor.putString(SystemPrefKeys.NCC_CC_LAYOUT, ccLayout)
        editor.putInt(SystemPrefKeys.NCC_CC_CORNER, ccCorner)
        editor.putBoolean(SystemPrefKeys.NCC_CC_TILE_SQUARE, ccTileSquare)
        editor.putBoolean(SystemPrefKeys.NCC_CC_TOP_BUTTONS, ccTopButtons)
        editor.putBoolean(SystemPrefKeys.NCC_CC_HOME_DEVICES, ccHomeDevices)
        editor.putBoolean(SystemPrefKeys.NCC_CC_FLYME, ccFlyme)
        editor.putBoolean(SystemPrefKeys.NCC_SHADE_WALLPAPER, shadeWallpaper)
        editor.putBoolean(SystemPrefKeys.NCC_SHADE_WALLPAPER_FADE, shadeWallpaperFade)
        editor.putBoolean(SystemPrefKeys.NCC_CC_FLYME_NO_LABELS, ccFlymeNoLabels)
    }

    companion object {
        fun fromPreferences(sp: SharedPreferences) = NotifAndControlCenterConfig(
            autoExpandNotifications = sp.getBoolean(SystemPrefKeys.NCC_AUTO_EXPAND_NOTIFS, false),
            disableHistoryNotifFold = sp.getBoolean(SystemPrefKeys.NCC_DISABLE_HISTORY_FOLD, false),
            allowNotifPullDownFreeform = sp.getBoolean(SystemPrefKeys.NCC_ALLOW_NOTIF_PULL_FREEFORM, false),
            unlockNotifMaxCount = sp.getBoolean(SystemPrefKeys.NCC_UNLOCK_NOTIF_MAX_COUNT, false),
            muteNotifWhenScreenOn = sp.getBoolean(SystemPrefKeys.NCC_MUTE_NOTIF_SCREEN_ON, false),
            mediaCover = sp.getBoolean(SystemPrefKeys.NCC_MEDIA_COVER, false),
            mediaProgress = MediaProgress.clean(sp.getInt(SystemPrefKeys.NCC_MEDIA_PROGRESS, MediaProgress.SYSTEM)),
            mediaHideOutput = sp.getBoolean(SystemPrefKeys.NCC_MEDIA_HIDE_OUTPUT, false),
            ccHideEditButton = sp.getBoolean(SystemPrefKeys.NCC_CC_HIDE_EDIT_BUTTON, false),
            ccHideCarrierLabels = sp.getBoolean(SystemPrefKeys.NCC_CC_HIDE_CARRIER_LABELS, false),
            ccHideAfterTap = sp.getBoolean(SystemPrefKeys.NCC_CC_HIDE_AFTER_TAP, false),
            ccEditTileWidths = sp.getBoolean(SystemPrefKeys.NCC_CC_EDIT_TILE_WIDTHS, false),
            ccCustomTileColumns = normalizeZeroOrRange(
                sp.getInt(SystemPrefKeys.NCC_CC_CUSTOM_TILE_COLUMNS, 0),
                3,
                6
            ),
            ccShowBrightnessAndVolumePct = sp.getBoolean(SystemPrefKeys.NCC_CC_SHOW_BRIGHTNESS_VOLUME_PCT, false),
            ccBrightnessIconAuto = sp.getBoolean(SystemPrefKeys.NCC_CC_BRIGHTNESS_ICON_AUTO, false),
            ccShow5gDetailToggle = sp.getBoolean(SystemPrefKeys.NCC_CC_SHOW_5G_DETAIL_TOGGLE, false),
            ccLayoutOn = sp.getBoolean(SystemPrefKeys.NCC_CC_LAYOUT_ON, false),
            ccLayout = CcLayout.parse(sp.getString(SystemPrefKeys.NCC_CC_LAYOUT, null))?.encode().orEmpty(),
            ccCorner = sp.getInt(SystemPrefKeys.NCC_CC_CORNER, 24).coerceIn(CcLayout.CORNERS),
            ccTileSquare = sp.getBoolean(SystemPrefKeys.NCC_CC_TILE_SQUARE, false),
            ccTopButtons = sp.getBoolean(SystemPrefKeys.NCC_CC_TOP_BUTTONS, false),
            ccHomeDevices = sp.getBoolean(SystemPrefKeys.NCC_CC_HOME_DEVICES, false),
            ccFlyme = sp.getBoolean(SystemPrefKeys.NCC_CC_FLYME, false),
            ccFlymeNoLabels = sp.getBoolean(SystemPrefKeys.NCC_CC_FLYME_NO_LABELS, false),
            shadeWallpaper = sp.getBoolean(SystemPrefKeys.NCC_SHADE_WALLPAPER, false),
            shadeWallpaperFade = sp.getBoolean(SystemPrefKeys.NCC_SHADE_WALLPAPER_FADE, false)
        )
    }
}

data class HyperAiConfig(
    val unlockRecognizeBlacklist: Boolean = false,
    val unlockGlobalAiWritingAndMemory: Boolean = false,
    val removeAllAiWatermarks: Boolean = false,
    val openAiLinksInAnyBrowser: Boolean = false,
    val xiaoaiCustomSearchEngineUrl: String = "",
    val redirectAivsFolder: Boolean = false,
    val voiceTriggerOfflineEnroll: Boolean = false,
    val portalOpenInAnyBrowser: Boolean = false
) {
}

data class ConnectAndAudioConfig(
    val btUnlockIslandPopupWhitelist: Boolean = false,
    val btEnhanceAirPodsAndHeadset: Boolean = false,
    val btUnlockAuracast: Boolean = false,
    val voipUnlockAllAppsRecording: Boolean = false,
    val voipUnlockBtAndDistAudio: Boolean = false,
    val carWithUnlockAllApps: Boolean = false,
    val carWithBypassModelAndCloud: Boolean = false,
    val carWithUnlockResAndFps: Boolean = false,
    val hcUnlockAppleWatchNotifFilter: Boolean = false,
    val hcUnlockMirrorCastAndClipboard: Boolean = false,
    val hcBlockLeboJunkFiles: Boolean = false,
    val hcEnhanceAppleRelayAndAiSummary: Boolean = false
) {
    fun isCarWithActive(): Boolean = carWithUnlockAllApps ||
        carWithBypassModelAndCloud || carWithUnlockResAndFps
}

data class ShareSearchNfcConfig(
    val shareAppFromLauncher: Boolean = false,
    /** See [AppIconNames]. */
    val appIconNames: String = "",
    val shareBlockPinnedXiaoaiAndPin: Boolean = false,
    val shareUseAospStyle: Boolean = false,
    val shareHideMiShare: Boolean = false,
    val sharePinnedPackages: String = "",
    val shareHiddenPackages: String = "",
    val textMenuHiddenPackages: String = "",
    val searchAddBingAndGoogle: Boolean = false,
    val searchCustomEngineName: String = "",
    val searchCustomEngineUrl: String = "",
    val nfcScreenOffDetect: Boolean = false,
    val nfcDisableTapSound: Boolean = false,
    val tsmAutoToggleNfc: Boolean = false,
    val blockSim2RoamActivate: Boolean = false
) {
}

data class CommAndModemConfig(
    val mmsBlockAdsAndButtons: Boolean = false,
    val mmsAutoCopyOtp: Boolean = false,
    val mmsDisableFraudTips: Boolean = false,
    val contactsBlockAds: Boolean = false,
    val phoneUnlockNetworkMenus: Boolean = false,
    val phoneUnlockSmartDualSimAndWlan: Boolean = false,
    val phoneDualSimVolteDataSwitch: Boolean = false,
    val phoneDisableNonDataSimFiveG: Boolean = false
) {
    /** The switches that take effect when the phone app starts. */
    fun needsPhoneRestart(): Boolean = phoneUnlockNetworkMenus ||
        phoneUnlockSmartDualSimAndWlan || phoneDualSimVolteDataSwitch
}

data class UtilitiesAndImeConfig(
    val remoteControllerBlockAds: Boolean = false,
    val barrageUnlockAllApps: Boolean = false,
    val barrageNonClickable: Boolean = false,
    val barrageMaxLength: Int = 0,
    val backupAndHuanjiUnlockAll: Boolean = false,
    val cloudAndPasswordsUnlockSync: Boolean = false,
    val hideStatusBarInScreenshots: Boolean = false,
    val miFidoUnlockPasskeys: Boolean = false,
    val imeUnlockFullScreenBar: Boolean = false,
    val phraseUnlockClipboardLimits: Boolean = false
) {
}

data class SecurityAndAntiFraudConfig(
    val blockXsofFraudDb: Boolean = false,
    val blockXsofSensorMonitor: Boolean = false,
    val denyXsofExternalQuery: Boolean = false,
    val blockPayAndAntiFraudMonitor: Boolean = false,
    val blockGuardApkUpload: Boolean = false,
    val blockGuardPushAndRootReport: Boolean = false,
    val blockJoyoseCloudControl: Boolean = false,
    val blockMiTrustDeviceStatus: Boolean = false,
    val blockMiuiAnalytics: Boolean = false,
    val skipHighRiskCountdown: Boolean = false,
    val blockMalwareAppNotification: Boolean = false,
    val removeAppInfoReportButton: Boolean = false,
    val lockSecurityScore100: Boolean = false,
    val cleanSecurityHomeCards: Boolean = false,
    val skipSecuritySplash: Boolean = false,
    val showBatteryScreenUsage: Boolean = false,
    val showBatteryHiddenAndSystem: Boolean = false,
    val removeChainLaunchDialog: Boolean = false,
    val unlockBubbleWhitelist: Boolean = false,
    val unlockSystemAppNetworkAndBattery: Boolean = false,
    val enhanceAppInfoGeekDetails: Boolean = false,
    val hideLowBattery20Dialog: Boolean = false,
    val cleanSidebarGameVideoToolbox: Boolean = false,
    val appLockShufflePin: Boolean = false,
    val lockScreenShufflePin: Boolean = false,
    val lockScreenSlidePin: Boolean = false,
    val bypassUsbInstallAndA11yGuard: Boolean = false,
    val hideScreenShareIsland: Boolean = false,
    val networkAssistantBypassOffline: Boolean = false,
    val networkAssistantBlockAds: Boolean = false
) {
}

data class FrameworkCoreConfig(
    val corePatchDisableDigestVerify: Boolean = false,
    val corePatchAllowDowngrade: Boolean = false,
    val corePatchAllowMismatchedSign: Boolean = false,
    val corePatchBypassPermissionSign: Boolean = false,
    val corePatchBypassMinSdk: Boolean = false,
    val useNativePackageInstaller: Boolean = false,
    val allowUninstallProtectedApps: Boolean = false,
    val bypassShellInstallCheck: Boolean = false,
    val disableDomainVerification: Boolean = false,
    val disableFlagSecure: Boolean = false,
    val disableStrongAuthTimeout: Boolean = false,
    val allowAllRotations: Boolean = false,
    val forceAdvancedTextureBlur: Boolean = false,
    val hideOverlayAlertNotification: Boolean = false,
    val unlockForceDarkWhitelist: Boolean = false,
    val rotationSuggestionMode: Int = 0,
    val appRefreshRateOn: Boolean = false,
    /** See [AppRefreshRates]. */
    val appRefreshRates: String = "",
    val stopForceMiStoreAndDownload: Boolean = false,
    val customMediaVolumeSteps: Int = 0,
    val disableHighVolumeWarning: Boolean = false,
    val disableThermalKillAndLimit: Boolean = false,
    val disableBackgroundAutoKill: Boolean = false,
    val disableClipboardToast: Boolean = false,
    val disableWakePathTrack: Boolean = false,
    val disableNonThermalDimming: Boolean = false,
    val unlockNavChargingCutoff: Boolean = false,
    val bgClipboardReadWhitelist: String = "",
    val adbWifiKeepAlive: Boolean = false,
    val adbWifiAutoStartOnBoot: Boolean = false,
    val adbFixedTcpPortEnabled: Boolean = false,
    val adbFixedTcpPort: Int = 5555,
    val unlockFreeformLimit: Boolean = false,
    val keepPinnedFreeformActive: Boolean = false,
    /** Floating windows for apps that the system or the app itself does not allow. */
    val forceFreeform: Boolean = false
) {
    fun isFreeformActive(): Boolean = unlockFreeformLimit || keepPinnedFreeformActive || forceFreeform

    fun isCorePatchOrInstallActive(): Boolean = corePatchDisableDigestVerify ||
        corePatchAllowDowngrade || corePatchAllowMismatchedSign || corePatchBypassPermissionSign ||
        corePatchBypassMinSdk || useNativePackageInstaller || allowUninstallProtectedApps ||
        bypassShellInstallCheck || disableDomainVerification

    fun isDisplayOrSecurityActive(): Boolean = disableFlagSecure || disableStrongAuthTimeout ||
        allowAllRotations || forceAdvancedTextureBlur || hideOverlayAlertNotification ||
        unlockForceDarkWhitelist || rotationSuggestionMode != 0 || stopForceMiStoreAndDownload ||
        customMediaVolumeSteps > 0 || disableHighVolumeWarning

    fun isPerfOrBgActive(): Boolean = disableThermalKillAndLimit || disableBackgroundAutoKill ||
        disableClipboardToast || disableWakePathTrack || disableNonThermalDimming ||
        unlockNavChargingCutoff || bgClipboardReadWhitelist.isNotBlank() ||
        adbWifiKeepAlive || adbWifiAutoStartOnBoot || adbFixedTcpPortEnabled
}

data class GestureNavConfig(
    val mBackEnabled: Boolean = false,
    val mBackTap: KeyShortcut = KeyTrigger.MBACK_TAP.standard,
    val mBackHold: KeyShortcut = KeyTrigger.MBACK_HOLD.standard,
    val mBackHaptics: Boolean = true,
    val mBackHoldMs: Int = 0,
    val mBackWidth: Int = 80,
    val hideGestureBar: Boolean = false,
    val customGestureBarSize: Boolean = false,
    val gestureBarWidthScale: Float = 1.0f,
    val gestureBarHeightScale: Float = 1.0f,
    val gestureBarAlpha: Float = 1.0f,
    val disableEdgeBackInLandscape: Boolean = false,
    val disableTaskSnapshotMask: Boolean = false,
    val hideRecentsClearButton: Boolean = false,
    val hideFreeformGestureBar: Boolean = false,
    /** The bar follows a swipe up, by at most [gestureBarLiftDp]. */
    val gestureBarLift: Boolean = false,
    val gestureBarLiftDp: Int = 6,
    /** The bar springs when it is tapped. */
    val gestureBarBounce: Boolean = false,
    val customNavBarHeightDp: Int = 0,
    val customGestureBarColorEnabled: Boolean = false,
    val gestureBarLightColorHex: String = "#FFFFFF",
    val gestureBarDarkColorHex: String = "#000000",
    val customBackGestureZone: Boolean = false,
    val backGestureWidthScale: Float = 1.0f,
    val backGestureTopLimitRatio: Float = 0.0f,
    val backGestureHapticMode: Int = 0,
    val fixPredictiveBackTravel: Boolean = false,
    val hiddenRecentsPackages: String = "",
    val enableZeroDexNativeHomePatch: Boolean = true,
    /** Only those that are not left to the system. */
    val shortcuts: Map<KeyTrigger, KeyShortcut> = emptyMap()
) {
    fun shortcut(trigger: KeyTrigger): KeyShortcut = shortcuts[trigger] ?: KeyShortcut()

    fun with(trigger: KeyTrigger, shortcut: KeyShortcut): GestureNavConfig = copy(
        shortcuts = if (shortcut == KeyShortcut()) shortcuts - trigger else shortcuts + (trigger to shortcut)
    )

    /** Keep the user's original bar settings for when mBack is turned off. */
    val gestureBarHidden: Boolean get() = hideGestureBar && !mBackEnabled
    fun invokes(action: KeyAction) = mBackEnabled && (mBackTap.action == action || mBackHold.action == action)
    val mBackTimeout: Int get() = when {
        mBackHoldMs > 0 -> mBackHoldMs
        mBackHold.action == KeyAction.ASSISTANT -> 500
        else -> 300
    }

    fun isAnyActive(): Boolean = mBackEnabled || hideGestureBar || customGestureBarSize ||
        disableEdgeBackInLandscape || disableTaskSnapshotMask || hideRecentsClearButton ||
        hideFreeformGestureBar || gestureBarLift || gestureBarBounce || customNavBarHeightDp > 0 || customGestureBarColorEnabled ||
        customBackGestureZone || backGestureHapticMode != 0 || fixPredictiveBackTravel ||
        hiddenRecentsPackages.isNotBlank() || shortcuts.isNotEmpty()

    fun writeTo(editor: SharedPreferences.Editor) {
        editor.putBoolean(SystemPrefKeys.NAV_HIDE_GESTURE_BAR, hideGestureBar)
        editor.putBoolean(SystemPrefKeys.NAV_MBACK, mBackEnabled)
        editor.putString(SystemPrefKeys.NAV_MBACK_TAP, mBackTap.encode())
        editor.putString(SystemPrefKeys.NAV_MBACK_HOLD, mBackHold.encode())
        editor.putBoolean(SystemPrefKeys.NAV_MBACK_HAPTICS, mBackHaptics)
        editor.putInt(SystemPrefKeys.NAV_MBACK_HOLD_MS, mBackHoldMs)
        editor.putInt(SystemPrefKeys.NAV_MBACK_WIDTH, mBackWidth)
        editor.putBoolean(SystemPrefKeys.NAV_CUSTOM_BAR_SIZE, customGestureBarSize)
        editor.putFloat(SystemPrefKeys.NAV_BAR_WIDTH_SCALE, gestureBarWidthScale)
        editor.putFloat(SystemPrefKeys.NAV_BAR_HEIGHT_SCALE, gestureBarHeightScale)
        editor.putFloat(SystemPrefKeys.NAV_BAR_ALPHA, gestureBarAlpha)
        editor.putBoolean(SystemPrefKeys.NAV_DISABLE_EDGE_BACK_LAND, disableEdgeBackInLandscape)
        editor.putBoolean(SystemPrefKeys.NAV_DISABLE_SNAPSHOT_MASK, disableTaskSnapshotMask)
        editor.putBoolean(SystemPrefKeys.NAV_HIDE_RECENTS_CLEAR_BTN, hideRecentsClearButton)
        editor.putBoolean(SystemPrefKeys.NAV_HIDE_FREEFORM_GESTURE_BAR, hideFreeformGestureBar)
        editor.putBoolean(SystemPrefKeys.NAV_GESTURE_BAR_LIFT, gestureBarLift)
        editor.putBoolean(SystemPrefKeys.NAV_GESTURE_BAR_BOUNCE, gestureBarBounce)
        editor.putInt(SystemPrefKeys.NAV_GESTURE_BAR_LIFT_DP, gestureBarLiftDp)
        editor.putInt(SystemPrefKeys.NAV_CUSTOM_BAR_HEIGHT_DP, customNavBarHeightDp)
        editor.putBoolean(SystemPrefKeys.NAV_CUSTOM_BAR_COLOR_ENABLED, customGestureBarColorEnabled)
        editor.putString(SystemPrefKeys.NAV_BAR_LIGHT_COLOR_HEX, gestureBarLightColorHex)
        editor.putString(SystemPrefKeys.NAV_BAR_DARK_COLOR_HEX, gestureBarDarkColorHex)
        editor.putBoolean(SystemPrefKeys.NAV_CUSTOM_BACK_ZONE, customBackGestureZone)
        editor.putFloat(SystemPrefKeys.NAV_BACK_WIDTH_SCALE, backGestureWidthScale)
        editor.putFloat(SystemPrefKeys.NAV_BACK_TOP_LIMIT_RATIO, backGestureTopLimitRatio)
        editor.putInt(SystemPrefKeys.NAV_BACK_HAPTIC_MODE, backGestureHapticMode)
        editor.putBoolean(SystemPrefKeys.NAV_FIX_PREDICTIVE_BACK_TRAVEL, fixPredictiveBackTravel)
        editor.putString(SystemPrefKeys.NAV_HIDDEN_RECENTS_PACKAGES, hiddenRecentsPackages)
        editor.putBoolean(SystemPrefKeys.NAV_ENABLE_ZERO_DEX_NATIVE_PATCH, enableZeroDexNativeHomePatch)
        for (trigger in KeyTrigger.shortcuts) editor.putString(trigger.key, shortcut(trigger).encode())
    }

    companion object {
        fun fromPreferences(sp: SharedPreferences) = GestureNavConfig(
            mBackEnabled = sp.getBoolean(SystemPrefKeys.NAV_MBACK, false),
            mBackTap = KeyTrigger.MBACK_TAP.read(sp.getString(SystemPrefKeys.NAV_MBACK_TAP, null)),
            mBackHold = KeyTrigger.MBACK_HOLD.read(sp.getString(SystemPrefKeys.NAV_MBACK_HOLD, null)),
            mBackHaptics = sp.getBoolean(SystemPrefKeys.NAV_MBACK_HAPTICS, true),
            mBackHoldMs = sp.getInt(SystemPrefKeys.NAV_MBACK_HOLD_MS, 0).let { if (it < 200) 0 else it.coerceAtMost(1000) },
            mBackWidth = sp.getInt(SystemPrefKeys.NAV_MBACK_WIDTH, 80).coerceIn(48, 140),
            hideGestureBar = sp.getBoolean(SystemPrefKeys.NAV_HIDE_GESTURE_BAR, false),
            customGestureBarSize = sp.getBoolean(SystemPrefKeys.NAV_CUSTOM_BAR_SIZE, false),
            gestureBarWidthScale = sp.getFloat(SystemPrefKeys.NAV_BAR_WIDTH_SCALE, 1.0f).coerceIn(0.4f, 1.8f),
            gestureBarHeightScale = sp.getFloat(SystemPrefKeys.NAV_BAR_HEIGHT_SCALE, 1.0f).coerceIn(0.5f, 2.2f),
            gestureBarAlpha = sp.getFloat(SystemPrefKeys.NAV_BAR_ALPHA, 1.0f).coerceIn(0.1f, 1.0f),
            disableEdgeBackInLandscape = sp.getBoolean(SystemPrefKeys.NAV_DISABLE_EDGE_BACK_LAND, false),
            disableTaskSnapshotMask = sp.getBoolean(SystemPrefKeys.NAV_DISABLE_SNAPSHOT_MASK, false),
            hideRecentsClearButton = sp.getBoolean(SystemPrefKeys.NAV_HIDE_RECENTS_CLEAR_BTN, false),
            hideFreeformGestureBar = sp.getBoolean(SystemPrefKeys.NAV_HIDE_FREEFORM_GESTURE_BAR, false),
            gestureBarLift = sp.getBoolean(SystemPrefKeys.NAV_GESTURE_BAR_LIFT, false),
            gestureBarBounce = sp.getBoolean(SystemPrefKeys.NAV_GESTURE_BAR_BOUNCE, false),
            gestureBarLiftDp = sp.getInt(SystemPrefKeys.NAV_GESTURE_BAR_LIFT_DP, 6).coerceIn(2, 9),
            customNavBarHeightDp = normalizeZeroOrRange(
                sp.getInt(SystemPrefKeys.NAV_CUSTOM_BAR_HEIGHT_DP, 0),
                8,
                48
            ),
            customGestureBarColorEnabled = sp.getBoolean(SystemPrefKeys.NAV_CUSTOM_BAR_COLOR_ENABLED, false),
            gestureBarLightColorHex = (sp.getString(SystemPrefKeys.NAV_BAR_LIGHT_COLOR_HEX, "#FFFFFF") ?: "#FFFFFF").ifBlank { "#FFFFFF" },
            gestureBarDarkColorHex = (sp.getString(SystemPrefKeys.NAV_BAR_DARK_COLOR_HEX, "#000000") ?: "#000000").ifBlank { "#000000" },
            customBackGestureZone = sp.getBoolean(SystemPrefKeys.NAV_CUSTOM_BACK_ZONE, false),
            backGestureWidthScale = sp.getFloat(SystemPrefKeys.NAV_BACK_WIDTH_SCALE, 1.0f).coerceIn(0.5f, 2.0f),
            backGestureTopLimitRatio = sp.getFloat(SystemPrefKeys.NAV_BACK_TOP_LIMIT_RATIO, 0.0f).coerceIn(0.0f, 0.6f),
            backGestureHapticMode = sp.getInt(SystemPrefKeys.NAV_BACK_HAPTIC_MODE, 0).coerceIn(0, 2),
            fixPredictiveBackTravel = sp.getBoolean(SystemPrefKeys.NAV_FIX_PREDICTIVE_BACK_TRAVEL, false),
            hiddenRecentsPackages = sp.getString(SystemPrefKeys.NAV_HIDDEN_RECENTS_PACKAGES, "") ?: "",
            enableZeroDexNativeHomePatch = sp.getBoolean(SystemPrefKeys.NAV_ENABLE_ZERO_DEX_NATIVE_PATCH, true),
            shortcuts = KeyTrigger.shortcuts.associateWith { it.read(sp.getString(it.key, "")) }
                .filterValues { it != KeyShortcut() }
        )
    }
}

/** One-handed mode as a small screen in a lower corner. */
data class OneHandedConfig(
    val enabled: Boolean = false,
    /** Percent of the size of the screen. */
    val scale: Int = 72,
    val side: Int = SIDE_FOLLOW,
    val marginDp: Int = 0,
    val background: Int = BACKGROUND_WALLPAPER,
    val backgroundColor: Int = 0x000000,
    /** Stays small when another app is opened, also on the way to the home screen. */
    val keepOnSwitch: Boolean = false
) {
    companion object {
        /** On the half of the screen that was swiped. */
        const val SIDE_FOLLOW = 0
        const val SIDE_LEFT = 1
        const val SIDE_RIGHT = 2

        const val BACKGROUND_WALLPAPER = 0
        const val BACKGROUND_COLOR = 1

        val SCALE = 50..90
        val MARGIN = 0..24
    }
}

data class SettingsAndStorageConfig(
    val injectSettingsEntry: Boolean = true,
    val settingsEntryTitle: String = "HyperGO",
    val settingsEntryPosition: Int = 0, // 0=top (below My Device), 1=before More Settings, 2=bottom
    val quickGrantHighRiskPerms: Boolean = false,
    val directJumpHighRiskPerms: Boolean = false,
    val unlockNeverSleepOption: Boolean = false,
    val showWifiPlaintextPassword: Boolean = false,
    val usbDefaultModeNoDialog: Boolean = false,
    /** Importance and lock screen reminders of a notification category. */
    val moreChannelOptions: Boolean = false,
    val restoreGoogleAndCellularDebugEntry: Boolean = false,
    val unlockAndroidDataStorage: Boolean = false,
    val fileExplorerSingleLineFolder: Boolean = false,
    val bypassPhotoPicker: Boolean = false
) {
    fun isSettingsActive(): Boolean = injectSettingsEntry || quickGrantHighRiskPerms ||
        directJumpHighRiskPerms || unlockNeverSleepOption || showWifiPlaintextPassword ||
        usbDefaultModeNoDialog || moreChannelOptions || restoreGoogleAndCellularDebugEntry
}

data class EngineeringConfig(
    val hideLauncherIcon: Boolean = false,
    val enableHotReload: Boolean = false,
    val safeModeFuseEnabled: Boolean = true,
    val safeModeFuseThreshold: Int = 3,
    val dexKitCacheEnabled: Boolean = true,
    val dexKitCacheEpoch: Int = 1
)

data class SystemModulesConfig(
    val packageInstaller: PackageInstallerConfig = PackageInstallerConfig(),
    val market: MarketConfig = MarketConfig(),
    val updater: UpdaterConfig = UpdaterConfig(),
    val downloads: DownloadsConfig = DownloadsConfig(),
    val telecom: TelecomConfig = TelecomConfig(),
    val browser: BrowserConfig = BrowserConfig(),
    val themeManager: ThemeManagerConfig = ThemeManagerConfig(),
    val subScreen: SubScreenConfig = SubScreenConfig(),
    val island4: Island4AndFlashlightConfig = Island4AndFlashlightConfig(),
    val notifCc: NotifAndControlCenterConfig = NotifAndControlCenterConfig(),
    val hyperAi: HyperAiConfig = HyperAiConfig(),
    val connectAudio: ConnectAndAudioConfig = ConnectAndAudioConfig(),
    val shareSearchNfc: ShareSearchNfcConfig = ShareSearchNfcConfig(),
    val commModem: CommAndModemConfig = CommAndModemConfig(),
    val utilitiesIme: UtilitiesAndImeConfig = UtilitiesAndImeConfig(),
    val security: SecurityAndAntiFraudConfig = SecurityAndAntiFraudConfig(),
    val framework: FrameworkCoreConfig = FrameworkCoreConfig(),
    val gestureNav: GestureNavConfig = GestureNavConfig(),
    val flyme: FlymeConfig = FlymeConfig(),
    val settingsStorage: SettingsAndStorageConfig = SettingsAndStorageConfig(),
    val oneHanded: OneHandedConfig = OneHandedConfig(),
    val myDevice: MyDeviceConfig = MyDeviceConfig(),
    val engineering: EngineeringConfig = EngineeringConfig()
) {
    /** A key binding can use a panel without enabling its edge gestures. */
    internal val flymeForButtons = flyme.copy(
        corners = flyme.corners || gestureNav.invokes(KeyAction.CORNER),
        index = flyme.index || gestureNav.invokes(KeyAction.INDEX),
        hover = flyme.hover || gestureNav.invokes(KeyAction.HOVER)
    )

    fun writeTo(editor: SharedPreferences.Editor) {
        // PackageInstaller
        editor.putBoolean(SystemPrefKeys.PKG_DISABLE_ADS, packageInstaller.disableAdsAndRecommend)
        editor.putBoolean(SystemPrefKeys.PKG_DISABLE_RISK_SAFE, packageInstaller.disableRiskAndSafeMode)
        editor.putBoolean(SystemPrefKeys.PKG_DISABLE_COUNT_LIMIT, packageInstaller.disableInstallCountLimit)
        editor.putBoolean(SystemPrefKeys.PKG_DISABLE_CLOUD_SCAN, packageInstaller.disableCloudVirusScan)
        editor.putBoolean(SystemPrefKeys.PKG_PRETEND_OFFLINE, packageInstaller.pretendOfflineInstall)
        editor.putBoolean(SystemPrefKeys.PKG_TREAT_AS_SYSTEM, packageInstaller.treatAllAsSystemApp)
        editor.putBoolean(SystemPrefKeys.PKG_SHOW_EXTENDED_INFO, packageInstaller.showExtendedApkInfo)
        editor.putString(SystemPrefKeys.PKG_SPOOF_SOURCE, packageInstaller.spoofInstallerSource)

        // Market
        editor.putBoolean(SystemPrefKeys.MKT_SKIP_SPLASH, market.skipSplashAd)
        editor.putBoolean(SystemPrefKeys.MKT_BLOCK_ADS, market.blockPageAndSearchAds)
        editor.putBoolean(SystemPrefKeys.MKT_BLOCK_UPDATE_DIALOG, market.blockUpdateDialog)
        editor.putBoolean(SystemPrefKeys.MKT_HIDE_APP_SECURITY, market.hideAppSecurityCheck)
        editor.putBoolean(SystemPrefKeys.MKT_DISABLE_CUSTOM_ICON, market.disableCustomizeIcon)
        editor.putBoolean(SystemPrefKeys.MKT_FORCE_BOTTOM_BLUR, market.forceBottomBarBlur)
        editor.putString(SystemPrefKeys.MKT_HIDDEN_TABS, market.hiddenTabs.joinToString(","))
        editor.putString(SystemPrefKeys.MKT_SPOOF_DEVICE, market.spoofMarketDevice)
        editor.putBoolean(SystemPrefKeys.MKT_BLOCK_BG_APP_MONITOR, market.blockBgAppMonitor)

        // Updater
        editor.putBoolean(SystemPrefKeys.UPD_DISABLE_OTA_VALIDATE, updater.disableOtaValidate)
        editor.putBoolean(SystemPrefKeys.UPD_ALLOW_OLDER_PATCH, updater.allowOlderPatch)
        editor.putBoolean(SystemPrefKeys.UPD_BLOCK_AUTO_UPDATE, updater.blockAutoUpdateDialog)
        editor.putBoolean(SystemPrefKeys.UPD_BLOCK_SOTA, updater.blockSotaUpdates)
        editor.putString(SystemPrefKeys.UPD_SPOOF_MOD_DEVICE, updater.spoofModDevice)
        editor.putString(SystemPrefKeys.UPD_SOTA_FILTER_PACKAGES, updater.sotaFilterPackages)
        editor.putString(SystemPrefKeys.UPD_SPOOF_ANDROID_VERSION, updater.spoofAndroidVersion)
        editor.putString(SystemPrefKeys.UPD_SPOOF_OS_VERSION, updater.spoofOsVersion)

        // Downloads
        editor.putBoolean(SystemPrefKeys.DL_BLOCK_XL_DIR, downloads.blockXlDownloadDir)
        editor.putBoolean(SystemPrefKeys.DL_HIDE_XUNLEI_BRAND, downloads.hideXunleiBrand)
        editor.putBoolean(SystemPrefKeys.DL_SHOW_FULL_URL, downloads.showFullDownloadUrl)

        // Telecom & InCallUI
        editor.putBoolean(SystemPrefKeys.TEL_HIDE_VIDEO_CRBT, telecom.hideVideoCrbt)
        editor.putBoolean(SystemPrefKeys.TEL_FLOATING_ANSWER_NO_FULLSCREEN, telecom.floatingAnswerNoFullScreen)
        editor.putBoolean(SystemPrefKeys.TEL_ALLOW_CALL_FORWARD_MMI, telecom.allowCallForwardMmi)

        // Browser
        editor.putBoolean(SystemPrefKeys.BRW_SKIP_SPLASH_ADS, browser.skipSplashAndAds)
        editor.putBoolean(SystemPrefKeys.BRW_BLOCK_UPDATE_CHECK, browser.blockUpdateCheck)
        editor.putBoolean(SystemPrefKeys.BRW_HIDE_SIMPLE_HOME_HEADER, browser.hideSimpleHomeHeader)
        editor.putBoolean(SystemPrefKeys.BRW_RESTORE_SEARCH_SELECTION, browser.restoreSearchSelection)
        editor.putBoolean(SystemPrefKeys.BRW_SYNC_CLIENT_HINTS_UA, browser.syncClientHintsUa)
        editor.putBoolean(SystemPrefKeys.BRW_FIX_BACK_DISABLE_BLACKLIST, browser.fixBackKeyAndDisableBlacklist)
        editor.putBoolean(SystemPrefKeys.BRW_ENABLE_DEBUG_PRERELEASE, browser.enableDebugAndPreRelease)

        // Theme Manager
        editor.putBoolean(SystemPrefKeys.THM_SKIP_SPLASH_ADS, themeManager.skipSplashAndAds)
        editor.putBoolean(SystemPrefKeys.THM_UNLOCK_FREE_GUEST_LIMIT, themeManager.unlockFreeAndGuestLimit)
        editor.putBoolean(SystemPrefKeys.THM_RESTORE_LOCAL_IMPORT, themeManager.restoreLocalThemeImport)
        editor.putBoolean(SystemPrefKeys.THM_UNLOCK_AI_WALLPAPER, themeManager.unlockAiWallpaperEntry)
        editor.putBoolean(SystemPrefKeys.THM_LOOP_LOCK_VIDEO, themeManager.loopLockVideoWallpaper)
        editor.putBoolean(SystemPrefKeys.THM_LOOP_HOME_VIDEO, themeManager.loopHomeVideoWallpaper)
        editor.putBoolean(SystemPrefKeys.THM_BYPASS_OLD_VERSION_CHECK, themeManager.bypassOldThemeVersionCheck)

        // SubScreen Rear Display & PersonalAssistant
        editor.putBoolean(SystemPrefKeys.SUB_UNLOCK_ALL_APPS_PIN, subScreen.unlockAllAppsAndPin)
        editor.putInt(SystemPrefKeys.SUB_CUSTOM_DISPLAY_TIMEOUT_SEC, subScreen.customDisplayTimeoutSec)
        editor.putBoolean(SystemPrefKeys.SUB_ENABLE_LIVE_BOARD_LYRIC, subScreen.enableLiveBoardAndLyric)
        editor.putBoolean(SystemPrefKeys.SUB_PA_UNLOCK_UNLIMITED_WIDGETS, subScreen.paUnlockUnlimitedWidgets)

        // Island 4.0 & Lockscreen Flashlight
        editor.putBoolean(SystemPrefKeys.ISL4_BRIDGE_PROGRESS_TO_ISLAND, island4.bridgeProgressToIsland)
        editor.putBoolean(SystemPrefKeys.ISL4_UNLOCK_AI_NOTIF_SUMMARY_FOCUS, island4.unlockAiNotifSummaryAndFocus)
        editor.putBoolean(SystemPrefKeys.ISL4_ENHANCE_ISLAND_GESTURES, island4.enhanceIslandGestures)
        editor.putBoolean(SystemPrefKeys.ISL4_LOCKSCREEN_FLASHLIGHT_AUTO_ON, island4.lockscreenFlashlightAutoOn)

        // Notification & Control Center 4.0
        notifCc.writeTo(editor)

        // HyperOS 4 AI Suite, VoiceTrigger & Portal
        editor.putBoolean(SystemPrefKeys.HAI_UNLOCK_RECOGNIZE_BLACKLIST, hyperAi.unlockRecognizeBlacklist)
        editor.putBoolean(SystemPrefKeys.HAI_UNLOCK_GLOBAL_WRITING_MEMORY, hyperAi.unlockGlobalAiWritingAndMemory)
        editor.putBoolean(SystemPrefKeys.HAI_REMOVE_ALL_AI_WATERMARKS, hyperAi.removeAllAiWatermarks)
        editor.putBoolean(SystemPrefKeys.HAI_OPEN_LINKS_ANY_BROWSER, hyperAi.openAiLinksInAnyBrowser)
        editor.putString(SystemPrefKeys.HAI_XIAOAI_CUSTOM_SEARCH_URL, hyperAi.xiaoaiCustomSearchEngineUrl)
        editor.putBoolean(SystemPrefKeys.HAI_REDIRECT_AIVS_FOLDER, hyperAi.redirectAivsFolder)
        editor.putBoolean(SystemPrefKeys.HAI_VOICE_TRIGGER_OFFLINE_ENROLL, hyperAi.voiceTriggerOfflineEnroll)
        editor.putBoolean(SystemPrefKeys.HAI_PORTAL_OPEN_ANY_BROWSER, hyperAi.portalOpenInAnyBrowser)

        // Bluetooth, VoIP, CarWith & HyperConnect
        editor.putBoolean(SystemPrefKeys.CON_BT_UNLOCK_ISLAND_POPUP, connectAudio.btUnlockIslandPopupWhitelist)
        editor.putBoolean(SystemPrefKeys.CON_BT_ENHANCE_AIRPODS_HEADSET, connectAudio.btEnhanceAirPodsAndHeadset)
        editor.putBoolean(SystemPrefKeys.CON_BT_UNLOCK_AURACAST, connectAudio.btUnlockAuracast)
        editor.putBoolean(SystemPrefKeys.CON_VOIP_UNLOCK_ALL_APPS_REC, connectAudio.voipUnlockAllAppsRecording)
        editor.putBoolean(SystemPrefKeys.CON_VOIP_UNLOCK_BT_DIST_AUDIO, connectAudio.voipUnlockBtAndDistAudio)
        editor.putBoolean(SystemPrefKeys.CON_CARWITH_UNLOCK_ALL_APPS, connectAudio.carWithUnlockAllApps)
        editor.putBoolean(SystemPrefKeys.CON_CARWITH_BYPASS_MODEL_CLOUD, connectAudio.carWithBypassModelAndCloud)
        editor.putBoolean(SystemPrefKeys.CON_CARWITH_UNLOCK_RES_FPS, connectAudio.carWithUnlockResAndFps)
        editor.putBoolean(SystemPrefKeys.CON_HC_UNLOCK_AW_NOTIF_FILTER, connectAudio.hcUnlockAppleWatchNotifFilter)
        editor.putBoolean(SystemPrefKeys.CON_HC_UNLOCK_MIRROR_CAST_CLIP, connectAudio.hcUnlockMirrorCastAndClipboard)
        editor.putBoolean(SystemPrefKeys.CON_HC_BLOCK_LEBO_JUNK, connectAudio.hcBlockLeboJunkFiles)
        editor.putBoolean(SystemPrefKeys.CON_HC_ENHANCE_APPLE_RELAY_AI, connectAudio.hcEnhanceAppleRelayAndAiSummary)

        // Share Sheet, Search, NFC & SIM Roaming
        editor.putBoolean(SystemPrefKeys.SSN_SHARE_APP_FROM_LAUNCHER, shareSearchNfc.shareAppFromLauncher)
        editor.putString(SystemPrefKeys.SSN_APP_ICON_NAMES, shareSearchNfc.appIconNames)
        editor.putBoolean(SystemPrefKeys.SSN_SHARE_BLOCK_PINNED_XIAOAI, shareSearchNfc.shareBlockPinnedXiaoaiAndPin)
        editor.putBoolean(SystemPrefKeys.SSN_SHARE_USE_AOSP_STYLE, shareSearchNfc.shareUseAospStyle)
        editor.putBoolean(SystemPrefKeys.SSN_SHARE_HIDE_MI_SHARE, shareSearchNfc.shareHideMiShare)
        editor.putString(SystemPrefKeys.SSN_SHARE_PINNED_PACKAGES, shareSearchNfc.sharePinnedPackages)
        editor.putString(SystemPrefKeys.SSN_SHARE_HIDDEN_PACKAGES, shareSearchNfc.shareHiddenPackages)
        editor.putString(SystemPrefKeys.SSN_TEXT_MENU_HIDDEN_PACKAGES, shareSearchNfc.textMenuHiddenPackages)
        editor.putBoolean(SystemPrefKeys.SSN_SEARCH_ADD_BING_GOOGLE, shareSearchNfc.searchAddBingAndGoogle)
        editor.putString(SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_NAME, shareSearchNfc.searchCustomEngineName)
        editor.putString(SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_URL, shareSearchNfc.searchCustomEngineUrl)
        editor.putBoolean(SystemPrefKeys.SSN_NFC_SCREEN_OFF_DETECT, shareSearchNfc.nfcScreenOffDetect)
        editor.putBoolean(SystemPrefKeys.SSN_NFC_DISABLE_TAP_SOUND, shareSearchNfc.nfcDisableTapSound)
        editor.putBoolean(SystemPrefKeys.SSN_TSM_AUTO_TOGGLE_NFC, shareSearchNfc.tsmAutoToggleNfc)
        editor.putBoolean(SystemPrefKeys.SSN_BLOCK_SIM2_ROAM_ACTIVATE, shareSearchNfc.blockSim2RoamActivate)

        // Messaging, Contacts & Modem
        editor.putBoolean(SystemPrefKeys.COM_MMS_BLOCK_ADS_BUTTONS, commModem.mmsBlockAdsAndButtons)
        editor.putBoolean(SystemPrefKeys.COM_MMS_AUTO_COPY_OTP, commModem.mmsAutoCopyOtp)
        editor.putBoolean(SystemPrefKeys.COM_MMS_DISABLE_FRAUD_TIPS, commModem.mmsDisableFraudTips)
        editor.putBoolean(SystemPrefKeys.COM_CONTACTS_BLOCK_ADS, commModem.contactsBlockAds)
        editor.putBoolean(SystemPrefKeys.COM_PHONE_UNLOCK_NETWORK_MENUS, commModem.phoneUnlockNetworkMenus)
        editor.putBoolean(SystemPrefKeys.COM_PHONE_UNLOCK_SMART_DUAL_SIM_WLAN, commModem.phoneUnlockSmartDualSimAndWlan)
        editor.putBoolean(SystemPrefKeys.COM_PHONE_DUAL_SIM_VOLTE_DATA_SWITCH, commModem.phoneDualSimVolteDataSwitch)
        editor.putBoolean(SystemPrefKeys.COM_PHONE_DISABLE_NON_DATA_SIM_5G, commModem.phoneDisableNonDataSimFiveG)

        // Utilities & IME
        editor.putBoolean(SystemPrefKeys.UTL_REMOTE_BLOCK_ADS, utilitiesIme.remoteControllerBlockAds)
        editor.putBoolean(SystemPrefKeys.UTL_BARRAGE_UNLOCK_ALL_APPS, utilitiesIme.barrageUnlockAllApps)
        editor.putBoolean(SystemPrefKeys.UTL_BARRAGE_NON_CLICKABLE, utilitiesIme.barrageNonClickable)
        editor.putInt(SystemPrefKeys.UTL_BARRAGE_MAX_LENGTH, utilitiesIme.barrageMaxLength)
        editor.putBoolean(SystemPrefKeys.UTL_BACKUP_HUANJI_UNLOCK_ALL, utilitiesIme.backupAndHuanjiUnlockAll)
        editor.putBoolean(SystemPrefKeys.UTL_CLOUD_PASSWORDS_UNLOCK_SYNC, utilitiesIme.cloudAndPasswordsUnlockSync)
        editor.putBoolean(SystemPrefKeys.UTL_SCREENSHOT_HIDE_STATUS_BAR, utilitiesIme.hideStatusBarInScreenshots)
        editor.putBoolean(SystemPrefKeys.UTL_MIFIDO_UNLOCK_PASSKEYS, utilitiesIme.miFidoUnlockPasskeys)
        editor.putBoolean(SystemPrefKeys.UTL_IME_UNLOCK_FULLSCREEN_BAR, utilitiesIme.imeUnlockFullScreenBar)
        editor.putBoolean(SystemPrefKeys.UTL_PHRASE_UNLOCK_CLIPBOARD_LIMITS, utilitiesIme.phraseUnlockClipboardLimits)

        // Security & Anti-Fraud
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_XSOF_DB, security.blockXsofFraudDb)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_XSOF_MONITOR, security.blockXsofSensorMonitor)
        editor.putBoolean(SystemPrefKeys.SEC_DENY_XSOF_QUERY, security.denyXsofExternalQuery)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_PAY_ANTIFRAUD, security.blockPayAndAntiFraudMonitor)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_GUARD_UPLOAD, security.blockGuardApkUpload)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_GUARD_PUSH_ROOT, security.blockGuardPushAndRootReport)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_JOYOSE_CLOUD, security.blockJoyoseCloudControl)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_MITRUST, security.blockMiTrustDeviceStatus)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_ANALYTICS, security.blockMiuiAnalytics)
        editor.putBoolean(SystemPrefKeys.SEC_SKIP_COUNTDOWN, security.skipHighRiskCountdown)
        editor.putBoolean(SystemPrefKeys.SEC_BLOCK_MALWARE_NOTIF, security.blockMalwareAppNotification)
        editor.putBoolean(SystemPrefKeys.SEC_REMOVE_REPORT_BTN, security.removeAppInfoReportButton)
        editor.putBoolean(SystemPrefKeys.SEC_LOCK_SCORE_100, security.lockSecurityScore100)
        editor.putBoolean(SystemPrefKeys.SEC_CLEAN_HOME_CARDS, security.cleanSecurityHomeCards)
        editor.putBoolean(SystemPrefKeys.SEC_SKIP_SPLASH, security.skipSecuritySplash)
        editor.putBoolean(SystemPrefKeys.SEC_SHOW_BATTERY_SCREEN_USAGE, security.showBatteryScreenUsage)
        editor.putBoolean(SystemPrefKeys.SEC_SHOW_BATTERY_HIDDEN_SYSTEM, security.showBatteryHiddenAndSystem)
        editor.putBoolean(SystemPrefKeys.SEC_REMOVE_CHAIN_LAUNCH_DIALOG, security.removeChainLaunchDialog)
        editor.putBoolean(SystemPrefKeys.SEC_UNLOCK_BUBBLE_WHITELIST, security.unlockBubbleWhitelist)
        editor.putBoolean(SystemPrefKeys.SEC_UNLOCK_SYS_APP_NET_BATTERY, security.unlockSystemAppNetworkAndBattery)
        editor.putBoolean(SystemPrefKeys.SEC_ENHANCE_APP_INFO_GEEK, security.enhanceAppInfoGeekDetails)
        editor.putBoolean(SystemPrefKeys.SEC_HIDE_LOW_BATTERY_20_DIALOG, security.hideLowBattery20Dialog)
        editor.putBoolean(SystemPrefKeys.SEC_CLEAN_SIDEBAR_GAME_VIDEO, security.cleanSidebarGameVideoToolbox)
        editor.putBoolean(SystemPrefKeys.SEC_APPLOCK_SHUFFLE_PIN, security.appLockShufflePin)
        editor.putBoolean(SystemPrefKeys.SEC_LOCK_SCREEN_SHUFFLE_PIN, security.lockScreenShufflePin)
        editor.putBoolean(SystemPrefKeys.SEC_LOCK_SCREEN_SLIDE_PIN, security.lockScreenSlidePin)
        editor.putBoolean(SystemPrefKeys.SEC_BYPASS_USB_INSTALL_A11Y, security.bypassUsbInstallAndA11yGuard)
        editor.putBoolean(SystemPrefKeys.SEC_HIDE_SCREEN_SHARE_ISLAND, security.hideScreenShareIsland)
        editor.putBoolean(SystemPrefKeys.SEC_NA_BYPASS_OFFLINE, security.networkAssistantBypassOffline)
        editor.putBoolean(SystemPrefKeys.SEC_NA_BLOCK_ADS, security.networkAssistantBlockAds)

        // Framework
        editor.putBoolean(SystemPrefKeys.FW_COREPATCH_DIGEST, framework.corePatchDisableDigestVerify)
        editor.putBoolean(SystemPrefKeys.FW_COREPATCH_DOWNGRADE, framework.corePatchAllowDowngrade)
        editor.putBoolean(SystemPrefKeys.FW_COREPATCH_SIGN, framework.corePatchAllowMismatchedSign)
        editor.putBoolean(SystemPrefKeys.FW_COREPATCH_PERM_SIGN, framework.corePatchBypassPermissionSign)
        editor.putBoolean(SystemPrefKeys.FW_COREPATCH_MIN_SDK, framework.corePatchBypassMinSdk)
        editor.putBoolean(SystemPrefKeys.FW_USE_NATIVE_INSTALLER, framework.useNativePackageInstaller)
        editor.putBoolean(SystemPrefKeys.FW_ALLOW_UNINSTALL_PROTECTED, framework.allowUninstallProtectedApps)
        editor.putBoolean(SystemPrefKeys.FW_BYPASS_SHELL_INSTALL, framework.bypassShellInstallCheck)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_DOMAIN_VERIFY, framework.disableDomainVerification)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_FLAG_SECURE, framework.disableFlagSecure)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_STRONG_AUTH, framework.disableStrongAuthTimeout)
        editor.putBoolean(SystemPrefKeys.FW_ALLOW_ALL_ROTATIONS, framework.allowAllRotations)
        editor.putBoolean(SystemPrefKeys.FW_FORCE_ADVANCED_TEXTURE, framework.forceAdvancedTextureBlur)
        editor.putBoolean(SystemPrefKeys.FW_HIDE_OVERLAY_NOTIF, framework.hideOverlayAlertNotification)
        editor.putBoolean(SystemPrefKeys.FW_UNLOCK_FORCE_DARK_WHITELIST, framework.unlockForceDarkWhitelist)
        editor.putInt(SystemPrefKeys.FW_ROTATION_SUGGESTION_MODE, framework.rotationSuggestionMode)
        editor.putBoolean(SystemPrefKeys.FW_APP_REFRESH_RATE_ON, framework.appRefreshRateOn)
        editor.putString(SystemPrefKeys.FW_APP_REFRESH_RATES, framework.appRefreshRates)
        editor.putBoolean(SystemPrefKeys.FW_STOP_FORCE_MISTORE_DOWNLOAD, framework.stopForceMiStoreAndDownload)
        editor.putInt(SystemPrefKeys.FW_CUSTOM_MEDIA_VOLUME_STEPS, framework.customMediaVolumeSteps)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_HIGH_VOLUME_WARNING, framework.disableHighVolumeWarning)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_THERMAL_LIMIT, framework.disableThermalKillAndLimit)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_BG_KILL, framework.disableBackgroundAutoKill)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_CLIPBOARD_TOAST, framework.disableClipboardToast)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_WAKEPATH, framework.disableWakePathTrack)
        editor.putBoolean(SystemPrefKeys.FW_DISABLE_NON_THERMAL_DIMMING, framework.disableNonThermalDimming)
        editor.putBoolean(SystemPrefKeys.FW_UNLOCK_NAV_CHARGING_CUTOFF, framework.unlockNavChargingCutoff)
        editor.putString(SystemPrefKeys.FW_BG_CLIPBOARD_READ_WHITELIST, framework.bgClipboardReadWhitelist)
        editor.putBoolean(SystemPrefKeys.FW_ADB_WIFI_KEEP_ALIVE, framework.adbWifiKeepAlive)
        editor.putBoolean(SystemPrefKeys.FW_ADB_WIFI_AUTO_START_ON_BOOT, framework.adbWifiAutoStartOnBoot)
        editor.putBoolean(SystemPrefKeys.FW_ADB_FIXED_TCP_PORT_ENABLED, framework.adbFixedTcpPortEnabled)
        editor.putInt(SystemPrefKeys.FW_ADB_FIXED_TCP_PORT, framework.adbFixedTcpPort.coerceIn(1024, 65535))
        editor.putBoolean(SystemPrefKeys.FW_UNLOCK_FREEFORM_LIMIT, framework.unlockFreeformLimit)
        editor.putBoolean(SystemPrefKeys.FW_KEEP_PINNED_FREEFORM_ACTIVE, framework.keepPinnedFreeformActive)
        editor.putBoolean(SystemPrefKeys.FW_FORCE_FREEFORM, framework.forceFreeform)

        // Gesture & Navigation
        gestureNav.writeTo(editor)
        flyme.writeTo(editor)

        // Settings & Storage
        editor.putBoolean(SystemPrefKeys.SET_INJECT_ENTRY, settingsStorage.injectSettingsEntry)
        editor.putString(SystemPrefKeys.SET_ENTRY_TITLE, settingsStorage.settingsEntryTitle)
        editor.putInt(SystemPrefKeys.SET_ENTRY_POSITION, settingsStorage.settingsEntryPosition)
        editor.putBoolean(SystemPrefKeys.SET_QUICK_GRANT_HIGH_RISK, settingsStorage.quickGrantHighRiskPerms)
        editor.putBoolean(SystemPrefKeys.SET_DIRECT_JUMP_HIGH_RISK, settingsStorage.directJumpHighRiskPerms)
        editor.putBoolean(SystemPrefKeys.SET_UNLOCK_NEVER_SLEEP, settingsStorage.unlockNeverSleepOption)
        editor.putBoolean(SystemPrefKeys.SET_SHOW_WIFI_PLAINTEXT_PWD, settingsStorage.showWifiPlaintextPassword)
        editor.putBoolean(SystemPrefKeys.SET_USB_DEFAULT_NO_DIALOG, settingsStorage.usbDefaultModeNoDialog)
        editor.putBoolean(SystemPrefKeys.SET_MORE_CHANNEL_OPTIONS, settingsStorage.moreChannelOptions)
        editor.putBoolean(SystemPrefKeys.SET_RESTORE_GOOGLE_CELLULAR_DEBUG, settingsStorage.restoreGoogleAndCellularDebugEntry)
        editor.putBoolean(SystemPrefKeys.STG_UNLOCK_ANDROID_DATA, settingsStorage.unlockAndroidDataStorage)
        editor.putBoolean(SystemPrefKeys.STG_FILE_SINGLE_LINE, settingsStorage.fileExplorerSingleLineFolder)
        editor.putBoolean(SystemPrefKeys.STG_BYPASS_PHOTOPICKER, settingsStorage.bypassPhotoPicker)
        myDevice.writeTo(editor)

        // One-handed mode
        editor.putBoolean(SystemPrefKeys.OH_ENABLED, oneHanded.enabled)
        editor.putInt(SystemPrefKeys.OH_SCALE, oneHanded.scale)
        editor.putInt(SystemPrefKeys.OH_SIDE, oneHanded.side)
        editor.putInt(SystemPrefKeys.OH_MARGIN, oneHanded.marginDp)
        editor.putInt(SystemPrefKeys.OH_BACKGROUND, oneHanded.background)
        editor.putInt(SystemPrefKeys.OH_BACKGROUND_COLOR, oneHanded.backgroundColor)
        editor.putBoolean(SystemPrefKeys.OH_KEEP_ON_SWITCH, oneHanded.keepOnSwitch)

        // Engineering
        editor.putBoolean(SystemPrefKeys.ENG_HIDE_LAUNCHER_ICON, engineering.hideLauncherIcon)
        editor.putBoolean(SystemPrefKeys.ENG_ENABLE_HOT_RELOAD, engineering.enableHotReload)
        editor.putBoolean(SystemPrefKeys.ENG_SAFE_MODE_FUSE, engineering.safeModeFuseEnabled)
        editor.putInt(SystemPrefKeys.ENG_SAFE_MODE_THRESHOLD, engineering.safeModeFuseThreshold)
        editor.putBoolean(SystemPrefKeys.ENG_DEXKIT_CACHE_ENABLED, engineering.dexKitCacheEnabled)
        editor.putInt(SystemPrefKeys.ENG_DEXKIT_CACHE_EPOCH, engineering.dexKitCacheEpoch)
    }

    companion object {
        /** The saved settings, or those with every feature off while HyperGO is paused. */
        fun inForce(sp: SharedPreferences): SystemModulesConfig {
            val saved = fromPreferences(sp)
            if (sp.getBoolean(PrefKeys.MODULE_ENABLED, true)) return saved
            return SystemModulesConfig(
                // On by default.
                settingsStorage = SettingsAndStorageConfig(injectSettingsEntry = false),
                // On by default as well, but the launcher is told of the pause separately.
                gestureNav = GestureNavConfig(enableZeroDexNativeHomePatch = saved.gestureNav.enableZeroDexNativeHomePatch),
                // A small screen that is there at this moment still has to go back the way it came.
                oneHanded = saved.oneHanded.copy(enabled = false),
                flyme = FlymeConfig(duration = saved.flyme.duration),
                // The protection against crashes and the cache belong to HyperGO itself.
                engineering = saved.engineering
            )
        }

        fun fromPreferences(sp: SharedPreferences): SystemModulesConfig {
            return SystemModulesConfig(
                packageInstaller = PackageInstallerConfig(
                    disableAdsAndRecommend = sp.getBoolean(SystemPrefKeys.PKG_DISABLE_ADS, false),
                    disableRiskAndSafeMode = sp.getBoolean(SystemPrefKeys.PKG_DISABLE_RISK_SAFE, false),
                    disableInstallCountLimit = sp.getBoolean(SystemPrefKeys.PKG_DISABLE_COUNT_LIMIT, false),
                    disableCloudVirusScan = sp.getBoolean(SystemPrefKeys.PKG_DISABLE_CLOUD_SCAN, false),
                    pretendOfflineInstall = sp.getBoolean(SystemPrefKeys.PKG_PRETEND_OFFLINE, false),
                    treatAllAsSystemApp = sp.getBoolean(SystemPrefKeys.PKG_TREAT_AS_SYSTEM, false),
                    showExtendedApkInfo = sp.getBoolean(SystemPrefKeys.PKG_SHOW_EXTENDED_INFO, false),
                    spoofInstallerSource = sp.getString(SystemPrefKeys.PKG_SPOOF_SOURCE, "") ?: ""
                ),
                market = MarketConfig(
                    skipSplashAd = sp.getBoolean(SystemPrefKeys.MKT_SKIP_SPLASH, false),
                    blockPageAndSearchAds = sp.getBoolean(SystemPrefKeys.MKT_BLOCK_ADS, false),
                    blockUpdateDialog = sp.getBoolean(SystemPrefKeys.MKT_BLOCK_UPDATE_DIALOG, false),
                    hideAppSecurityCheck = sp.getBoolean(SystemPrefKeys.MKT_HIDE_APP_SECURITY, false),
                    disableCustomizeIcon = sp.getBoolean(SystemPrefKeys.MKT_DISABLE_CUSTOM_ICON, false),
                    forceBottomBarBlur = sp.getBoolean(SystemPrefKeys.MKT_FORCE_BOTTOM_BLUR, false),
                    hiddenTabs = csvList(sp.getString(SystemPrefKeys.MKT_HIDDEN_TABS, "")).toSet(),
                    spoofMarketDevice = sp.getString(SystemPrefKeys.MKT_SPOOF_DEVICE, "") ?: "",
                    blockBgAppMonitor = sp.getBoolean(SystemPrefKeys.MKT_BLOCK_BG_APP_MONITOR, false)
                ),
                updater = UpdaterConfig(
                    disableOtaValidate = sp.getBoolean(SystemPrefKeys.UPD_DISABLE_OTA_VALIDATE, false),
                    allowOlderPatch = sp.getBoolean(SystemPrefKeys.UPD_ALLOW_OLDER_PATCH, false),
                    blockAutoUpdateDialog = sp.getBoolean(SystemPrefKeys.UPD_BLOCK_AUTO_UPDATE, false),
                    blockSotaUpdates = sp.getBoolean(SystemPrefKeys.UPD_BLOCK_SOTA, false),
                    spoofModDevice = sp.getString(SystemPrefKeys.UPD_SPOOF_MOD_DEVICE, "") ?: "",
                    sotaFilterPackages = sp.getString(SystemPrefKeys.UPD_SOTA_FILTER_PACKAGES, "") ?: "",
                    spoofAndroidVersion = sp.getString(SystemPrefKeys.UPD_SPOOF_ANDROID_VERSION, "") ?: "",
                    spoofOsVersion = sp.getString(SystemPrefKeys.UPD_SPOOF_OS_VERSION, "") ?: ""
                ),
                downloads = DownloadsConfig(
                    blockXlDownloadDir = sp.getBoolean(SystemPrefKeys.DL_BLOCK_XL_DIR, false),
                    hideXunleiBrand = sp.getBoolean(SystemPrefKeys.DL_HIDE_XUNLEI_BRAND, false),
                    showFullDownloadUrl = sp.getBoolean(SystemPrefKeys.DL_SHOW_FULL_URL, false)
                ),
                telecom = TelecomConfig(
                    hideVideoCrbt = sp.getBoolean(SystemPrefKeys.TEL_HIDE_VIDEO_CRBT, false),
                    floatingAnswerNoFullScreen = sp.getBoolean(SystemPrefKeys.TEL_FLOATING_ANSWER_NO_FULLSCREEN, false),
                    allowCallForwardMmi = sp.getBoolean(SystemPrefKeys.TEL_ALLOW_CALL_FORWARD_MMI, false)
                ),
                browser = BrowserConfig(
                    skipSplashAndAds = sp.getBoolean(SystemPrefKeys.BRW_SKIP_SPLASH_ADS, false),
                    blockUpdateCheck = sp.getBoolean(SystemPrefKeys.BRW_BLOCK_UPDATE_CHECK, false),
                    hideSimpleHomeHeader = sp.getBoolean(SystemPrefKeys.BRW_HIDE_SIMPLE_HOME_HEADER, false),
                    restoreSearchSelection = sp.getBoolean(SystemPrefKeys.BRW_RESTORE_SEARCH_SELECTION, false),
                    syncClientHintsUa = sp.getBoolean(SystemPrefKeys.BRW_SYNC_CLIENT_HINTS_UA, false),
                    fixBackKeyAndDisableBlacklist = sp.getBoolean(SystemPrefKeys.BRW_FIX_BACK_DISABLE_BLACKLIST, false),
                    enableDebugAndPreRelease = sp.getBoolean(SystemPrefKeys.BRW_ENABLE_DEBUG_PRERELEASE, false)
                ),
                themeManager = ThemeManagerConfig(
                    skipSplashAndAds = sp.getBoolean(SystemPrefKeys.THM_SKIP_SPLASH_ADS, false),
                    unlockFreeAndGuestLimit = sp.getBoolean(SystemPrefKeys.THM_UNLOCK_FREE_GUEST_LIMIT, false),
                    restoreLocalThemeImport = sp.getBoolean(SystemPrefKeys.THM_RESTORE_LOCAL_IMPORT, false),
                    unlockAiWallpaperEntry = sp.getBoolean(SystemPrefKeys.THM_UNLOCK_AI_WALLPAPER, false),
                    loopLockVideoWallpaper = sp.getBoolean(SystemPrefKeys.THM_LOOP_LOCK_VIDEO, false),
                    loopHomeVideoWallpaper = sp.getBoolean(SystemPrefKeys.THM_LOOP_HOME_VIDEO, false),
                    bypassOldThemeVersionCheck = sp.getBoolean(SystemPrefKeys.THM_BYPASS_OLD_VERSION_CHECK, false)
                ),
                subScreen = SubScreenConfig(
                    unlockAllAppsAndPin = sp.getBoolean(SystemPrefKeys.SUB_UNLOCK_ALL_APPS_PIN, false),
                    customDisplayTimeoutSec = normalizeZeroOrRange(
                        sp.getInt(SystemPrefKeys.SUB_CUSTOM_DISPLAY_TIMEOUT_SEC, 0),
                        15,
                        300
                    ),
                    enableLiveBoardAndLyric = sp.getBoolean(SystemPrefKeys.SUB_ENABLE_LIVE_BOARD_LYRIC, false),
                    paUnlockUnlimitedWidgets = sp.getBoolean(SystemPrefKeys.SUB_PA_UNLOCK_UNLIMITED_WIDGETS, false)
                ),
                island4 = Island4AndFlashlightConfig(
                    bridgeProgressToIsland = sp.getBoolean(SystemPrefKeys.ISL4_BRIDGE_PROGRESS_TO_ISLAND, false),
                    unlockAiNotifSummaryAndFocus = sp.getBoolean(SystemPrefKeys.ISL4_UNLOCK_AI_NOTIF_SUMMARY_FOCUS, false),
                    enhanceIslandGestures = sp.getBoolean(SystemPrefKeys.ISL4_ENHANCE_ISLAND_GESTURES, false),
                    lockscreenFlashlightAutoOn = sp.getBoolean(SystemPrefKeys.ISL4_LOCKSCREEN_FLASHLIGHT_AUTO_ON, false)
                ),
                notifCc = NotifAndControlCenterConfig.fromPreferences(sp),
                hyperAi = HyperAiConfig(
                    unlockRecognizeBlacklist = sp.getBoolean(SystemPrefKeys.HAI_UNLOCK_RECOGNIZE_BLACKLIST, false),
                    unlockGlobalAiWritingAndMemory = sp.getBoolean(SystemPrefKeys.HAI_UNLOCK_GLOBAL_WRITING_MEMORY, false),
                    removeAllAiWatermarks = sp.getBoolean(SystemPrefKeys.HAI_REMOVE_ALL_AI_WATERMARKS, false),
                    openAiLinksInAnyBrowser = sp.getBoolean(SystemPrefKeys.HAI_OPEN_LINKS_ANY_BROWSER, false),
                    xiaoaiCustomSearchEngineUrl = sp.getString(SystemPrefKeys.HAI_XIAOAI_CUSTOM_SEARCH_URL, "") ?: "",
                    redirectAivsFolder = sp.getBoolean(SystemPrefKeys.HAI_REDIRECT_AIVS_FOLDER, false),
                    voiceTriggerOfflineEnroll = sp.getBoolean(SystemPrefKeys.HAI_VOICE_TRIGGER_OFFLINE_ENROLL, false),
                    portalOpenInAnyBrowser = sp.getBoolean(SystemPrefKeys.HAI_PORTAL_OPEN_ANY_BROWSER, false)
                ),
                connectAudio = ConnectAndAudioConfig(
                    btUnlockIslandPopupWhitelist = sp.getBoolean(SystemPrefKeys.CON_BT_UNLOCK_ISLAND_POPUP, false),
                    btEnhanceAirPodsAndHeadset = sp.getBoolean(SystemPrefKeys.CON_BT_ENHANCE_AIRPODS_HEADSET, false),
                    btUnlockAuracast = sp.getBoolean(SystemPrefKeys.CON_BT_UNLOCK_AURACAST, false),
                    voipUnlockAllAppsRecording = sp.getBoolean(SystemPrefKeys.CON_VOIP_UNLOCK_ALL_APPS_REC, false),
                    voipUnlockBtAndDistAudio = sp.getBoolean(SystemPrefKeys.CON_VOIP_UNLOCK_BT_DIST_AUDIO, false),
                    carWithUnlockAllApps = sp.getBoolean(SystemPrefKeys.CON_CARWITH_UNLOCK_ALL_APPS, false),
                    carWithBypassModelAndCloud = sp.getBoolean(SystemPrefKeys.CON_CARWITH_BYPASS_MODEL_CLOUD, false),
                    carWithUnlockResAndFps = sp.getBoolean(SystemPrefKeys.CON_CARWITH_UNLOCK_RES_FPS, false),
                    hcUnlockAppleWatchNotifFilter = sp.getBoolean(SystemPrefKeys.CON_HC_UNLOCK_AW_NOTIF_FILTER, false),
                    hcUnlockMirrorCastAndClipboard = sp.getBoolean(SystemPrefKeys.CON_HC_UNLOCK_MIRROR_CAST_CLIP, false),
                    hcBlockLeboJunkFiles = sp.getBoolean(SystemPrefKeys.CON_HC_BLOCK_LEBO_JUNK, false),
                    hcEnhanceAppleRelayAndAiSummary = sp.getBoolean(SystemPrefKeys.CON_HC_ENHANCE_APPLE_RELAY_AI, false)
                ),
                shareSearchNfc = ShareSearchNfcConfig(
                    shareAppFromLauncher = sp.getBoolean(SystemPrefKeys.SSN_SHARE_APP_FROM_LAUNCHER, false),
                    appIconNames = sp.getString(SystemPrefKeys.SSN_APP_ICON_NAMES, "") ?: "",
                    shareBlockPinnedXiaoaiAndPin = sp.getBoolean(SystemPrefKeys.SSN_SHARE_BLOCK_PINNED_XIAOAI, false),
                    shareUseAospStyle = sp.getBoolean(SystemPrefKeys.SSN_SHARE_USE_AOSP_STYLE, false),
                    shareHideMiShare = sp.getBoolean(SystemPrefKeys.SSN_SHARE_HIDE_MI_SHARE, false),
                    sharePinnedPackages = sp.getString(SystemPrefKeys.SSN_SHARE_PINNED_PACKAGES, "") ?: "",
                    shareHiddenPackages = sp.getString(SystemPrefKeys.SSN_SHARE_HIDDEN_PACKAGES, "") ?: "",
                    textMenuHiddenPackages = sp.getString(SystemPrefKeys.SSN_TEXT_MENU_HIDDEN_PACKAGES, "") ?: "",
                    searchAddBingAndGoogle = sp.getBoolean(SystemPrefKeys.SSN_SEARCH_ADD_BING_GOOGLE, false),
                    searchCustomEngineName = sp.getString(SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_NAME, "") ?: "",
                    searchCustomEngineUrl = sp.getString(SystemPrefKeys.SSN_SEARCH_CUSTOM_ENGINE_URL, "") ?: "",
                    nfcScreenOffDetect = sp.getBoolean(SystemPrefKeys.SSN_NFC_SCREEN_OFF_DETECT, false),
                    nfcDisableTapSound = sp.getBoolean(SystemPrefKeys.SSN_NFC_DISABLE_TAP_SOUND, false),
                    tsmAutoToggleNfc = sp.getBoolean(SystemPrefKeys.SSN_TSM_AUTO_TOGGLE_NFC, false),
                    blockSim2RoamActivate = sp.getBoolean(SystemPrefKeys.SSN_BLOCK_SIM2_ROAM_ACTIVATE, false)
                ),
                commModem = CommAndModemConfig(
                    mmsBlockAdsAndButtons = sp.getBoolean(SystemPrefKeys.COM_MMS_BLOCK_ADS_BUTTONS, false),
                    mmsAutoCopyOtp = sp.getBoolean(SystemPrefKeys.COM_MMS_AUTO_COPY_OTP, false),
                    mmsDisableFraudTips = sp.getBoolean(SystemPrefKeys.COM_MMS_DISABLE_FRAUD_TIPS, false),
                    contactsBlockAds = sp.getBoolean(SystemPrefKeys.COM_CONTACTS_BLOCK_ADS, false),
                    phoneUnlockNetworkMenus = sp.getBoolean(SystemPrefKeys.COM_PHONE_UNLOCK_NETWORK_MENUS, false),
                    phoneUnlockSmartDualSimAndWlan = sp.getBoolean(SystemPrefKeys.COM_PHONE_UNLOCK_SMART_DUAL_SIM_WLAN, false),
                    phoneDualSimVolteDataSwitch = sp.getBoolean(SystemPrefKeys.COM_PHONE_DUAL_SIM_VOLTE_DATA_SWITCH, false),
                    phoneDisableNonDataSimFiveG = sp.getBoolean(SystemPrefKeys.COM_PHONE_DISABLE_NON_DATA_SIM_5G, false)
                ),
                utilitiesIme = UtilitiesAndImeConfig(
                    remoteControllerBlockAds = sp.getBoolean(SystemPrefKeys.UTL_REMOTE_BLOCK_ADS, false),
                    barrageUnlockAllApps = sp.getBoolean(SystemPrefKeys.UTL_BARRAGE_UNLOCK_ALL_APPS, false),
                    barrageNonClickable = sp.getBoolean(SystemPrefKeys.UTL_BARRAGE_NON_CLICKABLE, false),
                    barrageMaxLength = normalizeZeroOrRange(
                        sp.getInt(SystemPrefKeys.UTL_BARRAGE_MAX_LENGTH, 0),
                        16,
                        120
                    ),
                    backupAndHuanjiUnlockAll = sp.getBoolean(SystemPrefKeys.UTL_BACKUP_HUANJI_UNLOCK_ALL, false),
                    cloudAndPasswordsUnlockSync = sp.getBoolean(SystemPrefKeys.UTL_CLOUD_PASSWORDS_UNLOCK_SYNC, false),
                    hideStatusBarInScreenshots = sp.getBoolean(SystemPrefKeys.UTL_SCREENSHOT_HIDE_STATUS_BAR, false),
                    miFidoUnlockPasskeys = sp.getBoolean(SystemPrefKeys.UTL_MIFIDO_UNLOCK_PASSKEYS, false),
                    imeUnlockFullScreenBar = sp.getBoolean(SystemPrefKeys.UTL_IME_UNLOCK_FULLSCREEN_BAR, false),
                    phraseUnlockClipboardLimits = sp.getBoolean(SystemPrefKeys.UTL_PHRASE_UNLOCK_CLIPBOARD_LIMITS, false)
                ),
                security = SecurityAndAntiFraudConfig(
                    blockXsofFraudDb = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_XSOF_DB, false),
                    blockXsofSensorMonitor = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_XSOF_MONITOR, false),
                    denyXsofExternalQuery = sp.getBoolean(SystemPrefKeys.SEC_DENY_XSOF_QUERY, false),
                    blockPayAndAntiFraudMonitor = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_PAY_ANTIFRAUD, false),
                    blockGuardApkUpload = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_GUARD_UPLOAD, false),
                    blockGuardPushAndRootReport = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_GUARD_PUSH_ROOT, false),
                    blockJoyoseCloudControl = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_JOYOSE_CLOUD, false),
                    blockMiTrustDeviceStatus = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_MITRUST, false),
                    blockMiuiAnalytics = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_ANALYTICS, false),
                    skipHighRiskCountdown = sp.getBoolean(SystemPrefKeys.SEC_SKIP_COUNTDOWN, false),
                    blockMalwareAppNotification = sp.getBoolean(SystemPrefKeys.SEC_BLOCK_MALWARE_NOTIF, false),
                    removeAppInfoReportButton = sp.getBoolean(SystemPrefKeys.SEC_REMOVE_REPORT_BTN, false),
                    lockSecurityScore100 = sp.getBoolean(SystemPrefKeys.SEC_LOCK_SCORE_100, false),
                    cleanSecurityHomeCards = sp.getBoolean(SystemPrefKeys.SEC_CLEAN_HOME_CARDS, false),
                    skipSecuritySplash = sp.getBoolean(SystemPrefKeys.SEC_SKIP_SPLASH, false),
                    showBatteryScreenUsage = sp.getBoolean(SystemPrefKeys.SEC_SHOW_BATTERY_SCREEN_USAGE, false),
                    showBatteryHiddenAndSystem = sp.getBoolean(SystemPrefKeys.SEC_SHOW_BATTERY_HIDDEN_SYSTEM, false),
                    removeChainLaunchDialog = sp.getBoolean(SystemPrefKeys.SEC_REMOVE_CHAIN_LAUNCH_DIALOG, false),
                    unlockBubbleWhitelist = sp.getBoolean(SystemPrefKeys.SEC_UNLOCK_BUBBLE_WHITELIST, false),
                    unlockSystemAppNetworkAndBattery = sp.getBoolean(SystemPrefKeys.SEC_UNLOCK_SYS_APP_NET_BATTERY, false),
                    enhanceAppInfoGeekDetails = sp.getBoolean(SystemPrefKeys.SEC_ENHANCE_APP_INFO_GEEK, false),
                    hideLowBattery20Dialog = sp.getBoolean(SystemPrefKeys.SEC_HIDE_LOW_BATTERY_20_DIALOG, false),
                    cleanSidebarGameVideoToolbox = sp.getBoolean(SystemPrefKeys.SEC_CLEAN_SIDEBAR_GAME_VIDEO, false),
                    appLockShufflePin = sp.getBoolean(SystemPrefKeys.SEC_APPLOCK_SHUFFLE_PIN, false),
                    lockScreenShufflePin = sp.getBoolean(SystemPrefKeys.SEC_LOCK_SCREEN_SHUFFLE_PIN, false),
                    lockScreenSlidePin = sp.getBoolean(SystemPrefKeys.SEC_LOCK_SCREEN_SLIDE_PIN, false),
                    bypassUsbInstallAndA11yGuard = sp.getBoolean(SystemPrefKeys.SEC_BYPASS_USB_INSTALL_A11Y, false),
                    hideScreenShareIsland = sp.getBoolean(SystemPrefKeys.SEC_HIDE_SCREEN_SHARE_ISLAND, false),
                    networkAssistantBypassOffline = sp.getBoolean(SystemPrefKeys.SEC_NA_BYPASS_OFFLINE, false),
                    networkAssistantBlockAds = sp.getBoolean(SystemPrefKeys.SEC_NA_BLOCK_ADS, false)
                ),
                framework = FrameworkCoreConfig(
                    corePatchDisableDigestVerify = sp.getBoolean(SystemPrefKeys.FW_COREPATCH_DIGEST, false),
                    corePatchAllowDowngrade = sp.getBoolean(SystemPrefKeys.FW_COREPATCH_DOWNGRADE, false),
                    corePatchAllowMismatchedSign = sp.getBoolean(SystemPrefKeys.FW_COREPATCH_SIGN, false),
                    corePatchBypassPermissionSign = sp.getBoolean(SystemPrefKeys.FW_COREPATCH_PERM_SIGN, false),
                    corePatchBypassMinSdk = sp.getBoolean(SystemPrefKeys.FW_COREPATCH_MIN_SDK, false),
                    useNativePackageInstaller = sp.getBoolean(SystemPrefKeys.FW_USE_NATIVE_INSTALLER, false),
                    allowUninstallProtectedApps = sp.getBoolean(SystemPrefKeys.FW_ALLOW_UNINSTALL_PROTECTED, false),
                    bypassShellInstallCheck = sp.getBoolean(SystemPrefKeys.FW_BYPASS_SHELL_INSTALL, false),
                    disableDomainVerification = sp.getBoolean(SystemPrefKeys.FW_DISABLE_DOMAIN_VERIFY, false),
                    disableFlagSecure = sp.getBoolean(SystemPrefKeys.FW_DISABLE_FLAG_SECURE, false),
                    disableStrongAuthTimeout = sp.getBoolean(SystemPrefKeys.FW_DISABLE_STRONG_AUTH, false),
                    allowAllRotations = sp.getBoolean(SystemPrefKeys.FW_ALLOW_ALL_ROTATIONS, false),
                    forceAdvancedTextureBlur = sp.getBoolean(SystemPrefKeys.FW_FORCE_ADVANCED_TEXTURE, false),
                    hideOverlayAlertNotification = sp.getBoolean(SystemPrefKeys.FW_HIDE_OVERLAY_NOTIF, false),
                    unlockForceDarkWhitelist = sp.getBoolean(SystemPrefKeys.FW_UNLOCK_FORCE_DARK_WHITELIST, false),
                    rotationSuggestionMode = sp.getInt(SystemPrefKeys.FW_ROTATION_SUGGESTION_MODE, 0).coerceIn(0, 2),
                    appRefreshRateOn = sp.getBoolean(SystemPrefKeys.FW_APP_REFRESH_RATE_ON, false),
                    appRefreshRates = sp.getString(SystemPrefKeys.FW_APP_REFRESH_RATES, "") ?: "",
                    stopForceMiStoreAndDownload = sp.getBoolean(SystemPrefKeys.FW_STOP_FORCE_MISTORE_DOWNLOAD, false),
                    customMediaVolumeSteps = normalizeZeroOrRange(
                        sp.getInt(SystemPrefKeys.FW_CUSTOM_MEDIA_VOLUME_STEPS, 0),
                        15,
                        60
                    ),
                    disableHighVolumeWarning = sp.getBoolean(SystemPrefKeys.FW_DISABLE_HIGH_VOLUME_WARNING, false),
                    disableThermalKillAndLimit = sp.getBoolean(SystemPrefKeys.FW_DISABLE_THERMAL_LIMIT, false),
                    disableBackgroundAutoKill = sp.getBoolean(SystemPrefKeys.FW_DISABLE_BG_KILL, false),
                    disableClipboardToast = sp.getBoolean(SystemPrefKeys.FW_DISABLE_CLIPBOARD_TOAST, false),
                    disableWakePathTrack = sp.getBoolean(SystemPrefKeys.FW_DISABLE_WAKEPATH, false),
                    disableNonThermalDimming = sp.getBoolean(SystemPrefKeys.FW_DISABLE_NON_THERMAL_DIMMING, false),
                    unlockNavChargingCutoff = sp.getBoolean(SystemPrefKeys.FW_UNLOCK_NAV_CHARGING_CUTOFF, false),
                    bgClipboardReadWhitelist = sp.getString(SystemPrefKeys.FW_BG_CLIPBOARD_READ_WHITELIST, "") ?: "",
                    adbWifiKeepAlive = sp.getBoolean(SystemPrefKeys.FW_ADB_WIFI_KEEP_ALIVE, false),
                    adbWifiAutoStartOnBoot = sp.getBoolean(SystemPrefKeys.FW_ADB_WIFI_AUTO_START_ON_BOOT, false),
                    adbFixedTcpPortEnabled = sp.getBoolean(SystemPrefKeys.FW_ADB_FIXED_TCP_PORT_ENABLED, false),
                    adbFixedTcpPort = sp.getInt(SystemPrefKeys.FW_ADB_FIXED_TCP_PORT, 5555).coerceIn(1024, 65535),
                    unlockFreeformLimit = sp.getBoolean(SystemPrefKeys.FW_UNLOCK_FREEFORM_LIMIT, false),
                    keepPinnedFreeformActive = sp.getBoolean(SystemPrefKeys.FW_KEEP_PINNED_FREEFORM_ACTIVE, false),
                    forceFreeform = sp.getBoolean(SystemPrefKeys.FW_FORCE_FREEFORM, false)
                ),
                gestureNav = GestureNavConfig.fromPreferences(sp),
                flyme = FlymeConfig.fromPreferences(sp),
                settingsStorage = SettingsAndStorageConfig(
                    injectSettingsEntry = sp.getBoolean(SystemPrefKeys.SET_INJECT_ENTRY, true),
                    settingsEntryTitle = (sp.getString(SystemPrefKeys.SET_ENTRY_TITLE, "HyperGO") ?: "HyperGO").ifBlank { "HyperGO" },
                    settingsEntryPosition = sp.getInt(SystemPrefKeys.SET_ENTRY_POSITION, 0).coerceIn(0, 2),
                    quickGrantHighRiskPerms = sp.getBoolean(SystemPrefKeys.SET_QUICK_GRANT_HIGH_RISK, false),
                    directJumpHighRiskPerms = sp.getBoolean(SystemPrefKeys.SET_DIRECT_JUMP_HIGH_RISK, false),
                    unlockNeverSleepOption = sp.getBoolean(SystemPrefKeys.SET_UNLOCK_NEVER_SLEEP, false),
                    showWifiPlaintextPassword = sp.getBoolean(SystemPrefKeys.SET_SHOW_WIFI_PLAINTEXT_PWD, false),
                    usbDefaultModeNoDialog = sp.getBoolean(SystemPrefKeys.SET_USB_DEFAULT_NO_DIALOG, false),
                    moreChannelOptions = sp.getBoolean(SystemPrefKeys.SET_MORE_CHANNEL_OPTIONS, false),
                    restoreGoogleAndCellularDebugEntry = sp.getBoolean(SystemPrefKeys.SET_RESTORE_GOOGLE_CELLULAR_DEBUG, false),
                    unlockAndroidDataStorage = sp.getBoolean(SystemPrefKeys.STG_UNLOCK_ANDROID_DATA, false),
                    fileExplorerSingleLineFolder = sp.getBoolean(SystemPrefKeys.STG_FILE_SINGLE_LINE, false),
                    bypassPhotoPicker = sp.getBoolean(SystemPrefKeys.STG_BYPASS_PHOTOPICKER, false)
                ),
                oneHanded = OneHandedConfig(
                    enabled = sp.getBoolean(SystemPrefKeys.OH_ENABLED, false),
                    scale = sp.getInt(SystemPrefKeys.OH_SCALE, 72).coerceIn(OneHandedConfig.SCALE),
                    side = sp.getInt(SystemPrefKeys.OH_SIDE, OneHandedConfig.SIDE_FOLLOW).coerceIn(OneHandedConfig.SIDE_FOLLOW, OneHandedConfig.SIDE_RIGHT),
                    marginDp = sp.getInt(SystemPrefKeys.OH_MARGIN, 0).coerceIn(OneHandedConfig.MARGIN),
                    background = sp.getInt(SystemPrefKeys.OH_BACKGROUND, OneHandedConfig.BACKGROUND_WALLPAPER)
                        .coerceIn(OneHandedConfig.BACKGROUND_WALLPAPER, OneHandedConfig.BACKGROUND_COLOR),
                    backgroundColor = sp.getInt(SystemPrefKeys.OH_BACKGROUND_COLOR, 0) and 0xFFFFFF,
                    keepOnSwitch = sp.getBoolean(SystemPrefKeys.OH_KEEP_ON_SWITCH, false)
                ),
                myDevice = MyDeviceConfig.fromPreferences(sp),
                engineering = EngineeringConfig(
                    hideLauncherIcon = sp.getBoolean(SystemPrefKeys.ENG_HIDE_LAUNCHER_ICON, false),
                    enableHotReload = sp.getBoolean(SystemPrefKeys.ENG_ENABLE_HOT_RELOAD, false),
                    safeModeFuseEnabled = sp.getBoolean(SystemPrefKeys.ENG_SAFE_MODE_FUSE, true),
                    safeModeFuseThreshold = sp.getInt(SystemPrefKeys.ENG_SAFE_MODE_THRESHOLD, 3).coerceIn(1, 10),
                    dexKitCacheEnabled = sp.getBoolean(SystemPrefKeys.ENG_DEXKIT_CACHE_ENABLED, true),
                    dexKitCacheEpoch = sp.getInt(SystemPrefKeys.ENG_DEXKIT_CACHE_EPOCH, 1).coerceAtLeast(1)
                )
            )
        }
    }
}
