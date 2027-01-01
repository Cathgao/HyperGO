package com.eggfine.hypergo.hook.core

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import java.util.Locale
import org.json.JSONException
import org.json.JSONObject

enum class FusedShape { PILL, RING, SQUARE, DOUBLE }

/** How the four steps of a signal are drawn. */
enum class FusedMarks { DOT, DASH, BARS }

/** What a line around the icon shows. */
enum class FusedLine { BATTERY, SIGNAL, WIFI, NONE }

/** What the gap at the top or bottom shows; without anything the line is closed there. */
enum class FusedSlot { SIM1, SIM2, BOTH, LEVEL, TYPE, NONE }

enum class FusedMiddle { WIFI, WIFI_LEVEL, LEVEL, TYPE, BOLT, NONE }

/** One icon for battery, Wi-Fi and mobile signal. Sizes are percentages of its height unless noted. */
data class FusedIconStyle(
    val shape: FusedShape = FusedShape.PILL,
    /** Of the usual height. */
    val size: Int = 100,
    val stroke: Int = 10,
    /** Width of the pill. */
    val length: Int = 185,
    val marks: FusedMarks = FusedMarks.DOT,
    /** Of the usual width. */
    val gap: Int = 100,
    /** Of the Wi-Fi sign in the middle, relative to its usual size. */
    val wifiSize: Int = 100,
    /** Of "5G" and the like, wherever it stands, relative to its usual size. */
    val typeSize: Int = 100,
    val edge: FusedLine = FusedLine.BATTERY,
    /** Only with [FusedShape.DOUBLE]. */
    val inner: FusedLine = FusedLine.NONE,
    val top: FusedSlot = FusedSlot.SIM1,
    val middle: FusedMiddle = FusedMiddle.WIFI_LEVEL,
    val bottom: FusedSlot = FusedSlot.SIM2,
    /** Colours of the edge; `null` follows the status bar. */
    val color: Int? = null,
    val lowColor: Int? = 0xFF453A,
    val chargingColor: Int? = 0x30D158,
    val saverColor: Int? = 0xFFB03A,
    val performanceColor: Int? = null,
    /** Used instead of the colours above on a light background; `null` for the same everywhere. */
    val colorOnLight: Int? = null,
    val lowOnLight: Int? = null,
    val chargingOnLight: Int? = null,
    val saverOnLight: Int? = null,
    val performanceOnLight: Int? = null,
    /** Percent of opacity of whatever is not reached. */
    val dim: Int = 30
) {
    /** Width of the icon for a height of 1. */
    val aspect: Float get() = if (shape == FusedShape.PILL) length / 100f else 1f

    val hasWifiSign: Boolean get() = middle == FusedMiddle.WIFI || middle == FusedMiddle.WIFI_LEVEL

    /** In the middle it takes the place of the Wi-Fi sign while there is no Wi-Fi. */
    val showsType: Boolean get() = hasWifiSign || middle == FusedMiddle.TYPE || top == FusedSlot.TYPE || bottom == FusedSlot.TYPE

    val showsWifi: Boolean
        get() = hasWifiSign || edge == FusedLine.WIFI ||
            (shape == FusedShape.DOUBLE && inner == FusedLine.WIFI)

    val showsSignal: Boolean
        get() = listOf(top, bottom).any { it == FusedSlot.SIM1 || it == FusedSlot.SIM2 || it == FusedSlot.BOTH } ||
            edge == FusedLine.SIGNAL || (shape == FusedShape.DOUBLE && inner == FusedLine.SIGNAL)

    val hasColorsOnLight: Boolean
        get() = listOf(colorOnLight, lowOnLight, chargingOnLight, saverOnLight, performanceOnLight).any { it != null }

    /**
     * Keep charging and battery warnings visible when more than one mode is active.
     *
     * @param light how light the background is, see [colorOn]
     */
    internal fun edgeColor(state: FusedIconState, ink: Int, light: Float = 0f): Int {
        val (rgb, onLight) = when {
            state.isCharging && chargingColor != null -> chargingColor to chargingOnLight
            state.level <= 20 && lowColor != null -> lowColor to lowOnLight
            state.isSaving && saverColor != null -> saverColor to saverOnLight
            state.isPerformanceMode && performanceColor != null -> performanceColor to performanceOnLight
            else -> color to colorOnLight
        }
        return rgb?.let { colorOn(light, it, onLight) or 0xFF000000.toInt() } ?: ink
    }

    fun encode(): String = JSONObject().apply {
        put("shape", shape.name)
        put("size", size)
        put("stroke", stroke)
        put("length", length)
        put("marks", marks.name)
        put("gap", gap)
        put("wifiSize", wifiSize)
        put("typeSize", typeSize)
        put("edge", edge.name)
        put("inner", inner.name)
        put("top", top.name)
        put("middle", middle.name)
        put("bottom", bottom.name)
        put("color", hex(color))
        put("low", hex(lowColor))
        put("charging", hex(chargingColor))
        put("saver", hex(saverColor))
        put("performance", hex(performanceColor))
        // Older versions leave these out, so only what is used is there.
        colorOnLight?.let { put("colorOnLight", hex(it)) }
        lowOnLight?.let { put("lowOnLight", hex(it)) }
        chargingOnLight?.let { put("chargingOnLight", hex(it)) }
        saverOnLight?.let { put("saverOnLight", hex(it)) }
        performanceOnLight?.let { put("performanceOnLight", hex(it)) }
        put("dim", dim)
    }.toString()

    companion object {
        private const val PREFIX = "HyperGO-Icon:"
        val SIZE = 60..130
        val STROKE = 5..18
        val LENGTH = 130..240
        val GAP = 70..140

        /** At the upper end the sign in a ring just does not touch it. */
        val WIFI_SIZE = 60..140
        val TYPE_SIZE = 60..140
        val DIM = 0..60

        /** Heights in dp at 100 %. */
        const val HEIGHT_DP = 23f
        const val TWO_ROW_HEIGHT_DP = 38f

        fun decode(code: String): FusedIconStyle = parse(code) ?: FusedIconStyle()

        /** The style in [text], which may have other words around the code. */
        fun parseShared(text: String): FusedIconStyle? {
            val code = text.substringAfter(PREFIX, "").takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
            if (code.isEmpty()) return null
            return try {
                parse(String(Base64.decode(code, Base64.URL_SAFE)))
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private fun parse(code: String): FusedIconStyle? = try {
            val json = JSONObject(code)
            val usual = FusedIconStyle()
            fun number(key: String, default: Int, range: IntRange) = json.optInt(key, default).coerceIn(range)
            fun color(key: String, default: Int?) =
                if (json.has(key)) json.optString(key).takeIf { it.length == 6 }?.toIntOrNull(16) else default
            FusedIconStyle(
                shape = json.pick("shape", usual.shape),
                size = number("size", usual.size, SIZE),
                stroke = number("stroke", usual.stroke, STROKE),
                length = number("length", usual.length, LENGTH),
                marks = json.pick("marks", usual.marks),
                gap = number("gap", usual.gap, GAP),
                wifiSize = number("wifiSize", usual.wifiSize, WIFI_SIZE),
                typeSize = number("typeSize", usual.typeSize, TYPE_SIZE),
                edge = json.pick("edge", usual.edge),
                inner = json.pick("inner", usual.inner),
                top = json.pick("top", usual.top),
                middle = json.pick("middle", usual.middle),
                bottom = json.pick("bottom", usual.bottom),
                color = color("color", usual.color),
                lowColor = color("low", usual.lowColor),
                chargingColor = color("charging", usual.chargingColor),
                saverColor = color("saver", usual.saverColor),
                performanceColor = color("performance", usual.performanceColor),
                colorOnLight = color("colorOnLight", null),
                lowOnLight = color("lowOnLight", null),
                chargingOnLight = color("chargingOnLight", null),
                saverOnLight = color("saverOnLight", null),
                performanceOnLight = color("performanceOnLight", null),
                dim = number("dim", usual.dim, DIM)
            )
        } catch (_: JSONException) {
            null
        }

        private inline fun <reified T : Enum<T>> JSONObject.pick(key: String, default: T): T =
            enumValues<T>().firstOrNull { it.name == optString(key) } ?: default

        private fun hex(rgb: Int?) = rgb?.let { "%06X".format(Locale.ROOT, it and 0xFFFFFF) }.orEmpty()
    }
}

/** Styles to start from. */
enum class FusedIconPreset(val style: FusedIconStyle) {
    PILL(FusedIconStyle()),
    RING(
        FusedIconStyle(
            shape = FusedShape.RING, stroke = 9,
            top = FusedSlot.LEVEL, middle = FusedMiddle.WIFI, bottom = FusedSlot.BOTH
        )
    ),
    DOUBLE(
        FusedIconStyle(
            shape = FusedShape.DOUBLE, stroke = 8, inner = FusedLine.SIGNAL,
            top = FusedSlot.NONE, middle = FusedMiddle.LEVEL, bottom = FusedSlot.NONE
        )
    ),
    SQUARE(FusedIconStyle(shape = FusedShape.SQUARE, stroke = 9, marks = FusedMarks.DASH, middle = FusedMiddle.LEVEL)),
    COLOR(
        FusedIconStyle(
            shape = FusedShape.RING, stroke = 12, color = 0xFF7A45,
            top = FusedSlot.NONE, middle = FusedMiddle.WIFI, bottom = FusedSlot.SIM1
        )
    ),
    MINIMAL(
        FusedIconStyle(
            stroke = 8, length = 170,
            top = FusedSlot.NONE, middle = FusedMiddle.LEVEL, bottom = FusedSlot.NONE
        )
    )
}

/** What the icon has to show. Signal and Wi-Fi go from 0 to 4 and are `null` without a SIM or a connection. */
data class FusedIconState(
    val level: Int = 100,
    val isCharging: Boolean = false,
    val isSaving: Boolean = false,
    val isPerformanceMode: Boolean = false,
    val sim1: Int? = null,
    val sim2: Int? = null,
    /** Of the SIM that is used for data. */
    val dataSignal: Int? = null,
    val wifi: Int? = null,
    /** "5G" and the like. */
    val networkType: String = "",
    val fiveGa: FiveGaStyle = FiveGaStyle()
)

/** Draws the icon; the app and System UI use the same. Not thread-safe. */
class FusedIconPainter {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, 700, false)
    }
    private val outline = Path()
    private val measure = PathMeasure()
    private var outlineKey: Any? = null
    private val part = Path()
    private val digitBounds = Rect()
    private val box = RectF()

    var typeface: Typeface?
        get() = text.typeface
        set(value) {
            if (value != null && text.typeface !== value) text.typeface = value
        }

    /**
     * @param flow how far the light that runs along the edge while charging has come, or below 0 for none
     * @param light how light the background is, see [colorOn]
     */
    fun draw(
        canvas: Canvas, centerX: Float, centerY: Float, height: Float, style: FusedIconStyle, state: FusedIconState, ink: Int,
        flow: Float = -1f, light: Float = 0f
    ) {
        val count = canvas.save()
        canvas.translate(centerX, centerY)
        Drawing(canvas, height, style, state, ink, light).run {
            edge(flow)
            slot(top, isTop = true)
            slot(bottom, isTop = false)
            middle()
        }
        canvas.restoreToCount(count)
    }

    private inner class Drawing(
        val canvas: Canvas,
        val h: Float,
        val style: FusedIconStyle,
        val state: FusedIconState,
        val ink: Int,
        val light: Float
    ) {
        val stroke = h * style.stroke / 100f
        val sims = listOfNotNull(state.sim1, state.sim2)
        val top = shown(style.top)
        val bottom = shown(style.bottom)

        /** A SIM that is not there takes no space; the only one is shown wherever there is a place for one. */
        fun shown(slot: FusedSlot): FusedSlot = when (slot) {
            FusedSlot.SIM1 -> if (sims.isEmpty()) FusedSlot.NONE else slot
            FusedSlot.SIM2 -> if (sims.size < 2 && (sims.isEmpty() || otherShowsSim(slot))) FusedSlot.NONE else slot
            FusedSlot.BOTH -> if (sims.isEmpty()) FusedSlot.NONE else if (sims.size == 1) FusedSlot.SIM1 else slot
            FusedSlot.TYPE -> if (state.networkType.isBlank()) FusedSlot.NONE else slot
            else -> slot
        }

        private fun otherShowsSim(slot: FusedSlot): Boolean {
            val other = if (style.bottom == slot) style.top else style.bottom
            return other == FusedSlot.SIM1 || other == FusedSlot.BOTH
        }

        fun levelOf(slot: FusedSlot): Int = if (slot == FusedSlot.SIM2) sims.last() else sims.first()

        fun faded(color: Int): Int = withAlpha(color, style.dim / 100f)

        fun edge(flow: Float) {
            if (style.edge == FusedLine.NONE) return
            prepareOutline()
            val length = measure.length
            val cap = stroke / 2f
            val topGap = gapOf(top)
            val bottomGap = gapOf(bottom)
            // From the gap below, over the left side and the top, down to the other end of the gap.
            val half = length / 2f
            val from = half + bottomGap / 2f + if (bottomGap > 0f) cap else 0f
            val to = half - bottomGap / 2f - if (bottomGap > 0f) cap else 0f
            val parts = if (topGap > 0f) {
                listOf(from to length - topGap / 2f - cap, topGap / 2f + cap to to)
            } else {
                listOf(from to length + to)
            }.filter { it.second > it.first }
            val total = parts.sumOf { (it.second - it.first).toDouble() }.toFloat()

            val color = style.edgeColor(state, ink, light)
            line.strokeWidth = stroke
            var left = total * fractionOf(style.edge)
            for ((start, end) in parts) {
                val size = end - start
                val reached = left.coerceIn(0f, size)
                if (reached < size) stroke(start + reached, end, faded(color))
                if (reached > 0f) stroke(start, start + reached, color)
                left -= size
            }
            if (flow >= 0f && state.isCharging) {
                var at = flow * total
                for ((start, end) in parts) {
                    if (at in 0f..(end - start)) stroke(start + at, minOf(end, start + at + h * 0.16f), 0x8CFFFFFF.toInt())
                    at -= end - start
                }
            }
        }

        /** Distances run clockwise from the middle of the top and may go past the end. */
        fun stroke(from: Float, to: Float, color: Int) {
            val length = measure.length
            part.rewind()
            when {
                from >= length -> measure.getSegment(from - length, to - length, part, true)
                to <= length -> measure.getSegment(from, to, part, true)
                else -> {
                    measure.getSegment(from, length, part, true)
                    measure.getSegment(0f, to - length, part, false)
                }
            }
            line.color = color
            canvas.drawPath(part, line)
        }

        fun fractionOf(what: FusedLine): Float = when (what) {
            FusedLine.BATTERY -> state.level / 100f
            FusedLine.SIGNAL -> (state.dataSignal ?: sims.firstOrNull() ?: 0) / 4f
            FusedLine.WIFI -> (state.wifi ?: 0) / 4f
            FusedLine.NONE -> 0f
        }.coerceIn(0f, 1f)

        fun gapOf(slot: FusedSlot): Float = when (slot) {
            FusedSlot.NONE -> 0f
            FusedSlot.LEVEL -> widthOf(state.level.toString(), h * SLOT_TEXT) + stroke * 1.2f
            FusedSlot.TYPE -> widthOf(state.networkType, typeSize(h * SLOT_TEXT)) + stroke * 1.2f
            else -> stroke * (MARK_STEP * 3f + 2.1f)
        } * style.gap / 100f

        fun slot(slot: FusedSlot, isTop: Boolean) {
            val y = (h / 2f - stroke / 2f) * if (isTop) -1f else 1f
            when (slot) {
                FusedSlot.NONE -> Unit
                FusedSlot.LEVEL -> label(state.level.toString(), 0f, y, h * SLOT_TEXT)
                FusedSlot.TYPE -> {
                    // A larger one grows inwards: outside of the edge there is no room.
                    val size = typeSize(h * SLOT_TEXT)
                    val inwards = (size - h * SLOT_TEXT).coerceAtLeast(0f) * DIGIT_HEIGHT / 2f
                    label(state.networkType, 0f, if (isTop) y + inwards else y - inwards, size)
                }
                FusedSlot.BOTH -> {
                    // The second one keeps to the edge, the first is on the inside of it.
                    marks(sims.first(), if (isTop) y else y - stroke * 1.5f)
                    marks(sims.last(), if (isTop) y + stroke * 1.5f else y)
                }
                else -> marks(levelOf(slot), y)
            }
        }

        fun marks(level: Int, y: Float) {
            for (i in 0 until 4) {
                fill.color = if (i < level) ink else faded(ink)
                val x = (i - 1.5f) * stroke * MARK_STEP
                when (style.marks) {
                    FusedMarks.DOT -> canvas.drawCircle(x, y, stroke * 0.52f, fill)
                    FusedMarks.DASH -> {
                        box.set(x - stroke * 0.6f, y - stroke * 0.3f, x + stroke * 0.6f, y + stroke * 0.3f)
                        canvas.drawRoundRect(box, stroke * 0.3f, stroke * 0.3f, fill)
                    }
                    FusedMarks.BARS -> {
                        val bottom = y + stroke * 0.85f
                        box.set(x - stroke * 0.4f, bottom - stroke * (0.7f + i * 0.35f), x + stroke * 0.4f, bottom)
                        canvas.drawRoundRect(box, stroke * 0.3f, stroke * 0.3f, fill)
                    }
                }
            }
        }

        fun middle() {
            var room = h / 2f - stroke
            if (style.shape == FusedShape.DOUBLE && style.inner != FusedLine.NONE) {
                val radius = h / 2f - stroke * 2.1f
                line.strokeWidth = stroke * 0.8f
                val reached = Math.round(fractionOf(style.inner) * 4f)
                box.set(-radius, -radius, radius, radius)
                for (i in 0 until 4) {
                    line.color = if (i < reached) ink else faded(ink)
                    canvas.drawArc(box, i * 90f - 90f + INNER_GAP, 90f - INNER_GAP * 2f, false, line)
                }
                room = radius - stroke
            }
            // Sizes below are for a room of 0.4 of the height.
            val k = room / 0.4f
            val y = (if (top == FusedSlot.BOTH) stroke * 0.55f else 0f) - if (bottom == FusedSlot.BOTH) stroke * 0.55f else 0f
            val level = state.level.toString()
            val type = state.networkType
            val alone = 0.5f * k * if (style.shape == FusedShape.PILL) 1.12f else 1f
            when (style.middle) {
                // As high as the sign.
                FusedMiddle.WIFI -> if (state.wifi != null) fan(0f, y, wifiRadius(0.33f * k)) else label(type, 0f, y, typeSize(0.47f * k), room * 1.7f)
                FusedMiddle.LEVEL -> label(level, 0f, y, alone, widest(room))
                FusedMiddle.TYPE -> label(type, 0f, y, typeSize(alone), widest(room))
                FusedMiddle.WIFI_LEVEL -> both(level, type, y, k, widest(room))
                FusedMiddle.BOLT -> bolt(y, k)
                FusedMiddle.NONE -> if (state.isCharging) bolt(y, k)
            }
        }

        fun wifiRadius(usual: Float): Float = usual * style.wifiSize / 100f

        fun typeSize(usual: Float): Float = usual * style.typeSize / 100f

        /** How wide a text may be without touching the edge. */
        fun widest(room: Float): Float = h * style.aspect - stroke * 2f - (h / 2f - room - stroke) * 2f - h * 0.14f

        fun both(level: String, type: String, y: Float, k: Float, widest: Float) {
            val size = 0.46f * k
            var numberWidth = widthOf(level, size)
            // Both signs are as high as the number.
            val radius = wifiRadius(0.31f * k)
            val typeSize = typeSize(size)
            var signWidth = when {
                state.wifi != null -> radius * FAN_WIDTH
                type.isNotBlank() -> widthOf(type, typeSize)
                else -> 0f
            }
            // Two texts need more between them, or they read as one.
            var space = if (signWidth <= 0f) 0f else if (state.wifi != null) 0.09f * k else 0.14f * k
            // Letters reach higher at the ends than the Wi-Fi sign does, where the edge is round.
            val room = if (state.wifi != null) widest else widest * 0.95f
            val fit = minOf(1f, room / (numberWidth + signWidth + space))
            numberWidth *= fit
            signWidth *= fit
            space *= fit
            val start = -(numberWidth + signWidth + space) / 2f
            if (state.wifi != null) {
                fan(start + signWidth / 2f, y, radius * fit)
            } else if (signWidth > 0f) {
                label(type, start + signWidth / 2f, y, typeSize * fit)
            }
            label(level, start + signWidth + space + numberWidth / 2f, y, size * fit)
        }

        fun fan(x: Float, y: Float, radius: Float) {
            val wifi = state.wifi ?: return
            val bottom = y + radius * FAN_HEIGHT / 2f
            line.strokeWidth = radius * 0.2f
            for ((step, size) in FAN) {
                line.color = if (wifi >= step) ink else faded(ink)
                box.set(x - radius * size, bottom - radius * size, x + radius * size, bottom + radius * size)
                canvas.drawArc(box, -135f, 90f, false, line)
            }
            fill.color = if (wifi >= 1) ink else faded(ink)
            box.set(x - radius * 0.3f, bottom - radius * 0.3f, x + radius * 0.3f, bottom + radius * 0.3f)
            canvas.drawArc(box, -135f, 90f, true, fill)
        }

        fun bolt(y: Float, k: Float) {
            part.rewind()
            BOLT.forEachIndexed { i, (px, py) ->
                if (i == 0) part.moveTo(px * k, y + py * k) else part.lineTo(px * k, y + py * k)
            }
            part.close()
            fill.color = ink
            canvas.drawPath(part, fill)
        }

        fun label(value: String, x: Float, y: Float, size: Float, widest: Float = Float.MAX_VALUE) {
            if (value.isBlank()) return
            text.color = ink
            text.textSize = size
            val width = state.fiveGa.measure(value, text)
            if (width > widest) text.textSize = size * widest / width
            text.getTextBounds("0", 0, 1, digitBounds)
            state.fiveGa.draw(canvas, value, x, y + digitBounds.height() / 2f, text)
        }

        fun widthOf(value: String, size: Float): Float {
            text.textSize = size
            return state.fiveGa.measure(value, text)
        }

        fun prepareOutline() {
            val key = listOf(style.shape, style.stroke, style.length, h)
            if (key == outlineKey) return
            outlineKey = key
            val x = h * style.aspect / 2f - stroke / 2f
            val y = h / 2f - stroke / 2f
            val corner = h * (if (style.shape == FusedShape.SQUARE) 0.3f else 0.5f) - stroke / 2f
            val d = corner * 2f
            outline.rewind()
            outline.moveTo(0f, -y)
            outline.lineTo(x - corner, -y)
            outline.arcTo(x - d, -y, x, -y + d, -90f, 90f, false)
            outline.lineTo(x, y - corner)
            outline.arcTo(x - d, y - d, x, y, 0f, 90f, false)
            outline.lineTo(-x + corner, y)
            outline.arcTo(-x, y - d, -x + d, y, 90f, 90f, false)
            outline.lineTo(-x, -y + corner)
            outline.arcTo(-x, -y, -x + d, -y + d, 180f, 90f, false)
            outline.close()
            measure.setPath(outline, false)
        }
    }

    private companion object {
        const val MARK_STEP = 1.55f
        const val SLOT_TEXT = 0.25f

        /** Of the text size, in the usual fonts. */
        const val DIGIT_HEIGHT = 0.71f

        /** Degrees left free at both ends of a quarter of the inner ring. */
        const val INNER_GAP = 14f
        val FAN = listOf(3 to 0.95f, 2 to 0.58f)

        /** Of the whole Wi-Fi sign with the ends of its lines, for a radius of 1. */
        const val FAN_WIDTH = 1.54f
        const val FAN_HEIGHT = 1.05f
        val BOLT = listOf(0.06f to -0.2f, -0.12f to 0.04f, 0f to 0.04f, -0.05f to 0.2f, 0.13f to -0.05f, 0.01f to -0.05f)

        fun withAlpha(color: Int, part: Float): Int =
            (color and 0xFFFFFF) or (((color ushr 24) * part).toInt().coerceIn(0, 255) shl 24)
    }
}
