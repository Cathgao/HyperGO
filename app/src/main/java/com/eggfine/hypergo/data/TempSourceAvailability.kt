package com.eggfine.hypergo.data

import android.os.SystemClock
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.HardwareTempReader
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.TempIoExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-scoped availability detector for status bar temperature sources.
 *
 * Probes once on app launch off the main thread using [TempIoExecutor], and allows
 * lightweight re-probing when [SystemBridge] recovers after an earlier fallback probe
 * or after [HardwareTempReader.DEFAULT_RETRY_COOLDOWN_MS].
 */
object TempSourceAvailability {
    private val initialProbeQueued = AtomicBoolean(false)
    private val probeInFlight = AtomicBoolean(false)

    @Volatile
    private var lastProbeHadBridge: Boolean = false

    @Volatile
    private var lastProbeTimeMs: Long = 0L

    private val previewReader by lazy {
        HardwareTempReader(
            keepOpen = true,
            ioExecutor = TempIoExecutor,
            bridgeFallbackReader = SystemBridge::readTempC
        )
    }

    private val _availableSources = MutableStateFlow(listOf(BatteryTempSource.BATTERY))
    val availableSources: StateFlow<List<BatteryTempSource>> = _availableSources.asStateFlow()

    /** Checks availability once per app launch on [TempIoExecutor]. */
    fun detectOnceAsync() {
        if (!initialProbeQueued.compareAndSet(false, true)) return
        enqueueProbe()
    }

    /**
     * Re-probes when a previous run had no `SystemBridge` (so recovery adds privileged sources)
     * or when the retry cooldown has elapsed.
     */
    fun refreshIfNeededAsync() {
        val now = SystemClock.elapsedRealtime()
        val cooldownElapsed = now - lastProbeTimeMs >= HardwareTempReader.DEFAULT_RETRY_COOLDOWN_MS
        if (!lastProbeHadBridge || cooldownElapsed) {
            enqueueProbe()
        }
    }

    private fun enqueueProbe() {
        if (!probeInFlight.compareAndSet(false, true)) return
        TempIoExecutor.execute {
            try {
                val batteryBit = 1 shl BatteryTempSource.BATTERY.code
                val bridgeMask = SystemBridge.probeTempSources()
                val localMask = runCatching { previewReader.probeAvailableMask() }.getOrDefault(batteryBit)
                val combined = (bridgeMask ?: 0) or localMask or batteryBit
                lastProbeHadBridge = bridgeMask != null
                lastProbeTimeMs = SystemClock.elapsedRealtime()
                _availableSources.value = BatteryTempSource.entries
                    .filter { (combined and (1 shl it.code)) != 0 }
                    .ifEmpty { listOf(BatteryTempSource.BATTERY) }
            } finally {
                probeInFlight.set(false)
            }
        }
    }

    /**
     * Asynchronously reads [source] on [TempIoExecutor] using the unified strategy
     * (local sysfs / ThermalService / SystemBridge fallback).
     * Never returns battery temperature as a silent fallback for a hardware source.
     */
    fun readTempForPreviewAsync(source: BatteryTempSource, onResult: (Float?) -> Unit) {
        if (source == BatteryTempSource.BATTERY) {
            onResult(null)
            return
        }
        TempIoExecutor.execute {
            onResult(previewReader.readTempC(source.code))
        }
    }

    /** Non-blocking cleanup queued onto [TempIoExecutor]. */
    fun releasePreviewReader() {
        previewReader.release()
    }
}
