package com.eggfine.hypergo.hook.core

import android.app.Application
import android.os.Process
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Turns off what keeps failing (熔断保护).
 *
 * Counts how often in a row a hook or a feature fails inside this process. At the threshold it is
 * skipped, so that the original runs alone, until the process starts again. Crashes of the whole
 * process are not seen here; [CrashGuard] takes care of those.
 */
object SafeModeFuse {
    private val failureCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val trippedKeys = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var enabled: Boolean = true
        private set

    @Volatile
    var threshold: Int = 3
        private set

    /** Spares every call of a hook the lookup in [succeeded] as long as nothing went wrong. */
    @Volatile
    private var hasFailures = false

    fun updatePolicy(isEnabled: Boolean, maxFailures: Int) {
        enabled = isEnabled
        threshold = maxFailures.coerceIn(1, 10)
        if (!isEnabled) {
            trippedKeys.clear()
            failureCounters.clear()
            hasFailures = false
        }
    }

    fun isTripped(key: String): Boolean = hasFailures && enabled && trippedKeys.contains(key)

    /** Only failures in a row count. */
    fun succeeded(key: String) {
        if (hasFailures) failureCounters[key]?.set(0)
    }

    /** Returns whether this failure was the one too many. */
    fun recordFailure(module: XposedModule, key: String, throwable: Throwable): Boolean {
        if (!enabled) return false
        hasFailures = true
        val count = failureCounters.computeIfAbsent(key) { AtomicInteger(0) }.incrementAndGet()
        if (count >= threshold && trippedKeys.add(key)) {
            HookLogger.codedError(
                module = module,
                code = "LSM-FUSE-001",
                event = "circuit_breaker_tripped",
                target = key,
                reason = "process=${Application.getProcessName() ?: "system_server"} pid=${Process.myPid()} failures=$count last=${throwable.javaClass.simpleName}:${throwable.message.orEmpty()}",
                recover = "bypass_hook",
                throwable = throwable
            )
            return true
        }
        return false
    }
}
