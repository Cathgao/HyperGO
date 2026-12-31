package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** When the weather is read again. All times are in milliseconds, by a clock that goes on while the phone sleeps. */
internal class WeatherPace {
    enum class Result { NEW, SAME, FAILED }

    private var readAt: Long? = null
    private var quiet = QUIET_MS
    private var retry = QUIET_MS
    private var hasFailed = false

    /** [wasTold]: the weather app had said before that something changed. */
    fun onRead(now: Long, result: Result, wasTold: Boolean) {
        readAt = now
        hasFailed = result == Result.FAILED
        when (result) {
            Result.NEW -> quiet = QUIET_MS
            // Should reading itself count as a change for the app, the two must not keep each other going.
            Result.SAME -> if (wasTold) quiet = (quiet * 2).coerceAtMost(REFRESH_MS)
            Result.FAILED -> Unit
        }
        retry = if (hasFailed) (retry * 2).coerceAtMost(REFRESH_MS) else QUIET_MS
    }

    /** The time until the next read by itself. */
    fun untilDue(now: Long): Long {
        val last = readAt ?: return 0L
        return (last + (if (hasFailed) retry else REFRESH_MS) - now).coerceAtLeast(0L)
    }

    /** The time until a change is looked at: the app reports several at once. */
    fun afterChange(now: Long): Long {
        val last = readAt ?: return SETTLE_MS
        return (last + quiet - now).coerceAtLeast(SETTLE_MS)
    }

    companion object {
        const val SETTLE_MS = 3_000L
        const val QUIET_MS = 60_000L
        const val REFRESH_MS = 30 * 60_000L
    }
}
