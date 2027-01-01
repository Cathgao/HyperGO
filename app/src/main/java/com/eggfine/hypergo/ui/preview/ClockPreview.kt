package com.eggfine.hypergo.ui.preview

import android.graphics.Paint as AndroidPaint
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.statusBarTime
import java.util.Date

// The clock.

@Composable
internal fun TrueClockCanvas(
    config: StatusBarConfig,
    nowMillis: Long,
    color: Color,
    scale: Float,
    remoteVer: Int
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val is24 = remember(context) { DateFormat.is24HourFormat(context) }
    val clockLocale = remember(context) { AppLanguage.systemLocale(context) }

    val formatted = remember(
        nowMillis,
        is24,
        config.clockEnabled,
        config.clockGeekMode,
        config.clockPatternStatusBar,
        config.clockShowSeconds,
        config.clockLeadingZero,
        config.clockShowAmPm
    ) {
        config.statusBarTime(is24, Date(nowMillis), clockLocale)
    }

    val clockTf = remember(config.fontEnabled, config.fontMode, config.fontWeightClock, remoteVer) {
        PreviewAssetCache.resolveGlobalTypeface(
            config = config,
            targetWeight = config.fontWeightClock,
            fallbackWeight = 560,
            remoteVer = remoteVer
        )
    }

    if (config.clockEnabled && config.clockSegmentsEnabled && hasSomethingToShow(config.clockSegmentText, nowMillis, config.batteryDetailCurrentRatio)) {
        SegmentTextPreview(config.clockSegmentText, nowMillis, color, scale, clockTf, config.batteryDetailCurrentRatio)
        return
    }

    val lines = remember(formatted) { formatted.split('\n').take(2) }
    val multiline = lines.size > 1
    val baseSp = when {
        config.clockEnabled && config.clockCustomSizeSp >= 1f -> config.clockCustomSizeSp
        multiline -> 9.8f
        else -> 13.6f
    }

    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG)
    }

    val padEndPx = if (config.clockEnabled && config.clockPaddingEndDp >= 0) {
        with(density) { config.clockPaddingEndDp.dp.toPx() * scale }
    } else {
        0f
    }

    val (wDp, hDp) = with(density) {
        paint.typeface = clockTf
        paint.textSize = baseSp.sp.toPx() * scale
        paint.fontFeatureSettings = if (!config.clockEnabled || config.clockFixedWidth) "tnum" else null

        val maxLineW = lines.maxOfOrNull { line ->
            val measureTarget = if (!multiline && (!config.clockEnabled || config.clockFixedWidth)) {
                line.replace(Regex("[0-9]"), "8")
            } else {
                line
            }
            paint.measureText(measureTarget)
        } ?: 24f
        val fm = paint.fontMetrics
        val lineH = fm.descent - fm.ascent
        val totalH = if (multiline) {
            lineH * (1f + config.clockLineSpacing.coerceIn(0.6f, 1.8f))
        } else {
            lineH
        }
        (maxLineW + padEndPx + 2f).toDp() to (totalH + 2f).toDp()
    }

    Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
        paint.typeface = clockTf
        paint.textSize = with(density) { baseSp.sp.toPx() * scale }
        paint.color = color.toArgb()
        paint.fontFeatureSettings = if (!config.clockEnabled || config.clockFixedWidth) "tnum" else null

        val contentW = (size.width - padEndPx).coerceAtLeast(1f)
        val fm = paint.fontMetrics
        val lineH = fm.descent - fm.ascent

        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            if (!multiline) {
                paint.textAlign = AndroidPaint.Align.LEFT
                val base = (size.height - lineH) / 2f - fm.ascent
                nc.drawText(lines[0], 0f, base, paint)
            } else {
                val mult = config.clockLineSpacing.coerceIn(0.6f, 1.8f)
                val step = lineH * mult
                val totalH = lineH + step
                val topY = (size.height - totalH) / 2f
                val align = if (config.clockEnabled) config.clockAlignMode else 0
                val anchorX = when (align) {
                    1 -> {
                        paint.textAlign = AndroidPaint.Align.CENTER
                        contentW / 2f
                    }
                    2 -> {
                        paint.textAlign = AndroidPaint.Align.RIGHT
                        contentW
                    }
                    else -> {
                        paint.textAlign = AndroidPaint.Align.LEFT
                        0f
                    }
                }
                nc.drawText(lines[0], anchorX, topY - fm.ascent, paint)
                nc.drawText(lines[1], anchorX, topY + step - fm.ascent, paint)
            }
        }
    }
}
