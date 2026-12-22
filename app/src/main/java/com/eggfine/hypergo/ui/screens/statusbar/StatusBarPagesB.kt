package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.StatusBarTapAction
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDraggableReorderList
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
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
                        unitSuffix = "x",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.2fx".format(Locale.ROOT, (it * 20f).roundToInt() / 20f) },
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
                            valueRange = 0f..500f,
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
fun IconTunerPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    var targetTab by remember { mutableIntStateOf(0) }
    var expandOrder by remember { mutableStateOf(false) }
    val slotLabelMap = StatusBarCatalog.allIconSlots.associate { it.slot to stringResource(it.labelRes) }

    // Coming from search or the list of changed settings: show the place where the icon is hidden.
    val highlightedSlot = LocalHighlightedItemTitle.current?.let { title ->
        slotLabelMap.entries.firstOrNull { it.value == title }?.key
    }
    LaunchedEffect(highlightedSlot) {
        if (highlightedSlot in config.hiddenStatusBarSlots) {
            targetTab = 0
        } else if (highlightedSlot in config.hiddenControlCenterSlots) {
            targetTab = 1
        }
    }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.general_rules))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.ignore_system_icon_hiding),
                    checked = config.ignoreSysIconHide,
                    onCheckedChange = { v -> onUpdate { it.copy(ignoreSysIconHide = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.maximum_notification_icons),
                    value = config.notifMaxIcons.toFloat(),
                    valueRange = 0f..10f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_icons),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 0) stringResource(R.string.default_value) else stringResource(R.string.value_count, it.roundToInt()) },
                    onValueChangeFinished = { v -> onUpdate { it.copy(notifMaxIcons = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.show_alarm_only_before_it_rings),
                    value = config.alarmPreRingHours.toFloat(),
                    valueRange = 0f..24f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_hours),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 0) stringResource(R.string.state_off_closed) else stringResource(R.string.value_hours_before, it.roundToInt()) },
                    onValueChangeFinished = { v -> onUpdate { it.copy(alarmPreRingHours = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.custom_order))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_custom_icon_order),
                    checked = config.iconCustomOrderEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(iconCustomOrderEnabled = v) } }
                )
                if (config.iconCustomOrderEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.move_invisible_icons_forward_automatically),
                        checked = config.iconAutoMoveInvisible,
                        onCheckedChange = { v -> onUpdate { it.copy(iconAutoMoveInvisible = v) } }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = if (expandOrder) stringResource(R.string.collapse_order_list) else stringResource(R.string.adjust_icon_order),
                        summary = if (expandOrder) stringResource(R.string.drag_handle_or_long_press_item) else null,
                        trailingText = if (expandOrder) stringResource(R.string.collapse) else stringResource(R.string.expand),
                        onClick = { expandOrder = !expandOrder }
                    )
                    if (expandOrder) {
                        val reorderItems = remember(config.iconCustomOrder, slotLabelMap) {
                            config.iconCustomOrder.map { slot -> slot to (slotLabelMap[slot] ?: slot) }
                        }
                        HyperGoDivider()
                        HyperGoDraggableReorderList(
                            items = reorderItems,
                            onMove = { fromIdx, toIdx ->
                                onUpdate { c ->
                                    val list = c.iconCustomOrder.toMutableList()
                                    if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
                                        val moved = list.removeAt(fromIdx)
                                        list.add(toIdx, moved)
                                    }
                                    c.copy(iconCustomOrder = list)
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.restore_default_order),
                            onClick = { onUpdate { it.copy(iconCustomOrder = StatusBarCatalog.defaultIconOrder) } }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        val hiddenSlots = if (targetTab == 0) config.hiddenStatusBarSlots else config.hiddenControlCenterSlots
        stickyHeader(key = "icon_place") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(LocalHyperGoColors.current.pageBackground)
                    .padding(bottom = 6.dp)
            ) {
                HyperGoSectionTitle(
                    if (hiddenSlots.isEmpty()) {
                        stringResource(R.string.show_icons)
                    } else {
                        stringResource(R.string.show_icons_hidden, hiddenSlots.size)
                    }
                )
                HyperGoSegmentedTabs(
                    options = listOf(
                        stringResource(R.string.icon_place_status_bar),
                        stringResource(R.string.icon_place_control_center)
                    ),
                    selectedIndex = targetTab,
                    onSelect = { targetTab = it }
                )
            }
        }

        val grouped = StatusBarCatalog.allIconSlots.groupBy { it.categoryRes }
        grouped.forEach { (categoryRes, specs) ->
            item(key = categoryRes) {
                HyperGoSectionTitle(stringResource(categoryRes))
                HyperGoCard {
                    specs.forEachIndexed { idx, spec ->
                        if (idx > 0) HyperGoDivider()
                        val shown = spec.slot !in hiddenSlots
                        HyperGoSwitchItem(
                            title = stringResource(spec.labelRes),
                            summary = if (shown) null else stringResource(R.string.state_hidden),
                            checked = shown,
                            onCheckedChange = { show ->
                                onUpdate { c ->
                                    if (targetTab == 0) {
                                        c.copy(hiddenStatusBarSlots = c.hiddenStatusBarSlots.with(spec.slot, !show))
                                    } else {
                                        c.copy(hiddenControlCenterSlots = c.hiddenControlCenterSlots.with(spec.slot, !show))
                                    }
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

private fun Set<String>.with(slot: String, present: Boolean): Set<String> = if (present) this + slot else this - slot

@Composable
fun LeftAndCompoundPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.move_icons_left))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_left_side_status_icon_area),
                    summary = stringResource(R.string.enable_left_side_status_icon_area_summary),
                    checked = config.leftContainerEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(leftContainerEnabled = v) } }
                )
                if (config.leftContainerEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.only_when_unlocked),
                        checked = config.leftContainerUnlockedOnly,
                        onCheckedChange = { v -> onUpdate { it.copy(leftContainerUnlockedOnly = v) } }
                    )
                    StatusBarCatalog.leftContainerSlotLabels.forEach { (slot, labelRes) ->
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = stringResource(labelRes),
                            checked = config.leftContainerSlots.contains(slot),
                            onCheckedChange = { checked ->
                                onUpdate { c ->
                                    val next = c.leftContainerSlots.toMutableSet()
                                    if (checked) next.add(slot) else next.remove(slot)
                                    c.copy(leftContainerSlots = next)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.combined_icon))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.merge_into_one_slot),
                    summary = stringResource(R.string.merge_into_one_slot_summary),
                    checked = config.compoundIconEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(compoundIconEnabled = v) } }
                )
                if (config.compoundIconEnabled) {
                    val compoundItems = config.compoundIconPriority.map { slot ->
                        slot to (StatusBarCatalog.compoundSlotLabels[slot]?.let { stringResource(it) } ?: slot)
                    }
                    HyperGoDivider()
                    HyperGoActionItem(title = stringResource(R.string.combined_icon_priority))
                    HyperGoDraggableReorderList(
                        items = compoundItems,
                        onMove = { fromIdx, toIdx ->
                            onUpdate { c ->
                                val list = c.compoundIconPriority.toMutableList()
                                if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
                                    val moved = list.removeAt(fromIdx)
                                    list.add(toIdx, moved)
                                }
                                c.copy(compoundIconPriority = list)
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.restore_default_priority),
                        onClick = { onUpdate { it.copy(compoundIconPriority = StatusBarCatalog.defaultCompoundPriority) } }
                    )
                }
            }
        }
    }
}

@Composable
fun IslandAndGesturePage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_always_on_island))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_hyperisland_always),
                    summary = stringResource(R.string.keep_hyperisland_always_summary),
                    checked = config.islandAlwaysOn,
                    onCheckedChange = { v -> onUpdate { it.copy(islandAlwaysOn = v) } }
                )
                if (config.islandAlwaysOn) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.always_on_width),
                        value = config.islandAlwaysOnWidthDp.toFloat(),
                        valueRange = 76f..190f,
                        defaultValue = 118f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnWidthDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.always_on_height),
                        value = config.islandAlwaysOnHeightDp.toFloat(),
                        valueRange = 18f..40f,
                        defaultValue = 28f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnHeightDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.top_vertical_adjustment),
                        value = config.islandAlwaysOnTopMarginDp.toFloat(),
                        valueRange = -6f..14f,
                        defaultValue = 0f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnTopMarginDp = v.roundToInt()) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.hyperisland_and_status_toasts))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_hyperisland_focus_notification_allowlist),
                    summary = stringResource(R.string.unlock_hyperisland_focus_notification_allowlist_summary),
                    checked = config.islandUnlockWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(islandUnlockWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_floating_windows_media_island),
                    summary = stringResource(R.string.unlock_floating_windows_media_island_summary),
                    checked = config.islandUnlockMediaMiniWindow,
                    onCheckedChange = { v -> onUpdate { it.copy(islandUnlockMediaMiniWindow = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_status_toasts),
                    summary = stringResource(R.string.hide_status_toasts_summary),
                    checked = config.hideStrongToast,
                    onCheckedChange = { v -> onUpdate { it.copy(hideStrongToast = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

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
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.region_sampling))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.adaptive_light_dark_sampling),
                    options = listOf(stringResource(R.string.default_value), stringResource(R.string.force_on), stringResource(R.string.force_off)),
                    selectedIndex = config.regionSamplingMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(regionSamplingMode = idx) } }
                )
            }
        }
    }
}
