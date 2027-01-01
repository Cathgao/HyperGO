package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

enum class HyperGoTab(@StringRes val labelRes: Int) {
    HOME(R.string.tab_home),
    FEATURES(R.string.tab_features),
    SETTINGS(R.string.tab_settings),
    ABOUT(R.string.tab_about)
}

enum class HyperGoSubPage(@StringRes val titleRes: Int, val flymeDetail: Boolean = false) {
    // Lists of pages, see HomeCategory
    STATUS_BAR(R.string.page_status_bar),
    HOME_GESTURES(R.string.page_home_gestures),
    AI_DEVICES(R.string.page_ai_devices),
    APPS(R.string.page_apps),
    PRIVACY(R.string.page_privacy),
    SYSTEM(R.string.page_system),

    // Status bar
    LAYOUT(R.string.page_layout),
    DUAL_ROW(R.string.page_dual_row),
    FUSED_ICON(R.string.fused_icon),
    ICON_VISIBILITY(R.string.show_icons),
    ICON_ARRANGEMENT(R.string.page_icon_arrangement),
    TAP_GESTURES(R.string.page_tap_gestures),
    CLOCK(R.string.clock),
    FONT(R.string.section_variable_font),
    MOBILE(R.string.page_mobile_signal),
    STACKED_SIGNAL(R.string.two_row_stacked_signal),
    NETWORK_TYPE(R.string.page_network_type),
    WIFI(R.string.page_wifi),
    NET_SPEED(R.string.network_speed),
    BATTERY(R.string.battery),
    BATTERY_INFO(R.string.live_battery_info_temperature_current_power),

    HYPERISLAND(R.string.page_hyperisland),
    NOTIF_CONTROL_CENTER(R.string.notifications_and_control_center),
    CC_LAYOUT(R.string.cc_layout),

    // Home screen and gestures
    GESTURE_BAR(R.string.gesture_bar_full_screen_and_floating),
    FLYME(R.string.fly_title),
    BACK_GESTURE(R.string.back_gesture_area_and_haptics),
    AI_KEY(R.string.ai_key),
    SMALL_SCREEN(R.string.small_screen),
    RECENTS(R.string.page_recents),
    FLOATING_WINDOWS(R.string.page_floating_windows),
    HOME_ICONS(R.string.page_home_icons),

    // AI and connected devices
    HYPER_AI(R.string.page_hyperai_taplus),
    BLUETOOTH_AUDIO(R.string.page_bluetooth_headsets),
    HYPER_CONNECT(R.string.hyperconnect),
    CARWITH(R.string.carwith),
    REAR_DISPLAY(R.string.page_rear_display),

    // Apps and installation
    INSTALL(R.string.page_install_restrictions),
    PACKAGE_INSTALLER(R.string.package_installer),
    ADS(R.string.page_ads),
    APP_STORE(R.string.page_app_store),
    UPDATER(R.string.app_system_updates),
    BROWSER(R.string.page_browser_downloads),
    THEMES(R.string.themes),
    FONT_WORKSHOP(R.string.page_font_workshop),

    // Privacy and security
    ANTI_FRAUD(R.string.page_anti_fraud),
    PERMISSIONS(R.string.page_permissions),
    LOCK_PRIVACY(R.string.page_lock_privacy),

    // System
    DISPLAY_SOUND(R.string.page_display_sound),
    BACKGROUND(R.string.page_background),
    WIRELESS_DEBUGGING(R.string.page_wireless_debugging),
    CALLS_MESSAGES(R.string.page_calls_messages),
    SIM_NFC(R.string.page_sim_nfc),
    KEYBOARD(R.string.page_keyboards),
    FILES_BACKUP(R.string.page_files_backup),
    SHARE_SEARCH(R.string.page_share_search),
    SYSTEM_SETTINGS(R.string.page_settings_app),
    MY_DEVICE(R.string.page_my_device),

    // Opened from the settings tab
    APPEARANCE(R.string.appearance),
    LIGHT_WORKSHOP(R.string.page_light_workshop),
    SCOPE_HOT_RELOAD(R.string.scopes_and_hot_reload),
    DIAGNOSTICS_LOGS(R.string.page_run_record),
    FULL_LOG(R.string.run_export_log),
    ADVANCED_TOOLS(R.string.page_advanced_tools),
    SHARE_SETTINGS(R.string.page_share_settings),
    IMPORT_SETTINGS(R.string.page_import_settings),

    /** Everything that differs from the defaults, across all pages. */
    MODIFIED(R.string.page_modified_settings),

    // Opened from the about tab
    ANNOUNCEMENTS(R.string.page_announcements),

    // Separate back-stack destinations. The catalog keeps their settings on FLYME, see shownPage.
    FLYME_MBACK(R.string.mback_title, true),
    FLYME_INDEX(R.string.fly_index, true),
    FLYME_HOVER(R.string.fly_hover, true),
    FLYME_CORNER(R.string.fly_corner, true),
    FLYME_LIGHT(R.string.fly_light, true),
    FLYME_WINDOWS(R.string.fly_window, true),
    FLYME_STYLE(R.string.fly_style, true),
    FLYME_ALIVE(R.string.alive_title, true),
    FLYME_ALIVE_ALL(R.string.alive_all_title, true),
    FLYME_ALIVE_AUTO(R.string.alive_auto_page, true),
    FLYME_ICONS(R.string.fly_icons, true),
    FLYME_RINGS(R.string.fly_rings, true),
    FLYME_TONES(R.string.fly_tones, true),
    FLYME_TONE_MESSAGE(R.string.fly_tone_message, true),
    FLYME_TONE_MAIL(R.string.fly_tone_mail, true),
    FLYME_TONE_CALENDAR(R.string.fly_tone_calendar, true),
    FLYME_TONE_OTHER(R.string.fly_tone_other, true),
    FLYME_SHADE(R.string.fly_shade, true),
    FLYME_CC(R.string.fly_cc, true)
}
