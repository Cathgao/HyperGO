package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.catalog.SettingRules
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.shownPage
import com.eggfine.hypergo.ui.titleInList

/** Every setting that differs from its default, grouped by the page it belongs to. */
@Composable
fun ModifiedSettingsPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (SettingEntry) -> Unit,
    onRestore: (SettingEntry) -> Unit
) {
    val resources = LocalResources.current
    val config = state.config
    val groups = remember(state.modifiedSettings) { state.modifiedSettings.groupBy { it.shownPage }.toList() }

    HyperGoPageList(contentPadding, modifier) {
        if (groups.isEmpty()) {
            item {
                HyperGoCard {
                    HyperGoActionItem(
                        title = stringResource(R.string.modified_empty),
                        summary = stringResource(R.string.modified_empty_summary)
                    )
                }
            }
        }
        groups.forEach { (page, entries) ->
            item(key = page.name) {
                HyperGoSectionTitle(page.titleInList(resources))
                HyperGoCard {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) HyperGoDivider()
                        HyperGoButtonItem(
                            title = entry.title(resources),
                            summary = entry.valueText(resources, config).let { value ->
                                SettingRules.labelOf(entry, config)
                                    ?.let { stringResource(R.string.text_with_detail, value, stringResource(it.labelRes)) } ?: value
                            },
                            buttonText = stringResource(R.string.restore_defaults),
                            onClick = { onOpen(entry) },
                            onButtonClick = { onRestore(entry) }
                        )
                    }
                }
            }
        }
    }
}
