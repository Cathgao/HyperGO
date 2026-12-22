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
import com.eggfine.hypergo.hook.core.MarketConfig
import com.eggfine.hypergo.hook.core.PackageInstallerConfig
import com.eggfine.hypergo.hook.core.SecurityAndAntiFraudConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.UpdaterConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem

@Composable
fun PackageInstallerPage(
    config: PackageInstallerConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((PackageInstallerConfig) -> PackageInstallerConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.interface_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_ads_and_recommendations_on_install),
                    summary = stringResource(R.string.block_ads_and_recommendations_on_install_summary),
                    checked = config.disableAdsAndRecommend,
                    onCheckedChange = { v -> onUpdate { it.copy(disableAdsAndRecommend = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_full_app_info_on_install),
                    summary = stringResource(R.string.show_full_app_info_on_install_summary),
                    checked = config.showExtendedApkInfo,
                    onCheckedChange = { v -> onUpdate { it.copy(showExtendedApkInfo = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.remove_restrictions))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.turn_off_pure_mode_and_risk),
                    summary = stringResource(R.string.turn_off_pure_mode_and_risk_summary),
                    checked = config.disableRiskAndSafeMode,
                    onCheckedChange = { v -> onUpdate { it.copy(disableRiskAndSafeMode = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_frequent_install_limit),
                    summary = stringResource(R.string.remove_frequent_install_limit_summary),
                    checked = config.disableInstallCountLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(disableInstallCountLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_cloud_security_scan),
                    summary = stringResource(R.string.skip_cloud_security_scan_summary),
                    checked = config.disableCloudVirusScan,
                    onCheckedChange = { v -> onUpdate { it.copy(disableCloudVirusScan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fast_install_by_faking_offline),
                    summary = stringResource(R.string.fast_install_by_faking_offline_summary),
                    checked = config.pretendOfflineInstall,
                    onCheckedChange = { v -> onUpdate { it.copy(pretendOfflineInstall = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.treat_every_install_as_system_app),
                    checked = config.treatAllAsSystemApp,
                    onCheckedChange = { v -> onUpdate { it.copy(treatAllAsSystemApp = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.source_spoofing))
            HyperGoCard {
                HyperGoTextInputItem(
                    title = stringResource(R.string.custom_installer_package_name),
                    value = config.spoofInstallerSource,
                    placeholder = stringResource(R.string.custom_installer_package_name_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(spoofInstallerSource = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun MarketPage(
    config: MarketConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((MarketConfig) -> MarketConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.ad_and_pop_up_cleanup))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_splash_ads),
                    checked = config.skipSplashAd,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAd = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.clean_up_search_and_recommendation_ads),
                    summary = stringResource(R.string.clean_up_search_and_recommendation_ads_summary),
                    checked = config.blockPageAndSearchAds,
                    onCheckedChange = { v -> onUpdate { it.copy(blockPageAndSearchAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_update_pop_ups_and_auto),
                    checked = config.blockUpdateDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(blockUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_app_security_check),
                    summary = stringResource(R.string.hide_app_security_check_summary),
                    checked = config.hideAppSecurityCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(hideAppSecurityCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_background_install_uninstall_monitoring),
                    summary = stringResource(R.string.stop_background_install_uninstall_monitoring_summary),
                    checked = config.blockBgAppMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockBgAppMonitor = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.appearance_and_device_spoofing))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_promotional_icon_changes),
                    checked = config.disableCustomizeIcon,
                    onCheckedChange = { v -> onUpdate { it.copy(disableCustomizeIcon = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.force_bottom_bar_blur),
                    checked = config.forceBottomBarBlur,
                    onCheckedChange = { v -> onUpdate { it.copy(forceBottomBarBlur = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.app_store_device_spoofing),
                    value = config.spoofMarketDevice,
                    placeholder = stringResource(R.string.app_store_device_spoofing_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(spoofMarketDevice = v.trim()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.hide_bottom_tabs))
            HyperGoCard {
                SystemModuleCatalog.marketBottomTabs.forEachIndexed { idx, tab ->
                    if (idx > 0) HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_tab, stringResource(tab.labelRes)),
                        checked = config.hiddenTabs.contains(tab.tag),
                        onCheckedChange = { hide ->
                            onUpdate { c ->
                                val next = c.hiddenTabs.toMutableSet()
                                if (hide) next.add(tab.tag) else next.remove(tab.tag)
                                c.copy(hiddenTabs = next)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun UpdaterPage(
    config: UpdaterConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((UpdaterConfig) -> UpdaterConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.update_control))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_ota_validation_local_packages),
                    summary = stringResource(R.string.disable_ota_validation_local_packages_summary),
                    checked = config.disableOtaValidate,
                    onCheckedChange = { v -> onUpdate { it.copy(disableOtaValidate = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_new_version_pop_ups),
                    checked = config.blockAutoUpdateDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(blockAutoUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_silent_sota_component_updates),
                    summary = stringResource(R.string.block_silent_sota_component_updates_summary),
                    checked = config.blockSotaUpdates,
                    onCheckedChange = { v -> onUpdate { it.copy(blockSotaUpdates = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.filter_sota_by_package_name),
                    value = config.sotaFilterPackages,
                    placeholder = stringResource(R.string.filter_sota_by_package_name_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(sotaFilterPackages = v.trim()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.version_check_spoofing))
            HyperGoCard {
                HyperGoTextInputItem(
                    title = stringResource(R.string.spoof_device_codename_mod_device),
                    value = config.spoofModDevice,
                    placeholder = stringResource(R.string.spoof_device_codename_mod_device_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(spoofModDevice = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.spoof_android_version),
                    value = config.spoofAndroidVersion,
                    placeholder = stringResource(R.string.spoof_android_version_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(spoofAndroidVersion = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.spoof_hyperos_xms_version),
                    value = config.spoofOsVersion,
                    placeholder = stringResource(R.string.spoof_hyperos_xms_version_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(spoofOsVersion = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun AntiFraudAndTelemetryPage(
    config: SecurityAndAntiFraudConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SecurityAndAntiFraudConfig) -> SecurityAndAntiFraudConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.built_in_anti_fraud_xsof))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_writes_anti_fraud_database),
                    summary = stringResource(R.string.block_writes_anti_fraud_database_summary),
                    checked = config.blockXsofFraudDb,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXsofFraudDb = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_screenshot_call_and_screen_recording),
                    summary = stringResource(R.string.disable_screenshot_call_and_screen_recording_summary),
                    checked = config.blockXsofSensorMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXsofSensorMonitor = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.reject_external_xsof_risk_queries),
                    summary = stringResource(R.string.reject_external_xsof_risk_queries_summary),
                    checked = config.denyXsofExternalQuery,
                    onCheckedChange = { v -> onUpdate { it.copy(denyXsofExternalQuery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_payment_page_monitoring_and_anti),
                    summary = stringResource(R.string.disable_payment_page_monitoring_and_anti_summary),
                    checked = config.blockPayAndAntiFraudMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockPayAndAntiFraudMonitor = v) } }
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
                    checked = config.blockGuardApkUpload,
                    onCheckedChange = { v -> onUpdate { it.copy(blockGuardApkUpload = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_remote_push_commands_and_environment),
                    summary = stringResource(R.string.block_remote_push_commands_and_environment_summary),
                    checked = config.blockGuardPushAndRootReport,
                    onCheckedChange = { v -> onUpdate { it.copy(blockGuardPushAndRootReport = v) } }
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
                    checked = config.blockJoyoseCloudControl,
                    onCheckedChange = { v -> onUpdate { it.copy(blockJoyoseCloudControl = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_mitrustservice_status_reports),
                    summary = stringResource(R.string.block_mitrustservice_status_reports_summary),
                    checked = config.blockMiTrustDeviceStatus,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMiTrustDeviceStatus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_xiaomi_analytics_and_onetrack_telemetry),
                    summary = stringResource(R.string.block_xiaomi_analytics_and_onetrack_telemetry_summary),
                    checked = config.blockMiuiAnalytics,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMiuiAnalytics = v) } }
                )
            }
        }
    }
}

@Composable
fun SecurityCenterUiPage(
    config: SecurityAndAntiFraudConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SecurityAndAntiFraudConfig) -> SecurityAndAntiFraudConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.permission_and_install_blocking))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_5_s_10_s_high),
                    summary = stringResource(R.string.skip_5_s_10_s_high_summary),
                    checked = config.skipHighRiskCountdown,
                    onCheckedChange = { v -> onUpdate { it.copy(skipHighRiskCountdown = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_usb_install_blocking_and_accessibility),
                    summary = stringResource(R.string.skip_usb_install_blocking_and_accessibility_summary),
                    checked = config.bypassUsbInstallAndA11yGuard,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassUsbInstallAndA11yGuard = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_app_launch_confirmation_dialogs),
                    summary = stringResource(R.string.block_app_launch_confirmation_dialogs_summary),
                    checked = config.removeChainLaunchDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(removeChainLaunchDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_malicious_app_found_notifications),
                    summary = stringResource(R.string.block_malicious_app_found_notifications_summary),
                    checked = config.blockMalwareAppNotification,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMalwareAppNotification = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_report_button_from_app_info),
                    summary = stringResource(R.string.remove_report_button_from_app_info_summary),
                    checked = config.removeAppInfoReportButton,
                    onCheckedChange = { v -> onUpdate { it.copy(removeAppInfoReportButton = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.home_page_cleanup_score_lock))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.lock_security_score_at_100),
                    summary = stringResource(R.string.lock_security_score_at_100_summary),
                    checked = config.lockSecurityScore100,
                    onCheckedChange = { v -> onUpdate { it.copy(lockSecurityScore100 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.clean_up_home_page_cards),
                    summary = stringResource(R.string.clean_up_home_page_cards_summary),
                    checked = config.cleanSecurityHomeCards,
                    onCheckedChange = { v -> onUpdate { it.copy(cleanSecurityHomeCards = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_security_splash_screen),
                    summary = stringResource(R.string.skip_security_splash_screen_summary),
                    checked = config.skipSecuritySplash,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSecuritySplash = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.clean_up_sidebar_game_and_video),
                    summary = stringResource(R.string.clean_up_sidebar_game_and_video_summary),
                    checked = config.cleanSidebarGameVideoToolbox,
                    onCheckedChange = { v -> onUpdate { it.copy(cleanSidebarGameVideoToolbox = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_management_app_lock_and_power))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.advanced_app_info_and_tap_launch),
                    summary = stringResource(R.string.advanced_app_info_and_tap_launch_summary),
                    checked = config.enhanceAppInfoGeekDetails,
                    onCheckedChange = { v -> onUpdate { it.copy(enhanceAppInfoGeekDetails = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.network_and_power_control_system_apps),
                    summary = stringResource(R.string.network_and_power_control_system_apps_summary),
                    checked = config.unlockSystemAppNetworkAndBattery,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockSystemAppNetworkAndBattery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_bubble_notification_allowlist),
                    summary = stringResource(R.string.unlock_bubble_notification_allowlist_summary),
                    checked = config.unlockBubbleWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockBubbleWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.shuffle_app_lock_keypad),
                    summary = stringResource(R.string.shuffle_app_lock_keypad_summary),
                    checked = config.appLockShufflePin,
                    onCheckedChange = { v -> onUpdate { it.copy(appLockShufflePin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_20_percent_low_battery_dialog),
                    summary = stringResource(R.string.hide_20_percent_low_battery_dialog_summary),
                    checked = config.hideLowBattery20Dialog,
                    onCheckedChange = { v -> onUpdate { it.copy(hideLowBattery20Dialog = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.battery_usage_ranking))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_screen_usage_and_screen),
                    summary = stringResource(R.string.show_screen_usage_and_screen_summary),
                    checked = config.showBatteryScreenUsage,
                    onCheckedChange = { v -> onUpdate { it.copy(showBatteryScreenUsage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_hidden_apps_and_system_usage),
                    summary = stringResource(R.string.show_hidden_apps_and_system_usage_summary),
                    checked = config.showBatteryHiddenAndSystem,
                    onCheckedChange = { v -> onUpdate { it.copy(showBatteryHiddenAndSystem = v) } }
                )
            }
        }
    }
}
