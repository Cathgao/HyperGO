package com.eggfine.hypergo

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoMessage
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.HyperGoViewModel
import com.eggfine.hypergo.ui.ImportPrompt
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.HyperGoSubPageScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoTheme
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalOnHighlightShown
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.screens.AboutScreen
import com.eggfine.hypergo.ui.screens.ModifiedSettingsPage
import com.eggfine.hypergo.ui.screens.ModulesScreen
import com.eggfine.hypergo.ui.screens.PendingChangesBar
import com.eggfine.hypergo.ui.screens.PendingChangesSheet
import com.eggfine.hypergo.ui.screens.SettingsScreen
import com.eggfine.hypergo.ui.screens.engineering.DiagnosticsAndLogsPage
import com.eggfine.hypergo.ui.screens.engineering.ScopeAndHotReloadPage
import com.eggfine.hypergo.ui.screens.modules.AntiFraudAndTelemetryPage
import com.eggfine.hypergo.ui.screens.modules.BackgroundAndThermalPage
import com.eggfine.hypergo.ui.screens.modules.BluetoothAndAudioPage
import com.eggfine.hypergo.ui.screens.modules.BrowserPage
import com.eggfine.hypergo.ui.screens.modules.CarWithConnectPage
import com.eggfine.hypergo.ui.screens.modules.CommAndModemPage
import com.eggfine.hypergo.ui.screens.modules.CorePatchAndInstallPage
import com.eggfine.hypergo.ui.screens.modules.DisplayAndSecurityPage
import com.eggfine.hypergo.ui.screens.modules.DownloadsPage
import com.eggfine.hypergo.ui.screens.modules.GestureAndNavPage
import com.eggfine.hypergo.ui.screens.modules.HyperAiPage
import com.eggfine.hypergo.ui.screens.modules.HyperConnectPage
import com.eggfine.hypergo.ui.screens.modules.Island4AndFlashlightPage
import com.eggfine.hypergo.ui.screens.modules.MarketPage
import com.eggfine.hypergo.ui.screens.modules.ModemAndNetworkPage
import com.eggfine.hypergo.ui.screens.modules.NfcAndRoamingPage
import com.eggfine.hypergo.ui.screens.modules.NotifAndControlCenterPage
import com.eggfine.hypergo.ui.screens.modules.PackageInstallerPage
import com.eggfine.hypergo.ui.screens.modules.SecurityCenterUiPage
import com.eggfine.hypergo.ui.screens.modules.SettingsEnhancePage
import com.eggfine.hypergo.ui.screens.modules.ShareAndSearchPage
import com.eggfine.hypergo.ui.screens.modules.StorageAndFilesPage
import com.eggfine.hypergo.ui.screens.modules.SubScreenPage
import com.eggfine.hypergo.ui.screens.modules.TelecomPage
import com.eggfine.hypergo.ui.screens.modules.ThemeManagerPage
import com.eggfine.hypergo.ui.screens.modules.UpdaterPage
import com.eggfine.hypergo.ui.screens.modules.UtilitiesAndImePage
import com.eggfine.hypergo.ui.screens.statusbar.BatteryPage
import com.eggfine.hypergo.ui.screens.statusbar.ClockAndFontPage
import com.eggfine.hypergo.ui.screens.statusbar.IconTunerPage
import com.eggfine.hypergo.ui.screens.statusbar.StatusBarRowPage
import com.eggfine.hypergo.ui.screens.statusbar.IslandAndGesturePage
import com.eggfine.hypergo.ui.screens.statusbar.LeftAndCompoundPage
import com.eggfine.hypergo.ui.screens.statusbar.MobileNetworkPage
import com.eggfine.hypergo.ui.screens.statusbar.NetworkSpeedPage
import com.eggfine.hypergo.ui.screens.statusbar.StackedSignalPage
import com.eggfine.hypergo.ui.screens.statusbar.WifiIconPage
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.SinOutEasing
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HyperGoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                window.isNavigationBarContrastEnforced = false
            }

            HyperGoAppContent(
                viewModel = viewModel,
                uiStyle = state.uiStyle,
                themeMode = state.themeMode
            )
        }
    }
}

@Composable
private fun HyperGoAppContent(
    viewModel: HyperGoViewModel,
    uiStyle: UiStyle,
    themeMode: ThemeMode
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarScope = rememberCoroutineScope()
    val miuixSnackbarHostState = remember { SnackbarHostState() }
    val m3SnackbarHostState = remember { M3SnackbarHostState() }
    val undoLabel = stringResource(R.string.undo)

    // Returns true when the user tapped undo.
    val showSnackbar: suspend (HyperGoMessage) -> Boolean = remember(uiStyle, undoLabel) {
        { message ->
            val action = undoLabel.takeIf { message.canUndo }
            if (uiStyle == UiStyle.MIUIX) {
                miuixSnackbarHostState.newestSnackbarData()?.dismiss()
                miuixSnackbarHostState.showSnackbar(
                    message = message.text,
                    actionLabel = action,
                    duration = if (message.canUndo) SnackbarDuration.Long else SnackbarDuration.Short
                ) == SnackbarResult.ActionPerformed
            } else {
                m3SnackbarHostState.currentSnackbarData?.dismiss()
                m3SnackbarHostState.showSnackbar(
                    message = message.text,
                    actionLabel = action,
                    duration = if (message.canUndo) M3SnackbarDuration.Long else M3SnackbarDuration.Short
                ) == M3SnackbarResult.ActionPerformed
            }
        }
    }

    val showFeedback: (String) -> Unit = remember(showSnackbar) {
        { message ->
            if (message.isNotBlank()) {
                snackbarScope.launch { showSnackbar(HyperGoMessage(message)) }
            }
        }
    }

    LaunchedEffect(state.feedback, showSnackbar) {
        val message = state.feedback ?: return@LaunchedEffect
        viewModel.consumeFeedback()
        snackbarScope.launch {
            if (showSnackbar(message)) viewModel.undoLastChange()
        }
    }

    var pendingImportFileName by remember { mutableStateOf<String?>(null) }
    var showPresetsSheet by remember { mutableStateOf(false) }
    var showPendingSheet by remember { mutableStateOf(false) }
    var pendingBarHeight by remember { mutableStateOf(0.dp) }
    var pendingPresetConfirm by remember { mutableStateOf<HyperGoPreset?>(null) }
    var pendingConfirmRestart by remember { mutableStateOf<RestartTarget?>(null) }
    var pendingResetSubPage by remember { mutableStateOf<HyperGoSubPage?>(null) }

    var retainedPreset by remember { mutableStateOf(HyperGoPreset.entries.first()) }
    pendingPresetConfirm?.let { retainedPreset = it }

    var retainedRestartTarget by remember { mutableStateOf(RestartTarget.entries.first()) }
    pendingConfirmRestart?.let { retainedRestartTarget = it }

    var retainedResetPage by remember { mutableStateOf(HyperGoSubPage.CLOCK_FONT) }
    pendingResetSubPage?.let { retainedResetPage = it }

    var retainedRisk by remember { mutableStateOf(RiskySetting.entries.first()) }
    state.riskPrompt?.let { retainedRisk = it.setting }

    var retainedImport by remember { mutableStateOf<ImportPrompt?>(null) }
    state.importPrompt?.let { retainedImport = it }

    val modulesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val aboutListState = rememberLazyListState()

    // Pages on screen: the open ones in order, then those that are still sliding away.
    var pageLayers by remember { mutableStateOf(state.pageStack) }
    pageLayers = state.pageStack + pageLayers.filter { it !in state.pageStack }

    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    LaunchedEffect(state.predictiveBackEnabled, state.activeSubPage) {
        if (!state.predictiveBackEnabled || state.activeSubPage == null) {
            predictiveBackProgress = 0f
        }
    }

    // Predictive Back gesture preview (only active when user opts in; default OFF)
    PredictiveBackHandler(enabled = state.activeSubPage != null && state.predictiveBackEnabled) { progressFlow ->
        try {
            progressFlow.collect { event ->
                backSwipeEdge = event.swipeEdge
                predictiveBackProgress = event.progress.coerceIn(0f, 1f)
            }
            predictiveBackProgress = 0f
            viewModel.navigateBack()
        } catch (_: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    // Crisp direct Back navigation when predictive back preview is disabled (default OFF)
    BackHandler(enabled = state.activeSubPage != null && !state.predictiveBackEnabled) {
        viewModel.navigateBack()
    }

    // Clear search query on Back before exiting app when on Home tab
    BackHandler(
        enabled = state.activeSubPage == null &&
            state.selectedTab == HyperGoTab.MODULES &&
            state.searchQuery.isNotEmpty()
    ) {
        viewModel.setSearchQuery("")
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val fileName = pendingImportFileName
        pendingImportFileName = null
        if (uri != null && !fileName.isNullOrBlank()) {
            viewModel.importRemoteFileFromUri(fileName, uri)
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.readBackupFromUri(uri)
        }
    }

    val requestFileImport: (String, Array<String>) -> Unit = { fileName, mimeTypes ->
        pendingImportFileName = fileName
        filePickerLauncher.launch(mimeTypes)
    }

    val requestMissingFromHome: () -> Unit = {
        val activeSet = state.framework.scopes.toSet()
        val missing = SystemModuleCatalog.declaredScopes.map { it.first }.filter { pkg ->
            if (pkg == "system") {
                !activeSet.contains("system") && !activeSet.contains("android")
            } else {
                !activeSet.contains(pkg)
            }
        }
        if (missing.isNotEmpty()) {
            viewModel.requestMissingScopes(missing)
        } else {
            viewModel.refreshFramework()
        }
    }

    val handleRestartTargetSelected: (RestartTarget) -> Unit = { target ->
        if (target.needsConfirm) {
            pendingConfirmRestart = target
        } else {
            viewModel.restartTarget(target)
        }
    }

    HyperGoTheme(uiStyle = uiStyle, themeMode = themeMode) {
        CompositionLocalProvider(
            LocalOnHighlightShown provides viewModel::consumeHighlightedItem,
            LocalHyperGoFeedback provides showFeedback
        ) {
            val snackbarBottomPadding = (if (state.activeSubPage != null) 0.dp else if (uiStyle == UiStyle.MIUIX) 64.dp else 80.dp) +
                (if (state.pendingChanges.isEmpty()) 0.dp else pendingBarHeight)

            @Composable
            fun AppLayersAndDialogs() {
                val isMiuix = uiStyle == UiStyle.MIUIX
                var layersStarted by remember { mutableStateOf(false) }
                // Sub-pages come in from the end edge: right in LTR, left in RTL.
                val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                val gestureProgress = if (state.predictiveBackEnabled) predictiveBackProgress else 0f
                val pendingBar: @Composable () -> Unit = {
                    val density = LocalDensity.current
                    PendingChangesBar(
                        pending = state.pendingChanges,
                        modifier = Modifier.onSizeChanged { pendingBarHeight = with(density) { it.height.toDp() } },
                        onReview = { showPendingSheet = true }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Layer 0: Persistent Main Tab Scaffold
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pushedBack(
                                covered = state.pageStack.isNotEmpty(),
                                gestureProgress = if (state.pageStack.size == 1) gestureProgress else 0f,
                                enabled = isMiuix || state.predictiveBackEnabled
                            )
                    ) {
                        HyperGoScaffold(
                            title = when (state.selectedTab) {
                                HyperGoTab.MODULES -> "HyperGO"
                                HyperGoTab.SETTINGS -> stringResource(R.string.tab_settings)
                                HyperGoTab.ABOUT -> stringResource(R.string.tab_about)
                            },
                            selectedTab = state.selectedTab,
                            onTabSelected = viewModel::selectTab,
                            showTopBar = state.selectedTab != HyperGoTab.ABOUT,
                            onPresetsClick = if (state.selectedTab == HyperGoTab.MODULES) {
                                { showPresetsSheet = true }
                            } else {
                                null
                            },
                            restartTargets = RestartTarget.entries,
                            onSelectRestartTarget = handleRestartTargetSelected,
                            bottomFloatingBar = pendingBar.takeIf { state.selectedTab != HyperGoTab.ABOUT }
                        ) { innerPadding, contentModifier ->
                            when (state.selectedTab) {
                                HyperGoTab.MODULES -> ModulesScreen(
                                    state = state,
                                    contentPadding = innerPadding,
                                    modifier = contentModifier,
                                    listState = modulesListState,
                                    onSearchQueryChange = viewModel::setSearchQuery,
                                    onRefreshFramework = viewModel::refreshFramework,
                                    onRequestMissingScopes = requestMissingFromHome,
                                    onOpenSubPage = viewModel::openSubPage,
                                    onOpenSubPageAt = viewModel::openSubPageAt,
                                    onRebootPhone = { pendingConfirmRestart = RestartTarget.REBOOT },
                                    onUpdateStatusBar = viewModel::updateStatusBar,
                                    onUpdateSystem = viewModel::updateSystem
                                )

                                HyperGoTab.SETTINGS -> SettingsScreen(
                                    state = state,
                                    contentPadding = innerPadding,
                                    modifier = contentModifier,
                                    listState = settingsListState,
                                    onUiStyleSelected = viewModel::setUiStyle,
                                    onThemeModeSelected = viewModel::setThemeMode,
                                    onPredictiveBackChange = viewModel::setPredictiveBackEnabled,
                                    onModuleEnabledChange = viewModel::setModuleEnabled,
                                    onDebugLogEnabledChange = viewModel::setDebugLogEnabled,
                                    onHideLauncherIconChange = viewModel::setHideLauncherIcon,
                                    onOpenSubPage = viewModel::openSubPage,
                                    onExportBackup = {
                                        backupExportLauncher.launch(BackupAndRestoreHelper.defaultBackupFileName())
                                    },
                                    onImportBackup = {
                                        backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onResetStatusBarConfig = viewModel::resetStatusBarConfig,
                                    onResetAllConfig = viewModel::resetAllConfig
                                )

                                HyperGoTab.ABOUT -> AboutScreen(
                                    state = state,
                                    contentPadding = innerPadding,
                                    modifier = contentModifier,
                                    listState = aboutListState,
                                    onRefreshFramework = viewModel::refreshFramework
                                )
                            }
                        }
                    }

                    // Layers above: one per open page (100% opaque Folme push/pop in Miuix, zero alpha fade)
                    val enterTransition = if (isMiuix) {
                        slideInHorizontally(
                            animationSpec = folmeSpring(
                                damping = 0.92f,
                                response = 0.30f,
                                visibilityThreshold = IntOffset.VisibilityThreshold
                            ),
                            initialOffsetX = { fullW -> pushDirection * fullW }
                        )
                    } else if (state.predictiveBackEnabled) {
                        slideInHorizontally(
                            animationSpec = folmeSpring(
                                damping = 0.9f,
                                response = 0.32f,
                                visibilityThreshold = IntOffset.VisibilityThreshold
                            ),
                            initialOffsetX = { fullW -> pushDirection * (fullW * 0.94f).toInt() }
                        ) + fadeIn(animationSpec = tween(durationMillis = 130, easing = SinOutEasing))
                    } else {
                        slideInHorizontally(
                            animationSpec = tween(durationMillis = 240, easing = SinOutEasing),
                            initialOffsetX = { fullW -> pushDirection * fullW }
                        ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = SinOutEasing))
                    }

                    val exitTransition = if (isMiuix) {
                        slideOutHorizontally(
                            animationSpec = folmeSpring(
                                damping = 0.92f,
                                response = 0.30f,
                                visibilityThreshold = IntOffset.VisibilityThreshold
                            ),
                            targetOffsetX = { fullW -> pushDirection * fullW }
                        )
                    } else if (state.predictiveBackEnabled) {
                        slideOutHorizontally(
                            animationSpec = folmeSpring(
                                damping = 0.9f,
                                response = 0.32f,
                                visibilityThreshold = IntOffset.VisibilityThreshold
                            ),
                            targetOffsetX = { fullW -> pushDirection * (fullW * 0.94f).toInt() }
                        ) + fadeOut(animationSpec = tween(durationMillis = 120, easing = SinOutEasing))
                    } else {
                        slideOutHorizontally(
                            animationSpec = tween(durationMillis = 240, easing = SinOutEasing),
                            targetOffsetX = { fullW -> pushDirection * fullW }
                        ) + fadeOut(animationSpec = tween(durationMillis = 180, easing = SinOutEasing))
                    }

                    val restoredPages = remember { state.pageStack }
                    pageLayers.forEach { page ->
                        key(page) {
                            val isTop = page == state.activeSubPage
                            val depth = state.pageStack.indexOf(page)
                            // Pages that were open before, for example after rotating, are simply there.
                            val visibility = remember { MutableTransitionState(page in restoredPages && !layersStarted) }
                            visibility.targetState = depth >= 0
                            LaunchedEffect(visibility.isIdle, visibility.currentState) {
                                if (visibility.isIdle && !visibility.currentState) pageLayers -= page
                            }
                            AnimatedVisibility(
                                visibleState = visibility,
                                enter = enterTransition,
                                exit = exitTransition
                            ) {
                                val useGesturePreview = isTop && gestureProgress > 0.001f
                                val swipeCorner = if (useGesturePreview) (20f * gestureProgress).dp else 0.dp
                                val swipeShape = remember(swipeCorner) { HyperGoSquircleShape(swipeCorner) }
                                val subPageOpaqueBg = if (isMiuix) {
                                    MiuixTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.background
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        // Keeps touches away from the screens underneath.
                                        .pointerInput(Unit) {}
                                        .graphicsLayer {
                                            if (useGesturePreview) {
                                                val dir = if (backSwipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                                val s = 1f - 0.06f * gestureProgress
                                                scaleX = s
                                                scaleY = s
                                                translationX = dir * size.width * 0.16f * gestureProgress
                                                shadowElevation = 18f * (1f - gestureProgress * 0.3f)
                                            } else {
                                                shadowElevation = 16f
                                            }
                                        }
                                        .let { base ->
                                            if (useGesturePreview) base.clip(swipeShape) else base
                                        }
                                        .pushedBack(
                                            covered = depth >= 0 && !isTop,
                                            gestureProgress = if (depth == state.pageStack.lastIndex - 1) gestureProgress else 0f,
                                            enabled = isMiuix || state.predictiveBackEnabled
                                        )
                                        .background(subPageOpaqueBg)
                                ) {
                                    CompositionLocalProvider(
                                        LocalHighlightedItemTitle provides state.highlightedItemTitle.takeIf { isTop }
                                    ) {
                                        HyperGoSubPageScaffold(
                                            title = stringResource(page.titleRes),
                                            onBack = viewModel::navigateBack,
                                            onResetPage = { pendingResetSubPage = page }.takeIf { page != HyperGoSubPage.MODIFIED },
                                            restartTargets = RestartTarget.entries,
                                            onSelectRestartTarget = handleRestartTargetSelected,
                                            bottomFloatingBar = pendingBar
                                        ) { innerPadding, contentModifier ->
                                            SubPageBody(
                                                subPage = page,
                                                state = state,
                                                innerPadding = innerPadding,
                                                contentModifier = contentModifier,
                                                viewModel = viewModel,
                                                requestFileImport = requestFileImport
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SideEffect { layersStarted = true }

                    if (!isMiuix) {
                        M3SnackbarHost(
                            hostState = m3SnackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(bottom = snackbarBottomPadding)
                        )
                    }
                }

                // All root overlays sit INSIDE the root MiuixScaffold so LocalRootDialogStates hosts them
                PresetsSelectionSheet(
                    show = showPresetsSheet,
                    onDismiss = { showPresetsSheet = false },
                    onSelectPreset = { preset ->
                        showPresetsSheet = false
                        pendingPresetConfirm = preset
                    }
                )

                HyperGoConfirmDialog(
                    show = pendingPresetConfirm != null,
                    title = stringResource(R.string.apply_named, stringResource(retainedPreset.titleRes)),
                    message = stringResource(R.string.preset_confirm_message, stringResource(retainedPreset.subtitleRes)),
                    confirmText = stringResource(R.string.apply_preset),
                    dismissText = stringResource(R.string.cancel),
                    onConfirm = {
                        val target = pendingPresetConfirm
                        pendingPresetConfirm = null
                        if (target != null) viewModel.applyPreset(target)
                    },
                    onDismiss = { pendingPresetConfirm = null }
                )

                HyperGoConfirmDialog(
                    show = pendingConfirmRestart != null,
                    title = stringResource(retainedRestartTarget.labelRes),
                    message = stringResource(R.string.restart_confirm_message, stringResource(retainedRestartTarget.labelRes)),
                    confirmText = stringResource(R.string.run_now),
                    dismissText = stringResource(R.string.cancel),
                    isDestructive = true,
                    onConfirm = {
                        val target = pendingConfirmRestart
                        pendingConfirmRestart = null
                        if (target != null) viewModel.restartTarget(target)
                    },
                    onDismiss = { pendingConfirmRestart = null }
                )

                HyperGoConfirmDialog(
                    show = pendingResetSubPage != null,
                    title = stringResource(R.string.reset_page_title),
                    message = stringResource(R.string.reset_page_message, stringResource(retainedResetPage.titleRes)),
                    confirmText = stringResource(R.string.restore_defaults),
                    dismissText = stringResource(R.string.cancel),
                    isDestructive = true,
                    onConfirm = {
                        val target = pendingResetSubPage
                        pendingResetSubPage = null
                        if (target != null) viewModel.resetSubPage(target)
                    },
                    onDismiss = { pendingResetSubPage = null }
                )

                PendingChangesSheet(
                    show = showPendingSheet,
                    pending = state.pendingChanges,
                    restartInProgress = state.restartInProgress,
                    onDismiss = { showPendingSheet = false },
                    onRestart = viewModel::restartScopes,
                    onRebootPhone = {
                        showPendingSheet = false
                        pendingConfirmRestart = RestartTarget.REBOOT
                    },
                    onClear = viewModel::clearPendingChanges
                )

                HyperGoConfirmDialog(
                    show = state.riskPrompt != null,
                    title = stringResource(R.string.risk_title),
                    message = stringResource(retainedRisk.messageRes),
                    confirmText = stringResource(R.string.risk_accept),
                    dismissText = stringResource(R.string.cancel),
                    isDestructive = true,
                    onConfirm = viewModel::acceptRisk,
                    onDismiss = viewModel::dismissRisk
                )

                HyperGoConfirmDialog(
                    show = state.importPrompt != null,
                    title = stringResource(R.string.import_confirm_title),
                    message = retainedImport?.let { importMessage(it) }.orEmpty(),
                    confirmText = stringResource(R.string.restore_backup),
                    dismissText = stringResource(R.string.cancel),
                    onConfirm = viewModel::confirmImport,
                    onDismiss = viewModel::dismissImport
                )

                val mgr = state.installedRootManager
                val mgrName = mgr?.displayName ?: stringResource(R.string.root_manager)
                HyperGoConfirmDialog(
                    show = state.needsRootAuthPrompt,
                    title = stringResource(R.string.root_access_required),
                    message = if (mgr != null) {
                        stringResource(R.string.root_required_message_installed, mgrName)
                    } else {
                        stringResource(R.string.root_required_message)
                    },
                    confirmText = if (mgr != null) stringResource(R.string.open_root_manager, mgrName) else stringResource(R.string.action_got_it),
                    dismissText = stringResource(R.string.later),
                    onConfirm = {
                        if (mgr != null) {
                            viewModel.openInstalledRootManager()
                        } else {
                            viewModel.dismissRootAuthPrompt()
                        }
                    },
                    onDismiss = viewModel::dismissRootAuthPrompt
                )
            }

            if (uiStyle == UiStyle.MIUIX) {
                MiuixScaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = {
                        SnackbarHost(
                            state = miuixSnackbarHostState,
                            modifier = Modifier.padding(bottom = snackbarBottomPadding)
                        )
                    }
                ) { _ ->
                    AppLayersAndDialogs()
                }
            } else {
                AppLayersAndDialogs()
            }
        }
    }
}

@Composable
private fun SubPageBody(
    subPage: HyperGoSubPage,
    state: HyperGoUiState,
    innerPadding: PaddingValues,
    contentModifier: Modifier,
    viewModel: HyperGoViewModel,
    requestFileImport: (String, Array<String>) -> Unit
) {
    when (subPage) {
        HyperGoSubPage.CLOCK_FONT -> ClockAndFontPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.MOBILE -> MobileNetworkPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.STACKED_SIGNAL -> StackedSignalPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport,
            onOpenMobilePage = { viewModel.openSubPage(HyperGoSubPage.MOBILE) }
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

        HyperGoSubPage.NET_SPEED -> NetworkSpeedPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.STATUSBAR_ROW -> StatusBarRowPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.ICON_TUNER -> IconTunerPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.LEFT_COMPOUND -> LeftAndCompoundPage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.ISLAND_GESTURE -> IslandAndGesturePage(
            config = state.statusBar,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar
        )

        HyperGoSubPage.PACKAGE_INSTALLER -> PackageInstallerPage(
            config = state.system.packageInstaller,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(packageInstaller = fn(it.packageInstaller)) } }
        )

        HyperGoSubPage.MARKET -> MarketPage(
            config = state.system.market,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(market = fn(it.market)) } }
        )

        HyperGoSubPage.UPDATER -> UpdaterPage(
            config = state.system.updater,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(updater = fn(it.updater)) } }
        )

        HyperGoSubPage.DOWNLOADS -> DownloadsPage(
            config = state.system.downloads,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(downloads = fn(it.downloads)) } }
        )

        HyperGoSubPage.BROWSER -> BrowserPage(
            config = state.system.browser,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(browser = fn(it.browser)) } }
        )

        HyperGoSubPage.THEME_MANAGER -> ThemeManagerPage(
            config = state.system.themeManager,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(themeManager = fn(it.themeManager)) } }
        )

        HyperGoSubPage.SUB_SCREEN -> SubScreenPage(
            config = state.system.subScreen,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(subScreen = fn(it.subScreen)) } },
            onRestartSubScreen = { viewModel.restartScopes(listOf(RestartScope.REAR_DISPLAY)) }
        )

        HyperGoSubPage.ISLAND4_FLASHLIGHT -> Island4AndFlashlightPage(
            config = state.system.island4,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(island4 = fn(it.island4)) } }
        )

        HyperGoSubPage.NOTIF_CONTROL_CENTER -> NotifAndControlCenterPage(
            config = state.system.notifCc,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(notifCc = fn(it.notifCc)) } }
        )

        HyperGoSubPage.HYPER_AI -> HyperAiPage(
            config = state.system.hyperAi,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(hyperAi = fn(it.hyperAi)) } }
        )

        HyperGoSubPage.BLUETOOTH_AUDIO -> BluetoothAndAudioPage(
            config = state.system.connectAudio,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(connectAudio = fn(it.connectAudio)) } }
        )

        HyperGoSubPage.CARWITH_CONNECT -> CarWithConnectPage(
            config = state.system.connectAudio,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(connectAudio = fn(it.connectAudio)) } }
        )

        HyperGoSubPage.HYPER_CONNECT -> HyperConnectPage(
            config = state.system.connectAudio,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(connectAudio = fn(it.connectAudio)) } }
        )

        HyperGoSubPage.COMM_MODEM -> CommAndModemPage(
            config = state.system.commModem,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(commModem = fn(it.commModem)) } }
        )

        HyperGoSubPage.MODEM_NETWORK -> ModemAndNetworkPage(
            config = state.system.commModem,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(commModem = fn(it.commModem)) } }
        )

        HyperGoSubPage.SHARE_SEARCH -> ShareAndSearchPage(
            config = state.system.shareSearchNfc,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(shareSearchNfc = fn(it.shareSearchNfc)) } }
        )

        HyperGoSubPage.NFC_ROAMING -> NfcAndRoamingPage(
            config = state.system.shareSearchNfc,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(shareSearchNfc = fn(it.shareSearchNfc)) } }
        )

        HyperGoSubPage.UTILITIES_IME -> UtilitiesAndImePage(
            config = state.system.utilitiesIme,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(utilitiesIme = fn(it.utilitiesIme)) } }
        )

        HyperGoSubPage.ANTIFRAUD_TELEMETRY -> AntiFraudAndTelemetryPage(
            config = state.system.security,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(security = fn(it.security)) } }
        )

        HyperGoSubPage.SECURITY_CENTER_UI -> SecurityCenterUiPage(
            config = state.system.security,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(security = fn(it.security)) } }
        )

        HyperGoSubPage.COREPATCH_INSTALL -> CorePatchAndInstallPage(
            config = state.system.framework,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(framework = fn(it.framework)) } }
        )

        HyperGoSubPage.DISPLAY_SECURITY -> DisplayAndSecurityPage(
            config = state.system.framework,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(framework = fn(it.framework)) } }
        )

        HyperGoSubPage.BACKGROUND_THERMAL -> {
            val wifiStaticIpState by viewModel.wifiStaticIpState.collectAsStateWithLifecycle()
            val wirelessAdbBusy by viewModel.wirelessAdbBusy.collectAsStateWithLifecycle()
            BackgroundAndThermalPage(
                config = state.system.framework,
                wifiStaticIpState = wifiStaticIpState,
                wirelessAdbBusy = wirelessAdbBusy,
                contentPadding = innerPadding,
                modifier = contentModifier,
                onUpdate = { fn -> viewModel.updateSystem { it.copy(framework = fn(it.framework)) } },
                onRefreshWirelessAdb = viewModel::refreshWirelessAdbState,
                onToggleFixedTcpPort = viewModel::setFixedTcpPortEnabled,
                onUpdateFixedTcpPortNumber = viewModel::updateFixedTcpPortNumber,
                onApplyWifiStaticIp = viewModel::applyCurrentWifiStaticIp,
                onRestoreWifiDhcp = viewModel::restoreCurrentWifiDhcp
            )
        }

        HyperGoSubPage.GESTURE_NAV -> GestureAndNavPage(
            config = state.system.gestureNav,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(gestureNav = fn(it.gestureNav)) } }
        )

        HyperGoSubPage.TELECOM -> TelecomPage(
            config = state.system.telecom,
            connectConfig = state.system.connectAudio,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(telecom = fn(it.telecom)) } },
            onUpdateConnect = { fn -> viewModel.updateSystem { it.copy(connectAudio = fn(it.connectAudio)) } }
        )

        HyperGoSubPage.SETTINGS_ENHANCE -> SettingsEnhancePage(
            config = state.system.settingsStorage,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(settingsStorage = fn(it.settingsStorage)) } }
        )

        HyperGoSubPage.STORAGE_FILES -> StorageAndFilesPage(
            config = state.system.settingsStorage,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = { fn -> viewModel.updateSystem { it.copy(settingsStorage = fn(it.settingsStorage)) } }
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

        HyperGoSubPage.DIAGNOSTICS_LOGS -> DiagnosticsAndLogsPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdateEngineering = { fn ->
                viewModel.updateSystem { it.copy(engineering = fn(it.engineering)) }
            },
            onRefreshDiagnostics = viewModel::refreshDiagnostics,
            onClearLogs = viewModel::clearLogs,
            onClearReflectionCache = viewModel::clearReflectCaches,
            onRebuildDexKitCache = viewModel::rebuildDexKitCache,
            onClearNativeHomeFuse = viewModel::clearNativeHomeFuse,
            onRunTerminalCommand = viewModel::runDiagnosticTerminalCommand,
            onBuildReport = viewModel::buildDiagnosticReportText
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

/** Moves a screen back a little while another one covers it. */
@Composable
private fun Modifier.pushedBack(covered: Boolean, gestureProgress: Float, enabled: Boolean): Modifier {
    val coveredFraction by animateFloatAsState(
        targetValue = if (covered && enabled) 1f else 0f,
        animationSpec = folmeSpring(damping = 0.92f, response = 0.30f),
        label = "parallax_depth"
    )
    val depth = (coveredFraction * (1f - gestureProgress)).coerceIn(0f, 1f)
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return this
        .graphicsLayer {
            if (depth > 0.001f) {
                if (isMiuix) {
                    // Pure HyperOS horizontal -25% parallax without shrinking scale
                    translationX = -pushDirection * size.width * 0.25f * depth
                } else {
                    val s = 1f - 0.03f * depth
                    scaleX = s
                    scaleY = s
                    translationX = -pushDirection * size.width * 0.06f * depth
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (depth > 0.005f) drawRect(Color.Black.copy(alpha = 0.12f * depth))
        }
}

@Composable
private fun importMessage(prompt: ImportPrompt): String {
    val message = stringResource(R.string.import_confirm_message, prompt.changedSettings)
    if (prompt.backup.exportedAt <= 0L) return message
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(prompt.backup.exportedAt))
    return stringResource(R.string.import_backup_date, date) + "\n\n" + message
}

@Composable
private fun PresetsSelectionSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onSelectPreset: (HyperGoPreset) -> Unit
) {
    HyperGoBottomSheet(
        show = show,
        title = stringResource(R.string.recommended_presets),
        onDismiss = onDismiss
    ) {
        HyperGoPreset.entries.forEach { preset ->
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(preset.titleRes),
                    summary = stringResource(preset.subtitleRes),
                    onClick = { onSelectPreset(preset) }
                )
            }
        }
    }
}
