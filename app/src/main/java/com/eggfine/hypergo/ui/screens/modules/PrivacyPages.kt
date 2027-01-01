package com.eggfine.hypergo.ui.screens.modules

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoAppPickerItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle

@Composable
fun AntiFraudPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.built_in_anti_fraud_xsof))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_writes_anti_fraud_database),
                    summary = stringResource(R.string.block_writes_anti_fraud_database_summary),
                    checked = config.security.blockXsofFraudDb,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockXsofFraudDb = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_screenshot_call_and_screen_recording),
                    summary = stringResource(R.string.disable_screenshot_call_and_screen_recording_summary),
                    checked = config.security.blockXsofSensorMonitor,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockXsofSensorMonitor = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.reject_external_xsof_risk_queries),
                    summary = stringResource(R.string.reject_external_xsof_risk_queries_summary),
                    checked = config.security.denyXsofExternalQuery,
                    onCheckedChange = { v -> onUpdate.security { it.copy(denyXsofExternalQuery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_payment_page_monitoring_and_anti),
                    summary = stringResource(R.string.disable_payment_page_monitoring_and_anti_summary),
                    checked = config.security.blockPayAndAntiFraudMonitor,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockPayAndAntiFraudMonitor = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.security_guard_guardprovider))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_silent_uploads_apks_and_app),
                    summary = stringResource(R.string.block_silent_uploads_apks_and_app_summary),
                    checked = config.security.blockGuardApkUpload,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockGuardApkUpload = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_remote_push_commands_and_environment),
                    summary = stringResource(R.string.block_remote_push_commands_and_environment_summary),
                    checked = config.security.blockGuardPushAndRootReport,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockGuardPushAndRootReport = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.cloud_control_and_telemetry_services))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_joyose_cloud_control_and_scheduled),
                    summary = stringResource(R.string.disable_joyose_cloud_control_and_scheduled_summary),
                    checked = config.security.blockJoyoseCloudControl,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockJoyoseCloudControl = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_mitrustservice_status_reports),
                    summary = stringResource(R.string.block_mitrustservice_status_reports_summary),
                    checked = config.security.blockMiTrustDeviceStatus,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockMiTrustDeviceStatus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_xiaomi_analytics_and_onetrack_telemetry),
                    summary = stringResource(R.string.block_xiaomi_analytics_and_onetrack_telemetry_summary),
                    checked = config.security.blockMiuiAnalytics,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockMiuiAnalytics = v) } }
                )
            }
        }
    }
}

@Composable
fun PermissionsAndSecurityAppPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val showFeedback = LocalHyperGoFeedback.current
    val launchSettingsAction: (String) -> Unit = { action ->
        runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            val msg = HyperGoApp.str(R.string.couldnt_open_this_settings_page)
            if (uiStyle == UiStyle.MIUIX) {
                showFeedback(msg)
            } else {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.permission_and_install_blocking))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_5_s_10_s_high),
                    summary = stringResource(R.string.skip_5_s_10_s_high_summary),
                    checked = config.security.skipHighRiskCountdown,
                    onCheckedChange = { v -> onUpdate.security { it.copy(skipHighRiskCountdown = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_accessibility_services_on),
                    summary = stringResource(R.string.keep_accessibility_services_on_summary),
                    checked = config.security.keepAccessibilityServices,
                    onCheckedChange = { v -> onUpdate.security { it.copy(keepAccessibilityServices = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_app_launch_confirmation_dialogs),
                    summary = stringResource(R.string.block_app_launch_confirmation_dialogs_summary),
                    checked = config.security.removeChainLaunchDialog,
                    onCheckedChange = { v -> onUpdate.security { it.copy(removeChainLaunchDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_restricted_settings),
                    summary = stringResource(R.string.unlock_restricted_settings_summary),
                    checked = config.settingsStorage.quickGrantHighRiskPerms,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(quickGrantHighRiskPerms = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.jump_straight_high_risk_permission_pages),
                    summary = stringResource(R.string.jump_straight_high_risk_permission_pages_summary),
                    checked = config.settingsStorage.directJumpHighRiskPerms,
                    onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(directJumpHighRiskPerms = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.special_permission_shortcuts))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.open_display_over_other_apps),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_install_unknown_apps),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_accessibility_service_list),
                    onClick = { launchSettingsAction(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_all_files_access),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION) }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_security))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_malicious_app_found_notifications),
                    summary = stringResource(R.string.block_malicious_app_found_notifications_summary),
                    checked = config.security.blockMalwareAppNotification,
                    onCheckedChange = { v -> onUpdate.security { it.copy(blockMalwareAppNotification = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_report_button_from_app_info),
                    summary = stringResource(R.string.remove_report_button_from_app_info_summary),
                    checked = config.security.removeAppInfoReportButton,
                    onCheckedChange = { v -> onUpdate.security { it.copy(removeAppInfoReportButton = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.lock_security_score_at_100),
                    summary = stringResource(R.string.lock_security_score_at_100_summary),
                    checked = config.security.lockSecurityScore100,
                    onCheckedChange = { v -> onUpdate.security { it.copy(lockSecurityScore100 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.advanced_app_info_and_tap_launch),
                    summary = stringResource(R.string.advanced_app_info_and_tap_launch_summary),
                    checked = config.security.enhanceAppInfoGeekDetails,
                    onCheckedChange = { v -> onUpdate.security { it.copy(enhanceAppInfoGeekDetails = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.lift_video_toolbox_temperature_limit),
                    summary = stringResource(R.string.lift_video_toolbox_temperature_limit_summary),
                    checked = config.security.liftVideoToolboxHeatLimit,
                    onCheckedChange = { v -> onUpdate.security { it.copy(liftVideoToolboxHeatLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.network_and_power_control_system_apps),
                    summary = stringResource(R.string.network_and_power_control_system_apps_summary),
                    checked = config.security.unlockSystemAppNetworkAndBattery,
                    onCheckedChange = { v -> onUpdate.security { it.copy(unlockSystemAppNetworkAndBattery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_network_assistant_offline),
                    summary = stringResource(R.string.bypass_network_assistant_offline_summary),
                    checked = config.security.networkAssistantBypassOffline,
                    onCheckedChange = { v -> onUpdate.security { it.copy(networkAssistantBypassOffline = v) } }
                )
            }
        }
    }
}

@Composable
fun LockAndClipboardPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_lock_verification))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_72_hour_lock_screen_password),
                    summary = stringResource(R.string.disable_72_hour_lock_screen_password_summary),
                    checked = config.framework.disableStrongAuthTimeout,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableStrongAuthTimeout = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.shuffle_lock_screen_keypad),
                    summary = stringResource(R.string.shuffle_lock_screen_keypad_summary),
                    checked = config.security.lockScreenShufflePin,
                    onCheckedChange = { v -> onUpdate.security { it.copy(lockScreenShufflePin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.slide_lock_screen_keypad),
                    summary = stringResource(R.string.slide_lock_screen_keypad_summary),
                    checked = config.security.lockScreenSlidePin,
                    onCheckedChange = { v -> onUpdate.security { it.copy(lockScreenSlidePin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.shuffle_app_lock_keypad),
                    summary = stringResource(R.string.shuffle_app_lock_keypad_summary),
                    checked = config.security.appLockShufflePin,
                    onCheckedChange = { v -> onUpdate.security { it.copy(appLockShufflePin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_mi_fido_passkeys_third_party),
                    summary = stringResource(R.string.unlock_mi_fido_passkeys_third_party_summary),
                    checked = config.utilitiesIme.miFidoUnlockPasskeys,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(miFidoUnlockPasskeys = v) } }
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
                    checked = config.island4.lockscreenFlashlightAutoOn,
                    onCheckedChange = { v -> onUpdate.island4 { it.copy(lockscreenFlashlightAutoOn = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_screenshots_clipboard))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.screenshot_hide_status_bar),
                    summary = stringResource(R.string.screenshot_hide_status_bar_summary),
                    checked = config.utilitiesIme.hideStatusBarInScreenshots,
                    onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(hideStatusBarInScreenshots = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_screenshots_and_recording_on_protected),
                    summary = stringResource(R.string.allow_screenshots_and_recording_on_protected_summary),
                    checked = config.framework.disableFlagSecure,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableFlagSecure = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_clipboard_paste_notices),
                    summary = stringResource(R.string.hide_clipboard_paste_notices_summary),
                    checked = config.framework.disableClipboardToast,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableClipboardToast = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.packages_allowed_read_clipboard_in_background),
                    summary = stringResource(R.string.packages_allowed_read_clipboard_in_background_hint),
                    value = config.framework.bgClipboardReadWhitelist,
                    multiple = true,
                    onValueConfirm = { v -> onUpdate.framework { it.copy(bgClipboardReadWhitelist = v) } }
                )
            }
        }
    }
}
