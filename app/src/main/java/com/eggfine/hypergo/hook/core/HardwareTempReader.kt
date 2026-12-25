package com.eggfine.hypergo.hook.core

import android.os.IBinder
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Method
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.abs

/**
 * Low-overhead hardware temperature reader shared between SystemUI (`BatteryHookStrategy`),
 * `system_server` (`SystemBridge`), and the HyperGO app (fallback probe/preview).
 *
 * Design goals:
 * - Zero shell / `su` subprocesses.
 * - One-time discovery of thermal zone paths & `VIRTUAL-SENSOR-FORMULA` definition.
 * - Deduplicated sysfs reads with reused 32-byte `ByteBuffer` and allocation-free ASCII parsing.
 * - Optional persistent `FileChannel`s (`pread(0)`) for the single active polling source only,
 *   released immediately via [release] on detach, screen off, disable, or source change.
 * - Seamless fallback to `IThermalService.getCurrentTemperaturesWithType(type)` when sysfs
 *   is blocked by SELinux (e.g., privileged `system_app` / `system_server`).
 */
class HardwareTempReader(private val keepOpen: Boolean = true) {

    private val lock = Any()
    private val readBuf = ByteArray(32)
    private val readByteBuf = ByteBuffer.wrap(readBuf)

    @Volatile
    private var zoneMap: Map<String, String>? = null

    private val plans = HashMap<Int, SourcePlan>(4)
    private var activeSourceCode: Int = -1
    private var activeChannels: Array<FileChannel?> = emptyArray()

    // Cached IThermalService reflection handles (lazy, guarded against SecurityException spam)
    @Volatile
    private var thermalServiceChecked = false
    @Volatile
    private var thermalServiceObj: Any? = null
    @Volatile
    private var getTempsWithTypeMethod: Method? = null
    @Volatile
    private var tempGetValueMethod: Method? = null
    @Volatile
    private var thermalServiceDenied = false

    /**
     * Probes every known temperature source once and returns a bitmask of
     * `1 shl BatteryTempSource.code`.
     * `BATTERY` is always marked available because `ACTION_BATTERY_CHANGED` requires no extra access.
     */
    fun probeAvailableMask(): Int = synchronized(lock) {
        var mask = 1 shl BatteryTempSource.BATTERY.code
        for (src in BatteryTempSource.entries) {
            if (src == BatteryTempSource.BATTERY) continue
            val plan = getOrResolvePlanLocked(src.code)
            if (plan !is SourcePlan.None) {
                mask = mask or (1 shl src.code)
            }
        }
        // Release any temporary probe handles; channels are opened only for the active polling source.
        closeChannelsLocked()
        mask
    }

    /** Returns a short human-readable description of the resolved backend for [sourceCode]. */
    fun describeBackend(sourceCode: Int): String = synchronized(lock) {
        if (sourceCode == BatteryTempSource.BATTERY.code) return "BATTERY_INTENT"
        when (val p = getOrResolvePlanLocked(sourceCode)) {
            is SourcePlan.FormulaSysfs -> "FORMULA_SYSFS(${p.paths.size},math=${p.math})"
            is SourcePlan.SingleSysfs -> "SINGLE_SYSFS(${p.label})"
            is SourcePlan.MaxSysfs -> "SYSFS_MAX(${p.paths.size})"
            is SourcePlan.ThermalService -> "THERMAL_SERVICE(type=${p.type})"
            SourcePlan.None -> "NONE"
        }
    }

    /**
     * Reads the current temperature in degrees Celsius for [sourceCode], or `null` if unavailable.
     * For [BatteryTempSource.BATTERY], always returns `null` (caller uses `ACTION_BATTERY_CHANGED`).
     */
    fun readTempC(sourceCode: Int): Float? = synchronized(lock) {
        if (sourceCode == BatteryTempSource.BATTERY.code) return null
        val plan = getOrResolvePlanLocked(sourceCode)
        if (plan is SourcePlan.None) return null

        val value = when (plan) {
            is SourcePlan.FormulaSysfs -> readFormulaLocked(sourceCode, plan)
            is SourcePlan.SingleSysfs -> {
                val raw = readSingleRawLocked(sourceCode, plan.path, 0, totalSlots = 1)
                raw?.let(::normalizeRawTempC)?.takeIf(::isValidTempC)
            }
            is SourcePlan.MaxSysfs -> readMaxSysfsLocked(sourceCode, plan)
            is SourcePlan.ThermalService -> readFromThermalServiceLocked(plan.type)
            SourcePlan.None -> null
        }

        if (!keepOpen) {
            closeChannelsLocked()
        }
        value
    }

    /** Closes any open `FileChannel`s immediately (call on detach, screen off, or source disable). */
    fun release() = synchronized(lock) {
        closeChannelsLocked()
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
        plans[sourceCode]?.let { return it }
        val resolved = when (BatteryTempSource.fromCode(sourceCode)) {
            BatteryTempSource.BATTERY -> SourcePlan.None
            BatteryTempSource.VIRTUAL_SKIN -> resolveVirtualSkinPlanLocked()
            BatteryTempSource.CPU_MAX -> resolveCpuPlanLocked()
            BatteryTempSource.GPU -> resolveGpuPlanLocked()
        }
        plans[sourceCode] = resolved
        return resolved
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
        val boardSensorPath = "/sys/class/thermal/thermal_message/board_sensor_temp"
        if (tryReadValidTempOnce(boardSensorPath) != null) {
            return SourcePlan.SingleSysfs(boardSensorPath, "board_sensor_temp")
        }

        // 3. Android IThermalService TYPE_SKIN fallback
        if (readFromThermalServiceLocked(TEMP_TYPE_SKIN) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_SKIN)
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
            val chosen = filterReadableTempPaths(tier1).ifEmpty { filterReadableTempPaths(tier2) }
            if (chosen.isNotEmpty()) {
                return SourcePlan.MaxSysfs(chosen.toTypedArray())
            }
        }

        if (readFromThermalServiceLocked(TEMP_TYPE_CPU) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_CPU)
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
            val chosen = filterReadableTempPaths(candidates)
            if (chosen.isNotEmpty()) {
                return SourcePlan.MaxSysfs(chosen.toTypedArray())
            }
        }

        if (readFromThermalServiceLocked(TEMP_TYPE_GPU) != null) {
            return SourcePlan.ThermalService(TEMP_TYPE_GPU)
        }
        return SourcePlan.None
    }

    private fun parseVirtualFormulaPlanLocked(): SourcePlan.FormulaSysfs? {
        val confFile = FORMULA_CONF_CANDIDATES.firstOrNull { File(it).canRead() } ?: return null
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
        val paths = uniquePathIndex.keys.toTypedArray()
        return SourcePlan.FormulaSysfs(
            paths = paths,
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
        val root = File("/sys/class/thermal")
        val entries = runCatching { root.listFiles() }.getOrNull()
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

    private fun filterReadableTempPaths(paths: List<String>): List<String> {
        if (paths.isEmpty()) return emptyList()
        val distinct = paths.distinct()
        val valid = ArrayList<String>(distinct.size)
        for (p in distinct) {
            if (tryReadValidTempOnce(p) != null) {
                valid.add(p)
            }
        }
        return valid
    }

    private fun tryReadValidTempOnce(path: String): Float? {
        val raw = readRawDirect(path) ?: return null
        return normalizeRawTempC(raw).takeIf(::isValidTempC)
    }

    private fun readFormulaLocked(sourceCode: Int, plan: SourcePlan.FormulaSysfs): Float? {
        val paths = plan.paths
        val scratch = plan.rawScratch
        ensureChannelsLocked(sourceCode, paths.size)

        for (i in paths.indices) {
            val raw = readSingleRawLocked(sourceCode, paths[i], i, paths.size) ?: return null
            scratch[i] = normalizeRawToMilliC(raw)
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
        val tempC = finalMilli / 1000f
        return tempC.takeIf(::isValidTempC)
    }

    private fun readMaxSysfsLocked(sourceCode: Int, plan: SourcePlan.MaxSysfs): Float? {
        val paths = plan.paths
        ensureChannelsLocked(sourceCode, paths.size)

        var maxC = Float.NEGATIVE_INFINITY
        for (i in paths.indices) {
            val raw = readSingleRawLocked(sourceCode, paths[i], i, paths.size) ?: continue
            val tempC = normalizeRawTempC(raw)
            if (isValidTempC(tempC) && tempC > maxC) {
                maxC = tempC
            }
        }
        return if (maxC.isFinite()) maxC else null
    }

    private fun readSingleRawLocked(sourceCode: Int, path: String, slot: Int, totalSlots: Int): Long? {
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

    private class FormulaTerm(
        val sensorIndices: IntArray,
        val weights: LongArray,
        val weightSum: Long,
        val compensation: Long
    )

    private sealed class SourcePlan {
        data object None : SourcePlan()
        class SingleSysfs(val path: String, val label: String) : SourcePlan()
        class MaxSysfs(val paths: Array<String>) : SourcePlan()
        class FormulaSysfs(
            val paths: Array<String>,
            val terms: Array<FormulaTerm>,
            val math: Int,
            val rawScratch: LongArray = LongArray(paths.size)
        ) : SourcePlan()
        class ThermalService(val type: Int) : SourcePlan()
    }

    companion object {
        private const val TEMP_TYPE_CPU = 0
        private const val TEMP_TYPE_GPU = 1
        private const val TEMP_TYPE_SKIN = 3

        private const val MATH_MAX = 0
        private const val MATH_MIN = 1
        private const val MATH_AVG = 2

        private const val FORMULA_ROOT_SECTION = "VIRTUAL-SENSOR-FORMULA"
        private val FORMULA_CONF_CANDIDATES = arrayOf(
            "/odm/etc/thermal-chg-only.conf",
            "/vendor/etc/thermal-chg-only.conf"
        )

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val CPU_CORE_REGEX = Regex("^cpu-\\d+(-\\d+)*$|^cpu\\d+$")
        private val GPU_REGEX = Regex("^gpuss-\\d+$|^gpu-\\d+(-\\d+)*$|^gpu\\d+$|^gpu_therm$|^gpu-therm$|^mtktsgpu$|^kgsl.*|^mali.*")

        private fun parseLongAscii(bytes: ByteArray, length: Int): Long? {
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

        private fun normalizeRawToMilliC(raw: Long): Long {
            val a = abs(raw)
            return when {
                a >= 1000L -> raw
                a >= 150L -> raw * 100L
                else -> raw * 1000L
            }
        }

        private fun normalizeRawTempC(raw: Long): Float {
            val a = abs(raw)
            return when {
                a >= 1000L -> raw / 1000f
                a >= 150L -> raw / 10f
                else -> raw.toFloat()
            }
        }

        private fun isValidTempC(tempC: Float): Boolean =
            tempC.isFinite() && tempC > -10f && tempC < 135f
    }
}
