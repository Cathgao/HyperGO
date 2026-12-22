package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox as M3Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference

/** Chooses what of [page] is on the home page: all of it, single settings, or both. */
@Composable
fun PinSheet(
    show: Boolean,
    page: HyperGoSubPage,
    pinned: List<PinnedItem>,
    onSetPinned: (PinnedItem, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    HyperGoBottomSheet(
        show = show,
        title = stringResource(R.string.pin_to_home),
        onDismiss = onDismiss
    ) {
        val resources = LocalResources.current
        val pinnedKeys = pinned.map { it.key }.toSet()
        val settings = remember(page) { FeatureSearchIndex.onPage(page).map { PinnedItem.Setting(it) } }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp)
        ) {
            // The other pages are on the home page anyway.
            if (page in HomeCategory.innerPages) {
                item(key = "page") {
                    val item = PinnedItem.Page(page)
                    CheckRow(
                        title = stringResource(R.string.pin_whole_page),
                        summary = stringResource(page.titleRes),
                        checked = item.key in pinnedKeys,
                        onCheckedChange = { onSetPinned(item, it) }
                    )
                }
            }
            items(settings, key = { it.key }) { item ->
                CheckRow(
                    title = item.feature.title(resources),
                    summary = item.feature.sectionRes?.let { stringResource(it) },
                    checked = item.key in pinnedKeys,
                    onCheckedChange = { onSetPinned(item, it) }
                )
            }
        }
    }
}

@Composable
private fun CheckRow(title: String, summary: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> CheckboxPreference(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            checkboxLocation = CheckboxLocation.End
        )

        UiStyle.NATIVE -> ListItem(
            headlineContent = { M3Text(title) },
            supportingContent = summary?.let { { M3Text(it) } },
            // The whole row is the target, so the box itself takes no clicks.
            trailingContent = { M3Checkbox(checked = checked, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
        )
    }
}
