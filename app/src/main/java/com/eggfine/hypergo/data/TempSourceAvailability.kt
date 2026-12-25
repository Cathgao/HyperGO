package com.eggfine.hypergo.data

import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.HardwareTempReader
import com.eggfine.hypergo.hook.core.SystemBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-scoped one-shot availability detector for status bar temperature sources.
 * Runs at most once per app launch and caches the resulting list of usable sources.
 */
object TempSourceAvailability {
    private val probed = AtomicBoolean(false)
    private val localReader by lazy { HardwareTempReader(keepOpen = true) }

    @Volatile
    private var localMask: Int = 1 shl BatteryTempSource.BATTERY.code

    private val _availableSources = MutableStateFlow(listOf(BatteryTempSource.BATTERY))
    val availableSources: StateFlow<List<BatteryTempSource>> = _availableSources.asStateFlow()

    /**
     * Checks availability of all [BatteryTempSource] entries once per app launch on a daemon IO thread.
     * Prefers `SystemBridge` (`system_server`, matching SystemUI privileges) and falls back to a local
     * probe when the bridge handler is unavailable (e.g. before a framework restart after update).
     */
    fun detectOnceAsync() {
        if (!probed.compareAndSet(false, true)) return
        Thread({
            val mask = detectMaskInternal()
            val sources = BatteryTempSource.entries
                .filter { (mask and (1 shl it.code)) != 0 }
                .ifEmpty { listOf(BatteryTempSource.BATTERY) }
            _availableSources.value = sources
        }, "HyperGO-TempProbe").apply {
            isDaemon = true
            start()
        }
    }

    private fun detectMaskInternal(): Int {
        val batteryBit = 1 shl BatteryTempSource.BATTERY.code
        val bridgeMask = SystemBridge.probeTempSources()
        if (bridgeMask != null && bridgeMask != 0) {
            // Check local readability once so live preview can skip Binder IPC when allowed.
            localMask = runCatching { localReader.probeAvailableMask() }.getOrDefault(batteryBit)
            return bridgeMask or batteryBit
        }
        val fallbackLocal = runCatching { localReader.probeAvailableMask() }.getOrDefault(batteryBit)
        localMask = fallbackLocal
        return fallbackLocal or batteryBit
    }

    /** Reads the selected temperature in ℃ for UI live preview, or `null` when unavailable. */
    fun readTempForPreview(source: BatteryTempSource): Float? {
        if (source == BatteryTempSource.BATTERY) return null
        if ((localMask and (1 shl source.code)) != 0) {
            localReader.readTempC(source.code)?.let { return it }
        }
        return SystemBridge.readTempC(source.code)
    }

    /** Releases any open local sysfs channels when preview is disposed. */
    fun releasePreviewReader() {
        localReader.release()
    }
}
