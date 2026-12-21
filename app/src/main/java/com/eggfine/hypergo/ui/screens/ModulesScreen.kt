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
import androidx.compose.ui.unit.dp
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

    val searchResults = remember(state.searchQuery) {
        FeatureSearchIndex.search(state.searchQuery)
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
            HyperGoSectionTitle("搜索结果")
            HyperGoCard {
                HyperGoActionItem(
                    title = "未找到「${query.trim()}」相关功能",
                    summary = "请尝试更换关键词（如：超级岛、背屏、录音、CarWith、分享）"
                )
            }
        } else {
            HyperGoSectionTitle("搜索结果（${results.size}）")
            HyperGoCard {
                results.forEachIndexed { idx, item ->
                    if (idx > 0) HyperGoDivider()
                    val getSbBool = item.getStatusBarBool
                    val setSbBool = item.setStatusBarBool
                    val getSysBool = item.getSystemBool
                    val setSysBool = item.setSystemBool
                    when {
                        getSbBool != null && setSbBool != null -> {
                            HyperGoSwitchItem(
                                title = item.title,
                                summary = item.groupLabel,
                                checked = getSbBool(sb),
                                onCheckedChange = { checked ->
                                    onUpdateStatusBar { setSbBool(it, checked) }
                                }
                            )
                        }

                        getSysBool != null && setSysBool != null -> {
                            HyperGoSwitchItem(
                                title = item.title,
                                summary = item.groupLabel,
                                checked = getSysBool(sys),
                                onCheckedChange = { checked ->
                                    onUpdateSystem { setSysBool(it, checked) }
                                }
                            )
                        }

                        else -> {
                            HyperGoActionItem(
                                title = item.title,
                                summary = item.groupLabel,
                                trailingText = "前往",
                                onClick = { onJump(item.targetPage, item.title) }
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
                placeholder = "搜索 56 项澎湃 4 增强与配置项",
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
                        HyperGoSectionTitle("常用直达")
                        HyperGoCard {
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.SubScreenRear,
                                title = "妙享背屏与负一屏",
                                iconTint = cSubScreen,
                                trailingText = if (sys.subScreen.isAnyActive()) "已开" else "前往",
                                onClick = { quickJump(HyperGoSubPage.SUB_SCREEN) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.FlashlightIsland,
                                title = "超级岛 4.0 与锁屏手电筒",
                                iconTint = cIsland4,
                                trailingText = if (sys.island4.isAnyActive()) "已开" else "前往",
                                onClick = { quickJump(HyperGoSubPage.ISLAND4_FLASHLIGHT) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.PhoneCall,
                                title = "通话与 VoIP 录音",
                                iconTint = cTelecom,
                                trailingText = if (sys.telecom.isAnyActive() || sys.connectAudio.voipUnlockAllAppsRecording) "已开" else "前往",
                                onClick = { quickJump(HyperGoSubPage.TELECOM) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.SparkleAi,
                                title = "澎湃 AI 与传送门",
                                iconTint = cHyperAi,
                                trailingText = if (sys.hyperAi.isAnyActive()) "已开" else "前往",
                                onClick = { quickJump(HyperGoSubPage.HYPER_AI) }
                            )
                            HyperGoNavEntryItem(
                                icon = HyperGoSystemIcons.DualSignal,
                                title = "双排信号图标",
                                iconTint = cSignal,
                                trailingText = if (sb.stackedSignalEnabled) "已开" else "未开",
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
                !state.moduleEnabled -> "HyperGO 总开关已暂停"
                fw.isBound -> "${fw.frameworkName.ifBlank { "LSPosed" }} API ${fw.apiVersion} 已激活"
                else -> "模块未激活"
            }
            val statusSummary = when {
                !state.moduleEnabled -> "可在设置页面重新启用模块总开关"
                fw.isBound && missingScopeCount > 0 -> "点击一键补齐缺失的 $missingScopeCount 个澎湃 4 推荐作用域"
                !fw.isBound -> "请在 LSPosed 管理器中启用模块并勾选推荐作用域"
                else -> null
            }
            val statusTrailing = when {
                !fw.isBound -> "未绑定"
                missingScopeCount > 0 -> "补齐 (${readyScopeCount}/${totalScopes})"
                else -> "${readyScopeCount}/${totalScopes} 作用域"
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
                    targetLabel = state.pendingRestartScope.second,
                    onDismissClick = onDismissPendingRestart,
                    onApplyClick = onApplyPendingRestart
                )
            }
        }

        // 1. 状态栏与超级岛 (11 entries)
        item(key = "group_statusbar_island") {
            HyperGoSectionTitle("状态栏与超级岛")
            HyperGoCard {
                val rowActive = abs(sb.rowScale - 1.0f) >= 0.005f || abs(sb.rowOffsetYDp) >= 0.05f
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.StatusBarRow,
                    title = "整行大小与位置",
                    iconTint = cIconTuner,
                    trailingText = if (rowActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.STATUSBAR_ROW) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Clock,
                    title = "时钟与字体",
                    iconTint = cClock,
                    trailingText = when {
                        sb.clockEnabled && sb.fontEnabled -> "已开"
                        sb.clockEnabled -> "时钟"
                        sb.fontEnabled -> "字体"
                        else -> "默认"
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
                    title = "移动网络与 5G",
                    iconTint = cMobile,
                    trailingText = if (mobileActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.MOBILE) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DualSignal,
                    title = "双排信号图标",
                    iconTint = cSignal,
                    trailingText = if (sb.stackedSignalEnabled) {
                        when (SignalIconStyle.fromCode(sb.stackedSignalStyle)) {
                            SignalIconStyle.HYPEROS3 -> "经典四格"
                            SignalIconStyle.IOS26 -> "iOS 26"
                            SignalIconStyle.IOS27 -> "iOS 27"
                            SignalIconStyle.CUSTOM_SVG -> "自定义"
                        }
                    } else {
                        "未开"
                    },
                    onClick = { onOpenSubPage(HyperGoSubPage.STACKED_SIGNAL) }
                )
                HyperGoDivider()

                val wifiActive = sb.wifiStandardMode != 0 || sb.wifiHideActivity || sb.wifiActivityRight ||
                    sb.wifiHideUnavailable || sb.wifiSwapMobile || sb.wifiCustomIconStyle != 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Wifi,
                    title = "WLAN 图标",
                    iconTint = cWifi,
                    trailingText = if (wifiActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.WIFI) }
                )
                HyperGoDivider()

                val batActive = sb.batteryStyleStatusBar != 0 || sb.batteryStyleControlCenter != 0 ||
                    sb.batteryIconScale != 1.0f ||
                    sb.batteryHideChargingIcon || sb.batterySwapIconPercent || sb.batteryDetailEnabled
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.Battery,
                    title = "电池与电量",
                    iconTint = cBattery,
                    trailingText = if (batActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.BATTERY) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NetSpeed,
                    title = "实时网速",
                    iconTint = cNetSpeed,
                    trailingText = if (sb.netSpeedEnabled) "${sb.netSpeedRefreshSec}s" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.NET_SPEED) }
                )
                HyperGoDivider()

                val tunerActive = sb.ignoreSysIconHide || sb.hiddenStatusBarSlots.isNotEmpty() ||
                    sb.hiddenControlCenterSlots.isNotEmpty() || sb.iconCustomOrderEnabled ||
                    sb.alarmPreRingHours > 0 || sb.notifMaxIcons > 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.IconTuner,
                    title = "图标显隐与排序",
                    iconTint = cIconTuner,
                    trailingText = if (tunerActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.ICON_TUNER) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.LeftCompound,
                    title = "左移与组合图标",
                    iconTint = cLeftCompound,
                    trailingText = if (sb.leftContainerEnabled || sb.compoundIconEnabled) "已开" else "未开",
                    onClick = { onOpenSubPage(HyperGoSubPage.LEFT_COMPOUND) }
                )
                HyperGoDivider()

                val islandActive = sb.islandAlwaysOn || sb.islandUnlockWhitelist ||
                    sb.islandUnlockMediaMiniWindow || sb.hideStrongToast ||
                    sb.gestureSingleTapAction != 0 || sb.gestureDoubleTapAction != 0 ||
                    sb.regionSamplingMode != 0
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DynamicIsland,
                    title = "超级岛常驻与状态栏手势",
                    iconTint = cIsland,
                    trailingText = when {
                        sb.islandAlwaysOn -> "常驻"
                        islandActive -> "已开"
                        else -> "默认"
                    },
                    onClick = { onOpenSubPage(HyperGoSubPage.ISLAND_GESTURE) }
                )
                HyperGoDivider()

                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.FlashlightIsland,
                    title = "超级岛 4.0 与锁屏手电筒",
                    iconTint = cIsland4,
                    trailingText = if (sys.island4.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.ISLAND4_FLASHLIGHT) }
                )
            }
        }

        // 2. 桌面、通知与控制中心 (3 entries)
        item(key = "group_launcher_notif_cc") {
            HyperGoSectionTitle("桌面、通知与控制中心")
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NotifControl,
                    title = "通知与控制中心",
                    iconTint = cNotifCc,
                    trailingText = if (sys.notifCc.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.NOTIF_CONTROL_CENTER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.GestureNav,
                    title = "手势与最近任务",
                    iconTint = cGestureNav,
                    trailingText = if (sys.gestureNav.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.GESTURE_NAV) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SubScreenRear,
                    title = "妙享背屏与负一屏",
                    iconTint = cSubScreen,
                    trailingText = if (sys.subScreen.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.SUB_SCREEN) }
                )
            }
        }

        // 3. 澎湃 AI 与跨端互联 (4 entries)
        item(key = "group_ai_connect") {
            HyperGoSectionTitle("澎湃 AI 与跨端互联")
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SparkleAi,
                    title = "澎湃 AI 与传送门",
                    iconTint = cHyperAi,
                    trailingText = if (sys.hyperAi.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.HYPER_AI) }
                )
                HyperGoDivider()
                val btAudioOnlyActive = sys.connectAudio.btUnlockIslandPopupWhitelist ||
                    sys.connectAudio.btEnhanceAirPodsAndHeadset ||
                    sys.connectAudio.btUnlockAuracast ||
                    sys.connectAudio.voipUnlockBtAndDistAudio
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.BluetoothAudio,
                    title = "蓝牙与音频增强",
                    iconTint = cBtAudio,
                    trailingText = if (btAudioOnlyActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.BLUETOOTH_AUDIO) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.CarWithWheel,
                    title = "CarWith 车载互联",
                    iconTint = cCarWith,
                    trailingText = if (sys.connectAudio.isCarWithActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.CARWITH_CONNECT) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.HyperConnectLink,
                    title = "HyperConnect 跨端互通",
                    iconTint = cHyperConnect,
                    trailingText = if (sys.connectAudio.isHyperConnectActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.HYPER_CONNECT) }
                )
            }
        }

        // 4. 应用净化与下载 (6 entries)
        item(key = "group_apps_downloads") {
            HyperGoSectionTitle("应用净化与下载")
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.PackageInstaller,
                    title = "应用包管理组件",
                    iconTint = cInstaller,
                    trailingText = if (sys.packageInstaller.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.PACKAGE_INSTALLER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.AppMarket,
                    title = "小米应用商店",
                    iconTint = cMarket,
                    trailingText = if (sys.market.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.MARKET) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SystemUpdate,
                    title = "系统更新控制",
                    iconTint = cUpdater,
                    trailingText = if (sys.updater.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.UPDATER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DownloadManager,
                    title = "下载管理净化",
                    iconTint = cDownloads,
                    trailingText = if (sys.downloads.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.DOWNLOADS) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.BrowserGlobe,
                    title = "小米浏览器",
                    iconTint = cBrowser,
                    trailingText = if (sys.browser.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.BROWSER) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ThemePalette,
                    title = "主题壁纸",
                    iconTint = cTheme,
                    trailingText = if (sys.themeManager.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.THEME_MANAGER) }
                )
            }
        }

        // 5. 通信、隐私与安全 (5 entries)
        item(key = "group_comm_privacy_security") {
            HyperGoSectionTitle("通信、隐私与安全")
            HyperGoCard {
                val telecomVoipActive = sys.telecom.isAnyActive() ||
                    sys.connectAudio.voipUnlockAllAppsRecording ||
                    sys.connectAudio.voipUnlockBtAndDistAudio
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.PhoneCall,
                    title = "通话与 VoIP 录音",
                    iconTint = cTelecom,
                    trailingText = if (telecomVoipActive) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.TELECOM) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.MessageModem,
                    title = "短信与通讯录",
                    iconTint = cCommModem,
                    trailingText = if (sys.commModem.isMmsOrContactsActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.COMM_MODEM) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SimModem,
                    title = "基带与双卡网络",
                    iconTint = cModemNet,
                    trailingText = if (sys.commModem.isPhoneActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.MODEM_NETWORK) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.AntiFraudShield,
                    title = "云控反诈与遥测",
                    iconTint = cAntiFraud,
                    trailingText = if (sys.security.isAntiFraudActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.ANTIFRAUD_TELEMETRY) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SecurityCenter,
                    title = "手机管家增强",
                    iconTint = cSecCenter,
                    trailingText = if (sys.security.isSecurityCenterUiActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.SECURITY_CENTER_UI) }
                )
            }
        }

        // 6. 系统框架与极客工具 (8 entries)
        item(key = "group_framework_geek") {
            HyperGoSectionTitle("系统框架与极客工具")
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.CorePatch,
                    title = "核心破解与安装",
                    iconTint = cCorePatch,
                    trailingText = if (sys.framework.isCorePatchOrInstallActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.COREPATCH_INSTALL) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DisplaySecurity,
                    title = "显示与安全限制",
                    iconTint = cDisplaySec,
                    trailingText = if (sys.framework.isDisplayOrSecurityActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.DISPLAY_SECURITY) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ThermalPerf,
                    title = "后台与温控优化",
                    iconTint = cBgThermal,
                    trailingText = if (sys.framework.isPerfOrBgActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.BACKGROUND_THERMAL) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.SettingsGear,
                    title = "系统设置增强",
                    iconTint = cSettings,
                    trailingText = if (sys.settingsStorage.isSettingsActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.SETTINGS_ENHANCE) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.FileStorage,
                    title = "文件与存储限制",
                    iconTint = cStorage,
                    trailingText = if (sys.settingsStorage.isStorageActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.STORAGE_FILES) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ShareSearch,
                    title = "分享与全局搜索",
                    iconTint = cShareSearch,
                    trailingText = if (sys.shareSearchNfc.isShareOrSearchActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.SHARE_SEARCH) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.NfcCard,
                    title = "NFC 与漫游增强",
                    iconTint = cNfcRoam,
                    trailingText = if (sys.shareSearchNfc.isNfcOrSimActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.NFC_ROAMING) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ToolboxIme,
                    title = "系统组件与输入法",
                    iconTint = cUtilitiesIme,
                    trailingText = if (sys.utilitiesIme.isAnyActive()) "已开" else "默认",
                    onClick = { onOpenSubPage(HyperGoSubPage.UTILITIES_IME) }
                )
            }
        }

        // 工程与诊断 (2 entries)
        item(key = "group_engineering") {
            HyperGoSectionTitle("工程与诊断")
            HyperGoCard {
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.ScopeReload,
                    title = "作用域与热重载",
                    iconTint = cScopeReload,
                    trailingText = if (fw.isBound) "${readyScopeCount}/${totalScopes}" else "未绑定",
                    onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
                )
                HyperGoDivider()
                HyperGoNavEntryItem(
                    icon = HyperGoSystemIcons.DiagnosticsTerminal,
                    title = "安全模式与日志诊断",
                    iconTint = cDiagnostics,
                    trailingText = if (sys.engineering.safeModeFuseEnabled) "已保护" else "关闭",
                    onClick = { onOpenSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS) }
                )
            }
        }
    }
}
