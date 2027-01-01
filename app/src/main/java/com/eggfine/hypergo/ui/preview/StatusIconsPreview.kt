package com.eggfine.hypergo.ui.preview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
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

/** The clock and the icons next to it, in a single row. */
@Composable
internal fun StartIcons(config: StatusBarConfig, now: StatusBarNow, color: Color, scale: Float) {
    TrueClockCanvas(
        config = config,
        nowMillis = now.millis,
        color = color,
        scale = scale,
        remoteVer = now.remoteVer
    )
    if (config.showsBatteryDetail(BatteryDetailPlace.AFTER_CLOCK)) TrueBatteryDetailLabel(config, now.battery, color, scale, now.remoteVer)

    val leftSlots = StatusIconRules.leftSlots(config)
    now.icons.filter { it in leftSlots }.forEach { StatusSlot(it, config, now, color, scale) }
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
    }) { measurables, constraints ->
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

        "wifi" -> TrueStatusBarWifiCluster(config = config, color = color, scale = scale)

        "mobile" -> TrueStatusBarMobileCluster(
            config = config,
            color = color,
            scale = scale,
            remoteVer = now.remoteVer,
            allowMobileType = now.allowMobileType
        )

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
        Box(modifier = Modifier.padding(start = padS, end = padE)) {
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
    val density = LocalDensity.current
    val nativeDr = remember(context, slot) { PreviewAssetCache.loadNativeSlotDrawable(context, slot) }
    val sizeDp = with(density) { (14.dp.toPx() * scale).toDp().coerceAtLeast(9.dp) }

    if (nativeDr != null) {
        Canvas(modifier = Modifier.size(sizeDp)) {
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

        Icon(
            imageVector = vec,
            contentDescription = null,
            tint = color.copy(alpha = 0.90f),
            modifier = Modifier.size(sizeDp)
        )
    }
}
