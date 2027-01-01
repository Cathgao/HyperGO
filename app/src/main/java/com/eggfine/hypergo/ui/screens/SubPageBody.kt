package com.eggfine.hypergo.ui.screens

import com.eggfine.hypergo.hook.rules.systemui.statusbar.ShadeClockLayout
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarRowLayoutStrategy
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.PageNotice
import com.eggfine.hypergo.ui.designsystem.PageProblem
import com.eggfine.hypergo.ui.designsystem.LocalPageNotices
import com.eggfine.hypergo.ui.designsystem.LocalRowNotes
import com.eggfine.hypergo.ui.designsystem.LocalRowRules
import com.eggfine.hypergo.ui.designsystem.mostUrgent
import com.eggfine.hypergo.ui.catalog.SettingRules
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.apps
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Color as AndroidColor
import android.content.ClipData
import android.content.res.Resources
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.HyperGoViewModel
import com.eggfine.hypergo.ui.screens.engineering.AdvancedToolsPage
import com.eggfine.hypergo.ui.screens.engineering.FullLogPage
import com.eggfine.hypergo.ui.screens.engineering.RunRecordPage
import com.eggfine.hypergo.ui.screens.engineering.appName
import com.eggfine.hypergo.ui.screens.engineering.ScopeAndHotReloadPage
import com.eggfine.hypergo.ui.screens.modules.ControlCenterLayoutPage
import com.eggfine.hypergo.ui.screens.modules.SmallScreenPage
import com.eggfine.hypergo.ui.screens.modules.AdsPage
import com.eggfine.hypergo.ui.screens.modules.AntiFraudPage
import com.eggfine.hypergo.ui.screens.modules.AppStorePage
import com.eggfine.hypergo.ui.screens.modules.AiKeyPage
import com.eggfine.hypergo.ui.screens.modules.BackGesturePage
import com.eggfine.hypergo.ui.screens.modules.BackgroundAndPerformancePage
import com.eggfine.hypergo.ui.screens.modules.BluetoothHeadsetsPage
import com.eggfine.hypergo.ui.screens.modules.BrowserAndDownloadsPage
import com.eggfine.hypergo.ui.screens.modules.CallsAndMessagesPage
import com.eggfine.hypergo.ui.screens.modules.CarWithPage
import com.eggfine.hypergo.ui.screens.modules.DisplayAndSoundPage
import com.eggfine.hypergo.ui.screens.modules.FilesAndBackupPage
import com.eggfine.hypergo.ui.screens.modules.FloatingWindowsPage
import com.eggfine.hypergo.ui.screens.modules.FlymePage
import com.eggfine.hypergo.ui.screens.modules.FontWorkshopPage
import com.eggfine.hypergo.ui.screens.modules.MyDevicePage
import com.eggfine.hypergo.ui.screens.modules.GestureBarPage
import com.eggfine.hypergo.ui.screens.modules.HomeIconsPage
import com.eggfine.hypergo.ui.screens.modules.HyperAiPage
import com.eggfine.hypergo.ui.screens.modules.HyperConnectPage
import com.eggfine.hypergo.ui.screens.modules.HyperIslandPage
import com.eggfine.hypergo.ui.screens.modules.InstallRestrictionsPage
import com.eggfine.hypergo.ui.screens.modules.KeyboardPage
import com.eggfine.hypergo.ui.screens.modules.LockAndClipboardPage
import com.eggfine.hypergo.ui.screens.modules.NotificationsAndControlCenterPage
import com.eggfine.hypergo.ui.screens.modules.PackageInstallerPage
import com.eggfine.hypergo.ui.screens.modules.PermissionsAndSecurityAppPage
import com.eggfine.hypergo.ui.screens.modules.RearDisplayPage
import com.eggfine.hypergo.ui.screens.modules.RecentsAndAppVaultPage
import com.eggfine.hypergo.ui.screens.modules.ShareAndSearchPage
import com.eggfine.hypergo.ui.screens.modules.SimAndNfcPage
import com.eggfine.hypergo.ui.screens.modules.SystemSettingsPage
import com.eggfine.hypergo.ui.screens.modules.SystemUpdatePage
import com.eggfine.hypergo.ui.screens.modules.ThemesPage
import com.eggfine.hypergo.ui.screens.modules.WirelessDebuggingPage
import com.eggfine.hypergo.ui.screens.statusbar.BatteryInfoPage
import com.eggfine.hypergo.ui.screens.statusbar.BatteryPage
import com.eggfine.hypergo.ui.screens.statusbar.ClockPage
import com.eggfine.hypergo.ui.screens.statusbar.DualRowPage
import com.eggfine.hypergo.ui.screens.statusbar.FusedIconPage
import com.eggfine.hypergo.ui.screens.statusbar.IconArrangementPage
import com.eggfine.hypergo.ui.screens.statusbar.IconVisibilityPage
import com.eggfine.hypergo.ui.screens.statusbar.MobileSignalPage
import com.eggfine.hypergo.ui.screens.statusbar.NetworkSpeedPage
import com.eggfine.hypergo.ui.screens.statusbar.NetworkTypePage
import com.eggfine.hypergo.ui.screens.statusbar.StackedSignalPage
import com.eggfine.hypergo.ui.screens.statusbar.StatusBarFontPage
import com.eggfine.hypergo.ui.screens.statusbar.StatusBarLayoutPage
import com.eggfine.hypergo.ui.screens.statusbar.TapGesturesPage
import com.eggfine.hypergo.ui.screens.statusbar.WifiIconPage
import com.eggfine.hypergo.ui.share.ImportSettingsPage
import com.eggfine.hypergo.ui.share.ShareSettingsPage
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

/** Opens the row with that title on its page. */
internal val LocalOpenSetting = staticCompositionLocalOf<(HyperGoSubPage, Int) -> Unit> { { _, _ -> } }

@Composable
internal fun SubPageBody(
    subPage: HyperGoSubPage,
    state: HyperGoUiState,
    innerPadding: PaddingValues,
    contentModifier: Modifier,
    viewModel: HyperGoViewModel,
    requestFileImport: (String, Array<String>) -> Unit
) {
    val resources = LocalResources.current
    val rules = remember(subPage, state.config, resources) {
        SettingRules.noticesOn(subPage, state.config).filter { (rule, rows) -> rule.isAboutPage(rows) }.map { (rule) ->
            PageNotice(
                title = resources.getString(rule.effect.labelRes),
                text = rule.notice(resources, state.config),
                buttonText = resources.getString(R.string.rule_open),
                onClick = { viewModel.openSetting(rule.owner) }
            )
        }
    }
    val problem = mostUrgent(
        listOfNotNull(notInstalledNotice(subPage, state), notSelectedNotice(subPage, state, viewModel), notWorkingNotice(subPage, state, viewModel))
    )
    val notices = listOfNotNull(problem) + rules
    CompositionLocalProvider(
        LocalPageNotices provides notices,
        LocalRowNotes provides notInstalledRows(subPage, state),
        LocalRowRules provides rememberRowRules(subPage, state.config, viewModel::openSetting),
        LocalOpenSetting provides { page, title -> SettingCatalog.findChanged(page, title, state.config)?.let(viewModel::openSetting) }
    ) {
        PageBody(subPage, state, innerPadding, contentModifier, viewModel, requestFileImport)
    }
}

@Composable
private fun notInstalledNotice(page: HyperGoSubPage, state: HyperGoUiState): PageNotice? {
    if (state.unavailable(page) != R.string.not_installed) return null
    val apps = remember(page) { SettingCatalog.onPage(page).flatMap { it.apps }.distinct() }
    return PageNotice(
        title = stringResource(R.string.not_installed_app, namesOfMissing(apps, LocalResources.current)),
        text = stringResource(R.string.not_installed_page),
        problem = PageProblem.NOT_INSTALLED
    )
}

/** Where a page works in several apps, only the rows of those that are missing say so. */
@Composable
private fun notInstalledRows(page: HyperGoSubPage, state: HyperGoUiState): Map<HighlightedRow, String> {
    val resources = LocalResources.current
    return remember(page, state.installedApps, resources) {
        if (state.unavailable(page) != null) return@remember emptyMap()
        SettingCatalog.onPage(page).filterNot(state::isInstalled).associate { entry ->
            HighlightedRow(entry.title(resources), entry.groupRes) to
                resources.getString(R.string.not_installed_app, namesOfMissing(entry.apps, resources))
        }
    }
}

/** The phone cannot tell the name of an app that it does not have. */
private fun namesOfMissing(apps: Collection<String>, resources: Resources): String =
    SystemModuleCatalog.declaredScopes.filter { it.first in apps }.joinToString(resources.getString(R.string.list_separator)) { resources.getString(it.second) }

@Composable
private fun notSelectedNotice(page: HyperGoSubPage, state: HyperGoUiState, viewModel: HyperGoViewModel): PageNotice? {
    val apps = remember(page, state.config, state.installedApps, state.framework, state.moduleEnabled) { state.appsToSelect(page) }
    if (apps.isEmpty()) return null
    return PageNotice(
        title = stringResource(R.string.page_scope_missing),
        text = stringResource(R.string.page_scope_missing_summary, apps.map { appName(it) }.joinToString(stringResource(R.string.list_separator))),
        buttonText = stringResource(R.string.add_scope),
        problem = PageProblem.NOT_IN_SCOPE,
        onClick = { viewModel.requestMissingScopes(apps) }
    )
}

@Composable
private fun notWorkingNotice(page: HyperGoSubPage, state: HyperGoUiState, viewModel: HyperGoViewModel): PageNotice? {
    if (!state.mayNotWork(page)) return null
    val row = state.runRecord?.problemOn(page)?.let { HighlightedRow(stringResource(it.page.titleRes), R.string.run_attention) }
    return PageNotice(
        title = stringResource(R.string.page_may_not_work),
        buttonText = stringResource(R.string.status_show_reason),
        problem = PageProblem.NOT_WORKING,
        onClick = {
            // What is wrong with a whole app is at the top of the run record.
            if (row == null) viewModel.openSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS)
            else viewModel.openSubPageAt(HyperGoSubPage.DIAGNOSTICS_LOGS, row)
        }
    )
}

@Composable
private fun PageBody(
    subPage: HyperGoSubPage,
    state: HyperGoUiState,
    innerPadding: PaddingValues,
    contentModifier: Modifier,
    viewModel: HyperGoViewModel,
    requestFileImport: (String, Array<String>) -> Unit
) {
    when (subPage) {
        HyperGoSubPage.STATUS_BAR,
        HyperGoSubPage.HOME_GESTURES,
        HyperGoSubPage.AI_DEVICES,
        HyperGoSubPage.APPS,
        HyperGoSubPage.PRIVACY,
        HyperGoSubPage.SYSTEM -> CategoryPage(
            category = HomeCategory.entries.first { it.page == subPage },
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpen = viewModel::openSubPage
        )

        HyperGoSubPage.LAYOUT -> StatusBarLayoutPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.DUAL_ROW -> DualRowPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.FUSED_ICON -> FusedIconPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.ICON_VISIBILITY -> IconVisibilityPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.ICON_ARRANGEMENT -> IconArrangementPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.CLOCK -> ClockPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            shadeClockObstacle = state.hookReports?.remarkOf(StatusBarRowLayoutStrategy.ID)?.let(ShadeClockLayout.Obstacle::of),
            onRefreshReports = viewModel::refreshHookReports,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.FONT -> StatusBarFontPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.MOBILE -> MobileSignalPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.STACKED_SIGNAL -> StackedSignalPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.NETWORK_TYPE -> NetworkTypePage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.WIFI -> WifiIconPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.BATTERY -> BatteryPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.BATTERY_INFO -> BatteryInfoPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.NET_SPEED -> NetworkSpeedPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.TAP_GESTURES -> TapGesturesPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.HYPERISLAND -> HyperIslandPage(
            statusBar = state.statusBar,
            system = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdateStatusBar = viewModel::updateStatusBar,
            onUpdateSystem = viewModel::updateSystem
        )

        HyperGoSubPage.FLYME, HyperGoSubPage.FLYME_MBACK, HyperGoSubPage.FLYME_HOVER,
        HyperGoSubPage.FLYME_INDEX, HyperGoSubPage.FLYME_CORNER, HyperGoSubPage.FLYME_LIGHT,
        HyperGoSubPage.FLYME_WINDOWS, HyperGoSubPage.FLYME_STYLE, HyperGoSubPage.FLYME_ALIVE,
        HyperGoSubPage.FLYME_ALIVE_ALL, HyperGoSubPage.FLYME_ALIVE_AUTO, HyperGoSubPage.FLYME_ICONS, HyperGoSubPage.FLYME_RINGS, HyperGoSubPage.FLYME_TONES,
        HyperGoSubPage.FLYME_TONE_MESSAGE, HyperGoSubPage.FLYME_TONE_MAIL, HyperGoSubPage.FLYME_TONE_CALENDAR, HyperGoSubPage.FLYME_TONE_OTHER,
        HyperGoSubPage.FLYME_SHADE, HyperGoSubPage.FLYME_CC -> FlymePage(
            page = subPage,
            onOpen = viewModel::openSubPage,
            config = state.system,
            statusBar = state.statusBar,
            onUpdateStatusBar = viewModel::updateStatusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.GESTURE_BAR -> GestureBarPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpen = viewModel::openSubPage,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.SMALL_SCREEN -> SmallScreenPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.AI_KEY -> AiKeyPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.BACK_GESTURE -> BackGesturePage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.RECENTS -> RecentsAndAppVaultPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.FLOATING_WINDOWS -> FloatingWindowsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.HOME_ICONS -> HomeIconsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.NOTIF_CONTROL_CENTER -> NotificationsAndControlCenterPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpen = viewModel::openSubPage,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.CC_LAYOUT -> ControlCenterLayoutPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.HYPER_AI -> HyperAiPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.BLUETOOTH_AUDIO -> BluetoothHeadsetsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.HYPER_CONNECT -> HyperConnectPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.CARWITH -> CarWithPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.REAR_DISPLAY -> RearDisplayPage(
            isSupported = HyperGoSubPage.REAR_DISPLAY !in state.unsupportedPages,
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem,
            onRestartRearDisplay = { viewModel.restartScopes(listOf(RestartScope.REAR_DISPLAY)) }
        )

        HyperGoSubPage.INSTALL -> InstallRestrictionsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.PACKAGE_INSTALLER -> PackageInstallerPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.ADS -> AdsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.APP_STORE -> AppStorePage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.UPDATER -> SystemUpdatePage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.BROWSER -> BrowserAndDownloadsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.THEMES -> ThemesPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.FONT_WORKSHOP -> FontWorkshopPage(
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUseInStatusBar = viewModel::useStatusBarFont,
            onMessage = viewModel::showMessage
        )

        HyperGoSubPage.ANTI_FRAUD -> AntiFraudPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.PERMISSIONS -> PermissionsAndSecurityAppPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.LOCK_PRIVACY -> LockAndClipboardPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.DISPLAY_SOUND -> DisplayAndSoundPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.BACKGROUND -> BackgroundAndPerformancePage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.WIRELESS_DEBUGGING -> {
            val wifiStaticIpState by viewModel.wifiStaticIpState.collectAsStateWithLifecycle()
            val wirelessAdbBusy by viewModel.wirelessAdbBusy.collectAsStateWithLifecycle()
            val staticIpResult by viewModel.staticIpResult.collectAsStateWithLifecycle()
            WirelessDebuggingPage(
                config = state.system,
                wifiStaticIpState = wifiStaticIpState,
                wirelessAdbBusy = wirelessAdbBusy,
                staticIpResult = staticIpResult,
                contentPadding = innerPadding,
                modifier = contentModifier,
                onUpdate = viewModel::updateSystem,
                onRefreshWirelessAdb = viewModel::refreshWirelessAdbState,
                onToggleFixedTcpPort = viewModel::setFixedTcpPortEnabled,
                onUpdateFixedTcpPortNumber = viewModel::updateFixedTcpPortNumber,
                onApplyWifiStaticIp = viewModel::applyCurrentWifiStaticIp,
                onRestoreWifiDhcp = viewModel::restoreCurrentWifiDhcp,
                onForgetStaticIpResult = viewModel::forgetStaticIpResult
            )
        }

        HyperGoSubPage.CALLS_MESSAGES -> CallsAndMessagesPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.SIM_NFC -> SimAndNfcPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.KEYBOARD -> KeyboardPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.FILES_BACKUP -> FilesAndBackupPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.SHARE_SEARCH -> ShareAndSearchPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.MY_DEVICE -> MyDevicePage(
            config = state.system,
            lights = state.lights,
            currentRatio = state.statusBar.batteryDetailCurrentRatio,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem,
            onImportImage = viewModel::importMyDeviceImage
        )

        HyperGoSubPage.SYSTEM_SETTINGS -> SystemSettingsPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.SCOPE_HOT_RELOAD -> ScopeAndHotReloadPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdateEngineering = { fn ->
                viewModel.updateSystem { it.copy(engineering = fn(it.engineering)) }
            },
            onRefreshFramework = viewModel::refreshFramework,
            onRequestMissingScopes = viewModel::requestMissingScopes,
            onTriggerHotReload = viewModel::triggerHotReload,
            onRestartSingleScope = viewModel::restartSingleScope
        )

        HyperGoSubPage.DIAGNOSTICS_LOGS -> RunRecordPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpenSubPage = viewModel::openSubPage,
            onDebugLogEnabledChange = viewModel::setDebugLogEnabled,
            onRestartApp = viewModel::restartSingleScope,
            onResume = viewModel::resumeTarget,
            onResumeLauncher = viewModel::clearNativeHomeFuse,
            onShareReport = viewModel::shareReport,
            onSaveReport = viewModel::saveReport
        )

        HyperGoSubPage.FULL_LOG -> FullLogPage(
            log = state.fullLog,
            contentPadding = innerPadding,
            modifier = contentModifier
        )

        HyperGoSubPage.SHARE_SETTINGS -> state.shareDraft?.let { draft ->
            val context = LocalContext.current
            ShareSettingsPage(
                draft = draft,
                contentPadding = innerPadding,
                modifier = contentModifier,
                onChange = viewModel::updateShare,
                onCopy = {
                    viewModel.shareCode()?.let { code ->
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("HyperGO", code))
                        viewModel.showMessage(HyperGoApp.str(R.string.share_code_copied))
                    }
                },
                onShareFile = viewModel::shareAsFile,
                onSharePicture = viewModel::shareAsPicture
            )
        } ?: Unit

        HyperGoSubPage.IMPORT_SETTINGS -> state.importDraft?.let { draft ->
            ImportSettingsPage(
                draft = draft,
                storedLightCount = state.lights.size,
                contentPadding = innerPadding,
                modifier = contentModifier,
                onChange = viewModel::updateImport,
                onImport = viewModel::applyImport
            )
        } ?: Unit

        HyperGoSubPage.ADVANCED_TOOLS -> AdvancedToolsPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdateEngineering = { fn ->
                viewModel.updateSystem { it.copy(engineering = fn(it.engineering)) }
            },
            onRebuildDexKitCache = viewModel::rebuildDexKitCache,
            onClearNativeHomeFuse = viewModel::clearNativeHomeFuse,
            onRunTerminalCommand = viewModel::runDiagnosticTerminalCommand
        )

        HyperGoSubPage.APPEARANCE -> AppearancePage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onThemeSelected = viewModel::setTheme,
            onAppearanceChange = viewModel::setAppearance,
            onFestiveChange = viewModel::setFestiveEnabled,
            onBirthdayChange = viewModel::setBirthday,
            lightActions = LightActions(
                onEdit = viewModel::openLightWorkshop,
                onStore = viewModel::storeLight,
                onDelete = viewModel::deleteLight
            )
        )

        HyperGoSubPage.LIGHT_WORKSHOP -> {
            // Still there while the page slides out after the light was saved.
            state.lightDraft?.let { draft ->
                LightWorkshopPage(
                    draft = draft,
                    contentPadding = innerPadding,
                    modifier = contentModifier,
                    onChange = viewModel::changeLightDraft
                )
            }
            LightWorkshopDialogs(
                draft = state.lightDraft,
                onSave = viewModel::saveLightDraft,
                onDiscard = viewModel::discardLightDraft,
                onStay = viewModel::dismissLightPrompt
            )
        }

        HyperGoSubPage.ANNOUNCEMENTS -> AnnouncementsPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onSeen = viewModel::markAnnouncementsSeen,
            onEnable = { viewModel.setAnnouncementsEnabled(true) }
        )

        HyperGoSubPage.MODIFIED -> ModifiedSettingsPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpen = { entry -> viewModel.openSetting(entry) },
            onRestore = viewModel::restoreSetting
        )
    }
}
