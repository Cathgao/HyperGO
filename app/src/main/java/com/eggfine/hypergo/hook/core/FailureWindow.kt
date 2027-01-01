package com.eggfine.hypergo.hook.core

/** Counts what fails within [spanMs]. What succeeds in between makes no difference. */
internal class FailureWindow(private val spanMs: Long) {
    private val times = LongArray(MAX)
    private var count = 0

    /** Returns whether the failure at [now] is at least the [limit]th. A clock that went back starts over. */
    @Synchronized
    fun add(now: Long, limit: Int): Boolean {
        var kept = 0
        for (index in 0 until count) if (now - times[index] in 0 until spanMs) times[kept++] = times[index]
        if (kept == MAX) times.copyInto(times, 0, 1, kept--)
        times[kept++] = now
        count = kept
        return count >= limit.coerceAtMost(MAX)
    }

    companion object {
        const val MAX = 20
    }
}
