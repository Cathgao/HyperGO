package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.StatusBarTapAction
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.rememberNetSpeedStyleOptions
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun NetworkSpeedPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val netSpeedStyleOptions = rememberNetSpeedStyleOptions(config)

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.network_speed))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.custom_network_speed),
                    checked = config.netSpeedEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(netSpeedEnabled = v) } }
                )
                if (config.netSpeedEnabled) {
                    HyperGoDivider()
                    HyperGoVisualStyleSelector(
                        title = stringResource(R.string.display_style),
                        options = netSpeedStyleOptions,
                        selectedIndex = config.netSpeedStyle,
                        columns = 2,
                        onSelect = { idx -> onUpdate { it.copy(netSpeedStyle = idx) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.unit_format),
                        options = listOf(stringResource(R.string.speed_unit_default), stringResource(R.string.speed_unit_minimal), stringResource(R.string.speed_unit_short), stringResource(R.string.speed_unit_full), stringResource(R.string.hide_units)),
                        selectedIndex = config.netSpeedUnitStyle,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(netSpeedUnitStyle = idx) } }
                    )
                    if (config.netSpeedHasTwoRows) {
                        HyperGoDivider()
                        HyperGoDropdownItem(
                            title = stringResource(R.string.two_line_alignment),
                            options = listOf(stringResource(R.string.align_left), stringResource(R.string.align_center), stringResource(R.string.align_right)),
                            selectedIndex = config.netSpeedAlignMode,
                            onSelectedIndexChange = { idx -> onUpdate { it.copy(netSpeedAlignMode = idx) } }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.refresh_interval),
                        value = config.netSpeedRefreshSec.toFloat(),
                        valueRange = 1f..6f,
                        defaultValue = 2f,
                        unitSuffix = stringResource(R.string.unit_seconds),
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { stringResource(R.string.value_seconds, it.roundToInt()) },
                        onValueChangeFinished = { v -> onUpdate { it.copy(netSpeedRefreshSec = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.font_scale),
                        value = config.netSpeedScale,
                        valueRange = 0.7f..1.4f,
                        defaultValue = 1.0f,
                        unitSuffix = "%",
                        step = 0.05f,
                        displayScale = 100f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(netSpeedScale = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.swap_value_and_direction_icon),
                        checked = config.netSpeedSwapIcon,
                        onCheckedChange = { v -> onUpdate { it.copy(netSpeedSwapIcon = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.netSpeedEnabled) {
            item {
                HyperGoSectionTitle(stringResource(R.string.auto_hide))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_at_low_speed),
                        checked = config.netSpeedAutoHide,
                        onCheckedChange = { v -> onUpdate { it.copy(netSpeedAutoHide = v) } }
                    )
                    if (config.netSpeedAutoHide) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.low_speed_threshold),
                            value = config.netSpeedHideThresholdKb.toFloat(),
                            valueRange = 0f..StatusBarConfig.MAX_NET_SPEED_THRESHOLD_KB.toFloat(),
                            defaultValue = 10f,
                            unitSuffix = "KB/s",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()} KB/s" },
                            onValueChangeFinished = { v ->
                                onUpdate { it.copy(netSpeedHideThresholdKb = v.roundToInt()) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TapGesturesPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.status_bar_tap_gestures))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.tap_empty_area),
                    options = StatusBarTapAction.entries.map { stringResource(it.labelRes) },
                    selectedIndex = config.gestureSingleTapAction,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(gestureSingleTapAction = idx) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.double_tap_empty_area),
                    options = StatusBarTapAction.entries.map { stringResource(it.labelRes) },
                    selectedIndex = config.gestureDoubleTapAction,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(gestureDoubleTapAction = idx) } }
                )
            }
        }
    }
}
