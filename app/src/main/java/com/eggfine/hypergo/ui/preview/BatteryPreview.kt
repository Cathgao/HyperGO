package com.eggfine.hypergo.ui.preview

import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF as AndroidRectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// The battery icon and the text with temperature, current and power.

@Composable
fun TrueBatteryStyleIcon(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val cfg = config ?: StatusBarConfig()
    val style = BatteryVisualStyle.fromCode(styleCode)
    val bat = rememberCharge().let { if (isCharging) it.copy(isCharging = true) else it }

    val batteryTf = remember(cfg.fontEnabled, cfg.fontMode, cfg.fontWeightBattery, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = cfg,
            targetWeight = cfg.fontWeightBattery,
            fallbackWeight = 620,
            remoteVer = remoteVer
        )
    }

    val clearPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            fontFeatureSettings = "tnum"
        }
    }
    val fgTextPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }
    }
    val fillPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val strokePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            this.style = AndroidPaint.Style.STROKE
        }
    }
    val boltPath = remember { AndroidPath() }
    val tmpRect = remember { AndroidRectF() }

    // Pre-calculate intrinsic dimensions so both selector cards and 1:1 status bar size accurately
    val iconScale = if (config != null) cfg.batteryIconScale.coerceIn(0.6f, 1.6f) else 1.0f
    val scaleInsideText = if (config != null) cfg.batteryIconScaleWithInsideText else true
    val levelStr = bat.level.toString()
    val showChargingBolt = bat.isCharging && !cfg.batteryHideChargingIcon
    val pctSp = if (cfg.batteryPercentSizeSp >= 1f) cfg.batteryPercentSizeSp else 11.2f
    val baseInsideSp = if (cfg.batteryInsideSizeSp >= 1f) cfg.batteryInsideSizeSp else 8.2f
    val insideSp = if (scaleInsideText) baseInsideSp * iconScale else baseInsideSp
    val markMode = cfg.batteryMarkMode // 0=default small, 1=match digit, 2=hide

    val (intrinsicWidthDp, intrinsicHeightDp) = with(density) {
        val hollowPillW = (22.8f * iconScale).dp.toPx()
        val iconCapsuleW = (23.7f * iconScale).dp.toPx()
        val capsuleH = (11.8f * iconScale).dp.toPx()
        fgTextPaint.typeface = batteryTf
        fgTextPaint.textSize = pctSp.sp.toPx()
        val numW = fgTextPaint.measureText(levelStr)
        val markW = when (markMode) {
            2 -> 0f
            1 -> fgTextPaint.measureText("%")
            else -> {
                fgTextPaint.textSize = (pctSp * 0.74f).sp.toPx()
                fgTextPaint.measureText("%")
            }
        }
        val hollowExtBoltW = if (showChargingBolt) (6.5f * iconScale).dp.toPx() else 0f
        val outsideBoltScale = if (style == BatteryVisualStyle.TEXT_ONLY) 1.0f else iconScale
        val outsideBoltW = if (showChargingBolt && (style == BatteryVisualStyle.PERCENT_OUTSIDE || style == BatteryVisualStyle.TEXT_ONLY)) {
            (6f * outsideBoltScale).dp.toPx()
        } else {
            0f
        }
        val insideTextW = if (style == BatteryVisualStyle.DEFAULT || style == BatteryVisualStyle.PERCENT_INSIDE) {
            fgTextPaint.textSize = insideSp.sp.toPx()
            fgTextPaint.measureText(levelStr)
        } else {
            0f
        }
        val totalPxW = when (style) {
            BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE ->
                max(hollowPillW, insideTextW) + hollowExtBoltW + 2.dp.toPx()
            BatteryVisualStyle.ICON_ONLY ->
                iconCapsuleW + 2.dp.toPx()
            BatteryVisualStyle.PERCENT_OUTSIDE ->
                iconCapsuleW + 3.5.dp.toPx() + numW + markW + outsideBoltW
            BatteryVisualStyle.TEXT_ONLY ->
                numW + markW + outsideBoltW + 2.dp.toPx()
            BatteryVisualStyle.TOP_LINE -> 28.dp.toPx()
            BatteryVisualStyle.HIDDEN -> 24.dp.toPx()
        }
        val textMinH = when (style) {
            BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE -> insideSp.sp.toPx() + 2.dp.toPx()
            BatteryVisualStyle.PERCENT_OUTSIDE, BatteryVisualStyle.TEXT_ONLY ->
                pctSp.sp.toPx() + 2.dp.toPx() + if (markMode == 2) 0f else 2f * abs(cfg.batteryMarkOffsetYDp).dp.toPx()
            else -> 0f
        }
        val minBaseH = if (style == BatteryVisualStyle.TOP_LINE || style == BatteryVisualStyle.HIDDEN) {
            15.dp.toPx()
        } else {
            (15.dp.toPx() * min(iconScale, 1.0f)).coerceAtLeast(11.dp.toPx())
        }
        val totalPxH = max(max(capsuleH + 2.dp.toPx(), textMinH), minBaseH)
        totalPxW.toDp() to totalPxH.toDp()
    }

    Canvas(
        modifier = modifier.size(
            width = intrinsicWidthDp,
            height = intrinsicHeightDp
        )
    ) {
        val targetW = with(density) { intrinsicWidthDp.toPx() }.coerceAtLeast(1f)
        val targetH = with(density) { intrinsicHeightDp.toPx() }.coerceAtLeast(1f)
        val fit = min(size.width / targetW, size.height / targetH)
        val ox = (size.width - targetW * fit) / 2f
        val oy = (size.height - targetH * fit) / 2f

        drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas
            nc.save()
            nc.translate(ox, oy)
            nc.scale(fit, fit)

            val cy = targetH / 2f
            val baseBodyH = with(density) { 11.6.dp.toPx() }
            val baseBodyW = with(density) { 21.4.dp.toPx() }
            val bodyH = with(density) { (11.6f * iconScale).dp.toPx() }
            val hollowBodyW = with(density) { (22.8f * iconScale).dp.toPx() }
            val bodyW = with(density) { (21.4f * iconScale).dp.toPx() }
            val nubW = with(density) { (1.45f * iconScale).dp.toPx() }
            val nubH = with(density) { (4.2f * iconScale).dp.toPx() }
            val nubGap = with(density) { (0.85f * iconScale).dp.toPx() }
            val hollowRadius = bodyH * 0.46f
            val bodyRadius = bodyH * 0.34f
            val baseBodyRadius = baseBodyH * 0.34f
            val fgArgb = color.toArgb()
            val chargeGreen = 0xFF2EE05B.toInt()
            val lowRed = 0xFFFF3B30.toInt()

            fun drawHollowOrIconCapsule(startX: Float, hollowDigits: Boolean) {
                val top = cy - bodyH / 2f
                val bottom = cy + bodyH / 2f

                if (hollowDigits) {
                    val pillRight = startX + hollowBodyW
                    val extBoltSpan = if (showChargingBolt) with(density) { (6.5f * iconScale).dp.toPx() } else 0f
                    val layerSave = nc.saveLayer(
                        min(startX, 0f) - 2f,
                        min(top, 0f) - 2f,
                        max(pillRight + extBoltSpan, targetW) + 2f,
                        max(bottom, targetH) + 2f,
                        null
                    )

                    // HyperOS 4 pure rounded capsule (no protruding right anode nub; bodyRadius = bodyH * 0.46f)
                    fillPaint.color = color.copy(alpha = 0.28f).toArgb()
                    tmpRect.set(startX, top, pillRight, bottom)
                    nc.drawRoundRect(tmpRect, hollowRadius, hollowRadius, fillPaint)

                    val fillFrac = (bat.level / 100f).coerceIn(0.06f, 1f)
                    val fillRight = startX + hollowBodyW * fillFrac
                    nc.save()
                    tmpRect.set(startX, top, pillRight, bottom)
                    val clipPath = AndroidPath().apply {
                        addRoundRect(tmpRect, hollowRadius, hollowRadius, AndroidPath.Direction.CW)
                    }
                    nc.clipPath(clipPath)
                    nc.clipRect(startX, top, fillRight, bottom)
                    fillPaint.color = when {
                        bat.isCharging -> chargeGreen
                        bat.level <= 20 -> lowRed
                        else -> fgArgb
                    }
                    nc.drawRect(startX, top, fillRight, bottom, fillPaint)
                    nc.restore()

                    // Digits strictly centered horizontally inside capsule
                    val inTextPx = with(density) { insideSp.sp.toPx() }
                    clearPaint.typeface = batteryTf
                    clearPaint.textSize = inTextPx
                    fgTextPaint.typeface = batteryTf
                    fgTextPaint.textSize = inTextPx

                    val digitsW = fgTextPaint.measureText(levelStr)
                    val textX = startX + (hollowBodyW - digitsW) / 2f
                    val fm = fgTextPaint.fontMetrics
                    val baseline = cy - (fm.descent + fm.ascent) / 2f

                    if (bat.isCharging || bat.level <= 20) {
                        fgTextPaint.color = android.graphics.Color.WHITE
                        nc.drawText(levelStr, textX, baseline, fgTextPaint)
                    } else {
                        nc.save()
                        nc.clipRect(startX, top, fillRight, bottom)
                        nc.drawText(levelStr, textX, baseline, clearPaint)
                        nc.restore()

                        nc.save()
                        nc.clipRect(fillRight, min(top, 0f), max(pillRight, targetW), max(bottom, targetH))
                        fgTextPaint.color = color.copy(alpha = 0.90f).toArgb()
                        nc.drawText(levelStr, textX, baseline, fgTextPaint)
                        nc.restore()
                    }

                    // External standalone lightning bolt to the right of the capsule: [96] ⚡
                    if (showChargingBolt) {
                        drawLightningBolt(
                            nc,
                            cx = pillRight + extBoltSpan * 0.54f,
                            cy = cy,
                            h = bodyH * 0.80f,
                            argb = fgArgb,
                            path = boltPath,
                            paint = fillPaint
                        )
                    }

                    nc.restoreToCount(layerSave)
                } else {
                    val right = startX + bodyW
                    val layerSave = nc.saveLayer(
                        startX - 2f,
                        top - 2f,
                        right + nubGap + nubW + 2f,
                        bottom + 2f,
                        null
                    )

                    // ICON_ONLY / PERCENT_OUTSIDE capsule: crisp outline + inset fill
                    val sw = with(density) { (1.1f * iconScale).dp.toPx() }
                    strokePaint.strokeWidth = sw
                    strokePaint.color = color.copy(alpha = 0.85f).toArgb()
                    tmpRect.set(startX + sw / 2f, top + sw / 2f, right - sw / 2f, bottom - sw / 2f)
                    nc.drawRoundRect(tmpRect, bodyRadius, bodyRadius, strokePaint)

                    fillPaint.color = color.copy(alpha = 0.55f).toArgb()
                    tmpRect.set(right + nubGap, cy - nubH / 2f, right + nubGap + nubW, cy + nubH / 2f)
                    nc.drawRoundRect(tmpRect, nubW * 0.6f, nubW * 0.6f, fillPaint)

                    val inset = sw * 1.65f
                    val innerMaxW = (bodyW - inset * 2f).coerceAtLeast(1f)
                    val innerW = innerMaxW * (bat.level / 100f).coerceIn(0.08f, 1f)
                    fillPaint.color = when {
                        bat.isCharging -> chargeGreen
                        bat.level <= 20 -> lowRed
                        else -> fgArgb
                    }
                    tmpRect.set(startX + inset, top + inset, startX + inset + innerW, bottom - inset)
                    val ir = (bodyRadius - inset * 0.7f).coerceAtLeast(1f)
                    nc.drawRoundRect(tmpRect, ir, ir, fillPaint)

                    if (showChargingBolt && style == BatteryVisualStyle.ICON_ONLY) {
                        drawLightningBolt(
                            nc,
                            cx = startX + bodyW / 2f,
                            cy = cy,
                            h = bodyH * 0.64f,
                            argb = android.graphics.Color.WHITE,
                            path = boltPath,
                            paint = fillPaint
                        )
                    }
                    nc.restoreToCount(layerSave)
                }
            }

            fun drawOutsidePercentBlock(startX: Float): Float {
                fgTextPaint.typeface = batteryTf
                fgTextPaint.color = fgArgb
                val mainPx = with(density) { pctSp.sp.toPx() }
                fgTextPaint.textSize = mainPx
                val fm = fgTextPaint.fontMetrics
                val base = cy - (fm.descent + fm.ascent) / 2f
                nc.drawText(levelStr, startX, base, fgTextPaint)
                var curX = startX + fgTextPaint.measureText(levelStr)

                if (markMode != 2) {
                    val markPx = if (markMode == 1) mainPx else mainPx * 0.74f
                    fgTextPaint.textSize = markPx
                    val offY = with(density) { cfg.batteryMarkOffsetYDp.dp.toPx() }
                    nc.drawText("%", curX + with(density) { 0.5.dp.toPx() }, base + offY, fgTextPaint)
                    curX += fgTextPaint.measureText("%") + with(density) { 0.5.dp.toPx() }
                }
                if (showChargingBolt) {
                    val outsideBoltScale = if (style == BatteryVisualStyle.TEXT_ONLY) 1.0f else iconScale
                    val bw = with(density) { (5.2f * outsideBoltScale).dp.toPx() }
                    val boltH = with(density) { (11.6f * outsideBoltScale).dp.toPx() } * 0.66f
                    drawLightningBolt(
                        nc,
                        cx = curX + bw * 0.55f,
                        cy = cy,
                        h = boltH,
                        argb = fgArgb,
                        path = boltPath,
                        paint = fillPaint
                    )
                    curX += bw
                }
                return curX - startX
            }

            when (style) {
                BatteryVisualStyle.DEFAULT, BatteryVisualStyle.PERCENT_INSIDE -> {
                    val extBoltW = if (showChargingBolt) with(density) { (6.5f * iconScale).dp.toPx() } else 0f
                    val totalHollowW = hollowBodyW + extBoltW
                    drawHollowOrIconCapsule(startX = (targetW - totalHollowW) / 2f, hollowDigits = true)
                }

                BatteryVisualStyle.ICON_ONLY -> {
                    drawHollowOrIconCapsule(startX = (targetW - (bodyW + nubGap + nubW)) / 2f, hollowDigits = false)
                }

                BatteryVisualStyle.PERCENT_OUTSIDE -> {
                    val gap = with(density) { 2.8.dp.toPx() }
                    val capTotalW = bodyW + nubGap + nubW
                    if (cfg.batterySwapIconPercent) {
                        val usedTextW = drawOutsidePercentBlock(startX = 0f)
                        drawHollowOrIconCapsule(startX = usedTextW + gap, hollowDigits = false)
                    } else {
                        drawHollowOrIconCapsule(startX = 0f, hollowDigits = false)
                        drawOutsidePercentBlock(startX = capTotalW + gap)
                    }
                }

                BatteryVisualStyle.TEXT_ONLY -> {
                    drawOutsidePercentBlock(startX = with(density) { 1.dp.toPx() })
                }

                BatteryVisualStyle.TOP_LINE -> {
                    val lineH = with(density) { 2.2.dp.toPx() }
                    val boxTop = cy - baseBodyH * 0.45f
                    val boxBot = cy + baseBodyH * 0.45f
                    strokePaint.strokeWidth = with(density) { 0.8.dp.toPx() }
                    strokePaint.color = color.copy(alpha = 0.25f).toArgb()
                    tmpRect.set(1f, boxTop, targetW - 1f, boxBot)
                    nc.drawRoundRect(tmpRect, baseBodyRadius * 0.8f, baseBodyRadius * 0.8f, strokePaint)

                    fillPaint.color = if (bat.isCharging) chargeGreen else 0xFF2468F2.toInt()
                    val progW = (targetW - 4f) * (bat.level / 100f).coerceIn(0.12f, 1f)
                    tmpRect.set(2f, boxTop, 2f + progW, boxTop + lineH)
                    nc.drawRoundRect(tmpRect, lineH / 2f, lineH / 2f, fillPaint)
                }

                BatteryVisualStyle.HIDDEN -> {
                    val sw = with(density) { 1.dp.toPx() }
                    val sx = (targetW - baseBodyW) / 2f
                    strokePaint.strokeWidth = sw
                    strokePaint.color = color.copy(alpha = 0.35f).toArgb()
                    tmpRect.set(sx, cy - baseBodyH * 0.42f, sx + baseBodyW, cy + baseBodyH * 0.42f)
                    nc.drawRoundRect(tmpRect, baseBodyRadius * 0.8f, baseBodyRadius * 0.8f, strokePaint)
                    nc.drawLine(
                        sx + 2f,
                        cy + baseBodyH * 0.48f,
                        sx + baseBodyW - 2f,
                        cy - baseBodyH * 0.48f,
                        strokePaint
                    )
                }
            }

            nc.restore()
        }
    }
}

private fun drawLightningBolt(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    h: Float,
    argb: Int,
    path: AndroidPath,
    paint: AndroidPaint
) {
    val halfH = h / 2f
    val w = h * 0.56f
    path.reset()
    path.moveTo(cx + w * 0.14f, cy - halfH)
    path.lineTo(cx - w * 0.48f, cy + halfH * 0.08f)
    path.lineTo(cx - w * 0.04f, cy + halfH * 0.08f)
    path.lineTo(cx - w * 0.18f, cy + halfH)
    path.lineTo(cx + w * 0.48f, cy - halfH * 0.08f)
    path.lineTo(cx + w * 0.04f, cy - halfH * 0.08f)
    path.close()
    paint.style = AndroidPaint.Style.FILL
    paint.color = argb
    canvas.drawPath(path, paint)
}

internal fun StatusBarConfig.showsBatteryDetail(place: BatteryDetailPlace) = batteryDetailEnabled && batteryDetailPlace == place

@Composable
internal fun TrueBatteryDetailLabel(
    config: StatusBarConfig,
    snapshot: RealBatterySnapshot,
    color: Color,
    scale: Float,
    remoteVer: Int
) {
    if (config.batteryDetailChargingOnly && !snapshot.isCharging) return

    val currentMa = when (config.batteryDetailCurrentRatio) {
        1 -> snapshot.rawCurrentNow.toFloat()
        2 -> snapshot.rawCurrentNow / 1000f
        else -> if (abs(snapshot.rawCurrentNow) > 20_000) snapshot.rawCurrentNow / 1000f else snapshot.rawCurrentNow.toFloat()
    }
    val displayMa = if (config.batteryDetailPositiveCurrent) abs(currentMa) else currentMa
    val watts = abs(currentMa) * snapshot.voltageV / 1000f

    val parts = buildList {
        if (config.batteryDetailShowCurrent) {
            val u = if (config.batteryDetailHideUnit) "" else "mA"
            add("${displayMa.toInt()}$u")
        }
        if (config.batteryDetailShowPower) {
            val u = if (config.batteryDetailHideUnit) "" else "W"
            add("%.1f%s".format(Locale.US, watts, u))
        }
        if (config.batteryDetailShowTemp && snapshot.tempC.isFinite()) {
            val u = if (config.batteryDetailHideUnit) "" else "℃"
            val t = if (config.batteryDetailDecimalTemp) {
                "%.1f".format(Locale.US, snapshot.tempC)
            } else {
                "${snapshot.tempC.toInt()}"
            }
            add("$t$u")
        }
    }.let { if (config.batteryDetailReverse) it.reversed() else it }

    if (parts.isEmpty()) return

    val lines = if (config.batteryDetailDualRow && parts.size >= 2) {
        val split = (parts.size + 1) / 2
        listOf(parts.take(split).joinToString(" "), parts.drop(split).joinToString(" "))
    } else {
        listOf(parts.joinToString(" "))
    }

    val density = LocalDensity.current
    val tf = remember(
        config.fontEnabled,
        config.fontMode,
        config.fontWeightBattery,
        config.fontWeightNetSpeed,
        config.fontWeightClock,
        config.batteryDetailBold,
        remoteVer
    ) {
        val explicitWeight = when {
            config.fontWeightBattery >= 100 -> config.fontWeightBattery
            config.fontWeightNetSpeed >= 100 -> config.fontWeightNetSpeed
            config.fontWeightClock >= 100 -> config.fontWeightClock
            else -> 0
        }
        if (config.fontEnabled && (explicitWeight >= 100 || config.fontMode != 0)) {
            PreviewAssetCache.resolveGlobalTypeface(
                config,
                if (explicitWeight >= 100) explicitWeight else if (config.batteryDetailBold) 700 else 630,
                630,
                remoteVer
            )
        } else {
            PreviewAssetCache.resolveGlobalTypeface(
                config = null,
                targetWeight = 0,
                fallbackWeight = if (config.batteryDetailBold) 700 else 630,
                remoteVer = remoteVer
            )
        }
    }
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    val textSp = config.batteryDetailTextSizeSp.coerceIn(6.5f, 14f)

    val (wDp, hDp) = with(density) {
        paint.typeface = tf
        paint.textSize = textSp.sp.toPx() * scale
        paint.fontFeatureSettings = if (config.batteryDetailFixedWidth) "tnum" else null
        val maxW = (lines.maxOf { paint.measureText(it) } + 3.dp.toPx() * scale).toDp()
        val fm = paint.fontMetrics
        val lh = fm.descent - fm.ascent
        val h = (if (lines.size > 1) lh * 1.78f else lh + 2f).toDp()
        maxW to h
    }

    Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
        paint.typeface = tf
        paint.textSize = with(density) { textSp.sp.toPx() * scale }
        paint.color = color.toArgb()
        paint.fontFeatureSettings = if (config.batteryDetailFixedWidth) "tnum" else null
        val fm = paint.fontMetrics
        val lh = fm.descent - fm.ascent
        val cx = size.width / 2f
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            if (lines.size == 1) {
                nc.drawText(lines[0], cx, (size.height - lh) / 2f - fm.ascent, paint)
            } else {
                val step = lh * 0.86f
                val top = (size.height - (lh + step)) / 2f
                nc.drawText(lines[0], cx, top - fm.ascent, paint)
                nc.drawText(lines[1], cx, top + step - fm.ascent, paint)
            }
        }
    }
}
