package com.eggfine.hypergo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHighlightTracker
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.search.SearchableFeature

/** A single letter can match hundreds of rows, more than anybody reads or a phone draws in time. */
internal const val MAX_SEARCH_ROWS = 60

/** The pages and settings that match [query], or a few pages to go to while there is no query yet. */
@Composable
internal fun SearchResults(
    query: String,
    state: HyperGoUiState,
    onOpenPage: (HyperGoSubPage) -> Unit,
    onOpenFeature: (SearchableFeature) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val resources = LocalResources.current
    LaunchedEffect(resources) { FeatureSearchIndex.prepare(resources) }
    if (query.isBlank()) {
        val openPage: (HyperGoSubPage) -> Unit = { page ->
            focusManager.clearFocus()
            onOpenPage(page)
        }
        val recent = state.recentInSearch
        if (recent.isNotEmpty()) PageTiles(R.string.recent_pages, recent, openPage)
        else PageTiles(R.string.suggested_pages, state.suggestedInSearch, openPage)
        return
    }

    val results = remember(query, resources) {
        FeatureSearchIndex.search(query, resources)
    }
    if (results.isEmpty()) {
        HyperGoSectionTitle(stringResource(R.string.search_results))
        HyperGoCard {
            HyperGoActionItem(
                title = stringResource(R.string.search_no_results, query.trim()),
                summary = stringResource(R.string.search_no_results_summary)
            )
        }
        return
    }
    val shown = results.take(MAX_SEARCH_ROWS)
    val isLimited = results.size > shown.size
    val rows: @Composable (List<SearchableFeature>) -> Unit = { features ->
        // They have the titles of the rows they lead to, and may still be there when a tab looks for its own.
        CompositionLocalProvider(LocalHighlightTracker provides null, LocalHighlightedItemTitle provides null) {
            features.forEachIndexed { index, feature ->
                if (index > 0) HyperGoDivider()
                FeatureRow(
                    feature = feature,
                    state = state,
                    onOpen = {
                        focusManager.clearFocus()
                        onOpenFeature(it)
                    },
                    onUpdateStatusBar = onUpdateStatusBar,
                    onUpdateSystem = onUpdateSystem
                )
            }
        }
    }
    val (pages, settings) = shown.partition { it.isPage }
    if (pages.isNotEmpty()) {
        HyperGoSectionTitle(stringResource(R.string.search_result_pages))
        HyperGoCard { rows(pages) }
    }
    if (settings.isNotEmpty() || isLimited) {
        HyperGoSectionTitle(stringResource(R.string.search_settings_count, results.count { !it.isPage }))
        HyperGoCard {
            rows(settings)
            if (isLimited) {
                if (settings.isNotEmpty()) HyperGoDivider()
                HyperGoActionItem(title = stringResource(R.string.search_results_limited, MAX_SEARCH_ROWS))
            }
        }
    }
}
