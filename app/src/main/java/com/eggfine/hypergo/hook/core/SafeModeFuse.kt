package com.eggfine.hypergo.hook.core

import android.app.Application
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Turns off what keeps failing (熔断保护).
 *
 * Counts how often a hook or a feature fails inside this process: within [SPAN_MS], whatever succeeds in
 * between, or in a row, however long that takes. At the threshold it is skipped, so that the original runs
 * alone, until the process starts again. Crashes of the whole process are not seen here; [CrashGuard]
 * takes care of those.
 */
object SafeModeFuse {
    /** Long enough for what fails with every tick of a clock, too short for a mishap now and then. */
    internal const val SPAN_MS = 30_000L

    /** Nobody tells when a task succeeds, so one that did not fail for this long starts over. */
    internal const val TASK_REST_MS = 600_000L

    private const val LOG_PAUSE_MS = 60_000L

    private class Failures {
        val window = FailureWindow(SPAN_MS)
        val inARow = AtomicInteger()

        @Volatile
        var last = 0L
    }

    private val failures = ConcurrentHashMap<String, Failures>()
    private val trippedKeys = ConcurrentHashMap.newKeySet<String>()
    private val stoppedFeatures = ConcurrentHashMap.newKeySet<String>()
    private val stops = ConcurrentHashMap<String, MutableList<() -> Unit>>()

    /** When a failure outside of the hooks was last written down. */
    private val logged = ConcurrentHashMap<String, Long>()

    @Volatile
    var enabled: Boolean = true
        private set

    @Volatile
    var threshold: Int = 3
        private set

    /** Spares every call of a hook the lookups as long as nothing went wrong. */
    @Volatile
    private var hasFailures = false

    fun updatePolicy(isEnabled: Boolean, maxFailures: Int) {
        enabled = isEnabled
        threshold = maxFailures.coerceIn(1, 10)
        if (!isEnabled) {
            trippedKeys.clear()
            stoppedFeatures.clear()
            failures.clear()
            hasFailures = false
        }
    }

    fun isTripped(key: String): Boolean = hasFailures && enabled && trippedKeys.contains(key)

    /** What never says so counts as failing in a row. */
    fun succeeded(key: String) {
        if (hasFailures) failures[key]?.inARow?.set(0)
    }

    /** [stop] puts back what [feature] changed. It is called on the main thread. */
    internal fun onStop(feature: String, stop: () -> Unit) {
        stops.getOrPut(feature) { CopyOnWriteArrayList() } += stop
    }

    /** Whether [feature] was stopped as a whole, as it failed outside of its hooks. */
    internal fun isStopped(feature: String?): Boolean = hasFailures && enabled && feature != null && stoppedFeatures.contains(feature)

    /**
     * Returns whether the failure at [now], on a clock that nobody can set, was the one too many. After
     * [restMs] without one, those before are not in a row with it.
     */
    internal fun count(key: String, now: Long, restMs: Long = Long.MAX_VALUE): Boolean {
        if (!enabled) return false
        hasFailures = true
        val known = failures.computeIfAbsent(key) { Failures() }
        val isTooOften = known.window.add(now, threshold)
        if (now - known.last >= restMs) known.inARow.set(0)
        known.last = now
        val isTooLong = known.inARow.incrementAndGet() >= threshold
        return (isTooOften || isTooLong) && trippedKeys.add(key)
    }

    /** Returns whether this failure was the one too many. */
    fun recordFailure(module: XposedModule, key: String, throwable: Throwable, restMs: Long = Long.MAX_VALUE): Boolean {
        if (!count(key, SystemClock.elapsedRealtime(), restMs)) return false
        HookLogger.codedError(
            module = module,
            code = "LSM-FUSE-001",
            event = "circuit_breaker_tripped",
            target = key,
            reason = "process=${Application.getProcessName() ?: "system_server"} pid=${Process.myPid()} failures=$threshold last=${throwable.javaClass.simpleName}:${throwable.message.orEmpty()}",
            recover = "bypass_hook",
            throwable = throwable
        )
        return true
    }

    /**
     * For what the system calls without a hook in between. At the threshold all of [feature] stops and is put
     * back; when it is not known which one that is, the log at least names [where] it was.
     */
    internal fun failedOutside(module: XposedModule, feature: String?, where: String, throwable: Throwable) {
        if (isStopped(feature)) return
        // A picture says when it was drawn, a task does not.
        val isPicture = where == DRAW && feature != null
        val key = if (isPicture) feature else "${feature ?: "unknown"}.$where"
        val isOver = recordFailure(module, key, throwable, if (isPicture) Long.MAX_VALUE else TASK_REST_MS)
        if (isOver && feature != null) {
            stoppedFeatures += feature
            // Not from within a frame, as the views must not change there.
            Handler(Looper.getMainLooper()).post { stops[feature]?.forEach { it() } }
        }
        if (isOver || mayLog(key, SystemClock.elapsedRealtime())) HookLogger.codedWarn(
            module = module,
            code = "LSM-HOOK-005",
            event = "call_failed",
            target = key,
            reason = throwable.javaClass.simpleName + ":" + throwable.message.orEmpty() + " at=" + throwable.stackTrace.take(3).joinToString("<"),
            throwable = throwable
        )
        HookReport.failed(feature, where, throwable, isOver)
    }

    /** Often enough to be seen in the report, which only has room for the last lines. */
    internal fun mayLog(key: String, now: Long): Boolean {
        val last = logged[key]
        if (last != null && now - last in 0 until LOG_PAUSE_MS) return false
        logged[key] = now
        return true
    }

    internal const val DRAW = "draw"

    /** Draws for [feature]; what fails leaves a gap instead of ending the app. Creates no objects. */
    internal inline fun draw(canvas: Canvas, feature: String, draw: () -> Unit) {
        if (isStopped(feature)) return
        val saved = canvas.saveCount
        try {
            draw()
            succeeded(feature)
        } catch (t: Throwable) {
            // The previews of the app have no module, and the user may have turned the protection off.
            val module = HookLogger.attached
            if (!enabled || module == null) throw t
            canvas.restoreToCount(saved)
            failedOutside(module, feature, DRAW, t)
        }
    }
}
