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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoLinkedSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSearchBar
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.search.SearchableFeature

/** Suggested before anything is typed into the search field. */
private val SHORTCUTS = listOf(
    HyperGoSubPage.LAYOUT,
    HyperGoSubPage.MOBILE,
    HyperGoSubPage.ADS,
    HyperGoSubPage.INSTALL,
    HyperGoSubPage.WIRELESS_DEBUGGING
)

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
    onOpenSubPageAt: (HyperGoSubPage, HighlightedRow) -> Unit,
    onRebootPhone: () -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val sb = state.statusBar
    val sys = state.system
    val fw = state.framework
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val focusManager = LocalFocusManager.current

    var searchExpanded by remember { mutableStateOf(state.searchQuery.isNotEmpty()) }
    LaunchedEffect(state.searchQuery) {
        if (state.searchQuery.isNotEmpty() && !searchExpanded) {
            searchExpanded = true
        }
    }

    val resources = LocalResources.current
    val searchResults = remember(state.searchQuery, state.hiddenPages, resources) {
        FeatureSearchIndex.search(state.searchQuery, resources).filter { it.targetPage !in state.hiddenPages }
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
        onJump: (SearchableFeature) -> Unit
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
                    val itemPlace = item.place(resources)
                    val getSbBool = item.getStatusBarBool
                    val setSbBool = item.setStatusBarBool
                    val getSysBool = item.getSystemBool
                    val setSysBool = item.setSystemBool
                    when {
                        getSbBool != null && setSbBool != null -> {
                            HyperGoLinkedSwitchItem(
                                title = itemTitle,
                                summary = itemPlace,
                                checked = getSbBool(sb),
                                onCheckedChange = { checked ->
                                    onUpdateStatusBar { setSbBool(it, checked) }
                                },
                                onOpen = { onJump(item) }
                            )
                        }

                        getSysBool != null && setSysBool != null -> {
                            HyperGoLinkedSwitchItem(
                                title = itemTitle,
                                summary = itemPlace,
                                checked = getSysBool(sys),
                                onCheckedChange = { checked ->
                                    onUpdateSystem { setSysBool(it, checked) }
                                },
                                onOpen = { onJump(item) }
                            )
                        }

                        else -> {
                            HyperGoActionItem(
                                title = itemTitle,
                                summary = itemPlace,
                                trailingText = stringResource(R.string.open),
                                onClick = { onJump(item) }
                            )
                        }
                    }
                }
            }
        }
    }

    val jump: (SearchableFeature) -> Unit = { feature ->
        focusManager.clearFocus()
        onOpenSubPageAt(feature.targetPage, HighlightedRow(feature.title(resources), feature.sectionRes))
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
                            SHORTCUTS.forEachIndexed { index, page ->
                                if (index > 0) HyperGoDivider()
                                PageEntry(page = page, activeCount = state.activeCounts[page] ?: 0, onOpen = quickJump)
                            }
                        }
                    } else {
                        SearchResultsContent(
                            query = state.searchQuery,
                            results = searchResults,
                            onJump = jump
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
                    onJump = jump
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

        item(key = "categories") {
            Spacer(Modifier.height(6.dp))
            HyperGoCard {
                HomeCategory.entries.forEachIndexed { index, category ->
                    if (index > 0) HyperGoDivider()
                    PageEntry(
                        page = category.page,
                        activeCount = state.activeCount(category),
                        summary = stringResource(category.summaryRes),
                        onOpen = onOpenSubPage
                    )
                }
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
