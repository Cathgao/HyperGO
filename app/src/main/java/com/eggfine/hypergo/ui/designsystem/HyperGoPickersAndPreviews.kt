package com.eggfine.hypergo.ui.designsystem

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.preview.TrueBatteryStyleIcon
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
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

enum class EffectMode(@StringRes val defaultLabelRes: Int) {
    LIVE(R.string.effect_live),
    RESTART_APP(R.string.effect_restart_app),
    RESTART_SYSTEMUI(R.string.restart_system_ui),
    REBOOT(R.string.effect_reboot)
}

@Composable
fun HyperGoEffectBadge(
    mode: EffectMode,
    appName: String? = null,
    modifier: Modifier = Modifier
) {
    val text = if (mode == EffectMode.RESTART_APP && !appName.isNullOrBlank()) {
        stringResource(R.string.effect_restart_named, appName)
    } else {
        stringResource(mode.defaultLabelRes)
    }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixText(
                text = text,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                modifier = modifier
            )
        }

        UiStyle.NATIVE -> {
            M3Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = modifier
            )
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoPageEffectHeader(
    mode: EffectMode,
    description: String,
    appName: String? = null,
    modifier: Modifier = Modifier
) = Unit

/**
 * Floating bottom scope-restart bar built with official Miuix `Card` and `TextButton`.
 */
@Composable
fun HyperGoApplyScopeBanner(
    visible: Boolean,
    targetLabel: String,
    modifier: Modifier = Modifier,
    onDismissClick: (() -> Unit)? = null,
    onApplyClick: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 500f)
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
    ) {
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> {
                MiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiuixText(
                            text = stringResource(R.string.changed_scope, targetLabel),
                            style = MiuixTheme.textStyles.headline1,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(10.dp))
                        MiuixTextButton(
                            text = stringResource(R.string.restart_now),
                            onClick = onApplyClick,
                            minHeight = 34.dp,
                            minWidth = 0.dp,
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            textStyle = MiuixTheme.textStyles.footnote1,
                            colors = ButtonDefaults.textButtonColorsPrimary()
                        )
                        if (onDismissClick != null) {
                            Spacer(Modifier.width(4.dp))
                            MiuixIconButton(
                                onClick = onDismissClick,
                                minHeight = 32.dp,
                                minWidth = 32.dp
                            ) {
                                MiuixIcon(
                                    imageVector = MiuixIcons.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            UiStyle.NATIVE -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        M3Text(
                            text = stringResource(R.string.changed_scope, targetLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        M3Button(onClick = onApplyClick) {
                            M3Text(stringResource(R.string.restart_now))
                        }
                        if (onDismissClick != null) {
                            M3IconButton(onClick = onDismissClick) {
                                M3Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                            }
                        }
                    }
                }
            }
        }
    }
}

data class VisualStyleOption(
    val index: Int,
    val label: String,
    val subtitle: String? = null,
    val preview: @Composable (isSelected: Boolean, fgColor: Color, accentColor: Color) -> Unit
)

/**
 * Visual style selector using official Miuix `Card` (`PressFeedbackType.Sink`) + `MiuixText`.
 */
@Composable
fun HyperGoVisualStyleSelector(
    title: String? = null,
    options: List<VisualStyleOption>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    onSelect: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val safeSelected = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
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
                    val selected = option.index == safeSelected
                    val containerColor = if (selected) {
                        MiuixTheme.colorScheme.secondaryContainer
                    } else {
                        MiuixTheme.colorScheme.surfaceContainerHigh
                    }
                    val labelColor = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    }

                    MiuixCard(
                        modifier = tileModifier,
                        cornerRadius = 12.dp,
                        insideMargin = PaddingValues(10.dp),
                        colors = CardDefaults.defaultColors(color = containerColor),
                        pressFeedbackType = PressFeedbackType.Sink,
                        showIndication = true,
                        onClick = {
                            if (option.index != safeSelected) {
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
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = labelColor,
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
                    val selected = option.index == safeSelected
                    Surface(
                        onClick = { onSelect(option.index) },
                        modifier = tileModifier,
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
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
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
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
fun SignalStyleMiniCanvas(
    styleCode: Int,
    color: Color,
    stacked: Boolean = true,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    TrueSignalStyleIcon(
        styleCode = styleCode,
        color = color,
        stacked = stacked,
        config = config,
        modifier = modifier
    )
}

@Composable
fun WifiStyleMiniCanvas(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    TrueWifiStyleIcon(
        styleCode = styleCode,
        color = color,
        config = config,
        modifier = modifier
    )
}

@Composable
fun BatteryStyleMiniCanvas(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    TrueBatteryStyleIcon(
        styleCode = styleCode,
        color = color,
        config = config,
        modifier = modifier
    )
}

@Composable
fun NetSpeedStyleMiniPreview(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    useLiveTraffic: Boolean = false,
    modifier: Modifier = Modifier
) {
    TrueNetSpeedStylePreview(
        styleCode = styleCode,
        color = color,
        config = config,
        useLiveTraffic = useLiveTraffic,
        modifier = modifier
    )
}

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
            VisualStyleOption(BatteryVisualStyle.DEFAULT.code, resources.getString(R.string.system_default)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.DEFAULT.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.ICON_ONLY.code, resources.getString(R.string.battery_style_icon_only)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.ICON_ONLY.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.PERCENT_INSIDE.code, resources.getString(R.string.battery_style_percent_inside)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.PERCENT_INSIDE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.PERCENT_OUTSIDE.code, resources.getString(R.string.battery_style_percent_outside)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.PERCENT_OUTSIDE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.TEXT_ONLY.code, resources.getString(R.string.battery_style_number_only)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.TEXT_ONLY.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.TOP_LINE.code, resources.getString(R.string.battery_style_top_line)) { _, fg, _ ->
                TrueBatteryStyleIcon(
                    styleCode = BatteryVisualStyle.TOP_LINE.code,
                    color = fg,
                    config = config
                )
            },
            VisualStyleOption(BatteryVisualStyle.HIDDEN.code, resources.getString(R.string.battery_style_hidden)) { _, fg, _ ->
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
    modifier: Modifier = Modifier
) {
    TrueHyperOsStatusBarPreview(
        config = config,
        modifier = modifier
    )
}

// ============================================================================
// Geek Clock Format Token Chips + Live SimpleDateFormat Preview (Miuix Card + TextButton)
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
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val effectivePat = currentPattern.ifBlank { "HH:mm:ss" }
    val context = LocalContext.current
    val clockLocale = remember(context) { AppLanguage.systemLocale(context) }
    val previewResult = remember(effectivePat, nowMillis, clockLocale) {
        runCatching {
            SimpleDateFormat(effectivePat.replace("\\n", "\n"), clockLocale)
                .format(Date(nowMillis))
        }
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
                        previewResult.fold(
                            onSuccess = { formatted ->
                                MiuixText(
                                    text = formatted,
                                    style = MiuixTheme.textStyles.headline1.merge(TabularNumStyle),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End
                                )
                            },
                            onFailure = {
                                MiuixText(
                                    text = stringResource(R.string.invalid_pattern),
                                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                    color = MiuixTheme.colorScheme.error
                                )
                            }
                        )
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
                        previewResult.fold(
                            onSuccess = { formatted ->
                                M3Text(
                                    text = formatted,
                                    style = MaterialTheme.typography.bodyMedium.merge(TabularNumStyle)
                                )
                            },
                            onFailure = {
                                M3Text(
                                    text = stringResource(R.string.invalid_pattern),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        )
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
                                    imageVector = MiuixIcons.Sort,
                                    contentDescription = stringResource(R.string.hold_and_drag_reorder),
                                    tint = if (isDraggingThis) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantActions
                                    },
                                    modifier = Modifier.size(18.dp)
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
                                    imageVector = MiuixIcons.ExpandLess,
                                    contentDescription = stringResource(R.string.move_up),
                                    tint = if (index > 0) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(18.dp)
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
                                    imageVector = MiuixIcons.ExpandMore,
                                    contentDescription = stringResource(R.string.move_down),
                                    tint = if (index < items.lastIndex) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(18.dp)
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
