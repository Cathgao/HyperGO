package com.eggfine.hypergo.ui.preview

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.FusedIconState
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.clockText
import com.eggfine.hypergo.hook.core.plainClockText
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemIconExtras

// The zones of the two-row status bar.

/** One zone of the two-row layout, in the order of its items. */
@Composable
internal fun DualRowZone(
    config: StatusBarConfig,
    zone: RowZone,
    now: StatusBarNow,
    color: Color,
    scale: Float,
    modifier: Modifier,
    secondLineFrom: (Int) -> Int = { 0 }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val nowMillis = now.millis
    val remoteVer = now.remoteVer
    val snapshot = now.battery
    val layout = config.shownRowLayout
    val typeface = remember(config.fontEnabled, config.fontMode, config.fontWeightClock, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(config, config.fontWeightClock, 560, remoteVer)
    }
    // Otherwise one icon stands for all that are not placed on their own.
    val others = if (now.scene.isAboutIcons) now.icons - RowItem.ICON_SLOTS.toSet() else listOf("alarm_clock")
    FittingRow(config.dualRowItemGapDp.dp * scale, isAtStart = zone.isLeft, modifier, isSecondRow = !zone.isTop) {
        val items = layout.items(zone).flatMap { item ->
            when {
                item !is RowItem.Icon -> listOf(item)
                item.slot == RowItem.Icon.OTHERS -> others.map { RowItem.Icon(it) }
                else -> listOf(item).filter { it.slot in now.icons }
            }
        }
        // The text goes with the battery, and in its zone it can stand before some of the icons.
        val shownIcons = items.filterIsInstance<RowItem.Icon>()
        val showDetail = config.showsBatteryDetail(BatteryDetailPlace.BEFORE_BATTERY) && zone.isTop && !config.isFusedIconHigh &&
            RowItem.Battery in items
        val detailBefore = shownIcons.getOrNull(SystemIconExtras.placeAmong(shownIcons.map { it.slot }, config.slotsAfterBatteryDetail))
            ?: RowItem.Battery
        // As the hook does, which sets room aside for the texts at the battery, but not for those before the icons.
        val lastIcon = items.indexOfLast { it is RowItem.Icon }
        val batteryAt = items.indexOf(RowItem.Battery)
        fun RowItem.isAtBattery() = zone == RowZone.TOP_RIGHT && items.indexOf(this).let { (batteryAt >= 0 && it > batteryAt) || (lastIcon >= 0 && it > lastIcon) }

        @Composable
        fun Part(item: RowItem) {
            val place = when {
                item.isAtBattery() -> Modifier.layoutId(RowShare.KEPT)
                // Here a text is cut off where the space ends.
                zone == RowZone.TOP_LEFT -> Modifier.layoutId(RowShare.SHRINKS).clipAtSides()
                else -> Modifier
            }
            if (showDetail && item == detailBefore) TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer)
            when (item) {
                RowItem.Clock -> {
                    if (zone == RowZone.TOP_LEFT) {
                        Box(Modifier.layoutId(RowShare.KEPT)) { TrueClockCanvas(config, nowMillis, color, scale, remoteVer) }
                    } else {
                        val text = remember(config) { clockText(config, DateFormat.is24HourFormat(context)) }
                        val plain = remember(config) { plainClockText(config, DateFormat.is24HourFormat(context)) }
                        val shown = if (hasSomethingToShow(text, nowMillis, config.batteryDetailCurrentRatio)) text else plain
                        SegmentTextPreview(shown, nowMillis, color, scale, typeface, config.batteryDetailCurrentRatio, modifier = place)
                    }
                    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_CLOCK)) {
                        TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer, if (zone == RowZone.TOP_LEFT) Modifier.layoutId(RowShare.OPTIONAL) else place)
                    }
                }

                is RowItem.Text -> SegmentTextPreview(
                    remember(layout, item) { layout.text(item) }, nowMillis, color, scale, typeface, config.batteryDetailCurrentRatio, modifier = place
                )

                RowItem.Notifications -> if (now.notifications != null) {
                    NotificationIcons(config, now.notifications, color, scale, secondLineFrom)
                } else repeat(3) { index ->
                    Box(
                        Modifier
                            .size(with(density) { (15.dp.toPx() * scale).toDp() })
                            .clip(RoundedCornerShape(30))
                            .background(SAMPLE_NOTIFICATION_COLORS[index])
                    )
                }

                RowItem.Battery -> if (!config.isFusedIconHigh) {
                    val style = BatteryVisualStyle.fromCode(config.batteryStyleStatusBar)
                    if (config.fusedIconEnabled) {
                        val state = FusedIconState(
                            level = snapshot.level, isCharging = snapshot.isCharging,
                            wifi = if (now.showWifi) 4 else null, fiveGa = config.fiveGa
                        ).withSims(config)
                        Box(Modifier.layoutId(RowShare.KEPT)) {
                            FusedIconPreview(config.fusedIconStyle, state, color, (FusedIconStyle.HEIGHT_DP * config.fusedIconStyle.size / 100f * scale).dp)
                        }
                    } else if (style != BatteryVisualStyle.HIDDEN && style != BatteryVisualStyle.TOP_LINE) {
                        Box(Modifier.layoutId(RowShare.KEPT)) {
                            ScaledSlotBox(scale = scale) {
                                TrueBatteryStyleIcon(styleCode = config.batteryStyleStatusBar, color = color, config = config, isCharging = snapshot.isCharging)
                            }
                        }
                    }
                    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_BATTERY) && zone.isTop) {
                        TrueBatteryDetailLabel(config, snapshot, color, scale, remoteVer)
                    }
                }

                is RowItem.Icon -> StatusSlot(item.slot, config, now, color, scale)
            }
        }

        // The gap is not for the icons among each other, nor for the battery next to them in its usual place.
        fun RowItem.isInGroup() = this is RowItem.Icon || (this == RowItem.Battery && zone == RowZone.TOP_RIGHT)
        var next = 0
        while (next < items.size) {
            val group = items.drop(next).takeWhile { it.isInGroup() }
            val share = when {
                RowItem.Battery in group -> RowShare.KEPT_GROUP
                zone.isTop -> RowShare.SHRINKS
                else -> null
            }
            if (group.isEmpty()) Part(items[next]) else IconGroup(scale, share) { for (item in group) Part(item) }
            next += group.size.coerceAtLeast(1)
        }
    }
}

private val SAMPLE_NOTIFICATION_COLORS = listOf(Color(0xFF34C759), Color(0xFF3482FF), Color(0xFFFF9500))
