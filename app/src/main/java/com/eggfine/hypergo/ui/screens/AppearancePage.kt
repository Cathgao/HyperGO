package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightArea
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.MainLight
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoScaffold
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.MainTopBar
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.ui.festive.LocalFestivity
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
    onAppearanceChange: (Appearance) -> Unit,
    onFestiveChange: (Boolean) -> Unit,
    lightActions: LightActions
) {
    val appearance = state.appearance
    var managed by remember { mutableStateOf<CustomLight?>(null) }
    var isCreating by remember { mutableStateOf(false) }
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
        // Only on the days themselves; at any other time it would do nothing.
        if (state.today != null) {
            item(key = "festive") {
                HyperGoSectionTitle(stringResource(R.string.festive_section))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.festive_christmas_effect),
                        summary = stringResource(R.string.festive_christmas_summary),
                        checked = state.festiveEnabled,
                        onCheckedChange = onFestiveChange
                    )
                }
            }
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
            val scroll = rememberScrollState()
            val density = LocalDensity.current
            val selectedIndex = appearance.custom
                ?.let { custom -> LightEffect.entries.size + state.lights.indexOfFirst { it.id == custom.id } }
                ?: appearance.effect.ordinal
            // Brings the light in use into view, with a part of the one before it.
            LaunchedEffect(selectedIndex, state.lights.size) {
                val start = with(density) { ((EFFECT_CARD_WIDTH + 12.dp) * selectedIndex - 80.dp).roundToPx() }
                scroll.animateScrollTo(start.coerceAtLeast(0))
            }
            Row(
                modifier = Modifier
                    .horizontalScroll(scroll)
                    .padding(horizontal = 12.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val cardModifier = Modifier
                    .width(EFFECT_CARD_WIDTH)
                    .fillMaxHeight()
                LightEffect.entries.forEach { effect ->
                    EffectCard(
                        effect = effect,
                        title = stringResource(effect.labelRes),
                        summary = stringResource(effect.summaryRes),
                        isSelected = appearance.custom == null && effect == appearance.effect,
                        modifier = cardModifier,
                        onClick = { onAppearanceChange(appearance.copy(effect = effect, custom = null)) }
                    )
                }
                state.lights.forEach { light ->
                    val isSelected = light.id == appearance.custom?.id
                    EffectCard(
                        effect = light.base,
                        custom = light,
                        title = light.name,
                        summary = stringResource(if (isSelected) R.string.light_tap_to_manage else R.string.light_mine),
                        isSelected = isSelected,
                        modifier = cardModifier,
                        onLongPress = { managed = light },
                        onClick = { if (isSelected) managed = light else onAppearanceChange(appearance.with(light)) }
                    )
                }
                if (state.lights.size < CustomLight.MAX_COUNT) NewLightCard(cardModifier) { isCreating = true }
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

    LightSheet(managed, onDismiss = { managed = null }, actions = lightActions)
    NewLightSheet(isCreating, onDismiss = { isCreating = false }, actions = lightActions)
}

private val EFFECT_CARD_WIDTH = 148.dp

@Composable
private fun EffectCard(
    effect: LightEffect,
    title: String,
    summary: String,
    isSelected: Boolean,
    modifier: Modifier,
    custom: CustomLight? = null,
    onLongPress: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val look = remember(effect, custom, isDark) {
        LightLook.of(effect, LightPlace.CARD, LightScene.STATUS, ModuleStatus.ACTIVE, isDark, custom)
    }
    Card(
        modifier = modifier
            .border(2.dp, if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(16.dp))
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            },
        insideMargin = PaddingValues(8.dp),
        onLongPress = onLongPress,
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
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp)
        )
        Text(
            text = summary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 2.dp)
        )
    }
}

@Composable
private fun NewLightCard(modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.semantics { role = Role.Button }, insideMargin = PaddingValues(8.dp), onClick = onClick) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) { Text("+", fontSize = 28.sp, color = MiuixTheme.colorScheme.primary) }
        Text(
            text = stringResource(R.string.light_new),
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp)
        )
        Text(
            text = stringResource(R.string.page_light_workshop),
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
            val festivity = remember(state.festival) { state.festival?.let { Festivity(it, isPreview = true) } }
            CompositionLocalProvider(LocalFestivity provides festivity) {
                key(state.appearance.theme) { PreviewedHome(state) }
            }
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
