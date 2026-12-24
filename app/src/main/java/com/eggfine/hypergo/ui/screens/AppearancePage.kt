package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.LightArea
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.MainLight
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.MainTopBar
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.status
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val PREVIEW_HEIGHT = 341.dp

/** The theme of the app and the light in it, with the home page as it then looks. */
@Composable
internal fun AppearancePage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onThemeSelected: (AppTheme) -> Unit,
    onAppearanceChange: (Appearance) -> Unit
) {
    val appearance = state.appearance
    HyperGoPageList(contentPadding, modifier) {
        item(key = "preview") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) { HomePreview(state) }
        }
        item(key = "theme") {
            HyperGoSectionTitle(stringResource(R.string.interface_style))
            HyperGoSegmentedTabs(
                options = AppTheme.entries.map { stringResource(it.labelRes) },
                selectedIndex = appearance.theme.ordinal,
                onSelect = { onThemeSelected(AppTheme.entries[it]) }
            )
        }
        if (appearance.theme == AppTheme.MATERIAL) {
            item(key = "material") {
                M3Text(
                    text = stringResource(R.string.appearance_material_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                )
            }
            return@HyperGoPageList
        }
        item(key = "effect") {
            HyperGoSectionTitle(stringResource(R.string.light_effect))
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LightEffect.entries.forEach { effect ->
                    EffectCard(
                        effect = effect,
                        isSelected = effect == appearance.effect,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { onAppearanceChange(appearance.copy(effect = effect)) }
                    )
                }
            }
        }
        if (appearance.theme == AppTheme.CLASSIC) {
            item(key = "area") {
                HyperGoSectionTitle(stringResource(R.string.light_area))
                HyperGoSegmentedTabs(
                    options = LightArea.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.area.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(area = LightArea.entries[it])) }
                )
            }
        }
        val default = Appearance.defaultFor(appearance.theme)
        if (appearance != default) {
            item(key = "restore") {
                TextButton(
                    text = stringResource(R.string.appearance_restore),
                    onClick = { onAppearanceChange(default) },
                    colors = ButtonDefaults.textButtonColors(
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        textColor = MiuixTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun EffectCard(effect: LightEffect, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val look = remember(effect, isDark) {
        LightLook.of(effect, LightPlace.CARD, LightScene.STATUS, ModuleStatus.ACTIVE, isDark)
    }
    Card(
        modifier = modifier
            .border(2.dp, if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp))
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            },
        insideMargin = PaddingValues(8.dp),
        onClick = onClick
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .wrapContentSize(Alignment.TopEnd, unbounded = true)
        ) {
            Light(
                look,
                Modifier
                    .offset(y = (-14).dp)
                    .requiredSize(200.dp, 94.dp)
            )
        }
        Text(
            text = stringResource(effect.labelRes),
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp)
        )
        Text(
            text = stringResource(effect.summaryRes),
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 2.dp)
        )
    }
}

/** The real home page, only smaller, and not for touching. */
@Composable
private fun HomePreview(state: HyperGoUiState) {
    val window = LocalWindowInfo.current.containerSize
    if (window.width == 0 || window.height == 0) return
    val shape = RoundedCornerShape(22.dp)
    val frame = if (LocalIsDarkTheme.current) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    Box(
        Modifier
            .clearAndSetSemantics {}
            .focusProperties { canFocus = false }
            .shadow(12.dp, shape)
            .clip(shape)
            .border(1.dp, frame, shape)
    ) {
        Box(
            Modifier.layout { measurable, _ ->
                val scale = PREVIEW_HEIGHT.toPx() / window.height
                val page = measurable.measure(Constraints.fixed(window.width, window.height))
                layout((window.width * scale).roundToInt(), (window.height * scale).roundToInt()) {
                    page.placeWithLayer(0, 0) {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }
        ) {
            key(state.appearance.theme) { PreviewedHome(state) }
        }
        // Lies on top and takes the touches, so that nothing below reacts.
        Spacer(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}

@Composable
private fun PreviewedHome(state: HyperGoUiState) {
    val hasPageLight = state.appearance.hasPageLight
    val nothing = remember { StatusActions({}, {}, {}, {}) }
    HyperGoScaffold(
        topBar = MainTopBar(
            title = stringResource(R.string.app_name),
            isCompact = hasPageLight,
            onSearch = {},
            restartTargets = RestartTarget.entries
        ),
        selectedTab = HyperGoTab.HOME,
        onTabSelected = {},
        onSearch = {},
        background = if (hasPageLight) ({ MainLight(HyperGoTab.HOME, state.status) }) else null
    ) { padding, contentModifier ->
        HomeScreen(
            state = state,
            contentPadding = padding,
            modifier = contentModifier,
            scrollState = rememberScrollState(),
            statusActions = nothing,
            updateActions = remember { UpdateActions({}, {}, {}, {}) },
            onRebootPhone = {},
            onOpenFeatures = {},
            onOpenSubPage = {},
            onOpenSubPageAt = { _, _ -> },
            onUpdateStatusBar = {},
            onUpdateSystem = {}
        )
    }
}
