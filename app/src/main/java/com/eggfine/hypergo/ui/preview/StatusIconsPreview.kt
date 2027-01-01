package com.eggfine.hypergo.ui.preview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLines
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemIconExtras
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The icons at both ends of a single row, in their order.

/** Between the parts of a single row, at its start and at its end, which also is between the status icons anywhere. */
internal val START_GAP = 4.dp
internal val END_GAP = 3.5.dp

/**
 * How a part of a [FittingRow] gets its space. Those with a lower [turn] come first, and a part without a share comes third.
 * [shrinks] are those that make do with the space that is left at their turn.
 */
internal enum class RowShare(val turn: Int, val shrinks: Boolean = false) {
    /** Always stays: the clock, the battery and what System UI has room set aside for next to it. */
    KEPT(0),
    KEPT_GROUP(0, shrinks = true),

    /** System UI lets these reach under the camera rather than leave them out. Here they only go after all other icons. */
    SIGNAL(1),
    SHRINKS(2, shrinks = true),

    /** Leaves its space to the others if it has no room. */
    OPTIONAL(2),
    NOTIFICATIONS(3, shrinks = true)
}

/** The parts of a row that always stay, and the others, as they take their space. In the second row, only the place counts. */
internal fun turnsOf(shares: List<RowShare?>, isAtStart: Boolean, isSecondRow: Boolean): Pair<List<Int>, List<Int>> {
    val fromEdge = if (isAtStart) shares.indices.toList() else shares.indices.reversed()
    if (isSecondRow) return emptyList<Int>() to fromEdge.sortedBy { shares[it] == RowShare.NOTIFICATIONS }
    return fromEdge.sortedBy { shares[it]?.turn ?: 2 }.partition { shares[it]?.turn == 0 }
}

/** A row that leaves out what has no room, beginning at the camera, as System UI does. */
@Composable
internal fun FittingRow(
    spacing: Dp,
    isAtStart: Boolean,
    modifier: Modifier = Modifier,
    isSecondRow: Boolean = false,
    content: @Composable () -> Unit
) = Layout(content, modifier) { measurables, constraints ->
    val gap = spacing.roundToPx()
    val parts = arrayOfNulls<Placeable>(measurables.size)
    val shares = measurables.map { it.layoutId as? RowShare }
    val (kept, others) = turnsOf(shares, isAtStart, isSecondRow)
    val shown = partsWithRoom(kept, others, constraints.maxWidth, gap, { !isSecondRow && shares[it] == RowShare.OPTIONAL }) { index, left ->
        val most = if (shares[index]?.shrinks == true) left else Constraints.Infinity
        measurables[index].measure(Constraints(maxWidth = most, maxHeight = constraints.maxHeight)).also { parts[index] = it }.width
    }.sorted().mapNotNull { parts[it] }
    val wanted = shown.sumOf { it.width } + gap * (shown.size - 1).coerceAtLeast(0)
    val width = min(wanted, constraints.maxWidth)
    val height = shown.maxOfOrNull { it.height } ?: 0
    layout(width, height) {
        var x = if (isAtStart) 0 else width - wanted
        for (part in shown) {
            part.place(x, (height - part.height) / 2)
            x += part.width + gap
        }
    }
}

/**
 * All [kept] parts, and those of the [others] that have room next to them in [space], in the order from the edge of the screen
 * to the camera. Behind one without room there is nothing more, unless it [isOptional]. [widthIn] tells how wide one gets with the
 * space that is left at its turn.
 */
internal fun partsWithRoom(
    kept: List<Int>,
    others: List<Int>,
    space: Int,
    gap: Int,
    isOptional: (part: Int) -> Boolean = { false },
    widthIn: (part: Int, left: Int) -> Int
): List<Int> {
    val shown = mutableListOf<Int>()
    var used = 0
    for (part in kept + others) {
        val left = if (space == Constraints.Infinity) space else (space - used).coerceAtLeast(0)
        val width = widthIn(part, left)
        if (width == 0) continue
        if (width > left && part !in kept) if (isOptional(part)) continue else break
        shown += part
        used += width + gap
    }
    return shown
}

/** Status icons are one part of the status bar. If its [share] of the row has no room for all, the first ones are left out. */
@Composable
internal fun IconGroup(scale: Float, share: RowShare?, content: @Composable () -> Unit) =
    FittingRow(END_GAP * scale, isAtStart = false, if (share != null) Modifier.layoutId(share) else Modifier, content = content)

/** The clock and the icons next to it, in a single row. */
@Composable
internal fun StartIcons(config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    Box(Modifier.layoutId(RowShare.KEPT)) {
        TrueClockCanvas(config = config, nowMillis = now.millis, color = color, scale = scale, remoteVer = now.remoteVer)
    }
    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_CLOCK)) TrueBatteryDetailLabel(config, now.battery, color, scale, now.remoteVer, Modifier.layoutId(RowShare.OPTIONAL))

    val leftSlots = StatusIconRules.leftSlots(config)
    IconGroup(scale, RowShare.SHRINKS) { now.icons.filter { it in leftSlots }.forEach { StatusSlot(it, config, now, color, scale) } }
    if (now.notifications != null) NotificationIcons(config, now.notifications, color, scale)
}

/** What the sample notifications look like in one colour, and on which ground if they keep their own. */
private val SAMPLE_NOTIFICATIONS = listOf(
    Icons.AutoMirrored.Rounded.Chat to Color(0xFF34C759),
    Icons.Rounded.Email to Color(0xFF3482FF),
    Icons.Rounded.MusicNote to Color(0xFFFF9500),
    Icons.Rounded.ShoppingCart to Color(0xFFFF3B30),
    Icons.Rounded.Event to Color(0xFF8E5CF7)
)

/** As many as the largest number on the page. */
private const val SAMPLE_NOTIFICATION_COUNT = 10

/**
 * Notification icons after the clock, as many as [most] and the space allow. [secondLineFrom] tells where the second
 * line starts, from the start of the first one and with the space the icons have.
 */
@Composable
internal fun NotificationIcons(config: StatusBarConfig, most: Int, color: Color, scale: Float, secondLineFrom: (Int) -> Int = { 0 }) {
    val inTwoLines = config.notifTwoLines
    val cell = (16f * scale * if (inTwoLines) config.notifIconScale else 1f).dp
    Layout(content = {
        repeat(min(most, SAMPLE_NOTIFICATION_COUNT)) { index ->
            val (icon, ground) = SAMPLE_NOTIFICATIONS[index % SAMPLE_NOTIFICATIONS.size]
            val isPlain = config.notifPlainIcons || config.notifGlyphs
            Box(Modifier.size(cell).padding(cell * 0.08f), contentAlignment = Alignment.Center) {
                if (!isPlain) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(30)).background(ground))
                Icon(icon, null, Modifier.fillMaxSize(if (isPlain) 0.9f else 0.66f), if (isPlain) color else Color.White)
            }
        }
    }, modifier = Modifier.layoutId(RowShare.NOTIFICATIONS)) { measurables, constraints ->
        val icons = measurables.map { it.measure(Constraints()) }
        val step = icons.firstOrNull()?.width ?: return@Layout layout(0, 0) {}
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else step * icons.size
        val indent = if (inTwoLines && constraints.hasBoundedWidth) secondLineFrom(width) else 0
        val (first, second) = NotificationLines.split(icons.size, width.toFloat(), if (inTwoLines) (width - indent).toFloat() else 0f, step.toFloat())
        val rowScale = config.rowScale.coerceIn(0.6f, 1.4f) * if (config.dualRowEnabled) config.dualRowTopScale else 1f
        val distance = if (inTwoLines) (config.dualRowDistanceDp.dp.toPx() * scale / rowScale).roundToInt() else 0
        // With two rows, the first line stays level with the clock and the second one reaches out. Otherwise the clock is between both.
        val height = if (config.dualRowEnabled) step else step + distance
        layout(max(first * step, if (second > 0) indent + second * step else 0), height) {
            for (i in 0 until first + second) {
                if (i < first) icons[i].place(i * step, 0) else icons[i].place(indent + (i - first) * step, distance)
            }
        }
    }
}

@Composable
internal fun StatusSlot(slot: String, config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    when (slot) {
        "network_speed" -> ScaledSlotBox(scale = scale) {
            TrueNetSpeedStylePreview(
                styleCode = config.netSpeedStyle,
                color = color,
                config = config,
                useLiveTraffic = true
            )
        }

        "wifi" -> Box(Modifier.layoutId(RowShare.SIGNAL)) { TrueStatusBarWifiCluster(config = config, color = color, scale = scale) }

        "mobile" -> Box(Modifier.layoutId(RowShare.SIGNAL)) {
            TrueStatusBarMobileCluster(
                config = config,
                color = color,
                scale = scale,
                remoteVer = now.remoteVer,
                allowMobileType = now.allowMobileType
            )
        }

        else -> TrueSystemStatusSlotIcon(slot = slot, color = color, scale = scale)
    }
}

/** Status icons and battery at the other end of a single row. */
@Composable
internal fun EndIcons(config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    val density = LocalDensity.current
    val leftSlots = StatusIconRules.leftSlots(config)
    val shownIcons = now.icons.filter { it !in leftSlots }
    val detailAt = SystemIconExtras.placeAmong(shownIcons, config.slotsAfterBatteryDetail)
    val detail: @Composable () -> Unit = {
        if (config.showsBatteryDetail(BatteryDetailPlace.BEFORE_BATTERY)) {
            TrueBatteryDetailLabel(config = config, snapshot = now.battery, color = color, scale = scale, remoteVer = now.remoteVer)
        }
    }

    shownIcons.forEachIndexed { index, slot ->
        if (index == detailAt) detail()
        StatusSlot(slot, config, now, color, scale)
    }

    if (detailAt == shownIcons.size) detail()

    val batStyle = if (config.fusedIconEnabled) BatteryVisualStyle.DEFAULT else BatteryVisualStyle.fromCode(config.batteryStyleStatusBar)
    if (batStyle != BatteryVisualStyle.HIDDEN && batStyle != BatteryVisualStyle.TOP_LINE) {
        val padS = if (config.batteryPaddingStartDp >= 0) {
            with(density) { (config.batteryPaddingStartDp.dp.toPx() * scale).toDp() }
        } else {
            0.dp
        }
        val padE = if (config.batteryPaddingEndDp >= 0) {
            with(density) { (config.batteryPaddingEndDp.dp.toPx() * scale).toDp() }
        } else {
            0.dp
        }
        Box(modifier = Modifier.layoutId(RowShare.KEPT).padding(start = padS, end = padE)) {
            ScaledSlotBox(scale = scale) {
                if (config.fusedIconEnabled) {
                    FusedIconPreview(config.fusedIconStyle, fusedStateOf(now, config), color, (FusedIconStyle.HEIGHT_DP * config.fusedIconStyle.size / 100f).dp)
                } else {
                    TrueBatteryStyleIcon(
                        styleCode = config.batteryStyleStatusBar,
                        color = color,
                        config = config,
                        isCharging = now.battery.isCharging
                    )
                }
            }
        }
    }

    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_BATTERY)) {
        TrueBatteryDetailLabel(
            config = config,
            snapshot = now.battery,
            color = color,
            scale = scale,
            remoteVer = now.remoteVer
        )
    }
}

@Composable
internal fun ScaledSlotBox(
    scale: Float,
    content: @Composable () -> Unit
) {
    Layout(content = content) { measurables, constraints ->
        // The content may emit nothing, e.g. network speed hidden by "hide when slow": take no space.
        val measurable = measurables.firstOrNull() ?: return@Layout layout(0, 0) {}
        val placeable = measurable.measure(
            Constraints(
                minWidth = 0,
                maxWidth = Constraints.Infinity,
                minHeight = 0,
                maxHeight = Constraints.Infinity
            )
        )
        val w = (placeable.width * scale).roundToInt().coerceAtLeast(1).coerceAtMost(constraints.maxWidth)
        val h = (placeable.height * scale).roundToInt().coerceAtLeast(1).coerceAtMost(constraints.maxHeight)
        layout(w, h) {
            placeable.placeWithLayer(
                x = ((w - placeable.width) / 2f).roundToInt(),
                y = ((h - placeable.height) / 2f).roundToInt()
            ) {
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

@Composable
private fun TrueSystemStatusSlotIcon(
    slot: String,
    color: Color,
    scale: Float
) {
    val context = LocalContext.current
    val nativeDr = remember(context, slot) { PreviewAssetCache.loadNativeSlotDrawable(context, slot) }
    val height = STATUS_ICON_HEIGHT * scale
    // System UI puts these side by side, so they make up for the gap of the preview.
    val place = Modifier.size(width = height - END_GAP * scale, height = height)

    if (nativeDr != null) {
        Canvas(modifier = place.requiredSize(height)) {
            val iw = nativeDr.intrinsicWidth.takeIf { it > 0 }?.toFloat() ?: size.width
            val ih = nativeDr.intrinsicHeight.takeIf { it > 0 }?.toFloat() ?: size.height
            val fit = min(size.width / iw, size.height / ih)
            val dw = (iw * fit).roundToInt().coerceAtLeast(1)
            val dh = (ih * fit).roundToInt().coerceAtLeast(1)
            val l = ((size.width - dw) / 2f).roundToInt()
            val t = ((size.height - dh) / 2f).roundToInt()
            nativeDr.setTint(color.toArgb())
            nativeDr.setBounds(l, t, l + dw, t + dh)
            drawIntoCanvas { c -> nativeDr.draw(c.nativeCanvas) }
        }
    } else {
        val vec = when (slot) {
            "alarm_clock" -> Icons.Rounded.Alarm
            "zen" -> Icons.Rounded.NotificationsOff
            "volume" -> Icons.AutoMirrored.Rounded.VolumeOff
            "location" -> Icons.Rounded.LocationOn
            "bluetooth", "bluetooth_handsfree_battery" -> Icons.Rounded.Bluetooth
            "headset", "wireless_headset" -> Icons.Rounded.Headset
            "nfc" -> Icons.Rounded.Nfc
            "vpn" -> Icons.Rounded.VpnKey
            "hotspot" -> Icons.Rounded.WifiTethering
            "airplane" -> Icons.Rounded.AirplanemodeActive
            else -> null
        } ?: return

        // These fill more of their square than those of the system.
        Icon(
            imageVector = vec,
            contentDescription = null,
            tint = color.copy(alpha = 0.90f),
            modifier = place.requiredSize(height * 0.8f)
        )
    }
}
