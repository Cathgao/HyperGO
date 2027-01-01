package com.eggfine.hypergo.ui.screens

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.HyperGoViewModel
import com.eggfine.hypergo.ui.MainLight
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.MainTopBar
import com.eggfine.hypergo.ui.light.VersionLight
import com.eggfine.hypergo.ui.search.SearchableFeature
import com.eggfine.hypergo.ui.status
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults

/** The four tabs, and what opens in their place: the search of the glass theme and the version menu. */
@Composable
internal fun MainPages(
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

    val updateActions = { onIgnore: (() -> Unit)? ->
        UpdateActions(
            onIgnore = onIgnore,
            onDownload = viewModel::downloadUpdate,
            onCancel = viewModel::cancelUpdateDownload,
            onInstall = viewModel::installUpdate
        )
    }
    val openFeature: (SearchableFeature) -> Unit = { feature ->
        if (feature.opensPresets) {
            viewModel.closeSearch()
            onOpenPresets()
        } else {
            viewModel.openFeature(feature)
        }
    }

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
            onSearch = viewModel::openSearch,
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
                    onAddScopes = { viewModel.requestMissingScopes(ModuleScopes.missing(state.framework.scopes)) },
                    onRebootPhone = { onRestart(RestartTarget.REBOOT) }
                ),
                updateActions = updateActions(viewModel::ignoreUpdate),
                onDismissAnnouncement = viewModel::dismissAnnouncement,
                onAnswerSupportRequest = viewModel::answerSupportRequest,
                onRebootPhone = { onRestart(RestartTarget.REBOOT) },
                onOpenFeatures = { viewModel.selectTab(HyperGoTab.FEATURES) },
                onOpenPresets = onOpenPresets,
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
                onOpenFeature = openFeature,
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
                onAnnouncementsChange = viewModel::setAnnouncementsEnabled,
                onHideLauncherIconChange = viewModel::setHideLauncherIcon,
                onOpenSubPage = viewModel::openSubPage,
                onExportBackup = onExportBackup,
                onShareSettings = { viewModel.openShare(null) },
                onImportBackup = onImportBackup,
                onOpenBigChange = viewModel::openBigChange,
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
                onSearchForUpdate = viewModel::searchForUpdate,
                updateActions = updateActions(null),
                onOpenSubPage = viewModel::openSubPage,
                onOpenSubPageAt = viewModel::openSubPageAt,
                onShareReport = viewModel::shareReport,
                onSaveReport = viewModel::saveReport
            )
        }
    }

    if (appearance.theme == AppTheme.GLASS) {
        val scrollState = rememberScrollState()
        // The layer fills the screen, only the bar and the results stay clear of the camera and the navigation buttons.
        val sides = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        GlassSearchOverlay(
            expanded = state.isSearching,
            onDismissRequest = viewModel::closeSearch,
            horizontalInsetsModifier = sides,
            label = stringResource(R.string.search_placeholder),
            scrollOffset = { scrollState.value.toFloat() }
        ) { query ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .then(sides)
                    .statusBarsPadding()
                    // The search bar lies on top of the results.
                    .padding(top = GlassSearchOverlayDefaults.BarHeight + 12.dp, bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                SearchResults(
                    query = query,
                    state = state,
                    onOpenPage = viewModel::openSubPage,
                    onOpenFeature = openFeature,
                    onUpdateStatusBar = viewModel::updateStatusBar,
                    onUpdateSystem = viewModel::updateSystem
                )
            }
        }
    }
}
