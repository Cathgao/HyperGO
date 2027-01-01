package com.eggfine.hypergo.ui.preview

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.hook.core.WifiStandardNames
import com.eggfine.hypergo.hook.core.withStackedTypeFont
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SignalAndWifiDrawableRenderer
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Mobile signal, Wi-Fi and the network type next to them.

/** What System UI gives every status icon, with the empty space around the picture. */
internal val STATUS_ICON_HEIGHT = 20.dp

@Composable
fun TrueSignalStyleIcon(
    styleCode: Int,
    color: Color,
    stacked: Boolean = true,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val style = SignalIconStyle.fromCode(styleCode)
    val cfg = config ?: StatusBarConfig()

    val parsedCustomSvg = remember(style, stacked, remoteVer) {
        if (style != SignalIconStyle.CUSTOM_SVG) {
            null
        } else {
            val primaryName = if (stacked) {
                PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG
            } else {
                PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG
            }
            val fallbackName = if (stacked) {
                PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG
            } else {
                PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG
            }
            val bytes = RemoteFiles.read(primaryName)
                ?: RemoteFiles.read(fallbackName)
            SignalAndWifiDrawableRenderer.parseSvg(bytes?.toString(Charsets.UTF_8))
        }
    }

    if (style == SignalIconStyle.CUSTOM_SVG && parsedCustomSvg == null) {
        UnimportedSvgPlaceholder(color = color, modifier = modifier.size(width = 26.dp, height = 16.dp))
        return
    }

    val (typeTf, typeScaleX) = remember(
        cfg.mobileTypeFontMode,
        cfg.mobileTypeFontWeight,
        cfg.mobileTypeWidthScale,
        cfg.stackedSignalCondensedFont,
        cfg.fontEnabled,
        cfg.fontMode,
        cfg.fontWeightMobileType,
        remoteVer
    ) {
        PreviewAssetCache.resolveMobileTypeStyle(cfg.withStackedTypeFont(), remoteVer)
    }

    val smallLabel = remember(config) {
        if (config != null &&
            config.stackedSignalShowSmallType &&
            !config.stackedSignalShowLargeType &&
            !config.mobileHideType
        ) {
            resolve5GLabel(config)
        } else {
            null
        }
    }

    val baseIconHeightPx = with(density) { STATUS_ICON_HEIGHT.roundToPx() }
    val customTypeSizePx = if (config != null && config.mobileTypeSizeSp >= 1f) {
        with(density) { config.mobileTypeSizeSp.sp.toPx() }
    } else {
        0f
    }
    val typeOffsetYPx = if (config != null) {
        with(density) { config.mobileTypeOffsetYDp.dp.toPx() }
    } else {
        0f
    }

    val drawable = remember(
        baseIconHeightPx,
        style,
        stacked,
        cfg.stackedSignalScale,
        cfg.stackedSignalFgAlpha,
        cfg.stackedSignalBgAlpha,
        cfg.stackedSignalErrAlpha,
        smallLabel,
        cfg.fiveGa,
        customTypeSizePx,
        typeOffsetYPx,
        typeScaleX,
        cfg.mobileSwapTypeSignal,
        typeTf,
        parsedCustomSvg
    ) {
        SignalAndWifiDrawableRenderer.StackedSignalDrawable(
            iconHeightPx = baseIconHeightPx,
            style = style,
            isDualSim = stacked,
            sim1Level = 4,
            sim1Error = false,
            sim2Level = 3,
            sim2Error = false,
            scale = if (config != null) cfg.stackedSignalScale else 1.0f,
            fgAlpha = cfg.stackedSignalFgAlpha,
            bgAlpha = cfg.stackedSignalBgAlpha,
            errAlpha = cfg.stackedSignalErrAlpha,
            smallTypeText = smallLabel,
            fiveGa = cfg.fiveGa,
            typeSizePx = customTypeSizePx,
            typeOffsetYPx = typeOffsetYPx,
            typeScaleX = typeScaleX,
            swapTypeSignal = cfg.mobileSwapTypeSignal,
            customTypeface = typeTf,
            customSvg = parsedCustomSvg,
            tintColor = color.toArgb()
        )
    }

    val intrinsicW = with(density) { drawable.intrinsicWidth.toDp() }
    val intrinsicH = with(density) { drawable.intrinsicHeight.toDp() }

    Canvas(modifier = modifier.size(width = intrinsicW, height = intrinsicH)) {
        val iw = drawable.intrinsicWidth.coerceAtLeast(1).toFloat()
        val ih = drawable.intrinsicHeight.coerceAtLeast(1).toFloat()
        val fit = min(size.width / iw, size.height / ih)
        val dw = (iw * fit).roundToInt().coerceAtLeast(1)
        val dh = (ih * fit).roundToInt().coerceAtLeast(1)
        val left = ((size.width - dw) / 2f).roundToInt()
        val top = ((size.height - dh) / 2f).roundToInt()

        drawable.setTint(color.toArgb())
        drawable.setBounds(left, top, left + dw, top + dh)
        drawIntoCanvas { canvas ->
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

@Composable
fun TrueWifiStyleIcon(
    styleCode: Int,
    color: Color,
    config: StatusBarConfig? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val style = WifiIconStyle.fromCode(styleCode)
    val scale = config?.wifiCustomIconScale ?: 1.0f

    val parsedCustomSvg = remember(style, remoteVer) {
        if (style != WifiIconStyle.CUSTOM_SVG) {
            null
        } else {
            val bytes = RemoteFiles.read(PrefKeys.REMOTE_FILE_WIFI_SVG)
            SignalAndWifiDrawableRenderer.parseSvg(bytes?.toString(Charsets.UTF_8))
        }
    }

    if (style == WifiIconStyle.CUSTOM_SVG && parsedCustomSvg == null) {
        UnimportedSvgPlaceholder(color = color, modifier = modifier.size(width = 24.dp, height = 16.dp))
        return
    }

    val nativeDefaultWifi = remember(context, style) {
        if (style == WifiIconStyle.DEFAULT) {
            PreviewAssetCache.loadNativeWifiDrawable(context)
        } else {
            null
        }
    }

    val baseIconHeightPx = with(density) { STATUS_ICON_HEIGHT.roundToPx() }
    val drawable: Drawable = remember(style, scale, baseIconHeightPx, parsedCustomSvg, nativeDefaultWifi) {
        if (style == WifiIconStyle.DEFAULT && nativeDefaultWifi != null) {
            nativeDefaultWifi
        } else {
            val effectiveStyle = if (style == WifiIconStyle.DEFAULT) WifiIconStyle.HYPEROS3 else style
            SignalAndWifiDrawableRenderer.CustomWifiDrawable(
                iconHeightPx = baseIconHeightPx,
                style = effectiveStyle,
                level = 4,
                scale = scale,
                customSvg = parsedCustomSvg,
                tintColor = color.toArgb()
            )
        }
    }

    val baseW = drawable.intrinsicWidth.takeIf { it > 0 } ?: baseIconHeightPx
    val baseH = drawable.intrinsicHeight.takeIf { it > 0 } ?: baseIconHeightPx
    val normFactor = if (style == WifiIconStyle.DEFAULT && baseH > 0) {
        (baseIconHeightPx * scale) / baseH.toFloat()
    } else {
        1f
    }
    val width = with(density) { (baseW * normFactor).roundToInt().toDp() }
    val height = with(density) { (baseH * normFactor).roundToInt().toDp() }

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val iw = baseW.toFloat()
        val ih = baseH.toFloat()
        val fit = min(size.width / iw, size.height / ih)
        val dw = (iw * fit).roundToInt().coerceAtLeast(1)
        val dh = (ih * fit).roundToInt().coerceAtLeast(1)
        val left = ((size.width - dw) / 2f).roundToInt()
        val top = ((size.height - dh) / 2f).roundToInt()

        drawable.setTint(color.toArgb())
        drawable.setBounds(left, top, left + dw, top + dh)
        drawIntoCanvas { canvas ->
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

@Composable
private fun UnimportedSvgPlaceholder(color: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val textPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        }
    }
    Canvas(modifier = modifier) {
        val strokePx = with(density) { 1.dp.toPx() }
        val r = with(density) { 4.dp.toPx() }
        val inset = strokePx
        drawRoundRect(
            color = color.copy(alpha = 0.38f),
            topLeft = Offset(inset, inset),
            size = Size((size.width - inset * 2f).coerceAtLeast(2f), (size.height - inset * 2f).coerceAtLeast(2f)),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(
                width = strokePx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(strokePx * 2.5f, strokePx * 2f))
            )
        )
        drawIntoCanvas { c ->
            textPaint.color = color.copy(alpha = 0.82f).toArgb()
            textPaint.textSize = min(size.height * 0.52f, with(density) { 8.5.sp.toPx() })
            val fm = textPaint.fontMetrics
            val baseline = (size.height - (fm.descent - fm.ascent)) / 2f - fm.ascent
            c.nativeCanvas.drawText("SVG", size.width / 2f, baseline, textPaint)
        }
    }
}

@Composable
internal fun TrueStatusBarWifiCluster(
    config: StatusBarConfig,
    color: Color,
    scale: Float
) {
    val density = LocalDensity.current
    val padS = if (config.wifiPaddingStartDp >= 0) {
        with(density) { (config.wifiPaddingStartDp.dp.toPx() * scale).toDp() }
    } else {
        0.dp
    }
    val padE = if (config.wifiPaddingEndDp >= 0) {
        with(density) { (config.wifiPaddingEndDp.dp.toPx() * scale).toDp() }
    } else {
        0.dp
    }

    val stdLabel = remember(config.wifiStandardMode, config.wifiStandardCustomMap) {
        when (config.wifiStandardMode) {
            1 -> "7"
            3 -> WifiStandardNames.parse(config.wifiStandardCustomMap)["7"] ?: "7"
            else -> null
        }
    }

    Row(
        modifier = Modifier.padding(start = padS, end = padE),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The size of the icon reaches out of its place at the top and bottom, and that of the system also at the sides.
        val ownSize = if (config.wifiCustomIconStyle == WifiIconStyle.DEFAULT.code) config.wifiCustomIconScale else 1f
        Box(Modifier.height(STATUS_ICON_HEIGHT * scale), contentAlignment = AbsoluteAlignment.BottomRight) {
            Box(Modifier.align(Alignment.Center).graphicsLayer(scaleX = ownSize, scaleY = ownSize)) {
                ScaledSlotBox(scale = scale) {
                    TrueWifiStyleIcon(
                        styleCode = config.wifiCustomIconStyle,
                        color = color,
                        config = if (ownSize != 1f) config.copy(wifiCustomIconScale = 1f) else config
                    )
                }
            }
            if (!stdLabel.isNullOrBlank()) {
                // Where System UI has the number, and as large as it is there.
                Box(
                    Modifier.widthIn(min = (7.4f * scale).dp).height((11.3f * scale).dp),
                    contentAlignment = Alignment.Center
                ) {
                    val size = with(density) { (5.8f * scale).dp.toSp() }
                    Text(text = stdLabel, fontSize = size, fontWeight = FontWeight.Bold, color = color, lineHeight = size)
                }
            }
        }
    }
}

@Composable
internal fun TrueStatusBarMobileCluster(
    config: StatusBarConfig,
    color: Color,
    scale: Float,
    remoteVer: Int,
    allowMobileType: Boolean
) {
    val density = LocalDensity.current
    val dualSimVisible = !config.mobileOnlyDataSim && !config.mobileHideSim1 && !config.mobileHideSim2
    val typeText = remember(config.mobileCustomTypeEnabled, config.mobileCustomTypeNames, config.fiveGa.enabled) {
        resolve5GLabel(config)
    }
    val showStandaloneType = typeText.isNotBlank() && allowMobileType && (
        (!config.stackedSignalEnabled && config.mobileStandaloneType != 2) ||
            (config.stackedSignalEnabled && config.stackedSignalShowLargeType)
        )

    @Composable
    fun TypeBadge() {
        val (tf, scaleX) = remember(
            config.mobileTypeFontMode,
            config.mobileTypeFontWeight,
            config.mobileTypeWidthScale,
            config.stackedSignalEnabled,
            config.stackedSignalCondensedFont,
            config.fontEnabled,
            config.fontMode,
            config.fontWeightMobileType,
            remoteVer
        ) {
            PreviewAssetCache.resolveMobileTypeStyle(if (config.stackedSignalEnabled) config.withStackedTypeFont() else config, remoteVer)
        }
        val paint = remember {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG)
        }
        val textSize = when {
            config.mobileTypeSizeSp >= 1f -> config.mobileTypeSizeSp.sp
            // The size that System UI has for it, whatever the font size of the phone.
            config.stackedSignalEnabled || config.mobileStandaloneType == 1 -> with(density) { 14.dp.toSp() }
            // It depends on the phone whether it has this one or a small one above the signal, so this is in between.
            else -> 10.2f.sp
        }
        val offYDp = if (config.stackedSignalEnabled && config.stackedSignalShowLargeType) {
            config.mobileTypeOffsetYDp + config.stackedSignalLargeTypeOffsetY
        } else {
            config.mobileTypeOffsetYDp
        }

        val (wDp, hDp) = with(density) {
            paint.typeface = tf
            paint.textScaleX = scaleX
            paint.textSize = textSize.toPx() * scale
            val w = config.fiveGa.measure(typeText, paint) + 2f
            val fm = paint.fontMetrics
            val h = (fm.descent - fm.ascent) + abs(offYDp.dp.toPx() * scale) * 2f + 2f
            w.toDp() to h.toDp()
        }

        Canvas(modifier = Modifier.size(width = wDp, height = hDp)) {
            paint.typeface = tf
            paint.textScaleX = scaleX
            paint.textSize = with(density) { textSize.toPx() * scale }
            paint.color = color.toArgb()
            val fm = paint.fontMetrics
            val offPx = with(density) { offYDp.dp.toPx() * scale }
            val base = (size.height - (fm.descent - fm.ascent)) / 2f - fm.ascent + offPx
            drawIntoCanvas { c ->
                config.fiveGa.draw(c.nativeCanvas, typeText, 0f, base, paint)
            }
        }
    }

    @Composable
    fun BarsUnit() {
        val styleCode = if (config.stackedSignalEnabled) {
            config.stackedSignalStyle
        } else {
            SignalIconStyle.HYPEROS3.code
        }
        val effectiveCfg = if (config.stackedSignalEnabled) {
            if (allowMobileType) config else config.copy(stackedSignalShowSmallType = false)
        } else {
            config.copy(stackedSignalScale = 1.0f, stackedSignalShowSmallType = false)
        }
        ScaledSlotBox(scale = scale) {
            TrueSignalStyleIcon(
                styleCode = styleCode,
                color = color,
                stacked = config.stackedSignalEnabled && dualSimVisible,
                config = effectiveCfg
            )
        }
    }

    // Stock HyperOS 4 default (!mobileSwapTypeSignal): 5G on left, signal bars on right (5G ::::);
    // when mobileSwapTypeSignal == true ("网络类型移至信号右侧"), 5G moves to the right of signal bars (:::: 5G)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp * scale)
    ) {
        if (showStandaloneType && !config.mobileSwapTypeSignal) {
            TypeBadge()
        }
        BarsUnit()
        if (showStandaloneType && config.mobileSwapTypeSignal) {
            TypeBadge()
        }
    }
}

/** A stable sample, even on Wi-Fi or when a user's current mapping has no 5GA text. */
@Composable
internal fun FiveGaPreview(config: StatusBarConfig) {
    val remoteVer by RemoteFiles.version.collectAsState()
    val ink = LocalHyperGoColors.current.primaryText
    val paint = remember(config.mobileTypeFontMode, config.mobileTypeFontWeight, config.mobileTypeWidthScale,
        config.fontEnabled, config.fontWeightMobileType, config.fontMode, remoteVer) {
        val (font, width) = PreviewAssetCache.resolveMobileTypeStyle(config, remoteVer)
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = font
            textScaleX = width
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        paint.color = ink.toArgb()
        paint.textSize = 38.dp.toPx()
        val base = (size.height - paint.ascent() - paint.descent()) / 2f
        drawIntoCanvas { config.fiveGa.draw(it.nativeCanvas, "5GA", size.width / 2f, base, paint) }
    }
}

internal fun resolve5GLabel(config: StatusBarConfig): String {
    if (config.fiveGa.enabled) {
        if (!config.mobileCustomTypeEnabled) return "5GA"
        config.mobileCustomTypeNames.getOrNull(12)?.takeIf(config.fiveGa::matches)?.let { return it }
    }
    return if (config.mobileCustomTypeEnabled) {
        config.mobileCustomTypeNames.getOrNull(10) ?: "5G"
    } else {
        "5G"
    }
}
