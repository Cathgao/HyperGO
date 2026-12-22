package com.eggfine.hypergo

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.HyperGoViewModel
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoApplyScopeBanner
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.HyperGoSubPageScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoTheme
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.screens.AboutScreen
import com.eggfine.hypergo.ui.screens.ModulesScreen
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.SinOutEasing
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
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
    val context = LocalContext.current
    val snackbarScope = rememberCoroutineScope()
    val miuixSnackbarHostState = remember { SnackbarHostState() }

    val showFeedback: (String) -> Unit = remember(uiStyle, context, snackbarScope, miuixSnackbarHostState) {
        { message ->
            if (message.isNotBlank()) {
                if (uiStyle == UiStyle.MIUIX) {
                    snackbarScope.launch {
                        miuixSnackbarHostState.showSnackbar(message)
                    }
                } else {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(state.feedbackMessage, uiStyle) {
        val msg = state.feedbackMessage
        if (uiStyle == UiStyle.MIUIX && !msg.isNullOrBlank()) {
            viewModel.clearFeedbackMessage()
            snackbarScope.launch {
                miuixSnackbarHostState.showSnackbar(msg)
            }
        }
    }

    var pendingImportFileName by remember { mutableStateOf<String?>(null) }
    var showPresetsSheet by remember { mutableStateOf(false) }
    var pendingPresetConfirm by remember { mutableStateOf<HyperGoPreset?>(null) }
    var pendingConfirmRestart by remember { mutableStateOf<RestartTarget?>(null) }
    var pendingResetSubPage by remember { mutableStateOf<HyperGoSubPage?>(null) }

    var retainedPreset by remember { mutableStateOf(HyperGoPreset.entries.first()) }
    pendingPresetConfirm?.let { retainedPreset = it }

    var retainedRestartTarget by remember { mutableStateOf(RestartTarget.entries.first()) }
    pendingConfirmRestart?.let { retainedRestartTarget = it }

    var retainedResetPage by remember { mutableStateOf(HyperGoSubPage.CLOCK_FONT) }
    pendingResetSubPage?.let { retainedResetPage = it }

    val modulesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val aboutListState = rememberLazyListState()

    var retainedSubPage by remember { mutableStateOf(state.activeSubPage) }
    if (state.activeSubPage != null) {
        retainedSubPage = state.activeSubPage
    }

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

    LaunchedEffect(state.highlightedItemTitle) {
        if (state.highlightedItemTitle != null) {
            delay(2400L)
            viewModel.consumeHighlightedItem()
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
            viewModel.importBackupFromUri(uri)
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
            LocalHighlightedItemTitle provides state.highlightedItemTitle,
            LocalHyperGoFeedback provides showFeedback
        ) {
            @Composable
            fun AppLayersAndDialogs() {
                val isMiuix = uiStyle == UiStyle.MIUIX
                // Sub-pages come in from the end edge: right in LTR, left in RTL.
                val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                val bgActiveFraction by animateFloatAsState(
                    targetValue = if (state.activeSubPage != null && (isMiuix || state.predictiveBackEnabled)) 1f else 0f,
                    animationSpec = folmeSpring(damping = 0.92f, response = 0.30f),
                    label = "home_parallax_depth"
                )
                val gestureProgress = if (state.predictiveBackEnabled) predictiveBackProgress else 0f
                val effectiveDepth = if (isMiuix || state.predictiveBackEnabled) {
                    (bgActiveFraction * (1f - gestureProgress)).coerceIn(0f, 1f)
                } else {
                    0f
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Layer 0: Persistent Main Tab Scaffold
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (effectiveDepth > 0.001f) {
                                    if (isMiuix) {
                                        // Pure HyperOS horizontal -25% parallax without shrinking scale
                                        translationX = -pushDirection * size.width * 0.25f * effectiveDepth
                                    } else {
                                        val s = 1f - 0.03f * effectiveDepth
                                        scaleX = s
                                        scaleY = s
                                        translationX = -pushDirection * size.width * 0.06f * effectiveDepth
                                    }
                                }
                            }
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
                            onSelectRestartTarget = handleRestartTargetSelected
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
                                    onApplyPreset = viewModel::applyPreset,
                                    onOpenSubPage = viewModel::openSubPage,
                                    onOpenSubPageFromSearch = viewModel::openSubPageFromSearch,
                                    onApplyPendingRestart = { viewModel.applyPendingScopeRestart(relaunch = false) },
                                    onDismissPendingRestart = viewModel::dismissPendingScopeRestart,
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

                        if (effectiveDepth > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.12f * effectiveDepth))
                            )
                        }
                    }

                    // Layer 1: SubPage Overlay (100% opaque Folme push/pop in Miuix, zero alpha fade)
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

                    AnimatedVisibility(
                        visible = state.activeSubPage != null,
                        enter = enterTransition,
                        exit = exitTransition
                    ) {
                        val displaySubPage = state.activeSubPage ?: retainedSubPage
                        if (displaySubPage != null) {
                            val useGesturePreview = state.predictiveBackEnabled && predictiveBackProgress > 0.001f
                            val swipeCorner = if (useGesturePreview) (20f * predictiveBackProgress).dp else 0.dp
                            val swipeShape = remember(swipeCorner) { HyperGoSquircleShape(swipeCorner) }
                            val subPageOpaqueBg = if (isMiuix) {
                                MiuixTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.background
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (useGesturePreview) {
                                            val dir = if (backSwipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                            val s = 1f - 0.06f * predictiveBackProgress
                                            scaleX = s
                                            scaleY = s
                                            translationX = dir * size.width * 0.16f * predictiveBackProgress
                                            shadowElevation = 18f * (1f - predictiveBackProgress * 0.3f)
                                        } else {
                                            shadowElevation = 16f
                                        }
                                    }
                                    .let { base ->
                                        if (useGesturePreview) base.clip(swipeShape) else base
                                    }
                                    .background(subPageOpaqueBg)
                            ) {
                                key(displaySubPage) {
                                    val pageScope = displaySubPage.restartableScopeOrNull()
                                    val pendingScope = state.pendingRestartScope
                                    val scopeBannerLabel = if (
                                        pendingScope != null &&
                                        pageScope != null &&
                                        pendingScope.first == pageScope.first
                                    ) {
                                        stringResource(pendingScope.second)
                                    } else {
                                        null
                                    }

                                    HyperGoSubPageScaffold(
                                        title = stringResource(displaySubPage.titleRes),
                                        onBack = viewModel::navigateBack,
                                        onResetPage = { pendingResetSubPage = displaySubPage },
                                        restartTargets = RestartTarget.entries,
                                        onSelectRestartTarget = handleRestartTargetSelected,
                                        bottomFloatingBar = if (scopeBannerLabel != null) {
                                            {
                                                HyperGoApplyScopeBanner(
                                                    visible = true,
                                                    targetLabel = scopeBannerLabel,
                                                    onDismissClick = viewModel::dismissPendingScopeRestart,
                                                    onApplyClick = { viewModel.applyPendingScopeRestart(relaunch = true) }
                                                )
                                            }
                                        } else {
                                            null
                                        }
                                    ) { innerPadding, contentModifier ->
                                        SubPageBody(
                                            subPage = displaySubPage,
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
                            modifier = Modifier.padding(
                                bottom = if (state.activeSubPage == null) 64.dp else 0.dp
                            )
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
            bannerMessage = state.feedbackMessage,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.MOBILE -> MobileNetworkPage(
            config = state.statusBar,
            bannerMessage = state.feedbackMessage,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport
        )

        HyperGoSubPage.STACKED_SIGNAL -> StackedSignalPage(
            config = state.statusBar,
            bannerMessage = state.feedbackMessage,
            contentPadding = innerPadding,
            modifier = contentModifier,
            onUpdate = viewModel::updateStatusBar,
            onImportFile = requestFileImport,
            onOpenMobilePage = { viewModel.openSubPage(HyperGoSubPage.MOBILE) }
        )

        HyperGoSubPage.WIFI -> WifiIconPage(
            config = state.statusBar,
            bannerMessage = state.feedbackMessage,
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
            onRestartSubScreen = viewModel::restartSubScreenScope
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
            onClearCachesAndFuse = viewModel::clearReflectCaches,
            onRebuildDexKitCache = viewModel::rebuildDexKitCache,
            onClearNativeHomeFuse = viewModel::clearNativeHomeFuse,
            onRunTerminalCommand = viewModel::runDiagnosticTerminalCommand,
            onBuildReport = viewModel::buildDiagnosticReportText
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetsSelectionSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onSelectPreset: (HyperGoPreset) -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            OverlayBottomSheet(
                show = show,
                title = stringResource(R.string.recommended_presets),
                endAction = {
                    MiuixIconButton(
                        onClick = onDismiss,
                        backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 16.dp,
                        minHeight = 32.dp,
                        minWidth = 32.dp
                    ) {
                        MiuixIcon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                backgroundColor = MiuixTheme.colorScheme.surface,
                onDismissRequest = onDismiss,
                insideMargin = DpSize(12.dp, 0.dp),
                defaultWindowInsetsPadding = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                ) {
                    HyperGoPreset.entries.forEachIndexed { idx, preset ->
                        if (idx > 0) {
                            Spacer(Modifier.height(10.dp))
                        }
                        MiuixCard(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ArrowPreference(
                                title = stringResource(preset.titleRes),
                                summary = stringResource(preset.subtitleRes),
                                onClick = { onSelectPreset(preset) }
                            )
                        }
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            if (!show) return
            ModalBottomSheet(onDismissRequest = onDismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp)
                ) {
                    M3Text(
                        text = stringResource(R.string.recommended_presets),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column {
                            HyperGoPreset.entries.forEachIndexed { idx, preset ->
                                if (idx > 0) HyperGoDivider()
                                HyperGoActionItem(
                                    title = stringResource(preset.titleRes),
                                    summary = stringResource(preset.subtitleRes),
                                    onClick = { onSelectPreset(preset) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
