package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoNotice
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import kotlin.math.roundToInt

@Composable
fun HyperAiPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.hyperai_super_xiaoai_and_voice_wake))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_xiaoai_screen_recognition_blocklist),
                    summary = stringResource(R.string.remove_xiaoai_screen_recognition_blocklist_summary),
                    checked = config.hyperAi.unlockRecognizeBlacklist,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(unlockRecognizeBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.open_ai_writing_and_device_memory),
                    summary = stringResource(R.string.open_ai_writing_and_device_memory_summary),
                    checked = config.hyperAi.unlockGlobalAiWritingAndMemory,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(unlockGlobalAiWritingAndMemory = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_recording_wake_word_offline),
                    summary = stringResource(R.string.allow_recording_wake_word_offline_summary),
                    checked = config.hyperAi.voiceTriggerOfflineEnroll,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(voiceTriggerOfflineEnroll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_hyperai_and_beta_watermarks),
                    summary = stringResource(R.string.remove_hyperai_and_beta_watermarks_summary),
                    checked = config.hyperAi.removeAllAiWatermarks,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(removeAllAiWatermarks = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.taplus_browser_choice_and_folder_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_any_browser_ai_search),
                    summary = stringResource(R.string.use_any_browser_ai_search_summary),
                    checked = config.hyperAi.openAiLinksInAnyBrowser,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(openAiLinksInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.open_taplus_links_in_any_browser),
                    summary = stringResource(R.string.open_taplus_links_in_any_browser_summary),
                    checked = config.hyperAi.portalOpenInAnyBrowser,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(portalOpenInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.redirect_aivs_cache_folder),
                    summary = stringResource(R.string.redirect_aivs_cache_folder_summary),
                    checked = config.hyperAi.redirectAivsFolder,
                    onCheckedChange = { v -> onUpdate.hyperAi { it.copy(redirectAivsFolder = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.super_xiaoai_custom_search_url),
                    value = config.hyperAi.xiaoaiCustomSearchEngineUrl,
                    placeholder = stringResource(R.string.super_xiaoai_custom_search_url_hint),
                    onValueConfirm = { v -> onUpdate.hyperAi { it.copy(xiaoaiCustomSearchEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun BluetoothHeadsetsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.bluetooth_hyperisland_and_third_party_earbuds))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_bluetooth_pairing_pop_up_allowlist),
                    summary = stringResource(R.string.unlock_bluetooth_pairing_pop_up_allowlist_summary),
                    checked = config.connectAudio.btUnlockIslandPopupWhitelist,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(btUnlockIslandPopupWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.better_airpods_battery_and_announcements),
                    summary = stringResource(R.string.better_airpods_battery_and_announcements_summary),
                    checked = config.connectAudio.btEnhanceAirPodsAndHeadset,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(btEnhanceAirPodsAndHeadset = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.read_out_notifications_from_every_app),
                    summary = stringResource(R.string.read_out_notifications_from_every_app_summary),
                    checked = config.connectAudio.btReadAllNotifications,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(btReadAllNotifications = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_auracast_broadcast_audio),
                    summary = stringResource(R.string.unlock_auracast_broadcast_audio_summary),
                    checked = config.connectAudio.btUnlockAuracast,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(btUnlockAuracast = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.wireless_recording_and_cross_device_audio))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.bluetooth_mic_and_cross_device_audio),
                    summary = stringResource(R.string.bluetooth_mic_and_cross_device_audio_limits_summary),
                    checked = config.connectAudio.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(voipUnlockBtAndDistAudio = v) } }
                )
            }
        }
    }
}

@Composable
fun HyperConnectPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.apple_ecosystem_and_screen_handoff))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_apple_watch_notification_allowlist),
                    summary = stringResource(R.string.unlock_apple_watch_notification_allowlist_summary),
                    checked = config.connectAudio.hcUnlockAppleWatchNotifFilter,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(hcUnlockAppleWatchNotifFilter = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.better_apple_call_relay_and_ai),
                    summary = stringResource(R.string.better_apple_call_relay_and_ai_summary),
                    checked = config.connectAudio.hcEnhanceAppleRelayAndAiSummary,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(hcEnhanceAppleRelayAndAiSummary = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_screen_handoff_and_pc_clipboard),
                    summary = stringResource(R.string.unlock_screen_handoff_and_pc_clipboard_summary),
                    checked = config.connectAudio.hcUnlockMirrorCastAndClipboard,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(hcUnlockMirrorCastAndClipboard = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.screen_casting_folder_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_lebo_casting_junk_folder),
                    summary = stringResource(R.string.block_lebo_casting_junk_folder_summary),
                    checked = config.connectAudio.hcBlockLeboJunkFiles,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(hcBlockLeboJunkFiles = v) } }
                )
            }
        }
    }
}

@Composable
fun CarWithPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.carwith_4_0))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_in_car_app_allowlist),
                    summary = stringResource(R.string.unlock_in_car_app_allowlist_summary),
                    checked = config.connectAudio.carWithUnlockAllApps,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(carWithUnlockAllApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_car_model_blocklist_and_cloud),
                    summary = stringResource(R.string.bypass_car_model_blocklist_and_cloud_summary),
                    checked = config.connectAudio.carWithBypassModelAndCloud,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(carWithBypassModelAndCloud = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_high_resolution_and_frame_rate),
                    summary = stringResource(R.string.unlock_high_resolution_and_frame_rate_summary),
                    checked = config.connectAudio.carWithUnlockResAndFps,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(carWithUnlockResAndFps = v) } }
                )
            }
        }
    }
}

@Composable
fun RearDisplayPage(
    /** Whether the phone has a rear display. */
    isSupported: Boolean,
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem,
    onRestartRearDisplay: () -> Unit
) {
    HyperGoPageList(contentPadding, modifier) {
        if (!isSupported) {
            item { HyperGoNotice(stringResource(R.string.unsupported_device), stringResource(R.string.no_rear_display)) }
            return@HyperGoPageList
        }
        item {
            HyperGoSectionTitle(stringResource(R.string.xiaomi_17_pro_rear_display))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_rear_display_app_allowlist),
                    summary = stringResource(R.string.unlock_rear_display_app_allowlist_summary),
                    checked = config.subScreen.unlockAllAppsAndPin,
                    onCheckedChange = { v -> onUpdate.subScreen { it.copy(unlockAllAppsAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_live_rear_dashboard_and_lyrics),
                    summary = stringResource(R.string.unlock_live_rear_dashboard_and_lyrics_summary),
                    checked = config.subScreen.enableLiveBoardAndLyric,
                    onCheckedChange = { v -> onUpdate.subScreen { it.copy(enableLiveBoardAndLyric = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_rear_display_timeout_seconds),
                    value = config.subScreen.customDisplayTimeoutSec.toFloat(),
                    valueRange = 15f..300f,
                    defaultValue = 0f,
                    unitSuffix = "s",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val sec = raw.roundToInt()
                        if (sec < 15) stringResource(R.string.system_default) else "${sec}s"
                    },
                    onLiveValueChange = { raw ->
                        val sec = raw.roundToInt()
                        val normalized = if (sec < 8) 0 else sec.coerceIn(15, 300)
                        onUpdate.subScreen { it.copy(customDisplayTimeoutSec = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val sec = raw.roundToInt()
                        val normalized = if (sec < 8) 0 else sec.coerceIn(15, 300)
                        onUpdate.subScreen { it.copy(customDisplayTimeoutSec = normalized) }
                    }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.restart_rear_display_and_app_vault),
                    summary = stringResource(R.string.restart_rear_display_and_app_vault_summary),
                    trailingText = stringResource(R.string.restart_action),
                    onClick = onRestartRearDisplay
                )
            }
        }
    }
}
