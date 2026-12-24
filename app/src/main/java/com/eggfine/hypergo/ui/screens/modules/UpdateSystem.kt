package com.eggfine.hypergo.ui.screens.modules

import com.eggfine.hypergo.hook.core.BrowserConfig
import com.eggfine.hypergo.hook.core.CommAndModemConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.DownloadsConfig
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.HyperAiConfig
import com.eggfine.hypergo.hook.core.Island4AndFlashlightConfig
import com.eggfine.hypergo.hook.core.MarketConfig
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.PackageInstallerConfig
import com.eggfine.hypergo.hook.core.SecurityAndAntiFraudConfig
import com.eggfine.hypergo.hook.core.SettingsAndStorageConfig
import com.eggfine.hypergo.hook.core.ShareSearchNfcConfig
import com.eggfine.hypergo.hook.core.SubScreenConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.TelecomConfig
import com.eggfine.hypergo.hook.core.ThemeManagerConfig
import com.eggfine.hypergo.hook.core.UpdaterConfig
import com.eggfine.hypergo.hook.core.UtilitiesAndImeConfig

/** Changes the stored configuration; the functions below reach into the part one hooked app reads. */
typealias UpdateSystem = ((SystemModulesConfig) -> SystemModulesConfig) -> Unit

internal fun UpdateSystem.packageInstaller(change: (PackageInstallerConfig) -> PackageInstallerConfig) =
    invoke { it.copy(packageInstaller = change(it.packageInstaller)) }

internal fun UpdateSystem.market(change: (MarketConfig) -> MarketConfig) =
    invoke { it.copy(market = change(it.market)) }

internal fun UpdateSystem.updater(change: (UpdaterConfig) -> UpdaterConfig) =
    invoke { it.copy(updater = change(it.updater)) }

internal fun UpdateSystem.downloads(change: (DownloadsConfig) -> DownloadsConfig) =
    invoke { it.copy(downloads = change(it.downloads)) }

internal fun UpdateSystem.telecom(change: (TelecomConfig) -> TelecomConfig) =
    invoke { it.copy(telecom = change(it.telecom)) }

internal fun UpdateSystem.browser(change: (BrowserConfig) -> BrowserConfig) =
    invoke { it.copy(browser = change(it.browser)) }

internal fun UpdateSystem.themeManager(change: (ThemeManagerConfig) -> ThemeManagerConfig) =
    invoke { it.copy(themeManager = change(it.themeManager)) }

internal fun UpdateSystem.subScreen(change: (SubScreenConfig) -> SubScreenConfig) =
    invoke { it.copy(subScreen = change(it.subScreen)) }

internal fun UpdateSystem.island4(change: (Island4AndFlashlightConfig) -> Island4AndFlashlightConfig) =
    invoke { it.copy(island4 = change(it.island4)) }

internal fun UpdateSystem.notifCc(change: (NotifAndControlCenterConfig) -> NotifAndControlCenterConfig) =
    invoke { it.copy(notifCc = change(it.notifCc)) }

internal fun UpdateSystem.hyperAi(change: (HyperAiConfig) -> HyperAiConfig) =
    invoke { it.copy(hyperAi = change(it.hyperAi)) }

internal fun UpdateSystem.connectAudio(change: (ConnectAndAudioConfig) -> ConnectAndAudioConfig) =
    invoke { it.copy(connectAudio = change(it.connectAudio)) }

internal fun UpdateSystem.shareSearchNfc(change: (ShareSearchNfcConfig) -> ShareSearchNfcConfig) =
    invoke { it.copy(shareSearchNfc = change(it.shareSearchNfc)) }

internal fun UpdateSystem.commModem(change: (CommAndModemConfig) -> CommAndModemConfig) =
    invoke { it.copy(commModem = change(it.commModem)) }

internal fun UpdateSystem.utilitiesIme(change: (UtilitiesAndImeConfig) -> UtilitiesAndImeConfig) =
    invoke { it.copy(utilitiesIme = change(it.utilitiesIme)) }

internal fun UpdateSystem.security(change: (SecurityAndAntiFraudConfig) -> SecurityAndAntiFraudConfig) =
    invoke { it.copy(security = change(it.security)) }

internal fun UpdateSystem.framework(change: (FrameworkCoreConfig) -> FrameworkCoreConfig) =
    invoke { it.copy(framework = change(it.framework)) }

internal fun UpdateSystem.gestureNav(change: (GestureNavConfig) -> GestureNavConfig) =
    invoke { it.copy(gestureNav = change(it.gestureNav)) }

internal fun UpdateSystem.oneHanded(change: (OneHandedConfig) -> OneHandedConfig) =
    this { it.copy(oneHanded = change(it.oneHanded)) }

internal fun UpdateSystem.settingsStorage(change: (SettingsAndStorageConfig) -> SettingsAndStorageConfig) =
    invoke { it.copy(settingsStorage = change(it.settingsStorage)) }
