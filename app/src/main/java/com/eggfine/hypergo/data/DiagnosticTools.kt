package com.eggfine.hypergo.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.FrameworkStatus
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

object LauncherIconHelper {
    private const val LAUNCHER_ALIAS = "com.eggfine.hypergo.MainActivityLauncher"

    fun setHidden(context: Context, hidden: Boolean): Boolean {
        return runCatching {
            val pm = context.packageManager
            val component = ComponentName(context.packageName, LAUNCHER_ALIAS)
            val newState = if (hidden) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            pm.setComponentEnabledSetting(component, newState, PackageManager.DONT_KILL_APP)
            true
        }.getOrDefault(false)
    }

    fun isHidden(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            val component = ComponentName(context.packageName, LAUNCHER_ALIAS)
            pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }.getOrDefault(false)
    }
}

data class DiagnosticLogSnapshot(
    val moduleLogs: String,
    val fuseEvents: List<String>,
    val usedRoot: Boolean,
    /** Hooks whose fuse is blown in a process that is still running; `null` when that is unknown. */
    val trippedHooks: Set<String>?
)

data class ShellCommandOutput(
    val exitCode: Int,
    val output: String
)

object DiagnosticTools {

    private val SU_CANDIDATES = listOf(
        "su",
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/debug_ramdisk/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
        "/data/adb/magisk/su"
    )

    private const val LOG_FOUND = "__HYPERGO_LOG_FOUND__"
    private const val RUNNING = "__RUNNING__"
    private val TRIP_PATTERN = Regex("""event=circuit_breaker_tripped .*?target=(\S+) .*?reason=process=(\S+) pid=(\d+)""")

    const val LAUNCHER_FUSE_FILE = "/data/user_de/0/com.miui.home/cache/hypergo_native_fuse"
    const val FUSE_TRIPPED = "__FUSE_TRIPPED__"

    private const val MAX_CAPTURED_CHARS = 512 * 1024
    const val EXIT_SU_UNAVAILABLE = -2
    const val EXIT_TIMEOUT = -1

    suspend fun collectLogs(maxLines: Int = 220): DiagnosticLogSnapshot = withContext(Dispatchers.IO) {
        val perSourceLines = maxLines.coerceIn(60, 500)
        val rootCmd = buildString {
            append("for f in \$(ls -1t /data/adb/lspd/log/modules*.log /data/adb/lspd/log.old/modules*.log 2>/dev/null); do ")
            append("if [ -s \"\$f\" ]; then ")
            append("echo \"=== LSPosed Module Log (\$f) ===\"; ")
            append("grep -E 'HyperGO|com\\.eggfine\\.hypergo|LSM-' \"\$f\" 2>/dev/null | tail -n $perSourceLines; ")
            append("break; fi; done; ")
            append("echo \"=== System Logcat ===\"; ")
            append("logcat -d -v time -t $perSourceLines -s HyperGO:V HyperGO_DI:V HyperGO_About:V Xposed:I LSPosed:I 2>/dev/null")
        }
        val rootResult = executeShell(rootCmd, useRoot = true, timeoutSec = 8)
        val usedRoot = rootResult.exitCode == 0
        val raw = if (usedRoot && hasMeaningfulLogLines(rootResult.output)) {
            rootResult.output
        } else {
            val localLogcat = executeShell(
                "logcat -d -v time -t $perSourceLines -s HyperGO:V HyperGO_DI:V HyperGO_About:V",
                useRoot = false,
                timeoutSec = 4
            ).output
            when {
                hasMeaningfulLogLines(localLogcat) -> localLogcat
                usedRoot -> rootResult.output
                else -> ""
            }
        }
        val lines = raw.lines()
        val fuseLines = lines.filter { line ->
            line.contains("LSM-FUSE") ||
                line.contains("LSM-HOOK") ||
                line.contains("LSM-CL-") ||
                line.contains("LSM-CFG-") ||
                line.contains("strategy_failed") ||
                line.contains("circuit_breaker")
        }
        val emptyHint = if (!usedRoot && rootResult.exitCode == EXIT_SU_UNAVAILABLE) {
            HyperGoApp.str(R.string.log_empty_no_root)
        } else {
            HyperGoApp.str(R.string.log_empty)
        }
        DiagnosticLogSnapshot(
            moduleLogs = raw.takeIf { hasMeaningfulLogLines(it) } ?: emptyHint,
            fuseEvents = fuseLines,
            usedRoot = usedRoot,
            trippedHooks = readTrippedHooks()
        )
    }

    /**
     * The fuse lives in the memory of each hooked process, so its state is read from the log: a trip
     * holds until the process that reported it ends. `null` when root or the log is missing.
     */
    suspend fun readTrippedHooks(): Set<String>? = withContext(Dispatchers.IO) {
        val log = "cat /data/adb/lspd/log/modules*.log 2>/dev/null"
        val result = executeShell(
            command = "$log | grep -qE 'HyperGO|com\\.eggfine\\.hypergo' && echo $LOG_FOUND; " +
                "trips=\$($log | grep 'code=LSM-FUSE-001' | tail -n 200); echo \"\$trips\"; " +
                "for p in \$(echo \"\$trips\" | grep -oE ' pid=[0-9]+' | cut -d= -f2 | sort -u); do " +
                "[ -r /proc/\$p/cmdline ] && echo \"$RUNNING \$p \$(tr '\\0' ' ' < /proc/\$p/cmdline)\"; done; true",
            useRoot = true,
            timeoutSec = 8
        )
        if (result.exitCode == 0) parseTrippedHooks(result.output) else null
    }

    /** Whether the launcher crashed twice, so that its native hooks stay off. `null` without root. */
    suspend fun isLauncherFuseTripped(): Boolean? {
        val result = runRootCommand("grep -q '^tripped=1' $LAUNCHER_FUSE_FILE 2>/dev/null && echo $FUSE_TRIPPED; true")
        return if (result.exitCode == 0) FUSE_TRIPPED in result.output else null
    }

    internal fun parseTrippedHooks(output: String): Set<String>? {
        val lines = output.lines().map { it.trim() }
        if (LOG_FOUND !in lines) return null
        val running = lines.filter { it.startsWith(RUNNING) }
            .map { it.removePrefix(RUNNING).trim().split(' ').take(2) }
            .toSet()
        return lines.mapNotNull { TRIP_PATTERN.find(it)?.destructured }
            .filter { (_, process, pid) -> listOf(pid, process) in running }
            .map { (target) -> target }
            .toSortedSet()
    }

    private fun hasMeaningfulLogLines(text: String): Boolean {
        return text.lineSequence().any { line ->
            val t = line.trim()
            t.isNotEmpty() &&
                !t.startsWith("--------- beginning of") &&
                !t.startsWith("=== ")
        }
    }

    suspend fun clearLogcat(): Boolean = withContext(Dispatchers.IO) {
        executeShell("logcat -c", useRoot = true, timeoutSec = 5).exitCode == 0
    }

    suspend fun runRootCommand(command: String): ShellCommandOutput = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return@withContext ShellCommandOutput(0, "")
        }
        executeShell(trimmed, useRoot = true, timeoutSec = 12)
    }

    fun buildDiagnosticReport(
        framework: FrameworkStatus,
        logs: DiagnosticLogSnapshot?,
        activeStatusBarGroups: Int
    ): String {
        val cache = ReflectHelper.cacheStats()
        val tripped = when (val hooks = logs?.trippedHooks) {
            null -> "unknown"
            else -> "${hooks.size} ${hooks.joinToString(",")}".trim()
        }
        return buildString {
            appendLine("=== HyperGO Diagnostic Report ===")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.BRAND} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Framework: ${if (framework.isBound) "${framework.frameworkName} API ${framework.apiVersion}" else "Unbound"}")
            appendLine("Active Scopes (${framework.scopes.size}): ${framework.scopes.joinToString(", ")}")
            appendLine("Running Targets: ${framework.runningTargetCount}")
            appendLine("Active StatusBar Groups: $activeStatusBarGroups")
            appendLine("Reflect Cache (UI process): classes=${cache.classes} fields=${cache.fields} methods=${cache.methods}")
            appendLine("SafeModeFuse: enabled=${SafeModeFuse.enabled} threshold=${SafeModeFuse.threshold} tripped=$tripped")
            appendLine()
            appendLine("--- Recent Logs ---")
            appendLine(logs?.moduleLogs.orEmpty().takeLast(6000))
        }
    }

    internal fun executeShell(command: String, useRoot: Boolean, timeoutSec: Long = 10): ShellCommandOutput {
        if (!useRoot) {
            return runProcessWithDrain(listOf("sh", "-c", command), timeoutSec)
        }
        var lastError: String? = null
        for (suBin in SU_CANDIDATES) {
            if (suBin.startsWith("/") && suBin != "/system/bin/su") {
                // Skip obvious non-existent fallback paths unless they are readable or executable
                val f = File(suBin)
                if (!f.exists() && suBin != "/sbin/su" && suBin != "/system/xbin/su") {
                    continue
                }
            }
            val res = runProcessWithDrain(listOf(suBin, "-c", command), timeoutSec)
            if (res.exitCode != EXIT_SU_UNAVAILABLE) {
                return res
            }
            lastError = res.output
        }
        val hint = HyperGoApp.str(R.string.su_unavailable)
        val detail = lastError?.takeIf { it.isNotBlank() }
        return ShellCommandOutput(
            EXIT_SU_UNAVAILABLE,
            if (detail != null) HyperGoApp.str(R.string.text_with_detail, hint, detail) else hint
        )
    }

    private fun runProcessWithDrain(argv: List<String>, timeoutSec: Long): ShellCommandOutput {
        val proc = try {
            ProcessBuilder(argv)
                .redirectErrorStream(true)
                .start()
        } catch (e: IOException) {
            return ShellCommandOutput(EXIT_SU_UNAVAILABLE, e.message ?: "ENOENT")
        } catch (t: Throwable) {
            return ShellCommandOutput(EXIT_SU_UNAVAILABLE, t.message ?: "spawn failed")
        }

        // Immediately close stdin so su / shell subcommands never wait on standard input
        runCatching { proc.outputStream.close() }

        val buffer = StringBuilder()
        val readerThread = Thread({
            runCatching {
                InputStreamReader(proc.inputStream, Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(4096)
                    while (true) {
                        val n = reader.read(chunk)
                        if (n < 0) break
                        if (buffer.length < MAX_CAPTURED_CHARS) {
                            val room = (MAX_CAPTURED_CHARS - buffer.length).coerceAtMost(n)
                            buffer.append(chunk, 0, room)
                        }
                    }
                }
            }
        }, "HyperGO-ShellDrain").apply {
            isDaemon = true
            start()
        }

        return try {
            val finished = proc.waitFor(timeoutSec.coerceAtLeast(1L), TimeUnit.SECONDS)
            if (!finished) {
                runCatching { proc.destroyForcibly() }
                runCatching { proc.inputStream.close() }
                runCatching { readerThread.join(300) }
                ShellCommandOutput(EXIT_TIMEOUT, HyperGoApp.str(R.string.command_timed_out, timeoutSec))
            } else {
                runCatching { readerThread.join(800) }
                runCatching { proc.inputStream.close() }
                ShellCommandOutput(proc.exitValue(), buffer.toString().trim())
            }
        } catch (t: Throwable) {
            runCatching { proc.destroyForcibly() }
            runCatching { proc.inputStream.close() }
            ShellCommandOutput(EXIT_TIMEOUT, t.message ?: HyperGoApp.str(R.string.command_failed))
        }
    }
}
