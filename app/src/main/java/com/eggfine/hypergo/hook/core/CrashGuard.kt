package com.eggfine.hypergo.hook.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.UserHandle
import android.util.AtomicFile
import io.github.libxposed.api.XposedModule
import org.json.JSONObject
import java.io.File

/**
 * Keeps HyperGO out of what keeps crashing, so that a bad hook cannot lock anybody out of the phone.
 *
 * A pause outlasts reboots and only ends when it is lifted in the app. It is not decided whether HyperGO
 * is to blame: without it the crashes either stop, or they are not its fault. Runs in `system_server`.
 */
internal object CrashGuard {
    /** The name of the system itself, as in the scopes. */
    const val SYSTEM = "system"

    private const val FILE = "/data/system/hypergo_guard.json"

    /** Where the system notes its own crashes and starts. */
    private const val DROPBOX = "/data/system/dropbox"
    private const val TOMBSTONES = "/data/tombstones"

    /** When even the bridge alone does not start, HyperGO stays out completely. */
    private const val MAX_BOOTS_WITH_BRIDGE = 5

    private const val CRASH_WINDOW_MS = 5 * 60_000L
    private const val MAX_CRASHES = 3

    enum class Boot { NORMAL, ONLY_BRIDGE, NOTHING }

    private val file = AtomicFile(File(FILE))
    private var state = JSONObject()

    /** The app can turn the protection off. */
    @Volatile
    private var isEnabled = true

    /**
     * Called first of all when the system starts. Only now it can be told how the last start ended, see
     * [StartHistory].
     */
    @Synchronized
    fun onBoot(module: XposedModule, isEnabled: Boolean): Boot {
        this.isEnabled = isEnabled
        state = runCatching { JSONObject(String(file.readFully())) }.getOrDefault(JSONObject())
        if (!isEnabled) {
            state = JSONObject()
            save()
            return Boot.NORMAL
        }
        val now = System.currentTimeMillis()
        val startedAt = SystemClock.elapsedRealtime()
        val begun = StartHistory.begin(StartHistory.read(state, Build.VERSION.INCREMENTAL.orEmpty()), now, bootId(), traces())
        keep(begun.starts)
        if (begun.isTooMuch && !isPaused(SYSTEM)) {
            pause(SYSTEM, maxOf(begun.failed, begun.crashes), "")
            HookLogger.error(module, "crash_guard", "target=system boots=${begun.failed} crashes=${begun.crashes} result=paused")
        }
        // Without this note the next start could not tell that this one failed.
        val isNoted = save()
        Thread({
            runCatching { Thread.sleep(StartHistory.SETTLED_MS) }
            synchronized(this) {
                val at = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - startedAt)
                keep(StartHistory.settled(StartHistory.read(state, Build.VERSION.INCREMENTAL.orEmpty()), now, at))
                save()
            }
        }, "HyperGO-guard").apply { isDaemon = true }.start()
        if (!isNoted) HookLogger.warn(module, "crash_guard", "result=not_saved file=$FILE")
        return when {
            begun.failed >= MAX_BOOTS_WITH_BRIDGE -> Boot.NOTHING
            isPaused(SYSTEM) -> Boot.ONLY_BRIDGE
            else -> Boot.NORMAL
        }
    }

    private fun keep(starts: List<StartHistory.Start>) = StartHistory.write(state, starts, Build.VERSION.INCREMENTAL.orEmpty())

    /** Another one each time the kernel starts. */
    private fun bootId() = runCatching { File("/proc/sys/kernel/random/boot_id").readText().trim() }.getOrDefault("")

    private fun traces(): StartHistory.Traces {
        val entries = runCatching { File(DROPBOX).list() }.getOrNull().orEmpty().asList()
        return StartHistory.Traces(
            bootReason = runCatching {
                Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "sys.boot.reason") as String
            }.getOrDefault(""),
            crashes = StartHistory.entryTimes(entries, "system_server_crash", "system_server_watchdog"),
            completed = StartHistory.entryTimes(entries, "SYSTEM_BOOT", "SYSTEM_RESTART"),
            tombstones = runCatching { File(TOMBSTONES).listFiles()?.map { it.lastModified() } }.getOrNull().orEmpty()
        )
    }

    /** Asked by every hooked app when it starts. The system remembers why the last ones ended. */
    fun mayStart(context: Context, packageName: String, processName: String, uid: Int): Boolean {
        if (!isEnabled) return true
        val since = synchronized(this) {
            if (isPaused(packageName)) return false
            maxOf(state.optJSONObject("resumed")?.optLong(packageName) ?: 0L, System.currentTimeMillis() - CRASH_WINDOW_MS)
        }
        val crashes = recentCrashes(context, packageName, uid).filter { it.processName == processName && it.timestamp > since }
        if (crashes.size < MAX_CRASHES) return true
        synchronized(this) {
            pause(packageName, crashes.size, crashes.first().description.orEmpty())
            save()
        }
        return false
    }

    private fun recentCrashes(context: Context, packageName: String, uid: Int): List<ApplicationExitInfo> = runCatching {
        val user = UserHandle.getUserHandleForUid(uid)
        val own = context.javaClass.getMethod("createContextAsUser", UserHandle::class.java, Int::class.javaPrimitiveType)
            .invoke(context, user, 0) as Context
        own.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(packageName, 0, 16)
            .filter {
                when (it.reason) {
                    ApplicationExitInfo.REASON_CRASH,
                    ApplicationExitInfo.REASON_CRASH_NATIVE,
                    ApplicationExitInfo.REASON_ANR,
                    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> true
                    // Restarting an app from HyperGO kills it, which is not a crash.
                    else -> false
                }
            }
    }.getOrDefault(emptyList())

    @Synchronized
    fun resume(packageName: String) {
        state.optJSONObject("paused")?.remove(packageName)
        if (packageName == SYSTEM) keep(emptyList())
        val resumed = state.optJSONObject("resumed") ?: JSONObject().also { state.put("resumed", it) }
        resumed.put(packageName, System.currentTimeMillis())
        save()
    }

    @Synchronized
    fun paused(): String = (state.optJSONObject("paused") ?: JSONObject()).toString()

    private fun isPaused(name: String) = state.optJSONObject("paused")?.has(name) == true

    private fun pause(name: String, count: Int, reason: String) {
        val paused = state.optJSONObject("paused") ?: JSONObject().also { state.put("paused", it) }
        paused.put(name, JSONObject().put("time", System.currentTimeMillis()).put("count", count).put("reason", reason.take(300)))
    }

    private fun save(): Boolean {
        val out = runCatching { file.startWrite() }.getOrNull() ?: return false
        return runCatching {
            out.write(state.toString().toByteArray())
            file.finishWrite(out)
        }.onFailure { file.failWrite(out) }.isSuccess
    }
}
