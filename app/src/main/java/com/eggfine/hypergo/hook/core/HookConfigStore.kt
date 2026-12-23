package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Read-only reactive configuration & Remote File wrapper for hooked target processes.
 * Holds a strong reference to its preference change listener to prevent GC.
 */
class HookConfigStore(private val module: XposedModule) {
    private var prefs: SharedPreferences? = null

    @Volatile
    var moduleEnabled: Boolean = true
        private set

    @Volatile
    var debugLogEnabled: Boolean = false
        private set

    @Volatile
    var statusBar: StatusBarConfig = StatusBarConfig()
        private set

    @Volatile
    var system: SystemModulesConfig = SystemModulesConfig()
        private set

    private val changeListeners = CopyOnWriteArrayList<(StatusBarConfig) -> Unit>()
    private val systemChangeListeners = CopyOnWriteArrayList<(SystemModulesConfig) -> Unit>()

    /**
     * The app stores all settings at once, and this is called for every key of them. The first call
     * already reads all new values; passing on the others would apply the same settings over a hundred
     * times and keep the main thread of the host busy for seconds.
     */
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, _ ->
        val oldStatusBar = statusBar
        val oldSystem = system
        reloadFrom(sp)
        val sbSnapshot = statusBar
        if (sbSnapshot != oldStatusBar) {
            for (cb in changeListeners) runCatching { cb(sbSnapshot) }
        }
        val sysSnapshot = system
        if (sysSnapshot != oldSystem) {
            for (cb in systemChangeListeners) runCatching { cb(sysSnapshot) }
        }
    }

    val isRemoteBound: Boolean
        get() = prefs != null

    fun init() {
        if (prefs != null) return
        runCatching {
            val remote = module.getRemotePreferences(PrefKeys.REMOTE_PREFS_GROUP)
            prefs = remote
            reloadFrom(remote)
            remote.registerOnSharedPreferenceChangeListener(listener)
        }.onFailure { t ->
            HookLogger.codedWarn(
                module = module,
                code = "LSM-CFG-001",
                event = "remote_prefs_unavailable",
                target = PrefKeys.REMOTE_PREFS_GROUP,
                reason = t.javaClass.simpleName,
                recover = "default",
                throwable = t
            )
        }
    }

    fun addOnChangeListener(callback: (StatusBarConfig) -> Unit) {
        changeListeners.add(callback)
    }

    fun addOnSystemChangeListener(callback: (SystemModulesConfig) -> Unit) {
        systemChangeListeners.add(callback)
    }

    fun release() {
        runCatching {
            prefs?.unregisterOnSharedPreferenceChangeListener(listener)
            prefs = null
            changeListeners.clear()
            systemChangeListeners.clear()
        }
    }

    /**
     * Safely reads a Remote File (custom TTF font or custom SVG) up to `maxBytes`.
     * Returns null if missing, empty, oversized, or remote capability unavailable.
     */
    fun readRemoteFileBytes(fileName: String, maxBytes: Int = 8 * 1024 * 1024): ByteArray? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName == "." || fileName == "..") {
            return null
        }
        return runCatching {
            module.openRemoteFile(fileName).use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) {
                            HookLogger.codedWarn(
                                module = module,
                                code = "LSM-CFG-002",
                                event = "read_remote_file",
                                target = fileName,
                                reason = "exceeds_max_bytes_$maxBytes",
                                recover = "skip"
                            )
                            return@use null
                        }
                        out.write(buf, 0, n)
                    }
                    val bytes = out.toByteArray()
                    if (bytes.isEmpty()) null else bytes
                }
            }
        }.getOrNull()
    }

    private fun reloadFrom(sp: SharedPreferences) {
        runCatching {
            moduleEnabled = sp.getBoolean(PrefKeys.MODULE_ENABLED, true)
            debugLogEnabled = sp.getBoolean(PrefKeys.DEBUG_LOG_ENABLED, false)
            statusBar = StatusBarConfig.fromPreferences(sp)
            system = SystemModulesConfig.fromPreferences(sp)
            SafeModeFuse.updatePolicy(
                isEnabled = system.engineering.safeModeFuseEnabled,
                maxFailures = system.engineering.safeModeFuseThreshold
            )
        }.onFailure { t ->
            HookLogger.codedWarn(
                module = module,
                code = "LSM-CFG-002",
                event = "reload_config",
                target = PrefKeys.REMOTE_PREFS_GROUP,
                reason = t.javaClass.simpleName,
                recover = "default",
                throwable = t
            )
        }
    }
}
