package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.WifiIconStyle
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Crisp pixel-aligned vector & SVG renderer for:
 * - Single-row & Dual-row Stacked Cellular Signal Icons (HyperOS 3 / iOS 26 / iOS 27 / Custom SVG)
 * - Custom WLAN Signal Icons (HyperOS 2 / HyperOS 3 / iOS 26 / iOS 27 / Custom SVG)
 *
 * Uses native status bar icon height (`iconHeightPx`) with exact 24x20 (iOS) / 20x20 (HyperOS)
 * coordinate geometry so icons match native NFC / Wi-Fi / battery visual weight seamlessly,
 * and supports full dynamic light/dark tinting via `setTint` and `setTintList`.
 */
object SignalAndWifiDrawableRenderer {

    data class ParsedSvg(
        val viewportWidth: Float,
        val viewportHeight: Float,
        val pathsById: Map<String, Path>
    )

    private val viewBoxRegex = Regex("""viewBox\s*=\s*["']\s*[0-9.\-]+\s+[0-9.\-]+\s+([0-9.]+)\s+([0-9.]+)\s*["']""")
    private val pathTagRegex = Regex("""<path\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val idAttrRegex = Regex("""\bid\s*=\s*["']([^"']+)["']""")
    private val dAttrRegex = Regex("""\bd\s*=\s*["']([^"']+)["']""")

    fun parseSvg(svgText: String?): ParsedSvg? {
        if (svgText.isNullOrBlank()) return null
        return runCatching {
            val vbMatch = viewBoxRegex.find(svgText)
            val vw = vbMatch?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 24f
            val vh = vbMatch?.groupValues?.getOrNull(2)?.toFloatOrNull() ?: 20f
            val map = LinkedHashMap<String, Path>()
            for (tag in pathTagRegex.findAll(svgText)) {
                val raw = tag.value
                val id = idAttrRegex.find(raw)?.groupValues?.getOrNull(1) ?: continue
                val d = dAttrRegex.find(raw)?.groupValues?.getOrNull(1) ?: continue
                val path = runCatching { PathParser.createPathFromPathData(d) }.getOrNull() ?: continue
                map[id] = path
            }
            if (map.isEmpty()) null else ParsedSvg(vw, vh, map)
        }.getOrNull()
    }

    /**
     * Resolves HyperOS 4's `Triple(useTint, isLight, tintColor)` into an exact ARGB icon color.
     * Verified against HyperOS 4 `MiuiStatusBarIconViewHelper.transformResId`:
     * - `useTint == true`: use `tintColor` directly
     * - `useTint == false && isLight == true`: light/white icons (dark background / Control Center)
     * - `useTint == false && isLight == false`: dark/black icons (light background)
     */
    fun resolveHyperOsTintColor(useTint: Boolean, isLight: Boolean, tintColor: Int): Int {
        val hasVisibleColor = Color.alpha(tintColor) >= 0x40
        if (useTint && hasVisibleColor) return tintColor
        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)
        val isBright = (r * 299 + g * 587 + b * 114) > 128000
        return if (isLight) {
            if (hasVisibleColor && isBright) tintColor else Color.WHITE
        } else {
            if (hasVisibleColor && !isBright) tintColor else DARK_ICON_COLOR
        }
    }

    const val DARK_ICON_COLOR: Int = 0xCC000000.toInt()

    class StackedSignalDrawable(
        private val iconHeightPx: Int,
        private val style: SignalIconStyle,
        private val isDualSim: Boolean,
        private val sim1Level: Int,
        private val sim1Error: Boolean,
        private val sim2Level: Int,
        private val sim2Error: Boolean,
        private val scale: Float,
        private val fgAlpha: Float,
        private val bgAlpha: Float,
        private val errAlpha: Float,
        private val smallTypeText: String?,
        private val fiveGa: FiveGaStyle = FiveGaStyle(),
        private val typeSizePx: Float = 0f,
        private val typeOffsetYPx: Float = 0f,
        private val typeScaleX: Float = 0.94f,
        private val swapTypeSignal: Boolean = false,
        private val customTypeface: Typeface?,
        private val customSvg: ParsedSvg?,
        tintColor: Int = Color.WHITE
    ) : Drawable() {

        private var color: Int = tintColor
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            this.strokeCap = Paint.Cap.ROUND
        }
        private val scaledH: Float = (iconHeightPx * scale).coerceAtLeast(12f)
        private val aspectRatio: Float = when {
            style == SignalIconStyle.CUSTOM_SVG && customSvg != null && customSvg.viewportHeight > 0f ->
                customSvg.viewportWidth / customSvg.viewportHeight
            style == SignalIconStyle.IOS26 || style == SignalIconStyle.IOS27 -> 24f / 20f
            else -> 20f / 20f
        }
        private val signalW: Float = scaledH * aspectRatio

        private val effectiveTextSizePx: Float = if (typeSizePx > 1f) typeSizePx else scaledH * 0.56f
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = effectiveTextSizePx
            typeface = customTypeface ?: Typeface.create(Typeface.DEFAULT, 650, false)
            textScaleX = typeScaleX.coerceIn(0.60f, 1.35f)
            letterSpacing = -0.02f
        }
        private val hasSmallType: Boolean = !smallTypeText.isNullOrBlank()
        private val typeGapPx: Float = if (hasSmallType) (scaledH * 0.14f) else 0f
        private val typeTextW: Float = if (hasSmallType) fiveGa.measure(smallTypeText!!, textPaint) else 0f
        private val typeTotalW: Float = if (hasSmallType) typeTextW + typeGapPx else 0f
        private val canvasH: Float = if (hasSmallType) {
            val fm = textPaint.fontMetrics
            val textH = (fm.descent - fm.ascent) + kotlin.math.abs(typeOffsetYPx) * 2f + 2f
            kotlin.math.max(scaledH, textH)
        } else {
            scaledH
        }

        private val rect = RectF()
        private val matrix = Matrix()
        private val tmpPath = Path()

        override fun getIntrinsicWidth(): Int = (signalW + typeTotalW).roundToInt().coerceAtLeast(1)

        override fun getIntrinsicHeight(): Int = canvasH.roundToInt().coerceAtLeast(1)

        override fun setTint(tintColor: Int) {
            if (color != tintColor) {
                color = tintColor
                invalidateSelf()
            }
        }

        override fun setTintList(tint: ColorStateList?) {
            if (tint != null) {
                setTint(tint.defaultColor)
            }
        }

        override fun draw(canvas: Canvas) = SafeModeFuse.draw(canvas, "statusbar_stacked_mobile_icon") { drawAll(canvas) }

        private fun drawAll(canvas: Canvas) {
            val b = bounds
            val drawW = if (b.width() > 0) b.width().toFloat() else intrinsicWidth.toFloat()
            val drawH = if (b.height() > 0) b.height().toFloat() else intrinsicHeight.toFloat()
            val left = b.left.toFloat()
            val top = b.top.toFloat()

            // Uniform scale factor in case bounds differ slightly from intrinsic size
            val fitScale = min(drawW / intrinsicWidth.toFloat(), drawH / intrinsicHeight.toFloat())
            val contentW = intrinsicWidth * fitScale
            val contentH = intrinsicHeight * fitScale
            val startX = left + (drawW - contentW) / 2f
            val startY = top + (drawH - contentH) / 2f

            canvas.save()
            canvas.translate(startX, startY)
            canvas.scale(fitScale, fitScale)

            val sigTopY = (canvasH - scaledH) / 2f
            val sigOffsetX: Float
            val textOffsetX: Float
            if (hasSmallType && typeTotalW > 0f) {
                if (swapTypeSignal) {
                    sigOffsetX = 0f
                    textOffsetX = signalW + typeGapPx
                } else {
                    textOffsetX = 0f
                    sigOffsetX = typeTotalW
                }
                textPaint.color = applyAlpha(color, fgAlpha)
                val fm = textPaint.fontMetrics
                val baseline = (canvasH - (fm.descent - fm.ascent)) / 2f - fm.ascent + typeOffsetYPx
                fiveGa.draw(canvas, smallTypeText!!, textOffsetX, baseline, textPaint)
            } else {
                sigOffsetX = 0f
            }

            if (style == SignalIconStyle.CUSTOM_SVG && customSvg != null) {
                drawCustomSvg(canvas, customSvg, sigOffsetX, sigTopY, signalW, scaledH)
            } else if (isDualSim) {
                drawDualStackedBars(canvas, sigOffsetX, sigTopY, signalW, scaledH)
            } else {
                drawSingleRowBars(canvas, sigOffsetX, sigTopY, signalW, scaledH)
            }

            canvas.restore()
        }

        private fun drawSingleRowBars(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
            // Map to exact 20x20 or 24x20 grid matching HyperOS 3 / iOS 26 / iOS 27
            val vw = if (style == SignalIconStyle.HYPEROS3) 20f else 24f
            val vh = 20f
            val sx = w / vw
            val sy = h / vh

            val centers: FloatArray
            val barW: Float
            val radius: Float
            val tops: FloatArray
            val bottom = 16.5f

            when (style) {
                SignalIconStyle.IOS27 -> {
                    centers = floatArrayOf(4.0f, 9.33f, 14.67f, 20.0f)
                    barW = 3.25f
                    radius = barW * 0.50f
                    tops = floatArrayOf(11.3f, 8.8f, 6.1f, 3.2f)
                }

                SignalIconStyle.IOS26 -> {
                    centers = floatArrayOf(4.0f, 9.33f, 14.67f, 20.0f)
                    barW = 3.28f
                    radius = 1.15f
                    tops = floatArrayOf(11.5f, 9.0f, 6.2f, 3.2f)
                }

                else -> { // HyperOS 3
                    centers = floatArrayOf(3.55f, 7.85f, 12.15f, 16.45f)
                    barW = 2.60f
                    radius = 0.85f
                    tops = floatArrayOf(11.6f, 9.2f, 6.5f, 3.6f)
                }
            }

            val lvl = sim1Level.coerceIn(0, 4)
            for (i in 0 until 4) {
                val active = !sim1Error && (i + 1) <= lvl
                val alpha = when {
                    sim1Error -> errAlpha * 0.50f
                    active -> fgAlpha
                    else -> bgAlpha
                }
                paint.color = applyAlpha(color, alpha)
                val cx = centers[i]
                rect.set(
                    x + (cx - barW / 2f) * sx,
                    y + tops[i] * sy,
                    x + (cx + barW / 2f) * sx,
                    y + bottom * sy
                )
                canvas.drawRoundRect(rect, radius * sx, radius * sy, paint)
            }

            if (sim1Error) {
                drawErrorCross(canvas, x + (vw - 3.6f) * sx, y + 4.4f * sy, 2.0f * sy)
            }
        }

        private fun drawDualStackedBars(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
            val vw = if (style == SignalIconStyle.HYPEROS3) 20f else 24f
            val vh = 20f
            val sx = w / vw
            val sy = h / vh

            val centers: FloatArray
            val barW: Float
            val topRadius: Float
            val botRadius: Float
            val topY: FloatArray
            val topBottom: Float
            val botTop: Float
            val botBottom: Float

            when (style) {
                SignalIconStyle.IOS27 -> {
                    // Exact iOS 27 proportions in 24x20 box: full capsule caps + chunky bottom dots
                    centers = floatArrayOf(3.98f, 9.33f, 14.68f, 20.02f)
                    barW = 3.28f
                    topRadius = 1.64f
                    botRadius = 1.64f
                    topY = floatArrayOf(7.39f, 6.40f, 4.73f, 3.05f)
                    topBottom = 11.34f
                    botTop = 13.08f
                    botBottom = 16.70f
                }

                SignalIconStyle.IOS26 -> {
                    // Exact iOS 26 proportions in 24x20 box: crisp rounded rectangles
                    centers = floatArrayOf(3.98f, 9.33f, 14.68f, 20.05f)
                    barW = 3.28f
                    topRadius = 1.05f
                    botRadius = 1.05f
                    topY = floatArrayOf(7.45f, 6.42f, 4.75f, 3.08f)
                    topBottom = 11.36f
                    botTop = 13.13f
                    botBottom = 16.71f
                }

                else -> {
                    // Exact HyperOS 3 proportions in 20x20 box: refined squircle bars
                    centers = floatArrayOf(3.40f, 7.65f, 11.91f, 16.16f)
                    barW = 2.48f
                    topRadius = 0.72f
                    botRadius = 0.72f
                    topY = floatArrayOf(8.05f, 6.85f, 5.25f, 3.65f)
                    topBottom = 11.55f
                    botTop = 13.32f
                    botBottom = 16.03f
                }
            }

            val lvl1 = sim1Level.coerceIn(0, 4)
            val lvl2 = sim2Level.coerceIn(0, 4)

            for (i in 0 until 4) {
                val cx = centers[i]
                val l = x + (cx - barW / 2f) * sx
                val r = x + (cx + barW / 2f) * sx

                // Top row (SIM 1)
                val alpha1 = when {
                    sim1Error -> errAlpha * 0.45f
                    (i + 1) <= lvl1 -> fgAlpha
                    else -> bgAlpha
                }
                paint.color = applyAlpha(color, alpha1)
                rect.set(l, y + topY[i] * sy, r, y + topBottom * sy)
                canvas.drawRoundRect(rect, topRadius * sx, topRadius * sy, paint)

                // Bottom row (SIM 2)
                val alpha2 = when {
                    sim2Error -> errAlpha * 0.45f
                    (i + 1) <= lvl2 -> fgAlpha
                    else -> bgAlpha
                }
                paint.color = applyAlpha(color, alpha2)
                rect.set(l, y + botTop * sy, r, y + botBottom * sy)
                canvas.drawRoundRect(rect, botRadius * sx, botRadius * sy, paint)
            }
        }

        private fun drawCustomSvg(
            canvas: Canvas,
            svg: ParsedSvg,
            x: Float,
            y: Float,
            w: Float,
            h: Float
        ) {
            val s = min(w / svg.viewportWidth, h / svg.viewportHeight)
            val dx = x + (w - svg.viewportWidth * s) / 2f
            val dy = y + (h - svg.viewportHeight * s) / 2f
            matrix.reset()
            matrix.postScale(s, s)
            matrix.postTranslate(dx, dy)

            if (isDualSim) {
                for (i in 1..4) {
                    svg.pathsById["signal_1_$i"]?.let { p ->
                        val alpha = if (sim1Error) errAlpha * 0.45f else if (i <= sim1Level) fgAlpha else bgAlpha
                        paint.color = applyAlpha(color, alpha)
                        p.transform(matrix, tmpPath)
                        canvas.drawPath(tmpPath, paint)
                    }
                    svg.pathsById["signal_2_$i"]?.let { p ->
                        val alpha = if (sim2Error) errAlpha * 0.45f else if (i <= sim2Level) fgAlpha else bgAlpha
                        paint.color = applyAlpha(color, alpha)
                        p.transform(matrix, tmpPath)
                        canvas.drawPath(tmpPath, paint)
                    }
                }
            } else {
                for (i in 1..4) {
                    val p = svg.pathsById["signal_$i"] ?: svg.pathsById["signal_1_$i"] ?: continue
                    val alpha = if (sim1Error) errAlpha * 0.45f else if (i <= sim1Level) fgAlpha else bgAlpha
                    paint.color = applyAlpha(color, alpha)
                    p.transform(matrix, tmpPath)
                    canvas.drawPath(tmpPath, paint)
                }
            }
        }

        private fun drawErrorCross(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            strokePaint.color = applyAlpha(color, errAlpha)
            strokePaint.strokeWidth = (scaledH * 0.085f).coerceAtLeast(1.8f)
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, strokePaint)
            canvas.drawLine(cx + r, cy - r, cx - r, cy + r, strokePaint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            textPaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    class CustomWifiDrawable(
        private val iconHeightPx: Int,
        private val style: WifiIconStyle,
        private val level: Int,
        private val scale: Float,
        private val customSvg: ParsedSvg?,
        tintColor: Int = Color.WHITE
    ) : Drawable() {

        private var color: Int = tintColor
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
        }
        private val arcRect = RectF()
        private val matrix = Matrix()
        private val tmpPath = Path()

        private val scaledH: Float = (iconHeightPx * scale).coerceAtLeast(12f)
        private val aspectRatio: Float = when {
            style == WifiIconStyle.CUSTOM_SVG && customSvg != null && customSvg.viewportHeight > 0f ->
                customSvg.viewportWidth / customSvg.viewportHeight
            style == WifiIconStyle.IOS26 || style == WifiIconStyle.IOS27 -> 26f / 20f
            else -> 20f / 20f
        }
        private val scaledW: Float = scaledH * aspectRatio

        override fun getIntrinsicWidth(): Int = scaledW.roundToInt().coerceAtLeast(1)
        override fun getIntrinsicHeight(): Int = scaledH.roundToInt().coerceAtLeast(1)

        override fun setTint(tintColor: Int) {
            if (color != tintColor) {
                color = tintColor
                invalidateSelf()
            }
        }

        override fun setTintList(tint: ColorStateList?) {
            if (tint != null) setTint(tint.defaultColor)
        }

        override fun draw(canvas: Canvas) = SafeModeFuse.draw(canvas, "statusbar_wifi_icon") { drawAll(canvas) }

        private fun drawAll(canvas: Canvas) {
            val b = bounds
            val drawW = if (b.width() > 0) b.width().toFloat() else scaledW
            val drawH = if (b.height() > 0) b.height().toFloat() else scaledH
            val left = b.left.toFloat()
            val top = b.top.toFloat()

            val fitScale = min(drawW / scaledW, drawH / scaledH)
            val contentW = scaledW * fitScale
            val contentH = scaledH * fitScale
            val startX = left + (drawW - contentW) / 2f
            val startY = top + (drawH - contentH) / 2f

            val activeTiers = when {
                level <= 0 -> 0
                level == 1 -> 1
                level == 2 -> 2
                else -> 3
            }

            canvas.save()
            canvas.translate(startX, startY)
            canvas.scale(fitScale, fitScale)

            if (style == WifiIconStyle.CUSTOM_SVG && customSvg != null) {
                val s = min(scaledW / customSvg.viewportWidth, scaledH / customSvg.viewportHeight)
                val dx = (scaledW - customSvg.viewportWidth * s) / 2f
                val dy = (scaledH - customSvg.viewportHeight * s) / 2f
                matrix.reset()
                matrix.postScale(s, s)
                matrix.postTranslate(dx, dy)
                for (tier in 1..3) {
                    val p = customSvg.pathsById["wifi_$tier"] ?: continue
                    fillPaint.color = applyAlpha(color, if (tier <= activeTiers) 1f else 0.30f)
                    p.transform(matrix, tmpPath)
                    canvas.drawPath(tmpPath, fillPaint)
                }
                canvas.restore()
                return
            }

            // Use 26x20 (iOS 26/27) or 20x20 (HyperOS 2/3) coordinate space matching Hyper Helper proportions
            val vw = if (style == WifiIconStyle.IOS26 || style == WifiIconStyle.IOS27) 26f else 20f
            val vh = 20f
            val sx = scaledW / vw
            val sy = scaledH / vh
            val cx = (vw * 0.5f) * sx

            when (style) {
                WifiIconStyle.IOS27 -> {
                    // Sleek round-cap arcs + rounded diamond/pill base dot (26x20)
                    val pivotY = 16.0f * sy
                    arcPaint.strokeCap = Paint.Cap.ROUND
                    arcPaint.strokeWidth = 2.15f * sy

                    // Tier 1: compact rounded droplet/circle at bottom
                    fillPaint.color = applyAlpha(color, if (activeTiers >= 1) 1f else 0.30f)
                    canvas.drawCircle(cx, 14.35f * sy, 1.85f * sy, fillPaint)

                    // Tier 2: mid arc
                    val r2 = 6.55f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 2) 1f else 0.30f)
                    arcRect.set(cx - r2, pivotY - r2, cx + r2, pivotY + r2)
                    canvas.drawArc(arcRect, -133f, 86f, false, arcPaint)

                    // Tier 3: outer arc
                    val r3 = 11.05f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 3) 1f else 0.30f)
                    arcRect.set(cx - r3, pivotY - r3, cx + r3, pivotY + r3)
                    canvas.drawArc(arcRect, -134f, 88f, false, arcPaint)
                }

                WifiIconStyle.IOS26 -> {
                    // Crisp iOS 26 flat-wedge fan with subtle butt/rounded edges (26x20)
                    val pivotY = 16.1f * sy
                    arcPaint.strokeCap = Paint.Cap.BUTT
                    arcPaint.strokeWidth = 2.30f * sy

                    // Tier 1: bottom wedge sector
                    fillPaint.color = applyAlpha(color, if (activeTiers >= 1) 1f else 0.30f)
                    val r1 = 3.55f * sy
                    arcRect.set(cx - r1, pivotY - r1, cx + r1, pivotY + r1)
                    canvas.drawArc(arcRect, -135f, 90f, true, fillPaint)

                    // Tier 2: middle band
                    val r2 = 6.75f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 2) 1f else 0.30f)
                    arcRect.set(cx - r2, pivotY - r2, cx + r2, pivotY + r2)
                    canvas.drawArc(arcRect, -135f, 90f, false, arcPaint)

                    // Tier 3: outer band
                    val r3 = 11.15f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 3) 1f else 0.30f)
                    arcRect.set(cx - r3, pivotY - r3, cx + r3, pivotY + r3)
                    canvas.drawArc(arcRect, -135f, 90f, false, arcPaint)
                }

                WifiIconStyle.HYPEROS3 -> {
                    // Full, bold HyperOS 3 rounded fan (20x20)
                    val pivotY = 15.8f * sy
                    arcPaint.strokeCap = Paint.Cap.ROUND
                    arcPaint.strokeWidth = 2.25f * sy

                    fillPaint.color = applyAlpha(color, if (activeTiers >= 1) 1f else 0.30f)
                    val r1 = 3.45f * sy
                    arcRect.set(cx - r1, pivotY - r1, cx + r1, pivotY + r1)
                    canvas.drawArc(arcRect, -134f, 88f, true, fillPaint)

                    val r2 = 6.35f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 2) 1f else 0.30f)
                    arcRect.set(cx - r2, pivotY - r2, cx + r2, pivotY + r2)
                    canvas.drawArc(arcRect, -132f, 84f, false, arcPaint)

                    val r3 = 10.45f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 3) 1f else 0.30f)
                    arcRect.set(cx - r3, pivotY - r3, cx + r3, pivotY + r3)
                    canvas.drawArc(arcRect, -132f, 84f, false, arcPaint)
                }

                else -> {
                    // HyperOS 2 classic slim arcs (20x20)
                    val pivotY = 15.7f * sy
                    arcPaint.strokeCap = Paint.Cap.ROUND
                    arcPaint.strokeWidth = 1.90f * sy

                    fillPaint.color = applyAlpha(color, if (activeTiers >= 1) 1f else 0.30f)
                    canvas.drawCircle(cx, 14.3f * sy, 1.55f * sy, fillPaint)

                    val r2 = 5.95f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 2) 1f else 0.30f)
                    arcRect.set(cx - r2, pivotY - r2, cx + r2, pivotY + r2)
                    canvas.drawArc(arcRect, -132f, 84f, false, arcPaint)

                    val r3 = 9.95f * sy
                    arcPaint.color = applyAlpha(color, if (activeTiers >= 3) 1f else 0.30f)
                    arcRect.set(cx - r3, pivotY - r3, cx + r3, pivotY + r3)
                    canvas.drawArc(arcRect, -133f, 86f, false, arcPaint)
                }
            }

            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            arcPaint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            arcPaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun applyAlpha(argb: Int, alphaFraction: Float): Int {
        val baseAlpha = Color.alpha(argb)
        val outAlpha = (baseAlpha * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(outAlpha, Color.red(argb), Color.green(argb), Color.blue(argb))
    }
}
