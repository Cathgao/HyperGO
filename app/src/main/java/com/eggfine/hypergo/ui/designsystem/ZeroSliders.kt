package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SliderDefaults as MiuixSliderDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Where the zero of a slider is that goes both ways, from 0 at its start to 1 at its end, or null for one that only goes up. */
internal fun zeroOf(range: ClosedFloatingPointRange<Float>): Float? =
    if (range.start < 0f && range.endInclusive > 0f) -range.start / (range.endInclusive - range.start) else null

/** The slider of miuix, filled from [zero] to the thumb. Miuix can only fill from the start, so its own track is see-through. */
@Composable
internal fun MiuixZeroSlider(
    zero: Float,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    isDragging: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val track = if (enabled) colors.sliderBackground else colors.disabledSecondary
    val fill = if (enabled) colors.primary else colors.disabledPrimarySlider
    // Moves like the thumb, which miuix animates this way.
    val at by animateFloatAsState(
        fraction(value, valueRange),
        if (isDragging) spring(0.9f, 1755f, 0.0001f) else spring(0.96f, 322f, 0.0001f),
        label = "slider fill"
    )
    MiuixSlider(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val round = CornerRadius(size.height / 2f)
                val room = size.width - size.height
                startToEnd {
                    drawRoundRect(track, cornerRadius = round)
                    drawRoundRect(
                        fill,
                        Offset(minOf(zero, at) * room, 0f),
                        Size(kotlin.math.abs(at - zero) * room + size.height, size.height),
                        round
                    )
                }
            },
        enabled = enabled,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        colors = MiuixSliderDefaults.sliderColors(
            foregroundColor = Color.Transparent,
            disabledForegroundColor = Color.Transparent,
            backgroundColor = Color.Transparent,
            disabledBackgroundColor = Color.Transparent
        ),
        hapticEffect = MiuixSliderDefaults.SliderHapticEffect.Step
    )
}

/** The same for Material, whose centered track only knows a zero in the middle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaterialZeroSlider(
    zero: Float,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val colors = SliderDefaults.colors()
    val track = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor
    val fill = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
    val state = remember(valueRange) { SliderState(value, 0, valueRange) }
    SideEffect { state.value = value }
    Slider(
        state = state,
        onValueChange = onValueChange,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        track = {
            Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                val thumb = fraction(value, valueRange) * size.width
                val middle = zero * size.width
                // The gap that Material leaves around the thumb.
                val gap = 8.dp.toPx()
                startToEnd {
                    piece(track, 0f, minOf(thumb - gap, middle))
                    piece(fill, middle, thumb - gap)
                    piece(fill, thumb + gap, middle)
                    piece(track, maxOf(thumb + gap, middle), size.width)
                }
            }
        }
    )
}

private fun fraction(value: Float, range: ClosedFloatingPointRange<Float>) =
    ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

private inline fun DrawScope.startToEnd(block: DrawScope.() -> Unit) =
    if (layoutDirection == LayoutDirection.Rtl) scale(-1f, 1f, block = block) else block()

/** Round at the ends of the whole track only. */
private fun DrawScope.piece(color: Color, from: Float, to: Float) {
    if (to <= from) return
    val outer = CornerRadius(minOf(8.dp.toPx(), to - from))
    val inner = CornerRadius(minOf(2.dp.toPx(), to - from))
    val start = if (from <= 0f) outer else inner
    val end = if (to >= size.width) outer else inner
    drawPath(Path().apply { addRoundRect(RoundRect(Rect(from, 0f, to, size.height), start, end, end, start)) }, color)
}
