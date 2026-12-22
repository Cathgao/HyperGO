package com.eggfine.hypergo.hook.core

import android.app.Application
import android.os.Process
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Active Safe-Mode Circuit Breaker (熔断保护).
 *
 * Tracks unexpected failures per hook/strategy inside a hooked process.
 * Once a hook exceeds the configured failure threshold, the fuse trips and skips
 * custom hook logic cleanly (falling back to original execution) to prevent
 * SystemUI / system_server crash loops.
 */
object SafeModeFuse {
    private val failureCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val trippedKeys = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var threshold: Int = 3

    fun updatePolicy(isEnabled: Boolean, maxFailures: Int) {
        enabled = isEnabled
        threshold = maxFailures.coerceIn(1, 10)
        if (!isEnabled) {
            trippedKeys.clear()
            failureCounters.clear()
        }
    }

    fun isTripped(key: String): Boolean = enabled && trippedKeys.contains(key)

    fun recordFailure(module: XposedModule, key: String, throwable: Throwable): Boolean {
        if (!enabled) return false
        val count = failureCounters.computeIfAbsent(key) { AtomicInteger(0) }.incrementAndGet()
        if (count >= threshold && trippedKeys.add(key)) {
            HookLogger.codedError(
                module = module,
                code = "LSM-FUSE-001",
                event = "circuit_breaker_tripped",
                target = key,
                // The process lets the app tell whether this trip is still in force; see DiagnosticTools.
                reason = "process=${Application.getProcessName() ?: "system_server"} pid=${Process.myPid()} failures=$count last=${throwable.javaClass.simpleName}:${throwable.message.orEmpty()}",
                recover = "bypass_hook",
                throwable = throwable
            )
            return true
        }
        return false
    }

    fun reset(key: String? = null) {
        if (key == null) {
            trippedKeys.clear()
            failureCounters.clear()
        } else {
            trippedKeys.remove(key)
            failureCounters.remove(key)
        }
    }

    fun trippedSnapshot(): Set<String> = trippedKeys.toSet()
}
