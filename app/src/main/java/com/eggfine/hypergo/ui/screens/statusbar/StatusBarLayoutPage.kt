package com.eggfine.hypergo.ui.screens.statusbar

import com.eggfine.hypergo.ui.screens.modules.missingPacks
import com.eggfine.hypergo.ui.screens.LocalOpenSetting
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.data.FlymePack
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.designsystem.HighlightGroup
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
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.preview.PreviewScene
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a status icon can be hidden, in the order of the tabs. Also the groups of the icon settings in the catalog. */
private val ICON_PLACES = listOf(R.string.icon_place_status_bar, R.string.icon_place_control_center)

/** Exported by the settings of HyperOS 4.0.6 and 4.0.10; the number of notification icons is one page further. */
private const val NOTIFICATION_STATUS_BAR_SETTINGS = "miui.intent.action.NOTIFICATION_STATUS_BAR_SETTINGS"

/** Whether HyperOS itself is set to show no notification icons, which HyperGO leaves as it is. */
@Composable
private fun rememberNotificationIconsOff(): Boolean {
    val context = LocalContext.current
    fun read() = runCatching { Settings.System.getInt(context.contentResolver, "status_bar_show_notification_icon", 1) == 0 }.getOrDefault(false)
    var isOff by remember { mutableStateOf(read()) }
    // It may have been changed in the settings meanwhile.
    LifecycleResumeEffect(Unit) {
        isOff = read()
        onPauseOrDispose {}
    }
    return isOff
}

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
                HyperGoSwitchItem(
                    title = stringResource(R.string.ignore_system_icon_hiding),
                    summary = stringResource(R.string.ignore_system_icon_hiding_summary),
                    checked = config.ignoreSysIconHide,
                    onCheckedChange = { v -> onUpdate { it.copy(ignoreSysIconHide = v) } }
                )
                HyperGoDivider()
                if (rememberNotificationIconsOff()) {
                    val context = LocalContext.current
                    val uiStyle = LocalUiStyle.current
                    val showFeedback = LocalHyperGoFeedback.current
                    HyperGoActionItem(
                        title = stringResource(R.string.notif_icons_off),
                        summary = stringResource(R.string.notif_icons_off_summary),
                        onClick = {
                            runCatching { context.startActivity(Intent(NOTIFICATION_STATUS_BAR_SETTINGS)) }.onFailure {
                                val msg = HyperGoApp.str(R.string.couldnt_open_this_settings_page)
                                if (uiStyle == UiStyle.MIUIX) showFeedback(msg) else Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    HyperGoDivider()
                }
                HyperGoSliderItem(
                    title = stringResource(R.string.maximum_notification_icons),
                    value = config.notifMaxIcons.toFloat(),
                    valueRange = 1f..10f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_icons),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 0) stringResource(R.string.default_value) else stringResource(R.string.value_count, it.roundToInt()) },
                    onValueChangeFinished = { v -> onUpdate { it.copy(notifMaxIcons = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.notif_two_lines),
                    summary = stringResource(R.string.notif_two_lines_summary),
                    checked = config.notifTwoLines,
                    onCheckedChange = { v -> onUpdate { it.copy(notifTwoLines = v) } }
                )
                if (config.notifTwoLines) {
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
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.adaptive_light_dark_sampling),
                    options = listOf(stringResource(R.string.default_value), stringResource(R.string.force_on), stringResource(R.string.force_off)),
                    selectedIndex = config.regionSamplingMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(regionSamplingMode = idx) } }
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
    var expandOrder by remember { mutableStateOf(false) }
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
                if (config.leftContainerEnabled) {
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
    var targetTab by remember { mutableIntStateOf(0) }

    // Coming from the list of changed settings: show the place where the icon is hidden.
    val highlighted = LocalHighlightedRow.current
    LaunchedEffect(highlighted) {
        val place = ICON_PLACES.indexOfFirst { it == highlighted?.group }
        if (place >= 0) targetTab = place
    }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.ICONS) }
    ) {
        val place = ICON_PLACES[targetTab]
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
                    options = ICON_PLACES.map { stringResource(it) },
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
                    HighlightGroup(place) {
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
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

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
    if (abs(dp) < 0.01f) return stringResource(R.string.value_default_0dp)
    val amount = abs(dp).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (dp > 0f) stringResource(R.string.inward_dp, amount) else stringResource(R.string.outward_dp, amount)
}

@Composable
private fun rowOffsetLabel(dp: Float): String {
    if (abs(dp) < 0.01f) return stringResource(R.string.value_default_0dp)
    val amount = abs(dp).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (dp > 0f) stringResource(R.string.down_dp, amount) else stringResource(R.string.up_dp, amount)
}
