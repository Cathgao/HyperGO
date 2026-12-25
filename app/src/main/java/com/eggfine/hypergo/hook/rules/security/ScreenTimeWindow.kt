package com.eggfine.hypergo.hook.rules.security

/** The chart includes both boundary buckets. Usage events use an exclusive upper bound. */
internal data class ScreenTimeWindow(val start: Long, val end: Long) {
    companion object {
        const val HOUR = 3_600_000L

        fun forChart(first: Long, last: Long, now: Long): ScreenTimeWindow? {
            if (first < 0 || last < first || first >= now) return null
            val end = minOf(now, last.coerceAtMost(now) + HOUR)
            val start = maxOf(first, now - 24 * HOUR)
            return if (end > start) ScreenTimeWindow(start, end) else null
        }
    }
}

/** Consume events in timestamp order, including an earlier event to resolve state at the left edge. */
internal class ScreenTimeCounter(private val window: ScreenTimeWindow) {
    private var onSince: Long? = null
    private var previous = Long.MIN_VALUE
    private var duration = 0L
    private var known = false

    fun record(time: Long, interactive: Boolean) {
        if (time < previous || time >= window.end) return
        previous = time
        known = true
        if (interactive) {
            if (onSince == null) onSince = maxOf(time, window.start)
        } else {
            onSince?.let { duration += (time - it).coerceAtLeast(0) }
            onSince = null
        }
    }

    fun durationMillis(): Long? {
        if (!known) return null
        return duration + (onSince?.let { window.end - it } ?: 0)
    }
}
