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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoApplyScopeBanner
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSearchBar
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSystemIcons
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.search.SearchableFeature
import kotlin.math.abs

@Composable
@Suppress("UNUSED_PARAMETER")
fun ModulesScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onSearchQueryChange: (String) -> Unit,
    onRefreshFramework: () -> Unit,
    onRequestMissingScopes: () -> Unit = {},
    onApplyPreset: (HyperGoPreset) -> Unit = {},
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageFromSearch: (HyperGoSubPage, String) -> Unit = { page, _ -> onOpenSubPage(page) },
    onApplyPendingRestart: () -> Unit = {},
    onDismissPendingRestart: () -> Unit = {},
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
                            HyperGoSwitchItem(
                                title = itemTitle,
                                summary = itemGroup,
                                checked = getSbBool(sb),
                                onCheckedChange = { checked ->
                                    onUpdateStatusBar { setSbBool(it, checked) }
                                }
                            )
                        }

                        getSysBool != null && setSysBool != null -> {
                            HyperGoSwitchItem(
                                title = itemTitle,
                                summary = itemGroup,
                                checked = getSysBool(sys),
                                onCheckedChange = { checked ->
                                    onUpdateSystem { setSysBool(it, checked) }
                                }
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
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.SubScreenRear,
                                title = stringResource(R.string.rear_display_and_app_vault),
                                iconTint = cSubScreen,
                                trailingText = if (sys.subScreen.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.open),
                                onClick = { quickJump(HyperGoSubPage.SUB_SCREEN) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.FlashlightIsland,
                                title = stringResource(R.string.hyperisland_4_0_and_lock_screen),
                                iconTint = cIsland4,
                                trailingText = if (sys.island4.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.open),
                                onClick = { quickJump(HyperGoSubPage.ISLAND4_FLASHLIGHT) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.PhoneCall,
                                title = stringResource(R.string.calls_and_voip_recording),
                                iconTint = cTelecom,
                                trailingText = if (sys.telecom.isAnyActive() || sys.connectAudio.voipUnlockAllAppsRecording) stringResource(R.string.state_on) else stringResource(R.string.open),
                                onClick = { quickJump(HyperGoSubPage.TELECOM) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.SparkleAi,
                                title = stringResource(R.string.page_hyperai_taplus),
                                iconTint = cHyperAi,
                                trailingText = if (sys.hyperAi.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.open),
                                onClick = { quickJump(HyperGoSubPage.HYPER_AI) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.DualSignal,
                                title = stringResource(R.string.stacked_signal_icon),
                                iconTint = cSignal,
                                trailingText = if (sb.stackedSignalEnabled) stringResource(R.string.state_on) else stringResource(R.string.state_off),
                                onClick = { quickJump(HyperGoSubPage.STACKED_SIGNAL) }
                            )
                        }
                    } else {
                        SearchResultsContent(
                            query = state.searchQuery,
                            results = searchResults,
                            onJump = { page, title ->
                                focusManager.clearFocus()
                                onOpenSubPageFromSearch(page, title)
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
                        onOpenSubPageFromSearch(page, title)
                    }
                )
            }
            return@LazyColumn
        }

        // Native Miuix framework status card (1-row ArrowPreference)
        item(key = "framework_status") {
            val statusTitle = when {
                !state.moduleEnabled -> stringResource(R.string.hypergo_is_paused)
                fw.isBound -> stringResource(R.string.framework_api_active, fw.frameworkName.ifBlank { "LSPosed" }, fw.apiVersion)
                else -> stringResource(R.string.module_not_active)
            }
            val statusSummary = when {
                !state.moduleEnabled -> stringResource(R.string.turn_module_back_on_in_settings)
                fw.isBound && missingScopeCount > 0 -> stringResource(R.string.tap_add_missing_recommended_hyperos_4, missingScopeCount)
                !fw.isBound -> stringResource(R.string.enable_module_in_lsposed_and_select)
                else -> null
            }
            val statusTrailing = when {
                !fw.isBound -> stringResource(R.string.framework_unbound)
                missingScopeCount > 0 -> stringResource(R.string.scopes_add_missing, readyScopeCount, totalScopes)
                else -> stringResource(R.string.scopes_ratio, readyScopeCount, totalScopes)
            }

            HyperGoCard {
                HyperGoActionItem(
                    title = statusTitle,
                    summary = statusSummary,
                    trailingText = statusTrailing,
                    onClick = if (fw.isBound && missingScopeCount > 0) {
                        onRequestMissingScopes
                    } else {
                        onRefreshFramework
                    }
                )
            }
        }

        if (state.pendingRestartScope != null) {
            item(key = "home_pending_restart") {
                HyperGoApplyScopeBanner(
                    visible = true,
                    targetLabel = stringResource(state.pendingRestartScope.second),
                    onDismissClick = onDismissPendingRestart,
                    onApplyClick = onApplyPendingRestart
                )
            }
        }

        // 1. 状态栏与超级岛 (11 entries)
        item(key = "group_statusbar_island") {
            HyperGoSectionTitle(stringResource(R.string.status_bar_and_hyperisland))
            HyperGoCard {
                val rowActive = abs(sb.rowScale - 1.0f) >= 0.005f || abs(sb.rowOffsetYDp) >= 0.05f
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.StatusBarRow,
                    title = stringResource(R.string.row_size_and_position),
                    iconTint = cIconTuner,
                    trailingText = if (rowActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.STATUSBAR_ROW) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Clock,
                    title = stringResource(R.string.page_clock_font),
                    iconTint = cClock,
                    trailingText = when {
                        sb.clockEnabled && sb.fontEnabled -> stringResource(R.string.state_on)
                        sb.clockEnabled -> stringResource(R.string.clock)
                        sb.fontEnabled -> stringResource(R.string.font)
                        else -> stringResource(R.string.default_value)
                    },
                    onClick = { onOpenSubPage(HyperGoSubPage.CLOCK_FONT) }
                )
                HyperGoDivider()

                val mobileActive = sb.mobileHideSim1 || sb.mobileHideSim2 || sb.mobileOnlyDataSim ||
                    sb.mobileCustomTypeEnabled || sb.mobileStandaloneType != 0 || sb.mobileSwapTypeSignal ||
                    sb.mobileHideType || sb.mobileHideTypeOnWifi || sb.mobileHideActivity ||
                    sb.mobileHideRoam || sb.mobileHideVolte || sb.mobileHideVowifi || sb.mobileHideHd
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Cellular5G,
                    title = stringResource(R.string.mobile_network_and_5g),
                    iconTint = cMobile,
                    trailingText = if (mobileActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.MOBILE) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DualSignal,
                    title = stringResource(R.string.stacked_signal_icon),
                    iconTint = cSignal,
                    trailingText = if (sb.stackedSignalEnabled) {
                        when (SignalIconStyle.fromCode(sb.stackedSignalStyle)) {
                            SignalIconStyle.HYPEROS3 -> stringResource(R.string.classic_bars)
                            SignalIconStyle.IOS26 -> "iOS 26"
                            SignalIconStyle.IOS27 -> "iOS 27"
                            SignalIconStyle.CUSTOM_SVG -> stringResource(R.string.custom)
                        }
                    } else {
                        stringResource(R.string.state_off)
                    },
                    onClick = { onOpenSubPage(HyperGoSubPage.STACKED_SIGNAL) }
                )
                HyperGoDivider()

                val wifiActive = sb.wifiStandardMode != 0 || sb.wifiHideActivity || sb.wifiActivityRight ||
                    sb.wifiHideUnavailable || sb.wifiSwapMobile || sb.wifiCustomIconStyle != 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Wifi,
                    title = stringResource(R.string.wifi_icon),
                    iconTint = cWifi,
                    trailingText = if (wifiActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.WIFI) }
                )
                HyperGoDivider()

                val batActive = sb.batteryStyleStatusBar != 0 || sb.batteryStyleControlCenter != 0 ||
                    sb.batteryIconScale != 1.0f ||
                    sb.batteryHideChargingIcon || sb.batterySwapIconPercent || sb.batteryDetailEnabled
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Battery,
                    title = stringResource(R.string.battery),
                    iconTint = cBattery,
                    trailingText = if (batActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.BATTERY) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NetSpeed,
                    title = stringResource(R.string.network_speed),
                    iconTint = cNetSpeed,
                    trailingText = if (sb.netSpeedEnabled) "${sb.netSpeedRefreshSec}s" else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.NET_SPEED) }
                )
                HyperGoDivider()

                val tunerActive = sb.ignoreSysIconHide || sb.hiddenStatusBarSlots.isNotEmpty() ||
                    sb.hiddenControlCenterSlots.isNotEmpty() || sb.iconCustomOrderEnabled ||
                    sb.alarmPreRingHours > 0 || sb.notifMaxIcons > 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.IconTuner,
                    title = stringResource(R.string.icon_visibility_and_order),
                    iconTint = cIconTuner,
                    trailingText = if (tunerActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.ICON_TUNER) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.LeftCompound,
                    title = stringResource(R.string.left_side_and_combined_icons),
                    iconTint = cLeftCompound,
                    trailingText = if (sb.leftContainerEnabled || sb.compoundIconEnabled) stringResource(R.string.state_on) else stringResource(R.string.state_off),
                    onClick = { onOpenSubPage(HyperGoSubPage.LEFT_COMPOUND) }
                )
                HyperGoDivider()

                val islandActive = sb.islandAlwaysOn || sb.islandUnlockWhitelist ||
                    sb.islandUnlockMediaMiniWindow || sb.hideStrongToast ||
                    sb.gestureSingleTapAction != 0 || sb.gestureDoubleTapAction != 0 ||
                    sb.regionSamplingMode != 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DynamicIsland,
                    title = stringResource(R.string.always_on_hyperisland_and_gestures),
                    iconTint = cIsland,
                    trailingText = when {
                        sb.islandAlwaysOn -> stringResource(R.string.state_always_on)
                        islandActive -> stringResource(R.string.state_on)
                        else -> stringResource(R.string.default_value)
                    },
                    onClick = { onOpenSubPage(HyperGoSubPage.ISLAND_GESTURE) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.FlashlightIsland,
                    title = stringResource(R.string.hyperisland_4_0_and_lock_screen),
                    iconTint = cIsland4,
                    trailingText = if (sys.island4.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.ISLAND4_FLASHLIGHT) }
                )
            }
        }

        // 2. 桌面、通知与控制中心 (3 entries)
        item(key = "group_launcher_notif_cc") {
            HyperGoSectionTitle(stringResource(R.string.home_screen_notifications_and_control_center))
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NotifControl,
                    title = stringResource(R.string.notifications_and_control_center),
                    iconTint = cNotifCc,
                    trailingText = if (sys.notifCc.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.NOTIF_CONTROL_CENTER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.GestureNav,
                    title = stringResource(R.string.gestures_and_recents),
                    iconTint = cGestureNav,
                    trailingText = if (sys.gestureNav.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.GESTURE_NAV) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SubScreenRear,
                    title = stringResource(R.string.rear_display_and_app_vault),
                    iconTint = cSubScreen,
                    trailingText = if (sys.subScreen.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.SUB_SCREEN) }
                )
            }
        }

        // 3. 澎湃 AI 与跨端互联 (4 entries)
        item(key = "group_ai_connect") {
            HyperGoSectionTitle(stringResource(R.string.hyperai_and_cross_device_features))
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SparkleAi,
                    title = stringResource(R.string.page_hyperai_taplus),
                    iconTint = cHyperAi,
                    trailingText = if (sys.hyperAi.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.HYPER_AI) }
                )
                HyperGoDivider()
                val btAudioOnlyActive = sys.connectAudio.btUnlockIslandPopupWhitelist ||
                    sys.connectAudio.btEnhanceAirPodsAndHeadset ||
                    sys.connectAudio.btUnlockAuracast ||
                    sys.connectAudio.voipUnlockBtAndDistAudio
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.BluetoothAudio,
                    title = stringResource(R.string.bluetooth_and_audio),
                    iconTint = cBtAudio,
                    trailingText = if (btAudioOnlyActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.BLUETOOTH_AUDIO) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.CarWithWheel,
                    title = stringResource(R.string.carwith),
                    iconTint = cCarWith,
                    trailingText = if (sys.connectAudio.isCarWithActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.CARWITH_CONNECT) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.HyperConnectLink,
                    title = stringResource(R.string.hyperconnect),
                    iconTint = cHyperConnect,
                    trailingText = if (sys.connectAudio.isHyperConnectActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.HYPER_CONNECT) }
                )
            }
        }

        // 4. 应用净化与下载 (6 entries)
        item(key = "group_apps_downloads") {
            HyperGoSectionTitle(stringResource(R.string.app_cleanup_and_downloads))
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.PackageInstaller,
                    title = stringResource(R.string.package_installer),
                    iconTint = cInstaller,
                    trailingText = if (sys.packageInstaller.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.PACKAGE_INSTALLER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.AppMarket,
                    title = stringResource(R.string.page_app_store),
                    iconTint = cMarket,
                    trailingText = if (sys.market.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.MARKET) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SystemUpdate,
                    title = stringResource(R.string.page_system_update),
                    iconTint = cUpdater,
                    trailingText = if (sys.updater.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.UPDATER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DownloadManager,
                    title = stringResource(R.string.page_downloads),
                    iconTint = cDownloads,
                    trailingText = if (sys.downloads.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.DOWNLOADS) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.BrowserGlobe,
                    title = stringResource(R.string.xiaomi_browser),
                    iconTint = cBrowser,
                    trailingText = if (sys.browser.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.BROWSER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ThemePalette,
                    title = stringResource(R.string.themes),
                    iconTint = cTheme,
                    trailingText = if (sys.themeManager.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.THEME_MANAGER) }
                )
            }
        }

        // 5. 通信、隐私与安全 (5 entries)
        item(key = "group_comm_privacy_security") {
            HyperGoSectionTitle(stringResource(R.string.communication_privacy_and_security))
            HyperGoCard {
                val telecomVoipActive = sys.telecom.isAnyActive() ||
                    sys.connectAudio.voipUnlockAllAppsRecording ||
                    sys.connectAudio.voipUnlockBtAndDistAudio
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.PhoneCall,
                    title = stringResource(R.string.calls_and_voip_recording),
                    iconTint = cTelecom,
                    trailingText = if (telecomVoipActive) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.TELECOM) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.MessageModem,
                    title = stringResource(R.string.messages_and_contacts),
                    iconTint = cCommModem,
                    trailingText = if (sys.commModem.isMmsOrContactsActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.COMM_MODEM) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SimModem,
                    title = stringResource(R.string.modem_and_dual_sim),
                    iconTint = cModemNet,
                    trailingText = if (sys.commModem.isPhoneActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.MODEM_NETWORK) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.AntiFraudShield,
                    title = stringResource(R.string.cloud_control_anti_fraud_and_telemetry),
                    iconTint = cAntiFraud,
                    trailingText = if (sys.security.isAntiFraudActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.ANTIFRAUD_TELEMETRY) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SecurityCenter,
                    title = stringResource(R.string.page_security_app),
                    iconTint = cSecCenter,
                    trailingText = if (sys.security.isSecurityCenterUiActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.SECURITY_CENTER_UI) }
                )
            }
        }

        // 6. 系统框架与极客工具 (8 entries)
        item(key = "group_framework_geek") {
            HyperGoSectionTitle(stringResource(R.string.system_framework_and_power_tools))
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.CorePatch,
                    title = stringResource(R.string.corepatch_and_app_installation),
                    iconTint = cCorePatch,
                    trailingText = if (sys.framework.isCorePatchOrInstallActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.COREPATCH_INSTALL) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DisplaySecurity,
                    title = stringResource(R.string.display_and_security_limits),
                    iconTint = cDisplaySec,
                    trailingText = if (sys.framework.isDisplayOrSecurityActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.DISPLAY_SECURITY) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ThermalPerf,
                    title = stringResource(R.string.background_and_thermal_tuning),
                    iconTint = cBgThermal,
                    trailingText = if (sys.framework.isPerfOrBgActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.BACKGROUND_THERMAL) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SettingsGear,
                    title = stringResource(R.string.page_settings_app),
                    iconTint = cSettings,
                    trailingText = if (sys.settingsStorage.isSettingsActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.SETTINGS_ENHANCE) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.FileStorage,
                    title = stringResource(R.string.file_and_storage_limits),
                    iconTint = cStorage,
                    trailingText = if (sys.settingsStorage.isStorageActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.STORAGE_FILES) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ShareSearch,
                    title = stringResource(R.string.page_share_search),
                    iconTint = cShareSearch,
                    trailingText = if (sys.shareSearchNfc.isShareOrSearchActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.SHARE_SEARCH) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NfcCard,
                    title = stringResource(R.string.nfc_and_roaming),
                    iconTint = cNfcRoam,
                    trailingText = if (sys.shareSearchNfc.isNfcOrSimActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.NFC_ROAMING) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ToolboxIme,
                    title = stringResource(R.string.page_system_tools),
                    iconTint = cUtilitiesIme,
                    trailingText = if (sys.utilitiesIme.isAnyActive()) stringResource(R.string.state_on) else stringResource(R.string.default_value),
                    onClick = { onOpenSubPage(HyperGoSubPage.UTILITIES_IME) }
                )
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
