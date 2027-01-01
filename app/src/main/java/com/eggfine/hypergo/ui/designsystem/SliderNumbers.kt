package com.eggfine.hypergo.ui.designsystem

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The numbers of one slider. Its row, the input box, the range hint and OK all go through here, so they always agree.
 * [step] counts in stored values, [scale] turns those into the shown ones: 0.85 is shown as 85.
 * A [default] below [range] is no place on the slider. It means that the system decides.
 */
internal class SliderNumbers(
    private val range: ClosedFloatingPointRange<Float>,
    step: Float,
    private val scale: Float = 1f,
    private val default: Float? = null,
    private val unit: String = ""
) {
    // Through its text, since 0.05f as a double is not 0.05.
    private val step = step.toString().toDouble()
    // A default just off the first value is only a rounded one.
    private val unset = default?.takeIf { it <= range.start - step }
    private val decimals = generateSequence(1.0) { it * 10 }.map { this.step * scale * it }
        .take(MAX_DECIMALS).indexOfFirst { abs(it - Math.rint(it)) < 1e-6 }.let { if (it < 0) MAX_DECIMALS else it }

    fun isUnset(value: Float): Boolean = unset != null && value < range.start

    fun isDefault(value: Float): Boolean = default != null && isUnset(value) == isUnset(default) && text(value) == text(default)

    /** The stored value as far as the slider can show it. */
    fun place(value: Float): Float = if (isUnset(value)) unset!! else value.coerceIn(range)

    /** The nearest step. */
    fun snap(value: Float): Float =
        if (isUnset(value)) unset!! else ((value / step).roundToInt() * step).toFloat().coerceIn(range)

    /** The number as the row shows it, empty while the system decides. */
    fun text(value: Float): String = if (isUnset(value)) "" else shown(snap(value))

    /** As it is written in a list: 100%, 13.5 sp. */
    fun withUnit(value: Float): String = text(value) + if (unit.isEmpty() || unit in CLOSE_UNITS) unit else " $unit"

    fun rangeText(): String = "${shown(range.start)} ~ ${shown(range.endInclusive)}"

    /** What OK stores for a typed text, or null if that is no number. */
    fun enter(text: String): Float? {
        val value = (read(text) ?: return null) / scale
        return if (value == unset) value else snap(value.coerceIn(range))
    }

    /** The value after OK. An untouched [text] keeps [current] as it is, which may lie between two steps. */
    fun confirm(current: Float, text: String): Float? = if (text == text(current)) current else enter(text)

    /** Whether OK stores another number than the typed one, because of the range or the step, or none at all. */
    fun changes(text: String): Boolean {
        val typed = read(text) ?: return false
        val value = enter(text) ?: return false
        return isUnset(value) || abs(shown(value).toFloat() - typed) > 1e-4f
    }

    /** Takes the unit, a decimal comma and the digits and signs of other keyboards as well. */
    private fun read(text: String): Float? {
        val plain = text.filterNot { it.category == CharCategory.FORMAT }.map(::plain).joinToString("").trim()
        val number = if (unit.isNotEmpty() && plain.endsWith(unit, ignoreCase = true)) plain.dropLast(unit.length).trim() else plain
        // 1,000 on a slider of whole numbers is a thousand.
        val ungrouped = if (decimals == 0 && GROUPED.matches(number)) number.replace(",", "") else number.replace(',', '.')
        return if (NUMBER.matches(ungrouped)) ungrouped.toFloatOrNull() else null
    }

    private fun shown(value: Float): String = BigDecimal(value.toString()).multiply(BigDecimal(scale.toString()))
        .setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private companion object {
        const val MAX_DECIMALS = 3
        val CLOSE_UNITS = setOf("%", "x", "°")
        val GROUPED = Regex("""[+-]?[1-9]\d{0,2}(,\d{3})+""")
        val NUMBER = Regex("""[+-]?(\d+\.?\d*|\.\d+)""")

        fun plain(char: Char): Char = when {
            char.isDigit() -> '0' + Character.digit(char, 10)
            char in ",，،٬" -> ','
            char in "．٫" -> '.'
            char in "−–－" -> '-'
            char in "％٪" -> '%'
            else -> char
        }
    }
}
