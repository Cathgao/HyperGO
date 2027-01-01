package com.eggfine.hypergo.ui.preview

import androidx.compose.ui.unit.Dp
import com.eggfine.hypergo.hook.core.FusedIconStyle
import androidx.compose.foundation.layout.widthIn
import com.eggfine.hypergo.hook.core.RowZone
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card as M3Card
import androidx.compose.material3.CardDefaults as M3CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLines
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SignalAndWifiDrawableRenderer
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.StatusBarLayoutDirection
import com.eggfine.hypergo.ui.designsystem.TabularNumStyle
import com.eggfine.hypergo.ui.designsystem.keepValueOrder
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.max
import kotlin.math.roundToInt

/** Notifications in two lines reach from the first row into the second. */
private fun Modifier.clipAtSides() = drawWithContent { clipRect(top = -size.height, bottom = size.height * 2f) { this@drawWithContent.drawContent() } }

/** A row that leaves out what has no room at its start, as System UI does with the status icons. */
@Composable
private fun EndRow(spacing: Dp, content: @Composable () -> Unit) = Layout(content) { measurables, constraints ->
    val gap = spacing.roundToPx()
    val parts = measurables.map { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
    var width = 0
    val shown = parts.takeLastWhile { part ->
        val wider = width + part.width + if (width > 0) gap else 0
        (wider <= constraints.maxWidth || width == 0).also { if (it) width = wider }
    }
    val height = shown.maxOfOrNull { it.height } ?: 0
    layout(width, height) {
        var x = 0
        for (part in shown) {
            part.place(x, (height - part.height) / 2)
            x += part.width + gap
        }
    }
}

/**
 * Both ends of the status bar as it is set up now, without the camera between them. Shrinks until
 * everything fits, but is never larger than on the phone.
 */
@Composable
fun CompactStatusBar(config: StatusBarConfig, color: Color, modifier: Modifier = Modifier) {
    val now = rememberStatusBarNow(config)
    StatusBarLayoutDirection {
        Layout(
            modifier = modifier,
            content = {
                if (config.dualRowEnabled) {
                    for (zone in RowZone.entries) {
                        DualRowZone(
                            config = config,
                            zone = zone,
                            now = now,
                            color = color,
                            scale = 1f,
                            modifier = Modifier
                        )
                    }
                    if (config.isFusedIconHigh) HighFusedIcon(config, fusedStateOf(now, config), color, 1f)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StartIcons(config, now, color, 1f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.5.dp)) {
                        EndIcons(config, now, color, 1f)
                    }
                }
            }
        ) { measurables, constraints ->
            // Start and end of the first row, then of the second.
            val parts = measurables.map { it.measure(Constraints()) }
            val rows = parts.take(4).chunked(2)
            val icon = parts.getOrNull(4)
            val taken = icon?.let { it.width + 5.dp.toPx() } ?: 0f
            val rowScale = config.rowScale.coerceIn(0.6f, 1.4f)
            val sizes = if (rows.size == 1) {
                listOf(rowScale)
            } else {
                listOf(rowScale * config.dualRowTopScale, rowScale * config.dualRowBottomScale)
            }
            val gap = 10.dp.toPx()
            val fit = rows.indices.minOf { row ->
                val wanted = rows[row].sumOf { it.width } * sizes[row] + taken
                if (wanted > 0f) ((constraints.maxWidth - gap) / wanted) else 1f
            }.coerceIn(0.2f, 1f)
            val heights = rows.indices.map { row -> rows[row].maxOf { it.height } * sizes[row] * fit }
            val distance = if (rows.size == 1) 0f else config.dualRowDistanceDp.dp.toPx() * fit
            layout(constraints.maxWidth, (heights.first() / 2 + distance + heights.last() / 2).roundToInt()) {
                icon?.placeWithLayer(constraints.maxWidth - icon.width, ((heights.first() + distance - icon.height) / 2f).roundToInt()) {
                    scaleX = fit
                    scaleY = fit
                    transformOrigin = TransformOrigin(1f, 0.5f)
                }
                rows.forEachIndexed { row, ends ->
                    val center = heights.first() / 2 + distance * row
                    ends.forEachIndexed { end, part ->
                        part.placeWithLayer(
                            x = if (end == 0) 0 else constraints.maxWidth - part.width - (taken * fit).roundToInt(),
                            y = (center - part.height / 2f).roundToInt()
                        ) {
                            scaleX = sizes[row] * fit
                            scaleY = scaleX
                            transformOrigin = TransformOrigin(end.toFloat(), 0.5f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrueHyperOsStatusBarPreview(
    config: StatusBarConfig,
    modifier: Modifier = Modifier,
    scene: PreviewScene = PreviewScene.LIVE
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rootView = LocalView.current
    val appDark = LocalIsDarkTheme.current
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val now = rememberStatusBarNow(config, scene)
    val title = now.scene.labelRes?.let { stringResource(R.string.preview_sample, stringResource(it)) }
        ?: stringResource(R.string.live_status_bar_preview)

    var previewDarkBg by remember(appDark) { mutableStateOf(appDark) }
    var secondRowWidth by remember { mutableIntStateOf(0) }

    val physicalScreenWidthPx = remember(context) {
        val wm = context.getSystemService(WindowManager::class.java)
        (wm?.currentWindowMetrics?.bounds?.width() ?: context.resources.displayMetrics.widthPixels)
            .coerceAtLeast(720)
    }
    val realStatusBarHeightPx = remember(context) {
        PreviewAssetCache.getNativeStatusBarHeightPx(context)
    }

    // Read real Xiaomi front-camera cutout boundingRectTop when available
    val cutoutBounds = rootView.rootWindowInsets?.displayCutout?.boundingRectTop

    val stripBg = if (previewDarkBg) Color(0xFF14171E) else Color(0xFFF1F3F7)
    val stripBorder = if (previewDarkBg) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f)
    val barFg = if (previewDarkBg) Color(0xFFFFFFFF) else Color(SignalAndWifiDrawableRenderer.DARK_ICON_COLOR)

    val outerShape = remember { HyperGoSquircleShape(16.dp) }
    val stripShape = remember { HyperGoSquircleShape(11.dp) }

    @Composable
    fun PreviewInnerBody() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMiuix) {
                MiuixText(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            } else {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (config.islandAlwaysOn) {
                    val islandDimText = "${config.islandAlwaysOnWidthDp}×${config.islandAlwaysOnHeightDp} dp"
                    if (isMiuix) {
                        MiuixText(
                            text = keepValueOrder(islandDimText),
                            style = MiuixTheme.textStyles.footnote1.merge(TabularNumStyle),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    } else {
                        Text(
                            text = keepValueOrder(islandDimText),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val toggleText = if (previewDarkBg) stringResource(R.string.light_background) else stringResource(R.string.dark_background)
                val toggleMod = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { previewDarkBg = !previewDarkBg }
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)

                if (isMiuix) {
                    MiuixText(
                        text = toggleText,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = toggleMod
                    )
                } else {
                    Text(
                        text = toggleText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = toggleMod
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        StatusBarLayoutDirection {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(stripShape)
                    .background(stripBg)
                    .border(0.5.dp, stripBorder, stripShape)
            ) {
                val stripWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(300f)
                val scale = (stripWidthPx / physicalScreenWidthPx.toFloat()).coerceIn(0.45f, 1.0f)
                // Whole-row size / offset, same as StatusBarRowLayoutStrategy on the device: each block is
                // scaled around its outer edge and shifted, on top of the per-icon sizes inside it.
                val rowScale = config.rowScale.coerceIn(0.6f, 1.4f)
                val rowOffsetPx = with(density) { config.rowOffsetYDp.coerceIn(-8f, 8f).dp.toPx() } * scale
                val stripHeightPx = (realStatusBarHeightPx * scale).coerceAtLeast(with(density) { 30.dp.toPx() })
                val stripHeightDp = with(density) { stripHeightPx.toDp() }

                val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                val startMarginDp = if (isRtl) config.rowRightMarginDp else config.rowLeftMarginDp
                val endMarginDp = if (isRtl) config.rowLeftMarginDp else config.rowRightMarginDp
                val startPadDp = if (config.clockEnabled && config.clockPaddingStartDp >= 0) 14f + config.clockPaddingStartDp else 18f
                val physPadStartPx = with(density) { (startPadDp + startMarginDp).coerceAtLeast(0f).dp.toPx() }
                val physPadEndPx = with(density) { (18f + endMarginDp).coerceAtLeast(12f).dp.toPx() }
                val scaledPadStartDp = with(density) { (physPadStartPx * scale).toDp() }
                val scaledPadEndDp = with(density) { (physPadEndPx * scale).toDp() }

                // Compute exact center cutout / Always-On Dynamic Island bounds in scaled px
                val physHoleW = if (cutoutBounds != null && cutoutBounds.width() > 0) {
                    cutoutBounds.width().toFloat()
                } else {
                    with(density) { 24.dp.toPx() }
                }
                val physHoleCenterX = if (cutoutBounds != null && cutoutBounds.width() > 0) {
                    cutoutBounds.exactCenterX()
                } else {
                    physicalScreenWidthPx / 2f
                }
                val physHoleCenterY = if (cutoutBounds != null && cutoutBounds.height() > 0) {
                    cutoutBounds.exactCenterY().coerceIn(physHoleW * 0.45f, realStatusBarHeightPx - physHoleW * 0.45f)
                } else {
                    realStatusBarHeightPx / 2f
                }

                val physPillW = with(density) { config.islandAlwaysOnWidthDp.dp.toPx() }
                val physPillH = with(density) { config.islandAlwaysOnHeightDp.dp.toPx() }
                val physPillOffY = with(density) { config.islandAlwaysOnTopMarginDp.dp.toPx() }

                val centerSpanHalfPx = if (config.islandAlwaysOn) {
                    (physPillW * 0.5f + with(density) { 6.dp.toPx() }) * scale
                } else {
                    (physHoleW * 0.5f + with(density) { 6.dp.toPx() }) * scale
                }

                val centerXScaled = (physHoleCenterX * scale).coerceIn(stripWidthPx * 0.35f, stripWidthPx * 0.65f)
                val leftMaxWidthDp = with(density) {
                    (centerXScaled - centerSpanHalfPx - physPadStartPx * scale).coerceAtLeast(36f).toDp()
                }
                val rightMaxWidthDp = with(density) {
                    (stripWidthPx - (centerXScaled + centerSpanHalfPx) - physPadEndPx * scale).coerceAtLeast(48f).toDp()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stripHeightDp)
                ) {
                    // Top-line battery style along the very top edge of the status bar
                    if (BatteryVisualStyle.fromCode(config.batteryStyleStatusBar) == BatteryVisualStyle.TOP_LINE) {
                        val lineColor = if (now.battery.isCharging) Color(0xFF2EE05B) else Color(0xFF2468F2)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val lineH = (with(density) { 2.dp.toPx() } * scale).coerceAtLeast(2f)
                            val progW = size.width * (now.battery.level / 100f).coerceIn(0.05f, 1f)
                            drawRect(color = lineColor, topLeft = Offset.Zero, size = Size(progW, lineH))
                        }
                    }

                    // Left cluster: True Clock + optional Left Container slots
                    if (!config.dualRowEnabled) Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = scaledPadStartDp)
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                translationY = rowOffsetPx
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .width(leftMaxWidthDp)
                            .clipToBounds(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(with(density) { (4.dp.toPx() * scale).toDp() })
                    ) {
                        StartIcons(config, now, barFg, scale)
                    }

                    // Center 1:1 Cutout or Always-On Dynamic Island
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (config.islandAlwaysOn) {
                            val w = physPillW * scale
                            val h = physPillH * scale
                            val cx = centerXScaled
                            val cy = (physHoleCenterY + physPillOffY) * scale
                            val clampedTop = (cy - h / 2f).coerceIn(1f, (size.height - h - 1f).coerceAtLeast(1f))
                            val rx = h / 2f

                            drawRoundRect(
                                color = Color(0xFF050608),
                                topLeft = Offset(cx - w / 2f, clampedTop),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(rx, rx)
                            )
                            if (previewDarkBg) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.14f),
                                    topLeft = Offset(cx - w / 2f, clampedTop),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(rx, rx),
                                    style = Stroke(width = 1f)
                                )
                            }
                            // Subtle front camera lens glint inside capsule
                            val lensR = (physHoleW * 0.22f * scale).coerceIn(2.2f, h * 0.28f)
                            drawCircle(
                                color = Color(0xFF141B29),
                                radius = lensR,
                                center = Offset(cx, clampedTop + h / 2f)
                            )
                        } else {
                            val r = (physHoleW * 0.5f * scale).coerceAtLeast(4f)
                            val cy = (physHoleCenterY * scale).coerceIn(r + 1f, (size.height - r - 1f).coerceAtLeast(r + 1f))
                            drawCircle(
                                color = Color(0xFF07080B),
                                radius = r,
                                center = Offset(centerXScaled, cy)
                            )
                            if (previewDarkBg) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.14f),
                                    radius = r,
                                    center = Offset(centerXScaled, cy),
                                    style = Stroke(width = 0.8f)
                                )
                            }
                        }
                    }

                    // Next to the icon that is as high as both rows
                    val highIconDp = if (config.isFusedIconHigh) {
                        val style = config.fusedIconStyle
                        ((FusedIconStyle.TWO_ROW_HEIGHT_DP * style.size / 100f * style.aspect + config.dualRowItemGapDp) * scale).dp
                    } else {
                        0.dp
                    }
                    if (config.isFusedIconHigh) {
                        HighFusedIcon(
                            config, fusedStateOf(now, config), barFg, scale,
                            Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = scaledPadEndDp)
                                .graphicsLayer { translationY = rowOffsetPx }
                        )
                    }
                    if (config.dualRowEnabled) {
                        for (zone in RowZone.entries) {
                            DualRowZone(
                                config = config,
                                zone = zone,
                                now = now,
                                color = barFg,
                                scale = scale,
                                secondLineFrom = { space ->
                                    if (secondRowWidth == 0) 0 else NotificationLines.indent(
                                        contentFrom = with(density) { (config.dualRowBottomInsetDp.dp.toPx() * scale).roundToInt() },
                                        contentWidth = secondRowWidth * rowScale * config.dualRowBottomScale,
                                        gap = with(density) { (4.dp.toPx() * scale).roundToInt() },
                                        iconsFrom = with(density) { leftMaxWidthDp.roundToPx() } - space,
                                        iconsScale = rowScale * config.dualRowTopScale
                                    )
                                },
                                modifier = Modifier
                                    .align(if (zone.isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                    .padding(
                                        start = if (zone.isLeft) scaledPadStartDp else 0.dp,
                                        end = if (zone.isLeft) 0.dp else scaledPadEndDp + highIconDp
                                    )
                                    .graphicsLayer {
                                        val size = rowScale * if (zone.isTop) config.dualRowTopScale else config.dualRowBottomScale
                                        scaleX = size
                                        scaleY = size
                                        val half = config.dualRowDistanceDp.dp.toPx() * scale / 2f
                                        translationY = rowOffsetPx + if (zone.isTop) -half else half
                                        val inset = if (zone.isTop) 0f else config.dualRowBottomInsetDp.dp.toPx() * scale
                                        translationX = if (zone.isLeft) inset else -inset
                                        transformOrigin = TransformOrigin(if (zone.isLeft) 0f else 1f, 0.5f)
                                    }
                                    .widthIn(max = if (zone.isLeft) leftMaxWidthDp else (rightMaxWidthDp - highIconDp).coerceAtLeast(1.dp))
                                    .clipAtSides()
                                    .onSizeChanged { if (zone == RowZone.BOTTOM_LEFT) secondRowWidth = it.width }
                            )
                        }
                    }

                    // Right cluster: Strictly ordered system status icons + NetSpeed + Signal/Wi-Fi + Battery Detail + Battery
                    if (!config.dualRowEnabled) Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = scaledPadEndDp)
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                translationY = rowOffsetPx
                                transformOrigin = TransformOrigin(1f, 0.5f)
                            }
                            .width(rightMaxWidthDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        EndRow(spacing = 3.5.dp * scale) { EndIcons(config, now, barFg, scale) }
                    }
                }
            }
        }
    }

    if (isMiuix) {
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(12.dp)
        ) {
            PreviewInnerBody()
        }
    } else {
        M3Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = outerShape,
            colors = M3CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                PreviewInnerBody()
            }
        }
    }
}
