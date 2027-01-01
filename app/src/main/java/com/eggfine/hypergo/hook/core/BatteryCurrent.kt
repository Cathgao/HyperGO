package com.eggfine.hypergo.hook.core

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.SystemClock
import kotlin.math.abs

/** The current as the phone reports it: most do so in microamperes, some in milliamperes, and nothing says which. */
internal data class BatteryCurrent(
    val raw: Int,
    /** What [raw] was taken for when it was read, see [CurrentUnit]. The user can know better. */
    val isMicro: Boolean
) {
    /** [ratio] is the setting: 0 to go by [isMicro], 1 for milliamperes, 2 for microamperes. */
    fun milliamps(ratio: Int): Float = if (ratio == 2 || ratio != 1 && isMicro) raw / 1000f else raw.toFloat()

    companion object {
        private val unit = CurrentUnit()

        /** Null if the phone does not report it. [battery] is the sticky broadcast. */
        fun read(context: Context, battery: Intent?): BatteryCurrent? {
            val raw = reported(
                runCatching {
                    context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                }.getOrNull()
            ) ?: return null
            val isUnplugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) == 0
            return BatteryCurrent(raw, unit.isMicro(raw, isUnplugged, SystemClock.elapsedRealtime()))
        }

        /** The system answers [Int.MIN_VALUE] for what the phone does not report. */
        fun reported(answer: Int?): Int? = answer?.takeIf { it != Int.MIN_VALUE }
    }
}

/**
 * Finds out whether a phone reports microamperes. One reading does not always tell: 15,000 is next to nothing in
 * microamperes, as with a full battery at the charger, and a fast charger in milliamperes. So this remembers what
 * the readings before have shown, until the process ends.
 *
 * Until they have shown anything, a reading up to [LIMIT] counts as milliamperes. That is wrong for a phone with
 * microamperes that has only had small ones so far, and there the user has to choose the unit.
 */
internal class CurrentUnit {
    private var isKnownMicro = false

    /** How many readings in a row speak against [isKnownMicro], and when the last of them was. */
    private var against = 0
    private var lastAgainst = 0L

    /** Takes in [raw], read at [now] in milliseconds, and tells whether it is in microamperes. */
    @Synchronized
    fun isMicro(raw: Int, isUnplugged: Boolean, now: Long): Boolean {
        val size = abs(raw)
        if (isKnownMicro) {
            // A phone that is in use and not plugged in takes more than 20 mA. At the charger it can be less for hours.
            if (size > LIMIT) against = 0 else if (size > 0 && isUnplugged) count(now, READINGS_TO_DOUBT)
        } else {
            if (size >= CERTAIN) count(now, READINGS_TO_KNOW) else against = 0
        }
        return isKnownMicro || size > LIMIT
    }

    /**
     * Several texts read the same value at about the same time, which makes it one reading. Those far apart do not
     * belong together: with the screen off there is one a minute, and a phone that sleeps can take less than 20 mA.
     */
    private fun count(now: Long, needed: Int) {
        if (now - lastAgainst > MAX_GAP_MS) against = 0
        if (against > 0 && now - lastAgainst < INTERVAL_MS) return
        lastAgainst = now
        if (++against < needed) return
        isKnownMicro = !isKnownMicro
        against = 0
    }

    companion object {
        /** More milliamperes than that are unlikely. */
        const val LIMIT = 20_000

        /** No phone has 100 A, but one that is in use soon takes 100 mA. */
        const val CERTAIN = 100_000
        const val INTERVAL_MS = 2000L

        /** The texts are updated every ten seconds at the slowest. */
        const val MAX_GAP_MS = 15_000L
        const val READINGS_TO_KNOW = 3

        /** At least a minute of them. */
        const val READINGS_TO_DOUBT = 30
    }
}
