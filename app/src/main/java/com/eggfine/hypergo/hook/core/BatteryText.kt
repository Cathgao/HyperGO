package com.eggfine.hypergo.hook.core

import android.content.Context
import android.os.BatteryManager
import java.util.Locale
import kotlin.math.abs

/** Battery readings as the status bar and its preview write them. */
internal object BatteryText {

    /** The current in the unit of the phone, null if the phone does not report it. */
    fun currentNow(context: Context): Int? = reported(
        runCatching {
            context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()
    )

    /** The system answers [Int.MIN_VALUE] for what the phone does not report. */
    fun reported(answer: Int?): Int? = answer?.takeIf { it != Int.MIN_VALUE }

    /** Most phones report microamperes, some milliamperes. [ratio] is 0 to tell by the value, 1 for milliamperes, 2 for microamperes. */
    fun milliamps(raw: Int, ratio: Int = 0): Float = when (ratio) {
        1 -> raw.toFloat()
        2 -> raw / 1000f
        else -> if (abs(raw) > 20_000) raw / 1000f else raw.toFloat()
    }

    /** What System UI goes by. A phone that is plugged in may still not charge. */
    fun isCharging(status: Int): Boolean = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

    /** The system reports millivolts, a few phones volts. */
    fun volts(raw: Int): Float = if (raw > 100) raw / 1000f else raw.toFloat()

    fun watts(milliamps: Float, volts: Float): Float = abs(milliamps) * volts / 1000f

    /**
     * The values to show. One that the phone does not report is left out: [currentNow] is null then, and so is the power, which
     * needs it, and [temperatureC] is null or not a number.
     */
    fun values(config: StatusBarConfig, currentNow: Int?, volts: Float, temperatureC: Float?, locale: Locale): List<String> = buildList {
        fun put(value: String, unit: String) = add(if (config.batteryDetailHideUnit) value else value + unit)
        if (currentNow != null) {
            val milliamps = milliamps(currentNow, config.batteryDetailCurrentRatio)
            if (config.batteryDetailShowCurrent) {
                put("${(if (config.batteryDetailPositiveCurrent) abs(milliamps) else milliamps).toInt()}", "mA")
            }
            if (config.batteryDetailShowPower) put("%.1f".format(locale, watts(milliamps, volts)), "W")
        }
        if (config.batteryDetailShowTemp && temperatureC != null && temperatureC.isFinite()) {
            put(if (config.batteryDetailDecimalTemp) "%.1f".format(locale, temperatureC) else "${temperatureC.toInt()}", "℃")
        }
    }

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
