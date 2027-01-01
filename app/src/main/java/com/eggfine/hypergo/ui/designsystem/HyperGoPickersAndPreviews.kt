package com.eggfine.hypergo.ui.designsystem

import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.preview.TrueBatteryStyleIcon
import com.eggfine.hypergo.ui.preview.PreviewScene
import com.eggfine.hypergo.ui.preview.TrueHyperOsStatusBarPreview
import com.eggfine.hypergo.ui.preview.TrueNetSpeedStylePreview
import com.eggfine.hypergo.ui.preview.TrueSignalStyleIcon
import com.eggfine.hypergo.ui.preview.TrueWifiStyleIcon
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Date
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.utils.pressable

data class VisualStyleOption(
    val index: Int,
    val label: String,
    val preview: @Composable (isSelected: Boolean, fgColor: Color, accentColor: Color) -> Unit
)

private val SELECTED_BORDER = 2.dp

private fun Modifier.choice(isSelected: Boolean) = semantics {
    role = Role.RadioButton
    selected = isSelected
}

/**
 * A miuix card to press. With the `onClick` of the library the click is on a node inside of the card, where a screen reader
 * hears nothing of a role or a state given to the card.
 */
@Composable
internal fun MiuixPressCard(
    role: Role,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean? = null,
    cornerRadius: Dp = CardDefaults.CornerRadius,
    insideMargin: PaddingValues = PaddingValues(8.dp),
    colors: CardColors = CardDefaults.defaultColors(),
    /** Gives way under the finger and gets darker. */
    sinks: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val sink = remember { SinkFeedback() }
    MiuixCard(
        modifier = if (sinks) modifier.pressable(interaction, sink, delay = null) else modifier,
        cornerRadius = cornerRadius,
        insideMargin = PaddingValues(),
        colors = colors
    ) {
        Column(
            modifier = Modifier
                .semantics { if (isSelected != null) selected = isSelected }
                .combinedClickable(interaction, if (sinks) LocalIndication.current else null, role = role, onLongClick = onLongPress, onClick = onClick)
                .padding(insideMargin),
            content = content
        )
    }
}

/**
 * Visual style selector using official Miuix `Card` (with `SinkFeedback`) + `MiuixText`.
 */
@Composable
fun HyperGoVisualStyleSelector(
    title: String? = null,
    options: List<VisualStyleOption>,
    /** A value of none of the [options] selects nothing, as after a preset has been changed. */
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    onSelect: (Int) -> Unit
) = RuledRow(title) {
    val haptic = LocalHapticFeedback.current
    val highlighted = title != null && LocalHighlightedItemTitle.current == title

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(highlighted)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (!title.isNullOrBlank()) {
                    MiuixText(
                        text = title,
                        style = MiuixTheme.textStyles.headline1,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                @Composable
                fun MiuixStyleTile(option: VisualStyleOption, tileModifier: Modifier) {
                    val selected = option.index == selectedIndex
                    val containerColor = if (selected) {
                        MiuixTheme.colorScheme.secondaryContainer
                    } else {
                        MiuixTheme.colorScheme.surfaceContainerHigh
                    }

                    MiuixPressCard(
                        role = Role.RadioButton,
                        isSelected = selected,
                        // In light mode both containers are the same gray, so the frame has to tell.
                        modifier = tileModifier
                            .border(SELECTED_BORDER, if (selected) MiuixTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(12.dp)),
                        cornerRadius = 12.dp,
                        insideMargin = PaddingValues(10.dp),
                        colors = CardDefaults.defaultColors(color = containerColor),
                        sinks = true,
                        onClick = {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(option.index)
                        }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.height(26.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                StatusBarLayoutDirection {
                                    option.preview(
                                        selected,
                                        MiuixTheme.colorScheme.onSurface,
                                        MiuixTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            MiuixText(
                                text = option.label,
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (columns <= 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.forEach { opt ->
                            MiuixStyleTile(opt, Modifier.width(104.dp))
                        }
                    }
                } else {
                    val safeCols = columns.coerceIn(1, 4)
                    val rows = options.chunked(safeCols)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowOpts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowOpts.forEach { opt ->
                                    MiuixStyleTile(opt, Modifier.weight(1f))
                                }
                                repeat(safeCols - rowOpts.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(highlighted)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (!title.isNullOrBlank()) {
                    M3Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                @Composable
                fun M3StyleTile(option: VisualStyleOption, tileModifier: Modifier) {
                    val selected = option.index == selectedIndex
                    Surface(
                        onClick = { onSelect(option.index) },
                        modifier = tileModifier.choice(selected),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (selected) {
                            BorderStroke(SELECTED_BORDER, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.height(26.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                StatusBarLayoutDirection {
                                    option.preview(
                                        selected,
                                        MaterialTheme.colorScheme.onSurface,
                                        MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            M3Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else null,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                val safeCols = if (columns <= 0) 3 else columns.coerceIn(1, 4)
                options.chunked(safeCols).forEachIndexed { rIdx, rowOpts ->
                    if (rIdx > 0) Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOpts.forEach { opt ->
                            M3StyleTile(opt, Modifier.weight(1f))
                        }
                        repeat(safeCols - rowOpts.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 100% True Device Renderer Delegations (`HyperGoStatusBarTrueRenderer`)
// ============================================================================

@Composable
fun rememberSignalStyleOptions(
    config: StatusBarConfig = StatusBarConfig()
): List<VisualStyleOption> {
    val resources = LocalResources.current
    return remember(config, resources) {
        listOf(
            VisualStyleOption(SignalIconStyle.HYPEROS3.code, "HyperOS 3") { _, fg, _ ->
                TrueSignalStyleIcon(
                    styleCode = SignalIconStyle.HYPEROS3.code,
                    color = fg,
                    stacked = true,
                    config = config
                )
            },
            VisualStyleOption(SignalIconStyle.IOS26.code, "iOS 26") { _, fg, _ ->
                TrueSignalStyleIcon(
                    styleCode = SignalIconStyle.IOS26.code,
                    color = fg,
                    stacked = true,
                    config = config
                )
            },
            VisualStyleOption(SignalIconStyle.IOS27.code, "iOS 27") { _, fg, _ ->
                TrueSignalStyleIcon(
                    styleCode = SignalIconStyle.IOS27.code,
                    color = fg,
                    stacked = true,
                    config = config
                )
            },
            VisualStyleOption(SignalIconStyle.CUSTOM_SVG.code, resources.getString(R.string.custom_svg)) { _, fg, _ ->
                TrueSignalStyleIcon(
                    styleCode = SignalIconStyle.CUSTOM_SVG.code,
                    color = fg,
                    stacked = true,
                    config = config
                )
            }
        )
    }
}

@Composable
fun rememberWifiStyleOptions(
    config: StatusBarConfig = StatusBarConfig()
): List<VisualStyleOption> {
    val resources = LocalResources.current
    return remember(config, resources) {
        listOf(
            VisualStyleOption(WifiIconStyle.DEFAULT.code, resources.getString(R.string.system_default)) { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.DEFAULT.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(WifiIconStyle.HYPEROS2.code, "HyperOS 2") { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.HYPEROS2.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(WifiIconStyle.HYPEROS3.code, "HyperOS 3") { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.HYPEROS3.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(WifiIconStyle.IOS26.code, "iOS 26") { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.IOS26.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(WifiIconStyle.IOS27.code, "iOS 27") { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.IOS27.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(WifiIconStyle.CUSTOM_SVG.code, resources.getString(R.string.custom_svg)) { _, fg, _ ->
                TrueWifiStyleIcon(
                    styleCode = WifiIconStyle.CUSTOM_SVG.code,
                    color = fg,
                    config = config
                )
            }
        )
    }
}

@Composable
fun rememberBatteryStyleOptions(
    config: StatusBarConfig = StatusBarConfig()
): List<VisualStyleOption> {
    val resources = LocalResources.current
    return remember(config, resources) {
        listOf(
            VisualStyleOption(BatteryVisualStyle.DEFAULT.code, resources.getString(BatteryVisualStyle.DEFAULT.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.DEFAULT.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.ICON_ONLY.code, resources.getString(BatteryVisualStyle.ICON_ONLY.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.ICON_ONLY.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.PERCENT_INSIDE.code, resources.getString(BatteryVisualStyle.PERCENT_INSIDE.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.PERCENT_INSIDE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.PERCENT_OUTSIDE.code, resources.getString(BatteryVisualStyle.PERCENT_OUTSIDE.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.PERCENT_OUTSIDE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.TEXT_ONLY.code, resources.getString(BatteryVisualStyle.TEXT_ONLY.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.TEXT_ONLY.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.TOP_LINE.code, resources.getString(BatteryVisualStyle.TOP_LINE.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.TOP_LINE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.HIDDEN.code, resources.getString(BatteryVisualStyle.HIDDEN.labelRes)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.HIDDEN.code,
                    color = fg,
                    config = config
                )
            }
        )
    }
}

@Composable
fun rememberNetSpeedStyleOptions(
    config: StatusBarConfig = StatusBarConfig()
): List<VisualStyleOption> {
    val resources = LocalResources.current
    return remember(config, resources) {
        listOf(
            VisualStyleOption(NetworkSpeedStyle.DEFAULT.code, resources.getString(R.string.system_default)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.DEFAULT.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.SINGLE_LINE.code, resources.getString(R.string.speed_style_single_line)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.SINGLE_LINE.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.DUAL_ROW.code, resources.getString(R.string.speed_style_two_lines)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.DUAL_ROW.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.SEPARATED.code, resources.getString(R.string.speed_style_split)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.SEPARATED.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.ARROW.code, resources.getString(R.string.speed_style_arrows)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.ARROW.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.FILLED_TRIANGLE.code, resources.getString(R.string.speed_style_filled_triangles)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.FILLED_TRIANGLE.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            },
            VisualStyleOption(NetworkSpeedStyle.OUTLINE_TRIANGLE.code, resources.getString(R.string.speed_style_outlined_triangles)) { _, fg, _ ->
                TrueNetSpeedStylePreview(
                    styleCode = NetworkSpeedStyle.OUTLINE_TRIANGLE.code,
                    color = fg,
                    config = config,
                    useLiveTraffic = false
                )
            }
        )
    }
}

/** Previews show a left-to-right status bar, which the "left" and "right" options refer to. */
@Composable
internal fun StatusBarLayoutDirection(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

@Composable
fun HyperGoStatusBarLivePreview(
    config: StatusBarConfig,
    modifier: Modifier = Modifier,
    scene: PreviewScene = PreviewScene.LIVE
) {
    TrueHyperOsStatusBarPreview(
        config = config,
        modifier = modifier,
        scene = scene
    )
}

// ============================================================================
// Geek Clock Format Token Chips + Live Preview (Miuix Card + TextButton)
// ============================================================================

private data class ClockTokenSpec(
    val token: String,
    @StringRes val labelRes: Int,
    val replaceWholeWhenBlank: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HyperGoClockTokenChips(
    currentPattern: String,
    modifier: Modifier = Modifier,
    onPatternChange: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    WhileVisible(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val effectivePat = currentPattern.ifBlank { "HH:mm:ss" }
    val context = LocalContext.current
    val clockLocale = remember(context) { AppLanguage.systemLocale(context) }
    val previewResult = remember(effectivePat, nowMillis, clockLocale) {
        SegmentTokens.patternText(effectivePat, Date(nowMillis), clockLocale)
    }

    val tokens = remember {
        listOf(
            ClockTokenSpec("HH:mm:ss", R.string.clock_token_seconds, replaceWholeWhenBlank = true),
            ClockTokenSpec("EEE", R.string.clock_token_weekday),
            ClockTokenSpec("MM-dd", R.string.clock_token_date),
            ClockTokenSpec("a", R.string.clock_token_ampm),
            ClockTokenSpec("\\n", R.string.clock_token_newline)
        )
    }

    val applyToken: (ClockTokenSpec) -> Unit = { spec ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val next = when {
            currentPattern.isBlank() && spec.replaceWholeWhenBlank -> spec.token
            currentPattern.isBlank() && spec.token == "\\n" -> "HH:mm\\nMM-dd"
            currentPattern.isBlank() -> "${spec.token} HH:mm"
            spec.token == "\\n" -> {
                if (currentPattern.endsWith("\\n")) currentPattern
                else "${currentPattern.trimEnd()}\\n"
            }
            currentPattern.endsWith("\\n") || currentPattern.endsWith(" ") ->
                currentPattern + spec.token
            else -> "$currentPattern ${spec.token}"
        }
        onPatternChange(next)
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                MiuixCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            MiuixText(
                                text = stringResource(R.string.live_pattern_output),
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = currentPattern.ifBlank { stringResource(R.string.pattern_default_hms) },
                                fontFamily = FontFamily.Monospace,
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (previewResult != null) {
                            MiuixText(
                                text = previewResult,
                                style = MiuixTheme.textStyles.headline1.merge(TabularNumStyle),
                                color = MiuixTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End
                            )
                        } else {
                            MiuixText(
                                text = stringResource(R.string.invalid_pattern),
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tokens.forEach { spec ->
                        val isPresent = currentPattern.contains(spec.token)
                        MiuixTextButton(
                            text = stringResource(spec.labelRes),
                            onClick = { applyToken(spec) },
                            cornerRadius = 10.dp,
                            minHeight = 32.dp,
                            minWidth = 0.dp,
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            textStyle = MiuixTheme.textStyles.footnote1,
                            colors = if (isPresent) {
                                ButtonDefaults.textButtonColorsPrimary()
                            } else {
                                ButtonDefaults.textButtonColors()
                            }
                        )
                    }
                    if (currentPattern.isNotEmpty()) {
                        MiuixTextButton(
                            text = stringResource(R.string.clear),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPatternChange("")
                            },
                            cornerRadius = 10.dp,
                            minHeight = 32.dp,
                            minWidth = 0.dp,
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            textStyle = MiuixTheme.textStyles.footnote1,
                            colors = ButtonDefaults.textButtonColors()
                        )
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        M3Text(
                            text = currentPattern.ifBlank { stringResource(R.string.pattern_default_hms) },
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (previewResult != null) {
                            M3Text(
                                text = previewResult,
                                style = MaterialTheme.typography.bodyMedium.merge(TabularNumStyle)
                            )
                        } else {
                            M3Text(
                                text = stringResource(R.string.invalid_pattern),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tokens.forEach { spec ->
                        FilterChip(
                            selected = currentPattern.contains(spec.token),
                            onClick = { applyToken(spec) },
                            label = { M3Text(stringResource(spec.labelRes)) }
                        )
                    }
                    if (currentPattern.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = { onPatternChange("") },
                            label = { M3Text(stringResource(R.string.clear)) }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// Drag-and-Drop Reorder List (Miuix Text + IconButton + MiuixIcons)
// ============================================================================

@Composable
fun HyperGoDraggableReorderList(
    items: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    onMove: (fromIdx: Int, toIdx: Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)

    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var measuredRowHeightPx by remember { mutableIntStateOf(128) }

    val rowDragShape = remember { HyperGoSquircleShape(10.dp) }

    fun processDragDelta(key: String, deltaY: Float) {
        dragOffsetY += deltaY
        val stepPx = measuredRowHeightPx.coerceAtLeast(64).toFloat()
        val threshold = stepPx * 0.55f
        val curIdx = currentItems.indexOfFirst { it.first == key }
        if (curIdx < 0) return

        if (dragOffsetY > threshold && curIdx < currentItems.lastIndex) {
            currentOnMove(curIdx, curIdx + 1)
            dragOffsetY -= stepPx
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (dragOffsetY < -threshold && curIdx > 0) {
            currentOnMove(curIdx, curIdx - 1)
            dragOffsetY += stepPx
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(modifier = modifier.fillMaxWidth()) {
                items.forEachIndexed { index, (itemKey, itemTitle) ->
                    key(itemKey) {
                        val isDraggingThis = draggedKey == itemKey
                        val elevScale by animateFloatAsState(
                            targetValue = if (isDraggingThis) 1.015f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "reorder_drag_scale"
                        )
                        val rowBg = if (isDraggingThis) {
                            MiuixTheme.colorScheme.surfaceContainerHigh
                        } else {
                            Color.Transparent
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDraggingThis) 2f else 0f)
                                .onSizeChanged { sz ->
                                    if (sz.height > 40) measuredRowHeightPx = sz.height
                                }
                                .offset {
                                    IntOffset(
                                        x = 0,
                                        y = if (isDraggingThis) dragOffsetY.roundToInt() else 0
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = elevScale
                                    scaleY = elevScale
                                    shadowElevation = if (isDraggingThis) 8f else 0f
                                }
                                .clip(rowDragShape)
                                .background(rowBg)
                                .pointerInput(itemKey) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedKey = itemKey
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragEnd = {
                                            draggedKey = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedKey = null
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            processDragDelta(itemKey, dragAmount.y)
                                        }
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .pointerInput(itemKey) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggedKey = itemKey
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = {
                                                draggedKey = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedKey = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                processDragDelta(itemKey, dragAmount.y)
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                MiuixIcon(
                                    imageVector = HyperGoMiuixIcons.Sort,
                                    contentDescription = stringResource(R.string.hold_and_drag_reorder),
                                    tint = if (isDraggingThis) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantActions
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            MiuixText(
                                text = "${index + 1}",
                                style = MiuixTheme.textStyles.body2.merge(TabularNumStyle),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(24.dp)
                            )

                            Spacer(Modifier.width(6.dp))

                            MiuixText(
                                text = itemTitle,
                                style = MiuixTheme.textStyles.headline1,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            MiuixIconButton(
                                onClick = {
                                    if (index > 0) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMove(index, index - 1)
                                    }
                                },
                                enabled = index > 0,
                                minHeight = 34.dp,
                                minWidth = 34.dp
                            ) {
                                MiuixIcon(
                                    imageVector = HyperGoMiuixIcons.MoveUp,
                                    contentDescription = stringResource(R.string.move_up),
                                    tint = if (index > 0) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(18.dp).rotate(HyperGoMiuixIcons.MOVE_ROTATION)
                                )
                            }

                            MiuixIconButton(
                                onClick = {
                                    if (index < items.lastIndex) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMove(index, index + 1)
                                    }
                                },
                                enabled = index < items.lastIndex,
                                minHeight = 34.dp,
                                minWidth = 34.dp
                            ) {
                                MiuixIcon(
                                    imageVector = HyperGoMiuixIcons.MoveDown,
                                    contentDescription = stringResource(R.string.move_down),
                                    tint = if (index < items.lastIndex) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(18.dp).rotate(HyperGoMiuixIcons.MOVE_ROTATION)
                                )
                            }
                        }
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            Column(modifier = modifier.fillMaxWidth()) {
                items.forEachIndexed { index, (itemKey, itemTitle) ->
                    key(itemKey) {
                        if (index > 0) HyperGoDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            M3Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            M3Text(
                                text = "${index + 1}. $itemTitle",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            M3IconButton(
                                onClick = { if (index > 0) onMove(index, index - 1) },
                                enabled = index > 0
                            ) {
                                M3Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up))
                            }
                            M3IconButton(
                                onClick = { if (index < items.lastIndex) onMove(index, index + 1) },
                                enabled = index < items.lastIndex
                            ) {
                                M3Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down))
                            }
                        }
                    }
                }
            }
        }
    }
}
