package com.eggfine.hypergo.ui.preview

import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.NetSpeedText
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import kotlin.math.max
import kotlin.math.min

// The network speed.

@Composable
fun TrueNetSpeedStylePreview(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    useLiveTraffic: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val cfg = config ?: StatusBarConfig()
    val style = NetworkSpeedStyle.fromCode(styleCode)
    val liveRates = rememberLiveTrafficRates(useLiveTraffic)

    val upBps = if (useLiveTraffic) liveRates.upBytesPerSec else 16L * 1024L
    val downBps = if (useLiveTraffic) liveRates.downBytesPerSec else 248L * 1024L
    val totalBps = (upBps + downBps).coerceAtLeast(0L)

    if (useLiveTraffic && cfg.netSpeedAutoHide && totalBps < cfg.netSpeedHideThresholdKb.toLong() * 1024L) {
        return
    }

    val speedTf = remember(cfg.fontEnabled, cfg.fontMode, cfg.fontWeightNetSpeed, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = cfg,
            targetWeight = cfg.fontWeightNetSpeed,
            fallbackWeight = 540,
            remoteVer = remoteVer
        )
    }

    val unitStyle = if (config != null) cfg.netSpeedUnitStyle else 0
    val scale = if (config != null) cfg.netSpeedScale.coerceIn(0.7f, 1.4f) else 1.0f
    val swapIcon = cfg.netSpeedSwapIcon

    val (topLine, bottomLine) = remember(style, upBps, downBps, totalBps, unitStyle, swapIcon) {
        when (style) {
            NetworkSpeedStyle.DEFAULT, NetworkSpeedStyle.DUAL_ROW -> {
                val (numStr, unitStr) = NetSpeedText.of(totalBps, unitStyle)
                numStr to unitStr.takeIf { it.isNotEmpty() }
            }
            NetworkSpeedStyle.SINGLE_LINE -> {
                val (numStr, unitStr) = NetSpeedText.of(totalBps, unitStyle)
                (if (unitStr.isEmpty()) numStr else "$numStr$unitStr") to null
            }
            NetworkSpeedStyle.SEPARATED -> {
                NetSpeedText.compact(upBps, unitStyle) to NetSpeedText.compact(downBps, unitStyle)
            }
            NetworkSpeedStyle.ARROW -> {
                formatDirectionalLine(upBps, "↑", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "↓", unitStyle, swapIcon)
            }
            NetworkSpeedStyle.FILLED_TRIANGLE -> {
                formatDirectionalLine(upBps, "▲", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "▼", unitStyle, swapIcon)
            }
            NetworkSpeedStyle.OUTLINE_TRIANGLE -> {
                formatDirectionalLine(upBps, "△", unitStyle, swapIcon) to
                    formatDirectionalLine(downBps, "▽", unitStyle, swapIcon)
            }
        }
    }

    val topPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }
    val botPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }

    val baseTopSp = when (style) {
        NetworkSpeedStyle.SINGLE_LINE -> 11.0f
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 8.8f
    }
    val baseBotSp = when (style) {
        NetworkSpeedStyle.SEPARATED,
        NetworkSpeedStyle.ARROW,
        NetworkSpeedStyle.FILLED_TRIANGLE,
        NetworkSpeedStyle.OUTLINE_TRIANGLE -> 8.2f
        else -> 6.8f
    }

    val (intrinsicW, intrinsicH) = with(density) {
        topPaint.typeface = speedTf
        topPaint.textSize = (baseTopSp * scale).sp.toPx()
        botPaint.typeface = speedTf
        botPaint.textSize = (baseBotSp * scale).sp.toPx()

        val w1 = topPaint.measureText(topLine)
        val w2 = if (bottomLine != null) botPaint.measureText(bottomLine) else 0f
        val maxW = (max(w1, w2) + 2.dp.toPx()).toDp()

        val fm1 = topPaint.fontMetrics
        val h1 = fm1.descent - fm1.ascent
        val totalH = if (bottomLine != null) {
            val fm2 = botPaint.fontMetrics
            val h2 = fm2.descent - fm2.ascent
            ((h1 + h2) * 0.86f + 2.dp.toPx()).toDp()
        } else {
            (h1 + 2.dp.toPx()).toDp()
        }
        maxW.coerceAtLeast(18.dp) to totalH.coerceAtLeast(14.dp)
    }

    Canvas(modifier = modifier.size(width = intrinsicW, height = intrinsicH)) {
        val targetW = with(density) { intrinsicW.toPx() }.coerceAtLeast(1f)
        val targetH = with(density) { intrinsicH.toPx() }.coerceAtLeast(1f)
        val fit = min(size.width / targetW, size.height / targetH)
        val ox = (size.width - targetW * fit) / 2f
        val oy = (size.height - targetH * fit) / 2f

        topPaint.typeface = speedTf
        topPaint.textSize = with(density) { (baseTopSp * scale).sp.toPx() }
        topPaint.color = color.toArgb()

        botPaint.typeface = speedTf
        botPaint.textSize = with(density) { (baseBotSp * scale).sp.toPx() }
        botPaint.color = color.copy(alpha = 0.92f).toArgb()

        drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas
            nc.save()
            nc.translate(ox, oy)
            nc.scale(fit, fit)

            val edge = with(density) { 1.dp.toPx() }
            val (textAlign, anchorX) = when (cfg.netSpeedAlignMode) {
                0 -> AndroidPaint.Align.LEFT to edge
                2 -> AndroidPaint.Align.RIGHT to targetW - edge
                else -> AndroidPaint.Align.CENTER to targetW / 2f
            }
            topPaint.textAlign = textAlign
            botPaint.textAlign = textAlign
            val fm1 = topPaint.fontMetrics
            if (bottomLine == null) {
                val base = (targetH - (fm1.descent - fm1.ascent)) / 2f - fm1.ascent
                nc.drawText(topLine, anchorX, base, topPaint)
            } else {
                val fm2 = botPaint.fontMetrics
                val h1 = fm1.descent - fm1.ascent
                val h2 = fm2.descent - fm2.ascent
                val gap = -min(h1, h2) * 0.14f
                val totalBlockH = h1 + h2 + gap
                val blockTop = (targetH - totalBlockH) / 2f
                val base1 = blockTop - fm1.ascent
                val base2 = blockTop + h1 + gap - fm2.ascent
                nc.drawText(topLine, anchorX, base1, topPaint)
                nc.drawText(bottomLine, anchorX, base2, botPaint)
            }

            nc.restore()
        }
    }
}

private fun formatDirectionalLine(
    bytesPerSec: Long,
    icon: String,
    unitStyle: Int,
    swapIcon: Boolean
): String {
    val v = NetSpeedText.compact(bytesPerSec, unitStyle)
    return if (swapIcon) "$v$icon" else "$icon$v"
}
