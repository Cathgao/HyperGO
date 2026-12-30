package com.eggfine.hypergo.ring

import android.os.SystemClock

/**
 * When the sound of a notification began. System UI plays it and says so, and the motor, which belongs to the system,
 * goes by that. Times are those of [SystemClock.elapsedRealtime], which all processes share.
 */
internal object ToneClock {
    /** [zero] is when it began. Once the sound is really on its way it is put right. */
    class Heard(val sound: String, @Volatile var zero: Long, val at: Long)

    /** Within this time the same sound is still the same one. */
    private const val SAME_MS = 400L

    private val lock = Object()
    private var last: Heard? = null

    fun heard(sound: String, zero: Long, now: Long = SystemClock.elapsedRealtime()) = synchronized(lock) {
        val before = last
        if (before != null && before.sound == sound && now - before.at < SAME_MS) before.zero = zero else last = Heard(sound, zero, now)
        lock.notifyAll()
    }

    /** The [sound] that began after [since], for which this waits up to [patience] ms. Null when nothing is heard. */
    fun await(sound: String, since: Long, patience: Long): Heard? = synchronized(lock) {
        val end = System.nanoTime() + patience * 1_000_000
        while (true) {
            last?.takeIf { it.sound == sound && it.at >= since }?.let { return it }
            val left = (end - System.nanoTime()) / 1_000_000
            if (left <= 0) return null
            lock.wait(left)
        }
        @Suppress("UNREACHABLE_CODE") null
    }
}
