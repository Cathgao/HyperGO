package com.eggfine.hypergo.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.ui.LightDraft
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.formatColorCode
import com.eggfine.hypergo.ui.designsystem.parseColorCode
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Text

/** Colours that go well together. The first is what a new light starts with. */
internal val LIGHT_PALETTES: List<List<Int>> = listOf(
    listOf(0xE8604C, 0xF2A541, 0xB8509A, 0x6A5AE0),
    listOf(0x1F86AE, 0x3DB39C, 0x3D97FF, 0x86E35E),
    listOf(0x6A5AE0, 0xD45FB0, 0x3D7BFF, 0x9A5CF0),
    listOf(0x2C9A57, 0xA9C93A, 0x1FA39A, 0xE0D24A),
    listOf(0xD43F6B, 0xFF8F8F, 0xA33FD4, 0xFF9D5C),
    listOf(0x3A5FC8, 0x4FC3E8, 0x5A48C0, 0x53D6C0)
)

private enum class WorkshopTab(@StringRes val labelRes: Int) {
    COLORS(R.string.light_tab_colors),
    SHAPE(R.string.light_tab_shape),
    MOTION(R.string.light_tab_motion)
}

/** Makes or changes a light, with the top of the home page as it then looks. */
@Composable
internal fun LightWorkshopPage(
    draft: LightDraft,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onChange: (CustomLight) -> Unit
) {
    val light = draft.light
    val shape = light.shape
    val isDarkTheme = LocalIsDarkTheme.current
    var showsDark by rememberSaveable { mutableStateOf(isDarkTheme) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { WorkshopPreview(light, showsDark, onToggleDark = { showsDark = !showsDark }) }
    ) {
        item(key = "tabs") {
            HyperGoSegmentedTabs(
                options = WorkshopTab.entries.map { stringResource(it.labelRes) },
                selectedIndex = tab,
                onSelect = { tab = it }
            )
            Spacer(Modifier.height(10.dp))
        }
        when (WorkshopTab.entries[tab]) {
            WorkshopTab.COLORS -> {
                // Colours for dark mode of their own are changed while dark mode is shown.
                val editsNight = showsDark && light.nightColors != null
                val shown = light.colorsFor(isDark = editsNight)
                val setColors = { colors: List<Int> ->
                    onChange(if (editsNight) light.copy(nightColors = colors) else light.copy(colors = colors))
                }
                item(key = "palettes") {
                    if (editsNight) HyperGoSectionTitle(stringResource(R.string.light_editing_dark))
                    HyperGoCard { LightPalettes(shown, if (light.base == LightEffect.FLOW) 4 else 2, setColors) }
                }
                item(key = "colors") {
                    HyperGoCard {
                        val labels = when (light.base) {
                            LightEffect.REFRACTION -> listOf(R.string.light_color_top, R.string.light_color_bottom)
                            LightEffect.FLOW ->
                                listOf(R.string.zone_top_left, R.string.zone_top_right, R.string.zone_bottom_left, R.string.zone_bottom_right)
                        }
                        labels.forEachIndexed { i, label ->
                            if (i > 0) HyperGoDivider()
                            HyperGoColorItem(
                                title = stringResource(label),
                                value = codeOf(shown[i]),
                                defaultValue = codeOf(LIGHT_PALETTES[0][i])
                            ) { code ->
                                parseColorCode(code)?.let { color ->
                                    setColors(shown.toMutableList().also { it[i] = color.toArgb() and 0xFFFFFF })
                                }
                            }
                        }
                    }
                }
                item(key = "night") {
                    HyperGoCard {
                        HyperGoSwitchItem(
                            title = stringResource(R.string.light_auto_dark),
                            summary = stringResource(R.string.light_auto_dark_summary),
                            checked = light.nightColors == null,
                            onCheckedChange = { isAuto ->
                                onChange(light.copy(nightColors = if (isAuto) null else light.colors))
                                if (!isAuto) showsDark = true
                            }
                        )
                    }
                }
            }

            WorkshopTab.SHAPE -> {
                item(key = "base") {
                    HyperGoSegmentedTabs(
                        options = LightEffect.entries.map { stringResource(it.labelRes) },
                        selectedIndex = light.base.ordinal,
                        onSelect = { onChange(light.copy(base = LightEffect.entries[it])) }
                    )
                    Spacer(Modifier.height(10.dp))
                }
                item(key = "shape_${light.base}") {
                    val usual = LightShape()
                    fun update(change: LightShape.() -> LightShape) = onChange(light.copy(shape = shape.change()))
                    HyperGoCard {
                        when (light.base) {
                            LightEffect.REFRACTION -> {
                                ShapeSlider(R.string.light_bend, shape.bend, LightShape.BEND, usual.bend) { update { copy(bend = it) } }
                                HyperGoDivider()
                                ShapeSlider(R.string.light_slope, shape.slope, LightShape.SLOPE, usual.slope, unit = 1 / 45f, suffix = "°") {
                                    update { copy(slope = it) }
                                }
                                HyperGoDivider()
                                // Counted from the bottom, as one would expect of a height.
                                ShapeSlider(R.string.light_height, 1f - shape.height, LightShape.HEIGHT, 1f - usual.height) {
                                    update { copy(height = 1f - it) }
                                }
                                HyperGoDivider()
                                ShapeSlider(R.string.light_gap, shape.gap, LightShape.GAP, usual.gap, unit = usual.gap / 100f) {
                                    update { copy(gap = it) }
                                }
                            }

                            LightEffect.FLOW -> {
                                // More folds are smaller ones, so the slider runs the other way.
                                val sum = LightShape.FOLDS.start + LightShape.FOLDS.endInclusive
                                ShapeSlider(
                                    R.string.light_fold_size, sum - shape.folds, LightShape.FOLDS, sum - usual.folds,
                                    unit = (sum - usual.folds) / 100f
                                ) { update { copy(folds = sum - it) } }
                                HyperGoDivider()
                                ShapeSlider(R.string.light_fold_depth, shape.foldDepth, LightShape.FOLD_DEPTH, usual.foldDepth) {
                                    update { copy(foldDepth = it) }
                                }
                            }
                        }
                    }
                }
            }

            WorkshopTab.MOTION -> item(key = "motion") {
                HyperGoCard {
                    val still = stringResource(R.string.light_speed_still)
                    ShapeSlider(
                        R.string.light_speed, shape.speed, LightShape.SPEED, 1f,
                        summary = stringResource(R.string.light_speed_summary),
                        zeroLabel = still
                    ) { onChange(light.copy(shape = shape.copy(speed = it))) }
                }
            }
        }
    }
}

private fun codeOf(rgb: Int) = formatColorCode(Color(rgb or 0xFF000000.toInt()))

/** Shows [value] in whole [unit]s, percent unless told otherwise. */
@Composable
private fun ShapeSlider(
    @StringRes title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    unit: Float = 0.01f,
    suffix: String = "%",
    summary: String? = null,
    zeroLabel: String? = null,
    onChange: (Float) -> Unit
) {
    val change = { shown: Float -> onChange((shown.roundToInt() * unit).coerceIn(range)) }
    HyperGoSliderItem(
        title = stringResource(title),
        summary = summary,
        value = (value / unit).roundToInt().toFloat(),
        valueRange = (range.start / unit)..(range.endInclusive / unit),
        defaultValue = (default / unit).roundToInt().toFloat(),
        unitSuffix = suffix,
        isInteger = true,
        valueLabel = { if (zeroLabel != null && it.roundToInt() == 0) zeroLabel else "${it.roundToInt()}$suffix" },
        onLiveValueChange = change,
        onValueChangeFinished = change
    )
}

/** [LIGHT_PALETTES] to choose from, each with its first [count] colours. */
@Composable
internal fun LightPalettes(current: List<Int>, count: Int, onSelect: (List<Int>) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LIGHT_PALETTES.forEachIndexed { index, palette ->
            val isSelected = palette == current
            val shape = RoundedCornerShape(12.dp)
            val label = stringResource(R.string.light_palette, index + 1)
            val shown = palette.take(count).map { Color(it or 0xFF000000.toInt()) }
            Box(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .border(2.dp, if (isSelected) LocalHyperGoColors.current.primaryText else Color.Transparent, RoundedCornerShape(15.dp))
                    .padding(4.dp)
                    .clip(shape)
                    .background(Brush.linearGradient(shown))
                    .semantics {
                        contentDescription = label
                        selected = isSelected
                    }
                    .clickable(role = Role.RadioButton) { onSelect(palette) }
            )
        }
    }
}

@Composable
private fun WorkshopPreview(light: CustomLight, isDark: Boolean, onToggleDark: () -> Unit) {
    val look = remember(light, isDark) {
        LightLook.of(light.base, LightPlace.PAGE, LightScene.STATUS, ModuleStatus.ACTIVE, isDark, light)
    }
    val ink = if (isDark) Color.White else Color.Black
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(PREVIEW_HEIGHT)
            .clip(RoundedCornerShape(20.dp))
    ) {
        // Moved up, as there is no title bar here that the graphic has to stay clear of.
        val lift = with(LocalDensity.current) { 52.dp.toPx() }
        Light(look, Modifier.fillMaxSize(), isPage = true, scrolled = { lift })
        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(start = 20.dp, top = 56.dp)
        ) {
            Text(
                text = stringResource(R.string.status_active),
                style = titleStyleOn(light, isDark, plain = ink).copy(fontSize = 38.sp)
            )
            Text(text = stringResource(R.string.light_preview_hint), fontSize = 13.sp, color = ink.copy(alpha = 0.7f))
        }
        Text(
            text = stringResource(if (isDark) R.string.light else R.string.dark),
            fontSize = 13.sp,
            color = ink,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
                .clip(CircleShape)
                .background((if (isDark) Color.Black else Color.White).copy(alpha = 0.55f))
                .clickable(role = Role.Button, onClick = onToggleDark)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

private val PREVIEW_HEIGHT = 232.dp

/** Asks for the name of a light, with [initial] as a suggestion. */
@Composable
internal fun LightNameDialog(show: Boolean, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember(show, initial) { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    HyperGoModalDialog(
        show = show,
        title = stringResource(R.string.light_name),
        onDismissRequest = onDismiss,
        content = {
            HyperGoDialogTextField(
                value = name,
                onValueChange = { if (it.text.length <= CustomLight.MAX_NAME_LENGTH) name = it }
            )
            Spacer(Modifier.height(16.dp))
        },
        actions = {
            HyperGoDialogButton(text = stringResource(R.string.cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
            HyperGoDialogButton(
                text = stringResource(R.string.light_save),
                onClick = { onConfirm(name.text.trim()) },
                enabled = name.text.isNotBlank(),
                isPrimary = true,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

/** What stands between the workshop and leaving it: a name for a new light, or changes not saved yet. */
@Composable
internal fun LightWorkshopDialogs(
    draft: LightDraft?,
    onSave: (String?) -> Unit,
    onDiscard: () -> Unit,
    onStay: () -> Unit
) {
    LightNameDialog(
        show = draft?.prompt == LightDraft.Prompt.NAME,
        initial = draft?.light?.name.orEmpty(),
        onDismiss = onStay,
        onConfirm = { onSave(it) }
    )
    HyperGoModalDialog(
        show = draft?.prompt == LightDraft.Prompt.DISCARD,
        title = stringResource(R.string.light_discard_title),
        summary = stringResource(R.string.light_discard_summary),
        onDismissRequest = onStay,
        actions = {
            HyperGoDialogButton(
                text = stringResource(R.string.light_discard),
                onClick = onDiscard,
                isDestructive = true,
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.light_save),
                onClick = { onSave(null) },
                isPrimary = true,
                modifier = Modifier.weight(1f)
            )
        }
    )
}
