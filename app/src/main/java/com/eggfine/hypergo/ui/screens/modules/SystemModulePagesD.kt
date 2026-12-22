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
import com.eggfine.hypergo.hook.core.HyperAiConfig
import com.eggfine.hypergo.hook.core.Island4AndFlashlightConfig
import com.eggfine.hypergo.hook.core.SubScreenConfig
import com.eggfine.hypergo.hook.core.UtilitiesAndImeConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import kotlin.math.roundToInt

@Composable
fun SubScreenPage(
    config: SubScreenConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SubScreenConfig) -> SubScreenConfig) -> Unit,
    onRestartSubScreen: () -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.xiaomi_17_pro_rear_display))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_rear_display_app_allowlist),
                    summary = stringResource(R.string.unlock_rear_display_app_allowlist_summary),
                    checked = config.unlockAllAppsAndPin,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAllAppsAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_live_rear_dashboard_and_lyrics),
                    summary = stringResource(R.string.unlock_live_rear_dashboard_and_lyrics_summary),
                    checked = config.enableLiveBoardAndLyric,
                    onCheckedChange = { v -> onUpdate { it.copy(enableLiveBoardAndLyric = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_rear_display_timeout_seconds),
                    value = config.customDisplayTimeoutSec.toFloat(),
                    valueRange = 0f..300f,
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
                        onUpdate { it.copy(customDisplayTimeoutSec = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val sec = raw.roundToInt()
                        val normalized = if (sec < 8) 0 else sec.coerceIn(15, 300)
                        onUpdate { it.copy(customDisplayTimeoutSec = normalized) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_vault_enhancements))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_app_vault_widget_limit),
                    summary = stringResource(R.string.remove_app_vault_widget_limit_summary),
                    checked = config.paUnlockUnlimitedWidgets,
                    onCheckedChange = { v -> onUpdate { it.copy(paUnlockUnlimitedWidgets = v) } }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.restart_rear_display_and_app_vault),
                    summary = stringResource(R.string.restart_rear_display_and_app_vault_summary),
                    trailingText = stringResource(R.string.restart_action),
                    onClick = onRestartSubScreen
                )
            }
        }
    }
}

@Composable
fun Island4AndFlashlightPage(
    config: Island4AndFlashlightConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((Island4AndFlashlightConfig) -> Island4AndFlashlightConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.hyperisland_4_0_android_17_live))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_third_party_progress_and_live),
                    summary = stringResource(R.string.show_third_party_progress_and_live_summary),
                    checked = config.bridgeProgressToIsland,
                    onCheckedChange = { v -> onUpdate { it.copy(bridgeProgressToIsland = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_focus_notifications_and_ai_summaries),
                    summary = stringResource(R.string.unlock_focus_notifications_and_ai_summaries_summary),
                    checked = config.unlockAiNotifSummaryAndFocus,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAiNotifSummaryAndFocus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.enhance_hyperisland_switching_and_gestures),
                    summary = stringResource(R.string.enhance_hyperisland_switching_and_gestures_summary),
                    checked = config.enhanceIslandGestures,
                    onCheckedChange = { v -> onUpdate { it.copy(enhanceIslandGestures = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.lock_screen_flashlight))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.turn_on_flashlight_as_soon),
                    summary = stringResource(R.string.turn_on_flashlight_as_soon_summary),
                    checked = config.lockscreenFlashlightAutoOn,
                    onCheckedChange = { v -> onUpdate { it.copy(lockscreenFlashlightAutoOn = v) } }
                )
            }
        }
    }
}

@Composable
fun HyperAiPage(
    config: HyperAiConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((HyperAiConfig) -> HyperAiConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.hyperai_super_xiaoai_and_voice_wake))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_xiaoai_screen_recognition_blocklist),
                    summary = stringResource(R.string.remove_xiaoai_screen_recognition_blocklist_summary),
                    checked = config.unlockRecognizeBlacklist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockRecognizeBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.open_ai_writing_and_device_memory),
                    summary = stringResource(R.string.open_ai_writing_and_device_memory_summary),
                    checked = config.unlockGlobalAiWritingAndMemory,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockGlobalAiWritingAndMemory = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_recording_wake_word_offline),
                    summary = stringResource(R.string.allow_recording_wake_word_offline_summary),
                    checked = config.voiceTriggerOfflineEnroll,
                    onCheckedChange = { v -> onUpdate { it.copy(voiceTriggerOfflineEnroll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_hyperai_and_beta_watermarks),
                    summary = stringResource(R.string.remove_hyperai_and_beta_watermarks_summary),
                    checked = config.removeAllAiWatermarks,
                    onCheckedChange = { v -> onUpdate { it.copy(removeAllAiWatermarks = v) } }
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
                    checked = config.openAiLinksInAnyBrowser,
                    onCheckedChange = { v -> onUpdate { it.copy(openAiLinksInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.open_taplus_links_in_any_browser),
                    summary = stringResource(R.string.open_taplus_links_in_any_browser_summary),
                    checked = config.portalOpenInAnyBrowser,
                    onCheckedChange = { v -> onUpdate { it.copy(portalOpenInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.redirect_aivs_cache_folder),
                    summary = stringResource(R.string.redirect_aivs_cache_folder_summary),
                    checked = config.redirectAivsFolder,
                    onCheckedChange = { v -> onUpdate { it.copy(redirectAivsFolder = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.super_xiaoai_custom_search_url),
                    value = config.xiaoaiCustomSearchEngineUrl,
                    placeholder = stringResource(R.string.super_xiaoai_custom_search_url_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(xiaoaiCustomSearchEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun CommAndModemPage(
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
            HyperGoSectionTitle(stringResource(R.string.messages_cleanup_and_verification_codes))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_promo_cards_and_bottom_menu),
                    summary = stringResource(R.string.block_promo_cards_and_bottom_menu_summary),
                    checked = config.mmsBlockAdsAndButtons,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsBlockAdsAndButtons = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.copy_verification_codes_automatically),
                    summary = stringResource(R.string.copy_verification_codes_automatically_summary),
                    checked = config.mmsAutoCopyOtp,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsAutoCopyOtp = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_overseas_message_and_suspected_fraud),
                    summary = stringResource(R.string.hide_overseas_message_and_suspected_fraud_summary),
                    checked = config.mmsDisableFraudTips,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsDisableFraudTips = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.contacts_and_dialer_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_carrier_store_ads_in_contacts),
                    summary = stringResource(R.string.block_carrier_store_ads_in_contacts_summary),
                    checked = config.contactsBlockAds,
                    onCheckedChange = { v -> onUpdate { it.copy(contactsBlockAds = v) } }
                )
            }
        }
    }
}

@Composable
fun UtilitiesAndImePage(
    config: UtilitiesAndImeConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((UtilitiesAndImeConfig) -> UtilitiesAndImeConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.barrage_notifications_and_mi_remote))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_splash_and_feed_ads),
                    summary = stringResource(R.string.block_splash_and_feed_ads_summary),
                    checked = config.remoteControllerBlockAds,
                    onCheckedChange = { v -> onUpdate { it.copy(remoteControllerBlockAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_barrage_notification_allowlist),
                    summary = stringResource(R.string.unlock_barrage_notification_allowlist_summary),
                    checked = config.barrageUnlockAllApps,
                    onCheckedChange = { v -> onUpdate { it.copy(barrageUnlockAllApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.make_barrage_notifications_non_clickable),
                    summary = stringResource(R.string.make_barrage_notifications_non_clickable_summary),
                    checked = config.barrageNonClickable,
                    onCheckedChange = { v -> onUpdate { it.copy(barrageNonClickable = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.maximum_barrage_text_length),
                    value = config.barrageMaxLength.toFloat(),
                    valueRange = 0f..120f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_chars),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val len = raw.roundToInt()
                        if (len < 16) stringResource(R.string.system_default) else stringResource(R.string.value_chars, len)
                    },
                    onLiveValueChange = { raw ->
                        val len = raw.roundToInt()
                        val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                        onUpdate { it.copy(barrageMaxLength = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val len = raw.roundToInt()
                        val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                        onUpdate { it.copy(barrageMaxLength = normalized) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.backup_cloud_sync_and_passkeys))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_app_limits_in_backup),
                    summary = stringResource(R.string.remove_app_limits_in_backup_summary),
                    checked = config.backupAndHuanjiUnlockAll,
                    onCheckedChange = { v -> onUpdate { it.copy(backupAndHuanjiUnlockAll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.complete_xiaomi_cloud_sync_list),
                    summary = stringResource(R.string.complete_xiaomi_cloud_sync_list_summary),
                    checked = config.cloudAndPasswordsUnlockSync,
                    onCheckedChange = { v -> onUpdate { it.copy(cloudAndPasswordsUnlockSync = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_mi_fido_passkeys_third_party),
                    summary = stringResource(R.string.unlock_mi_fido_passkeys_third_party_summary),
                    checked = config.miFidoUnlockPasskeys,
                    onCheckedChange = { v -> onUpdate { it.copy(miFidoUnlockPasskeys = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.third_party_keyboards_and_clipboard_phrases))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_full_screen_keyboard_layout_third),
                    summary = stringResource(R.string.unlock_full_screen_keyboard_layout_third_summary),
                    checked = config.imeUnlockFullScreenBar,
                    onCheckedChange = { v -> onUpdate { it.copy(imeUnlockFullScreenBar = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_phrase_and_clipboard_limits),
                    summary = stringResource(R.string.remove_phrase_and_clipboard_limits_summary),
                    checked = config.phraseUnlockClipboardLimits,
                    onCheckedChange = { v -> onUpdate { it.copy(phraseUnlockClipboardLimits = v) } }
                )
            }
        }
    }
}
