package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.flymeDestination

private const val SYSTEM = "system"
private const val SYSTEM_UI = "com.android.systemui"
private const val LAUNCHER = "com.miui.home"
private const val PHONE = "com.android.phone"
private const val SETTINGS = "com.android.settings"
private const val SECURITY = "com.miui.securitycenter"
private const val VOICE_ASSIST = "com.miui.voiceassist"
private const val CONTENT_EXTENSION = "com.miui.contentextension"
private const val MILINK = "com.milink.service"
private const val INTENT_RESOLVER = "com.android.intentresolver"
private const val SEARCH = "com.android.quicksearchbox"

/**
 * The apps of settings whose restart covers others as well, or not all of them, by the title. Without those that only
 * read it once another setting is on.
 */
internal val APPS_OF_SETTING: Map<Int, Set<String>> = mapOf(
    R.string.unlock_focus_notifications_and_ai_summaries to setOf(SYSTEM_UI, "com.miui.notification"),
    R.string.more_notification_category_options to setOf(SETTINGS),
    R.string.unlock_barrage_notification_allowlist to setOf("com.xiaomi.barrage"),
    R.string.make_barrage_notifications_non_clickable to setOf("com.xiaomi.barrage"),
    R.string.maximum_barrage_text_length to setOf("com.xiaomi.barrage"),
    R.string.hide_screen_sharing_island to setOf(SECURITY),
    R.string.unlock_bubble_notification_allowlist to setOf(SECURITY),

    R.string.hide_recents_cards_selected_apps to setOf(SYSTEM_UI),
    R.string.hide_clear_all_button_in_recents to setOf(LAUNCHER),
    R.string.enable_zero_dex_launcher_native_hook to setOf(LAUNCHER),

    R.string.remove_xiaoai_screen_recognition_blocklist to setOf("com.miui.contentcatcher", "com.xiaomi.aicr", VOICE_ASSIST),
    R.string.open_ai_writing_and_device_memory to setOf("com.xiaomi.aicr", "com.xiaomi.aiservice"),
    R.string.allow_recording_wake_word_offline to setOf("com.miui.voicetrigger"),
    R.string.remove_hyperai_and_beta_watermarks to setOf(VOICE_ASSIST),
    R.string.use_any_browser_ai_search to setOf("com.xiaomi.aicr", VOICE_ASSIST),
    R.string.open_taplus_links_in_any_browser to setOf(CONTENT_EXTENSION),
    R.string.redirect_aivs_cache_folder to setOf(VOICE_ASSIST),
    R.string.super_xiaoai_custom_search_url to setOf(VOICE_ASSIST),

    R.string.unlock_bluetooth_pairing_pop_up_allowlist to setOf("com.xiaomi.bluetooth"),
    R.string.better_airpods_battery_and_announcements to setOf("com.xiaomi.bluetooth"),
    R.string.read_out_notifications_from_every_app to setOf("com.xiaomi.bluetooth"),
    R.string.unlock_auracast_broadcast_audio to setOf("com.xiaomi.bluetooth"),
    R.string.bluetooth_mic_and_cross_device_audio to setOf("com.miui.audiomonitor"),
    R.string.unlock_voip_call_recording_all_apps to setOf("com.miui.audiomonitor"),
    R.string.hide_video_ringback_tones_crbt to setOf("com.android.incallui"),
    R.string.answer_from_banner_without_going_full to setOf("com.android.incallui"),

    R.string.unlock_apple_watch_notification_allowlist to setOf(MILINK),
    R.string.better_apple_call_relay_and_ai to setOf("com.xiaomi.phone", "com.xiaomi.mis"),
    R.string.unlock_screen_handoff_and_pc_clipboard to setOf(MILINK, "com.xiaomi.mirror"),
    R.string.block_lebo_casting_junk_folder to setOf(MILINK),
    R.string.unlock_rear_display_app_allowlist to setOf("com.miui.personalassistant", "com.xiaomi.subscreencenter"),
    R.string.unlock_live_rear_dashboard_and_lyrics to setOf("com.miui.personalassistant", "com.xiaomi.subscreencenter"),
    R.string.custom_rear_display_timeout_seconds to setOf("com.xiaomi.subscreencenter"),

    R.string.clean_up_home_page_cards to setOf(SECURITY),
    R.string.skip_security_splash_screen to setOf(SECURITY),
    R.string.clean_up_sidebar_game_and_video to setOf(SECURITY, "com.miui.securityadd"),
    R.string.block_network_assistant_ads to setOf(SECURITY),
    R.string.block_promo_cards_and_bottom_menu to setOf("com.android.mms"),
    R.string.block_carrier_store_ads_in_contacts to setOf("com.android.contacts"),
    R.string.copy_verification_codes_automatically to setOf("com.android.mms"),
    R.string.hide_overseas_message_and_suspected_fraud to setOf("com.android.mms"),
    R.string.block_splash_and_feed_ads to setOf("com.duokan.phone.remotecontroller"),
    R.string.block_xldownload_folder to setOf("com.android.providers.downloads"),
    R.string.hide_xunlei_branding to setOf("com.android.providers.downloads.ui"),
    R.string.always_show_full_download_link to setOf("com.android.providers.downloads.ui"),

    R.string.block_writes_anti_fraud_database to setOf(SECURITY),
    R.string.disable_screenshot_call_and_screen_recording to setOf(SECURITY),
    R.string.reject_external_xsof_risk_queries to setOf(SECURITY),
    R.string.disable_payment_page_monitoring_and_anti to setOf(SECURITY),
    R.string.block_silent_uploads_apks_and_app to setOf("com.miui.guardprovider"),
    R.string.block_remote_push_commands_and_environment to setOf("com.miui.guardprovider"),
    R.string.disable_joyose_cloud_control_and_scheduled to setOf("com.xiaomi.joyose"),
    R.string.block_mitrustservice_status_reports to setOf("com.xiaomi.trustservice"),
    R.string.block_xiaomi_analytics_and_onetrack_telemetry to setOf("com.miui.analytics"),
    R.string.skip_5_s_10_s_high to setOf(SECURITY),
    R.string.skip_usb_install_blocking_and_accessibility to setOf(SECURITY),
    R.string.keep_accessibility_services_on to setOf(SECURITY),
    R.string.block_app_launch_confirmation_dialogs to setOf(SECURITY),
    R.string.block_malicious_app_found_notifications to setOf(SECURITY),
    R.string.remove_report_button_from_app_info to setOf(SECURITY),
    R.string.lock_security_score_at_100 to setOf(SECURITY),
    R.string.advanced_app_info_and_tap_launch to setOf(SECURITY),
    R.string.lift_video_toolbox_temperature_limit to setOf(SECURITY),
    R.string.network_and_power_control_system_apps to setOf(SECURITY),
    R.string.bypass_network_assistant_offline to setOf(SECURITY),
    R.string.shuffle_app_lock_keypad to setOf(SECURITY),
    R.string.unlock_mi_fido_passkeys_third_party to setOf("com.fido.asm"),

    R.string.hide_20_percent_low_battery_dialog to setOf(SECURITY),
    R.string.show_screen_usage_and_screen to setOf(SECURITY),
    R.string.show_hidden_apps_and_system_usage to setOf(SECURITY),
    R.string.stop_sim_2_roaming_from_triggering to setOf("com.xiaomi.simactivate.service"),
    R.string.use_nfc_with_screen_off to setOf("com.android.nfc"),
    R.string.mute_nfc_tap_sound to setOf("com.android.nfc"),
    R.string.turn_nfc_on_and_off to setOf("com.miui.tsmclient"),
    R.string.remove_phrase_and_clipboard_limits to setOf("com.miui.phrase"),
    R.string.unlock_access_android_data_and_obb to setOf("com.android.externalstorage"),
    R.string.single_line_file_names_and_long to setOf("com.android.fileexplorer"),
    R.string.bypass_system_photo_picker to setOf("com.android.photopicker"),
    R.string.remove_app_limits_in_backup to setOf("com.miui.backup", "com.miui.huanji"),
    R.string.complete_xiaomi_cloud_sync_list to setOf("com.miui.cloudservice", "com.miui.passwords"),
    R.string.block_pinned_ask_xiaoai_rear_display to setOf(INTENT_RESOLVER),
    R.string.use_clean_aosp_share_sheet to setOf(INTENT_RESOLVER),
    R.string.hide_mi_share to setOf(INTENT_RESOLVER),
    R.string.packages_pinned_in_share_sheet to setOf(INTENT_RESOLVER),
    R.string.packages_hidden_from_share_sheet to setOf(INTENT_RESOLVER),
    R.string.add_bing_and_google_search to setOf(SEARCH),
    R.string.custom_search_engine_name to setOf(SEARCH),
    R.string.custom_search_engine_url_template to setOf(SEARCH),

    R.string.stop_automatic_background_kills to setOf(SYSTEM, "com.miui.powerkeeper"),
    R.string.unlock_full_screen_keyboard_layout_third to setOf(SYSTEM, "com.miui.phrase"),
    R.string.fly_rings_others to setOf(SYSTEM),
    // HyperGO does this itself, with root.
    R.string.fixed_wireless_debugging_port_root to emptySet(),
    R.string.custom_fixed_port to emptySet()
)

/** Where the settings of a page work that nothing has to restart for, or that restart more than that. */
private val APP_OF_PAGE: Map<HyperGoSubPage, String> = mapOf(
    HyperGoSubPage.GESTURE_BAR to SYSTEM_UI,
    HyperGoSubPage.BACK_GESTURE to SYSTEM_UI,
    HyperGoSubPage.SMALL_SCREEN to SYSTEM_UI,
    HyperGoSubPage.FLYME to SYSTEM_UI,
    HyperGoSubPage.AI_KEY to SYSTEM,
    HyperGoSubPage.DISPLAY_SOUND to SYSTEM,
    HyperGoSubPage.WIRELESS_DEBUGGING to SYSTEM,
    HyperGoSubPage.CALLS_MESSAGES to SYSTEM,
    HyperGoSubPage.SHARE_SEARCH to SYSTEM,
    HyperGoSubPage.HOME_ICONS to SYSTEM,
    HyperGoSubPage.SIM_NFC to PHONE,
    HyperGoSubPage.MY_DEVICE to SETTINGS
)

/** Where the setting works. Empty for those of HyperGO itself. */
val SettingEntry.apps: Set<String>
    get() = APPS_OF_SETTING[titleRes] ?: when (scope) {
        // What System UI loads from its plugin runs in System UI as well.
        RestartScope.SYSTEM_UI -> setOf(SYSTEM_UI)
        RestartScope.PHONE -> setOf(if (page == HyperGoSubPage.SIM_NFC) PHONE else SYSTEM)
        null, RestartScope.LAUNCHER -> if (isStatusBar) setOf(SYSTEM_UI) else setOfNotNull(APP_OF_PAGE[page])
        else -> scope.allPackages
    }

/** Where the setting works with the value it has in [config]: some actions of System UI are left to the system. */
internal fun SettingEntry.appsFor(config: ConfigSnapshot): Set<String> = if (needsSystem(config)) setOf(SYSTEM) + apps else apps

/** What the pages need, compared with what the phone has and what is selected in LSPosed. */
object SettingApps {
    /** One that works in several apps still does something without one of them. */
    fun isInstalled(entry: SettingEntry, installed: Set<String>): Boolean = entry.apps.let { apps -> apps.isEmpty() || apps.any { it in installed } }

    /**
     * Where the settings wait for a start with HyperGO once the scopes [approved] were added. What runs within another
     * app, as the plugin of System UI does, has no start of its own.
     */
    fun hostsOf(approved: Collection<String>): Set<String> {
        val all = SettingCatalog.entries.flatMapTo(HashSet()) { it.apps }
        return approved.map { if (it == "android") SYSTEM else it }.filterTo(HashSet()) { it in all }
    }

    /** Pages on which no setting can do anything. */
    fun pagesNotInstalled(installed: Set<String>): Set<HyperGoSubPage> = HyperGoSubPage.entries.filterTo(HashSet()) { page ->
        SettingCatalog.onPage(page).let { entries -> entries.isNotEmpty() && entries.none { isInstalled(it, installed) } }
    }

    /**
     * The apps that keep [page] from working as they are not [selected] in LSPosed: those of settings in use, or all
     * of them when nothing there can work. What is not [installed] cannot be selected.
     */
    fun notSelected(page: HyperGoSubPage, config: ConfigSnapshot, installed: Set<String>, selected: Collection<String>): List<String> {
        val missing = settingsOn(page).filter { isInstalled(it, installed) }
            .associateWith { entry -> entry.appsFor(config).filter { it in installed && !ModuleScopes.isSelected(it, selected) } }
        val inUse = missing.filterKeys { it.isActiveOn(if (it.isOnPage(page)) page else it.page, config) }.values.flatten()
        return when {
            inUse.isNotEmpty() -> inUse
            missing.all { (entry, apps) -> entry.apps.isNotEmpty() && apps.size == entry.appsFor(config).count { it in installed } } -> missing.values.flatten()
            else -> emptyList()
        }.distinct()
    }

    /** The catalog has the settings for Flyme on one page, and the app spreads them over several. */
    private fun settingsOn(page: HyperGoSubPage): List<SettingEntry> = SettingCatalog.onPage(page).ifEmpty {
        SettingCatalog.onPage(HyperGoSubPage.FLYME).filter { it.page == HyperGoSubPage.FLYME && flymeDestination(it) == page }
    }
}
