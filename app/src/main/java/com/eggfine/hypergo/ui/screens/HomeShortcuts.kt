package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.RECENT_PAGES_ON_HOME
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoLinkedSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.search.SearchableFeature
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** What the user pinned: switches that work right here, and rows that lead to the rest. */
@Composable
internal fun PinnedItems(
    items: List<PinnedItem>,
    state: HyperGoUiState,
    onOpenPage: (HyperGoSubPage) -> Unit,
    onOpenFeature: (SearchableFeature) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    HyperGoSectionTitle(stringResource(R.string.pinned_items))
    HyperGoCard {
        items.forEachIndexed { index, item ->
            if (index > 0) HyperGoDivider()
            when (item) {
                is PinnedItem.Page -> PageEntry(
                    page = item.page,
                    activeCount = state.activeCounts[item.page] ?: 0,
                    onOpen = onOpenPage
                )

                is PinnedItem.Setting -> FeatureRow(
                    feature = item.feature,
                    state = state,
                    onOpen = onOpenFeature,
                    onUpdateStatusBar = onUpdateStatusBar,
                    onUpdateSystem = onUpdateSystem
                )
            }
        }
    }
}

/** A setting shown away from its page: with its switch, if it has one, and a way to the page. */
@Composable
internal fun FeatureRow(
    feature: SearchableFeature,
    state: HyperGoUiState,
    onOpen: (SearchableFeature) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val resources = LocalResources.current
    val title = feature.title(resources)
    val place = feature.place(resources)
    val entry = remember(feature, resources) {
        SettingCatalog.find(feature.targetPage, title, feature.sectionRes, resources)
    }
    // A switch that waits for another setting would do nothing, so its row only leads to the page.
    val works = entry?.closedGate(state.config) == null

    val isOn = feature.getStatusBarBool?.invoke(state.statusBar) ?: feature.getSystemBool?.invoke(state.system)
    if (isOn != null && works) {
        HyperGoLinkedSwitchItem(
            icon = feature.targetPage.icon,
            iconTint = feature.targetPage.iconTint(),
            title = title,
            summary = place,
            checked = isOn,
            onCheckedChange = { checked ->
                feature.setStatusBarBool?.let { set -> onUpdateStatusBar { set(it, checked) } }
                feature.setSystemBool?.let { set -> onUpdateSystem { set(it, checked) } }
            },
            onOpen = { onOpen(feature) }
        )
    } else {
        HyperGoNavEntryItem(
            icon = feature.targetPage.icon,
            iconTint = feature.targetPage.iconTint(),
            title = title,
            summary = place,
            onClick = { onOpen(feature) }
        )
    }
}

/** The pages opened last, side by side so that the list below stays where it is. */
@Composable
internal fun RecentPages(pages: List<HyperGoSubPage>, onOpen: (HyperGoSubPage) -> Unit) {
    HyperGoSectionTitle(stringResource(R.string.recent_pages))
    HyperGoCard {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            pages.forEach { page ->
                PageTile(page = page, modifier = Modifier.weight(1f), onClick = { onOpen(page) })
            }
            // A few pages take no more room than a full row of them.
            repeat(RECENT_PAGES_ON_HOME - pages.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PageTile(page: HyperGoSubPage, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val label = stringResource(page.titleRes)
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> {
                MiuixIcon(imageVector = page.icon, contentDescription = null, tint = page.iconTint())
                Spacer(Modifier.height(6.dp))
                MiuixText(
                    text = label,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            UiStyle.NATIVE -> {
                M3Icon(
                    imageVector = page.icon,
                    contentDescription = null,
                    tint = page.iconTint(),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.height(6.dp))
                M3Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
