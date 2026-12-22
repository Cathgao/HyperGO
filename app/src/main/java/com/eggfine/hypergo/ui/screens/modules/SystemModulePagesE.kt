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
import com.eggfine.hypergo.hook.core.CommAndModemConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.ShareSearchNfcConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem

@Composable
fun NotifAndControlCenterPage(
    config: NotifAndControlCenterConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((NotifAndControlCenterConfig) -> NotifAndControlCenterConfig) -> Unit
) {
    val tileColumnOptions = listOf(stringResource(R.string.columns_default_4), stringResource(R.string.columns_3), stringResource(R.string.columns_4), stringResource(R.string.columns_5), stringResource(R.string.columns_6))
    val tileColumnSelectedIndex = when (config.ccCustomTileColumns) {
        3 -> 1
        4 -> 2
        5 -> 3
        6 -> 4
        else -> 0
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_notification_shade))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.expand_notifications_automatically),
                    summary = stringResource(R.string.expand_notifications_automatically_summary),
                    checked = config.autoExpandNotifications,
                    onCheckedChange = { v -> onUpdate { it.copy(autoExpandNotifications = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.dont_fold_unimportant_and_older_notifications),
                    summary = stringResource(R.string.dont_fold_unimportant_and_older_notifications_summary),
                    checked = config.disableHistoryNotifFold,
                    onCheckedChange = { v -> onUpdate { it.copy(disableHistoryNotifFold = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.pull_down_notifications_into_floating_window),
                    summary = stringResource(R.string.pull_down_notifications_into_floating_window_summary),
                    checked = config.allowNotifPullDownFreeform,
                    onCheckedChange = { v -> onUpdate { it.copy(allowNotifPullDownFreeform = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_notification_count_limits),
                    summary = stringResource(R.string.remove_notification_count_limits_summary),
                    checked = config.unlockNotifMaxCount,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNotifMaxCount = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.mute_notifications_while_using_phone),
                    summary = stringResource(R.string.mute_notifications_while_using_phone_summary),
                    checked = config.muteNotifWhenScreenOn,
                    onCheckedChange = { v -> onUpdate { it.copy(muteNotifWhenScreenOn = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_control_center))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_edit_button_in_control_center),
                    summary = stringResource(R.string.hide_edit_button_in_control_center_summary),
                    checked = config.ccHideEditButton,
                    onCheckedChange = { v -> onUpdate { it.copy(ccHideEditButton = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_carrier_name_in_control_center),
                    summary = stringResource(R.string.hide_carrier_name_in_control_center_summary),
                    checked = config.ccHideCarrierLabels,
                    onCheckedChange = { v -> onUpdate { it.copy(ccHideCarrierLabels = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.tiles_per_row),
                    options = tileColumnOptions,
                    selectedIndex = tileColumnSelectedIndex,
                    onSelectedIndexChange = { idx ->
                        val cols = when (idx) {
                            1 -> 3
                            2 -> 4
                            3 -> 5
                            4 -> 6
                            else -> 0
                        }
                        onUpdate { it.copy(ccCustomTileColumns = cols) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_brightness_and_volume_percentages),
                    summary = stringResource(R.string.show_brightness_and_volume_percentages_summary),
                    checked = config.ccShowBrightnessAndVolumePct,
                    onCheckedChange = { v -> onUpdate { it.copy(ccShowBrightnessAndVolumePct = v) } }
                )
            }
        }
    }
}

@Composable
fun BluetoothAndAudioPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.bluetooth_hyperisland_and_third_party_earbuds))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_bluetooth_pairing_pop_up_allowlist),
                    summary = stringResource(R.string.unlock_bluetooth_pairing_pop_up_allowlist_summary),
                    checked = config.btUnlockIslandPopupWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(btUnlockIslandPopupWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.better_airpods_battery_and_announcements),
                    summary = stringResource(R.string.better_airpods_battery_and_announcements_summary),
                    checked = config.btEnhanceAirPodsAndHeadset,
                    onCheckedChange = { v -> onUpdate { it.copy(btEnhanceAirPodsAndHeadset = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_auracast_broadcast_audio),
                    summary = stringResource(R.string.unlock_auracast_broadcast_audio_summary),
                    checked = config.btUnlockAuracast,
                    onCheckedChange = { v -> onUpdate { it.copy(btUnlockAuracast = v) } }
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
                    checked = config.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdate { it.copy(voipUnlockBtAndDistAudio = v) } }
                )
            }
        }
    }
}

@Composable
fun CarWithConnectPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.carwith_4_0))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_in_car_app_allowlist),
                    summary = stringResource(R.string.unlock_in_car_app_allowlist_summary),
                    checked = config.carWithUnlockAllApps,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithUnlockAllApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_car_model_blocklist_and_cloud),
                    summary = stringResource(R.string.bypass_car_model_blocklist_and_cloud_summary),
                    checked = config.carWithBypassModelAndCloud,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithBypassModelAndCloud = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_high_resolution_and_frame_rate),
                    summary = stringResource(R.string.unlock_high_resolution_and_frame_rate_summary),
                    checked = config.carWithUnlockResAndFps,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithUnlockResAndFps = v) } }
                )
            }
        }
    }
}

@Composable
fun HyperConnectPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.apple_ecosystem_and_screen_handoff))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_apple_watch_notification_allowlist),
                    summary = stringResource(R.string.unlock_apple_watch_notification_allowlist_summary),
                    checked = config.hcUnlockAppleWatchNotifFilter,
                    onCheckedChange = { v -> onUpdate { it.copy(hcUnlockAppleWatchNotifFilter = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.better_apple_call_relay_and_ai),
                    summary = stringResource(R.string.better_apple_call_relay_and_ai_summary),
                    checked = config.hcEnhanceAppleRelayAndAiSummary,
                    onCheckedChange = { v -> onUpdate { it.copy(hcEnhanceAppleRelayAndAiSummary = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_screen_handoff_and_pc_clipboard),
                    summary = stringResource(R.string.unlock_screen_handoff_and_pc_clipboard_summary),
                    checked = config.hcUnlockMirrorCastAndClipboard,
                    onCheckedChange = { v -> onUpdate { it.copy(hcUnlockMirrorCastAndClipboard = v) } }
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
                    checked = config.hcBlockLeboJunkFiles,
                    onCheckedChange = { v -> onUpdate { it.copy(hcBlockLeboJunkFiles = v) } }
                )
            }
        }
    }
}

@Composable
fun ModemAndNetworkPage(
    config: CommAndModemConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((CommAndModemConfig) -> CommAndModemConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.v5g_bands_and_dual_sim))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_hidden_network_types_and_nr),
                    summary = stringResource(R.string.unlock_hidden_network_types_and_nr_summary),
                    checked = config.phoneUnlockNetworkMenus,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneUnlockNetworkMenus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_smart_dual_sim_and_wifi),
                    summary = stringResource(R.string.unlock_smart_dual_sim_and_wifi_summary),
                    checked = config.phoneUnlockSmartDualSimAndWlan,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneUnlockSmartDualSimAndWlan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.switch_data_automatically_during_volte_calls),
                    summary = stringResource(R.string.switch_data_automatically_during_volte_calls_summary),
                    checked = config.phoneDualSimVolteDataSwitch,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneDualSimVolteDataSwitch = v) } }
                )
            }
        }
    }
}

@Composable
fun ShareAndSearchPage(
    config: ShareSearchNfcConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ShareSearchNfcConfig) -> ShareSearchNfcConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_share_sheet))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_pinned_ask_xiaoai_rear_display),
                    summary = stringResource(R.string.block_pinned_ask_xiaoai_rear_display_summary),
                    checked = config.shareBlockPinnedXiaoaiAndPin,
                    onCheckedChange = { v -> onUpdate { it.copy(shareBlockPinnedXiaoaiAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_clean_aosp_share_sheet),
                    summary = stringResource(R.string.use_clean_aosp_share_sheet_summary),
                    checked = config.shareUseAospStyle,
                    onCheckedChange = { v -> onUpdate { it.copy(shareUseAospStyle = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.packages_pinned_in_share_sheet),
                    value = config.sharePinnedPackages,
                    placeholder = stringResource(R.string.packages_pinned_in_share_sheet_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(sharePinnedPackages = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.packages_hidden_from_share_sheet),
                    value = config.shareHiddenPackages,
                    placeholder = stringResource(R.string.packages_hidden_from_share_sheet_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(shareHiddenPackages = v.trim()) } }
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
                    checked = config.searchAddBingAndGoogle,
                    onCheckedChange = { v -> onUpdate { it.copy(searchAddBingAndGoogle = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.custom_search_engine_name),
                    value = config.searchCustomEngineName,
                    placeholder = stringResource(R.string.custom_search_engine_name_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(searchCustomEngineName = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.custom_search_engine_url_template),
                    value = config.searchCustomEngineUrl,
                    placeholder = stringResource(R.string.custom_search_engine_url_template_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(searchCustomEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun NfcAndRoamingPage(
    config: ShareSearchNfcConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ShareSearchNfcConfig) -> ShareSearchNfcConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.nfc_and_xiaomi_smart_card))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_nfc_with_screen_off),
                    summary = stringResource(R.string.use_nfc_with_screen_off_summary),
                    checked = config.nfcScreenOffDetect,
                    onCheckedChange = { v -> onUpdate { it.copy(nfcScreenOffDetect = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.mute_nfc_tap_sound),
                    summary = stringResource(R.string.mute_nfc_tap_sound_summary),
                    checked = config.nfcDisableTapSound,
                    onCheckedChange = { v -> onUpdate { it.copy(nfcDisableTapSound = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.turn_nfc_on_and_off),
                    summary = stringResource(R.string.turn_nfc_on_and_off_summary),
                    checked = config.tsmAutoToggleNfc,
                    onCheckedChange = { v -> onUpdate { it.copy(tsmAutoToggleNfc = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.overseas_and_roaming_protection))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_sim_2_roaming_from_triggering),
                    summary = stringResource(R.string.stop_sim_2_roaming_from_triggering_summary),
                    checked = config.blockSim2RoamActivate,
                    onCheckedChange = { v -> onUpdate { it.copy(blockSim2RoamActivate = v) } }
                )
            }
        }
    }
}
