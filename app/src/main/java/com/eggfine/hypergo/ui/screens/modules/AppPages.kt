package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HighlightGroup
import com.eggfine.hypergo.ui.designsystem.HyperGoAppPickerItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoFold
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow

@Composable
fun InstallRestrictionsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_corepatch))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_apk_digest_verification),
                    summary = stringResource(R.string.disable_apk_digest_verification_summary),
                    checked = config.framework.corePatchDisableDigestVerify,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(corePatchDisableDigestVerify = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_downgrade_installs),
                    summary = stringResource(R.string.allow_downgrade_installs_summary),
                    checked = config.framework.corePatchAllowDowngrade,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(corePatchAllowDowngrade = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_installs_with_different_signature),
                    summary = stringResource(R.string.allow_installs_with_different_signature_summary),
                    checked = config.framework.corePatchAllowMismatchedSign,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(corePatchAllowMismatchedSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_permission_and_shared_signature_checks),
                    summary = stringResource(R.string.bypass_permission_and_shared_signature_checks_summary),
                    checked = config.framework.corePatchBypassPermissionSign,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(corePatchBypassPermissionSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_low_target_sdk_limit),
                    summary = stringResource(R.string.remove_low_target_sdk_limit_summary),
                    checked = config.framework.corePatchBypassMinSdk,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(corePatchBypassMinSdk = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_install_from_computer))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_adb_and_shell_install_checks),
                    summary = stringResource(R.string.bypass_adb_and_shell_install_checks_summary),
                    checked = config.framework.bypassShellInstallCheck,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(bypassShellInstallCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_usb_install_blocking_and_accessibility),
                    summary = stringResource(R.string.skip_usb_install_blocking_and_accessibility_summary),
                    checked = config.security.bypassUsbInstallAndA11yGuard,
                    onCheckedChange = { v -> onUpdate.security { it.copy(bypassUsbInstallAndA11yGuard = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_installs_and_default_links))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_native_android_installer),
                    summary = stringResource(R.string.use_native_android_installer_summary),
                    checked = config.framework.useNativePackageInstaller,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(useNativePackageInstaller = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_uninstalling_or_clearing_protected_system),
                    summary = stringResource(R.string.allow_uninstalling_or_clearing_protected_system_summary),
                    checked = config.framework.allowUninstallProtectedApps,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(allowUninstallProtectedApps = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun PackageInstallerPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_full_app_info_on_install),
                    summary = stringResource(R.string.show_full_app_info_on_install_summary),
                    checked = config.packageInstaller.showExtendedApkInfo,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(showExtendedApkInfo = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.turn_off_pure_mode_and_risk),
                    summary = stringResource(R.string.turn_off_pure_mode_and_risk_summary),
                    checked = config.packageInstaller.disableRiskAndSafeMode,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(disableRiskAndSafeMode = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_frequent_install_limit),
                    summary = stringResource(R.string.remove_frequent_install_limit_summary),
                    checked = config.packageInstaller.disableInstallCountLimit,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(disableInstallCountLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.skip_cloud_security_scan),
                    summary = stringResource(R.string.skip_cloud_security_scan_summary),
                    checked = config.packageInstaller.disableCloudVirusScan,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(disableCloudVirusScan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fast_install_by_faking_offline),
                    summary = stringResource(R.string.fast_install_by_faking_offline_summary),
                    checked = config.packageInstaller.pretendOfflineInstall,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(pretendOfflineInstall = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.treat_every_install_as_system_app),
                    summary = stringResource(R.string.treat_every_install_as_system_app_summary),
                    checked = config.packageInstaller.treatAllAsSystemApp,
                    onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(treatAllAsSystemApp = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.custom_installer_package_name),
                    summary = stringResource(R.string.custom_installer_package_name_hint),
                    value = config.packageInstaller.spoofInstallerSource,
                    multiple = false,
                    onValueConfirm = { v -> onUpdate.packageInstaller { it.copy(spoofInstallerSource = v) } }
                )
            }
        }
    }
}

/** Ad switches of all apps in one place; each section is named after the app it changes. */
@Composable
fun AdsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HighlightGroup(R.string.page_app_store) {
                HyperGoSectionTitle(stringResource(R.string.page_app_store))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.skip_splash_ads),
                        checked = config.market.skipSplashAd,
                        onCheckedChange = { v -> onUpdate.market { it.copy(skipSplashAd = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.clean_up_search_and_recommendation_ads),
                        summary = stringResource(R.string.clean_up_search_and_recommendation_ads_summary),
                        checked = config.market.blockPageAndSearchAds,
                        onCheckedChange = { v -> onUpdate.market { it.copy(blockPageAndSearchAds = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.package_installer) {
                HyperGoSectionTitle(stringResource(R.string.package_installer))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.block_ads_and_recommendations_on_install),
                        summary = stringResource(R.string.block_ads_and_recommendations_on_install_summary),
                        checked = config.packageInstaller.disableAdsAndRecommend,
                        onCheckedChange = { v -> onUpdate.packageInstaller { it.copy(disableAdsAndRecommend = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.xiaomi_browser) {
                HyperGoSectionTitle(stringResource(R.string.xiaomi_browser))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.skip_splash_screen_and_block_ads),
                        summary = stringResource(R.string.skip_splash_screen_and_block_ads_summary),
                        checked = config.browser.skipSplashAndAds,
                        onCheckedChange = { v -> onUpdate.browser { it.copy(skipSplashAndAds = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.themes) {
                HyperGoSectionTitle(stringResource(R.string.themes))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.skip_splash_screen_and_remove_themes),
                        summary = stringResource(R.string.skip_splash_screen_and_remove_themes_summary),
                        checked = config.themeManager.skipSplashAndAds,
                        onCheckedChange = { v -> onUpdate.themeManager { it.copy(skipSplashAndAds = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.app_security) {
                HyperGoSectionTitle(stringResource(R.string.app_security))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.clean_up_home_page_cards),
                        summary = stringResource(R.string.clean_up_home_page_cards_summary),
                        checked = config.security.cleanSecurityHomeCards,
                        onCheckedChange = { v -> onUpdate.security { it.copy(cleanSecurityHomeCards = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.skip_security_splash_screen),
                        summary = stringResource(R.string.skip_security_splash_screen_summary),
                        checked = config.security.skipSecuritySplash,
                        onCheckedChange = { v -> onUpdate.security { it.copy(skipSecuritySplash = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.clean_up_sidebar_game_and_video),
                        summary = stringResource(R.string.clean_up_sidebar_game_and_video_summary),
                        checked = config.security.cleanSidebarGameVideoToolbox,
                        onCheckedChange = { v -> onUpdate.security { it.copy(cleanSidebarGameVideoToolbox = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.block_network_assistant_ads),
                        summary = stringResource(R.string.block_network_assistant_ads_summary),
                        checked = config.security.networkAssistantBlockAds,
                        onCheckedChange = { v -> onUpdate.security { it.copy(networkAssistantBlockAds = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.messages_and_contacts) {
                HyperGoSectionTitle(stringResource(R.string.messages_and_contacts))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.block_promo_cards_and_bottom_menu),
                        summary = stringResource(R.string.block_promo_cards_and_bottom_menu_summary),
                        checked = config.commModem.mmsBlockAdsAndButtons,
                        onCheckedChange = { v -> onUpdate.commModem { it.copy(mmsBlockAdsAndButtons = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.block_carrier_store_ads_in_contacts),
                        summary = stringResource(R.string.block_carrier_store_ads_in_contacts_summary),
                        checked = config.commModem.contactsBlockAds,
                        onCheckedChange = { v -> onUpdate.commModem { it.copy(contactsBlockAds = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HighlightGroup(R.string.mi_remote) {
                HyperGoSectionTitle(stringResource(R.string.mi_remote))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.block_splash_and_feed_ads),
                        summary = stringResource(R.string.block_splash_and_feed_ads_summary),
                        checked = config.utilitiesIme.remoteControllerBlockAds,
                        onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(remoteControllerBlockAds = v) } }
                    )
                }
            }
        }
    }
}

@Composable
fun AppStorePage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_store_popups))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_update_pop_ups_and_auto),
                    checked = config.market.blockUpdateDialog,
                    onCheckedChange = { v -> onUpdate.market { it.copy(blockUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_app_security_check),
                    summary = stringResource(R.string.hide_app_security_check_summary),
                    checked = config.market.hideAppSecurityCheck,
                    onCheckedChange = { v -> onUpdate.market { it.copy(hideAppSecurityCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_background_install_uninstall_monitoring),
                    summary = stringResource(R.string.stop_background_install_uninstall_monitoring_summary),
                    checked = config.market.blockBgAppMonitor,
                    onCheckedChange = { v -> onUpdate.market { it.copy(blockBgAppMonitor = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_forced_jumps_xiaomi_app_store),
                    summary = stringResource(R.string.stop_forced_jumps_xiaomi_app_store_summary),
                    checked = config.framework.stopForceMiStoreAndDownload,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(stopForceMiStoreAndDownload = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.appearance_and_device_spoofing))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_promotional_icon_changes),
                    checked = config.market.disableCustomizeIcon,
                    onCheckedChange = { v -> onUpdate.market { it.copy(disableCustomizeIcon = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.force_bottom_bar_blur),
                    checked = config.market.forceBottomBarBlur,
                    onCheckedChange = { v -> onUpdate.market { it.copy(forceBottomBarBlur = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.app_store_device_spoofing),
                    value = config.market.spoofMarketDevice,
                    hint = stringResource(R.string.app_store_device_spoofing_hint),
                    onValueConfirm = { v -> onUpdate.market { it.copy(spoofMarketDevice = v.trim()) } }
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
                        checked = config.market.hiddenTabs.contains(tab.tag),
                        onCheckedChange = { hide ->
                            onUpdate.market { c ->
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
fun SystemUpdatePage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    // Open from the start for who has something in there, or comes from the search for one of them.
    val inFold = listOf(R.string.spoof_device_codename_mod_device, R.string.spoof_android_version, R.string.spoof_hyperos_xms_version).map { stringResource(it) }
    val isSought = LocalHighlightedRow.current?.title in inFold
    var showsOtherModel by rememberSaveable {
        mutableStateOf(isSought || with(config.updater) { spoofModDevice + spoofAndroidVersion + spoofOsVersion }.isNotBlank())
    }
    LaunchedEffect(isSought) { if (isSought) showsOtherModel = true }
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.update_control))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_ota_validation_local_packages),
                    summary = stringResource(R.string.disable_ota_validation_local_packages_summary),
                    checked = config.updater.disableOtaValidate,
                    onCheckedChange = { v -> onUpdate.updater { it.copy(disableOtaValidate = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_older_security_patch),
                    summary = stringResource(R.string.allow_older_security_patch_summary),
                    checked = config.updater.allowOlderPatch,
                    onCheckedChange = { v -> onUpdate.updater { it.copy(allowOlderPatch = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_new_version_pop_ups),
                    checked = config.updater.blockAutoUpdateDialog,
                    onCheckedChange = { v -> onUpdate.updater { it.copy(blockAutoUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_silent_sota_component_updates),
                    summary = stringResource(R.string.block_silent_sota_component_updates_summary),
                    checked = config.updater.blockSotaUpdates,
                    onCheckedChange = { v -> onUpdate.updater { it.copy(blockSotaUpdates = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.filter_sota_by_package_name),
                    summary = stringResource(R.string.filter_sota_by_package_name_hint),
                    value = config.updater.sotaFilterPackages,
                    multiple = true,
                    onValueConfirm = { v -> onUpdate.updater { it.copy(sotaFilterPackages = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoCard {
                HyperGoFold(
                    title = stringResource(R.string.version_check_spoofing),
                    summary = stringResource(R.string.version_check_spoofing_summary),
                    isOpen = showsOtherModel,
                    onOpenChange = { showsOtherModel = it }
                ) {
                    HyperGoTextInputItem(
                        title = stringResource(R.string.spoof_device_codename_mod_device),
                        value = config.updater.spoofModDevice,
                        hint = stringResource(R.string.spoof_device_codename_mod_device_hint),
                        onValueConfirm = { v -> onUpdate.updater { it.copy(spoofModDevice = v.trim()) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = stringResource(R.string.spoof_android_version),
                        value = config.updater.spoofAndroidVersion,
                        hint = stringResource(R.string.spoof_android_version_hint),
                        onValueConfirm = { v -> onUpdate.updater { it.copy(spoofAndroidVersion = v.trim()) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = stringResource(R.string.spoof_hyperos_xms_version),
                        value = config.updater.spoofOsVersion,
                        hint = stringResource(R.string.spoof_hyperos_xms_version_hint),
                        onValueConfirm = { v -> onUpdate.updater { it.copy(spoofOsVersion = v.trim()) } }
                    )
                }
            }
        }
    }
}

@Composable
fun BrowserAndDownloadsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_web_links))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_forced_app_link_domain_verification),
                    summary = stringResource(R.string.disable_forced_app_link_domain_verification_summary),
                    checked = config.framework.disableDomainVerification,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(disableDomainVerification = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.xiaomi_browser))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_in_app_update_checks),
                    summary = stringResource(R.string.disable_in_app_update_checks_summary),
                    checked = config.browser.blockUpdateCheck,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(blockUpdateCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_simple_home_page_header),
                    summary = stringResource(R.string.hide_simple_home_page_header_summary),
                    checked = config.browser.hideSimpleHomeHeader,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(hideSimpleHomeHeader = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_search_picks_switch),
                    summary = stringResource(R.string.restore_search_picks_switch_summary),
                    checked = config.browser.restoreSearchSelection,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(restoreSearchSelection = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.sync_client_hints_when_switching_ua),
                    summary = stringResource(R.string.sync_client_hints_when_switching_ua_summary),
                    checked = config.browser.syncClientHintsUa,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(syncClientHintsUa = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fix_back_button_and_disable_url),
                    summary = stringResource(R.string.fix_back_button_and_disable_url_summary),
                    checked = config.browser.fixBackKeyAndDisableBlacklist,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(fixBackKeyAndDisableBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fix_browser_back_button),
                    summary = stringResource(R.string.fix_browser_back_button_summary),
                    checked = config.browser.fixBackKey,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(fixBackKey = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_legacy_debug_and_staging_menu),
                    summary = stringResource(R.string.enable_legacy_debug_and_staging_menu_summary),
                    checked = config.browser.enableDebugAndPreRelease,
                    onCheckedChange = { v -> onUpdate.browser { it.copy(enableDebugAndPreRelease = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_downloads))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_xldownload_folder),
                    summary = stringResource(R.string.block_xldownload_folder_summary),
                    checked = config.downloads.blockXlDownloadDir,
                    onCheckedChange = { v -> onUpdate.downloads { it.copy(blockXlDownloadDir = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_xunlei_branding),
                    summary = stringResource(R.string.hide_xunlei_branding_summary),
                    checked = config.downloads.hideXunleiBrand,
                    onCheckedChange = { v -> onUpdate.downloads { it.copy(hideXunleiBrand = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.always_show_full_download_link),
                    summary = stringResource(R.string.always_show_full_download_link_summary),
                    checked = config.downloads.showFullDownloadUrl,
                    onCheckedChange = { v -> onUpdate.downloads { it.copy(showFullDownloadUrl = v) } }
                )
            }
        }
    }
}

@Composable
fun ThemesPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.themes))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_free_download_limit_when_signed),
                    summary = stringResource(R.string.remove_free_download_limit_when_signed_summary),
                    checked = config.themeManager.unlockFreeAndGuestLimit,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(unlockFreeAndGuestLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_local_theme_import_button),
                    summary = stringResource(R.string.restore_local_theme_import_button_summary),
                    checked = config.themeManager.restoreLocalThemeImport,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(restoreLocalThemeImport = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_ai_wallpaper_creation),
                    summary = stringResource(R.string.unlock_ai_wallpaper_creation_summary),
                    checked = config.themeManager.unlockAiWallpaperEntry,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(unlockAiWallpaperEntry = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.support_legacy_theme_packages),
                    summary = stringResource(R.string.support_legacy_theme_packages_summary),
                    checked = config.themeManager.bypassOldThemeVersionCheck,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(bypassOldThemeVersionCheck = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_video_wallpaper))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.loop_lock_screen_video_wallpaper),
                    summary = stringResource(R.string.loop_lock_screen_video_wallpaper_summary),
                    checked = config.themeManager.loopLockVideoWallpaper,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(loopLockVideoWallpaper = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.loop_home_screen_video_wallpaper),
                    summary = stringResource(R.string.loop_home_screen_video_wallpaper_summary),
                    checked = config.themeManager.loopHomeVideoWallpaper,
                    onCheckedChange = { v -> onUpdate.themeManager { it.copy(loopHomeVideoWallpaper = v) } }
                )
            }
        }
    }
}
