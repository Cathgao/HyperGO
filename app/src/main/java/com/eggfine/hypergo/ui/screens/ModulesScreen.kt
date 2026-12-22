package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoLinkedSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSearchBar
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSystemIcons
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.search.SearchableFeature

@Composable
fun ModulesScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onSearchQueryChange: (String) -> Unit,
    onRefreshFramework: () -> Unit,
    onRequestMissingScopes: () -> Unit = {},
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageAt: (HyperGoSubPage, String) -> Unit,
    onRebootPhone: () -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val sb = state.statusBar
    val sys = state.system
    val fw = state.framework
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val isDark = LocalIsDarkTheme.current
    val focusManager = LocalFocusManager.current

    // Frameless HyperOS 4 semantic linear icon colors (zero solid fill blocks)
    val cClock = if (isDark) Color(0xFF5C9DFF) else Color(0xFF3482FF)
    val cMobile = if (isDark) Color(0xFF40C4FF) else Color(0xFF00B0FF)
    val cSignal = if (isDark) Color(0xFF7C92FF) else Color(0xFF536DFE)
    val cWifi = if (isDark) Color(0xFF5C9DFF) else Color(0xFF2979FF)
    val cBattery = if (isDark) Color(0xFF3DDC84) else Color(0xFF18B96B)
    val cNetSpeed = if (isDark) Color(0xFF26D7BE) else Color(0xFF00BFA5)
    val cIconTuner = if (isDark) Color(0xFF9E7BFF) else Color(0xFF7C4DFF)
    val cLeftCompound = if (isDark) Color(0xFF6C84FF) else Color(0xFF3D5AFE)
    val cIsland = if (isDark) Color(0xFFBA68C8) else Color(0xFF8E24AA)
    val cIsland4 = if (isDark) Color(0xFFFFD54F) else Color(0xFFF59E0B)

    val cNotifCc = if (isDark) Color(0xFF5C9DFF) else Color(0xFF2979FF)
    val cGestureNav = if (isDark) Color(0xFF4DD0E1) else Color(0xFF00ACC1)
    val cSubScreen = if (isDark) Color(0xFFCE93D8) else Color(0xFF9C27B0)

    val cHyperAi = if (isDark) Color(0xFF9E7BFF) else Color(0xFF651FFF)
    val cBtAudio = if (isDark) Color(0xFF4FC3F7) else Color(0xFF0288D1)
    val cCarWith = if (isDark) Color(0xFF4CE08A) else Color(0xFF10B981)
    val cHyperConnect = if (isDark) Color(0xFF64B5F6) else Color(0xFF1E88E5)

    val cInstaller = if (isDark) Color(0xFFFFB74D) else Color(0xFFFF9100)
    val cMarket = if (isDark) Color(0xFFFF9E40) else Color(0xFFFF6D00)
    val cUpdater = if (isDark) Color(0xFF5C9DFF) else Color(0xFF2979FF)
    val cDownloads = if (isDark) Color(0xFF4FC3F7) else Color(0xFF0288D1)
    val cBrowser = if (isDark) Color(0xFF4DD0E1) else Color(0xFF0097A7)
    val cTheme = if (isDark) Color(0xFFF06292) else Color(0xFFE91E63)

    val cTelecom = if (isDark) Color(0xFF4CE08A) else Color(0xFF10B981)
    val cCommModem = if (isDark) Color(0xFF4FC3F7) else Color(0xFF039BE5)
    val cModemNet = if (isDark) Color(0xFF7C92FF) else Color(0xFF3949AB)
    val cAntiFraud = if (isDark) Color(0xFFFF6E6E) else Color(0xFFF44336)
    val cSecCenter = if (isDark) Color(0xFF4CE08A) else Color(0xFF00C853)

    val cCorePatch = if (isDark) Color(0xFF9E7BFF) else Color(0xFF7C4DFF)
    val cDisplaySec = if (isDark) Color(0xFF8C9EFF) else Color(0xFF5C6BC0)
    val cBgThermal = if (isDark) Color(0xFFFF9E80) else Color(0xFFFF7043)
    val cSettings = if (isDark) Color(0xFF5C9DFF) else Color(0xFF3482FF)
    val cStorage = if (isDark) Color(0xFFFFD54F) else Color(0xFFFFB300)
    val cShareSearch = if (isDark) Color(0xFF4DD0E1) else Color(0xFF0097A7)
    val cNfcRoam = if (isDark) Color(0xFFFFB74D) else Color(0xFFFB8C00)
    val cUtilitiesIme = if (isDark) Color(0xFF80CBC4) else Color(0xFF00897B)

    val cScopeReload = if (isDark) Color(0xFF5C9DFF) else Color(0xFF3482FF)
    val cDiagnostics = if (isDark) Color(0xFF4DB6AC) else Color(0xFF009688)

    var searchExpanded by remember { mutableStateOf(state.searchQuery.isNotEmpty()) }
    LaunchedEffect(state.searchQuery) {
        if (state.searchQuery.isNotEmpty() && !searchExpanded) {
            searchExpanded = true
        }
    }

    val resources = LocalResources.current
    val searchResults = remember(state.searchQuery, resources) {
        FeatureSearchIndex.search(state.searchQuery, resources)
    }

    val totalScopes = SystemModuleCatalog.declaredScopes.size
    val missingScopeCount = remember(fw.scopes) {
        val activeSet = fw.scopes.toSet()
        SystemModuleCatalog.declaredScopes.map { it.first }.count { pkg ->
            if (pkg == "system") {
                !activeSet.contains("system") && !activeSet.contains("android")
            } else {
                !activeSet.contains(pkg)
            }
        }
    }
    val readyScopeCount = (totalScopes - missingScopeCount).coerceIn(0, totalScopes)

    /** An entry of the home page; shows how many settings on [page] are in use. */
    @Composable
    fun PageEntry(
        icon: ImageVector,
        tint: Color,
        page: HyperGoSubPage,
        onOpen: (HyperGoSubPage) -> Unit = onOpenSubPage
    ) {
        val active = state.activeCounts[page] ?: 0
        HyperGoNavEntryItem(
            icon = icon,
            title = stringResource(page.titleRes),
            iconTint = tint,
            trailingText = if (active > 0) stringResource(R.string.active_count, active) else null,
            accentTrailing = true,
            onClick = { onOpen(page) }
        )
    }

    @Composable
    fun SearchResultsContent(
        query: String,
        results: List<SearchableFeature>,
        onJump: (HyperGoSubPage, String) -> Unit
    ) {
        if (results.isEmpty()) {
            HyperGoSectionTitle(stringResource(R.string.search_results))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.search_no_results, query.trim()),
                    summary = stringResource(R.string.search_no_results_summary)
                )
            }
        } else {
            HyperGoSectionTitle(stringResource(R.string.search_results_count, results.size))
            HyperGoCard {
                results.forEachIndexed { idx, item ->
                    if (idx > 0) HyperGoDivider()
                    val itemTitle = item.title(resources)
                    val itemGroup = stringResource(item.groupLabelRes)
                    val getSbBool = item.getStatusBarBool
                    val setSbBool = item.setStatusBarBool
                    val getSysBool = item.getSystemBool
                    val setSysBool = item.setSystemBool
                    when {
                        getSbBool != null && setSbBool != null -> {
                            HyperGoLinkedSwitchItem(
                                title = itemTitle,
                                summary = itemGroup,
                                checked = getSbBool(sb),
                                onCheckedChange = { checked ->
                                    onUpdateStatusBar { setSbBool(it, checked) }
                                },
                                onOpen = { onJump(item.targetPage, itemTitle) }
                            )
                        }

                        getSysBool != null && setSysBool != null -> {
                            HyperGoLinkedSwitchItem(
                                title = itemTitle,
                                summary = itemGroup,
                                checked = getSysBool(sys),
                                onCheckedChange = { checked ->
                                    onUpdateSystem { setSysBool(it, checked) }
                                },
                                onOpen = { onJump(item.targetPage, itemTitle) }
                            )
                        }

                        else -> {
                            HyperGoActionItem(
                                title = itemTitle,
                                summary = itemGroup,
                                trailingText = stringResource(R.string.open),
                                onClick = { onJump(item.targetPage, itemTitle) }
                            )
                        }
                    }
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item(key = "search_bar") {
            HyperGoSearchBar(
                query = state.searchQuery,
                placeholder = stringResource(R.string.search_placeholder),
                onQueryChange = onSearchQueryChange,
                expanded = searchExpanded,
                onExpandedChange = { next ->
                    searchExpanded = next
                    if (!next && state.searchQuery.isNotEmpty()) {
                        onSearchQueryChange("")
                    }
                },
                expandedContent = {
                    if (state.searchQuery.isBlank()) {
                        val quickJump: (HyperGoSubPage) -> Unit = { targetPage ->
                            searchExpanded = false
                            focusManager.clearFocus()
                            onOpenSubPage(targetPage)
                        }
                        HyperGoSectionTitle(stringResource(R.string.shortcuts))
                        HyperGoCard {
                            PageEntry(HyperGoSystemIcons.SubScreenRear, cSubScreen, HyperGoSubPage.SUB_SCREEN, quickJump)
                            PageEntry(HyperGoSystemIcons.FlashlightIsland, cIsland4, HyperGoSubPage.ISLAND4_FLASHLIGHT, quickJump)
                            PageEntry(HyperGoSystemIcons.PhoneCall, cTelecom, HyperGoSubPage.TELECOM, quickJump)
                            PageEntry(HyperGoSystemIcons.SparkleAi, cHyperAi, HyperGoSubPage.HYPER_AI, quickJump)
                            PageEntry(HyperGoSystemIcons.DualSignal, cSignal, HyperGoSubPage.STACKED_SIGNAL, quickJump)
                        }
                    } else {
                        SearchResultsContent(
                            query = state.searchQuery,
                            results = searchResults,
                            onJump = { page, title ->
                                focusManager.clearFocus()
                                onOpenSubPageAt(page, title)
                            }
                        )
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
        }

        if (isMiuix) {
            if (searchExpanded) {
                return@LazyColumn
            }
        } else if (state.searchQuery.isNotBlank()) {
            item(key = "native_search_results") {
                SearchResultsContent(
                    query = state.searchQuery,
                    results = searchResults,
                    onJump = { page, title ->
                        focusManager.clearFocus()
                        onOpenSubPageAt(page, title)
                    }
                )
            }
            return@LazyColumn
        }

        if (state.moduleEnabled && state.frameworkChecked && !fw.isBound) {
            item(key = "setup_guide") {
                SetupGuide(onCheckAgain = onRefreshFramework, onRebootPhone = onRebootPhone)
            }
        }

        // Native Miuix framework status card
        item(key = "framework_status") {
            HyperGoCard {
                if (!state.moduleEnabled || fw.isBound || !state.frameworkChecked) {
                    val connecting = state.moduleEnabled && !fw.isBound
                    HyperGoActionItem(
                        title = when {
                            !state.moduleEnabled -> stringResource(R.string.hypergo_is_paused)
                            connecting -> stringResource(R.string.connecting_to_framework)
                            else -> stringResource(R.string.framework_api_active, fw.frameworkName.ifBlank { "LSPosed" }, fw.apiVersion)
                        },
                        summary = when {
                            !state.moduleEnabled -> stringResource(R.string.turn_module_back_on_in_settings)
                            connecting || missingScopeCount == 0 -> null
                            else -> stringResource(R.string.tap_add_missing_recommended_hyperos_4, missingScopeCount)
                        },
                        trailingText = when {
                            connecting -> null
                            !fw.isBound -> stringResource(R.string.framework_unbound)
                            missingScopeCount > 0 -> stringResource(R.string.scopes_add_missing, readyScopeCount, totalScopes)
                            else -> stringResource(R.string.scopes_ratio, readyScopeCount, totalScopes)
                        },
                        onClick = if (fw.isBound && missingScopeCount > 0) onRequestMissingScopes else onRefreshFramework
                    )
                    HyperGoDivider()
                }
                HyperGoActionItem(
                    title = if (state.modifiedSettings.isEmpty()) {
                        stringResource(R.string.modified_empty)
                    } else {
                        stringResource(R.string.modified_count, state.modifiedSettings.size)
                    },
                    summary = if (state.modifiedSettings.isEmpty()) null else stringResource(R.string.modified_summary),
                    trailingText = if (state.modifiedSettings.isEmpty()) null else stringResource(R.string.view),
                    onClick = if (state.modifiedSettings.isEmpty()) null else ({ onOpenSubPage(HyperGoSubPage.MODIFIED) })
                )
            }
        }

        // 1. 状态栏与超级岛 (11 entries)
        item(key = "group_statusbar_island") {
            HyperGoSectionTitle(stringResource(R.string.status_bar_and_hyperisland))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.StatusBarRow, cIconTuner, HyperGoSubPage.STATUSBAR_ROW)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.Clock, cClock, HyperGoSubPage.CLOCK_FONT)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.Cellular5G, cMobile, HyperGoSubPage.MOBILE)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.DualSignal, cSignal, HyperGoSubPage.STACKED_SIGNAL)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.Wifi, cWifi, HyperGoSubPage.WIFI)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.Battery, cBattery, HyperGoSubPage.BATTERY)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.NetSpeed, cNetSpeed, HyperGoSubPage.NET_SPEED)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.IconTuner, cIconTuner, HyperGoSubPage.ICON_TUNER)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.LeftCompound, cLeftCompound, HyperGoSubPage.LEFT_COMPOUND)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.DynamicIsland, cIsland, HyperGoSubPage.ISLAND_GESTURE)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.FlashlightIsland, cIsland4, HyperGoSubPage.ISLAND4_FLASHLIGHT)
            }
        }

        // 2. 桌面、通知与控制中心 (3 entries)
        item(key = "group_launcher_notif_cc") {
            HyperGoSectionTitle(stringResource(R.string.home_screen_notifications_and_control_center))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.NotifControl, cNotifCc, HyperGoSubPage.NOTIF_CONTROL_CENTER)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.GestureNav, cGestureNav, HyperGoSubPage.GESTURE_NAV)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.SubScreenRear, cSubScreen, HyperGoSubPage.SUB_SCREEN)
            }
        }

        // 3. 澎湃 AI 与跨端互联 (4 entries)
        item(key = "group_ai_connect") {
            HyperGoSectionTitle(stringResource(R.string.hyperai_and_cross_device_features))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.SparkleAi, cHyperAi, HyperGoSubPage.HYPER_AI)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.BluetoothAudio, cBtAudio, HyperGoSubPage.BLUETOOTH_AUDIO)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.CarWithWheel, cCarWith, HyperGoSubPage.CARWITH_CONNECT)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.HyperConnectLink, cHyperConnect, HyperGoSubPage.HYPER_CONNECT)
            }
        }

        // 4. 应用净化与下载 (6 entries)
        item(key = "group_apps_downloads") {
            HyperGoSectionTitle(stringResource(R.string.app_cleanup_and_downloads))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.PackageInstaller, cInstaller, HyperGoSubPage.PACKAGE_INSTALLER)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.AppMarket, cMarket, HyperGoSubPage.MARKET)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.SystemUpdate, cUpdater, HyperGoSubPage.UPDATER)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.DownloadManager, cDownloads, HyperGoSubPage.DOWNLOADS)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.BrowserGlobe, cBrowser, HyperGoSubPage.BROWSER)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.ThemePalette, cTheme, HyperGoSubPage.THEME_MANAGER)
            }
        }

        // 5. 通信、隐私与安全 (5 entries)
        item(key = "group_comm_privacy_security") {
            HyperGoSectionTitle(stringResource(R.string.communication_privacy_and_security))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.PhoneCall, cTelecom, HyperGoSubPage.TELECOM)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.MessageModem, cCommModem, HyperGoSubPage.COMM_MODEM)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.SimModem, cModemNet, HyperGoSubPage.MODEM_NETWORK)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.AntiFraudShield, cAntiFraud, HyperGoSubPage.ANTIFRAUD_TELEMETRY)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.SecurityCenter, cSecCenter, HyperGoSubPage.SECURITY_CENTER_UI)
            }
        }

        // 6. 系统框架与极客工具 (8 entries)
        item(key = "group_framework_geek") {
            HyperGoSectionTitle(stringResource(R.string.system_framework_and_power_tools))
            HyperGoCard {
                PageEntry(HyperGoSystemIcons.CorePatch, cCorePatch, HyperGoSubPage.COREPATCH_INSTALL)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.DisplaySecurity, cDisplaySec, HyperGoSubPage.DISPLAY_SECURITY)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.ThermalPerf, cBgThermal, HyperGoSubPage.BACKGROUND_THERMAL)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.SettingsGear, cSettings, HyperGoSubPage.SETTINGS_ENHANCE)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.FileStorage, cStorage, HyperGoSubPage.STORAGE_FILES)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.ShareSearch, cShareSearch, HyperGoSubPage.SHARE_SEARCH)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.NfcCard, cNfcRoam, HyperGoSubPage.NFC_ROAMING)
                HyperGoDivider()
                PageEntry(HyperGoSystemIcons.ToolboxIme, cUtilitiesIme, HyperGoSubPage.UTILITIES_IME)
            }
        }

        // 工程与诊断 (2 entries)
        item(key = "group_engineering") {
            HyperGoSectionTitle(stringResource(R.string.engineering_and_diagnostics))
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ScopeReload,
                    title = stringResource(R.string.scopes_and_hot_reload),
                    iconTint = cScopeReload,
                    trailingText = if (fw.isBound) "${readyScopeCount}/${totalScopes}" else stringResource(R.string.framework_unbound),
                    onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DiagnosticsTerminal,
                    title = stringResource(R.string.safe_mode_and_diagnostics),
                    iconTint = cDiagnostics,
                    trailingText = if (sys.engineering.safeModeFuseEnabled) stringResource(R.string.state_protected) else stringResource(R.string.state_off_closed),
                    onClick = { onOpenSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS) }
                )
            }
        }
    }
}

/** Shown until LSPosed has loaded the module: what to do, in order. */
@Composable
private fun SetupGuide(onCheckAgain: () -> Unit, onRebootPhone: () -> Unit) {
    HyperGoSectionTitle(stringResource(R.string.setup_title))
    HyperGoCard {
        HyperGoActionItem(
            title = stringResource(R.string.setup_step_module),
            summary = stringResource(R.string.setup_step_module_summary)
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.setup_step_scope),
            summary = stringResource(R.string.setup_step_scope_summary)
        )
        HyperGoDivider()
        HyperGoButtonItem(
            title = stringResource(R.string.setup_step_reboot),
            summary = stringResource(R.string.setup_step_reboot_summary),
            buttonText = stringResource(R.string.reboot_phone_with_confirm),
            onButtonClick = onRebootPhone
        )
        HyperGoDivider()
        HyperGoButtonItem(
            title = stringResource(R.string.module_not_active),
            summary = stringResource(R.string.setup_note),
            buttonText = stringResource(R.string.check_again),
            onButtonClick = onCheckAgain
        )
    }
}
