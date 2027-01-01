package com.eggfine.hypergo.ui.screens.statusbar

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.DualRowPreset
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.RuledRow
import com.eggfine.hypergo.ui.designsystem.StatusBarLayoutDirection
import com.eggfine.hypergo.ui.designsystem.rememberHyperGoHaptics
import com.eggfine.hypergo.ui.preview.rememberStatusBarNow
import com.eggfine.hypergo.ui.preview.text
import com.eggfine.hypergo.ui.screens.SmallStatusBar
import kotlin.math.roundToInt

private val RowZone.labelRes: Int
    @StringRes get() = when (this) {
        RowZone.TOP_LEFT -> R.string.zone_top_left
        RowZone.TOP_RIGHT -> R.string.zone_top_right
        RowZone.BOTTOM_LEFT -> R.string.zone_bottom_left
        RowZone.BOTTOM_RIGHT -> R.string.zone_bottom_right
    }

private val DualRowPreset.labelRes: Int
    @StringRes get() = when (this) {
        DualRowPreset.TIME_AND_NOTIFICATIONS -> R.string.dual_row_preset_notifications
        DualRowPreset.DATE_BELOW -> R.string.dual_row_preset_date
        DualRowPreset.SPLIT_ICONS -> R.string.dual_row_preset_icons
    }

@Composable
private fun RowItem.label(layout: DualRowLayout, fused: Set<String>?, currentRatio: Int): String = when (this) {
    RowItem.Clock -> stringResource(R.string.clock)
    RowItem.Notifications -> stringResource(R.string.row_item_notifications)
    RowItem.Battery -> stringResource(if (fused != null) R.string.fused_icon else R.string.battery)
    is RowItem.Text -> {
        val text = remember(layout, id) { layout.text(this).segments.joinToString("") { it.text } }
        rememberRendered(text, rememberNow(LABEL_INTERVAL_MS), currentRatio).trim().let { if (it.length > 14) it.take(13) + "…" else it }
            .ifEmpty { stringResource(R.string.segment_empty) }
    }
    is RowItem.Icon -> stringResource(
        when (slot) {
            "network_speed" -> R.string.network_speed
            "bluetooth" -> R.string.bluetooth
            "wifi" -> R.string.page_wifi
            "mobile" -> R.string.page_mobile_signal
            else -> R.string.row_item_other_icons
        }
    ).let { if (fused != null && slot in fused) stringResource(R.string.row_item_in_fused_icon, it) else it }
}

private const val LABEL_INTERVAL_MS = 3000L

/** Between two items of a zone, where the line for a dragged one fits in. */
private val CHIP_GAP = 6.dp

/** Two rows in the status bar: what they show, where, and their size. */
@Composable
fun DualRowPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val layout = config.shownRowLayout
    var selected by remember { mutableStateOf<RowItem?>(null) }
    fun update(change: (DualRowLayout) -> DualRowLayout) =
        onUpdate { it.copy(dualRowLayoutCode = change(it.dualRowLayout).encode()) }
    val replace = LocalReplaceWithUndo.current
    val fused = if (config.fusedIconEnabled) config.slotsInFusedIcon else null

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.dual_row_status_bar),
                    summary = stringResource(R.string.dual_row_status_bar_summary),
                    checked = config.dualRowEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(dualRowEnabled = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        if (!config.dualRowEnabled) {
            item {
                HyperGoSectionTitle(stringResource(R.string.preview_sample, stringResource(R.string.dual_row_status_bar)))
                HyperGoCard { SmallStatusBar(config.copy(dualRowEnabled = true), Modifier.padding(14.dp).fillMaxWidth().height(64.dp)) }
            }
            return@HyperGoPageList
        }

        item {
            RuledRow(stringResource(R.string.dual_row_content), inset = 28.dp) { HyperGoSectionTitle(stringResource(R.string.dual_row_content)) }
            HyperGoCard {
                ZoneEditor(
                    layout = layout,
                    fused = fused,
                    currentRatio = config.batteryDetailCurrentRatio,
                    onMove = { item, zone, index -> update { it.moved(item, zone, index) } },
                    onSelect = { selected = it }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.dual_row_add_text),
                    summary = stringResource(R.string.dual_row_add_text_summary),
                    onClick = {
                        val id = layout.nextTextId()
                        update { it.withText(id, "{M/d EEE} | size=9.5 weight=500") }
                        selected = RowItem.Text(id)
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.dual_row_presets))
            // The pictures only differ in where things are, so they need the time and the battery once.
            val now = rememberStatusBarNow(config)
            HyperGoCard {
                DualRowPreset.entries.forEachIndexed { index, preset ->
                    if (index > 0) HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(preset.labelRes),
                        trailingText = if (layout == preset.layout) stringResource(R.string.state_on) else null,
                        leading = { SmallStatusBar(remember(config) { config.copy(dualRowLayoutCode = preset.layout.encode()) }, now = now) },
                        onClick = {
                            replace(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(preset.labelRes))) { update { preset.layout } }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.dual_row_size_and_position))
            HyperGoCard {
                PercentSlider(R.string.dual_row_top_size, config.dualRowTopScale) { v -> onUpdate { it.copy(dualRowTopScale = v) } }
                HyperGoDivider()
                PercentSlider(R.string.dual_row_bottom_size, config.dualRowBottomScale) { v -> onUpdate { it.copy(dualRowBottomScale = v) } }
                HyperGoDivider()
                DpSlider(
                    R.string.dual_row_distance, config.dualRowDistanceDp, 12f..28f, StatusBarConfig.DEFAULT_DUAL_ROW_DISTANCE_DP
                ) { v -> onUpdate { it.copy(dualRowDistanceDp = v) } }
                HyperGoDivider()
                DpSlider(R.string.row_vertical_position, config.rowOffsetYDp, -8f..8f, 0f) { v -> onUpdate { it.copy(rowOffsetYDp = v) } }
                HyperGoDivider()
                DpSlider(R.string.dual_row_item_gap, config.dualRowItemGapDp, 0f..12f, 4f) { v -> onUpdate { it.copy(dualRowItemGapDp = v) } }
                HyperGoDivider()
                DpSlider(R.string.dual_row_bottom_inset, config.dualRowBottomInsetDp, 0f..32f, 0f) { v ->
                    onUpdate { it.copy(dualRowBottomInsetDp = v) }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    val item = selected
    val name = item?.label(layout, fused, config.batteryDetailCurrentRatio) ?: ""
    HyperGoBottomSheet(
        show = item != null,
        title = name,
        onDismiss = { selected = null }
    ) {
        var shown by remember { mutableStateOf(item) }
        if (item != null) shown = item
        val shownItem = shown ?: return@HyperGoBottomSheet
        // The sheet would cover the message with the undo button.
        CompositionLocalProvider(LocalReplaceWithUndo provides { message, change -> selected = null; replace(message, change) }) {
            ItemSettings(
                item = shownItem,
                layout = layout,
                config = config,
                onUpdate = onUpdate,
                onMove = { zone -> shown?.let { target -> update { it.moved(target, zone, Int.MAX_VALUE) } } },
                onTextChange = { id, code -> update { it.withText(id, code) } },
                onDelete = { id ->
                    selected = null
                    replace(HyperGoApp.str(R.string.item_removed, name)) { update { it.withoutText(id) } }
                }
            )
        }
    }
}

@Composable
private fun ItemSettings(
    item: RowItem,
    layout: DualRowLayout,
    config: StatusBarConfig,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onMove: (RowZone) -> Unit,
    onTextChange: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(
        Modifier
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
    ) {
        val zones = RowZone.entries.filter { item.fits(it) }
        HyperGoDropdownItem(
            title = stringResource(R.string.dual_row_position),
            options = zones.map { stringResource(it.labelRes) },
            selectedIndex = zones.indexOf(layout.zoneOf(item)).coerceAtLeast(0),
            onSelectedIndexChange = { onMove(zones[it]) }
        )
        when (item) {
            is RowItem.Text -> {
                val code = layout.texts[item.id] ?: return@Column
                HyperGoDivider()
                SegmentTextEditor(code, config.batteryDetailCurrentRatio) { onTextChange(item.id, it) }
                HyperGoDialogButton(
                    text = stringResource(R.string.dual_row_delete_text),
                    onClick = { onDelete(item.id) },
                    isDestructive = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            RowItem.Clock -> {
                val context = LocalContext.current
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.clock_style),
                    summary = stringResource(R.string.clock_style_summary),
                    checked = config.hasClockStyle,
                    onCheckedChange = { isOn -> onUpdate { it.withClockStyle(isOn, DateFormat.is24HourFormat(context)) } }
                )
                HyperGoReveal(config.hasClockStyle) {
                    HyperGoDivider()
                    SegmentTextEditor(config.clockSegments, config.batteryDetailCurrentRatio) { code -> onUpdate { it.copy(clockSegments = code) } }
                }
            }

            else -> Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SmallText(
                    stringResource(
                        when (item) {
                            RowItem.Notifications -> R.string.dual_row_notifications_hint
                            RowItem.Battery -> if (config.isFusedIconHigh) R.string.dual_row_fused_hint else R.string.dual_row_battery_hint
                            else -> R.string.dual_row_item_hint
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun PercentSlider(@StringRes title: Int, value: Float, onChange: (Float) -> Unit) = HyperGoSliderItem(
    title = stringResource(title),
    value = value * 100f,
    valueRange = 60f..120f,
    defaultValue = 100f,
    unitSuffix = "%",
    isInteger = true,
    valueLabel = { "${it.roundToInt()}%" },
    onValueChangeFinished = { onChange(it.roundToInt() / 100f) }
)

@Composable
private fun DpSlider(
    @StringRes title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    onChange: (Float) -> Unit
) = HyperGoSliderItem(
    title = stringResource(title),
    value = value,
    valueRange = range,
    defaultValue = default,
    unitSuffix = "dp",
    step = 0.5f,
    onValueChangeFinished = { onChange((it * 2f).roundToInt() / 2f) }
)

/** The four zones as they are on screen. Items are dragged after a long press, so the page can still scroll. */
@Composable
private fun ZoneEditor(
    layout: DualRowLayout,
    /** Status icons that are part of the fused icon, or `null` without it. */
    fused: Set<String>?,
    /** The setting for the unit of the current. */
    currentRatio: Int,
    onMove: (RowItem, RowZone, Int) -> Unit,
    onSelect: (RowItem) -> Unit
) {
    val haptics = rememberHyperGoHaptics()
    val zones = remember { mutableStateMapOf<RowZone, Rect>() }
    val chips = remember { mutableStateMapOf<RowItem, Rect>() }
    val heights = remember { mutableStateMapOf<RowZone, Int>() }
    /** Where the chips of a zone are, also when there are none. */
    val contents = remember { mutableStateMapOf<RowZone, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var dragged by remember { mutableStateOf<RowItem?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val currentLayout by rememberUpdatedState(layout)
    val currentOnMove by rememberUpdatedState(onMove)

    fun zoneAt(position: Offset): RowZone? = zones.entries.firstOrNull { it.value.contains(position) }?.key

    fun indexAt(zone: RowZone, position: Offset): Int = chipsBefore(currentLayout.items(zone).map { chips[it] }, position)

    val place by remember {
        derivedStateOf { dragged?.let { item -> zoneAt(pointer)?.let { currentLayout.placeOf(item, it, indexAt(it, pointer)) } } }
    }

    @Composable
    fun Zone(zone: RowZone, modifier: Modifier) {
        ZoneBox(
            zone = zone,
            isTarget = place?.zone == zone,
            // Both zones of a row are as tall as the one with more in it
            minHeight = maxOf(heights[zone] ?: 0, heights[zone.opposite] ?: 0),
            onHeight = { heights[zone] = it },
            onPlaced = { contents[zone] = it },
            modifier = modifier.onGloballyPositioned { zones[zone] = it.boundsInRoot() }
        ) {
            for (item in layout.items(zone)) {
                key(item) {
                    ItemChip(
                        text = item.label(layout, fused, currentRatio),
                        modifier = Modifier
                            .onGloballyPositioned { chips[item] = it.boundsInRoot() }
                            .alpha(if (dragged == item) 0.3f else 1f)
                            .pointerInput(item) {
                                // A second finger on another chip does nothing, as there is one place for both.
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        if (dragged != null) return@detectDragGesturesAfterLongPress
                                        dragged = item
                                        pointer = (chips[item]?.topLeft ?: Offset.Zero) + offset
                                        haptics.pickUp()
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        if (dragged != item) return@detectDragGesturesAfterLongPress
                                        val before = place
                                        pointer += amount
                                        if (place != null && place != before) haptics.step()
                                    },
                                    onDragEnd = {
                                        if (dragged != item) return@detectDragGesturesAfterLongPress
                                        zoneAt(pointer)?.let {
                                            currentOnMove(item, it, indexAt(it, pointer))
                                            haptics.done()
                                        }
                                        dragged = null
                                    },
                                    onDragCancel = { if (dragged == item) dragged = null }
                                )
                            }
                            .clickable { onSelect(item) }
                    )
                }
            }
        }
    }

    val accent = LocalHyperGoColors.current.accent
    StatusBarLayoutDirection {
        Box(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { origin = it.positionInRoot() }
                .drawWithContent {
                    drawContent()
                    // Above the chip that is dragged, which may cover that place.
                    val target = place ?: return@drawWithContent
                    val height = dragged?.let { chips[it]?.height } ?: return@drawWithContent
                    val content = contents[target.zone] ?: return@drawWithContent
                    val middle = insertionLine(
                        next = target.next?.let { chips[it] },
                        last = currentLayout.items(target.zone).lastOrNull()?.let { chips[it] },
                        empty = Rect(content.topLeft, Size(content.width, height)),
                        gap = CHIP_GAP.toPx()
                    ) - origin
                    val reach = Offset(0f, height / 2f + 2.dp.toPx())
                    drawLine(accent, middle - reach, middle + reach, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (top in listOf(true, false)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (zone in RowZone.entries.filter { it.isTop == top }.sortedByDescending { it.isLeft }) {
                            Zone(zone, Modifier.weight(1f))
                        }
                    }
                }
                SmallText(stringResource(R.string.dual_row_drag_hint))
            }
            dragged?.let { item ->
                val size = chips[item]?.size
                ItemChip(
                    text = item.label(layout, fused, currentRatio),
                    modifier = Modifier
                        .zIndex(1f)
                        .offset {
                            val position = pointer - origin
                            IntOffset(
                                (position.x - (size?.width ?: 0f) / 2f).roundToInt() - 12.dp.roundToPx(),
                                (position.y - (size?.height ?: 0f) * 1.5f).roundToInt() - 12.dp.roundToPx()
                            )
                        }
                        .graphicsLayer {
                            scaleX = 1.08f
                            scaleY = 1.08f
                        }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZoneBox(
    zone: RowZone,
    isTarget: Boolean,
    minHeight: Int,
    onHeight: (Int) -> Unit,
    onPlaced: (Rect) -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalHyperGoColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(colors.elevatedSurface)
            .border(1.dp, if (isTarget) colors.accent else colors.divider, shape)
            .padding(8.dp)
    ) {
        EditorText(stringResource(zone.labelRes), colors.secondaryText, Modifier.padding(start = 2.dp, bottom = 6.dp))
        Box(
            Modifier
                .heightIn(min = maxOf(48.dp, with(LocalDensity.current) { minHeight.toDp() }))
                .onGloballyPositioned { onPlaced(it.boundsInRoot()) }
        ) {
            FlowRow(
                modifier = Modifier.onSizeChanged { onHeight(it.height) },
                horizontalArrangement = Arrangement.spacedBy(CHIP_GAP),
                verticalArrangement = Arrangement.spacedBy(CHIP_GAP)
            ) { content() }
        }
    }
}

@Composable
private fun ItemChip(text: String, modifier: Modifier = Modifier) {
    val colors = LocalHyperGoColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        EditorText(text, colors.primaryText)
    }
}
