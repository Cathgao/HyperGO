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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoMessage
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.HyperGoViewModel
import com.eggfine.hypergo.ui.ImportPrompt
import com.eggfine.hypergo.ui.MainLight
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.HyperGoSubPageScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoTheme
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalOnHighlightShown
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.MainTopBar
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.light.LocalLightCovered
import com.eggfine.hypergo.ui.light.VersionLight
import com.eggfine.hypergo.ui.screens.AboutScreen
import com.eggfine.hypergo.ui.screens.AppearancePage
import com.eggfine.hypergo.ui.screens.LightActions
import com.eggfine.hypergo.ui.screens.LightWorkshopDialogs
import com.eggfine.hypergo.ui.screens.LightWorkshopPage
import com.eggfine.hypergo.ui.screens.CategoryPage
import com.eggfine.hypergo.ui.screens.FeaturesScreen
import com.eggfine.hypergo.ui.screens.HomeScreen
import com.eggfine.hypergo.ui.screens.ModifiedSettingsPage
import com.eggfine.hypergo.ui.screens.PendingChangesBar
import com.eggfine.hypergo.ui.screens.PendingChangesSheet
import com.eggfine.hypergo.ui.screens.PinSheet
import com.eggfine.hypergo.ui.screens.SearchResults
import com.eggfine.hypergo.ui.screens.SettingsScreen
import com.eggfine.hypergo.ui.screens.StatusActions
import com.eggfine.hypergo.ui.screens.UpdateActions
import com.eggfine.hypergo.ui.screens.engineering.AdvancedToolsPage
import com.eggfine.hypergo.ui.screens.engineering.FullLogPage
import com.eggfine.hypergo.ui.screens.engineering.RunRecordPage
import com.eggfine.hypergo.ui.screens.engineering.ScopeAndHotReloadPage
import com.eggfine.hypergo.ui.screens.modules.SmallScreenPage
import com.eggfine.hypergo.ui.screens.modules.AdsPage
import com.eggfine.hypergo.ui.screens.modules.AntiFraudPage
import com.eggfine.hypergo.ui.screens.modules.AppStorePage
import com.eggfine.hypergo.ui.screens.modules.BackGesturePage
import com.eggfine.hypergo.ui.screens.modules.BackgroundAndPerformancePage
import com.eggfine.hypergo.ui.screens.modules.BluetoothHeadsetsPage
import com.eggfine.hypergo.ui.screens.modules.BrowserAndDownloadsPage
import com.eggfine.hypergo.ui.screens.modules.CallsAndMessagesPage
import com.eggfine.hypergo.ui.screens.modules.CarWithPage
import com.eggfine.hypergo.ui.screens.modules.DisplayAndSoundPage
import com.eggfine.hypergo.ui.screens.modules.FilesAndBackupPage
import com.eggfine.hypergo.ui.screens.modules.FloatingWindowsPage
import com.eggfine.hypergo.ui.screens.modules.FontWorkshopPage
import com.eggfine.hypergo.ui.screens.modules.MyDevicePage
import com.eggfine.hypergo.ui.screens.modules.GestureBarPage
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
import com.eggfine.hypergo.ui.screens.titleRes
import com.eggfine.hypergo.ui.status
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.SinOutEasing
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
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
                appearance = state.appearance,
                themeMode = state.themeMode
            )
        }
    }
}

@Composable
private fun HyperGoAppContent(
    viewModel: HyperGoViewModel,
    appearance: Appearance,
    themeMode: ThemeMode
) {
    val uiStyle = appearance.theme.uiStyle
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
    var pinSheetPage by remember { mutableStateOf<HyperGoSubPage?>(null) }

    var retainedPreset by remember { mutableStateOf(HyperGoPreset.entries.first()) }
    pendingPresetConfirm?.let { retainedPreset = it }

    var retainedRestartTarget by remember { mutableStateOf(RestartTarget.entries.first()) }
    pendingConfirmRestart?.let { retainedRestartTarget = it }

    var retainedResetPage by remember { mutableStateOf(HyperGoSubPage.LAYOUT) }
    pendingResetSubPage?.let { retainedResetPage = it }

    var retainedPinPage by remember { mutableStateOf(HyperGoSubPage.LAYOUT) }
    pinSheetPage?.let { retainedPinPage = it }

    var retainedRisk by remember { mutableStateOf(RiskySetting.entries.first()) }
    state.riskPrompt?.let { retainedRisk = it.setting }

    var retainedImport by remember { mutableStateOf<ImportPrompt?>(null) }
    state.importPrompt?.let { retainedImport = it }

    val homeScrollState = rememberScrollState()
    val featuresListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val aboutScrollState = rememberScrollState()

    val version = remember { VersionLight() }
    LaunchedEffect(state.selectedTab) {
        if (state.selectedTab != HyperGoTab.ABOUT) version.close()
    }

    // Pages on screen: the open ones in order, then those that are still sliding away.
    var pageLayers by remember { mutableStateOf(state.pageStack) }
    pageLayers = state.pageStack + pageLayers.filter { it !in state.pageStack }

    val predictiveBackAnim = remember { Animatable(0f) }
    var backGesturePage by remember { mutableStateOf<HyperGoSubPage?>(null) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    LaunchedEffect(state.predictiveBackEnabled, pageLayers.isEmpty()) {
        if (!state.predictiveBackEnabled || pageLayers.isEmpty()) {
            backGesturePage = null
            predictiveBackAnim.snapTo(0f)
        }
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

    val handleRestartTargetSelected: (RestartTarget) -> Unit = { target ->
        if (target.needsConfirm) {
            pendingConfirmRestart = target
        } else {
            viewModel.restartTarget(target)
        }
    }

    HyperGoTheme(appearance = appearance, themeMode = themeMode) {
        CompositionLocalProvider(
            LocalOnHighlightShown provides viewModel::consumeHighlightedItem,
            LocalHyperGoFeedback provides showFeedback
        ) {
            val navigationBarHeight = when {
                state.activeSubPage != null || version.isOpen -> 0.dp
                appearance.theme == AppTheme.CLASSIC -> 64.dp
                else -> 80.dp
            }
            val snackbarBottomPadding = navigationBarHeight +
                (if (state.pendingChanges.isEmpty()) 0.dp else pendingBarHeight)

            @Composable
            fun AppLayersAndDialogs() {
                val isMiuix = uiStyle == UiStyle.MIUIX
                var layersStarted by remember { mutableStateOf(false) }
                LifecycleResumeEffect(Unit) {
                    viewModel.refreshToday()
                    viewModel.refreshHookReports()
                    onPauseOrDispose {}
                }
                val festivity = remember(state.festival) { state.festival?.let { Festivity(it) } }
                if (festivity != null) {
                    LaunchedEffect(festivity, state.status) {
                        if (state.status != ModuleStatus.ACTIVE) return@LaunchedEffect
                        // The arrows can be seen for a moment before they turn into a tree.
                        delay(TREE_DELAY_MS)
                        festivity.isRaised = true
                    }
                }
                val backGestureScope = rememberCoroutineScope()
                // Sub-pages come in from the end edge: right in LTR, left in RTL.
                val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                val readGestureProgress: () -> Float = remember(state.predictiveBackEnabled, predictiveBackAnim) {
                    { if (state.predictiveBackEnabled) predictiveBackAnim.value else 0f }
                }
                val rootCoveredDepth = rememberPushedBackDepth(
                    covered = state.pageStack.isNotEmpty(),
                    gestureProgress = {
                        val activeOrExiting = state.pageStack.firstOrNull() ?: backGesturePage
                        if (state.pageStack.size <= 1 && activeOrExiting != null && activeOrExiting == backGesturePage) {
                            readGestureProgress()
                        } else {
                            0f
                        }
                    },
                    enabled = isMiuix || state.predictiveBackEnabled
                )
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
                            .pushedBackTransform(rootCoveredDepth)
                    ) {
                        // Keep the background shader/snow paused until exiting subpages finish sliding out,
                        // avoiding a heavy shader/canvas wake-up spike on frame 0 of pop animations.
                        val isCovered = pageLayers.isNotEmpty() ||
                            (state.isSearching && appearance.theme == AppTheme.GLASS)
                        CompositionLocalProvider(LocalLightCovered provides isCovered, LocalFestivity provides festivity) {
                            MainPages(
                                viewModel = viewModel,
                                state = state,
                                version = version,
                                homeScrollState = homeScrollState,
                                featuresListState = featuresListState,
                                settingsListState = settingsListState,
                                aboutScrollState = aboutScrollState,
                                pendingBar = pendingBar,
                                onOpenPresets = { showPresetsSheet = true },
                                onRestart = handleRestartTargetSelected,
                                onExportBackup = {
                                    backupExportLauncher.launch(BackupAndRestoreHelper.defaultBackupFileName())
                                },
                                onImportBackup = {
                                    backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        }
                    }
                    // Sibling GPU-only scrim avoids invalidating Layer 0's `layerBackdrop` draw scope each frame.
                    PushedBackScrim(rootCoveredDepth)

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
                                if (visibility.isIdle && !visibility.currentState) {
                                    pageLayers -= page
                                    if (backGesturePage == page) {
                                        backGesturePage = null
                                        predictiveBackAnim.snapTo(0f)
                                    }
                                }
                            }
                            val subPageDepth = rememberPushedBackDepth(
                                covered = depth >= 0 && !isTop,
                                gestureProgress = {
                                    val isDirectlyUnderActive = depth == state.pageStack.lastIndex - 1
                                    val isDirectlyUnderExiting = depth == state.pageStack.lastIndex &&
                                        backGesturePage != null && backGesturePage != page
                                    if (isDirectlyUnderActive || isDirectlyUnderExiting) readGestureProgress() else 0f
                                },
                                enabled = isMiuix || state.predictiveBackEnabled
                            )
                            val pageGestureProgress: () -> Float = remember(page, readGestureProgress) {
                                { if (backGesturePage == page) readGestureProgress() else 0f }
                            }
                            AnimatedVisibility(
                                visibleState = visibility,
                                enter = enterTransition,
                                exit = exitTransition
                            ) {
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
                                            val p = pageGestureProgress()
                                            if (p > 0.001f) {
                                                val dir = if (backSwipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                                val s = 1f - 0.06f * p
                                                scaleX = s
                                                scaleY = s
                                                translationX = dir * size.width * 0.16f * p
                                                shape = PREDICTIVE_BACK_CORNER_SHAPES[(p * 20f).toInt().coerceIn(0, 20)]
                                                clip = true
                                            } else {
                                                clip = false
                                            }
                                        }
                                        .pushedBackTransform(subPageDepth)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(subPageOpaqueBg)
                                    ) {
                                        val highlighted = state.highlightedRow.takeIf { isTop }
                                        CompositionLocalProvider(
                                            LocalHighlightedRow provides highlighted,
                                            LocalHighlightedItemTitle provides highlighted?.takeIf { it.group == null }?.title
                                        ) {
                                            HyperGoSubPageScaffold(
                                                title = stringResource(page.titleRes),
                                                onBack = viewModel::navigateBack,
                                                onResetPage = { pendingResetSubPage = page }.takeIf { SettingCatalog.onPage(page).isNotEmpty() },
                                                onPin = { pinSheetPage = page }.takeIf { page in HomeCategory.settingPages },
                                                isPinned = state.pinned.any { it.page == page },
                                                restartTargets = if (page == HyperGoSubPage.LIGHT_WORKSHOP) emptyList() else RestartTarget.entries,
                                                onSelectRestartTarget = handleRestartTargetSelected,
                                                onSave = { viewModel.saveLightDraft() }.takeIf { page == HyperGoSubPage.LIGHT_WORKSHOP },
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
                                    PushedBackScrim(subPageDepth)
                                }
                            }
                        }
                    }
                    SideEffect { layersStarted = true }

                    // Composed after everything that is below the open page, so that this page goes first.
                    if (state.activeSubPage != null) {
                        val activePage = state.activeSubPage
                        PageBackHandler(
                            showsPreview = state.predictiveBackEnabled,
                            onProgress = { progress, edge ->
                                if (backGesturePage != activePage) backGesturePage = activePage
                                if (edge != null) backSwipeEdge = edge
                                backGestureScope.launch { predictiveBackAnim.snapTo(progress) }
                            },
                            onCancel = {
                                backGestureScope.launch {
                                    predictiveBackAnim.animateTo(
                                        0f,
                                        folmeSpring(damping = 0.92f, response = 0.26f)
                                    )
                                    if (backGesturePage == activePage) backGesturePage = null
                                }
                            },
                            onBack = viewModel::navigateBack
                        )
                    }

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
                PinSheet(
                    show = pinSheetPage != null,
                    page = retainedPinPage,
                    pinned = state.pinned,
                    onSetPinned = viewModel::setPinned,
                    onDismiss = { pinSheetPage = null }
                )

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

private const val TREE_DELAY_MS = 450L

private val PREDICTIVE_BACK_CORNER_SHAPES: Array<RoundedCornerShape> =
    Array(21) { RoundedCornerShape(it.dp) }

/** Closes the open page. With [showsPreview] the page follows the gesture before it closes. */
@Composable
private fun PageBackHandler(
    showsPreview: Boolean,
    onProgress: (Float, edge: Int?) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    PredictiveBackHandler(enabled = showsPreview) { progressFlow ->
        try {
            progressFlow.collect { event -> onProgress(event.progress.coerceIn(0f, 1f), event.swipeEdge) }
            onBack()
        } catch (_: CancellationException) {
            onCancel()
        }
    }
    BackHandler(enabled = !showsPreview, onBack = onBack)
}

/** The four tabs, and what opens in their place: the search of the glass theme and the version menu. */
@Composable
private fun MainPages(
    viewModel: HyperGoViewModel,
    state: HyperGoUiState,
    version: VersionLight,
    homeScrollState: ScrollState,
    featuresListState: LazyListState,
    settingsListState: LazyListState,
    aboutScrollState: ScrollState,
    pendingBar: @Composable () -> Unit,
    onOpenPresets: () -> Unit,
    onRestart: (RestartTarget) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val tab = state.selectedTab
    val appearance = state.appearance
    val showsVersions = tab == HyperGoTab.ABOUT && version.isOpen
    val resources = LocalResources.current

    BackHandler(enabled = showsVersions, onBack = version::close)
    // The glass search closes itself.
    BackHandler(
        enabled = appearance.theme != AppTheme.GLASS && (state.isSearching || state.searchQuery.isNotEmpty()),
        onBack = viewModel::closeSearch
    )

    val topBar = when (tab) {
        HyperGoTab.HOME -> MainTopBar(
            title = stringResource(R.string.app_name),
            isCompact = appearance.hasPageLight,
            onSearch = viewModel::openSearch,
            restartTargets = RestartTarget.entries,
            onRestart = onRestart
        )

        HyperGoTab.FEATURES -> MainTopBar(
            title = stringResource(R.string.tab_features),
            onPresets = onOpenPresets,
            restartTargets = RestartTarget.entries,
            onRestart = onRestart
        )

        HyperGoTab.SETTINGS -> MainTopBar(
            title = stringResource(R.string.tab_settings),
            restartTargets = RestartTarget.entries,
            onRestart = onRestart
        )

        HyperGoTab.ABOUT -> when {
            showsVersions -> MainTopBar(title = stringResource(version.titleRes), onBack = version::close)
            appearance.theme == AppTheme.CLASSIC && !appearance.hasPageLight ->
                MainTopBar(title = stringResource(R.string.tab_about))
            // The logo reaches up to the top of the screen.
            else -> null
        }
    }

    HyperGoScaffold(
        topBar = topBar,
        selectedTab = tab,
        onTabSelected = viewModel::selectTab,
        onSearch = viewModel::openSearch,
        showNavigation = !showsVersions,
        background = if (appearance.hasPageLight) {
            {
                MainLight(
                    tab = tab,
                    status = state.status,
                    version = version.takeIf { tab == HyperGoTab.ABOUT },
                    scrolled = {
                        when (tab) {
                            HyperGoTab.HOME -> homeScrollState.value.toFloat()
                            HyperGoTab.ABOUT -> aboutScrollState.value.toFloat()
                            else -> 0f
                        }
                    }
                )
            }
        } else {
            null
        },
        bottomFloatingBar = pendingBar.takeIf { tab != HyperGoTab.ABOUT }
    ) { innerPadding, contentModifier ->
        when (tab) {
            HyperGoTab.HOME -> HomeScreen(
                state = state,
                contentPadding = innerPadding,
                modifier = contentModifier,
                scrollState = homeScrollState,
                statusActions = StatusActions(
                    onShowReason = {
                        viewModel.openSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS)
                    },
                    onResume = { viewModel.setModuleEnabled(true) },
                    onCheckAgain = viewModel::refreshFramework,
                    onAddScopes = { viewModel.requestMissingScopes(ModuleScopes.missing(state.framework.scopes)) }
                ),
                updateActions = UpdateActions(
                    onIgnore = viewModel::ignoreUpdate,
                    onDownload = viewModel::downloadUpdate,
                    onCancel = viewModel::cancelUpdateDownload,
                    onInstall = viewModel::installUpdate
                ),
                onRebootPhone = { onRestart(RestartTarget.REBOOT) },
                onOpenFeatures = { viewModel.selectTab(HyperGoTab.FEATURES) },
                onOpenSubPage = viewModel::openSubPage,
                onOpenSubPageAt = viewModel::openSubPageAt,
                onUpdateStatusBar = viewModel::updateStatusBar,
                onUpdateSystem = viewModel::updateSystem
            )

            HyperGoTab.FEATURES -> FeaturesScreen(
                state = state,
                contentPadding = innerPadding,
                modifier = contentModifier,
                listState = featuresListState,
                onSearchQueryChange = viewModel::setSearchQuery,
                onOpenSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onOpenSubPage = viewModel::openSubPage,
                onOpenSubPageAt = viewModel::openSubPageAt,
                onUpdateStatusBar = viewModel::updateStatusBar,
                onUpdateSystem = viewModel::updateSystem
            )

            HyperGoTab.SETTINGS -> SettingsScreen(
                state = state,
                contentPadding = innerPadding,
                modifier = contentModifier,
                listState = settingsListState,
                onThemeModeSelected = viewModel::setThemeMode,
                onPredictiveBackChange = viewModel::setPredictiveBackEnabled,
                onModuleEnabledChange = viewModel::setModuleEnabled,
                onUpdateCheckChange = viewModel::setUpdateCheckEnabled,
                onHideLauncherIconChange = viewModel::setHideLauncherIcon,
                onOpenSubPage = viewModel::openSubPage,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onResetStatusBarConfig = viewModel::resetStatusBarConfig,
                onResetAllConfig = viewModel::resetAllConfig
            )

            HyperGoTab.ABOUT -> AboutScreen(
                state = state,
                contentPadding = innerPadding,
                modifier = contentModifier,
                scrollState = aboutScrollState,
                version = version,
                onRefreshFramework = viewModel::refreshFramework,
                onRefreshStars = viewModel::refreshStars,
                onOpenSubPage = viewModel::openSubPage,
                onOpenSubPageAt = viewModel::openSubPageAt
            )
        }
    }

    if (appearance.theme == AppTheme.GLASS) {
        val scrollState = rememberScrollState()
        GlassSearchOverlay(
            expanded = state.isSearching,
            onDismissRequest = viewModel::closeSearch,
            label = stringResource(R.string.search_placeholder),
            scrollOffset = { scrollState.value.toFloat() }
        ) { query ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .statusBarsPadding()
                    // The search bar lies on top of the results.
                    .padding(top = GlassSearchOverlayDefaults.BarHeight + 12.dp, bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                SearchResults(
                    query = query,
                    state = state,
                    onOpenPage = viewModel::openSubPage,
                    onOpenPageAt = viewModel::openSubPageAt,
                    onUpdateStatusBar = viewModel::updateStatusBar,
                    onUpdateSystem = viewModel::updateSystem
                )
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

        HyperGoSubPage.GESTURE_BAR -> GestureBarPage(
            config = state.system,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateSystem
        )

        HyperGoSubPage.SMALL_SCREEN -> SmallScreenPage(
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

        HyperGoSubPage.NOTIF_CONTROL_CENTER -> NotificationsAndControlCenterPage(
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
            WirelessDebuggingPage(
                config = state.system,
                wifiStaticIpState = wifiStaticIpState,
                wirelessAdbBusy = wirelessAdbBusy,
                contentPadding = innerPadding,
                modifier = contentModifier,
                onUpdate = viewModel::updateSystem,
                onRefreshWirelessAdb = viewModel::refreshWirelessAdbState,
                onToggleFixedTcpPort = viewModel::setFixedTcpPortEnabled,
                onUpdateFixedTcpPortNumber = viewModel::updateFixedTcpPortNumber,
                onApplyWifiStaticIp = viewModel::applyCurrentWifiStaticIp,
                onRestoreWifiDhcp = viewModel::restoreCurrentWifiDhcp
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
            onExport = viewModel::exportReport
        )

        HyperGoSubPage.FULL_LOG -> FullLogPage(
            log = state.fullLog,
            contentPadding = innerPadding,
            modifier = contentModifier
        )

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

        HyperGoSubPage.MODIFIED -> ModifiedSettingsPage(
            state = state,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onOpen = { entry -> viewModel.openSetting(entry) },
            onRestore = viewModel::restoreSetting
        )
    }
}

/** Returns a draw-phase-only depth reader so animations never recompose or re-record backdrops. */
@Composable
private fun rememberPushedBackDepth(
    covered: Boolean,
    gestureProgress: () -> Float,
    enabled: Boolean
): () -> Float {
    val coveredFraction = animateFloatAsState(
        targetValue = if (covered && enabled) 1f else 0f,
        animationSpec = folmeSpring(damping = 0.92f, response = 0.30f),
        label = "parallax_depth"
    )
    return remember(coveredFraction, gestureProgress) {
        { (coveredFraction.value * (1f - gestureProgress())).coerceIn(0f, 1f) }
    }
}

/** Moves a screen back a little while another one covers it (pure GPU transform). */
@Composable
private fun Modifier.pushedBackTransform(depthReader: () -> Float): Modifier {
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return graphicsLayer {
        val depth = depthReader()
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
}

/** Pure GPU-composited scrim overlay so dimming never invalidates the underlying layer's draw scope. */
@Composable
private fun PushedBackScrim(depthReader: () -> Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = (depthReader() * 0.12f).coerceIn(0f, 1f)
            }
            .background(Color.Black)
    )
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
