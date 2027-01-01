package com.eggfine.hypergo.hook

import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.SystemBridge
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
import com.eggfine.hypergo.hook.rules.framework.AliveAodStrategy
import com.eggfine.hypergo.hook.rules.framework.AliveFreezeStrategy
import com.eggfine.hypergo.hook.rules.framework.AliveKeyguardStrategy
import com.eggfine.hypergo.hook.rules.framework.AppRefreshRateStrategy
import com.eggfine.hypergo.hook.rules.framework.CorePatchAndInstallStrategy
import com.eggfine.hypergo.hook.rules.framework.DisplaySecurityAndPerfStrategy
import com.eggfine.hypergo.hook.rules.framework.FlymeToneStrategy
import com.eggfine.hypergo.hook.rules.framework.FreeformWindowStrategy
import com.eggfine.hypergo.hook.rules.framework.LightLaunchStrategy
import com.eggfine.hypergo.hook.rules.framework.LockWallpaperStrategy
import com.eggfine.hypergo.hook.rules.framework.PowerKeeperHookStrategy
import com.eggfine.hypergo.hook.rules.framework.SettingsWirelessAdbHookStrategy
import com.eggfine.hypergo.hook.rules.framework.TextMenuStrategy
import com.eggfine.hypergo.hook.rules.framework.WirelessAdbKeepAliveStrategy
import com.eggfine.hypergo.hook.rules.gesture.AiKeyStrategy
import com.eggfine.hypergo.hook.rules.gesture.BarTouches
import com.eggfine.hypergo.hook.rules.gesture.FlymeGestureStrategy
import com.eggfine.hypergo.hook.rules.gesture.FlymeWindowSidebarStrategy
import com.eggfine.hypergo.hook.rules.gesture.FlymeWindowSystemStrategy
import com.eggfine.hypergo.hook.rules.gesture.FlymeWindowSystemUiStrategy
import com.eggfine.hypergo.hook.rules.gesture.GestureAndNavHookStrategy
import com.eggfine.hypergo.hook.rules.gesture.GestureBarLiftStrategy
import com.eggfine.hypergo.hook.rules.gesture.KeyActionsStrategy
import com.eggfine.hypergo.hook.rules.gesture.SmallScreenStrategy
import com.eggfine.hypergo.hook.rules.gesture.TouchedWindow
import com.eggfine.hypergo.hook.rules.home.AppIconNameStrategy
import com.eggfine.hypergo.hook.rules.home.HomeNativeConfigBridgeStrategy
import com.eggfine.hypergo.hook.rules.home.HomeRecentsHookStrategy
import com.eggfine.hypergo.hook.rules.home.ShareAppStrategy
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
import com.eggfine.hypergo.hook.rules.misc.ScreenshotStatusBarStrategy
import com.eggfine.hypergo.hook.rules.misc.SystemImeOptimizationStrategy
import com.eggfine.hypergo.hook.rules.packageinstaller.PackageInstallerHookStrategy
import com.eggfine.hypergo.hook.rules.search.IntentResolverShareStrategy
import com.eggfine.hypergo.hook.rules.search.QuickSearchEngineStrategy
import com.eggfine.hypergo.hook.rules.security.GuardProviderHookStrategy
import com.eggfine.hypergo.hook.rules.security.JoyoseCloudControlStrategy
import com.eggfine.hypergo.hook.rules.security.MiTrustServiceHookStrategy
import com.eggfine.hypergo.hook.rules.security.MiuiAnalyticsHookStrategy
import com.eggfine.hypergo.hook.rules.security.PowerRankingStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityAddToolboxStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterCleanAndPowerStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterHookStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterNetworkAssistantStrategy
import com.eggfine.hypergo.hook.rules.settings.ChannelNotificationStrategy
import com.eggfine.hypergo.hook.rules.settings.MyDevicePageStrategy
import com.eggfine.hypergo.hook.rules.settings.SettingsHookStrategy
import com.eggfine.hypergo.hook.rules.storage.ExternalStorageHookStrategy
import com.eggfine.hypergo.hook.rules.storage.FileExplorerHookStrategy
import com.eggfine.hypergo.hook.rules.storage.PhotoPickerHookStrategy
import com.eggfine.hypergo.hook.rules.subscreen.PersonalAssistantSubScreenStrategy
import com.eggfine.hypergo.hook.rules.subscreen.SubScreenCenterHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.LockKeypadStrategy
import com.eggfine.hypergo.hook.rules.systemui.LockSlideStrategy
import com.eggfine.hypergo.hook.rules.systemui.ToneClockStrategy
import com.eggfine.hypergo.hook.rules.systemui.media.MediaCardStrategy
import com.eggfine.hypergo.hook.rules.systemui.notifcc.CellularDetailFiveGStrategy
import com.eggfine.hypergo.hook.rules.systemui.notifcc.PluginControlCenterStrategy
import com.eggfine.hypergo.hook.rules.systemui.notifcc.SystemUiNotifAndCcStrategy
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeCardsStrategy
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeWallpaperStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.BatteryHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.CellularTypeAndVisibilityStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ClockHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.DualRowStatusBarStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.DynamicIslandAndToastStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.FusedIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.IconTunerAndOrderStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.LeftAndCompoundIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NetworkSpeedHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationGlyphStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLinesStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationMaxNumberStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.RealSignalLevelStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.RegionSamplingStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StackedMobileIconStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarGestureStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarMarginsStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarRowLayoutStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemIconExtras
import com.eggfine.hypergo.hook.rules.systemui.statusbar.WifiIconHookStrategy
import com.eggfine.hypergo.hook.rules.telecom.InCallUiHookStrategy
import com.eggfine.hypergo.hook.rules.telecom.FlymeRingStrategy
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import com.eggfine.hypergo.hook.rules.telecom.TelecomHookStrategy
import com.eggfine.hypergo.hook.rules.theme.AliveHomeColorsStrategy
import com.eggfine.hypergo.hook.rules.theme.FlymeIconsStrategy
import com.eggfine.hypergo.hook.rules.theme.ThemeKeepStrategy
import com.eggfine.hypergo.hook.rules.theme.ThemeManagerHookStrategy
import com.eggfine.hypergo.hook.rules.theme.VideoWallpaperLoopStrategy
import com.eggfine.hypergo.hook.rules.updater.UpdaterHookStrategy

/** Every strategy by the package it works in. They are only made where they are needed: most apps have a single one. */
internal object HookRegistry {
    /** Those of `system_server`. The bridge comes first, as others answer calls through it. */
    fun system(): List<HookStrategy> = listOf(
        SystemBridge.Strategy(),
        KeyActionsStrategy(),
        BarTouches.Strategy(),
        TouchedWindow.Strategy(),
        AiKeyStrategy(),
        HomeNativeConfigBridgeStrategy(),
        ShareAppStrategy(),
        AppIconNameStrategy(),
        ThemeKeepStrategy(),
        CorePatchAndInstallStrategy(),
        DisplaySecurityAndPerfStrategy(),
        AppRefreshRateStrategy(),
        FreeformWindowStrategy(),
        LightLaunchStrategy(),
        FlymeWindowSystemStrategy(),
        TextMenuStrategy(),
        AliveKeyguardStrategy(),
        AliveFreezeStrategy(),
        LockWallpaperStrategy(),
        FlymeIconsStrategy(),
        RingBridge.Strategy(),
        FlymeToneStrategy(),
        WirelessAdbKeepAliveStrategy(),
        SystemImeOptimizationStrategy()
    )

    fun of(packageName: String): List<HookStrategy> = when (packageName) {
        "com.android.systemui" -> systemUi()
        "com.android.browser" -> listOf(BrowserHookStrategy())
        "com.android.contacts" -> listOf(ContactsHookStrategy())
        "com.android.externalstorage" -> listOf(ExternalStorageHookStrategy())
        "com.android.fileexplorer" -> listOf(FileExplorerHookStrategy())
        "com.android.incallui" -> listOf(InCallUiHookStrategy())
        "com.android.intentresolver" -> listOf(IntentResolverShareStrategy())
        "com.android.mms" -> listOf(MmsHookStrategy())
        "com.android.nfc" -> listOf(NfcHookStrategy())
        "com.android.phone" -> listOf(PhoneModemHookStrategy())
        "com.android.photopicker" -> listOf(PhotoPickerHookStrategy())
        "com.android.providers.downloads" -> listOf(DownloadProviderHookStrategy())
        "com.android.providers.downloads.ui" -> listOf(DownloadUiHookStrategy())
        "com.android.quicksearchbox" -> listOf(QuickSearchEngineStrategy())
        "com.android.server.telecom" -> listOf(TelecomHookStrategy(), FlymeRingStrategy())
        "com.android.settings" -> listOf(
            SettingsHookStrategy(),
            MyDevicePageStrategy(),
            ChannelNotificationStrategy(),
            SettingsWirelessAdbHookStrategy()
        )
        "com.android.thememanager" -> listOf(ThemeManagerHookStrategy())
        "com.android.updater" -> listOf(UpdaterHookStrategy())
        "com.duokan.phone.remotecontroller" -> listOf(RemoteControllerHookStrategy())
        "com.fido.asm" -> listOf(MiFidoPasskeyHookStrategy())
        "com.milink.service" -> listOf(MiLinkAppleHookStrategy())
        "com.miui.analytics" -> listOf(MiuiAnalyticsHookStrategy())
        "com.miui.audiomonitor" -> listOf(AudioMonitorVoipHookStrategy())
        "com.miui.backup" -> listOf(BackupHookStrategy())
        "com.miui.carlink" -> listOf(CarWithHookStrategy())
        "com.miui.cloudservice" -> listOf(CloudServiceHookStrategy())
        "com.miui.contentcatcher" -> listOf(ContentCatcherHookStrategy())
        "com.miui.contentextension" -> listOf(ContentExtensionHookStrategy())
        "com.miui.guardprovider" -> listOf(GuardProviderHookStrategy())
        "com.miui.home" -> listOf(HomeRecentsHookStrategy())
        "com.miui.huanji" -> listOf(HuanjiHookStrategy())
        "com.miui.miwallpaper" -> listOf(
            VideoWallpaperLoopStrategy(),
            AliveHomeColorsStrategy()
        )
        "com.miui.notification" -> listOf(MiuiNotificationFocusStrategy())
        "com.miui.packageinstaller" -> listOf(PackageInstallerHookStrategy())
        "com.miui.passwords" -> listOf(PasswordsHookStrategy())
        "com.miui.personalassistant" -> listOf(PersonalAssistantSubScreenStrategy())
        "com.miui.phrase" -> listOf(PhraseHookStrategy())
        "com.miui.powerkeeper" -> listOf(PowerKeeperHookStrategy())
        "com.miui.screenshot" -> listOf(ScreenshotStatusBarStrategy())
        "com.miui.securityadd" -> listOf(SecurityAddToolboxStrategy())
        "com.miui.securitycenter" -> listOf(
            SecurityCenterHookStrategy(),
            SecurityCenterCleanAndPowerStrategy(),
            PowerRankingStrategy(),
            SecurityCenterNetworkAssistantStrategy(),
            FlymeWindowSidebarStrategy()
        )
        "com.miui.tsmclient" -> listOf(TsmClientHookStrategy())
        "com.miui.voiceassist" -> listOf(VoiceAssistHookStrategy())
        "com.miui.voicetrigger" -> listOf(VoiceTriggerHookStrategy())
        "com.xiaomi.aicr" -> listOf(AicrHookStrategy())
        "com.xiaomi.aiservice" -> listOf(AiServiceHookStrategy())
        "com.xiaomi.barrage" -> listOf(BarrageHookStrategy())
        "com.xiaomi.bluetooth" -> listOf(BluetoothExtensionHookStrategy())
        "com.xiaomi.joyose" -> listOf(JoyoseCloudControlStrategy())
        "com.xiaomi.market" -> listOf(MarketHookStrategy())
        "com.xiaomi.mirror" -> listOf(MirrorConnectHookStrategy())
        "com.xiaomi.mis" -> listOf(XiaomiMisConnectStrategy())
        "com.xiaomi.phone" -> listOf(HyperPhoneRelayHookStrategy())
        "com.xiaomi.simactivate.service" -> listOf(SimActivateBlockStrategy())
        "com.xiaomi.subscreencenter" -> listOf(SubScreenCenterHookStrategy())
        "com.xiaomi.trustservice" -> listOf(MiTrustServiceHookStrategy())
        "miui.systemui.plugin" -> listOf(
            PluginIslandAndFlashlightStrategy(),
            PluginControlCenterStrategy()
        )
        else -> emptyList()
    }

    private fun systemUi(): List<HookStrategy> {
        val statusBarGestures = StatusBarGestureStrategy()
        return listOf(
            ClockHookStrategy(),
            ToneClockStrategy(),
            LockKeypadStrategy(),
            LockSlideStrategy(),
            StatusBarRowLayoutStrategy(),
            StatusBarMarginsStrategy(),
            SystemIconExtras.Strategy(),
            CellularTypeAndVisibilityStrategy(),
            RealSignalLevelStrategy(),
            StackedMobileIconStrategy(),
            WifiIconHookStrategy(),
            BatteryHookStrategy(),
            NetworkSpeedHookStrategy(),
            IconTunerAndOrderStrategy(),
            LeftAndCompoundIconStrategy(),
            DualRowStatusBarStrategy(),
            NotificationMaxNumberStrategy(),
            NotificationLinesStrategy(),
            NotificationGlyphStrategy(),
            ShadeWallpaperStrategy(),
            ShadeCardsStrategy(),
            FusedIconStrategy(),
            statusBarGestures,
            RegionSamplingStrategy(),
            DynamicIslandAndToastStrategy(),
            SystemUiLiveUpdatesStrategy(),
            SystemUiNotifAndCcStrategy(),
            MediaCardStrategy(),
            CellularDetailFiveGStrategy(),
            GestureAndNavHookStrategy(statusBarGestures::perform),
            GestureBarLiftStrategy(),
            SmallScreenStrategy(),
            FlymeGestureStrategy(),
            FlymeWindowSystemUiStrategy(),
            AliveAodStrategy()
        )
    }
}
