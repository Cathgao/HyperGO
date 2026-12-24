package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList

/** The pages of a category that is too large for a single page. */
@Composable
fun CategoryPage(
    category: HomeCategory,
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (HyperGoSubPage) -> Unit
) {
    HyperGoPageList(contentPadding, modifier) {
        category.groups.forEach { group ->
            item {
                HyperGoCard {
                    group.forEachIndexed { index, page ->
                        if (index > 0) HyperGoDivider()
                        PageEntry(
                            page = page,
                            activeCount = state.activeCounts[page] ?: 0,
                            isSupported = page !in state.unsupportedPages,
                            onOpen = onOpen
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
