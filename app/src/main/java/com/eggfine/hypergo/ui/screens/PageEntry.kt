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
    /** Off for a page whose hardware this phone does not have. */
    isSupported: Boolean = true,
    onOpen: (HyperGoSubPage) -> Unit
) {
    HyperGoNavEntryItem(
        icon = page.icon,
        title = stringResource(page.titleRes),
        trailingText = when {
            !isSupported -> stringResource(R.string.unsupported_device)
            activeCount > 0 -> stringResource(R.string.active_count, activeCount)
            else -> null
        },
        accentTrailing = isSupported,
        summary = summary,
        onClick = { onOpen(page) }
    )
}
