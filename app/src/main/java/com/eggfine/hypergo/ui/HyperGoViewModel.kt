package com.eggfine.hypergo.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eggfine.hypergo.FrameworkStatus
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.DiagnosticLogSnapshot
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.InstalledRootManager
import com.eggfine.hypergo.data.LauncherIconHelper
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.RootRestartHelper
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BrowserConfig
import com.eggfine.hypergo.hook.core.CommAndModemConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.DownloadsConfig
import com.eggfine.hypergo.hook.core.EngineeringConfig
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.HyperAiConfig
import com.eggfine.hypergo.hook.core.Island4AndFlashlightConfig
import com.eggfine.hypergo.hook.core.MarketConfig
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.PackageInstallerConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.SecurityAndAntiFraudConfig
import com.eggfine.hypergo.hook.core.SettingsAndStorageConfig
import com.eggfine.hypergo.hook.core.ShareSearchNfcConfig
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SubScreenConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.TelecomConfig
import com.eggfine.hypergo.hook.core.ThemeManagerConfig
import com.eggfine.hypergo.hook.core.UpdaterConfig
import com.eggfine.hypergo.hook.core.UtilitiesAndImeConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HyperGoTab(val label: String) {
    MODULES("功能"),
    SETTINGS("设置"),
    ABOUT("关于")
}

enum class HyperGoPreset(val title: String, val subtitle: String) {
    IPHONE_ISLAND(
        title = "果味灵动岛套装",
        subtitle = "常驻超级岛、焦点白名单与 iOS 双排信号"
    ),
    HYPEROS4_CONNECT(
        title = "澎湃 4 旗舰互联套装",
        subtitle = "背屏生态解放、超级岛 4.0、VoIP 无痕录音与 AI 识屏解禁"
    ),
    HYPER_PURE(
        title = "澎湃纯净防打扰",
        subtitle = "净化商店、安装器、短信与管家广告，跳过高危读秒"
    ),
    GEEK_STATUSBAR(
        title = "极客状态栏套装",
        subtitle = "状态栏时钟显秒、实时网速与电池功耗详情"
    )
}

enum class HyperGoSubPage(val title: String) {
    // 1. Status Bar & Dynamic Island
    STATUSBAR_ROW("整行大小与位置"),
    CLOCK_FONT("时钟与字体"),
    MOBILE("移动网络与 5G"),
    STACKED_SIGNAL("双排信号图标"),
    WIFI("WLAN 图标"),
    BATTERY("电池与电量"),
    NET_SPEED("实时网速"),
    ICON_TUNER("图标显隐与排序"),
    LEFT_COMPOUND("左移与组合图标"),
    ISLAND_GESTURE("超级岛常驻与状态栏手势"),
    ISLAND4_FLASHLIGHT("超级岛 4.0 与锁屏手电筒"),

    // 2. Launcher, Notification & Control Center
    NOTIF_CONTROL_CENTER("通知与控制中心"),
    GESTURE_NAV("手势与最近任务"),
    SUB_SCREEN("妙享背屏与负一屏"),

    // 3. HyperAI & Cross-Device Connect
    HYPER_AI("澎湃 AI 与传送门"),
    BLUETOOTH_AUDIO("蓝牙与音频增强"),
    CARWITH_CONNECT("CarWith 车载互联"),
    HYPER_CONNECT("HyperConnect 跨端互通"),

    // 4. App Purification & Downloads
    PACKAGE_INSTALLER("应用包管理组件"),
    MARKET("小米应用商店"),
    UPDATER("系统更新控制"),
    DOWNLOADS("下载管理净化"),
    BROWSER("小米浏览器"),
    THEME_MANAGER("主题壁纸"),

    // 5. Communication, Privacy & Security
    TELECOM("通话与 VoIP 录音"),
    COMM_MODEM("短信与通讯录"),
    MODEM_NETWORK("基带与双卡网络"),
    ANTIFRAUD_TELEMETRY("云控反诈与遥测"),
    SECURITY_CENTER_UI("手机管家增强"),

    // 6. System Framework & Geek Tools
    COREPATCH_INSTALL("核心破解与安装"),
    DISPLAY_SECURITY("显示与安全限制"),
    BACKGROUND_THERMAL("后台与温控优化"),
    SETTINGS_ENHANCE("系统设置增强"),
    STORAGE_FILES("文件与存储限制"),
    SHARE_SEARCH("分享与全局搜索"),
    NFC_ROAMING("NFC 与漫游增强"),
    UTILITIES_IME("系统组件与输入法"),

    // Engineering & Diagnostics
    SCOPE_HOT_RELOAD("作用域与热重载"),
    DIAGNOSTICS_LOGS("安全模式与日志诊断");

    fun restartableScopeOrNull(): Pair<String, String>? = when (this) {
        ISLAND4_FLASHLIGHT -> "miui.systemui.plugin" to "超级岛与界面组件"
        NOTIF_CONTROL_CENTER -> "com.android.systemui" to "系统界面与控制中心"
        GESTURE_NAV -> "com.miui.home" to "系统桌面与导航"
        SUB_SCREEN -> "com.xiaomi.subscreencenter" to "妙享背屏与负一屏"
        HYPER_AI -> "com.xiaomi.aicr" to "澎湃 AI 与传送门"
        BLUETOOTH_AUDIO -> "com.xiaomi.bluetooth" to "蓝牙与音频服务"
        CARWITH_CONNECT -> "com.miui.carlink" to "CarWith 车载互联"
        HYPER_CONNECT -> "com.milink.service" to "跨端互联服务"
        PACKAGE_INSTALLER -> "com.miui.packageinstaller" to "应用包管理组件"
        MARKET -> "com.xiaomi.market" to "应用商店"
        UPDATER -> "com.android.updater" to "系统更新"
        DOWNLOADS -> "com.android.providers.downloads.ui" to "下载管理"
        BROWSER -> "com.android.browser" to "小米浏览器"
        THEME_MANAGER -> "com.android.thememanager" to "主题壁纸"
        TELECOM -> "com.android.incallui" to "通话与录音服务"
        COMM_MODEM -> "com.android.mms" to "短信与通讯录"
        ANTIFRAUD_TELEMETRY -> "com.miui.securitycenter" to "手机管家与安全组件"
        SECURITY_CENTER_UI -> "com.miui.securitycenter" to "手机管家"
        BACKGROUND_THERMAL -> "com.miui.powerkeeper" to "电量与性能"
        SETTINGS_ENHANCE -> "com.android.settings" to "系统设置"
        STORAGE_FILES -> "com.android.fileexplorer" to "文件管理与存储"
        SHARE_SEARCH -> "com.android.intentresolver" to "分享面板与全局搜索"
        NFC_ROAMING -> "com.miui.tsmclient" to "智能卡与漫游服务"
        UTILITIES_IME -> "com.xiaomi.barrage" to "实用系统组件"
        else -> null
    }
}

data class HyperGoUiState(
    val uiStyle: UiStyle = UiStyle.MIUIX,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val predictiveBackEnabled: Boolean = false,
    val selectedTab: HyperGoTab = HyperGoTab.MODULES,
    val activeSubPage: HyperGoSubPage? = null,
    val searchQuery: String = "",
    val moduleEnabled: Boolean = true,
    val debugLogEnabled: Boolean = false,
    val statusBar: StatusBarConfig = StatusBarConfig(),
    val system: SystemModulesConfig = SystemModulesConfig(),
    val framework: FrameworkStatus = FrameworkStatus(),
    val feedbackMessage: String? = null,
    val diagnosticLogs: DiagnosticLogSnapshot? = null,
    val nativeHomeFuseTripped: Boolean = false,
    val nativeHomeProbeStatus: String = "点击下方读取或下拉刷新",
    val terminalOutput: String = "",
    val prefsSnapshot: Map<String, Any?> = emptyMap(),
    val pendingRestartScope: Pair<String, String>? = null,
    val needsRootAuthPrompt: Boolean = false,
    val installedRootManager: InstalledRootManager? = null,
    val highlightedItemTitle: String? = null
)

class HyperGoViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = HyperGoPreferences(application)

    private val localState = MutableStateFlow(
        HyperGoUiState(
            uiStyle = prefs.uiStyle,
            themeMode = prefs.themeMode,
            predictiveBackEnabled = prefs.predictiveBackEnabled,
            moduleEnabled = prefs.moduleEnabled,
            debugLogEnabled = prefs.debugLogEnabled,
            statusBar = prefs.readStatusBarConfig(),
            system = prefs.readSystemConfig().let { loaded ->
                loaded.copy(
                    engineering = loaded.engineering.copy(
                        hideLauncherIcon = LauncherIconHelper.isHidden(application)
                    )
                )
            },
            installedRootManager = RootRestartHelper.detectInstalledRootManager(application)
        )
    )

    init {
        viewModelScope.launch {
            HyperGoApp.frameworkStatus.collect { fw ->
                if (fw.isBound) {
                    val syncedStatusBar = prefs.readStatusBarConfig()
                    val syncedSystem = prefs.readSystemConfig().let { loaded ->
                        loaded.copy(
                            engineering = loaded.engineering.copy(
                                hideLauncherIcon = LauncherIconHelper.isHidden(application)
                            )
                        )
                    }
                    localState.value = localState.value.copy(
                        moduleEnabled = prefs.moduleEnabled,
                        debugLogEnabled = prefs.debugLogEnabled,
                        statusBar = syncedStatusBar,
                        system = syncedSystem
                    )
                }
            }
        }
    }

    val uiState: StateFlow<HyperGoUiState> = combine(
        localState,
        HyperGoApp.frameworkStatus
    ) { local, fw ->
        local.copy(framework = fw)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value
    )

    private val _wifiStaticIpState = MutableStateFlow(WifiStaticIpState())
    val wifiStaticIpState: StateFlow<WifiStaticIpState> = _wifiStaticIpState.asStateFlow()

    private val _wirelessAdbBusy = MutableStateFlow(false)
    val wirelessAdbBusy: StateFlow<Boolean> = _wirelessAdbBusy.asStateFlow()

    fun selectTab(tab: HyperGoTab) {
        localState.value = localState.value.copy(
            selectedTab = tab,
            activeSubPage = null,
            highlightedItemTitle = null
        )
    }

    fun setSearchQuery(query: String) {
        localState.value = localState.value.copy(searchQuery = query)
    }

    fun openSubPage(page: HyperGoSubPage) {
        val currentPending = localState.value.pendingRestartScope
        val pageScope = page.restartableScopeOrNull()
        val keptPending = if (currentPending != null && pageScope?.first == currentPending.first) {
            currentPending
        } else {
            null
        }
        localState.value = localState.value.copy(
            activeSubPage = page,
            feedbackMessage = null,
            highlightedItemTitle = null,
            pendingRestartScope = keptPending
        )
        if (page == HyperGoSubPage.DIAGNOSTICS_LOGS) {
            refreshDiagnostics()
        } else if (page == HyperGoSubPage.SCOPE_HOT_RELOAD) {
            refreshFramework()
        }
    }

    fun openSubPageFromSearch(page: HyperGoSubPage, itemTitle: String) {
        val currentPending = localState.value.pendingRestartScope
        val pageScope = page.restartableScopeOrNull()
        val keptPending = if (currentPending != null && pageScope?.first == currentPending.first) {
            currentPending
        } else {
            null
        }
        localState.value = localState.value.copy(
            activeSubPage = page,
            highlightedItemTitle = itemTitle,
            feedbackMessage = null,
            pendingRestartScope = keptPending
        )
        if (page == HyperGoSubPage.DIAGNOSTICS_LOGS) {
            refreshDiagnostics()
        } else if (page == HyperGoSubPage.SCOPE_HOT_RELOAD) {
            refreshFramework()
        }
    }

    fun consumeHighlightedItem() {
        if (localState.value.highlightedItemTitle != null) {
            localState.value = localState.value.copy(highlightedItemTitle = null)
        }
    }

    fun navigateBack() {
        if (localState.value.activeSubPage != null) {
            localState.value = localState.value.copy(
                activeSubPage = null,
                feedbackMessage = null,
                highlightedItemTitle = null
            )
        }
    }

    fun clearFeedbackMessage() {
        if (localState.value.feedbackMessage != null) {
            localState.value = localState.value.copy(feedbackMessage = null)
        }
    }

    private fun showNativeToastIfNeeded(message: String, longDuration: Boolean = false) {
        if (localState.value.uiStyle == UiStyle.NATIVE) {
            Toast.makeText(
                getApplication(),
                message,
                if (longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun notifyFeedback(message: String, longDuration: Boolean = false) {
        localState.value = localState.value.copy(feedbackMessage = message)
        showNativeToastIfNeeded(message, longDuration)
    }

    fun setUiStyle(style: UiStyle) {
        prefs.uiStyle = style
        localState.value = localState.value.copy(uiStyle = style)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        localState.value = localState.value.copy(themeMode = mode)
    }

    fun setPredictiveBackEnabled(enabled: Boolean) {
        prefs.predictiveBackEnabled = enabled
        localState.value = localState.value.copy(predictiveBackEnabled = enabled)
    }

    fun setModuleEnabled(enabled: Boolean) {
        prefs.moduleEnabled = enabled
        localState.value = localState.value.copy(moduleEnabled = enabled)
    }

    fun setDebugLogEnabled(enabled: Boolean) {
        prefs.debugLogEnabled = enabled
        localState.value = localState.value.copy(debugLogEnabled = enabled)
    }

    fun updateStatusBar(transform: (StatusBarConfig) -> StatusBarConfig) {
        val updated = transform(localState.value.statusBar)
        prefs.saveStatusBarConfig(updated)
        localState.value = localState.value.copy(statusBar = updated)
    }

    fun updateSystem(transform: (SystemModulesConfig) -> SystemModulesConfig) {
        val prev = localState.value.system
        val updated = transform(prev)
        prefs.saveSystemConfig(updated)
        SafeModeFuse.updatePolicy(
            isEnabled = updated.engineering.safeModeFuseEnabled,
            maxFailures = updated.engineering.safeModeFuseThreshold
        )
        val autoScope = detectChangedScope(prev, updated, localState.value.activeSubPage)
        localState.value = localState.value.copy(
            system = updated,
            pendingRestartScope = autoScope ?: localState.value.pendingRestartScope
        )
    }

    fun updateSystemForScope(
        scopePkg: String,
        scopeLabel: String,
        transform: (SystemModulesConfig) -> SystemModulesConfig
    ) {
        val prev = localState.value.system
        val updated = transform(prev)
        prefs.saveSystemConfig(updated)
        SafeModeFuse.updatePolicy(
            isEnabled = updated.engineering.safeModeFuseEnabled,
            maxFailures = updated.engineering.safeModeFuseThreshold
        )
        val nextPending = if (prev != updated) {
            scopePkg to scopeLabel
        } else {
            localState.value.pendingRestartScope
        }
        localState.value = localState.value.copy(
            system = updated,
            pendingRestartScope = nextPending
        )
    }

    fun applyPreset(preset: HyperGoPreset) {
        when (preset) {
            HyperGoPreset.IPHONE_ISLAND -> {
                val updatedSb = localState.value.statusBar.copy(
                    islandAlwaysOn = true,
                    islandUnlockWhitelist = true,
                    islandUnlockMediaMiniWindow = true,
                    stackedSignalEnabled = true,
                    stackedSignalStyle = SignalIconStyle.IOS26.code,
                    wifiCustomIconStyle = WifiIconStyle.IOS26.code,
                    wifiHideActivity = true,
                    mobileHideActivity = true
                )
                prefs.saveStatusBarConfig(updatedSb)
                localState.value = localState.value.copy(
                    statusBar = updatedSb,
                    feedbackMessage = "已启用「${preset.title}」，常驻超级岛与 iOS 信号图标已实时生效"
                )
            }

            HyperGoPreset.HYPEROS4_CONNECT -> {
                val cur = localState.value.system
                val updatedSys = cur.copy(
                    subScreen = cur.subScreen.copy(
                        unlockAllAppsAndPin = true,
                        enableLiveBoardAndLyric = true,
                        paUnlockUnlimitedWidgets = true
                    ),
                    island4 = cur.island4.copy(
                        bridgeProgressToIsland = true,
                        unlockAiNotifSummaryAndFocus = true,
                        enhanceIslandGestures = true,
                        lockscreenFlashlightAutoOn = true
                    ),
                    hyperAi = cur.hyperAi.copy(
                        unlockRecognizeBlacklist = true,
                        unlockGlobalAiWritingAndMemory = true,
                        removeAllAiWatermarks = true,
                        openAiLinksInAnyBrowser = true,
                        portalOpenInAnyBrowser = true
                    ),
                    connectAudio = cur.connectAudio.copy(
                        btUnlockIslandPopupWhitelist = true,
                        btEnhanceAirPodsAndHeadset = true,
                        voipUnlockAllAppsRecording = true,
                        carWithUnlockAllApps = true,
                        hcUnlockAppleWatchNotifFilter = true,
                        hcUnlockMirrorCastAndClipboard = true
                    )
                )
                prefs.saveSystemConfig(updatedSys)
                localState.value = localState.value.copy(
                    system = updatedSys,
                    pendingRestartScope = "miui.systemui.plugin" to "超级岛与界面组件",
                    feedbackMessage = "已启用「${preset.title}」，点击重开生效即可激活澎湃 4 旗舰互联增强"
                )
            }

            HyperGoPreset.HYPER_PURE -> {
                val cur = localState.value.system
                val updatedSys = cur.copy(
                    market = cur.market.copy(
                        skipSplashAd = true,
                        blockPageAndSearchAds = true,
                        blockUpdateDialog = true,
                        hideAppSecurityCheck = true,
                        disableCustomizeIcon = true,
                        blockBgAppMonitor = true
                    ),
                    packageInstaller = cur.packageInstaller.copy(
                        disableAdsAndRecommend = true,
                        disableRiskAndSafeMode = true,
                        disableInstallCountLimit = true,
                        disableCloudVirusScan = true,
                        showExtendedApkInfo = true
                    ),
                    security = cur.security.copy(
                        skipHighRiskCountdown = true,
                        bypassUsbInstallAndA11yGuard = true,
                        removeChainLaunchDialog = true,
                        blockMalwareAppNotification = true,
                        removeAppInfoReportButton = true,
                        cleanSecurityHomeCards = true,
                        skipSecuritySplash = true,
                        cleanSidebarGameVideoToolbox = true,
                        blockMiuiAnalytics = true
                    ),
                    updater = cur.updater.copy(
                        blockAutoUpdateDialog = true,
                        blockSotaUpdates = true
                    ),
                    downloads = cur.downloads.copy(
                        blockXlDownloadDir = true,
                        hideXunleiBrand = true,
                        showFullDownloadUrl = true
                    ),
                    browser = cur.browser.copy(
                        skipSplashAndAds = true,
                        blockUpdateCheck = true
                    ),
                    themeManager = cur.themeManager.copy(
                        skipSplashAndAds = true
                    ),
                    commModem = cur.commModem.copy(
                        mmsBlockAdsAndButtons = true,
                        contactsBlockAds = true
                    ),
                    utilitiesIme = cur.utilitiesIme.copy(
                        remoteControllerBlockAds = true
                    ),
                    shareSearchNfc = cur.shareSearchNfc.copy(
                        shareBlockPinnedXiaoaiAndPin = true
                    )
                )
                prefs.saveSystemConfig(updatedSys)
                localState.value = localState.value.copy(
                    system = updatedSys,
                    pendingRestartScope = "com.xiaomi.market" to "应用商店与安装器",
                    feedbackMessage = "已启用「${preset.title}」，点击重开生效即可立即净化广告与拦截弹窗"
                )
            }

            HyperGoPreset.GEEK_STATUSBAR -> {
                val updatedSb = localState.value.statusBar.copy(
                    clockEnabled = true,
                    clockGeekMode = false,
                    clockShowSeconds = true,
                    clockFixedWidth = true,
                    netSpeedEnabled = true,
                    netSpeedStyle = NetworkSpeedStyle.SINGLE_LINE.code,
                    netSpeedUnitStyle = 1,
                    netSpeedRefreshSec = 1,
                    batteryDetailEnabled = true,
                    batteryDetailShowTemp = true,
                    batteryDetailShowCurrent = true,
                    batteryDetailShowPower = true,
                    batteryDetailDualRow = true
                )
                prefs.saveStatusBarConfig(updatedSb)
                localState.value = localState.value.copy(
                    statusBar = updatedSb,
                    feedbackMessage = "已启用「${preset.title}」，时钟显秒、极简网速与电池功耗已实时开启"
                )
            }
        }
        showNativeToastIfNeeded("已应用套装：${preset.title}")
    }

    fun resetSubPage(subPage: HyperGoSubPage) {
        val sbDef = StatusBarConfig()
        val sysDef = SystemModulesConfig()
        val curSb = localState.value.statusBar
        val curSys = localState.value.system

        when (subPage) {
            HyperGoSubPage.CLOCK_FONT -> {
                val next = curSb.copy(
                    clockEnabled = sbDef.clockEnabled,
                    clockGeekMode = sbDef.clockGeekMode,
                    clockShowSeconds = sbDef.clockShowSeconds,
                    clockLeadingZero = sbDef.clockLeadingZero,
                    clockShowAmPm = sbDef.clockShowAmPm,
                    clockFixedWidth = sbDef.clockFixedWidth,
                    clockDisableAnim = sbDef.clockDisableAnim,
                    clockFixColor = sbDef.clockFixColor,
                    clockHidePadDate = sbDef.clockHidePadDate,
                    clockPatternStatusBar = sbDef.clockPatternStatusBar,
                    clockPatternBig = sbDef.clockPatternBig,
                    clockPatternDate = sbDef.clockPatternDate,
                    clockPatternLandscape = sbDef.clockPatternLandscape,
                    clockPatternCcDate = sbDef.clockPatternCcDate,
                    clockCustomSizeSp = sbDef.clockCustomSizeSp,
                    clockPaddingStartDp = sbDef.clockPaddingStartDp,
                    clockPaddingEndDp = sbDef.clockPaddingEndDp,
                    clockLineSpacing = sbDef.clockLineSpacing,
                    clockAlignMode = sbDef.clockAlignMode,
                    fontEnabled = sbDef.fontEnabled,
                    fontMode = sbDef.fontMode,
                    fontWeightClock = sbDef.fontWeightClock,
                    fontWeightDate = sbDef.fontWeightDate,
                    fontWeightBigClock = sbDef.fontWeightBigClock,
                    fontWeightCcDate = sbDef.fontWeightCcDate,
                    fontWeightCarrier = sbDef.fontWeightCarrier,
                    fontWeightMobileType = sbDef.fontWeightMobileType,
                    fontWeightBattery = sbDef.fontWeightBattery,
                    fontWeightNetSpeed = sbDef.fontWeightNetSpeed
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.MOBILE -> {
                val next = curSb.copy(
                    mobileHideSim1 = sbDef.mobileHideSim1,
                    mobileHideSim2 = sbDef.mobileHideSim2,
                    mobileOnlyDataSim = sbDef.mobileOnlyDataSim,
                    mobileHideNoSim = sbDef.mobileHideNoSim,
                    mobileCustomTypeEnabled = sbDef.mobileCustomTypeEnabled,
                    mobileCustomTypeNames = sbDef.mobileCustomTypeNames,
                    mobileStandaloneType = sbDef.mobileStandaloneType,
                    mobileTypeFontMode = sbDef.mobileTypeFontMode,
                    mobileTypeFontWeight = sbDef.mobileTypeFontWeight,
                    mobileTypeWidthScale = sbDef.mobileTypeWidthScale,
                    mobileTypeSizeSp = sbDef.mobileTypeSizeSp,
                    mobileTypeOffsetYDp = sbDef.mobileTypeOffsetYDp,
                    mobileSwapTypeSignal = sbDef.mobileSwapTypeSignal,
                    mobileHideType = sbDef.mobileHideType,
                    mobileHideTypeOnWifi = sbDef.mobileHideTypeOnWifi,
                    mobileHideActivity = sbDef.mobileHideActivity,
                    mobileHideRoam = sbDef.mobileHideRoam,
                    mobileHideSmallRoam = sbDef.mobileHideSmallRoam,
                    mobileDisableGlobalRoam = sbDef.mobileDisableGlobalRoam,
                    mobileHideVolte = sbDef.mobileHideVolte,
                    mobileHideVolteNoService = sbDef.mobileHideVolteNoService,
                    mobileHideVowifi = sbDef.mobileHideVowifi,
                    mobileHideHd = sbDef.mobileHideHd
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.STACKED_SIGNAL -> {
                val next = curSb.copy(
                    stackedSignalEnabled = sbDef.stackedSignalEnabled,
                    stackedSignalStyle = sbDef.stackedSignalStyle,
                    stackedSignalScale = sbDef.stackedSignalScale,
                    stackedSignalFgAlpha = sbDef.stackedSignalFgAlpha,
                    stackedSignalBgAlpha = sbDef.stackedSignalBgAlpha,
                    stackedSignalErrAlpha = sbDef.stackedSignalErrAlpha,
                    stackedSignalShowSmallType = sbDef.stackedSignalShowSmallType,
                    stackedSignalShowLargeType = sbDef.stackedSignalShowLargeType,
                    stackedSignalLargeTypeOffsetY = sbDef.stackedSignalLargeTypeOffsetY,
                    stackedSignalCondensedFont = sbDef.stackedSignalCondensedFont,
                    stackedSignalHideDisconnected = sbDef.stackedSignalHideDisconnected,
                    stackedSignalHideOnWifi = sbDef.stackedSignalHideOnWifi
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.WIFI -> {
                val next = curSb.copy(
                    wifiStandardMode = sbDef.wifiStandardMode,
                    wifiStandardCustomMap = sbDef.wifiStandardCustomMap,
                    wifiHideActivity = sbDef.wifiHideActivity,
                    wifiActivityRight = sbDef.wifiActivityRight,
                    wifiHideUnavailable = sbDef.wifiHideUnavailable,
                    wifiPaddingStartDp = sbDef.wifiPaddingStartDp,
                    wifiPaddingEndDp = sbDef.wifiPaddingEndDp,
                    wifiSwapMobile = sbDef.wifiSwapMobile,
                    wifiCustomIconStyle = sbDef.wifiCustomIconStyle,
                    wifiCustomIconScale = sbDef.wifiCustomIconScale
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.BATTERY -> {
                val next = curSb.copy(
                    batteryStyleStatusBar = sbDef.batteryStyleStatusBar,
                    batteryStyleControlCenter = sbDef.batteryStyleControlCenter,
                    batteryIconScale = 1.0f,
                    batteryIconScaleWithInsideText = true,
                    batteryHideChargingIcon = sbDef.batteryHideChargingIcon,
                    batterySwapIconPercent = sbDef.batterySwapIconPercent,
                    batteryPercentSizeSp = sbDef.batteryPercentSizeSp,
                    batteryInsideSizeSp = sbDef.batteryInsideSizeSp,
                    batteryMarkMode = sbDef.batteryMarkMode,
                    batteryMarkOffsetYDp = sbDef.batteryMarkOffsetYDp,
                    batteryPaddingStartDp = sbDef.batteryPaddingStartDp,
                    batteryPaddingEndDp = sbDef.batteryPaddingEndDp,
                    batteryDetailEnabled = sbDef.batteryDetailEnabled,
                    batteryDetailShowTemp = sbDef.batteryDetailShowTemp,
                    batteryDetailShowCurrent = sbDef.batteryDetailShowCurrent,
                    batteryDetailShowPower = sbDef.batteryDetailShowPower,
                    batteryDetailChargingOnly = sbDef.batteryDetailChargingOnly,
                    batteryDetailDualRow = sbDef.batteryDetailDualRow,
                    batteryDetailLeftSide = sbDef.batteryDetailLeftSide,
                    batteryDetailReverse = sbDef.batteryDetailReverse,
                    batteryDetailPositiveCurrent = sbDef.batteryDetailPositiveCurrent,
                    batteryDetailCurrentRatio = sbDef.batteryDetailCurrentRatio,
                    batteryDetailDecimalTemp = sbDef.batteryDetailDecimalTemp,
                    batteryDetailHideUnit = sbDef.batteryDetailHideUnit,
                    batteryDetailRefreshSec = sbDef.batteryDetailRefreshSec,
                    batteryDetailTextSizeSp = sbDef.batteryDetailTextSizeSp,
                    batteryDetailBold = sbDef.batteryDetailBold,
                    batteryDetailFixedWidth = sbDef.batteryDetailFixedWidth
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.NET_SPEED -> {
                val next = curSb.copy(
                    netSpeedEnabled = sbDef.netSpeedEnabled,
                    netSpeedStyle = sbDef.netSpeedStyle,
                    netSpeedUnitStyle = sbDef.netSpeedUnitStyle,
                    netSpeedRefreshSec = sbDef.netSpeedRefreshSec,
                    netSpeedScale = sbDef.netSpeedScale,
                    netSpeedAutoHide = sbDef.netSpeedAutoHide,
                    netSpeedHideThresholdKb = sbDef.netSpeedHideThresholdKb,
                    netSpeedSwapIcon = sbDef.netSpeedSwapIcon
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.STATUSBAR_ROW -> {
                val next = curSb.copy(
                    rowScale = sbDef.rowScale,
                    rowOffsetYDp = sbDef.rowOffsetYDp
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.ICON_TUNER -> {
                val next = curSb.copy(
                    ignoreSysIconHide = sbDef.ignoreSysIconHide,
                    hiddenStatusBarSlots = sbDef.hiddenStatusBarSlots,
                    hiddenControlCenterSlots = sbDef.hiddenControlCenterSlots,
                    alarmPreRingHours = sbDef.alarmPreRingHours,
                    iconCustomOrderEnabled = sbDef.iconCustomOrderEnabled,
                    iconCustomOrder = sbDef.iconCustomOrder,
                    iconAutoMoveInvisible = sbDef.iconAutoMoveInvisible,
                    notifMaxIcons = sbDef.notifMaxIcons
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.LEFT_COMPOUND -> {
                val next = curSb.copy(
                    leftContainerEnabled = sbDef.leftContainerEnabled,
                    leftContainerUnlockedOnly = sbDef.leftContainerUnlockedOnly,
                    leftContainerSlots = sbDef.leftContainerSlots,
                    leftContainerBlockSlots = sbDef.leftContainerBlockSlots,
                    compoundIconEnabled = sbDef.compoundIconEnabled,
                    compoundIconPriority = sbDef.compoundIconPriority
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.ISLAND_GESTURE -> {
                val next = curSb.copy(
                    islandUnlockWhitelist = sbDef.islandUnlockWhitelist,
                    islandUnlockMediaMiniWindow = sbDef.islandUnlockMediaMiniWindow,
                    hideStrongToast = sbDef.hideStrongToast,
                    islandAlwaysOn = sbDef.islandAlwaysOn,
                    islandAlwaysOnWidthDp = sbDef.islandAlwaysOnWidthDp,
                    islandAlwaysOnHeightDp = sbDef.islandAlwaysOnHeightDp,
                    islandAlwaysOnTopMarginDp = sbDef.islandAlwaysOnTopMarginDp,
                    gestureSingleTapAction = sbDef.gestureSingleTapAction,
                    gestureDoubleTapAction = sbDef.gestureDoubleTapAction,
                    regionSamplingMode = sbDef.regionSamplingMode
                )
                prefs.saveStatusBarConfig(next)
                localState.value = localState.value.copy(
                    statusBar = next,
                    feedbackMessage = "已恢复「${subPage.title}」默认配置"
                )
            }

            HyperGoSubPage.PACKAGE_INSTALLER -> {
                val next = curSys.copy(packageInstaller = PackageInstallerConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.MARKET -> {
                val next = curSys.copy(market = MarketConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.UPDATER -> {
                val next = curSys.copy(updater = UpdaterConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.DOWNLOADS -> {
                val next = curSys.copy(downloads = DownloadsConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.BROWSER -> {
                val next = curSys.copy(browser = BrowserConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.THEME_MANAGER -> {
                val next = curSys.copy(themeManager = ThemeManagerConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.TELECOM -> {
                val conDef = ConnectAndAudioConfig()
                val next = curSys.copy(
                    telecom = TelecomConfig(),
                    connectAudio = curSys.connectAudio.copy(
                        voipUnlockAllAppsRecording = conDef.voipUnlockAllAppsRecording,
                        voipUnlockBtAndDistAudio = conDef.voipUnlockBtAndDistAudio
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.SUB_SCREEN -> {
                val next = curSys.copy(subScreen = SubScreenConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.ISLAND4_FLASHLIGHT -> {
                val next = curSys.copy(island4 = Island4AndFlashlightConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.NOTIF_CONTROL_CENTER -> {
                val next = curSys.copy(notifCc = NotifAndControlCenterConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.HYPER_AI -> {
                val next = curSys.copy(hyperAi = HyperAiConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.BLUETOOTH_AUDIO -> {
                val conDef = ConnectAndAudioConfig()
                val next = curSys.copy(
                    connectAudio = curSys.connectAudio.copy(
                        btUnlockIslandPopupWhitelist = conDef.btUnlockIslandPopupWhitelist,
                        btEnhanceAirPodsAndHeadset = conDef.btEnhanceAirPodsAndHeadset,
                        btUnlockAuracast = conDef.btUnlockAuracast,
                        voipUnlockBtAndDistAudio = conDef.voipUnlockBtAndDistAudio
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.CARWITH_CONNECT -> {
                val conDef = ConnectAndAudioConfig()
                val next = curSys.copy(
                    connectAudio = curSys.connectAudio.copy(
                        carWithUnlockAllApps = conDef.carWithUnlockAllApps,
                        carWithBypassModelAndCloud = conDef.carWithBypassModelAndCloud,
                        carWithUnlockResAndFps = conDef.carWithUnlockResAndFps
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.HYPER_CONNECT -> {
                val conDef = ConnectAndAudioConfig()
                val next = curSys.copy(
                    connectAudio = curSys.connectAudio.copy(
                        hcUnlockAppleWatchNotifFilter = conDef.hcUnlockAppleWatchNotifFilter,
                        hcUnlockMirrorCastAndClipboard = conDef.hcUnlockMirrorCastAndClipboard,
                        hcBlockLeboJunkFiles = conDef.hcBlockLeboJunkFiles,
                        hcEnhanceAppleRelayAndAiSummary = conDef.hcEnhanceAppleRelayAndAiSummary
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.COMM_MODEM -> {
                val comDef = CommAndModemConfig()
                val next = curSys.copy(
                    commModem = curSys.commModem.copy(
                        mmsBlockAdsAndButtons = comDef.mmsBlockAdsAndButtons,
                        mmsAutoCopyOtp = comDef.mmsAutoCopyOtp,
                        mmsDisableFraudTips = comDef.mmsDisableFraudTips,
                        contactsBlockAds = comDef.contactsBlockAds
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.MODEM_NETWORK -> {
                val comDef = CommAndModemConfig()
                val next = curSys.copy(
                    commModem = curSys.commModem.copy(
                        phoneUnlockNetworkMenus = comDef.phoneUnlockNetworkMenus,
                        phoneUnlockSmartDualSimAndWlan = comDef.phoneUnlockSmartDualSimAndWlan,
                        phoneDualSimVolteDataSwitch = comDef.phoneDualSimVolteDataSwitch
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.SHARE_SEARCH -> {
                val ssnDef = ShareSearchNfcConfig()
                val next = curSys.copy(
                    shareSearchNfc = curSys.shareSearchNfc.copy(
                        shareBlockPinnedXiaoaiAndPin = ssnDef.shareBlockPinnedXiaoaiAndPin,
                        shareUseAospStyle = ssnDef.shareUseAospStyle,
                        sharePinnedPackages = ssnDef.sharePinnedPackages,
                        shareHiddenPackages = ssnDef.shareHiddenPackages,
                        searchAddBingAndGoogle = ssnDef.searchAddBingAndGoogle,
                        searchCustomEngineName = ssnDef.searchCustomEngineName,
                        searchCustomEngineUrl = ssnDef.searchCustomEngineUrl
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.NFC_ROAMING -> {
                val ssnDef = ShareSearchNfcConfig()
                val next = curSys.copy(
                    shareSearchNfc = curSys.shareSearchNfc.copy(
                        nfcScreenOffDetect = ssnDef.nfcScreenOffDetect,
                        nfcDisableTapSound = ssnDef.nfcDisableTapSound,
                        tsmAutoToggleNfc = ssnDef.tsmAutoToggleNfc,
                        blockSim2RoamActivate = ssnDef.blockSim2RoamActivate
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.UTILITIES_IME -> {
                val next = curSys.copy(utilitiesIme = UtilitiesAndImeConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.ANTIFRAUD_TELEMETRY -> {
                val secDef = SecurityAndAntiFraudConfig()
                val next = curSys.copy(
                    security = curSys.security.copy(
                        blockXsofFraudDb = secDef.blockXsofFraudDb,
                        blockXsofSensorMonitor = secDef.blockXsofSensorMonitor,
                        denyXsofExternalQuery = secDef.denyXsofExternalQuery,
                        blockPayAndAntiFraudMonitor = secDef.blockPayAndAntiFraudMonitor,
                        blockGuardApkUpload = secDef.blockGuardApkUpload,
                        blockGuardPushAndRootReport = secDef.blockGuardPushAndRootReport,
                        blockJoyoseCloudControl = secDef.blockJoyoseCloudControl,
                        blockMiTrustDeviceStatus = secDef.blockMiTrustDeviceStatus,
                        blockMiuiAnalytics = secDef.blockMiuiAnalytics
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.SECURITY_CENTER_UI -> {
                val secDef = SecurityAndAntiFraudConfig()
                val next = curSys.copy(
                    security = curSys.security.copy(
                        skipHighRiskCountdown = secDef.skipHighRiskCountdown,
                        blockMalwareAppNotification = secDef.blockMalwareAppNotification,
                        removeAppInfoReportButton = secDef.removeAppInfoReportButton,
                        lockSecurityScore100 = secDef.lockSecurityScore100,
                        cleanSecurityHomeCards = secDef.cleanSecurityHomeCards,
                        skipSecuritySplash = secDef.skipSecuritySplash,
                        showBatteryScreenUsage = secDef.showBatteryScreenUsage,
                        showBatteryHiddenAndSystem = secDef.showBatteryHiddenAndSystem,
                        removeChainLaunchDialog = secDef.removeChainLaunchDialog,
                        unlockBubbleWhitelist = secDef.unlockBubbleWhitelist,
                        unlockSystemAppNetworkAndBattery = secDef.unlockSystemAppNetworkAndBattery,
                        enhanceAppInfoGeekDetails = secDef.enhanceAppInfoGeekDetails,
                        hideLowBattery20Dialog = secDef.hideLowBattery20Dialog,
                        cleanSidebarGameVideoToolbox = secDef.cleanSidebarGameVideoToolbox,
                        appLockShufflePin = secDef.appLockShufflePin,
                        bypassUsbInstallAndA11yGuard = secDef.bypassUsbInstallAndA11yGuard
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.COREPATCH_INSTALL -> {
                val fwDef = FrameworkCoreConfig()
                val next = curSys.copy(
                    framework = curSys.framework.copy(
                        corePatchDisableDigestVerify = fwDef.corePatchDisableDigestVerify,
                        corePatchAllowDowngrade = fwDef.corePatchAllowDowngrade,
                        corePatchAllowMismatchedSign = fwDef.corePatchAllowMismatchedSign,
                        corePatchBypassPermissionSign = fwDef.corePatchBypassPermissionSign,
                        corePatchBypassMinSdk = fwDef.corePatchBypassMinSdk,
                        useNativePackageInstaller = fwDef.useNativePackageInstaller,
                        allowUninstallProtectedApps = fwDef.allowUninstallProtectedApps,
                        bypassShellInstallCheck = fwDef.bypassShellInstallCheck,
                        disableDomainVerification = fwDef.disableDomainVerification
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.DISPLAY_SECURITY -> {
                val fwDef = FrameworkCoreConfig()
                val next = curSys.copy(
                    framework = curSys.framework.copy(
                        disableFlagSecure = fwDef.disableFlagSecure,
                        disableStrongAuthTimeout = fwDef.disableStrongAuthTimeout,
                        allowAllRotations = fwDef.allowAllRotations,
                        forceAdvancedTextureBlur = fwDef.forceAdvancedTextureBlur,
                        hideOverlayAlertNotification = fwDef.hideOverlayAlertNotification,
                        unlockForceDarkWhitelist = fwDef.unlockForceDarkWhitelist,
                        rotationSuggestionMode = fwDef.rotationSuggestionMode,
                        stopForceMiStoreAndDownload = fwDef.stopForceMiStoreAndDownload,
                        customMediaVolumeSteps = fwDef.customMediaVolumeSteps,
                        disableHighVolumeWarning = fwDef.disableHighVolumeWarning
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.BACKGROUND_THERMAL -> {
                val fwDef = FrameworkCoreConfig()
                val hadFixedPort = curSys.framework.adbFixedTcpPortEnabled ||
                    _wifiStaticIpState.value.persistTcpPort in 1024..65535 ||
                    _wifiStaticIpState.value.serviceTcpPort in 1024..65535
                val next = curSys.copy(
                    framework = curSys.framework.copy(
                        disableThermalKillAndLimit = fwDef.disableThermalKillAndLimit,
                        disableBackgroundAutoKill = fwDef.disableBackgroundAutoKill,
                        disableClipboardToast = fwDef.disableClipboardToast,
                        disableWakePathTrack = fwDef.disableWakePathTrack,
                        disableNonThermalDimming = fwDef.disableNonThermalDimming,
                        unlockNavChargingCutoff = fwDef.unlockNavChargingCutoff,
                        bgClipboardReadWhitelist = fwDef.bgClipboardReadWhitelist,
                        adbWifiKeepAlive = fwDef.adbWifiKeepAlive,
                        adbWifiAutoStartOnBoot = fwDef.adbWifiAutoStartOnBoot,
                        adbFixedTcpPortEnabled = fwDef.adbFixedTcpPortEnabled,
                        adbFixedTcpPort = fwDef.adbFixedTcpPort
                    )
                )
                saveResetSystem(next, subPage)
                if (hadFixedPort) {
                    val appContext = getApplication<Application>()
                    viewModelScope.launch {
                        withContext(Dispatchers.IO) {
                            WirelessAdbManager.disableFixedTcpPort()
                        }
                        val latest = withContext(Dispatchers.IO) {
                            WirelessAdbManager.queryState(appContext)
                        }
                        _wifiStaticIpState.value = latest
                    }
                }
            }

            HyperGoSubPage.GESTURE_NAV -> {
                val next = curSys.copy(gestureNav = GestureNavConfig())
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.SETTINGS_ENHANCE -> {
                val setDef = SettingsAndStorageConfig()
                val next = curSys.copy(
                    settingsStorage = curSys.settingsStorage.copy(
                        injectSettingsEntry = setDef.injectSettingsEntry,
                        settingsEntryTitle = setDef.settingsEntryTitle,
                        settingsEntryPosition = setDef.settingsEntryPosition,
                        quickGrantHighRiskPerms = setDef.quickGrantHighRiskPerms,
                        directJumpHighRiskPerms = setDef.directJumpHighRiskPerms,
                        unlockNeverSleepOption = setDef.unlockNeverSleepOption,
                        showWifiPlaintextPassword = setDef.showWifiPlaintextPassword,
                        usbDefaultModeNoDialog = setDef.usbDefaultModeNoDialog,
                        restoreGoogleAndCellularDebugEntry = setDef.restoreGoogleAndCellularDebugEntry
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.STORAGE_FILES -> {
                val stgDef = SettingsAndStorageConfig()
                val next = curSys.copy(
                    settingsStorage = curSys.settingsStorage.copy(
                        unlockAndroidDataStorage = stgDef.unlockAndroidDataStorage,
                        fileExplorerSingleLineFolder = stgDef.fileExplorerSingleLineFolder,
                        bypassPhotoPicker = stgDef.bypassPhotoPicker
                    )
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.SCOPE_HOT_RELOAD -> {
                val engDef = EngineeringConfig()
                val next = curSys.copy(
                    engineering = curSys.engineering.copy(enableHotReload = engDef.enableHotReload)
                )
                saveResetSystem(next, subPage)
            }

            HyperGoSubPage.DIAGNOSTICS_LOGS -> {
                val engDef = EngineeringConfig()
                val next = curSys.copy(
                    engineering = curSys.engineering.copy(
                        safeModeFuseEnabled = engDef.safeModeFuseEnabled,
                        safeModeFuseThreshold = engDef.safeModeFuseThreshold,
                        dexKitCacheEnabled = engDef.dexKitCacheEnabled
                    )
                )
                SafeModeFuse.updatePolicy(
                    isEnabled = sysDef.engineering.safeModeFuseEnabled,
                    maxFailures = sysDef.engineering.safeModeFuseThreshold
                )
                SafeModeFuse.reset()
                saveResetSystem(next, subPage)
            }
        }
        showNativeToastIfNeeded("已恢复「${subPage.title}」默认配置")
    }

    private fun saveResetSystem(next: SystemModulesConfig, subPage: HyperGoSubPage) {
        prefs.saveSystemConfig(next)
        localState.value = localState.value.copy(
            system = next,
            pendingRestartScope = subPage.restartableScopeOrNull(),
            feedbackMessage = "已恢复「${subPage.title}」默认配置"
        )
    }

    fun setHideLauncherIcon(hidden: Boolean) {
        val ctx = getApplication<Application>()
        val ok = LauncherIconHelper.setHidden(ctx, hidden)
        val msg = if (ok) {
            updateSystem { it.copy(engineering = it.engineering.copy(hideLauncherIcon = hidden)) }
            if (hidden) "已隐藏桌面图标，可通过系统设置或 LSPosed 打开" else "已恢复桌面图标"
        } else {
            "修改桌面图标状态失败"
        }
        notifyFeedback(msg)
    }

    fun resetStatusBarConfig() {
        val defaults = StatusBarConfig()
        prefs.saveStatusBarConfig(defaults)
        val msg = "状态栏配置已重置"
        localState.value = localState.value.copy(
            statusBar = defaults,
            feedbackMessage = msg
        )
        showNativeToastIfNeeded(msg)
    }

    fun resetAllConfig() {
        val sbDefaults = StatusBarConfig()
        val sysDefaults = SystemModulesConfig()
        prefs.moduleEnabled = true
        prefs.debugLogEnabled = false
        prefs.saveStatusBarConfig(sbDefaults)
        prefs.saveSystemConfig(sysDefaults)
        SafeModeFuse.updatePolicy(
            isEnabled = sysDefaults.engineering.safeModeFuseEnabled,
            maxFailures = sysDefaults.engineering.safeModeFuseThreshold
        )
        SafeModeFuse.reset()
        LauncherIconHelper.setHidden(getApplication(), false)
        val msg = "全部模块配置已恢复默认值"
        localState.value = localState.value.copy(
            moduleEnabled = true,
            debugLogEnabled = false,
            statusBar = sbDefaults,
            system = sysDefaults,
            pendingRestartScope = null,
            feedbackMessage = msg
        )
        showNativeToastIfNeeded(msg)
    }

    fun exportBackupToUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val res = BackupAndRestoreHelper.exportToUri(ctx, prefs, uri)
        val msg = res.fold(
            onSuccess = { count -> "配置导出成功（共 $count 项）" },
            onFailure = { e -> "导出失败：${e.message}" }
        )
        notifyFeedback(msg)
    }

    fun importBackupFromUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val res = BackupAndRestoreHelper.importFromUri(ctx, prefs, uri)
        val msg = res.fold(
            onSuccess = { count ->
                val sb = prefs.readStatusBarConfig()
                val loadedSys = prefs.readSystemConfig()
                LauncherIconHelper.setHidden(ctx, loadedSys.engineering.hideLauncherIcon)
                val sys = loadedSys.copy(
                    engineering = loadedSys.engineering.copy(
                        hideLauncherIcon = LauncherIconHelper.isHidden(ctx)
                    )
                )
                SafeModeFuse.updatePolicy(
                    isEnabled = sys.engineering.safeModeFuseEnabled,
                    maxFailures = sys.engineering.safeModeFuseThreshold
                )
                localState.value = localState.value.copy(
                    uiStyle = prefs.uiStyle,
                    themeMode = prefs.themeMode,
                    predictiveBackEnabled = prefs.predictiveBackEnabled,
                    statusBar = sb,
                    system = sys,
                    moduleEnabled = prefs.moduleEnabled,
                    debugLogEnabled = prefs.debugLogEnabled
                )
                "配置恢复成功（共 $count 项），请重启对应作用域"
            },
            onFailure = { e -> "恢复失败：${e.message}" }
        )
        notifyFeedback(msg)
    }

    fun importRemoteFileFromUri(targetFileName: String, uri: Uri, maxBytes: Int = 8 * 1024 * 1024) {
        val ctx = getApplication<Application>()
        val resultMsg = runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching "无法读取文件"
            if (bytes.isEmpty()) return@runCatching "文件为空"
            if (bytes.size > maxBytes) return@runCatching "文件过大"
            val ok = HyperGoApp.writeRemoteFile(targetFileName, bytes)
            if (ok) "导入成功（${bytes.size / 1024} KB）" else "框架未绑定，暂未写入"
        }.getOrElse { "导入失败" }
        notifyFeedback(resultMsg)
    }

    fun refreshFramework() {
        HyperGoApp.refreshFrameworkStatus()
    }

    fun refreshRootManagerStatus() {
        val ctx = getApplication<Application>()
        localState.value = localState.value.copy(
            installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx)
        )
    }

    fun dismissRootAuthPrompt() {
        if (localState.value.needsRootAuthPrompt) {
            localState.value = localState.value.copy(needsRootAuthPrompt = false)
        }
    }

    fun openInstalledRootManager() {
        val ctx = getApplication<Application>()
        val launched = RootRestartHelper.openRootManager(ctx)
        localState.value = localState.value.copy(needsRootAuthPrompt = false)
        if (!launched) {
            notifyFeedback(
                message = "未能直接打开 Root 管理器，请手动打开 SukiSU Ultra / KernelSU / Magisk 授予权限",
                longDuration = true
            )
        }
    }

    fun dismissPendingScopeRestart() {
        if (localState.value.pendingRestartScope != null) {
            localState.value = localState.value.copy(pendingRestartScope = null)
        }
    }

    fun applyPendingScopeRestart(relaunch: Boolean = false) {
        val scope = localState.value.pendingRestartScope ?: return
        val activePage = localState.value.activeSubPage
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val result = when {
                scope.second == "应用商店与安装器" -> RootRestartHelper.restart(RestartTarget.APP_INSTALL_STORE)
                scope.first == "com.miui.securitycenter" && activePage == HyperGoSubPage.ANTIFRAUD_TELEMETRY ->
                    RootRestartHelper.restart(RestartTarget.SECURITY_SERVICES)
                scope.first == "com.android.fileexplorer" && activePage == HyperGoSubPage.STORAGE_FILES ->
                    RootRestartHelper.restart(RestartTarget.SETTINGS_STORAGE)
                scope.first == "com.android.providers.downloads.ui" -> {
                    RootRestartHelper.restartSinglePackage("com.android.providers.downloads")
                    RootRestartHelper.forceStopAndRelaunch(ctx, "com.android.providers.downloads.ui", relaunch = relaunch)
                }
                scope.first == "com.xiaomi.subscreencenter" -> {
                    RootRestartHelper.restartSinglePackage("com.miui.personalassistant")
                    RootRestartHelper.restartSinglePackage("com.xiaomi.subscreencenter")
                }
                scope.first == "miui.systemui.plugin" || scope.first == "com.android.systemui" -> {
                    RootRestartHelper.restartSinglePackage("com.miui.notification")
                    RootRestartHelper.restartSinglePackage("miui.systemui.plugin")
                    RootRestartHelper.restart(RestartTarget.SYSTEM_UI)
                }
                scope.first == "com.xiaomi.aicr" -> {
                    listOf(
                        "com.miui.contentcatcher",
                        "com.xiaomi.aiservice",
                        "com.miui.voiceassist",
                        "com.miui.voicetrigger",
                        "com.miui.contentextension"
                    ).forEach { pkg ->
                        RootRestartHelper.restartSinglePackage(pkg)
                    }
                    RootRestartHelper.restartSinglePackage("com.xiaomi.aicr")
                }
                scope.first == "com.xiaomi.bluetooth" -> {
                    RootRestartHelper.restartSinglePackage("com.miui.audiomonitor")
                    RootRestartHelper.restartSinglePackage("com.xiaomi.bluetooth")
                }
                scope.first == "com.miui.carlink" ->
                    RootRestartHelper.restartSinglePackage("com.miui.carlink")
                scope.first == "com.milink.service" -> {
                    listOf(
                        "com.xiaomi.mirror",
                        "com.xiaomi.phone",
                        "com.xiaomi.mis"
                    ).forEach { pkg ->
                        RootRestartHelper.restartSinglePackage(pkg)
                    }
                    RootRestartHelper.restartSinglePackage("com.milink.service")
                }
                scope.first == "com.android.intentresolver" -> {
                    RootRestartHelper.restartSinglePackage("com.android.quicksearchbox")
                    RootRestartHelper.restartSinglePackage("com.android.intentresolver")
                }
                scope.first == "com.miui.tsmclient" -> {
                    RootRestartHelper.restartSinglePackage("com.xiaomi.simactivate.service")
                    RootRestartHelper.restartSinglePackage("com.miui.tsmclient")
                }
                scope.first == "com.android.mms" -> {
                    RootRestartHelper.restartSinglePackage("com.android.contacts")
                    RootRestartHelper.forceStopAndRelaunch(ctx, "com.android.mms", relaunch = relaunch)
                }
                scope.first == "com.xiaomi.barrage" -> {
                    listOf(
                        "com.duokan.phone.remotecontroller",
                        "com.miui.backup",
                        "com.miui.huanji",
                        "com.miui.cloudservice",
                        "com.miui.passwords",
                        "com.fido.asm",
                        "com.miui.phrase"
                    ).forEach { pkg ->
                        RootRestartHelper.restartSinglePackage(pkg)
                    }
                    RootRestartHelper.restartSinglePackage("com.xiaomi.barrage")
                }
                scope.first == "com.miui.home" -> {
                    RootRestartHelper.restart(RestartTarget.SYSTEM_UI)
                    RootRestartHelper.restartSinglePackage("com.miui.home")
                }
                scope.first == "com.android.incallui" -> {
                    RootRestartHelper.restartSinglePackage("com.miui.audiomonitor")
                    RootRestartHelper.restartSinglePackage("com.android.incallui")
                }
                scope.first == "com.miui.securitycenter" -> {
                    RootRestartHelper.restartSinglePackage("com.miui.securityadd")
                    RootRestartHelper.forceStopAndRelaunch(ctx, "com.miui.securitycenter", relaunch = relaunch)
                }
                else -> RootRestartHelper.forceStopAndRelaunch(ctx, scope.first, relaunch = relaunch)
            }
            if (result.success) {
                val feedback = if (scope.first == "com.miui.home") {
                    "已重开${scope.second}（日常开关 2 秒热生效；HyperOS 4 零 DEX 桌面由 hyos_spawner 预加载原生库，更新模块 APK 后需软重启生效）"
                } else {
                    "已重开${scope.second}，新配置已生效"
                }
                localState.value = localState.value.copy(
                    pendingRestartScope = null,
                    feedbackMessage = feedback
                )
                showNativeToastIfNeeded(feedback)
                return@launch
            } else if (result.isRootDenied) {
                localState.value = localState.value.copy(
                    installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx),
                    needsRootAuthPrompt = true,
                    feedbackMessage = result.message
                )
            } else {
                localState.value = localState.value.copy(feedbackMessage = result.message)
            }
            showNativeToastIfNeeded(result.message)
        }
    }

    fun restartSubScreenScope() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            RootRestartHelper.restartSinglePackage("com.miui.personalassistant")
            val result = RootRestartHelper.restartSinglePackage("com.xiaomi.subscreencenter")
            if (result.success) {
                val curPending = localState.value.pendingRestartScope
                val nextPending = if (curPending?.first == "com.xiaomi.subscreencenter") null else curPending
                localState.value = localState.value.copy(
                    pendingRestartScope = nextPending,
                    feedbackMessage = "已重开妙享背屏中心与智能助理组件"
                )
            } else if (result.isRootDenied) {
                localState.value = localState.value.copy(
                    installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx),
                    needsRootAuthPrompt = true,
                    feedbackMessage = result.message
                )
            } else {
                localState.value = localState.value.copy(feedbackMessage = result.message)
            }
            showNativeToastIfNeeded(result.message)
        }
    }

    fun requestMissingScopes(missing: List<String>) {
        HyperGoApp.requestMissingScopes(missing) { _, msg ->
            notifyFeedback(msg)
        }
    }

    fun triggerHotReload() {
        HyperGoApp.triggerHotReloadTargets { msg ->
            notifyFeedback(msg)
        }
    }

    fun restartTarget(target: RestartTarget) {
        val ctx = getApplication<Application>()
        val scopes = uiState.value.framework.scopes
        viewModelScope.launch {
            val result = RootRestartHelper.restart(target, scopes)
            if (result.success) {
                val curPending = localState.value.pendingRestartScope
                val shouldClear = curPending != null && (
                    target == RestartTarget.ALL_SCOPES ||
                        (target == RestartTarget.APP_INSTALL_STORE && curPending.first in setOf(
                            "com.xiaomi.market",
                            "com.miui.packageinstaller",
                            "com.android.updater"
                        )) ||
                        (target == RestartTarget.SECURITY_SERVICES && curPending.first in setOf(
                            "com.miui.securitycenter",
                            "com.miui.powerkeeper"
                        )) ||
                        (target == RestartTarget.SETTINGS_STORAGE && curPending.first in setOf(
                            "com.android.settings",
                            "com.android.fileexplorer"
                        ))
                    )
                localState.value = localState.value.copy(
                    pendingRestartScope = if (shouldClear) null else curPending,
                    feedbackMessage = result.message
                )
            } else if (result.isRootDenied) {
                localState.value = localState.value.copy(
                    installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx),
                    needsRootAuthPrompt = true,
                    feedbackMessage = result.message
                )
            } else {
                localState.value = localState.value.copy(feedbackMessage = result.message)
            }
            showNativeToastIfNeeded(result.message)
        }
    }

    fun restartSingleScope(packageName: String) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val result = RootRestartHelper.restartSinglePackage(packageName)
            if (result.success) {
                val curPending = localState.value.pendingRestartScope
                val trimmedPkg = packageName.trim()
                val nextPending = if (curPending?.first == trimmedPkg) null else curPending
                val feedback = if (trimmedPkg == "com.miui.home") {
                    "${result.message}（HyperOS 4 零 DEX 桌面由 hyos_spawner 预加载原生库，更新模块 APK 后需软重启生效；日常开关 2 秒热生效）"
                } else {
                    result.message
                }
                localState.value = localState.value.copy(
                    pendingRestartScope = nextPending,
                    feedbackMessage = feedback
                )
                showNativeToastIfNeeded(feedback)
                return@launch
            } else if (result.isRootDenied) {
                localState.value = localState.value.copy(
                    installedRootManager = RootRestartHelper.detectInstalledRootManager(ctx),
                    needsRootAuthPrompt = true,
                    feedbackMessage = result.message
                )
            } else {
                localState.value = localState.value.copy(feedbackMessage = result.message)
            }
            showNativeToastIfNeeded(result.message)
        }
    }

    fun refreshWirelessAdbState() {
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                WirelessAdbManager.queryState(appContext)
            }
            _wifiStaticIpState.value = snapshot
            val liveFixedPort = snapshot.persistTcpPort.takeIf { it in 1024..65535 }
                ?: snapshot.serviceTcpPort.takeIf { it in 1024..65535 }
            if (liveFixedPort != null) {
                val curFw = localState.value.system.framework
                if (!curFw.adbFixedTcpPortEnabled || curFw.adbFixedTcpPort != liveFixedPort) {
                    val updated = localState.value.system.copy(
                        framework = curFw.copy(
                            adbFixedTcpPortEnabled = true,
                            adbFixedTcpPort = liveFixedPort
                        )
                    )
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                }
            }
        }
    }

    fun setFixedTcpPortEnabled(
        enabled: Boolean,
        port: Int = localState.value.system.framework.adbFixedTcpPort
    ) {
        if (_wirelessAdbBusy.value) return
        val appContext = getApplication<Application>()
        val clampedPort = port.coerceIn(1024, 65535)
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    if (enabled) {
                        WirelessAdbManager.enableFixedTcpPort(clampedPort)
                    } else {
                        WirelessAdbManager.disableFixedTcpPort()
                    }
                }
                if (res.success) {
                    val updated = localState.value.system.let { cur ->
                        cur.copy(
                            framework = cur.framework.copy(
                                adbFixedTcpPortEnabled = enabled,
                                adbFixedTcpPort = clampedPort
                            )
                        )
                    }
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                    val latest = withContext(Dispatchers.IO) {
                        WirelessAdbManager.queryState(appContext)
                    }
                    _wifiStaticIpState.value = latest
                } else if (res.message.contains("Root")) {
                    localState.value = localState.value.copy(
                        installedRootManager = RootRestartHelper.detectInstalledRootManager(appContext),
                        needsRootAuthPrompt = true
                    )
                }
                notifyFeedback(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun updateFixedTcpPortNumber(port: Int) {
        if (port !in 1024..65535) {
            notifyFeedback("端口号必须在 1024 至 65535 之间")
            return
        }
        val curFw = localState.value.system.framework
        val updated = localState.value.system.copy(
            framework = curFw.copy(adbFixedTcpPort = port)
        )
        prefs.saveSystemConfig(updated)
        localState.value = localState.value.copy(system = updated)
        if (curFw.adbFixedTcpPortEnabled) {
            setFixedTcpPortEnabled(enabled = true, port = port)
        } else {
            notifyFeedback("已将自定义固定端口设为 $port（开启固定无线调试端口后立即生效）")
        }
    }

    fun applyCurrentWifiStaticIp(targetIp: String, disableRandomMac: Boolean = true) {
        if (_wirelessAdbBusy.value) return
        val appContext = getApplication<Application>()
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.applyStaticIp(appContext, targetIp, disableRandomMac)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(appContext)
                }
                _wifiStaticIpState.value = latest
                notifyFeedback(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun restoreCurrentWifiDhcp() {
        if (_wirelessAdbBusy.value) return
        val appContext = getApplication<Application>()
        _wirelessAdbBusy.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.restoreDhcp(appContext)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(appContext)
                }
                _wifiStaticIpState.value = latest
                notifyFeedback(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            val snapshot = DiagnosticTools.collectLogs()
            val prefMap = HyperGoApp.readAllRemotePrefsSnapshot()
                .ifEmpty { prefs.readAllLocalPrefsSnapshot() }
            val probeCmd = "if grep -q '^tripped=1' /data/user_de/0/com.miui.home/cache/hypergo_native_fuse 2>/dev/null; then echo '__FUSE_TRIPPED__'; fi; grep -E '^(cfg_source|binder_status|patch_status)=' /data/user_de/0/com.miui.home/cache/hypergo_native_probe.log 2>/dev/null | tr '\\n' ' '"
            val probeRes = DiagnosticTools.runRootCommand(probeCmd)
            val rawOut = probeRes.output.trim()
            val fuseTripped = rawOut.contains("__FUSE_TRIPPED__")
            val lastLine = rawOut.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() && it != "__FUSE_TRIPPED__" }
            val probeSummary = when {
                !probeRes.exitCode.equals(0) && rawOut.isBlank() -> "需授予 Root 权限后读取"
                lastLine != null -> lastLine.take(64)
                else -> "尚未触发（开启零 DEX 桌面引擎并重开桌面后生成）"
            }
            localState.value = localState.value.copy(
                diagnosticLogs = snapshot,
                prefsSnapshot = prefMap,
                nativeHomeFuseTripped = fuseTripped,
                nativeHomeProbeStatus = probeSummary
            )
        }
    }

    fun clearNativeHomeFuse() {
        viewModelScope.launch {
            val res = DiagnosticTools.runRootCommand(
                "rm -f /data/user_de/0/com.miui.home/cache/hypergo_native_fuse"
            )
            val msg = if (res.exitCode == 0) {
                "已清理桌面 Native 熔断哨兵文件"
            } else {
                "清理失败（请确认已授予 Root 权限）"
            }
            notifyFeedback(msg)
            refreshDiagnostics()
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            val ok = DiagnosticTools.clearLogcat()
            notifyFeedback(if (ok) "已清空系统日志" else "清空日志失败（需要 Root）")
            refreshDiagnostics()
        }
    }

    fun clearReflectCaches() {
        ReflectHelper.clearCaches()
        SafeModeFuse.reset()
        notifyFeedback("已清理反射缓存并重置熔断计数")
        refreshDiagnostics()
    }

    fun rebuildDexKitCache() {
        val nextEpoch = localState.value.system.engineering.dexKitCacheEpoch + 1
        updateSystem {
            it.copy(
                engineering = it.engineering.copy(
                    dexKitCacheEnabled = true,
                    dexKitCacheEpoch = nextEpoch
                )
            )
        }
        notifyFeedback("已递增缓存代次至 Epoch #$nextEpoch，各混淆宿主下次冷启动将自动重建缓存")
        refreshDiagnostics()
    }

    fun runDiagnosticTerminalCommand(command: String) {
        viewModelScope.launch {
            localState.value = localState.value.copy(terminalOutput = "执行中...")
            val res = DiagnosticTools.runRootCommand(command)
            val formatted = buildString {
                appendLine("$ $command")
                appendLine("[exit=${res.exitCode}]")
                append(res.output.ifBlank { "(无输出)" })
            }
            localState.value = localState.value.copy(terminalOutput = formatted)
        }
    }

    fun buildDiagnosticReportText(): String {
        val state = uiState.value
        return DiagnosticTools.buildDiagnosticReport(
            framework = state.framework,
            logs = state.diagnosticLogs?.moduleLogs.orEmpty(),
            activeStatusBarGroups = state.statusBar.activeFeatureCount()
        )
    }

    private fun detectChangedScope(
        prev: SystemModulesConfig,
        next: SystemModulesConfig,
        activeSubPage: HyperGoSubPage?
    ): Pair<String, String>? {
        if (prev == next) return null
        return when {
            prev.market != next.market -> "com.xiaomi.market" to "应用商店"
            prev.packageInstaller != next.packageInstaller -> "com.miui.packageinstaller" to "应用包管理组件"
            prev.updater != next.updater -> "com.android.updater" to "系统更新"
            prev.downloads != next.downloads -> "com.android.providers.downloads.ui" to "下载管理"
            prev.browser != next.browser -> "com.android.browser" to "小米浏览器"
            prev.themeManager != next.themeManager -> "com.android.thememanager" to "主题壁纸"
            prev.subScreen != next.subScreen -> "com.xiaomi.subscreencenter" to "妙享背屏与负一屏"
            prev.island4 != next.island4 -> "miui.systemui.plugin" to "超级岛与界面组件"
            prev.notifCc != next.notifCc -> "com.android.systemui" to "系统界面与控制中心"
            prev.hyperAi != next.hyperAi -> "com.xiaomi.aicr" to "澎湃 AI 与传送门"
            prev.connectAudio != next.connectAudio -> {
                when {
                    activeSubPage == HyperGoSubPage.TELECOM ||
                        prev.connectAudio.voipUnlockAllAppsRecording != next.connectAudio.voipUnlockAllAppsRecording ->
                        "com.android.incallui" to "通话与录音服务"
                    prev.connectAudio.carWithUnlockAllApps != next.connectAudio.carWithUnlockAllApps ||
                        prev.connectAudio.carWithBypassModelAndCloud != next.connectAudio.carWithBypassModelAndCloud ||
                        prev.connectAudio.carWithUnlockResAndFps != next.connectAudio.carWithUnlockResAndFps ->
                        "com.miui.carlink" to "CarWith 车载互联"
                    prev.connectAudio.hcUnlockAppleWatchNotifFilter != next.connectAudio.hcUnlockAppleWatchNotifFilter ||
                        prev.connectAudio.hcUnlockMirrorCastAndClipboard != next.connectAudio.hcUnlockMirrorCastAndClipboard ||
                        prev.connectAudio.hcBlockLeboJunkFiles != next.connectAudio.hcBlockLeboJunkFiles ||
                        prev.connectAudio.hcEnhanceAppleRelayAndAiSummary != next.connectAudio.hcEnhanceAppleRelayAndAiSummary ->
                        "com.milink.service" to "跨端互联服务"
                    else -> "com.xiaomi.bluetooth" to "蓝牙与音频服务"
                }
            }
            prev.shareSearchNfc != next.shareSearchNfc -> {
                if (activeSubPage == HyperGoSubPage.NFC_ROAMING ||
                    prev.shareSearchNfc.nfcScreenOffDetect != next.shareSearchNfc.nfcScreenOffDetect ||
                    prev.shareSearchNfc.nfcDisableTapSound != next.shareSearchNfc.nfcDisableTapSound ||
                    prev.shareSearchNfc.tsmAutoToggleNfc != next.shareSearchNfc.tsmAutoToggleNfc ||
                    prev.shareSearchNfc.blockSim2RoamActivate != next.shareSearchNfc.blockSim2RoamActivate
                ) {
                    "com.miui.tsmclient" to "智能卡与漫游服务"
                } else {
                    "com.android.intentresolver" to "分享面板与全局搜索"
                }
            }
            prev.commModem != next.commModem -> {
                if (prev.commModem.mmsBlockAdsAndButtons != next.commModem.mmsBlockAdsAndButtons ||
                    prev.commModem.mmsAutoCopyOtp != next.commModem.mmsAutoCopyOtp ||
                    prev.commModem.mmsDisableFraudTips != next.commModem.mmsDisableFraudTips ||
                    prev.commModem.contactsBlockAds != next.commModem.contactsBlockAds
                ) {
                    "com.android.mms" to "短信与通讯录"
                } else {
                    null
                }
            }
            prev.utilitiesIme != next.utilitiesIme -> "com.xiaomi.barrage" to "实用系统组件"
            prev.telecom != next.telecom -> "com.android.incallui" to "通话与录音服务"
            prev.gestureNav != next.gestureNav -> "com.miui.home" to "系统桌面与导航"
            prev.security != next.security -> {
                if (activeSubPage == HyperGoSubPage.ANTIFRAUD_TELEMETRY ||
                    prev.security.blockXsofFraudDb != next.security.blockXsofFraudDb ||
                    prev.security.blockXsofSensorMonitor != next.security.blockXsofSensorMonitor ||
                    prev.security.denyXsofExternalQuery != next.security.denyXsofExternalQuery ||
                    prev.security.blockPayAndAntiFraudMonitor != next.security.blockPayAndAntiFraudMonitor ||
                    prev.security.blockGuardApkUpload != next.security.blockGuardApkUpload ||
                    prev.security.blockGuardPushAndRootReport != next.security.blockGuardPushAndRootReport ||
                    prev.security.blockJoyoseCloudControl != next.security.blockJoyoseCloudControl ||
                    prev.security.blockMiTrustDeviceStatus != next.security.blockMiTrustDeviceStatus ||
                    prev.security.blockMiuiAnalytics != next.security.blockMiuiAnalytics
                ) {
                    "com.miui.securitycenter" to "手机管家与安全组件"
                } else {
                    "com.miui.securitycenter" to "手机管家"
                }
            }
            prev.settingsStorage != next.settingsStorage -> {
                if (prev.settingsStorage.unlockAndroidDataStorage != next.settingsStorage.unlockAndroidDataStorage ||
                    prev.settingsStorage.fileExplorerSingleLineFolder != next.settingsStorage.fileExplorerSingleLineFolder ||
                    prev.settingsStorage.bypassPhotoPicker != next.settingsStorage.bypassPhotoPicker
                ) {
                    "com.android.fileexplorer" to "文件管理与存储"
                } else {
                    "com.android.settings" to "系统设置"
                }
            }
            prev.framework.disableThermalKillAndLimit != next.framework.disableThermalKillAndLimit ->
                "com.miui.powerkeeper" to "电量与性能"
            prev.framework.adbWifiKeepAlive != next.framework.adbWifiKeepAlive ->
                "com.android.settings" to "系统设置"
            else -> null
        }
    }
}
