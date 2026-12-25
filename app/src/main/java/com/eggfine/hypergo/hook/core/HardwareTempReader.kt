package com.eggfine.hypergo.hook.core

import android.os.IBinder
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Method
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Shared single-threaded daemon executor for all thermal sysfs / Binder reads and cleanup.
 * Keeps I/O and `FileChannel.close()` strictly off the main UI thread.
 */
object TempIoExecutor : Executor {
    private val executor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "HyperGO-TempIO").apply { isDaemon = true }
        }
    }

    override fun execute(command: Runnable) {
        executor.execute(command)
    }
}

/**
 * Low-overhead hardware temperature reader shared between SystemUI (`BatteryHookStrategy`),
 * `system_server` (`SystemBridge`), and the HyperGO app (probe/preview).
 *
 * Design guarantees:
 * - Zero shell / `su` subprocesses.
 * - One-time discovery of thermal zone paths, locked [UnitScale] per sensor, and
 *   `VIRTUAL-SENSOR-FORMULA` definition.
 * - Deduplicated sysfs reads with reused 32-byte `ByteBuffer` and allocation-free ASCII parsing.
 * - Non-blocking [release]: marks cleanup pending and queues channel closing onto [ioExecutor]
 *   so main-thread callers (detach, screen-off, Compose dispose) never wait on in-flight I/O.
 * - Retry cooldown on failed probes and automatic plan invalidation after consecutive read failures.
 */
class HardwareTempReader(
    private val keepOpen: Boolean = true,
    private val thermalRootDir: File = File("/sys/class/thermal"),
    private val formulaConfCandidates: Array<String> = DEFAULT_FORMULA_CONF_CANDIDATES,
    private val boardSensorPath: String = DEFAULT_BOARD_SENSOR_PATH,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val retryCooldownMs: Long = DEFAULT_RETRY_COOLDOWN_MS,
    private val maxConsecutiveFailures: Int = DEFAULT_MAX_CONSECUTIVE_FAILURES,
    private val ioExecutor: Executor = TempIoExecutor,
    private val thermalServiceReader: ((type: Int) -> Float?)? = null,
    private val bridgeFallbackReader: ((sourceCode: Int) -> Float?)? = null
) {
    private val ioLock = Any()
    private val readBuf = ByteArray(32)
    private val readByteBuf = ByteBuffer.wrap(readBuf)
    private val releasePending = AtomicBoolean(false)

    @Volatile
    private var zoneMap: Map<String, String>? = null

    private val plans = HashMap<Int, CachedPlan>(4)
    private var activeSourceCode: Int = -1
    private var activeChannels: Array<FileChannel?> = emptyArray()

    // Cached IThermalService reflection handles
    private var thermalServiceChecked = false
    private var thermalServiceObj: Any? = null
    private var getTempsWithTypeMethod: Method? = null
    private var tempGetValueMethod: Method? = null
    private var thermalServiceDenied = false

    /**
     * Probes every known temperature source and returns a bitmask of `1 shl BatteryTempSource.code`.
     * Existing plans are live-verified so a sensor that becomes unreadable stops being listed.
     * Failed probes are retried after [retryCooldownMs].
     */
    fun probeAvailableMask(): Int = synchronized(ioLock) {
        releasePending.set(false)
        var mask = 1 shl BatteryTempSource.BATTERY.code
        for (src in BatteryTempSource.entries) {
            if (src == BatteryTempSource.BATTERY) continue
            val cached = plans[src.code]
            val now = clockMs()
            if (cached != null && cached.plan !is SourcePlan.None) {
                // Re-verify live reading so disappeared sensors drop off the list.
                val live = readWithPlanLocked(src.code, cached.plan)
                if (live != null) {
                    cached.consecutiveFailures = 0
                    mask = mask or (1 shl src.code)
                    continue
                }
                plans[src.code] = CachedPlan(SourcePlan.None, retryAtMs = now + retryCooldownMs)
                if (activeSourceCode == src.code) closeChannelsLocked()
                continue
            }
            if (cached != null && cached.plan is SourcePlan.None && now < cached.retryAtMs) {
                continue
            }
            val resolved = resolveAndCachePlanLocked(src.code, now)
            if (resolved !is SourcePlan.None) {
                mask = mask or (1 shl src.code)
            }
        }
        closeChannelsLocked()
        mask
    }

    /** Returns a short human-readable description of the resolved backend for [sourceCode]. */
    fun describeBackend(sourceCode: Int): String = synchronized(ioLock) {
        if (sourceCode == BatteryTempSource.BATTERY.code) return "BATTERY_INTENT"
        when (val p = getOrResolvePlanLocked(sourceCode)) {
            is SourcePlan.FormulaSysfs -> "FORMULA_SYSFS(${p.sensors.size},math=${p.math})"
            is SourcePlan.SingleSysfs -> "SINGLE_SYSFS(${p.label},unit=${p.sensor.unit})"
            is SourcePlan.MaxSysfs -> "SYSFS_MAX(${p.sensors.size})"
            is SourcePlan.ThermalService -> "THERMAL_SERVICE(type=${p.type})"
            is SourcePlan.Bridge -> "SYSTEM_BRIDGE"
            SourcePlan.None -> "NONE"
        }
    }

    /**
     * Reads the current temperature in degrees Celsius for [sourceCode], or `null` if unavailable.
     * For [BatteryTempSource.BATTERY], always returns `null` (caller uses `ACTION_BATTERY_CHANGED`).
     */
    fun readTempC(sourceCode: Int): Float? = synchronized(ioLock) {
        if (sourceCode == BatteryTempSource.BATTERY.code) return null
        val plan = getOrResolvePlanLocked(sourceCode)
        if (plan is SourcePlan.None) {
            if (!keepOpen || releasePending.getAndSet(false)) closeChannelsLocked()
            return null
        }

        val value = readWithPlanLocked(sourceCode, plan)
        val cached = plans[sourceCode]
        if (value != null) {
            cached?.consecutiveFailures = 0
        } else if (cached != null) {
            cached.consecutiveFailures++
            if (cached.consecutiveFailures >= maxConsecutiveFailures) {
                val now = clockMs()
                zoneMap = null
                plans[sourceCode] = CachedPlan(SourcePlan.None, retryAtMs = now + retryCooldownMs)
                if (activeSourceCode == sourceCode) closeChannelsLocked()
            }
        }

        if (!keepOpen || releasePending.getAndSet(false)) {
            closeChannelsLocked()
        }
        value
    }

    /**
     * Non-blocking release: never acquires [ioLock] on the caller thread.
     * Marks cleanup pending and queues channel closing onto [ioExecutor] so UI/main threads
     * never wait on an in-flight sysfs or Binder read.
     */
    fun release() {
        releasePending.set(true)
        ioExecutor.execute {
            synchronized(ioLock) {
                if (releasePending.getAndSet(false)) {
                    closeChannelsLocked()
                }
            }
        }
    }

    /** Resets cached failure/plan state so the next read or probe re-evaluates immediately. */
    fun resetCacheAsync() {
        ioExecutor.execute {
            synchronized(ioLock) {
                zoneMap = null
                plans.clear()
                closeChannelsLocked()
            }
        }
    }

    private fun closeChannelsLocked() {
        for (i in activeChannels.indices) {
            val ch = activeChannels[i]
            if (ch != null) {
                runCatching { ch.close() }
                activeChannels[i] = null
            }
        }
        activeChannels = emptyArray()
        activeSourceCode = -1
    }

    private fun ensureChannelsLocked(sourceCode: Int, totalSlots: Int) {
        if (!keepOpen) return
        if (activeSourceCode != sourceCode || activeChannels.size != totalSlots) {
            closeChannelsLocked()
            activeSourceCode = sourceCode
            activeChannels = arrayOfNulls(totalSlots)
        }
    }

    private fun getOrResolvePlanLocked(sourceCode: Int): SourcePlan {
        val now = clockMs()
        val cached = plans[sourceCode]
        if (cached != null) {
            if (cached.plan !is SourcePlan.None || now < cached.retryAtMs) {
                return cached.plan
            }
            // Retry deadline passed for a previously failed source: refresh zone map and re-probe.
            zoneMap = null
        }
        return resolveAndCachePlanLocked(sourceCode, now)
    }

    private fun resolveAndCachePlanLocked(sourceCode: Int, nowMs: Long): SourcePlan {
        val resolved = when (BatteryTempSource.fromCode(sourceCode)) {
            BatteryTempSource.BATTERY -> SourcePlan.None
            BatteryTempSource.VIRTUAL_SKIN -> resolveVirtualSkinPlanLocked()
            BatteryTempSource.CPU_MAX -> resolveCpuPlanLocked()
            BatteryTempSource.GPU -> resolveGpuPlanLocked()
        }
        plans[sourceCode] = if (resolved is SourcePlan.None) {
            CachedPlan(SourcePlan.None, retryAtMs = nowMs + retryCooldownMs)
        } else {
            CachedPlan(resolved)
        }
        return resolved
    }

    private fun readWithPlanLocked(sourceCode: Int, plan: SourcePlan): Float? = when (plan) {
        is SourcePlan.FormulaSysfs -> readFormulaLocked(sourceCode, plan)
        is SourcePlan.SingleSysfs -> {
            val raw = readSingleRawLocked(sourceCode, plan.sensor.path, 0)
            raw?.let(plan.sensor.unit::toTempC)?.takeIf(::isValidTempC)
        }
        is SourcePlan.MaxSysfs -> readMaxSysfsLocked(sourceCode, plan)
        is SourcePlan.ThermalService -> readFromThermalServiceLocked(plan.type)
        is SourcePlan.Bridge -> bridgeFallbackReader?.invoke(sourceCode)?.takeIf(::isValidTempC)
        SourcePlan.None -> null
    }

    private fun resolveVirtualSkinPlanLocked(): SourcePlan {
        // 1. Exact VIRTUAL-SENSOR-FORMULA parsed from Xiaomi thermal config (e.g. /odm/etc/thermal-chg-only.conf)
        parseVirtualFormulaPlanLocked()?.let { plan ->
            if (readFormulaLocked(BatteryTempSource.VIRTUAL_SKIN.code, plan) != null) {
                return plan
            }
            closeChannelsLocked()
        }

        // 2. Xiaomi mi_thermald virtual board/shell sensor node
        probeScaledSensor(boardSensorPath)?.let { sensor ->
            return SourcePlan.SingleSysfs(sensor, "board_sensor_temp")
        }

        // 3. Android IThermalService TYPE_SKIN fallback
        if (readFromThermalServiceLocked(TEMP_TYPE_SKIN) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_SKIN)
        }

        // 4. Optional SystemBridge fallback (unified across preview and SystemUI)
        if (bridgeFallbackReader?.invoke(BatteryTempSource.VIRTUAL_SKIN.code)?.let(::isValidTempC) == true) {
            return SourcePlan.Bridge
        }

        return SourcePlan.None
    }

    private fun resolveCpuPlanLocked(): SourcePlan {
        val zones = getZoneMapLocked()
        if (zones.isNotEmpty()) {
            val tier1 = ArrayList<String>(16)
            val tier2 = ArrayList<String>(8)
            for ((type, path) in zones) {
                val lower = type.lowercase()
                when {
                    CPU_CORE_REGEX.matches(lower) -> tier1.add(path)
                    lower.startsWith("cpuss-") || lower == "cpu_therm" || lower == "cpu-therm" ||
                        lower == "mtktscpu" || lower == "soc_thermal" -> tier2.add(path)
                }
            }
            val chosen = probeScaledSensors(tier1).ifEmpty { probeScaledSensors(tier2) }
            if (chosen.isNotEmpty()) {
                return SourcePlan.MaxSysfs(chosen.toTypedArray())
            }
        }

        if (readFromThermalServiceLocked(TEMP_TYPE_CPU) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_CPU)
        }

        if (bridgeFallbackReader?.invoke(BatteryTempSource.CPU_MAX.code)?.let(::isValidTempC) == true) {
            return SourcePlan.Bridge
        }

        return SourcePlan.None
    }

    private fun resolveGpuPlanLocked(): SourcePlan {
        val zones = getZoneMapLocked()
        if (zones.isNotEmpty()) {
            val candidates = ArrayList<String>(8)
            for ((type, path) in zones) {
                val lower = type.lowercase()
                if (GPU_REGEX.matches(lower)) {
                    candidates.add(path)
                }
            }
            val chosen = probeScaledSensors(candidates)
            if (chosen.isNotEmpty()) {
                return SourcePlan.MaxSysfs(chosen.toTypedArray())
            }
        }

        if (readFromThermalServiceLocked(TEMP_TYPE_GPU) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_GPU)
        }

        if (bridgeFallbackReader?.invoke(BatteryTempSource.GPU.code)?.let(::isValidTempC) == true) {
            return SourcePlan.Bridge
        }

        return SourcePlan.None
    }

    private fun parseVirtualFormulaPlanLocked(): SourcePlan.FormulaSysfs? {
        val confFile = formulaConfCandidates.firstOrNull { File(it).canRead() } ?: return null
        val text = runCatching { File(confFile).readText() }.getOrNull() ?: return null
        val zones = getZoneMapLocked()
        if (zones.isEmpty()) return null

        val sections = parseThermalConfSections(text)
        val root = sections[FORMULA_ROOT_SECTION] ?: return null
        val childNames = root["sensors"]?.takeIf { it.isNotEmpty() } ?: return null
        val math = root["math"]?.firstOrNull()?.toIntOrNull() ?: MATH_MAX

        val uniquePathIndex = LinkedHashMap<String, Int>()
        val terms = ArrayList<FormulaTerm>(childNames.size)

        for (childName in childNames) {
            val sec = sections[childName] ?: return null
            val algo = sec["algo_type"]?.firstOrNull()?.lowercase() ?: return null
            if (algo != "virtual") return null
            val sensorNames = sec["sensors"] ?: return null
            val weightsStr = sec["weight"] ?: return null
            if (sensorNames.isEmpty() || sensorNames.size != weightsStr.size) return null

            val weightSum = sec["weight_sum"]?.firstOrNull()?.toLongOrNull()?.takeIf { it != 0L } ?: 1000L
            val compensation = sec["compensation"]?.firstOrNull()?.toLongOrNull() ?: 0L

            val indices = IntArray(sensorNames.size)
            val weights = LongArray(sensorNames.size)
            for (i in sensorNames.indices) {
                val path = zones[sensorNames[i]] ?: zones[sensorNames[i].lowercase()] ?: return null
                val idx = uniquePathIndex.getOrPut(path) { uniquePathIndex.size }
                indices[i] = idx
                weights[i] = weightsStr[i].toLongOrNull() ?: return null
            }
            terms.add(FormulaTerm(indices, weights, weightSum, compensation))
        }

        if (uniquePathIndex.isEmpty() || terms.isEmpty()) return null
        val sensors = ArrayList<ScaledSensor>(uniquePathIndex.size)
        for (path in uniquePathIndex.keys) {
            // Lock each formula input sensor's unit once so readings never jump across thresholds.
            val sensor = probeScaledSensor(path) ?: return null
            sensors.add(sensor)
        }
        return SourcePlan.FormulaSysfs(
            sensors = sensors.toTypedArray(),
            terms = terms.toTypedArray(),
            math = math
        )
    }

    private fun parseThermalConfSections(content: String): Map<String, Map<String, List<String>>> {
        val sections = HashMap<String, MutableMap<String, List<String>>>()
        var current: MutableMap<String, List<String>>? = null
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith('#')) continue
            if (line.startsWith('[') && line.endsWith(']') && line.length > 2) {
                val name = line.substring(1, line.length - 1).trim()
                current = sections.getOrPut(name) { HashMap() }
                continue
            }
            val map = current ?: continue
            val parts = line.split(WHITESPACE_REGEX)
            if (parts.size >= 2) {
                map[parts[0].lowercase()] = parts.subList(1, parts.size)
            }
        }
        return sections
    }

    private fun getZoneMapLocked(): Map<String, String> {
        zoneMap?.let { return it }
        val result = LinkedHashMap<String, String>()
        val entries = runCatching { thermalRootDir.listFiles() }.getOrNull()
        if (entries != null) {
            for (dir in entries) {
                val name = dir.name
                if (!name.startsWith("thermal_zone")) continue
                val typeFile = File(dir, "type")
                val tempFile = File(dir, "temp")
                val type = runCatching {
                    if (!typeFile.canRead() || !tempFile.canRead()) return@runCatching null
                    typeFile.readText().trim().takeIf { it.isNotEmpty() }
                }.getOrNull() ?: continue
                result[type] = tempFile.path
                val lower = type.lowercase()
                if (lower != type && lower !in result) {
                    result[lower] = tempFile.path
                }
            }
        }
        zoneMap = result
        return result
    }

    private fun probeScaledSensors(paths: List<String>): List<ScaledSensor> {
        if (paths.isEmpty()) return emptyList()
        val distinct = paths.distinct()
        val valid = ArrayList<ScaledSensor>(distinct.size)
        for (p in distinct) {
            probeScaledSensor(p)?.let(valid::add)
        }
        return valid
    }

    private fun probeScaledSensor(path: String): ScaledSensor? {
        val raw = readRawDirect(path) ?: return null
        val unit = UnitScale.inferFromInitialRaw(raw) ?: return null
        val tempC = unit.toTempC(raw)
        return if (isValidTempC(tempC)) ScaledSensor(path, unit) else null
    }

    private fun readFormulaLocked(sourceCode: Int, plan: SourcePlan.FormulaSysfs): Float? {
        val sensors = plan.sensors
        val scratch = plan.rawScratch
        ensureChannelsLocked(sourceCode, sensors.size)

        for (i in sensors.indices) {
            val sensor = sensors[i]
            val raw = readSingleRawLocked(sourceCode, sensor.path, i) ?: return null
            scratch[i] = sensor.unit.toMilliC(raw)
        }

        val terms = plan.terms
        var agg = 0L
        var sum = 0L
        for (tIdx in terms.indices) {
            val term = terms[tIdx]
            var acc = 0L
            val sIdx = term.sensorIndices
            val w = term.weights
            for (j in sIdx.indices) {
                acc += w[j] * scratch[sIdx[j]]
            }
            val valMilli = acc / term.weightSum + term.compensation
            if (tIdx == 0) {
                agg = valMilli
                sum = valMilli
            } else {
                sum += valMilli
                when (plan.math) {
                    MATH_MIN -> if (valMilli < agg) agg = valMilli
                    MATH_MAX -> if (valMilli > agg) agg = valMilli
                    else -> if (valMilli > agg) agg = valMilli
                }
            }
        }

        val finalMilli = if (plan.math == MATH_AVG) sum / terms.size else agg
        val tempC = UnitScale.MILLI_C.toTempC(finalMilli)
        return tempC.takeIf(::isValidTempC)
    }

    private fun readMaxSysfsLocked(sourceCode: Int, plan: SourcePlan.MaxSysfs): Float? {
        val sensors = plan.sensors
        ensureChannelsLocked(sourceCode, sensors.size)

        var maxC = Float.NEGATIVE_INFINITY
        for (i in sensors.indices) {
            val sensor = sensors[i]
            val raw = readSingleRawLocked(sourceCode, sensor.path, i) ?: continue
            val tempC = sensor.unit.toTempC(raw)
            if (isValidTempC(tempC) && tempC > maxC) {
                maxC = tempC
            }
        }
        return if (maxC.isFinite()) maxC else null
    }

    private fun readSingleRawLocked(sourceCode: Int, path: String, slot: Int): Long? {
        if (!keepOpen || activeSourceCode != sourceCode || slot >= activeChannels.size) {
            return readRawDirect(path)
        }
        var ch = activeChannels[slot]
        if (ch == null || !ch.isOpen) {
            ch = runCatching { RandomAccessFile(path, "r").channel }.getOrNull() ?: return null
            activeChannels[slot] = ch
        }
        return try {
            readByteBuf.clear()
            val n = ch.read(readByteBuf, 0L)
            if (n <= 0) null else parseLongAscii(readBuf, n)
        } catch (_: Throwable) {
            runCatching { ch.close() }
            activeChannels[slot] = null
            null
        }
    }

    private fun readRawDirect(path: String): Long? = try {
        RandomAccessFile(path, "r").use { raf ->
            readByteBuf.clear()
            val n = raf.channel.read(readByteBuf, 0L)
            if (n <= 0) null else parseLongAscii(readBuf, n)
        }
    } catch (_: Throwable) {
        null
    }

    private fun readFromThermalServiceLocked(type: Int): Float? {
        thermalServiceReader?.let { reader ->
            return reader(type)?.takeIf(::isValidTempC)
        }
        if (thermalServiceDenied) return null
        ensureThermalServiceHandles()
        val svc = thermalServiceObj ?: return null
        val method = getTempsWithTypeMethod ?: return null
        val valueMethod = tempGetValueMethod ?: return null
        return try {
            val arr = method.invoke(svc, type) as? Array<*> ?: return null
            var maxC = Float.NEGATIVE_INFINITY
            for (item in arr) {
                if (item == null) continue
                val v = (valueMethod.invoke(item) as? Float) ?: continue
                if (isValidTempC(v) && v > maxC) {
                    maxC = v
                }
            }
            if (maxC.isFinite()) maxC else null
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            if (cause is SecurityException) {
                thermalServiceDenied = true
            }
            null
        }
    }

    private fun ensureThermalServiceHandles() {
        if (thermalServiceChecked) return
        thermalServiceChecked = true
        runCatching {
            val smCls = Class.forName("android.os.ServiceManager")
            val getService = smCls.getDeclaredMethod("getService", String::class.java).apply {
                isAccessible = true
            }
            val binder = getService.invoke(null, "thermalservice") as? IBinder ?: return
            val stubCls = Class.forName("android.os.IThermalService\$Stub")
            val asInterface = stubCls.getMethod("asInterface", IBinder::class.java)
            val svc = asInterface.invoke(null, binder) ?: return
            val getTemps = svc.javaClass.getMethod("getCurrentTemperaturesWithType", Int::class.javaPrimitiveType)
            val tempCls = Class.forName("android.os.Temperature")
            val getValue = tempCls.getMethod("getValue")
            thermalServiceObj = svc
            getTempsWithTypeMethod = getTemps
            tempGetValueMethod = getValue
        }
    }

    /** Fixed unit multiplier locked once per sensor node at discovery time. */
    internal enum class UnitScale(val toMilliFactor: Long, val divisor: Float) {
        MILLI_C(1L, 1000f),
        DECI_C(100L, 10f),
        DEGREE_C(1000L, 1f);

        fun toMilliC(raw: Long): Long = raw * toMilliFactor
        fun toTempC(raw: Long): Float = raw / divisor

        companion object {
            fun inferFromInitialRaw(raw: Long): UnitScale? {
                val a = abs(raw)
                return when {
                    a in 1000L..135_000L -> MILLI_C
                    a in 150L..999L -> DECI_C
                    a in 1L..134L -> DEGREE_C
                    else -> null
                }
            }
        }
    }

    private class ScaledSensor(val path: String, val unit: UnitScale)

    private class FormulaTerm(
        val sensorIndices: IntArray,
        val weights: LongArray,
        val weightSum: Long,
        val compensation: Long
    )

    private class CachedPlan(
        val plan: SourcePlan,
        val retryAtMs: Long = 0L,
        var consecutiveFailures: Int = 0
    )

    private sealed class SourcePlan {
        data object None : SourcePlan()
        class SingleSysfs(val sensor: ScaledSensor, val label: String) : SourcePlan()
        class MaxSysfs(val sensors: Array<ScaledSensor>) : SourcePlan()
        class FormulaSysfs(
            val sensors: Array<ScaledSensor>,
            val terms: Array<FormulaTerm>,
            val math: Int,
            val rawScratch: LongArray = LongArray(sensors.size)
        ) : SourcePlan()
        class ThermalService(val type: Int) : SourcePlan()
        data object Bridge : SourcePlan()
    }

    companion object {
        internal const val TEMP_TYPE_CPU = 0
        internal const val TEMP_TYPE_GPU = 1
        internal const val TEMP_TYPE_SKIN = 3

        private const val MATH_MAX = 0
        private const val MATH_MIN = 1
        private const val MATH_AVG = 2

        const val DEFAULT_RETRY_COOLDOWN_MS = 30_000L
        const val DEFAULT_MAX_CONSECUTIVE_FAILURES = 2

        private const val FORMULA_ROOT_SECTION = "VIRTUAL-SENSOR-FORMULA"
        private const val DEFAULT_BOARD_SENSOR_PATH = "/sys/class/thermal/thermal_message/board_sensor_temp"
        private val DEFAULT_FORMULA_CONF_CANDIDATES = arrayOf(
            "/odm/etc/thermal-chg-only.conf",
            "/vendor/etc/thermal-chg-only.conf"
        )

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val CPU_CORE_REGEX = Regex("^cpu-\\d+(-\\d+)*$|^cpu\\d+$")
        private val GPU_REGEX = Regex("^gpuss-\\d+$|^gpu-\\d+(-\\d+)*$|^gpu\\d+$|^gpu_therm$|^gpu-therm$|^mtktsgpu$|^kgsl.*|^mali.*")

        internal fun parseLongAscii(bytes: ByteArray, length: Int): Long? {
            var i = 0
            while (i < length && bytes[i] <= 32) i++
            if (i >= length) return null
            var neg = false
            val first = bytes[i]
            if (first == '-'.code.toByte()) {
                neg = true
                i++
            } else if (first == '+'.code.toByte()) {
                i++
            }
            if (i >= length) return null
            var acc = 0L
            var digits = 0
            while (i < length) {
                val b = bytes[i]
                if (b in '0'.code.toByte()..'9'.code.toByte()) {
                    acc = acc * 10L + (b - '0'.code.toByte())
                    digits++
                    i++
                } else {
                    break
                }
            }
            if (digits == 0) return null
            return if (neg) -acc else acc
        }

        internal fun isValidTempC(tempC: Float): Boolean =
            tempC.isFinite() && tempC > -10f && tempC < 135f
    }
}
