package com.eggfine.hypergo.hook.core

import java.util.Locale
import kotlin.math.abs

/** One piece of a custom text. Every value that is 0 or null keeps what the text view uses anyway. */
data class TextSegment(
    /** Plain text with tokens in braces, see [SegmentTokens]. */
    val text: String,
    val sizeSp: Float = 0f,
    val weight: Int = 0,
    val color: Int? = null,
    /** Used instead of [color] on a light background; `null` for the same everywhere. */
    val colorOnLight: Int? = null,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    /** In em, like `TextView.letterSpacing`. */
    val letterSpacing: Float = 0f,
    val backgroundColor: Int? = null,
    /** Like [colorOnLight], for [backgroundColor]. */
    val backgroundOnLight: Int? = null,
    val cornerDp: Float = DEFAULT_CORNER_DP,
    val paddingHDp: Float = DEFAULT_PADDING_H_DP,
    val paddingVDp: Float = DEFAULT_PADDING_V_DP,
    /** The next segment starts a new line. */
    val lineBreak: Boolean = false
) {
    val hasColorsOnLight: Boolean get() = colorOnLight != null || backgroundOnLight != null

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

    val hasColorsOnLight: Boolean get() = segments.any { it.hasColorsOnLight }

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
 * {lunar} | color=#222222 color=#FFFFFF
 * ```
 *
 * One line per segment: the text, then ` | ` and its options. `br` starts a new line after it. The
 * optional first line starting with `@` applies to the whole text.
 *
 * `color` and `bg` may be there twice: the first is for light backgrounds, the second for all others.
 * Versions up to 1.6.4 take the last one without a complaint, while an option they do not know is an
 * error in their code editor.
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
            s.color?.let { usual ->
                s.colorOnLight?.let { add("color=${color(it)}") }
                add("color=${color(usual)}")
            }
            if (s.offsetXDp != 0f) add("x=${number(s.offsetXDp)}")
            if (s.offsetYDp != 0f) add("y=${number(s.offsetYDp)}")
            if (s.letterSpacing != 0f) add("space=${number(s.letterSpacing)}")
            s.backgroundColor?.let { usual ->
                s.backgroundOnLight?.let { add("bg=${color(it)}") }
                add("bg=${color(usual)}")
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

            val text = SegmentTokens.withoutNesting(if (cut != null) raw.substring(0, cut) else raw)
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
        "color" -> parseColor(value)?.let { s.copy(color = it, colorOnLight = s.color) }
        "x" -> float(value, TextSegment.OFFSET_RANGE)?.let { s.copy(offsetXDp = it) }
        "y" -> float(value, TextSegment.OFFSET_RANGE)?.let { s.copy(offsetYDp = it) }
        "space" -> float(value, TextSegment.SPACING_RANGE)?.let { s.copy(letterSpacing = it) }
        "bg" -> parseColor(value)?.let { s.copy(backgroundColor = it, backgroundOnLight = s.backgroundColor) }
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
