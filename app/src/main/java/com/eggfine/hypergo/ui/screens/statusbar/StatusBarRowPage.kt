package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Whole-row size and vertical position of the collapsed status bar. Only the status bar at the top of
 * the screen changes; Control Center and the lock screen keep their own layout. Per-icon sizes on the
 * other pages are applied inside the row, on top of these values.
 */
@Composable
fun StatusBarRowPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.row_adjustments))
            HyperGoCard {
                HyperGoSliderItem(
                    title = stringResource(R.string.row_size),
                    summary = stringResource(R.string.row_size_summary),
                    value = (config.rowScale * 100f).roundToInt().toFloat().coerceIn(60f, 140f),
                    valueRange = 60f..140f,
                    defaultValue = 100f,
                    unitSuffix = "%",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = {
                        val pct = it.roundToInt().coerceIn(60, 140)
                        if (pct == 100) stringResource(R.string.value_default_100_percent) else "$pct%"
                    },
                    onValueChangeFinished = { v ->
                        val pct = v.roundToInt().coerceIn(60, 140)
                        onUpdate { it.copy(rowScale = pct / 100f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.row_vertical_position),
                    summary = stringResource(R.string.row_vertical_position_summary),
                    value = config.rowOffsetYDp.coerceIn(-8f, 8f),
                    valueRange = -8f..8f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { v -> rowOffsetLabel(halfStep(v)) },
                    onValueChangeFinished = { v ->
                        val dp = halfStep(v).coerceIn(-8f, 8f)
                        onUpdate { it.copy(rowOffsetYDp = dp) }
                    }
                )
            }
        }
    }
}

/** Rounds to 0.5 dp so the slider lands on even values. */
private fun halfStep(v: Float): Float = (v * 2f).roundToInt() / 2f

@Composable
private fun rowOffsetLabel(dp: Float): String {
    if (abs(dp) < 0.01f) return stringResource(R.string.value_default_0dp)
    val amount = abs(dp).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (dp > 0f) stringResource(R.string.down_dp, amount) else stringResource(R.string.up_dp, amount)
}
