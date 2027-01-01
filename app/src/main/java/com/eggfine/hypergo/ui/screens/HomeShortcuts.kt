package com.eggfine.hypergo.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.RECENT_PAGES_ON_HOME
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingRules
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoLinkedSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.festive.catchesSnow
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.icon
import com.eggfine.hypergo.ui.designsystem.presetsIcon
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
    HyperGoCard(Modifier.catchesSnow()) {
        items.forEachIndexed { index, item ->
            if (index > 0) HyperGoDivider()
            when (item) {
                is PinnedItem.Page -> PageEntry(
                    page = item.page,
                    activeCount = state.activeCounts[item.page] ?: 0,
                    // Some have names like other pages, such as the control center.
                    summary = if (item.page.flymeDetail) stringResource(HyperGoSubPage.FLYME.titleRes) else null,
                    unavailable = state.unavailable(item.page),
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
    val icon = if (feature.opensPresets) presetsIcon else feature.targetPage.icon
    val entry = remember(feature, resources) {
        if (feature.isPage) null else SettingCatalog.find(feature.targetPage, title, feature.sectionRes, resources)
    }
    // A switch that waits for another setting would do nothing, so its row only leads to the page.
    val unavailable = state.unavailable(feature)
        ?: R.string.not_installed.takeIf { entry != null && !state.isInstalled(entry) }
    // The same while another one takes its place or includes it; the page says which.
    val effect = entry?.let { SettingRules.labelOf(it, state.config) }
    val works = unavailable == null && effect == null && entry?.closedGate(state.config) == null

    val switch = feature.switch
    val onlyIn = switch?.onlyIn?.invoke(state.config)
    if (switch != null && works && onlyIn == null) {
        HyperGoLinkedSwitchItem(
            icon = icon,
            title = title,
            summary = place,
            checked = switch.isOn(state.config),
            onCheckedChange = { checked ->
                val next = switch.turn(state.config, checked)
                if (next.statusBar != state.statusBar) onUpdateStatusBar { switch.turn(state.config.copy(statusBar = it), checked).statusBar }
                if (next.system != state.system) onUpdateSystem { switch.turn(state.config.copy(system = it), checked).system }
            },
            onOpen = { onOpen(feature) }
        )
    } else {
        HyperGoNavEntryItem(
            icon = icon,
            title = title,
            trailingText = when {
                unavailable != null -> stringResource(unavailable)
                effect != null -> stringResource(effect.labelRes)
                onlyIn != null -> stringResource(onlyIn)
                else -> null
            },
            summary = place,
            onClick = { onOpen(feature) }
        )
    }
}

/** What a tile says below [title], as some Flyme pages have names like others and all of them share an icon. */
internal fun tileNote(page: HyperGoSubPage, title: String): String? =
    "Flyme".takeIf { page.flymeDetail && !title.contains(it, ignoreCase = true) }

/** A few pages side by side, such as those opened last. */
@Composable
internal fun PageTiles(@StringRes titleRes: Int, pages: List<HyperGoSubPage>, onOpen: (HyperGoSubPage) -> Unit) {
    HyperGoSectionTitle(stringResource(titleRes))
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> HyperGoCard(Modifier.catchesSnow()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                pages.forEach { page -> MiuixPageTile(page, Modifier.weight(1f)) { onOpen(page) } }
                // A few pages take no more room than a full row of them.
                repeat(RECENT_PAGES_ON_HOME - pages.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        UiStyle.NATIVE -> Row(
            modifier = Modifier
                .catchesSnow()
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            pages.forEachIndexed { index, page ->
                val start = if (index == 0) 24.dp else 8.dp
                val end = if (index == pages.lastIndex) 24.dp else 8.dp
                Surface(
                    onClick = { onOpen(page) },
                    shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 74.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        M3Icon(imageVector = page.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(5.dp))
                        val title = stringResource(page.titleRes)
                        M3Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto, letterSpacing = 0.sp),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        tileNote(page, title)?.let {
                            M3Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            repeat(RECENT_PAGES_ON_HOME - pages.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun MiuixPageTile(page: HyperGoSubPage, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MiuixIcon(imageVector = page.icon, contentDescription = null, tint = MiuixTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        val title = stringResource(page.titleRes)
        MiuixText(
            text = title,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        tileNote(page, title)?.let {
            MiuixText(
                text = it,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1
            )
        }
    }
}
