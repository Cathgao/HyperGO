package com.eggfine.hypergo.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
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


    const val LAUNCHER_FUSE_FILE = "/data/user_de/0/com.miui.home/cache/hypergo_native_fuse"
    const val LAUNCHER_LOG_FILE = "/data/user_de/0/com.miui.home/cache/hypergo_native_probe.log"
    const val FUSE_TRIPPED = "__FUSE_TRIPPED__"

    private const val MAX_CAPTURED_CHARS = 512 * 1024
    const val EXIT_SU_UNAVAILABLE = -2
    const val EXIT_TIMEOUT = -1

    /** Whether the launcher crashed twice, so that its native hooks stay off. `null` without root. */
    suspend fun isLauncherFuseTripped(): Boolean? {
        val result = runRootCommand("grep -q '^tripped=1' $LAUNCHER_FUSE_FILE 2>/dev/null && echo $FUSE_TRIPPED; true")
        return if (result.exitCode == 0) FUSE_TRIPPED in result.output else null
    }

    suspend fun runRootCommand(command: String): ShellCommandOutput = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return@withContext ShellCommandOutput(0, "")
        }
        executeShell(trimmed, useRoot = true, timeoutSec = 12)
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
