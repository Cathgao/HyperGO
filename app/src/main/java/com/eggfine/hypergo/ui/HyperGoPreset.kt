package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingRules

enum class HyperGoPreset(@StringRes val titleRes: Int, @StringRes val subtitleRes: Int) {
    IPHONE_ISLAND(
        titleRes = R.string.dynamic_island_preset,
        subtitleRes = R.string.dynamic_island_preset_summary
    ),
    HYPEROS4_CONNECT(
        titleRes = R.string.hyperos_4_flagship_connectivity_preset,
        subtitleRes = R.string.hyperos_4_flagship_connectivity_preset_summary
    ),
    AD_FREE(
        titleRes = R.string.clean_and_quiet_preset,
        subtitleRes = R.string.clean_and_quiet_preset_summary
    ),
    FREE_INSTALL(
        titleRes = R.string.free_install_preset,
        subtitleRes = R.string.free_install_preset_summary
    ),
    GEEK_STATUSBAR(
        titleRes = R.string.power_user_status_bar_preset,
        subtitleRes = R.string.power_user_status_bar_preset_summary
    );

    /** [current] with the settings of this preset. */
    fun applyTo(current: ConfigSnapshot): ConfigSnapshot =
        when (this) {
            IPHONE_ISLAND -> current.copy(
                statusBar = current.statusBar.copy(
                    islandAlwaysOn = true,
                    islandUnlockWhitelist = true,
                    islandUnlockMediaMiniWindow = true,
                    stackedSignalEnabled = true,
                    stackedSignalStyle = SignalIconStyle.IOS26.code,
                    wifiCustomIconStyle = WifiIconStyle.IOS26.code,
                    wifiHideActivity = true,
                    mobileHideActivity = true
                )
            )

            HYPEROS4_CONNECT -> current.copy(
                system = current.system.copy(
                    subScreen = current.system.subScreen.copy(
                        unlockAllAppsAndPin = true,
                        enableLiveBoardAndLyric = true,
                        paUnlockUnlimitedWidgets = true
                    ),
                    island4 = current.system.island4.copy(
                        bridgeProgressToIsland = true,
                        unlockAiNotifSummaryAndFocus = true,
                        enhanceIslandGestures = true,
                        lockscreenFlashlightAutoOn = true
                    ),
                    hyperAi = current.system.hyperAi.copy(
                        unlockRecognizeBlacklist = true,
                        unlockGlobalAiWritingAndMemory = true,
                        removeAllAiWatermarks = true,
                        openAiLinksInAnyBrowser = true,
                        portalOpenInAnyBrowser = true
                    ),
                    connectAudio = current.system.connectAudio.copy(
                        btUnlockIslandPopupWhitelist = true,
                        btEnhanceAirPodsAndHeadset = true,
                        btReadAllNotifications = true,
                        voipUnlockAllAppsRecording = true,
                        carWithUnlockAllApps = true,
                        hcUnlockAppleWatchNotifFilter = true,
                        hcUnlockMirrorCastAndClipboard = true
                    )
                )
            )

            // Only what is on the page "Hide ads", so that the name says it all.
            AD_FREE -> current.copy(
                system = current.system.copy(
                    market = current.system.market.copy(
                        skipSplashAd = true,
                        blockPageAndSearchAds = true
                    ),
                    packageInstaller = current.system.packageInstaller.copy(
                        disableAdsAndRecommend = true
                    ),
                    browser = current.system.browser.copy(
                        skipSplashAndAds = true
                    ),
                    themeManager = current.system.themeManager.copy(
                        skipSplashAndAds = true
                    ),
                    security = current.system.security.copy(
                        cleanSecurityHomeCards = true,
                        skipSecuritySplash = true,
                        cleanSidebarGameVideoToolbox = true,
                        networkAssistantBlockAds = true
                    ),
                    commModem = current.system.commModem.copy(
                        mmsBlockAdsAndButtons = true,
                        contactsBlockAds = true
                    ),
                    utilitiesIme = current.system.utilitiesIme.copy(
                        remoteControllerBlockAds = true
                    )
                )
            )

            FREE_INSTALL -> current.copy(
                system = current.system.copy(
                    market = current.system.market.copy(
                        blockUpdateDialog = true,
                        hideAppSecurityCheck = true,
                        disableCustomizeIcon = true,
                        blockBgAppMonitor = true
                    ),
                    packageInstaller = current.system.packageInstaller.copy(
                        disableRiskAndSafeMode = true,
                        disableInstallCountLimit = true,
                        disableCloudVirusScan = true,
                        showExtendedApkInfo = true
                    ),
                    security = current.system.security.copy(
                        skipHighRiskCountdown = true,
                        bypassUsbInstallAndA11yGuard = true,
                        removeChainLaunchDialog = true,
                        blockMalwareAppNotification = true,
                        removeAppInfoReportButton = true,
                        blockMiuiAnalytics = true
                    ),
                    updater = current.system.updater.copy(
                        blockAutoUpdateDialog = true,
                        blockSotaUpdates = true
                    ),
                    downloads = current.system.downloads.copy(
                        blockXlDownloadDir = true,
                        hideXunleiBrand = true,
                        showFullDownloadUrl = true
                    ),
                    browser = current.system.browser.copy(
                        blockUpdateCheck = true
                    ),
                    shareSearchNfc = current.system.shareSearchNfc.copy(
                        shareBlockPinnedXiaoaiAndPin = true
                    )
                )
            )

            GEEK_STATUSBAR -> current.copy(
                statusBar = current.statusBar.copy(
                    clockEnabled = true,
                    clockGeekMode = false,
                    // The segments have a clock of their own, without the seconds.
                    clockSegmentsEnabled = false,
                    clockShowSeconds = true,
                    clockFixedWidth = true,
                    netSpeedEnabled = true,
                    netSpeedStyle = NetworkSpeedStyle.SINGLE_LINE.code,
                    netSpeedUnitStyle = 1,
                    netSpeedRefreshSec = 1
                ).withBatteryValues()
            )
        }

    /** Temperature, current and power, but none that a text of the two rows shows already. */
    private fun StatusBarConfig.withBatteryValues(): StatusBarConfig {
        val all = copy(
            batteryDetailEnabled = true,
            batteryDetailShowTemp = true,
            batteryDetailShowCurrent = true,
            batteryDetailShowPower = true,
            batteryDetailDualRow = true
        )
        val repeated = SettingRules.repeatedValues(all).orEmpty()
        // What the user has there twice already is left like that.
        fun shows(@StringRes value: Int, isShown: Boolean) = value !in repeated || batteryDetailEnabled && isShown
        val added = all.copy(
            batteryDetailShowTemp = shows(R.string.temperature_c, batteryDetailShowTemp),
            batteryDetailShowCurrent = shows(R.string.current_ma, batteryDetailShowCurrent),
            batteryDetailShowPower = shows(R.string.power_w, batteryDetailShowPower)
        )
        return if (added.batteryDetailShowTemp || added.batteryDetailShowCurrent || added.batteryDetailShowPower) added else this
    }
}
