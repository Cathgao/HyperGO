package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.eggfine.hypergo.R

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

    internal fun stored(store: SettingStore) = copy(
        disableAdsAndRecommend = store.switch("pkg_disable_ads", disableAdsAndRecommend),
        disableRiskAndSafeMode = store.switch("pkg_disable_risk_safe", disableRiskAndSafeMode),
        disableInstallCountLimit = store.switch("pkg_disable_count_limit", disableInstallCountLimit),
        disableCloudVirusScan = store.switch("pkg_disable_cloud_scan", disableCloudVirusScan),
        pretendOfflineInstall = store.switch("pkg_pretend_offline", pretendOfflineInstall),
        treatAllAsSystemApp = store.switch("pkg_treat_as_system", treatAllAsSystemApp),
        showExtendedApkInfo = store.switch("pkg_show_extended_info", showExtendedApkInfo),
        spoofInstallerSource = store.text("pkg_spoof_source", spoofInstallerSource)
    )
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

    internal fun stored(store: SettingStore) = copy(
        skipSplashAd = store.switch("mkt_skip_splash", skipSplashAd),
        blockPageAndSearchAds = store.switch("mkt_block_ads", blockPageAndSearchAds),
        blockUpdateDialog = store.switch("mkt_block_update_dialog", blockUpdateDialog),
        hideAppSecurityCheck = store.switch("mkt_hide_app_security", hideAppSecurityCheck),
        disableCustomizeIcon = store.switch("mkt_disable_custom_icon", disableCustomizeIcon),
        forceBottomBarBlur = store.switch("mkt_force_bottom_blur", forceBottomBarBlur),
        hiddenTabs = store.names("mkt_hidden_tabs", hiddenTabs),
        spoofMarketDevice = store.text("mkt_spoof_device", spoofMarketDevice),
        blockBgAppMonitor = store.switch("mkt_block_bg_app_monitor", blockBgAppMonitor)
    )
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

    internal fun stored(store: SettingStore) = copy(
        disableOtaValidate = store.switch("upd_disable_ota_validate", disableOtaValidate),
        allowOlderPatch = store.switch("upd_allow_older_patch", allowOlderPatch),
        blockAutoUpdateDialog = store.switch("upd_block_auto_update", blockAutoUpdateDialog),
        blockSotaUpdates = store.switch("upd_block_sota", blockSotaUpdates),
        spoofModDevice = store.text("upd_spoof_mod_device", spoofModDevice),
        sotaFilterPackages = store.text("upd_sota_filter_packages", sotaFilterPackages),
        spoofAndroidVersion = store.text("upd_spoof_android_version", spoofAndroidVersion),
        spoofOsVersion = store.text("upd_spoof_os_version", spoofOsVersion)
    )
}

data class DownloadsConfig(
    val blockXlDownloadDir: Boolean = false,
    val hideXunleiBrand: Boolean = false,
    val showFullDownloadUrl: Boolean = false
) {
    internal fun stored(store: SettingStore) = copy(
        blockXlDownloadDir = store.switch("dl_block_xl_dir", blockXlDownloadDir),
        hideXunleiBrand = store.switch("dl_hide_xunlei_brand", hideXunleiBrand),
        showFullDownloadUrl = store.switch("dl_show_full_url", showFullDownloadUrl)
    )
}

data class TelecomConfig(
    val hideVideoCrbt: Boolean = false,
    val floatingAnswerNoFullScreen: Boolean = false,
    val allowCallForwardMmi: Boolean = false
) {
    fun isAnyActive(): Boolean = hideVideoCrbt || floatingAnswerNoFullScreen || allowCallForwardMmi

    internal fun stored(store: SettingStore) = copy(
        hideVideoCrbt = store.switch("tel_hide_video_crbt", hideVideoCrbt),
        floatingAnswerNoFullScreen = store.switch("tel_floating_answer_no_fullscreen", floatingAnswerNoFullScreen),
        allowCallForwardMmi = store.switch("tel_allow_call_forward_mmi", allowCallForwardMmi)
    )
}

data class BrowserConfig(
    val skipSplashAndAds: Boolean = false,
    val blockUpdateCheck: Boolean = false,
    val hideSimpleHomeHeader: Boolean = false,
    val restoreSearchSelection: Boolean = false,
    val syncClientHintsUa: Boolean = false,
    /** Only the blocked addresses. The name and the key are from when [fixBackKey] belonged to it. */
    val fixBackKeyAndDisableBlacklist: Boolean = false,
    val fixBackKey: Boolean = false,
    val enableDebugAndPreRelease: Boolean = false
) {
    fun isAnyActive(): Boolean = skipSplashAndAds || blockUpdateCheck ||
        hideSimpleHomeHeader || restoreSearchSelection || syncClientHintsUa ||
        fixBackKeyAndDisableBlacklist || fixBackKey || enableDebugAndPreRelease

    internal fun stored(store: SettingStore) = copy(
        skipSplashAndAds = store.switch("brw_skip_splash_ads", skipSplashAndAds),
        blockUpdateCheck = store.switch("brw_block_update_check", blockUpdateCheck),
        hideSimpleHomeHeader = store.switch("brw_hide_simple_home_header", hideSimpleHomeHeader),
        restoreSearchSelection = store.switch("brw_restore_search_selection", restoreSearchSelection),
        syncClientHintsUa = store.switch("brw_sync_client_hints_ua", syncClientHintsUa),
        fixBackKeyAndDisableBlacklist = store.switch("brw_fix_back_disable_blacklist", fixBackKeyAndDisableBlacklist),
        fixBackKey = store.switch("brw_fix_back_key", fixBackKey),
        enableDebugAndPreRelease = store.switch("brw_enable_debug_prerelease", enableDebugAndPreRelease)
    )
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

    internal fun stored(store: SettingStore) = copy(
        skipSplashAndAds = store.switch("thm_skip_splash_ads", skipSplashAndAds),
        unlockFreeAndGuestLimit = store.switch("thm_unlock_free_guest_limit", unlockFreeAndGuestLimit),
        restoreLocalThemeImport = store.switch("thm_restore_local_import", restoreLocalThemeImport),
        unlockAiWallpaperEntry = store.switch("thm_unlock_ai_wallpaper", unlockAiWallpaperEntry),
        loopLockVideoWallpaper = store.switch("thm_loop_lock_video", loopLockVideoWallpaper),
        loopHomeVideoWallpaper = store.switch("thm_loop_home_video", loopHomeVideoWallpaper),
        bypassOldThemeVersionCheck = store.switch("thm_bypass_old_version_check", bypassOldThemeVersionCheck)
    )
}

data class SubScreenConfig(
    val unlockAllAppsAndPin: Boolean = false,
    val customDisplayTimeoutSec: Int = 0,
    val enableLiveBoardAndLyric: Boolean = false,
    val paUnlockUnlimitedWidgets: Boolean = false
) {
    fun isAnyActive(): Boolean = unlockAllAppsAndPin || customDisplayTimeoutSec > 0 ||
        enableLiveBoardAndLyric || paUnlockUnlimitedWidgets

    internal fun stored(store: SettingStore) = copy(
        unlockAllAppsAndPin = store.switch("sub_unlock_all_apps_pin", unlockAllAppsAndPin),
        customDisplayTimeoutSec = store.numberOrZero("sub_custom_display_timeout_sec", customDisplayTimeoutSec, 15..300),
        enableLiveBoardAndLyric = store.switch("sub_enable_live_board_lyric", enableLiveBoardAndLyric),
        paUnlockUnlimitedWidgets = store.switch("sub_pa_unlock_unlimited_widgets", paUnlockUnlimitedWidgets)
    )
}

data class Island4AndFlashlightConfig(
    val bridgeProgressToIsland: Boolean = false,
    val unlockAiNotifSummaryAndFocus: Boolean = false,
    val enhanceIslandGestures: Boolean = false,
    val lockscreenFlashlightAutoOn: Boolean = false
) {
    fun isAnyActive(): Boolean = bridgeProgressToIsland || unlockAiNotifSummaryAndFocus ||
        enhanceIslandGestures || lockscreenFlashlightAutoOn

    internal fun stored(store: SettingStore) = copy(
        bridgeProgressToIsland = store.switch("isl4_bridge_progress_to_island", bridgeProgressToIsland),
        unlockAiNotifSummaryAndFocus = store.switch("isl4_unlock_ai_notif_summary_focus", unlockAiNotifSummaryAndFocus),
        enhanceIslandGestures = store.switch("isl4_enhance_island_gestures", enhanceIslandGestures),
        lockscreenFlashlightAutoOn = store.switch("isl4_lockscreen_flashlight_auto_on", lockscreenFlashlightAutoOn)
    )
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
    val shadeWallpaperFade: Boolean = false,
    /** Notifications and the button that clears them look like those of Flyme. */
    val shadeCards: Boolean = false
) {
    /** The module puts the cards of the control centre in their places. */
    val ccArranged get() = ccLayoutOn || ccFlyme

    val changesMediaCard get() = mediaCover || mediaProgress != MediaProgress.SYSTEM || mediaHideOutput

    /** Widths are changed in the editor, which needs its button; an arranged panel does not use it. */
    val ccTileWidthsEditable get() = ccEditTileWidths && !ccArranged

    fun isAnyActive(): Boolean = autoExpandNotifications || disableHistoryNotifFold ||
        allowNotifPullDownFreeform || unlockNotifMaxCount || muteNotifWhenScreenOn || changesMediaCard ||
        ccHideEditButton || ccHideCarrierLabels || ccHideAfterTap || ccEditTileWidths || ccCustomTileColumns > 0 ||
        ccShowBrightnessAndVolumePct || ccBrightnessIconAuto || ccShow5gDetailToggle || ccLayoutOn || ccFlyme || shadeWallpaper ||
        shadeCards

    internal fun stored(store: SettingStore) = copy(
        autoExpandNotifications = store.switch("ncc_auto_expand_notifs", autoExpandNotifications),
        disableHistoryNotifFold = store.switch("ncc_disable_history_fold", disableHistoryNotifFold),
        allowNotifPullDownFreeform = store.switch("ncc_allow_notif_pull_freeform", allowNotifPullDownFreeform),
        unlockNotifMaxCount = store.switch("ncc_unlock_notif_max_count", unlockNotifMaxCount),
        muteNotifWhenScreenOn = store.switch("ncc_mute_notif_screen_on", muteNotifWhenScreenOn),
        mediaCover = store.switch("ncc_media_cover", mediaCover),
        mediaProgress = store.number("ncc_media_progress", mediaProgress, MediaProgress::clean),
        mediaHideOutput = store.switch("ncc_media_hide_output", mediaHideOutput),
        ccHideEditButton = store.switch("ncc_cc_hide_edit_button", ccHideEditButton),
        ccHideCarrierLabels = store.switch("ncc_cc_hide_carrier_labels", ccHideCarrierLabels),
        ccHideAfterTap = store.switch("ncc_cc_hide_after_tap", ccHideAfterTap),
        ccEditTileWidths = store.switch("ncc_cc_edit_tile_widths", ccEditTileWidths),
        ccCustomTileColumns = store.numberOrZero("ncc_cc_custom_tile_columns", ccCustomTileColumns, 3..6),
        ccShowBrightnessAndVolumePct = store.switch("ncc_cc_show_brightness_volume_pct", ccShowBrightnessAndVolumePct),
        ccBrightnessIconAuto = store.switch("ncc_cc_brightness_icon_auto", ccBrightnessIconAuto),
        ccShow5gDetailToggle = store.switch("ncc_cc_show_5g_detail_toggle", ccShow5gDetailToggle),
        ccLayoutOn = store.switch("ncc_cc_layout_on", ccLayoutOn),
        ccLayout = store.text("ncc_cc_layout", ccLayout) { CcLayout.parse(it)?.encode().orEmpty() },
        ccCorner = store.number("ncc_cc_corner", ccCorner, CcLayout.CORNERS),
        ccTileSquare = store.switch("ncc_cc_tile_square", ccTileSquare),
        ccTopButtons = store.switch("ncc_cc_top_buttons", ccTopButtons),
        ccHomeDevices = store.switch("ncc_cc_home_devices", ccHomeDevices),
        ccFlyme = store.switch("ncc_cc_flyme", ccFlyme),
        ccFlymeNoLabels = store.switch("ncc_cc_flyme_no_labels", ccFlymeNoLabels),
        shadeWallpaper = store.switch("ncc_shade_wallpaper", shadeWallpaper),
        shadeWallpaperFade = store.switch("ncc_shade_wallpaper_fade", shadeWallpaperFade),
        shadeCards = store.switch("ncc_shade_cards", shadeCards)
    )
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
    internal fun stored(store: SettingStore) = copy(
        unlockRecognizeBlacklist = store.switch("hai_unlock_recognize_blacklist", unlockRecognizeBlacklist),
        unlockGlobalAiWritingAndMemory = store.switch("hai_unlock_global_writing_memory", unlockGlobalAiWritingAndMemory),
        removeAllAiWatermarks = store.switch("hai_remove_all_ai_watermarks", removeAllAiWatermarks),
        openAiLinksInAnyBrowser = store.switch("hai_open_links_any_browser", openAiLinksInAnyBrowser),
        xiaoaiCustomSearchEngineUrl = store.text("hai_xiaoai_custom_search_url", xiaoaiCustomSearchEngineUrl),
        redirectAivsFolder = store.switch("hai_redirect_aivs_folder", redirectAivsFolder),
        voiceTriggerOfflineEnroll = store.switch("hai_voice_trigger_offline_enroll", voiceTriggerOfflineEnroll),
        portalOpenInAnyBrowser = store.switch("hai_portal_open_any_browser", portalOpenInAnyBrowser)
    )
}

data class ConnectAndAudioConfig(
    val btUnlockIslandPopupWhitelist: Boolean = false,
    val btEnhanceAirPodsAndHeadset: Boolean = false,
    /** Headsets read out the notifications of every app, and also while the screen is on. */
    val btReadAllNotifications: Boolean = false,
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

    internal fun stored(store: SettingStore) = copy(
        btUnlockIslandPopupWhitelist = store.switch("con_bt_unlock_island_popup", btUnlockIslandPopupWhitelist),
        btEnhanceAirPodsAndHeadset = store.switch("con_bt_enhance_airpods_headset", btEnhanceAirPodsAndHeadset),
        btReadAllNotifications = store.switch("con_bt_read_all_notifs", btReadAllNotifications),
        btUnlockAuracast = store.switch("con_bt_unlock_auracast", btUnlockAuracast),
        voipUnlockAllAppsRecording = store.switch("con_voip_unlock_all_apps_rec", voipUnlockAllAppsRecording),
        voipUnlockBtAndDistAudio = store.switch("con_voip_unlock_bt_dist_audio", voipUnlockBtAndDistAudio),
        carWithUnlockAllApps = store.switch("con_carwith_unlock_all_apps", carWithUnlockAllApps),
        carWithBypassModelAndCloud = store.switch("con_carwith_bypass_model_cloud", carWithBypassModelAndCloud),
        carWithUnlockResAndFps = store.switch("con_carwith_unlock_res_fps", carWithUnlockResAndFps),
        hcUnlockAppleWatchNotifFilter = store.switch("con_hc_unlock_aw_notif_filter", hcUnlockAppleWatchNotifFilter),
        hcUnlockMirrorCastAndClipboard = store.switch("con_hc_unlock_mirror_cast_clip", hcUnlockMirrorCastAndClipboard),
        hcBlockLeboJunkFiles = store.switch("con_hc_block_lebo_junk", hcBlockLeboJunkFiles),
        hcEnhanceAppleRelayAndAiSummary = store.switch("con_hc_enhance_apple_relay_ai", hcEnhanceAppleRelayAndAiSummary)
    )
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
    internal fun stored(store: SettingStore) = copy(
        shareAppFromLauncher = store.switch("ssn_share_app_from_launcher", shareAppFromLauncher),
        appIconNames = store.text("ssn_app_icon_names", appIconNames),
        shareBlockPinnedXiaoaiAndPin = store.switch("ssn_share_block_pinned_xiaoai", shareBlockPinnedXiaoaiAndPin),
        shareUseAospStyle = store.switch("ssn_share_use_aosp_style", shareUseAospStyle),
        shareHideMiShare = store.switch("ssn_share_hide_mi_share", shareHideMiShare),
        sharePinnedPackages = store.text("ssn_share_pinned_packages", sharePinnedPackages),
        shareHiddenPackages = store.text("ssn_share_hidden_packages", shareHiddenPackages),
        textMenuHiddenPackages = store.text("ssn_text_menu_hidden_packages", textMenuHiddenPackages),
        searchAddBingAndGoogle = store.switch("ssn_search_add_bing_google", searchAddBingAndGoogle),
        searchCustomEngineName = store.text("ssn_search_custom_engine_name", searchCustomEngineName),
        searchCustomEngineUrl = store.text("ssn_search_custom_engine_url", searchCustomEngineUrl),
        nfcScreenOffDetect = store.switch("ssn_nfc_screen_off_detect", nfcScreenOffDetect),
        nfcDisableTapSound = store.switch("ssn_nfc_disable_tap_sound", nfcDisableTapSound),
        tsmAutoToggleNfc = store.switch("ssn_tsm_auto_toggle_nfc", tsmAutoToggleNfc),
        blockSim2RoamActivate = store.switch("ssn_block_sim2_roam_activate", blockSim2RoamActivate)
    )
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

    internal fun stored(store: SettingStore) = copy(
        mmsBlockAdsAndButtons = store.switch("com_mms_block_ads_buttons", mmsBlockAdsAndButtons),
        mmsAutoCopyOtp = store.switch("com_mms_auto_copy_otp", mmsAutoCopyOtp),
        mmsDisableFraudTips = store.switch("com_mms_disable_fraud_tips", mmsDisableFraudTips),
        contactsBlockAds = store.switch("com_contacts_block_ads", contactsBlockAds),
        phoneUnlockNetworkMenus = store.switch("com_phone_unlock_network_menus", phoneUnlockNetworkMenus),
        phoneUnlockSmartDualSimAndWlan = store.switch("com_phone_unlock_smart_dual_sim_wlan", phoneUnlockSmartDualSimAndWlan),
        phoneDualSimVolteDataSwitch = store.switch("com_phone_dual_sim_volte_data_switch", phoneDualSimVolteDataSwitch),
        phoneDisableNonDataSimFiveG = store.switch("com_phone_disable_non_data_sim_5g", phoneDisableNonDataSimFiveG)
    )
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
    internal fun stored(store: SettingStore) = copy(
        remoteControllerBlockAds = store.switch("utl_remote_block_ads", remoteControllerBlockAds),
        barrageUnlockAllApps = store.switch("utl_barrage_unlock_all_apps", barrageUnlockAllApps),
        barrageNonClickable = store.switch("utl_barrage_non_clickable", barrageNonClickable),
        barrageMaxLength = store.numberOrZero("utl_barrage_max_length", barrageMaxLength, 16..120),
        backupAndHuanjiUnlockAll = store.switch("utl_backup_huanji_unlock_all", backupAndHuanjiUnlockAll),
        cloudAndPasswordsUnlockSync = store.switch("utl_cloud_passwords_unlock_sync", cloudAndPasswordsUnlockSync),
        hideStatusBarInScreenshots = store.switch("utl_screenshot_hide_status_bar", hideStatusBarInScreenshots),
        miFidoUnlockPasskeys = store.switch("utl_mifido_unlock_passkeys", miFidoUnlockPasskeys),
        imeUnlockFullScreenBar = store.switch("utl_ime_unlock_fullscreen_bar", imeUnlockFullScreenBar),
        phraseUnlockClipboardLimits = store.switch("utl_phrase_unlock_clipboard_limits", phraseUnlockClipboardLimits)
    )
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
    val liftVideoToolboxHeatLimit: Boolean = false,
    val appLockShufflePin: Boolean = false,
    val lockScreenShufflePin: Boolean = false,
    val lockScreenSlidePin: Boolean = false,
    /** Only installs over USB. The name and the key are from when [keepAccessibilityServices] belonged to it. */
    val bypassUsbInstallAndA11yGuard: Boolean = false,
    val keepAccessibilityServices: Boolean = false,
    val hideScreenShareIsland: Boolean = false,
    val networkAssistantBypassOffline: Boolean = false,
    val networkAssistantBlockAds: Boolean = false
) {
    internal fun stored(store: SettingStore) = copy(
        blockXsofFraudDb = store.switch("sec_block_xsof_db", blockXsofFraudDb),
        blockXsofSensorMonitor = store.switch("sec_block_xsof_monitor", blockXsofSensorMonitor),
        denyXsofExternalQuery = store.switch("sec_deny_xsof_query", denyXsofExternalQuery),
        blockPayAndAntiFraudMonitor = store.switch("sec_block_pay_antifraud", blockPayAndAntiFraudMonitor),
        blockGuardApkUpload = store.switch("sec_block_guard_upload", blockGuardApkUpload),
        blockGuardPushAndRootReport = store.switch("sec_block_guard_push_root", blockGuardPushAndRootReport),
        blockJoyoseCloudControl = store.switch("sec_block_joyose_cloud", blockJoyoseCloudControl),
        blockMiTrustDeviceStatus = store.switch("sec_block_mitrust", blockMiTrustDeviceStatus),
        blockMiuiAnalytics = store.switch("sec_block_analytics", blockMiuiAnalytics),
        skipHighRiskCountdown = store.switch("sec_skip_countdown", skipHighRiskCountdown),
        blockMalwareAppNotification = store.switch("sec_block_malware_notif", blockMalwareAppNotification),
        removeAppInfoReportButton = store.switch("sec_remove_report_btn", removeAppInfoReportButton),
        lockSecurityScore100 = store.switch("sec_lock_score_100", lockSecurityScore100),
        cleanSecurityHomeCards = store.switch("sec_clean_home_cards", cleanSecurityHomeCards),
        skipSecuritySplash = store.switch("sec_skip_splash", skipSecuritySplash),
        showBatteryScreenUsage = store.switch("sec_show_battery_screen_usage", showBatteryScreenUsage),
        showBatteryHiddenAndSystem = store.switch("sec_show_battery_hidden_system", showBatteryHiddenAndSystem),
        removeChainLaunchDialog = store.switch("sec_remove_chain_launch_dialog", removeChainLaunchDialog),
        unlockBubbleWhitelist = store.switch("sec_unlock_bubble_whitelist", unlockBubbleWhitelist),
        unlockSystemAppNetworkAndBattery = store.switch("sec_unlock_sys_app_net_battery", unlockSystemAppNetworkAndBattery),
        enhanceAppInfoGeekDetails = store.switch("sec_enhance_app_info_geek", enhanceAppInfoGeekDetails),
        hideLowBattery20Dialog = store.switch("sec_hide_low_battery_20_dialog", hideLowBattery20Dialog),
        cleanSidebarGameVideoToolbox = store.switch("sec_clean_sidebar_game_video", cleanSidebarGameVideoToolbox),
        liftVideoToolboxHeatLimit = store.switch("sec_lift_video_heat_limit", liftVideoToolboxHeatLimit),
        appLockShufflePin = store.switch("sec_applock_shuffle_pin", appLockShufflePin),
        lockScreenShufflePin = store.switch("sec_lock_screen_shuffle_pin", lockScreenShufflePin),
        lockScreenSlidePin = store.switch("sec_lock_screen_slide_pin", lockScreenSlidePin),
        bypassUsbInstallAndA11yGuard = store.switch("sec_bypass_usb_install_a11y", bypassUsbInstallAndA11yGuard),
        keepAccessibilityServices = store.switch("sec_keep_a11y_services", keepAccessibilityServices),
        hideScreenShareIsland = store.switch("sec_hide_screen_share_island", hideScreenShareIsland),
        networkAssistantBypassOffline = store.switch("sec_na_bypass_offline", networkAssistantBypassOffline),
        networkAssistantBlockAds = store.switch("sec_na_block_ads", networkAssistantBlockAds)
    )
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

    internal fun stored(store: SettingStore) = copy(
        corePatchDisableDigestVerify = store.switch("fw_corepatch_digest", corePatchDisableDigestVerify),
        corePatchAllowDowngrade = store.switch("fw_corepatch_downgrade", corePatchAllowDowngrade),
        corePatchAllowMismatchedSign = store.switch("fw_corepatch_sign", corePatchAllowMismatchedSign),
        corePatchBypassPermissionSign = store.switch("fw_corepatch_perm_sign", corePatchBypassPermissionSign),
        corePatchBypassMinSdk = store.switch("fw_corepatch_min_sdk", corePatchBypassMinSdk),
        useNativePackageInstaller = store.switch("fw_use_native_installer", useNativePackageInstaller),
        allowUninstallProtectedApps = store.switch("fw_allow_uninstall_protected", allowUninstallProtectedApps),
        bypassShellInstallCheck = store.switch("fw_bypass_shell_install", bypassShellInstallCheck),
        disableDomainVerification = store.switch("fw_disable_domain_verify", disableDomainVerification),
        disableFlagSecure = store.switch("fw_disable_flag_secure", disableFlagSecure),
        disableStrongAuthTimeout = store.switch("fw_disable_strong_auth", disableStrongAuthTimeout),
        allowAllRotations = store.switch("fw_allow_all_rotations", allowAllRotations),
        forceAdvancedTextureBlur = store.switch("fw_force_advanced_texture", forceAdvancedTextureBlur),
        hideOverlayAlertNotification = store.switch("fw_hide_overlay_notif", hideOverlayAlertNotification),
        unlockForceDarkWhitelist = store.switch("fw_unlock_force_dark_whitelist", unlockForceDarkWhitelist),
        rotationSuggestionMode = store.number("fw_rotation_suggestion_mode", rotationSuggestionMode, 0..2),
        appRefreshRateOn = store.switch("fw_app_refresh_rate_on", appRefreshRateOn),
        appRefreshRates = store.text("fw_app_refresh_rates", appRefreshRates),
        stopForceMiStoreAndDownload = store.switch("fw_stop_force_mistore_download", stopForceMiStoreAndDownload),
        customMediaVolumeSteps = store.numberOrZero("fw_custom_media_volume_steps", customMediaVolumeSteps, 15..60),
        disableHighVolumeWarning = store.switch("fw_disable_high_volume_warning", disableHighVolumeWarning),
        disableThermalKillAndLimit = store.switch("fw_disable_thermal_limit", disableThermalKillAndLimit),
        disableBackgroundAutoKill = store.switch("fw_disable_bg_kill", disableBackgroundAutoKill),
        disableClipboardToast = store.switch("fw_disable_clipboard_toast", disableClipboardToast),
        disableWakePathTrack = store.switch("fw_disable_wakepath", disableWakePathTrack),
        disableNonThermalDimming = store.switch("fw_disable_non_thermal_dimming", disableNonThermalDimming),
        unlockNavChargingCutoff = store.switch("fw_unlock_nav_charging_cutoff", unlockNavChargingCutoff),
        bgClipboardReadWhitelist = store.text("fw_bg_clipboard_read_whitelist", bgClipboardReadWhitelist),
        adbWifiKeepAlive = store.switch("fw_adb_wifi_keep_alive", adbWifiKeepAlive),
        adbWifiAutoStartOnBoot = store.switch("fw_adb_wifi_auto_start_on_boot", adbWifiAutoStartOnBoot),
        adbFixedTcpPortEnabled = store.switch("fw_adb_fixed_tcp_port_enabled", adbFixedTcpPortEnabled),
        adbFixedTcpPort = store.number("fw_adb_fixed_tcp_port", adbFixedTcpPort.coerceIn(1024, 65535), 1024..65535),
        unlockFreeformLimit = store.switch("fw_unlock_freeform_limit", unlockFreeformLimit),
        keepPinnedFreeformActive = store.switch("fw_keep_pinned_freeform_active", keepPinnedFreeformActive),
        forceFreeform = store.switch("fw_force_freeform", forceFreeform)
    )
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

    internal fun stored(store: SettingStore) = copy(
        mBackEnabled = store.switch("nav_mback", mBackEnabled),
        mBackTap = KeyTrigger.MBACK_TAP.stored(store, mBackTap),
        mBackHold = KeyTrigger.MBACK_HOLD.stored(store, mBackHold),
        mBackHaptics = store.switch("nav_mback_haptics", mBackHaptics),
        mBackHoldMs = store.number("nav_mback_hold_ms", mBackHoldMs) { if (it < 200) 0 else it.coerceAtMost(1000) },
        mBackWidth = store.number("nav_mback_width", mBackWidth, 48..140),
        hideGestureBar = store.switch("nav_hide_gesture_bar", hideGestureBar),
        customGestureBarSize = store.switch("nav_custom_bar_size", customGestureBarSize),
        gestureBarWidthScale = store.number("nav_bar_width_scale", gestureBarWidthScale, 0.4f..1.8f),
        gestureBarHeightScale = store.number("nav_bar_height_scale", gestureBarHeightScale, 0.5f..2.2f),
        gestureBarAlpha = store.number("nav_bar_alpha", gestureBarAlpha, 0.1f..1.0f),
        disableEdgeBackInLandscape = store.switch("nav_disable_edge_back_land", disableEdgeBackInLandscape),
        disableTaskSnapshotMask = store.switch("nav_disable_snapshot_mask", disableTaskSnapshotMask),
        hideRecentsClearButton = store.switch("nav_hide_recents_clear_btn", hideRecentsClearButton),
        hideFreeformGestureBar = store.switch("nav_hide_freeform_gesture_bar", hideFreeformGestureBar),
        gestureBarLift = store.switch("nav_gesture_bar_lift", gestureBarLift),
        gestureBarBounce = store.switch("nav_gesture_bar_bounce", gestureBarBounce),
        gestureBarLiftDp = store.number("nav_gesture_bar_lift_dp", gestureBarLiftDp, 2..9),
        customNavBarHeightDp = store.numberOrZero("nav_custom_bar_height_dp", customNavBarHeightDp, 8..48),
        customGestureBarColorEnabled = store.switch("nav_custom_bar_color_enabled", customGestureBarColorEnabled),
        gestureBarLightColorHex = store.text("nav_bar_light_color_hex", gestureBarLightColorHex) { it.ifBlank { "#FFFFFF" } },
        gestureBarDarkColorHex = store.text("nav_bar_dark_color_hex", gestureBarDarkColorHex) { it.ifBlank { "#000000" } },
        customBackGestureZone = store.switch("nav_custom_back_zone", customBackGestureZone),
        backGestureWidthScale = store.number("nav_back_width_scale", backGestureWidthScale, 0.5f..2.0f),
        backGestureTopLimitRatio = store.number("nav_back_top_limit_ratio", backGestureTopLimitRatio, 0.0f..0.6f),
        backGestureHapticMode = store.number("nav_back_haptic_mode", backGestureHapticMode, 0..2),
        fixPredictiveBackTravel = store.switch("nav_fix_predictive_back_travel", fixPredictiveBackTravel),
        hiddenRecentsPackages = store.text("nav_hidden_recents_packages", hiddenRecentsPackages),
        enableZeroDexNativeHomePatch = store.switch("nav_enable_zero_dex_native_patch_v2", enableZeroDexNativeHomePatch),
        shortcuts = KeyTrigger.shortcuts.associateWith { it.stored(store, shortcut(it)) }.filterValues { it != KeyShortcut() }
    )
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
    internal fun stored(store: SettingStore) = copy(
        enabled = store.switch("oh_small_screen", enabled),
        scale = store.number("oh_scale", scale, OneHandedConfig.SCALE),
        side = store.number("oh_side", side, OneHandedConfig.SIDE_FOLLOW..OneHandedConfig.SIDE_RIGHT),
        marginDp = store.number("oh_margin", marginDp, OneHandedConfig.MARGIN),
        background = store.number("oh_background", background, OneHandedConfig.BACKGROUND_WALLPAPER..OneHandedConfig.BACKGROUND_COLOR),
        backgroundColor = store.number("oh_background_color", backgroundColor) { it and 0xFFFFFF },
        keepOnSwitch = store.switch("oh_keep_on_switch", keepOnSwitch)
    )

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

    internal fun stored(store: SettingStore) = copy(
        injectSettingsEntry = store.switch("set_inject_entry", injectSettingsEntry),
        settingsEntryTitle = store.text("set_entry_title", settingsEntryTitle) { it.ifBlank { "HyperGO" } },
        settingsEntryPosition = store.number("set_entry_position", settingsEntryPosition, 0..2),
        quickGrantHighRiskPerms = store.switch("set_quick_grant_high_risk", quickGrantHighRiskPerms),
        directJumpHighRiskPerms = store.switch("set_direct_jump_high_risk", directJumpHighRiskPerms),
        unlockNeverSleepOption = store.switch("set_unlock_never_sleep", unlockNeverSleepOption),
        showWifiPlaintextPassword = store.switch("set_show_wifi_plaintext_pwd", showWifiPlaintextPassword),
        usbDefaultModeNoDialog = store.switch("set_usb_default_no_dialog", usbDefaultModeNoDialog),
        moreChannelOptions = store.switch("set_more_channel_options", moreChannelOptions),
        restoreGoogleAndCellularDebugEntry = store.switch("set_restore_google_cellular_debug", restoreGoogleAndCellularDebugEntry),
        unlockAndroidDataStorage = store.switch("stg_unlock_android_data", unlockAndroidDataStorage),
        fileExplorerSingleLineFolder = store.switch("stg_file_single_line", fileExplorerSingleLineFolder),
        bypassPhotoPicker = store.switch("stg_bypass_photopicker", bypassPhotoPicker)
    )
}

data class EngineeringConfig(
    val hideLauncherIcon: Boolean = false,
    val enableHotReload: Boolean = false,
    val safeModeFuseEnabled: Boolean = true,
    val safeModeFuseThreshold: Int = 3,
    val dexKitCacheEnabled: Boolean = true,
    val dexKitCacheEpoch: Int = 1
) {
    internal fun stored(store: SettingStore) = copy(
        hideLauncherIcon = store.switch("eng_hide_launcher_icon", hideLauncherIcon),
        enableHotReload = store.switch("eng_enable_hot_reload", enableHotReload),
        safeModeFuseEnabled = store.switch("eng_safe_mode_fuse", safeModeFuseEnabled),
        safeModeFuseThreshold = store.number("eng_safe_mode_threshold", safeModeFuseThreshold, 1..10),
        dexKitCacheEnabled = store.switch("eng_dexkit_cache_enabled", dexKitCacheEnabled),
        dexKitCacheEpoch = store.number("eng_dexkit_cache_epoch", dexKitCacheEpoch) { it.coerceAtLeast(1) }
    )
}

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
        stored(SettingWriter(editor))
        myDevice.writeTo(editor)
    }

    /** Everything but [myDevice], which is kept as text for the most part and also written for older versions. */
    private fun stored(store: SettingStore) = copy(
        packageInstaller = packageInstaller.stored(store),
        market = market.stored(store),
        updater = updater.stored(store),
        downloads = downloads.stored(store),
        telecom = telecom.stored(store),
        browser = browser.stored(store),
        themeManager = themeManager.stored(store),
        subScreen = subScreen.stored(store),
        island4 = island4.stored(store),
        notifCc = notifCc.stored(store),
        hyperAi = hyperAi.stored(store),
        connectAudio = connectAudio.stored(store),
        shareSearchNfc = shareSearchNfc.stored(store),
        commModem = commModem.stored(store),
        utilitiesIme = utilitiesIme.stored(store),
        security = security.stored(store),
        framework = framework.stored(store),
        gestureNav = gestureNav.stored(store),
        flyme = flyme.stored(store),
        settingsStorage = settingsStorage.stored(store),
        oneHanded = oneHanded.stored(store),
        engineering = engineering.stored(store)
    )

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

        fun fromPreferences(sp: SharedPreferences): SystemModulesConfig =
            SystemModulesConfig().stored(SettingReader(sp)).copy(myDevice = MyDeviceConfig.fromPreferences(sp))
    }
}
