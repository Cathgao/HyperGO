package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import io.github.libxposed.api.XposedModule
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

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

    /** What applies right now: the defaults while HyperGO is paused, so that no hook goes on with a saved setting. */
    @Volatile
    var statusBar: StatusBarConfig = StatusBarConfig()
        private set

    @Volatile
    var system: SystemModulesConfig = SystemModulesConfig()
        private set

    private val changeListeners = CopyOnWriteArrayList<(StatusBarConfig) -> Unit>()
    private val systemChangeListeners = CopyOnWriteArrayList<(SystemModulesConfig) -> Unit>()

    private val isReloadQueued = AtomicBoolean()

    /**
     * Where changes are read and passed on: the main thread, as most of them end at views. `system_server`
     * has better things to do there.
     */
    private val handler by lazy {
        Handler(
            if (isSystemServer) HandlerThread("HyperGO-config").apply { start() }.looper else Looper.getMainLooper()
        )
    }

    /** Set before any change can arrive. */
    var isSystemServer = false

    /** Called for every key that was stored, up to several hundred at once. Reading takes them all in. */
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, _ ->
        if (isReloadQueued.compareAndSet(false, true)) handler.post {
            isReloadQueued.set(false)
            applyChanges(sp)
        }
    }

    private fun applyChanges(sp: SharedPreferences) {
        val wasEnabled = moduleEnabled
        val oldStatusBar = statusBar
        val oldSystem = system
        reloadFrom(sp)
        val sbSnapshot = statusBar
        // Pausing only changes MODULE_ENABLED. Stop active views and restore the saved
        // configuration on resume even when no individual status bar preference changed.
        if (wasEnabled != moduleEnabled || sbSnapshot != oldStatusBar) {
            for (cb in changeListeners) runCatching { cb(sbSnapshot) }.onFailure(::noteFailure)
        }
        val sysSnapshot = system
        if (wasEnabled != moduleEnabled || sysSnapshot != oldSystem) {
            for (cb in systemChangeListeners) runCatching { cb(sysSnapshot) }.onFailure(::noteFailure)
        }
    }

    private fun noteFailure(cause: Throwable) =
        HookLogger.warn(module, "config_listener_failed", "reason=${cause.javaClass.simpleName}", cause)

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

    /** Also called when HyperGO is paused or goes on: [moduleEnabled] tells which. */
    fun addOnSystemChangeListener(callback: (SystemModulesConfig) -> Unit) {
        systemChangeListeners.add(callback)
    }

    /** Like [addOnSystemChangeListener], but settings that [select] leaves out do not matter. */
    fun <T> observe(select: (SystemModulesConfig) -> T, action: () -> Unit) {
        var last = moduleEnabled to select(system)
        addOnSystemChangeListener {
            val now = moduleEnabled to select(it)
            if (now != last) {
                last = now
                action()
            }
        }
    }

    /** The same for the status bar, where a feature is also told when HyperGO is paused or goes on. */
    fun observeStatusBar(select: (StatusBarConfig) -> Any, action: (StatusBarConfig) -> Unit) {
        var last = moduleEnabled to select(statusBar)
        addOnChangeListener {
            val now = moduleEnabled to select(it)
            if (now != last) {
                last = now
                action(it)
            }
        }
    }

    /**
     * Installs hooks that everything in the process passes through only once their feature is on, now or
     * later. They stay from then on.
     */
    fun whenNeeded(isNeeded: (StatusBarConfig) -> Boolean, install: () -> Unit) {
        if (isNeeded(statusBar)) return install()
        val late = installLater(install)
        addOnChangeListener { if (moduleEnabled && isNeeded(it)) late() }
    }

    /** The same for the settings outside of the status bar. */
    fun whenSystemNeeds(isNeeded: (SystemModulesConfig) -> Boolean, install: () -> Unit) {
        if (isNeeded(system)) return install()
        val late = installLater(install)
        addOnSystemChangeListener { if (moduleEnabled && isNeeded(it)) late() }
    }

    /** Installs once, for the feature that is being installed now. */
    private fun installLater(install: () -> Unit): () -> Unit {
        val feature = HookReport.current?.id
        var isInstalled = false
        return {
            if (!isInstalled) {
                isInstalled = true
                if (feature != null) HookReport.record(feature) { install() } else install()
            }
        }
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
            HookLogger.isDebug = debugLogEnabled
            statusBar = StatusBarConfig.inForce(sp)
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
