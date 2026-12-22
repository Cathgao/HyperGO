package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.BrowserConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.DownloadsConfig
import com.eggfine.hypergo.hook.core.TelecomConfig
import com.eggfine.hypergo.hook.core.ThemeManagerConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem

@Composable
fun DownloadsPage(
    config: DownloadsConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((DownloadsConfig) -> DownloadsConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.download_folder_and_interface_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_xldownload_folder),
                    summary = stringResource(R.string.block_xldownload_folder_summary),
                    checked = config.blockXlDownloadDir,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXlDownloadDir = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_xunlei_branding),
                    summary = stringResource(R.string.hide_xunlei_branding_summary),
                    checked = config.hideXunleiBrand,
                    onCheckedChange = { v -> onUpdate { it.copy(hideXunleiBrand = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.always_show_full_download_link),
                    summary = stringResource(R.string.always_show_full_download_link_summary),
                    checked = config.showFullDownloadUrl,
                    onCheckedChange = { v -> onUpdate { it.copy(showFullDownloadUrl = v) } }
                )
            }
        }
    }
}

@Composable
fun BrowserPage(
    config: BrowserConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((BrowserConfig) -> BrowserConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.ad_and_update_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_splash_screen_and_block_ads),
                    summary = stringResource(R.string.skip_splash_screen_and_block_ads_summary),
                    checked = config.skipSplashAndAds,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAndAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_in_app_update_checks),
                    summary = stringResource(R.string.disable_in_app_update_checks_summary),
                    checked = config.blockUpdateCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(blockUpdateCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_simple_home_page_header),
                    summary = stringResource(R.string.hide_simple_home_page_header_summary),
                    checked = config.hideSimpleHomeHeader,
                    onCheckedChange = { v -> onUpdate { it.copy(hideSimpleHomeHeader = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.browsing_and_advanced_debugging))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_search_picks_switch),
                    summary = stringResource(R.string.restore_search_picks_switch_summary),
                    checked = config.restoreSearchSelection,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreSearchSelection = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.sync_client_hints_when_switching_ua),
                    summary = stringResource(R.string.sync_client_hints_when_switching_ua_summary),
                    checked = config.syncClientHintsUa,
                    onCheckedChange = { v -> onUpdate { it.copy(syncClientHintsUa = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fix_back_button_and_disable_url),
                    summary = stringResource(R.string.fix_back_button_and_disable_url_summary),
                    checked = config.fixBackKeyAndDisableBlacklist,
                    onCheckedChange = { v -> onUpdate { it.copy(fixBackKeyAndDisableBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_legacy_debug_and_staging_menu),
                    summary = stringResource(R.string.enable_legacy_debug_and_staging_menu_summary),
                    checked = config.enableDebugAndPreRelease,
                    onCheckedChange = { v -> onUpdate { it.copy(enableDebugAndPreRelease = v) } }
                )
            }
        }
    }
}

@Composable
fun ThemeManagerPage(
    config: ThemeManagerConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ThemeManagerConfig) -> ThemeManagerConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.interface_cleanup_and_download_limits))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_splash_screen_and_remove_themes),
                    summary = stringResource(R.string.skip_splash_screen_and_remove_themes_summary),
                    checked = config.skipSplashAndAds,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAndAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_free_download_limit_when_signed),
                    summary = stringResource(R.string.remove_free_download_limit_when_signed_summary),
                    checked = config.unlockFreeAndGuestLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockFreeAndGuestLimit = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.local_import_and_hidden_features))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_local_theme_import_button),
                    summary = stringResource(R.string.restore_local_theme_import_button_summary),
                    checked = config.restoreLocalThemeImport,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreLocalThemeImport = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_ai_wallpaper_creation),
                    summary = stringResource(R.string.unlock_ai_wallpaper_creation_summary),
                    checked = config.unlockAiWallpaperEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAiWallpaperEntry = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.support_legacy_theme_packages),
                    summary = stringResource(R.string.support_legacy_theme_packages_summary),
                    checked = config.bypassOldThemeVersionCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassOldThemeVersionCheck = v) } }
                )
            }
        }
    }
}

@Composable
fun TelecomPage(
    config: TelecomConfig,
    connectConfig: ConnectAndAudioConfig = ConnectAndAudioConfig(),
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((TelecomConfig) -> TelecomConfig) -> Unit,
    onUpdateConnect: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.ai_voip_call_recording_all_apps))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_voip_call_recording_all_apps),
                    summary = stringResource(R.string.unlock_voip_call_recording_all_apps_summary),
                    checked = connectConfig.voipUnlockAllAppsRecording,
                    onCheckedChange = { v -> onUpdateConnect { it.copy(voipUnlockAllAppsRecording = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bluetooth_mic_and_cross_device_audio),
                    summary = stringResource(R.string.bluetooth_mic_and_cross_device_audio_summary),
                    checked = connectConfig.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdateConnect { it.copy(voipUnlockBtAndDistAudio = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.phone_and_dialer_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_video_ringback_tones_crbt),
                    summary = stringResource(R.string.hide_video_ringback_tones_crbt_summary),
                    checked = config.hideVideoCrbt,
                    onCheckedChange = { v -> onUpdate { it.copy(hideVideoCrbt = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.answer_from_banner_without_going_full),
                    summary = stringResource(R.string.answer_from_banner_without_going_full_summary),
                    checked = config.floatingAnswerNoFullScreen,
                    onCheckedChange = { v -> onUpdate { it.copy(floatingAnswerNoFullScreen = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_dialing_call_forwarding_mmi_codes),
                    summary = stringResource(R.string.allow_dialing_call_forwarding_mmi_codes_summary),
                    checked = config.allowCallForwardMmi,
                    onCheckedChange = { v -> onUpdate { it.copy(allowCallForwardMmi = v) } }
                )
            }
        }
    }
}
