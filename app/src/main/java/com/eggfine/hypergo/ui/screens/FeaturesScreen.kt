package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSearchBar
import com.eggfine.hypergo.ui.designsystem.LocalAppearance
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.listPadding
import com.eggfine.hypergo.ui.search.SearchableFeature
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/** Every feature of the module, by the place in the system it changes. */
@Composable
fun FeaturesScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onSearchQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenFeature: (SearchableFeature) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    // The glass theme searches from its navigation bar, on any page.
    val hasSearchBar = LocalAppearance.current.theme != AppTheme.GLASS

    val searchResults = @Composable {
        SearchResults(
            query = state.searchQuery,
            state = state,
            onOpenPage = onOpenSubPage,
            onOpenFeature = onOpenFeature,
            onUpdateStatusBar = onUpdateStatusBar,
            onUpdateSystem = onUpdateSystem
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = listPadding(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        if (hasSearchBar) {
            item(key = "search_bar") {
                HyperGoSearchBar(
                    query = state.searchQuery,
                    placeholder = stringResource(R.string.search_placeholder),
                    onQueryChange = onSearchQueryChange,
                    expanded = state.isSearching,
                    onExpandedChange = { expanded -> if (expanded) onOpenSearch() else onCloseSearch() },
                    expandedContent = { searchResults() }
                )
                Spacer(Modifier.height(6.dp))
            }
            // Miuix shows the results inside its search bar.
            if (isMiuix && state.isSearching) return@LazyColumn
            if (state.searchQuery.isNotBlank()) {
                item(key = "search_results") { searchResults() }
                return@LazyColumn
            }
        }

        val listed = if (isMiuix) HomeCategory.entries.filter { it.picture == null } else HomeCategory.entries
        if (isMiuix) {
            item(key = "tiles") {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeCategory.entries.filter { it.picture != null }.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { category ->
                                CategoryTile(
                                    category = category,
                                    wide = pair.size == 1,
                                    activeCount = state.activeCount(category),
                                    statusBar = state.statusBar,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    onClick = { onOpenSubPage(category.page) }
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "categories") {
            HyperGoCard {
                listed.forEachIndexed { index, category ->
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
        item(key = "modified") {
            Spacer(Modifier.height(6.dp))
            val modified = state.modifiedSettings.size
            HyperGoCard {
                if (modified == 0) {
                    HyperGoActionItem(title = stringResource(R.string.modified_empty))
                } else {
                    HyperGoActionItem(
                        title = stringResource(R.string.modified_count, modified),
                        summary = stringResource(R.string.modified_summary),
                        trailingText = stringResource(R.string.view),
                        onClick = { onOpenSubPage(HyperGoSubPage.MODIFIED) }
                    )
                }
            }
        }
    }
}

/** A category with a small picture of the part of the screen it changes. */
@Composable
private fun CategoryTile(
    category: HomeCategory,
    wide: Boolean,
    activeCount: Int,
    statusBar: StatusBarConfig,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val label: @Composable () -> Unit = {
        Text(
            text = stringResource(category.page.titleRes),
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
            style = MiuixTheme.textStyles.body1.copy(hyphens = Hyphens.Auto),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        if (activeCount > 0) {
            Text(
                text = stringResource(R.string.active_count, activeCount),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.primary
            )
        } else if (wide) {
            Text(
                text = stringResource(category.summaryRes),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
    val content: @Composable () -> Unit = {
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(4.dp)) { label() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { category.picture?.invoke(statusBar) }
            }
        } else {
            category.picture?.invoke(statusBar)
            Spacer(Modifier.height(10.dp))
            label()
        }
    }
    val margin = PaddingValues(14.dp)
    if (LocalAppearance.current.theme == AppTheme.GLASS) {
        GlassCard(modifier, insideMargin = margin, pressFeedbackType = PressFeedbackType.Sink, onClick = onClick) { content() }
    } else {
        Card(modifier, insideMargin = margin, pressFeedbackType = PressFeedbackType.Sink, onClick = onClick) { content() }
    }
}
