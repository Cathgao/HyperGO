package com.eggfine.hypergo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.icon

/** A row that opens [page] and shows how many settings behind it are in use. */
@Composable
internal fun PageEntry(
    page: HyperGoSubPage,
    activeCount: Int,
    summary: String? = null,
    onOpen: (HyperGoSubPage) -> Unit
) {
    HyperGoNavEntryItem(
        icon = page.icon,
        title = stringResource(page.titleRes),
        trailingText = if (activeCount > 0) stringResource(R.string.active_count, activeCount) else null,
        accentTrailing = true,
        summary = summary,
        onClick = { onOpen(page) }
    )
}
