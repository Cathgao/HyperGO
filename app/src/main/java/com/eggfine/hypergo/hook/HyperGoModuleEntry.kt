package com.eggfine.hypergo.hook

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookRouter
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.ai.AiServiceHookStrategy
import com.eggfine.hypergo.hook.rules.ai.AicrHookStrategy
import com.eggfine.hypergo.hook.rules.ai.ContentCatcherHookStrategy
import com.eggfine.hypergo.hook.rules.ai.VoiceAssistHookStrategy
import com.eggfine.hypergo.hook.rules.browser.BrowserHookStrategy
import com.eggfine.hypergo.hook.rules.comm.ContactsHookStrategy
import com.eggfine.hypergo.hook.rules.comm.MmsHookStrategy
import com.eggfine.hypergo.hook.rules.comm.PhoneModemHookStrategy
import com.eggfine.hypergo.hook.rules.connect.AudioMonitorVoipHookStrategy
import com.eggfine.hypergo.hook.rules.connect.BluetoothExtensionHookStrategy
import com.eggfine.hypergo.hook.rules.connect.CarWithHookStrategy
import com.eggfine.hypergo.hook.rules.connect.HyperPhoneRelayHookStrategy
import com.eggfine.hypergo.hook.rules.connect.MiLinkAppleHookStrategy
import com.eggfine.hypergo.hook.rules.connect.MirrorConnectHookStrategy
import com.eggfine.hypergo.hook.rules.connect.XiaomiMisConnectStrategy
import com.eggfine.hypergo.hook.rules.downloads.DownloadProviderHookStrategy
import com.eggfine.hypergo.hook.rules.downloads.DownloadUiHookStrategy
import com.eggfine.hypergo.hook.rules.ecosystem.ContentExtensionHookStrategy
import com.eggfine.hypergo.hook.rules.ecosystem.NfcHookStrategy
import com.eggfine.hypergo.hook.rules.ecosystem.SimActivateBlockStrategy
import com.eggfine.hypergo.hook.rules.ecosystem.TsmClientHookStrategy
import com.eggfine.hypergo.hook.rules.ecosystem.VoiceTriggerHookStrategy
import com.eggfine.hypergo.hook.rules.framework.CorePatchAndInstallStrategy
import com.eggfine.hypergo.hook.rules.framework.DisplaySecurityAndPerfStrategy
import com.eggfine.hypergo.hook.rules.framework.FreeformWindowStrategy
import com.eggfine.hypergo.hook.rules.framework.PowerKeeperHookStrategy
import com.eggfine.hypergo.hook.rules.framework.SettingsWirelessAdbHookStrategy
import com.eggfine.hypergo.hook.rules.framework.WirelessAdbKeepAliveStrategy
import com.eggfine.hypergo.hook.rules.gesture.GestureAndNavHookStrategy
import com.eggfine.hypergo.hook.rules.gesture.GestureBarLiftStrategy
import com.eggfine.hypergo.hook.rules.gesture.SmallScreenStrategy
import com.eggfine.hypergo.hook.rules.home.HomeNativeConfigBridgeStrategy
import com.eggfine.hypergo.hook.rules.home.HomeRecentsHookStrategy
import com.eggfine.hypergo.hook.rules.island.MiuiNotificationFocusStrategy
import com.eggfine.hypergo.hook.rules.island.PluginIslandAndFlashlightStrategy
import com.eggfine.hypergo.hook.rules.island.SystemUiLiveUpdatesStrategy
import com.eggfine.hypergo.hook.rules.market.MarketHookStrategy
import com.eggfine.hypergo.hook.rules.misc.BackupHookStrategy
import com.eggfine.hypergo.hook.rules.misc.BarrageHookStrategy
import com.eggfine.hypergo.hook.rules.misc.CloudServiceHookStrategy
import com.eggfine.hypergo.hook.rules.misc.HuanjiHookStrategy
import com.eggfine.hypergo.hook.rules.misc.MiFidoPasskeyHookStrategy
import com.eggfine.hypergo.hook.rules.misc.PasswordsHookStrategy
import com.eggfine.hypergo.hook.rules.misc.PhraseHookStrategy
import com.eggfine.hypergo.hook.rules.misc.RemoteControllerHookStrategy
import com.eggfine.hypergo.hook.rules.misc.SystemImeOptimizationStrategy
import com.eggfine.hypergo.hook.rules.packageinstaller.PackageInstallerHookStrategy
import com.eggfine.hypergo.hook.rules.search.IntentResolverShareStrategy
import com.eggfine.hypergo.hook.rules.search.QuickSearchEngineStrategy
import com.eggfine.hypergo.hook.rules.security.GuardProviderHookStrategy
import com.eggfine.hypergo.hook.rules.security.JoyoseCloudControlStrategy
import com.eggfine.hypergo.hook.rules.security.MiTrustServiceHookStrategy
import com.eggfine.hypergo.hook.rules.security.MiuiAnalyticsHookStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityAddToolboxStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterCleanAndPowerStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterHookStrategy
import com.eggfine.hypergo.hook.rules.settings.ChannelNotificationStrategy
import com.eggfine.hypergo.hook.rules.settings.MyDevicePageStrategy
import com.eggfine.hypergo.hook.rules.settings.SettingsHookStrategy
import com.eggfine.hypergo.hook.rules.storage.ExternalStorageHookStrategy
import com.eggfine.hypergo.hook.rules.storage.FileExplorerHookStrategy
import com.eggfine.hypergo.hook.rules.storage.PhotoPickerHookStrategy
import com.eggfine.hypergo.hook.rules.subscreen.PersonalAssistantSubScreenStrategy
import com.eggfine.hypergo.hook.rules.subscreen.SubScreenCenterHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.notifcc.PluginControlCenterStrategy
import com.eggfine.hypergo.hook.rules.systemui.notifcc.SystemUiNotifAndCcStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.BatteryHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.CellularTypeAndVisibilityStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ClockHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarRowLayoutStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.DualRowStatusBarStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.DynamicIslandAndToastStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.IconTunerAndOrderStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.LeftAndCompoundIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NetworkSpeedHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.FusedIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLinesStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationMaxNumberStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.RegionSamplingStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StackedMobileIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarGestureStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemIconExtras
import com.eggfine.hypergo.hook.rules.systemui.statusbar.WifiIconHookStrategy
import com.eggfine.hypergo.hook.rules.telecom.InCallUiHookStrategy
import com.eggfine.hypergo.hook.rules.telecom.TelecomHookStrategy
import com.eggfine.hypergo.hook.rules.theme.ThemeManagerHookStrategy
import com.eggfine.hypergo.hook.rules.theme.VideoWallpaperLoopStrategy
import com.eggfine.hypergo.hook.rules.updater.UpdaterHookStrategy
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Modern libxposed API 102 module entry point declared in META-INF/xposed/java_init.list.
 * Routes both normal app scopes (`onPackageReady`) and `system_server` (`onSystemServerStarting`),
 * and supports opt-in API 102 Hot Reload for non-critical app targets.
 */
class HyperGoModuleEntry : XposedModule() {

    @Volatile
    private var loadedProcess: String? = null

    private val configStore by lazy { HookConfigStore(this) }

    private val router = HookRouter(
        strategies = listOf(
            // SystemUI Status Bar
            ClockHookStrategy(),
            StatusBarRowLayoutStrategy(),
            SystemIconExtras.Strategy(),
            CellularTypeAndVisibilityStrategy(),
            StackedMobileIconStrategy(),
            WifiIconHookStrategy(),
            BatteryHookStrategy(),
            NetworkSpeedHookStrategy(),
            IconTunerAndOrderStrategy(),
            LeftAndCompoundIconStrategy(),
            DualRowStatusBarStrategy(),
            NotificationMaxNumberStrategy(),
            NotificationLinesStrategy(),
            FusedIconStrategy(),
            StatusBarGestureStrategy(),
            RegionSamplingStrategy(),
            DynamicIslandAndToastStrategy(),
            // Android 17 Live Updates, Dynamic Island 4.0, Notif/CC & Lockscreen Flashlight
            SystemUiLiveUpdatesStrategy(),
            MiuiNotificationFocusStrategy(),
            PluginIslandAndFlashlightStrategy(),
            SystemUiNotifAndCcStrategy(),
            PluginControlCenterStrategy(),
            // SubScreen Rear Display & Personal Assistant
            SubScreenCenterHookStrategy(),
            PersonalAssistantSubScreenStrategy(),
            // Bluetooth, VoIP AudioMonitor, CarWith 4.0 & HyperConnect 4.0
            BluetoothExtensionHookStrategy(),
            AudioMonitorVoipHookStrategy(),
            CarWithHookStrategy(),
            MiLinkAppleHookStrategy(),
            MirrorConnectHookStrategy(),
            HyperPhoneRelayHookStrategy(),
            XiaomiMisConnectStrategy(),
            // SystemUI Gesture, Navigation & Home Recents (+ Zero-DEX Native Bridge)
            GestureAndNavHookStrategy(),
            GestureBarLiftStrategy(),
            SmallScreenStrategy(),
            HomeRecentsHookStrategy(),
            HomeNativeConfigBridgeStrategy(),
            // HyperAI Open (AICR, AiService, ContentCatcher, VoiceAssist) & Ecosystem
            AicrHookStrategy(),
            AiServiceHookStrategy(),
            ContentCatcherHookStrategy(),
            VoiceAssistHookStrategy(),
            VoiceTriggerHookStrategy(),
            ContentExtensionHookStrategy(),
            // App Install, Store, Updater, Downloads, Browser & Theme
            PackageInstallerHookStrategy(),
            MarketHookStrategy(),
            UpdaterHookStrategy(),
            DownloadProviderHookStrategy(),
            DownloadUiHookStrategy(),
            BrowserHookStrategy(),
            ThemeManagerHookStrategy(),
            VideoWallpaperLoopStrategy(),
            // Telecom, InCallUI, Messaging, Contacts, Modem & NFC/SIM
            InCallUiHookStrategy(),
            TelecomHookStrategy(),
            MmsHookStrategy(),
            ContactsHookStrategy(),
            PhoneModemHookStrategy(),
            NfcHookStrategy(),
            TsmClientHookStrategy(),
            SimActivateBlockStrategy(),
            // Cloud Control, Anti-Fraud, Security Center, SecurityAdd & Telemetry
            SecurityCenterHookStrategy(),
            SecurityCenterCleanAndPowerStrategy(),
            SecurityAddToolboxStrategy(),
            GuardProviderHookStrategy(),
            JoyoseCloudControlStrategy(),
            MiTrustServiceHookStrategy(),
            MiuiAnalyticsHookStrategy(),
            // System Framework, Wireless ADB Keep-Alive, PowerKeeper & IME Full-Screen Bar
            CorePatchAndInstallStrategy(),
            DisplaySecurityAndPerfStrategy(),
            FreeformWindowStrategy(),
            WirelessAdbKeepAliveStrategy(),
            PowerKeeperHookStrategy(),
            SystemImeOptimizationStrategy(),
            // Settings, Storage, Share/Search & System Utilities
            SettingsHookStrategy(),
            MyDevicePageStrategy(),
            ChannelNotificationStrategy(),
            SettingsWirelessAdbHookStrategy(),
            ExternalStorageHookStrategy(),
            FileExplorerHookStrategy(),
            PhotoPickerHookStrategy(),
            IntentResolverShareStrategy(),
            QuickSearchEngineStrategy(),
            RemoteControllerHookStrategy(),
            BarrageHookStrategy(),
            BackupHookStrategy(),
            HuanjiHookStrategy(),
            CloudServiceHookStrategy(),
            PasswordsHookStrategy(),
            MiFidoPasskeyHookStrategy(),
            PhraseHookStrategy()
        )
    )

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        loadedProcess = param.processName
        configStore.init()
        HookLogger.info(
            this,
            "module_loaded",
            "process=${param.processName} api=${getApiVersion()} framework=${getFrameworkName()} enabled=${configStore.moduleEnabled}"
        )
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        loadedProcess = "system_server"
        router.dispatchSystemServerStarting(
            module = this,
            classLoader = param.classLoader,
            config = configStore
        )
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        configStore.init()
        val apkPath = if (loadedProcess == "system_server" || param.packageName == "android") {
            null
        } else {
            runCatching { param.applicationInfo.sourceDir }.getOrNull()
        }
        router.dispatchPackageReady(
            module = this,
            packageName = param.packageName,
            processName = loadedProcess,
            classLoader = param.classLoader,
            config = configStore,
            apkPath = apkPath
        )
    }

    override fun onHotReloading(param: XposedModuleInterface.HotReloadingParam): Boolean {
        val proc = loadedProcess
        // Protect SystemUI & system_server from hot-reloading active view/handler references
        if (proc == "com.android.systemui" || proc == "system_server" || proc == "android") {
            return false
        }
        if (!configStore.system.engineering.enableHotReload) {
            return false
        }
        configStore.release()
        router.clearAll()
        ReflectHelper.clearCaches()
        DexKitCacheManager.clearInMemoryCache()
        param.setSavedInstanceState(proc ?: "")
        HookLogger.info(this, "hot_reloading", "process=$proc accepted=true")
        return true
    }

    override fun onHotReloaded(param: XposedModuleInterface.HotReloadedParam) {
        val prevProcess = param.getSavedInstanceState() as? String
        loadedProcess = prevProcess?.takeIf { it.isNotBlank() }
        for (handle in param.getOldHookHandles()) {
            runCatching { handle.unhook() }
        }
        configStore.init()
        HookLogger.info(this, "hot_reloaded", "process=$loadedProcess oldHandlesCleared=true")
    }
}
