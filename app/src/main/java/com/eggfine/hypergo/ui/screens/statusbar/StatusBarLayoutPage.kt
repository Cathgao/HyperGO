package com.eggfine.hypergo.ui.screens.statusbar

import com.eggfine.hypergo.ui.screens.modules.missingPacks
import com.eggfine.hypergo.ui.screens.LocalOpenSetting
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.data.FlymePack
import androidx.annotation.StringRes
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.IconSlotSpec
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemHiddenIcons
import com.eggfine.hypergo.ui.catalog.unsetNotificationIcons
import com.eggfine.hypergo.ui.designsystem.HighlightGroup
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDraggableReorderList
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoFold
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.preview.PreviewScene
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable

/** Where a status icon can be hidden, in the order of the tabs. Also the groups of the icon settings in the catalog. */
private val ICON_PLACES = listOf(R.string.icon_place_status_bar, R.string.icon_place_control_center)

/**
 * Everything that affects the status bar as a whole. Size and position only change the status bar at
 * the top of the screen; Control Center and the lock screen keep their own layout. Per-icon sizes on
 * the other pages are applied inside the row, on top of these values.
 */
@Composable
fun StatusBarLayoutPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.ICONS_AND_NOTIFICATIONS) }
    ) {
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
                    step = 0.5f,
                    liveUpdateWhileDragging = true,
                    valueLabel = { v -> rowOffsetLabel(halfStep(v)) },
                    onValueChangeFinished = { v ->
                        val dp = halfStep(v).coerceIn(-8f, 8f)
                        onUpdate { it.copy(rowOffsetYDp = dp) }
                    }
                )
                HyperGoDivider()
                RowMarginSlider(R.string.row_left_margin, R.string.row_left_margin_summary, config.rowLeftMarginDp) { dp ->
                    onUpdate { it.copy(rowLeftMarginDp = dp) }
                }
                HyperGoDivider()
                RowMarginSlider(R.string.row_right_margin, R.string.row_right_margin_summary, config.rowRightMarginDp) { dp ->
                    onUpdate { it.copy(rowRightMarginDp = dp) }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.general_rules))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.adaptive_light_dark_sampling),
                    options = listOf(stringResource(R.string.system_default), stringResource(R.string.force_on), stringResource(R.string.force_off)),
                    selectedIndex = config.regionSamplingMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(regionSamplingMode = idx) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_notification_icons))
            HyperGoCard {
                if (rememberNotificationIconsOff()) {
                    NotificationIconsOffItem()
                    HyperGoDivider()
                }
                HyperGoSliderItem(
                    title = stringResource(R.string.maximum_notification_icons),
                    value = config.notifMaxIcons.toFloat(),
                    valueRange = 1f..10f,
                    defaultValue = 0f,
                    // Two lines take more than the slider goes to.
                    unsetPosition = if (config.notifTwoLines) 10f else 1f,
                    unsetLabel = LocalResources.current.unsetNotificationIcons(config),
                    unitSuffix = stringResource(R.string.unit_icons),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { stringResource(R.string.value_count, it.roundToInt()) },
                    onValueChangeFinished = { v -> onUpdate { it.copy(notifMaxIcons = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.notif_two_lines),
                    summary = stringResource(R.string.notif_two_lines_summary),
                    checked = config.notifTwoLines,
                    onCheckedChange = { v -> onUpdate { it.copy(notifTwoLines = v) } }
                )
                HyperGoReveal(config.notifTwoLines) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.notif_icon_size),
                        value = (config.notifIconScale * 100).roundToInt().toFloat(),
                        valueRange = 50f..100f,
                        defaultValue = 78f,
                        unitSuffix = "%",
                        isInteger = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(notifIconScale = v.roundToInt() / 100f) } }
                    )
                }
                HyperGoDivider()
                val hasGlyphs = missingPacks(FlymePack.GLYPHS).isEmpty()
                val openSetting = LocalOpenSetting.current
                HyperGoDropdownItem(
                    title = stringResource(R.string.notif_icon_look),
                    summary = stringResource(R.string.notif_icon_look_summary),
                    options = listOf(
                        stringResource(R.string.notif_icon_look_original), stringResource(R.string.notif_icon_look_plain), stringResource(R.string.fly_glyphs)
                    ),
                    selectedIndex = if (config.notifGlyphs && hasGlyphs) 2 else if (config.notifPlainIcons) 1 else 0,
                    onSelectedIndexChange = { index ->
                        when {
                            index < 2 -> onUpdate { it.copy(notifPlainIcons = index == 1, notifGlyphs = false) }
                            hasGlyphs -> onUpdate { it.copy(notifPlainIcons = false, notifGlyphs = true) }
                            // They are fetched there.
                            else -> openSetting(HyperGoSubPage.FLYME, R.string.fly_glyphs)
                        }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** The order of the icons, which of them move to the left side, and the icon that several can share. */
@Composable
fun IconArrangementPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    var expandOrder by rememberSaveable { mutableStateOf(false) }
    val replace = LocalReplaceWithUndo.current
    val slotLabelMap = StatusBarCatalog.allIconSlots.associate { it.slot to stringResource(it.labelRes) }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.ICONS) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.custom_order))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_custom_icon_order),
                    checked = config.iconCustomOrderEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(iconCustomOrderEnabled = v) } }
                )
                HyperGoReveal(config.iconCustomOrderEnabled) {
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
                    HyperGoReveal(expandOrder) {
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
                            onClick = {
                                replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.custom_order))) {
                                    onUpdate { it.copy(iconCustomOrder = StatusBarCatalog.defaultIconOrder) }
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.move_icons_left))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_left_side_status_icon_area),
                    summary = stringResource(R.string.enable_left_side_status_icon_area_summary),
                    checked = config.leftContainerEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(leftContainerEnabled = v) } }
                )
                HyperGoReveal(config.leftContainerEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.only_when_unlocked),
                        checked = config.leftContainerUnlockedOnly,
                        onCheckedChange = { v -> onUpdate { it.copy(leftContainerUnlockedOnly = v) } }
                    )
                    HighlightGroup(R.string.move_icons_left) {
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
                HyperGoReveal(config.compoundIconEnabled) {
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
                        onClick = {
                            replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.combined_icon_priority))) {
                                onUpdate { it.copy(compoundIconPriority = StatusBarCatalog.defaultCompoundPriority) }
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Which icons the status bar and Control Center show. */
@Composable
fun IconVisibilityPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val highlighted = LocalHighlightedRow.current
    val connectedDevices = StatusBarCatalog.allIconSlots.filter { it.categoryRes == R.string.hyperconnect_devices }
    val isDeviceSought = highlighted?.group in ICON_PLACES && connectedDevices.any { stringResource(it.labelRes) == highlighted?.title }
    var targetTab by rememberSaveable { mutableIntStateOf(ICON_PLACES.indexOf(highlighted?.group).coerceAtLeast(0)) }
    var showsDevices by rememberSaveable { mutableStateOf(isDeviceSought) }
    val replace = LocalReplaceWithUndo.current
    val hiddenBySystem = SystemHiddenIcons.read(LocalContext.current)

    // Coming from the list of changed settings: show the place where the icon is hidden.
    LaunchedEffect(highlighted) {
        val place = ICON_PLACES.indexOfFirst { it == highlighted?.group }
        if (place >= 0) targetTab = place
        if (isDeviceSought) showsDevices = true
    }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.ICONS) }
    ) {
        val place = ICON_PLACES[targetTab]
        val hiddenSlots = if (targetTab == 0) config.hiddenStatusBarSlots else config.hiddenControlCenterSlots
        val inControlCenter = targetTab == 1

        item(key = "hidden_by_system") {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.ignore_system_icon_hiding),
                    summary = stringResource(R.string.ignore_system_icon_hiding_summary),
                    checked = config.ignoreSysIconHide,
                    onCheckedChange = { v -> onUpdate { it.copy(ignoreSysIconHide = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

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
                    options = ICON_PLACES.map { stringResource(it) },
                    selectedIndex = targetTab,
                    onSelect = { targetTab = it }
                )
            }
        }

        @Composable
        fun IconRows(specs: List<IconSlotSpec>) {
            specs.forEachIndexed { idx, spec ->
                if (idx > 0) HyperGoDivider()
                val shown = spec.slot !in hiddenSlots
                HighlightGroup(place) {
                    if (shown && StatusIconRules.isHiddenBySystem(config, spec.slot, hiddenBySystem, inControlCenter)) {
                        // A switch that is on would say that it shows.
                        HyperGoActionItem(
                            title = stringResource(spec.labelRes),
                            summary = stringResource(R.string.icon_hidden_by_system),
                            onClick = {
                                replace(HyperGoApp.str(R.string.setting_was_turned_on, HyperGoApp.str(R.string.ignore_system_icon_hiding))) {
                                    onUpdate { it.copy(ignoreSysIconHide = true) }
                                }
                            }
                        )
                    } else {
                        HyperGoSwitchItem(
                            title = stringResource(spec.labelRes),
                            summary = when {
                                !shown -> stringResource(R.string.state_hidden)
                                inControlCenter && spec.slot in StatusBarCatalog.neverInControlCenter -> stringResource(R.string.icon_never_in_control_center)
                                else -> null
                            },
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
                // For both places, so it is not one of the group.
                if (spec.slot == "alarm_clock") {
                    HyperGoDivider()
                    AlarmHoursSlider(config.alarmPreRingHours) { hours -> onUpdate { it.copy(alarmPreRingHours = hours) } }
                }
            }
        }

        StatusBarCatalog.allIconSlots.groupBy { it.categoryRes }.forEach { (categoryRes, specs) ->
            item(key = categoryRes) {
                if (specs == connectedDevices) {
                    val shownCount = StatusIconRules.countShown(config, specs.map { it.slot }, hiddenBySystem, inControlCenter)
                    HyperGoCard {
                        HyperGoFold(
                            title = stringResource(categoryRes),
                            summary = stringResource(R.string.icons_shown_of, shownCount, specs.size),
                            isOpen = showsDevices,
                            onOpenChange = { showsDevices = it }
                        ) {
                            IconRows(specs)
                        }
                    }
                } else {
                    HyperGoSectionTitle(stringResource(categoryRes))
                    HyperGoCard { IconRows(specs) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AlarmHoursSlider(hours: Int, onChange: (Int) -> Unit) = HyperGoSliderItem(
    title = stringResource(R.string.show_alarm_only_before_it_rings),
    value = hours.toFloat(),
    valueRange = 0f..24f,
    defaultValue = 0f,
    unitSuffix = stringResource(R.string.unit_hours),
    isInteger = true,
    liveUpdateWhileDragging = true,
    valueLabel = { if (it.roundToInt() == 0) stringResource(R.string.state_off_closed) else stringResource(R.string.value_hours_before, it.roundToInt()) },
    onValueChangeFinished = { onChange(it.roundToInt()) }
)

private fun Set<String>.with(slot: String, present: Boolean): Set<String> = if (present) this + slot else this - slot

/** Rounds to 0.5 dp so the slider lands on even values. */
private fun halfStep(v: Float): Float = (v * 2f).roundToInt() / 2f

@Composable
private fun RowMarginSlider(@StringRes title: Int, @StringRes summary: Int, value: Float, onChange: (Float) -> Unit) = HyperGoSliderItem(
    title = stringResource(title),
    summary = stringResource(summary),
    value = value.coerceIn(-24f, 24f),
    valueRange = -24f..24f,
    defaultValue = 0f,
    unitSuffix = "dp",
    step = 0.5f,
    liveUpdateWhileDragging = true,
    valueLabel = { rowMarginLabel(halfStep(it)) },
    onValueChangeFinished = { onChange(halfStep(it).coerceIn(-24f, 24f)) }
)

@Composable
private fun rowMarginLabel(dp: Float): String {
    if (abs(dp) < 0.01f) return "0 dp"
    val amount = abs(dp).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (dp > 0f) stringResource(R.string.inward_dp, amount) else stringResource(R.string.outward_dp, amount)
}

@Composable
private fun rowOffsetLabel(dp: Float): String {
    if (abs(dp) < 0.01f) return "0 dp"
    val amount = abs(dp).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (dp > 0f) stringResource(R.string.down_dp, amount) else stringResource(R.string.up_dp, amount)
}
