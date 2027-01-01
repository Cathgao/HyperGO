package com.eggfine.hypergo

import androidx.compose.ui.platform.LocalResources
import android.graphics.Color as AndroidColor
import android.content.ClipboardManager
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.BackupAndRestoreHelper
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
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingRules
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.HyperGoSubPageScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoTheme
import com.eggfine.hypergo.ui.designsystem.LocalHighlightTracker
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalOnHighlightShown
import com.eggfine.hypergo.ui.designsystem.LocalPageCovered
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.offerUndo
import com.eggfine.hypergo.ui.designsystem.PageBackHandler
import com.eggfine.hypergo.ui.designsystem.pushedBack
import com.eggfine.hypergo.ui.designsystem.rememberHighlightTracker
import com.eggfine.hypergo.ui.designsystem.revealRowOfTab
import com.eggfine.hypergo.ui.festive.rememberFestivity
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.light.LocalLightCovered
import com.eggfine.hypergo.ui.light.VersionLight
import com.eggfine.hypergo.ui.screens.MainPages
import com.eggfine.hypergo.ui.screens.PendingChangesBar
import com.eggfine.hypergo.ui.screens.PendingChangesSheet
import com.eggfine.hypergo.ui.screens.PinSheet
import com.eggfine.hypergo.ui.screens.PresetsSelectionSheet
import com.eggfine.hypergo.ui.screens.SubPageBody
import com.eggfine.hypergo.ui.screens.modules.FlymeArrival
import com.eggfine.hypergo.ui.screens.titleRes
import com.eggfine.hypergo.ui.share.ImportSheet
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.status
import kotlinx.coroutines.delay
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
    // A host that is off the screen never ends its messages. They end with this scope, and the next host starts without them.
    val snackbarScope = key(uiStyle) { rememberCoroutineScope() }
    val miuixSnackbarHostState = remember(uiStyle) { SnackbarHostState() }
    val m3SnackbarHostState = remember(uiStyle) { M3SnackbarHostState() }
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
            offerUndo(
                show = { showSnackbar(message) },
                onUndo = { viewModel.undoLastChange(message.undoId) },
                onEnd = { if (message.canUndo) viewModel.endUndoOffer(message.undoId) }
            )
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
    var presetPauses by remember { mutableStateOf("") }
    var presetTurnsOff by remember { mutableStateOf("") }
    pendingPresetConfirm?.let {
        retainedPreset = it
        val after = it.applyTo(state.config)
        presetPauses = SettingRules.newlyPausedText(LocalResources.current, state.config, after)
        presetTurnsOff = SettingRules.turnedOffText(LocalResources.current, state.config, after)
    }

    var retainedRestartTarget by remember { mutableStateOf(RestartTarget.entries.first()) }
    pendingConfirmRestart?.let { retainedRestartTarget = it }

    var retainedResetPage by remember { mutableStateOf(HyperGoSubPage.LAYOUT) }
    pendingResetSubPage?.let { retainedResetPage = it }

    var retainedPinPage by remember { mutableStateOf(HyperGoSubPage.LAYOUT) }
    pinSheetPage?.let { retainedPinPage = it }

    var retainedRisk by remember { mutableStateOf(RiskySetting.entries.first()) }
    state.riskPrompt?.let { retainedRisk = it.setting }

    var showImportSheet by remember { mutableStateOf(false) }
    val clipboardContext = LocalContext.current
    val pasteShared: () -> Unit = {
        val clipboard = clipboardContext.getSystemService(ClipboardManager::class.java)
        viewModel.readShared(clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(clipboardContext)?.toString())
    }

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

    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    /** The page that has come in all the way. Until the gesture back starts, nobody sees what lies below it. */
    var settledPage by remember { mutableStateOf<HyperGoSubPage?>(null) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    LaunchedEffect(state.predictiveBackEnabled, state.activeSubPage) {
        if (!state.predictiveBackEnabled || state.activeSubPage == null) {
            predictiveBackProgress = 0f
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
            viewModel.readSharedFrom(uri)
        }
    }

    val requestFileImport: (String, Array<String>) -> Unit = { fileName, mimeTypes ->
        pendingImportFileName = fileName
        filePickerLauncher.launch(mimeTypes)
    }

    val handleRestartTargetSelected: (RestartTarget) -> Unit = { target ->
        if (target.asksFirst) {
            pendingConfirmRestart = target
        } else {
            viewModel.restartTarget(target)
        }
    }

    HyperGoTheme(appearance = appearance, themeMode = themeMode) {
        CompositionLocalProvider(
            LocalOnHighlightShown provides viewModel::consumeHighlightedItem,
            LocalHyperGoFeedback provides showFeedback,
            LocalReplaceWithUndo provides viewModel::replace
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
                val owner = LocalLifecycleOwner.current
                LaunchedEffect(owner) {
                    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        while (true) delay(viewModel.refreshToday())
                    }
                }
                LifecycleResumeEffect(Unit) {
                    viewModel.refreshHookReports()
                    viewModel.refreshInstalledApps()
                    viewModel.refreshNews()
                    onPauseOrDispose {}
                }
                val festivity = rememberFestivity(state.festival)
                if (festivity != null) {
                    androidx.compose.runtime.SideEffect { festivity.number = state.holidayNumber }
                    LaunchedEffect(festivity, state.status) {
                        if (state.status != ModuleStatus.ACTIVE) return@LaunchedEffect
                        // The arrows can be seen for a moment before they change shape.
                        delay(FESTIVE_DELAY_MS)
                        festivity.isRaised = true
                    }
                }
                // Sub-pages come in from the end edge: right in LTR, left in RTL.
                val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                // Changes with every frame of the gesture, so it is only read where something is drawn.
                val isGestureAllowed by rememberUpdatedState(state.predictiveBackEnabled)
                val gestureProgress = remember { { if (isGestureAllowed) predictiveBackProgress else 0f } }
                val isPeeking by remember { derivedStateOf { gestureProgress() > 0.001f } }
                val topPage = state.activeSubPage
                val isTopAlone = pageLayers.size == state.pageStack.size
                val isHidden = { topPage != null && isTopAlone && settledPage == topPage && !isPeeking }
                val pendingChanges by rememberUpdatedState(state.pendingChanges)
                val pendingBar: @Composable () -> Unit = {
                    val density = LocalDensity.current
                    PendingChangesBar(
                        pending = pendingChanges,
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
                                gestureProgress = if (state.pageStack.size == 1) gestureProgress else NO_GESTURE,
                                enabled = isMiuix || state.predictiveBackEnabled,
                                isHidden = isHidden
                            )
                    ) {
                        // The light rests while something lies on top of it.
                        val isCovered = state.pageStack.isNotEmpty() ||
                            (state.isSearching && appearance.theme == AppTheme.GLASS)
                        val isBelowPage = state.pageStack.isNotEmpty() && !isPeeking
                        val highlighted = state.highlightedRow.takeIf { state.pageStack.isEmpty() }
                        val highlightTracker = rememberHighlightTracker(highlighted) { tracker ->
                            if (state.selectedTab == HyperGoTab.ABOUT) aboutScrollState.revealRowOfTab(tracker)
                            else settingsListState.revealRowOfTab(tracker)
                        }
                        CompositionLocalProvider(
                            LocalLightCovered provides isCovered,
                            LocalPageCovered provides isBelowPage,
                            LocalFestivity provides festivity,
                            LocalHighlightTracker provides highlightTracker,
                            LocalHighlightedItemTitle provides highlighted?.title
                        ) {
                            MainPages(
                                viewModel = viewModel,
                                state = rememberWhileCovered(state, isBelowPage),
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
                                    showImportSheet = true
                                }
                            )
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
                            LaunchedEffect(visibility.isIdle, visibility.currentState, isTop) {
                                if (visibility.isIdle && !visibility.currentState) pageLayers -= page
                                if (visibility.isIdle && visibility.currentState && isTop) settledPage = page
                                // It slides in again the next time, over a page that has to be there.
                                if (!isTop && settledPage == page) settledPage = null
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
                                            val progress = if (isTop) gestureProgress() else 0f
                                            if (progress > 0.001f) {
                                                val dir = if (backSwipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                                val s = 1f - 0.06f * progress
                                                scaleX = s
                                                scaleY = s
                                                translationX = dir * size.width * 0.16f * progress
                                                shadowElevation = 18f * (1f - progress * 0.3f)
                                            } else {
                                                shadowElevation = 16f
                                            }
                                        }
                                        .graphicsLayer {
                                            val progress = if (isTop) gestureProgress() else 0f
                                            clip = progress > 0.001f
                                            if (clip) shape = HyperGoSquircleShape((20f * progress).dp)
                                        }
                                        .pushedBack(
                                            covered = depth >= 0 && !isTop,
                                            gestureProgress = if (depth == state.pageStack.lastIndex - 1) gestureProgress else NO_GESTURE,
                                            enabled = isMiuix || state.predictiveBackEnabled,
                                            isHidden = if (depth >= 0 && !isTop) isHidden else NEVER
                                        )
                                        .background(subPageOpaqueBg)
                                ) {
                                    val highlighted = state.highlightedRow.takeIf { isTop }
                                    CompositionLocalProvider(
                                        LocalPageCovered provides (depth >= 0 && !isTop && !isPeeking),
                                        LocalHighlightedRow provides highlighted,
                                        LocalHighlightedItemTitle provides highlighted?.takeIf { it.group == null }?.title
                                    ) {
                                        HyperGoSubPageScaffold(
                                            title = stringResource(page.titleRes),
                                            flymeStyle = page == HyperGoSubPage.FLYME || page.flymeDetail,
                                            onBack = viewModel::navigateBack,
                                            onResetPage = { pendingResetSubPage = page }.takeIf { SettingCatalog.canReset(page) },
                                            onPin = { pinSheetPage = page }.takeIf { page in HomeCategory.settingPages },
                                            isPinned = state.pinned.any { it.page == page },
                                            onShare = { viewModel.openShare(page) }.takeIf { Sharing.canShare(page) },
                                            restartTargets = if (page == HyperGoSubPage.LIGHT_WORKSHOP || page.flymeDetail) emptyList() else RestartTarget.entries,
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
                                    if (page == HyperGoSubPage.FLYME && remember { isTop && state.highlightedRow == null }) {
                                        FlymeArrival()
                                    }
                                }
                            }
                        }
                    }
                    SideEffect { layersStarted = true }

                    // Composed after everything that is below the open page, so that this page goes first.
                    if (state.activeSubPage != null) {
                        PageBackHandler(
                            showsPreview = state.predictiveBackEnabled,
                            onProgress = { progress, edge ->
                                predictiveBackProgress = progress
                                if (edge != null) backSwipeEdge = edge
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
                    config = state.config,
                    onDismiss = { showPresetsSheet = false },
                    onSelectPreset = { preset ->
                        showPresetsSheet = false
                        pendingPresetConfirm = preset
                    }
                )

                HyperGoConfirmDialog(
                    show = pendingPresetConfirm != null,
                    title = stringResource(R.string.apply_named, stringResource(retainedPreset.titleRes)),
                    message = stringResource(R.string.preset_confirm_message, stringResource(retainedPreset.subtitleRes)) +
                        presetTurnsOff.let {
                            if (it.isEmpty()) "" else "\n\n" + stringResource(R.string.preset_turns_off, stringResource(retainedPreset.titleRes)) + "\n" + it
                        } +
                        presetPauses.let { if (it.isEmpty()) "" else "\n\n" + stringResource(R.string.rule_will_pause) + "\n" + it },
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

                ImportSheet(
                    show = showImportSheet,
                    onDismiss = { showImportSheet = false },
                    onPaste = pasteShared,
                    onOpenFile = { backupImportLauncher.launch(arrayOf("*/*")) }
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
                    } + if (state.canRebootInstead) "\n\n" + stringResource(R.string.root_reboot_instead) else "",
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

private const val FESTIVE_DELAY_MS = 450L
private val NO_GESTURE = { 0f }
private val NEVER = { false }

/**
 * What the main pages show. Below an open page they need not follow every step of a slider, only what they can animate.
 * As soon as they come into view, they are up to date.
 */
@Composable
private fun rememberWhileCovered(state: HyperGoUiState, isCovered: Boolean): HyperGoUiState {
    val last = remember { arrayOf(state) }
    val shown = last[0]
    if (!isCovered || state.copy(statusBar = shown.statusBar, system = shown.system) != shown) last[0] = state
    return last[0]
}
