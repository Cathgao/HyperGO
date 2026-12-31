package com.eggfine.hypergo.hook.core

import android.app.Application
import android.graphics.Canvas
import android.os.Process
import android.os.SystemClock
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns off what keeps failing (熔断保护).
 *
 * Counts how often a hook or a feature fails inside this process within [SPAN_MS]. At the threshold it is
 * skipped, so that the original runs alone, until the process starts again. Crashes of the whole
 * process are not seen here; [CrashGuard] takes care of those.
 */
object SafeModeFuse {
    /** Long enough for what fails with every tick of a clock, too short for a mishap now and then. */
    internal const val SPAN_MS = 30_000L

    private val failures = ConcurrentHashMap<String, FailureWindow>()
    private val trippedKeys = ConcurrentHashMap.newKeySet<String>()
    private val stoppedFeatures = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var enabled: Boolean = true
        private set

    @Volatile
    var threshold: Int = 3
        private set

    /** Spares every call of a hook the lookup in [isTripped] as long as nothing went wrong. */
    @Volatile
    private var hasTripped = false

    fun updatePolicy(isEnabled: Boolean, maxFailures: Int) {
        enabled = isEnabled
        threshold = maxFailures.coerceIn(1, 10)
        if (!isEnabled) {
            trippedKeys.clear()
            stoppedFeatures.clear()
            failures.clear()
            hasTripped = false
        }
    }

    fun isTripped(key: String): Boolean = hasTripped && enabled && trippedKeys.contains(key)

    /** Whether all hooks of [feature] are skipped, as it failed outside of them. */
    internal fun isStopped(feature: String?): Boolean = hasTripped && enabled && feature != null && stoppedFeatures.contains(feature)

    /** Returns whether the failure at [now], on a clock that nobody can set, was the one too many. */
    internal fun count(key: String, now: Long): Boolean {
        if (!enabled) return false
        if (!failures.computeIfAbsent(key) { FailureWindow(SPAN_MS) }.add(now, threshold) || !trippedKeys.add(key)) return false
        hasTripped = true
        return true
    }

    /** Returns whether this failure was the one too many. */
    fun recordFailure(module: XposedModule, key: String, throwable: Throwable): Boolean {
        if (!count(key, SystemClock.elapsedRealtime())) return false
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
     * For what the system calls without a hook in between. At the threshold all hooks of [feature] stop; when
     * it is not known which one that is, only the log does.
     */
    internal fun failedOutside(module: XposedModule, feature: String?, where: String, throwable: Throwable) {
        val key = "$feature.$where"
        if (isTripped(key)) return
        val isOver = recordFailure(module, key, throwable)
        if (isOver && feature != null) stoppedFeatures += feature
        HookLogger.codedWarn(
            module = module,
            code = "LSM-HOOK-005",
            event = "call_failed",
            target = key,
            reason = throwable.javaClass.simpleName + ":" + throwable.message.orEmpty(),
            throwable = throwable
        )
        HookReport.failed(feature, where, throwable, isOver)
    }

    /** Draws for [feature]; what fails leaves a gap instead of ending the app. Creates no objects. */
    internal inline fun draw(canvas: Canvas, feature: String, draw: () -> Unit) {
        if (isStopped(feature)) return
        val saved = canvas.saveCount
        try {
            draw()
        } catch (t: Throwable) {
            // The previews of the app have no module, and the user may have turned the protection off.
            val module = HookLogger.attached
            if (!enabled || module == null) throw t
            canvas.restoreToCount(saved)
            failedOutside(module, feature, "draw", t)
        }
    }
}
