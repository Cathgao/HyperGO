package com.eggfine.hypergo.hook.core

import kotlin.math.abs

/** Battery readings as the status bar and its preview write them. */
internal object BatteryText {

    /** Most phones report microamperes, some milliamperes. [ratio] is 0 to tell by the value, 1 for milliamperes, 2 for microamperes. */
    fun milliamps(raw: Int, ratio: Int = 0): Float = when (ratio) {
        1 -> raw.toFloat()
        2 -> raw / 1000f
        else -> if (abs(raw) > 20_000) raw / 1000f else raw.toFloat()
    }

    /** The system reports millivolts, a few phones volts. */
    fun volts(raw: Int): Float = if (raw > 100) raw / 1000f else raw.toFloat()

    fun watts(milliamps: Float, volts: Float): Float = abs(milliamps) * volts / 1000f

    /** One or two lines of the values in [parts], of which there is at least one. */
    fun lines(parts: List<String>, config: StatusBarConfig): List<String> {
        val ordered = if (config.batteryDetailReverse) parts.reversed() else parts
        if (!config.batteryDetailDualRow || ordered.size < 2) return listOf(ordered.joinToString(" "))
        val split = (ordered.size + 1) / 2
        return listOf(ordered.take(split).joinToString(" "), ordered.drop(split).joinToString(" "))
    }

    /** The weight in the chosen font, null if the text keeps the font of the system. */
    fun weight(config: StatusBarConfig): Int? {
        val chosen = listOf(config.fontWeightBattery, config.fontWeightNetSpeed, config.fontWeightClock).firstOrNull { it >= 100 }
        return when {
            !config.fontEnabled || (chosen == null && config.fontMode == 0) -> null
            chosen != null -> chosen
            else -> if (config.batteryDetailBold) 700 else 630
        }
    }
}
