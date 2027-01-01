package com.eggfine.hypergo.data

import com.eggfine.hypergo.data.RunningTargetInfo
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.SystemBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What the hooked apps said about HyperGO in them, since they started. */
data class HookReports(
    val processes: List<ProcessReport> = emptyList(),
    /** Every process HyperGO is loaded in, as LSPosed knows them; empty when it does not say. */
    val targets: List<RunningTargetInfo> = emptyList(),
    val paused: List<PausedTarget> = emptyList()
) {
    /**
     * Whether nothing of [packages] is left from before [time]. What is not running at all counts as well,
     * as it reads the settings when it starts. `false` when it is not known.
     */
    fun startedAfter(packages: Set<String>, time: Long): Boolean {
        if (targets.isEmpty()) return false
        fun isOneOf(process: String) = packages.any { process == it || process.startsWith("$it:") }
        val own = processes.filter { it.isAlive && it.packageName in packages }
        if (SYSTEM in packages && own.none { it.packageName == SYSTEM }) return false
        val silent = targets.any { target -> isOneOf(target.processName) && processes.none { it.pid == target.pid } }
        return !silent && own.all { it.started > time }
    }

    fun remarkOf(featureId: String): String =
        processes.filter { it.isAlive }.flatMap { it.features }.firstOrNull { it.id == featureId }?.remark.orEmpty()

    companion object {
        /**
         * Asks the system, which needs no root. `null` when it does not answer: HyperGO is not in the
         * system, or it is an older version there until the phone restarts.
         */
        suspend fun read(): HookReports? = withContext(Dispatchers.IO) {
            val reports = askAgain(ask = SystemBridge::readReports) ?: return@withContext null
            val targets = Framework.readRunningTargets()
            val running = targets.mapTo(HashSet()) { it.pid }
            HookReports(
                targets = targets,
                processes = reports.mapNotNull { runCatching { parseProcess(JSONObject(it)) }.getOrNull() }
                    // The reports of apps that ended stay until they start again.
                    .map { it.copy(isAlive = running.isEmpty() || it.pid in running || it.packageName == SYSTEM) },
                paused = SystemBridge.readPaused()?.let { runCatching { parsePaused(JSONObject(it)) }.getOrNull() }.orEmpty()
            )
        }

        internal const val SYSTEM = "system"

        /** A single call can get lost while the phone is busy, so silence only counts when it lasts. */
        private const val ASK_AGAIN_MS = 500L

        internal suspend fun <T : Any> askAgain(waitMs: Long = ASK_AGAIN_MS, ask: () -> T?): T? =
            ask() ?: run {
                delay(waitMs)
                ask()
            }

        internal fun parseProcess(json: JSONObject) = ProcessReport(
            packageName = json.getString("package"),
            processName = json.getString("process"),
            pid = json.optInt("pid"),
            moduleVersion = json.optInt("version"),
            time = json.optLong("time"),
            started = json.optLong("started"),
            isPaused = json.optBoolean("paused"),
            features = json.optJSONArray("features").objects().mapNotNull { feature ->
                FeatureReport(
                    id = feature.getString("id"),
                    state = HookReport.State.entries.firstOrNull { it.code == feature.optString("state") } ?: return@mapNotNull null,
                    hooks = feature.optInt("hooks"),
                    missing = feature.optJSONArray("missing").strings(),
                    missed = feature.optJSONArray("missed").strings(),
                    errors = feature.optJSONArray("errors").objects().map {
                        FeatureError(it.optString("at"), it.optString("what"), it.optInt("count", 1))
                    },
                    remark = feature.optString("remark")
                )
            },
            log = json.optJSONArray("log").strings(),
            missed = json.optJSONArray("missed").strings(),
            missedMore = json.optInt("missed_more"),
            scanMs = json.optLong("scan_ms")
        )

        internal fun parsePaused(json: JSONObject) = json.keys().asSequence().map { name ->
            val pause = json.getJSONObject(name)
            PausedTarget(name, pause.optLong("time"), pause.optInt("count"), pause.optString("reason"))
        }.toList()

        private fun JSONArray?.objects() = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
        private fun JSONArray?.strings() = if (this == null) emptyList() else (0 until length()).map { getString(it) }
    }
}

data class ProcessReport(
    val packageName: String,
    val processName: String,
    val pid: Int,
    /** The version of HyperGO that runs there; an update only arrives when the process starts again. */
    val moduleVersion: Int,
    val time: Long,
    /** When the process started; 0 when it runs an older version that does not say. */
    val started: Long,
    val isPaused: Boolean,
    val features: List<FeatureReport>,
    /** Its last warnings, as "time level text". */
    val log: List<String>,
    val isAlive: Boolean = true,
    /** Like [FeatureReport.missed], where it is not known which feature asked. */
    val missed: List<String> = emptyList(),
    /** How many more there are than the report has room for. */
    val missedMore: Int = 0,
    /** How long the start took when the app had to be searched, as after an update; 0 when it had not. */
    val scanMs: Long = 0
) {
    val missedCount: Int get() = features.sumOf { it.missed.size } + missed.size + missedMore
}

/**
 * What was looked for while [processes] ran and is not there, by feature, for the developer. Features go on
 * without it, so this does not say that one does not work.
 */
fun missedIn(processes: List<ProcessReport>): String = buildList {
    processes.flatMap { it.features }.groupBy { it.id }.forEach { (id, features) ->
        val missed = features.flatMap { it.missed }.distinct()
        if (missed.isNotEmpty()) add("$id\n" + missed.joinToString("\n"))
    }
    val others = processes.flatMap { it.missed }.distinct()
    if (others.isNotEmpty()) add("unknown feature\n" + others.joinToString("\n"))
    val more = processes.sumOf { it.missedMore }
    if (more > 0) add("and $more more")
}.joinToString("\n\n")

data class FeatureReport(
    val id: String,
    val state: HookReport.State,
    val hooks: Int,
    val missing: List<String>,
    val errors: List<FeatureError>,
    /** What it could not do though it works, for its page; mostly empty. */
    val remark: String = "",
    /** What the feature only looked for while it ran. Unlike [missing] it has no influence on the [state]. */
    val missed: List<String> = emptyList()
)

data class FeatureError(val where: String, val what: String, val count: Int)

/** An app, or "system", that crashed again and again and runs without HyperGO for now. */
data class PausedTarget(val name: String, val time: Long, val count: Int, val reason: String)
