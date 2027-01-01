package com.eggfine.hypergo.ui.screens.modules

import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.hook.core.AppIconNames
import com.eggfine.hypergo.hook.core.AppRefreshRates
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoAppPickerItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.hyperGoSearchHighlight
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun DisplayAndSoundPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.display_rotation_and_dark_mode))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_360_screen_rotation),
                    summary = stringResource(R.string.allow_360_screen_rotation_summary),
                    checked = config.framework.allowAllRotations,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(allowAllRotations = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.rotation_suggestion_button_in_corner),
                    options = listOf(stringResource(R.string.system_default), stringResource(R.string.force_on), stringResource(R.string.force_off)),
                    selectedIndex = config.framework.rotationSuggestionMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate.framework { it.copy(rotationSuggestionMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.force_advanced_materials_everywhere),
                    summary = stringResource(R.string.force_advanced_materials_everywhere_summary),
                    checked = config.framework.forceAdvancedTextureBlur,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(forceAdvancedTextureBlur = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_forced_dark_mode_allowlist),
                    summary = stringResource(R.string.unlock_forced_dark_mode_allowlist_summary),
                    checked = config.framework.unlockForceDarkWhitelist,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(unlockForceDarkWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_never_screen_timeout_option),
                    summary = stringResource(R.string.unlock_never_screen_timeout_option_summary),
                    checked = config.settingsStorage.unlockNeverSleepOption,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(unlockNeverSleepOption = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.refresh_rate))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.app_refresh_rate),
                    summary = stringResource(R.string.app_refresh_rate_summary),
                    checked = config.framework.appRefreshRateOn,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(appRefreshRateOn = v) } }
                )
                if (config.framework.appRefreshRateOn) {
                    // One setting for all of them, which has its name only where settings are listed.
                    Column(Modifier.hyperGoSearchHighlight(LocalHighlightedItemTitle.current == stringResource(R.string.app_refresh_rate_apps))) {
                        AppRefreshRateRows(config.framework.appRefreshRates) { rate, packages ->
                            onUpdate.framework { it.copy(appRefreshRates = AppRefreshRates.assign(it.appRefreshRates, rate, packages)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.fine_media_volume_control))
            HyperGoCard {
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_media_volume_steps),
                    value = config.framework.customMediaVolumeSteps.toFloat(),
                    valueRange = 15f..60f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_steps),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val steps = raw.roundToInt()
                        if (steps < 15) stringResource(R.string.system_default) else stringResource(R.string.value_steps, steps)
                    },
                    onLiveValueChange = { raw ->
                        val steps = raw.roundToInt()
                        val normalized = if (steps < 8) 0 else steps.coerceIn(15, 60)
                        onUpdate.framework { it.copy(customMediaVolumeSteps = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val steps = raw.roundToInt()
                        val normalized = if (steps < 8) 0 else steps.coerceIn(15, 60)
                        onUpdate.framework { it.copy(customMediaVolumeSteps = normalized) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_high_volume_warning),
                    summary = stringResource(R.string.disable_high_volume_warning_summary),
                    checked = config.framework.disableHighVolumeWarning,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableHighVolumeWarning = v) } }
                )
            }
        }
    }
}

/** The apps of each rate that the screen has, as an app can only be kept at one of these. */
@Composable
private fun AppRefreshRateRows(stored: String, onChoose: (rate: Int, packages: List<String>) -> Unit) {
    val context = LocalContext.current
    val offered = remember {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        AppRefreshRates.offered(display?.supportedModes.orEmpty().map { it.refreshRate }, AppRefreshRates.official())
    }
    val chosen = remember(stored) { AppRefreshRates.parse(stored) }
    // Those of another phone stay until they are removed, without doing anything.
    for (rate in (offered + chosen.values).distinct().sorted()) {
        HyperGoDivider()
        HyperGoAppPickerItem(
            title = stringResource(if (rate in offered) R.string.app_refresh_rate_up_to else R.string.app_refresh_rate_missing, rate),
            summary = "",
            value = InstalledApps.formatPackages(chosen.filterValues { it == rate }.keys.toList()),
            multiple = true,
            launchable = true,
            onValueConfirm = { onChoose(rate, InstalledApps.parsePackages(it)) }
        )
    }
}

@Composable
fun BackgroundAndPerformancePage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.thermal_brightness_and_charging_protection))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_thermal_process_kills_and_frame),
                    summary = stringResource(R.string.remove_thermal_process_kills_and_frame_summary),
                    checked = config.framework.disableThermalKillAndLimit,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableThermalKillAndLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_automatic_background_kills),
                    summary = stringResource(R.string.stop_automatic_background_kills_summary),
                    checked = config.framework.disableBackgroundAutoKill,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableBackgroundAutoKill = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_non_thermal_screen_dimming),
                    summary = stringResource(R.string.stop_non_thermal_screen_dimming_summary),
                    checked = config.framework.disableNonThermalDimming,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableNonThermalDimming = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_navigation_charging_limit),
                    summary = stringResource(R.string.remove_navigation_charging_limit_summary),
                    checked = config.framework.unlockNavChargingCutoff,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(unlockNavChargingCutoff = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_background_wake_up_chain_tracking),
                    summary = stringResource(R.string.disable_background_wake_up_chain_tracking_summary),
                    checked = config.framework.disableWakePathTrack,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableWakePathTrack = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.battery))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_20_percent_low_battery_dialog),
                    summary = stringResource(R.string.hide_20_percent_low_battery_dialog_summary),
                    checked = config.security.hideLowBattery20Dialog,
                    onCheckedChange = { v -> onUpdate.security { it.copy(hideLowBattery20Dialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_screen_usage_and_screen),
                    summary = stringResource(R.string.show_screen_usage_and_screen_summary),
                    checked = config.security.showBatteryScreenUsage,
                    onCheckedChange = { v -> onUpdate.security { it.copy(showBatteryScreenUsage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_hidden_apps_and_system_usage),
                    summary = stringResource(R.string.show_hidden_apps_and_system_usage_summary),
                    checked = config.security.showBatteryHiddenAndSystem,
                    onCheckedChange = { v -> onUpdate.security { it.copy(showBatteryHiddenAndSystem = v) } }
                )
            }
        }
    }
}

@Composable
fun CallsAndMessagesPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.ai_voip_call_recording_all_apps))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_voip_call_recording_all_apps),
                    summary = stringResource(R.string.unlock_voip_call_recording_all_apps_summary),
                    checked = config.connectAudio.voipUnlockAllAppsRecording,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(voipUnlockAllAppsRecording = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bluetooth_mic_and_cross_device_audio),
                    summary = stringResource(R.string.bluetooth_mic_and_cross_device_audio_summary),
                    checked = config.connectAudio.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdate.connectAudio { it.copy(voipUnlockBtAndDistAudio = v) } }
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
                    checked = config.telecom.hideVideoCrbt,
                    onCheckedChange = { v -> onUpdate.telecom { it.copy(hideVideoCrbt = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.answer_from_banner_without_going_full),
                    summary = stringResource(R.string.answer_from_banner_without_going_full_summary),
                    checked = config.telecom.floatingAnswerNoFullScreen,
                    onCheckedChange = { v -> onUpdate.telecom { it.copy(floatingAnswerNoFullScreen = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_dialing_call_forwarding_mmi_codes),
                    summary = stringResource(R.string.allow_dialing_call_forwarding_mmi_codes_summary),
                    checked = config.telecom.allowCallForwardMmi,
                    onCheckedChange = { v -> onUpdate.telecom { it.copy(allowCallForwardMmi = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_messages))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.copy_verification_codes_automatically),
                    summary = stringResource(R.string.copy_verification_codes_automatically_summary),
                    checked = config.commModem.mmsAutoCopyOtp,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(mmsAutoCopyOtp = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_overseas_message_and_suspected_fraud),
                    summary = stringResource(R.string.hide_overseas_message_and_suspected_fraud_summary),
                    checked = config.commModem.mmsDisableFraudTips,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(mmsDisableFraudTips = v) } }
                )
            }
        }
    }
}

@Composable
fun SimAndNfcPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.v5g_bands_and_dual_sim))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_hidden_network_types_and_nr),
                    summary = stringResource(R.string.unlock_hidden_network_types_and_nr_summary),
                    checked = config.commModem.phoneUnlockNetworkMenus,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(phoneUnlockNetworkMenus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_smart_dual_sim_and_wifi),
                    summary = stringResource(R.string.unlock_smart_dual_sim_and_wifi_summary),
                    checked = config.commModem.phoneUnlockSmartDualSimAndWlan,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(phoneUnlockSmartDualSimAndWlan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.switch_data_automatically_during_volte_calls),
                    summary = stringResource(R.string.switch_data_automatically_during_volte_calls_summary),
                    checked = config.commModem.phoneDualSimVolteDataSwitch,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(phoneDualSimVolteDataSwitch = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_non_data_sim_5g),
                    summary = stringResource(R.string.disable_non_data_sim_5g_summary),
                    checked = config.commModem.phoneDisableNonDataSimFiveG,
                    onCheckedChange = { v -> onUpdate.commModem { it.copy(phoneDisableNonDataSimFiveG = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_sim_2_roaming_from_triggering),
                    summary = stringResource(R.string.stop_sim_2_roaming_from_triggering_summary),
                    checked = config.shareSearchNfc.blockSim2RoamActivate,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(blockSim2RoamActivate = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.nfc_and_xiaomi_smart_card))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_nfc_with_screen_off),
                    summary = stringResource(R.string.use_nfc_with_screen_off_summary),
                    checked = config.shareSearchNfc.nfcScreenOffDetect,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(nfcScreenOffDetect = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.mute_nfc_tap_sound),
                    summary = stringResource(R.string.mute_nfc_tap_sound_summary),
                    checked = config.shareSearchNfc.nfcDisableTapSound,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(nfcDisableTapSound = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.turn_nfc_on_and_off),
                    summary = stringResource(R.string.turn_nfc_on_and_off_summary),
                    checked = config.shareSearchNfc.tsmAutoToggleNfc,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(tsmAutoToggleNfc = v) } }
                )
            }
        }
    }
}

@Composable
fun KeyboardPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.third_party_keyboards_and_clipboard_phrases))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_full_screen_keyboard_layout_third),
                    summary = stringResource(R.string.unlock_full_screen_keyboard_layout_third_summary),
                    checked = config.utilitiesIme.imeUnlockFullScreenBar,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(imeUnlockFullScreenBar = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_phrase_and_clipboard_limits),
                    summary = stringResource(R.string.remove_phrase_and_clipboard_limits_summary),
                    checked = config.utilitiesIme.phraseUnlockClipboardLimits,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(phraseUnlockClipboardLimits = v) } }
                )
            }
        }
    }
}

@Composable
fun FilesAndBackupPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.storage_folders_and_pickers))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_access_android_data_and_obb),
                    summary = stringResource(R.string.unlock_access_android_data_and_obb_summary),
                    checked = config.settingsStorage.unlockAndroidDataStorage,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(unlockAndroidDataStorage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.single_line_file_names_and_long),
                    summary = stringResource(R.string.single_line_file_names_and_long_summary),
                    checked = config.settingsStorage.fileExplorerSingleLineFolder,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(fileExplorerSingleLineFolder = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_system_photo_picker),
                    summary = stringResource(R.string.bypass_system_photo_picker_summary),
                    checked = config.settingsStorage.bypassPhotoPicker,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(bypassPhotoPicker = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_backup_sync))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_app_limits_in_backup),
                    summary = stringResource(R.string.remove_app_limits_in_backup_summary),
                    checked = config.utilitiesIme.backupAndHuanjiUnlockAll,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(backupAndHuanjiUnlockAll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.complete_xiaomi_cloud_sync_list),
                    summary = stringResource(R.string.complete_xiaomi_cloud_sync_list_summary),
                    checked = config.utilitiesIme.cloudAndPasswordsUnlockSync,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(cloudAndPasswordsUnlockSync = v) } }
                )
            }
        }
    }
}

/** The icons on the home screen: their names, and what the menu of an icon can do. */
@Composable
fun HomeIconsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoCard {
                AppIconNameRows(config.shareSearchNfc.appIconNames) { packageName, name ->
                    onUpdate.shareSearchNfc { it.copy(appIconNames = AppIconNames.assign(it.appIconNames, packageName, name)) }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.share_app_from_launcher),
                    summary = stringResource(R.string.share_app_from_launcher_summary),
                    checked = config.shareSearchNfc.shareAppFromLauncher,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(shareAppFromLauncher = v) } }
                )
            }
        }
    }
}

@Composable
fun ShareAndSearchPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_share_sheet))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_clean_aosp_share_sheet),
                    summary = stringResource(R.string.use_clean_aosp_share_sheet_summary),
                    checked = config.shareSearchNfc.shareUseAospStyle,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(shareUseAospStyle = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_pinned_ask_xiaoai_rear_display),
                    summary = stringResource(R.string.block_pinned_ask_xiaoai_rear_display_summary),
                    checked = config.shareSearchNfc.shareBlockPinnedXiaoaiAndPin,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(shareBlockPinnedXiaoaiAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_mi_share),
                    summary = stringResource(R.string.hide_mi_share_summary),
                    checked = config.shareSearchNfc.shareHideMiShare,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(shareHideMiShare = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.packages_pinned_in_share_sheet),
                    summary = stringResource(R.string.packages_pinned_in_share_sheet_hint),
                    value = config.shareSearchNfc.sharePinnedPackages,
                    multiple = true,
                    onValueConfirm = { v -> onUpdate.shareSearchNfc { it.copy(sharePinnedPackages = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.packages_hidden_from_share_sheet),
                    summary = stringResource(R.string.packages_hidden_from_share_sheet_hint),
                    value = config.shareSearchNfc.shareHiddenPackages,
                    multiple = true,
                    onValueConfirm = { v -> onUpdate.shareSearchNfc { it.copy(shareHiddenPackages = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_text_menu))
            HyperGoCard {
                HyperGoAppPickerItem(
                    title = stringResource(R.string.packages_hidden_from_text_menu),
                    summary = stringResource(R.string.packages_hidden_from_text_menu_hint),
                    value = config.shareSearchNfc.textMenuHiddenPackages,
                    multiple = true,
                    inTextMenu = true,
                    onValueConfirm = { v -> onUpdate.shareSearchNfc { it.copy(textMenuHiddenPackages = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.global_search_engines))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.add_bing_and_google_search),
                    summary = stringResource(R.string.add_bing_and_google_search_summary),
                    checked = config.shareSearchNfc.searchAddBingAndGoogle,
                    onCheckedChange = { v -> onUpdate.shareSearchNfc { it.copy(searchAddBingAndGoogle = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.custom_search_engine_name),
                    value = config.shareSearchNfc.searchCustomEngineName,
                    placeholder = stringResource(R.string.custom_search_engine_name_hint),
                    onValueConfirm = { v -> onUpdate.shareSearchNfc { it.copy(searchCustomEngineName = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.custom_search_engine_url_template),
                    value = config.shareSearchNfc.searchCustomEngineUrl,
                    placeholder = stringResource(R.string.custom_search_engine_url_template_hint),
                    onValueConfirm = { v -> onUpdate.shareSearchNfc { it.copy(searchCustomEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

/** A row to pick an app, and below it those that have another name. An empty name gives an app its own one back. */
@Composable
private fun AppIconNameRows(stored: String, onChange: (packageName: String, name: String) -> Unit) {
    val context = LocalContext.current
    val names = remember(stored) { AppIconNames.parse(stored) }
    var edited by rememberSaveable { mutableStateOf<String?>(null) }
    val labels by produceState(emptyMap<String, String>(), names.keys) {
        value = withContext(Dispatchers.IO) { names.keys.associateWith { InstalledApps.label(context, it) } }
    }

    HyperGoAppPickerItem(
        title = stringResource(R.string.rename_app_icons),
        summary = stringResource(R.string.rename_app_icons_summary),
        value = "",
        multiple = false,
        launchable = true,
        state = if (names.isEmpty()) null else stringResource(R.string.apps_selected, names.size),
        onValueConfirm = { edited = InstalledApps.parsePackages(it).firstOrNull() }
    )
    for ((packageName, name) in names) {
        HyperGoDivider()
        HyperGoActionItem(title = labels[packageName] ?: packageName, trailingText = name, onClick = { edited = packageName })
    }

    AppIconNameDialog(edited, names, { edited = null }) { packageName, name ->
        edited = null
        onChange(packageName, name)
    }
}

/** An app whose name is being edited, a new one each time, so that what was typed before is gone. */
private class OpenedIcon(val packageName: String, val name: String)

@Composable
private fun AppIconNameDialog(
    packageName: String?, names: Map<String, String>, onDismiss: () -> Unit, onSave: (packageName: String, name: String) -> Unit
) {
    val context = LocalContext.current
    val opened = remember(packageName) { packageName?.let { OpenedIcon(it, names[it].orEmpty()) } }
    // Stays as it is while the dialog goes away.
    var shown by remember { mutableStateOf(opened) }
    if (opened != null) shown = opened
    val label = remember(shown) { shown?.let { InstalledApps.label(context, it.packageName) }.orEmpty() }
    val current = shown?.name.orEmpty()
    var draft by remember(shown) { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    val save = { name: String -> packageName?.let { onSave(it, name) } ?: Unit }

    HyperGoModalDialog(
        show = packageName != null,
        title = label,
        summary = stringResource(R.string.rename_app_icons_hint),
        onDismissRequest = onDismiss,
        content = {
            HyperGoDialogTextField(
                value = draft,
                onValueChange = { draft = it.copy(text = AppIconNames.shorten(it.text)) },
                placeholder = label,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save(draft.text) })
            )
        },
        actions = {
            if (current.isEmpty()) {
                HyperGoDialogButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
            } else {
                HyperGoDialogButton(stringResource(R.string.light_delete), { save("") }, Modifier.weight(1f), isDestructive = true)
            }
            HyperGoDialogButton(
                text = stringResource(R.string.light_save),
                onClick = { save(draft.text) },
                modifier = Modifier.weight(1f),
                isPrimary = true
            )
        }
    )
}

@Composable
fun SystemSettingsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.settings_entry_injection))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_hypergo_on_settings_home_page),
                    summary = stringResource(R.string.show_hypergo_on_settings_home_page_summary),
                    checked = config.settingsStorage.injectSettingsEntry,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(injectSettingsEntry = v) } }
                )
                if (config.settingsStorage.injectSettingsEntry) {
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = stringResource(R.string.entry_title),
                        value = config.settingsStorage.settingsEntryTitle,
                        placeholder = "HyperGO",
                        onValueConfirm = { v ->
                            onUpdate.settingsStorage { it.copy(settingsEntryTitle = v.trim().ifBlank { "HyperGO" }) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.entry_position),
                        options = listOf(stringResource(R.string.top_list_below_my_device), stringResource(R.string.middle_near_more_settings), stringResource(R.string.bottom_list)),
                        selectedIndex = config.settingsStorage.settingsEntryPosition,
                        onSelectedIndexChange = { idx -> onUpdate.settingsStorage { it.copy(settingsEntryPosition = idx) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.hidden_settings_and_extras))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_saved_wifi_passwords_in_plain),
                    summary = stringResource(R.string.show_saved_wifi_passwords_in_plain_summary),
                    checked = config.settingsStorage.showWifiPlaintextPassword,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(showWifiPlaintextPassword = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.usb_default_mode_without_dialog),
                    summary = stringResource(R.string.usb_default_mode_without_dialog_summary),
                    checked = config.settingsStorage.usbDefaultModeNoDialog,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(usbDefaultModeNoDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_google_services_and_cellular_debug),
                    summary = stringResource(R.string.restore_google_services_and_cellular_debug_summary),
                    checked = config.settingsStorage.restoreGoogleAndCellularDebugEntry,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(restoreGoogleAndCellularDebugEntry = v) } }
                )
            }
        }
    }
}
