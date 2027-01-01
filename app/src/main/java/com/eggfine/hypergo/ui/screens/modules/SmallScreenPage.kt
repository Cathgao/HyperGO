package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.parseColorCode
import kotlin.math.roundToInt

/** One-handed mode as a small screen in a lower corner. */
@Composable
fun SmallScreenPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    val mode = config.oneHanded
    HyperGoPageList(contentPadding, modifier, pinned = { SmallScreenPreview(mode, config.flyme.takeIf { it.hover }?.drop ?: 0) }) {
        item {
            HyperGoCard {
                val replace = LocalReplaceWithUndo.current
                HyperGoSwitchItem(
                    title = stringResource(R.string.small_screen),
                    summary = if (config.flyme.hover) stringResource(R.string.small_screen_replaces, stringResource(R.string.fly_hover))
                        else stringResource(R.string.small_screen_summary),
                    checked = mode.enabled && !config.flyme.hover,
                    onCheckedChange = { v ->
                        // Only one of them can have the gesture.
                        if (config.flyme.hover) replace(HyperGoApp.str(R.string.other_turned_off, HyperGoApp.str(R.string.fly_hover))) {
                            onUpdate { it.copy(oneHanded = it.oneHanded.copy(enabled = true), flyme = it.flyme.copy(hover = false)) }
                        } else onUpdate.oneHanded { it.copy(enabled = v) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoReveal(mode.enabled && !config.flyme.hover) {
                HyperGoCard {
                    HyperGoDropdownItem(
                        title = stringResource(R.string.small_screen_side),
                        summary = if (mode.side == OneHandedConfig.SIDE_FOLLOW) stringResource(R.string.small_screen_side_follow_summary) else null,
                        options = listOf(
                            stringResource(R.string.small_screen_side_follow), stringResource(R.string.zone_bottom_left), stringResource(R.string.zone_bottom_right)
                        ),
                        selectedIndex = mode.side,
                        onSelectedIndexChange = { v -> onUpdate.oneHanded { it.copy(side = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.small_screen_size),
                        value = mode.scale.toFloat(),
                        valueRange = OneHandedConfig.SCALE.first.toFloat()..OneHandedConfig.SCALE.last.toFloat(),
                        defaultValue = 72f,
                        unitSuffix = "%",
                        isInteger = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onLiveValueChange = { v -> onUpdate.oneHanded { it.copy(scale = v.roundToInt()) } },
                        onValueChangeFinished = { v -> onUpdate.oneHanded { it.copy(scale = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.small_screen_margin),
                        value = mode.marginDp.toFloat(),
                        valueRange = OneHandedConfig.MARGIN.first.toFloat()..OneHandedConfig.MARGIN.last.toFloat(),
                        defaultValue = 0f,
                        unitSuffix = "dp",
                        isInteger = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onLiveValueChange = { v -> onUpdate.oneHanded { it.copy(marginDp = v.roundToInt()) } },
                        onValueChangeFinished = { v -> onUpdate.oneHanded { it.copy(marginDp = v.roundToInt()) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        item {
            HyperGoReveal(mode.enabled) {
                HyperGoCard {
                    HyperGoDropdownItem(
                        title = stringResource(R.string.small_screen_background),
                        options = listOf(stringResource(R.string.small_screen_wallpaper), stringResource(R.string.small_screen_plain)),
                        selectedIndex = mode.background,
                        onSelectedIndexChange = { v -> onUpdate.oneHanded { it.copy(background = v) } }
                    )
                    HyperGoReveal(mode.background == OneHandedConfig.BACKGROUND_COLOR) {
                        HyperGoDivider()
                        HyperGoColorItem(
                            title = stringResource(R.string.small_screen_color),
                            value = "#%06X".format(null, mode.backgroundColor),
                            defaultValue = "#000000"
                        ) { code -> parseColorCode(code)?.let { color -> onUpdate.oneHanded { it.copy(backgroundColor = color.toArgb() and 0xFFFFFF) } } }
                    }
                    HyperGoReveal(!config.flyme.hover) {
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = stringResource(R.string.small_screen_keep),
                            summary = stringResource(R.string.small_screen_keep_summary),
                            checked = mode.keepOnSwitch,
                            onCheckedChange = { v -> onUpdate.oneHanded { it.copy(keepOnSwitch = v) } }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

private val PHONE_WIDTH = 104.dp
private val PHONE_HEIGHT = 226.dp

/** Phones with the small screen in their corners. */
@Composable
internal fun SmallScreenPreview(mode: OneHandedConfig, drop: Int = 0) {
    val isDark = LocalIsDarkTheme.current
    val scale by animateFloatAsState(if (mode.enabled && drop == 0) mode.scale / 100f else 1f, label = "scale")
    val offset by animateFloatAsState(drop / 100f, label = "hover")
    val side by animateFloatAsState(if (mode.side == OneHandedConfig.SIDE_LEFT) 0f else 1f, label = "side")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(PHONE_WIDTH, PHONE_HEIGHT).clearAndSetSemantics {}) { phone(mode, scale, side, isDark, offset) }
    }
}

private fun DrawScope.phone(mode: OneHandedConfig, scale: Float, side: Float, isDark: Boolean, drop: Float) {
    val radius = size.width * 0.15f
    val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius))) }
    clipPath(outline) {
        if (mode.background == OneHandedConfig.BACKGROUND_WALLPAPER) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF4A78B8), Color(0xFF7A6AB0), Color(0xFF3E8C98)), Offset.Zero, Offset(size.width, size.height)))
        } else {
            drawRect(Color(mode.backgroundColor or 0xFF000000.toInt()))
        }
        // The preview is about a quarter as wide as a phone.
        val margin = mode.marginDp * size.width / 375f * ((1f - scale) / (1f - mode.scale / 100f)).coerceIn(0f, 1f)
        val screen = Size(size.width * scale, size.height * scale)
        val at = Offset(margin + (size.width - screen.width - margin * 2f) * side, size.height - screen.height - margin + drop * size.height)
        val page = if (isDark) Color(0xFF17181C) else Color(0xFFF7F7F9)
        val card = if (isDark) Color(0xFF2A2C32) else Color.White
        val ink = if (isDark) Color(0xFFE6E8EE) else Color(0xFF2A2D34)
        fun box(color: Color, x: Float, y: Float, width: Float, height: Float, corner: Float) = drawRoundRect(
            color, at + Offset(x * screen.width, y * screen.height), Size(width * screen.width, height * screen.height),
            CornerRadius(corner * screen.width)
        )
        box(page, 0f, 0f, 1f, 1f, 0.15f)
        box(ink.copy(alpha = 0.7f), 0.12f, 0.035f, 0.16f, 0.012f, 0.02f)
        box(ink.copy(alpha = 0.7f), 0.74f, 0.035f, 0.14f, 0.012f, 0.02f)
        box(ink.copy(alpha = 0.85f), 0.1f, 0.11f, 0.42f, 0.03f, 0.03f)
        box(Color(0xFF3482FF), 0.07f, 0.185f, 0.86f, 0.15f, 0.07f)
        for (i in 0 until 4) {
            val y = 0.36f + i * 0.13f
            box(card, 0.07f, y, 0.86f, 0.11f, 0.07f)
            box(ink.copy(alpha = 0.45f), 0.14f, y + 0.047f, 0.34f - i % 2 * 0.08f, 0.016f, 0.02f)
        }
        box(ink.copy(alpha = 0.6f), 0.3925f, 0.975f - drop, 0.215f, 0.009f, 0.02f)
    }
    drawPath(outline, (if (isDark) Color.White else Color.Black).copy(alpha = 0.16f), style = Stroke(1.5.dp.toPx()))
}
