package com.eggfine.hypergo.hook.core.v164

import android.util.Base64
import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.hook.core.FusedLine
import com.eggfine.hypergo.hook.core.FusedMarks
import com.eggfine.hypergo.hook.core.FusedMiddle
import com.eggfine.hypergo.hook.core.FusedShape
import com.eggfine.hypergo.hook.core.FusedSlot
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.BACKGROUND_SCENE
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.BACKGROUND_SYSTEM
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.CARD_NONE
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.CARD_SOLID
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.CORNER_SYSTEM
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.EFFECT_BLEND
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.EFFECT_RISE
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.LAYOUT_BADGE
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.LAYOUT_CENTER
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.SPEED_RANGE
import com.eggfine.hypergo.hook.core.MyDeviceConfig.Companion.TITLE_SCALE_RANGE
import com.eggfine.hypergo.hook.core.SegmentTokens
import java.util.Locale
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/*
 * What HyperGO 1.6.4 reads and writes, copied from its tag v1.6.4-canary without the parts that only draw. Codes are passed
 * on to phones that still have it, so this must stay as it is.
 */

/** One piece of a custom text. Every value that is 0 or null keeps what the text view uses anyway. */
data class TextSegment(
    /** Plain text with tokens in braces, see [SegmentTokens]. */
    val text: String,
    val sizeSp: Float = 0f,
    val weight: Int = 0,
    val color: Int? = null,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    /** In em, like `TextView.letterSpacing`. */
    val letterSpacing: Float = 0f,
    val backgroundColor: Int? = null,
    val cornerDp: Float = DEFAULT_CORNER_DP,
    val paddingHDp: Float = DEFAULT_PADDING_H_DP,
    val paddingVDp: Float = DEFAULT_PADDING_V_DP,
    /** The next segment starts a new line. */
    val lineBreak: Boolean = false
) {
    companion object {
        const val DEFAULT_CORNER_DP = 4f
        const val DEFAULT_PADDING_H_DP = 3f
        const val DEFAULT_PADDING_V_DP = 0f
        val SIZE_RANGE = 5f..30f
        val WEIGHT_RANGE = 100..900
        val OFFSET_RANGE = -20f..20f
        val SPACING_RANGE = -0.2f..1f
        val CORNER_RANGE = 0f..20f
        val PADDING_RANGE = 0f..12f
    }
}

/** A custom text: its segments, and how several lines are put together. */
data class SegmentText(
    val segments: List<TextSegment>,
    /** 0 = start, 1 = center, 2 = end */
    val align: Int = 0,
    val lineSpacing: Float = 1f
) {
    val lineCount: Int get() = 1 + segments.dropLast(1).count { it.lineBreak }

    companion object {
        val LINE_SPACING_RANGE = 0.5f..2f
    }
}

data class SegmentError(
    /** Starts at 1. */
    val line: Int,
    val kind: Kind,
    val detail: String
) {
    enum class Kind { UNKNOWN_OPTION, INVALID_VALUE, INVALID_TOKEN }
}

data class SegmentParseResult(val text: SegmentText, val errors: List<SegmentError>)

/**
 * The text form of a [SegmentText]. It is what the settings store, what the code editor shows and
 * what users share, so it has to stay readable and compatible:
 *
 * ```
 * @ align=center line=0.8
 * {HH:mm} | size=15 weight=600 br
 * {EEEE} | size=9 color=#FF8800 y=-1 bg=#33FFFFFF radius=4 pad=3,1
 * ```
 *
 * One line per segment: the text, then ` | ` and its options. `br` starts a new line after it. The
 * optional first line starting with `@` applies to the whole text.
 */
object SegmentCodec {
    private const val SEPARATOR = " | "

    fun encode(text: SegmentText): String = buildString {
        val header = buildList {
            when (text.align) {
                1 -> add("align=center")
                2 -> add("align=end")
            }
            if (abs(text.lineSpacing - 1f) >= 0.005f) add("line=${number(text.lineSpacing)}")
        }
        if (header.isNotEmpty()) append("@ ").append(header.joinToString(" ")).append('\n')
        text.segments.forEachIndexed { index, segment ->
            if (index > 0) append('\n')
            append(encodeSegment(segment))
        }
    }

    private fun encodeSegment(s: TextSegment): String {
        val options = buildList {
            if (s.sizeSp > 0f) add("size=${number(s.sizeSp)}")
            if (s.weight > 0) add("weight=${s.weight}")
            s.color?.let { add("color=${color(it)}") }
            if (s.offsetXDp != 0f) add("x=${number(s.offsetXDp)}")
            if (s.offsetYDp != 0f) add("y=${number(s.offsetYDp)}")
            if (s.letterSpacing != 0f) add("space=${number(s.letterSpacing)}")
            s.backgroundColor?.let {
                add("bg=${color(it)}")
                add("radius=${number(s.cornerDp)}")
                add("pad=${number(s.paddingHDp)},${number(s.paddingVDp)}")
            }
            if (s.lineBreak) add("br")
        }
        val body = s.text.replace("\n", " ")
        // Text that could be mistaken for a header, options or an empty line keeps its separator.
        val ambiguous = body.startsWith("@") || body.contains(SEPARATOR) || body != body.trim() || body.isEmpty()
        return if (options.isEmpty() && !ambiguous) body else body + SEPARATOR + options.joinToString(" ")
    }

    fun decode(code: String): SegmentParseResult {
        val errors = mutableListOf<SegmentError>()
        val segments = mutableListOf<TextSegment>()
        var align = 0
        var lineSpacing = 1f

        code.replace("\r\n", "\n").split('\n').forEachIndexed { index, raw ->
            val line = index + 1
            if (raw.isBlank()) return@forEachIndexed
            val cut = raw.lastIndexOf(SEPARATOR).takeIf { it >= 0 }
                ?: raw.length.minus(2).takeIf { raw.endsWith(" |") }
            if (cut == null && raw.startsWith("@")) {
                for (option in options(raw.drop(1))) {
                    val (key, value) = split(option)
                    when (key) {
                        "align" -> align = when (value) {
                            "start", "left" -> 0
                            "center" -> 1
                            "end", "right" -> 2
                            else -> align.also { errors += SegmentError(line, SegmentError.Kind.INVALID_VALUE, option) }
                        }
                        "line" -> float(value, SegmentText.LINE_SPACING_RANGE)?.let { lineSpacing = it }
                            ?: run { errors += SegmentError(line, SegmentError.Kind.INVALID_VALUE, option) }
                        else -> errors += SegmentError(line, SegmentError.Kind.UNKNOWN_OPTION, option)
                    }
                }
                return@forEachIndexed
            }

            val text = if (cut != null) raw.substring(0, cut) else raw
            SegmentTokens.invalidTokens(text).forEach {
                errors += SegmentError(line, SegmentError.Kind.INVALID_TOKEN, "{$it}")
            }
            var segment = TextSegment(text)
            if (cut != null) {
                for (option in options(raw.substring(cut).trimStart().removePrefix("|"))) {
                    val (key, value) = split(option)
                    val next = applyOption(segment, key, value)
                    when {
                        next != null -> segment = next
                        key in OPTION_KEYS -> errors += SegmentError(line, SegmentError.Kind.INVALID_VALUE, option)
                        else -> errors += SegmentError(line, SegmentError.Kind.UNKNOWN_OPTION, option)
                    }
                }
            }
            segments += segment
        }
        return SegmentParseResult(SegmentText(segments, align, lineSpacing), errors)
    }

    private val OPTION_KEYS = setOf("size", "weight", "color", "x", "y", "space", "bg", "radius", "pad", "br")

    private fun applyOption(s: TextSegment, key: String, value: String): TextSegment? = when (key) {
        "size" -> float(value, TextSegment.SIZE_RANGE)?.let { s.copy(sizeSp = it) }
        "weight" -> value.toIntOrNull()?.takeIf { it in TextSegment.WEIGHT_RANGE }?.let { s.copy(weight = it) }
        "color" -> parseColor(value)?.let { s.copy(color = it) }
        "x" -> float(value, TextSegment.OFFSET_RANGE)?.let { s.copy(offsetXDp = it) }
        "y" -> float(value, TextSegment.OFFSET_RANGE)?.let { s.copy(offsetYDp = it) }
        "space" -> float(value, TextSegment.SPACING_RANGE)?.let { s.copy(letterSpacing = it) }
        "bg" -> parseColor(value)?.let { s.copy(backgroundColor = it) }
        "radius" -> float(value, TextSegment.CORNER_RANGE)?.let { s.copy(cornerDp = it) }
        "pad" -> {
            val parts = value.split(',').map { float(it, TextSegment.PADDING_RANGE) }
            val h = parts.getOrNull(0)
            val v = if (parts.size == 1) 0f else parts.getOrNull(1)
            if (h != null && v != null && parts.size <= 2) s.copy(paddingHDp = h, paddingVDp = v) else null
        }
        "br" -> if (value.isEmpty()) s.copy(lineBreak = true) else null
        else -> null
    }

    private fun options(text: String): List<String> = text.trim().split(' ').filter { it.isNotBlank() }

    private fun split(option: String): Pair<String, String> =
        option.substringBefore('=').lowercase(Locale.ROOT) to option.substringAfter('=', "")

    private fun float(value: String, range: ClosedFloatingPointRange<Float>): Float? =
        value.trim().toFloatOrNull()?.takeIf { it in range }

    /** `#RRGGBB` or `#AARRGGBB`. */
    fun parseColor(value: String): Int? {
        val hex = value.removePrefix("#")
        if (hex.length != 6 && hex.length != 8) return null
        val number = hex.toLongOrNull(16) ?: return null
        return (if (hex.length == 6) number or 0xFF000000 else number).toInt()
    }

    private fun color(value: Int): String =
        if (value ushr 24 == 0xFF) "#%06X".format(Locale.ROOT, value and 0xFFFFFF) else "#%08X".format(Locale.ROOT, value)

    private fun number(value: Float): String {
        val rounded = Math.round(value * 100f) / 100f
        return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
    }
}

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
    /** Percent of opacity of whatever is not reached. */
    val dim: Int = 30
) {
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

/** `MyDeviceConfig.lookFrom`, which reads what the "My device" page looks like. */
object MyDeviceLook {
        /** [base] with the look that [json] describes; `null` when that is not one. */
        fun lookFrom(json: String, base: MyDeviceConfig): MyDeviceConfig? = try {
            val look = JSONObject(json)
            fun number(key: String, default: Float, range: ClosedFloatingPointRange<Float>) =
                look.optDouble(key, default.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(range) ?: default
            fun color(key: String, default: Int) = look.optString(key).takeIf { it.length == 6 }?.toIntOrNull(16) ?: default
            val usual = LightShape()
            val shape = look.optJSONArray("shape")
            fun part(index: Int, default: Float, range: ClosedFloatingPointRange<Float>) =
                shape?.optDouble(index, default.toDouble())?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(range) ?: default
            val colors = look.optJSONArray("colors")
            base.copy(
                titleScale = number("scale", base.titleScale, TITLE_SCALE_RANGE),
                titleWeight = look.optInt("weight", base.titleWeight).coerceIn(100, 900),
                titleEffect = look.optInt("effect", base.titleEffect).coerceIn(EFFECT_BLEND, EFFECT_RISE),
                titleLayout = look.optInt("layout", base.titleLayout).coerceIn(LAYOUT_CENTER, LAYOUT_BADGE),
                titleTwoLines = look.optBoolean("lines", base.titleTwoLines),
                titleColorStart = color("start", base.titleColorStart),
                titleColorEnd = color("end", base.titleColorEnd),
                backgroundMode = look.optInt("background", base.backgroundMode).coerceIn(BACKGROUND_SYSTEM, BACKGROUND_SCENE),
                scene = DeviceScene.entries.firstOrNull { it.name == look.optString("scene") } ?: base.scene,
                sceneShape = LightShape(
                    bend = part(0, usual.bend, LightShape.BEND),
                    slope = part(1, usual.slope, LightShape.SLOPE),
                    height = part(2, usual.height, LightShape.HEIGHT),
                    gap = part(3, usual.gap, LightShape.GAP),
                    folds = part(4, usual.folds, LightShape.FOLDS),
                    foldDepth = part(5, usual.foldDepth, LightShape.FOLD_DEPTH)
                ),
                backgroundColors = colors?.let { list -> (0 until list.length()).mapNotNull { list.optString(it).toIntOrNull(16) } }
                    ?.takeIf { it.size == 4 } ?: base.backgroundColors,
                backgroundSpeed = number("speed", base.backgroundSpeed, SPEED_RANGE),
                cardStyle = look.optInt("card", base.cardStyle).coerceIn(CARD_SOLID, CARD_NONE),
                tiles = look.optBoolean("tiles", base.tiles),
                cardOpacity = look.optInt("opacity", base.cardOpacity).coerceIn(0, 100),
                cardCorner = look.optInt("corner", base.cardCorner).coerceIn(CORNER_SYSTEM, 40)
            )
        } catch (_: JSONException) {
            null
        }
}
