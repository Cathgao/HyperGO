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
class HookConfigStore private constructor(private val module: XposedModule, private val shared: HookConfigStore?) {
    constructor(module: XposedModule) : this(module, null)

    private var prefs: SharedPreferences? = null

    /** For one feature that kept failing. It takes that for HyperGO being paused and puts everything back. */
    @Volatile
    private var isStopped = false

    @Volatile
    var moduleEnabled: Boolean = true
        get() = if (shared == null) field else shared.moduleEnabled && !isStopped
        private set

    @Volatile
    var debugLogEnabled: Boolean = false
        get() = shared?.debugLogEnabled ?: field
        private set

    /** What applies right now: the defaults while HyperGO is paused, so that no hook goes on with a saved setting. */
    @Volatile
    var statusBar: StatusBarConfig = StatusBarConfig()
        get() = if (shared == null || isStopped) field else shared.statusBar
        private set

    /** The same for everything else. What HyperGO itself goes by while it is paused stays as it was saved. */
    @Volatile
    var system: SystemModulesConfig = SystemModulesConfig()
        get() = shared?.system ?: field
        private set

    private class Listener<T>(val store: HookConfigStore, val call: (T) -> Unit)

    /** All of them are in the store that is shared, in the order they came. */
    private val changeListeners = CopyOnWriteArrayList<Listener<StatusBarConfig>>()
    private val systemChangeListeners = CopyOnWriteArrayList<Listener<SystemModulesConfig>>()

    /** What features that were stopped take out of the settings of the others. */
    private val switchedOff = CopyOnWriteArrayList<(StatusBarConfig) -> StatusBarConfig>()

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
        get() = shared?.isSystemServer ?: field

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
            for (it in changeListeners) if (!it.store.isStopped) runCatching { it.call(sbSnapshot) }.onFailure(::noteFailure)
        }
        val sysSnapshot = system
        if (wasEnabled != moduleEnabled || sysSnapshot != oldSystem) {
            for (it in systemChangeListeners) if (!it.store.isStopped) runCatching { it.call(sysSnapshot) }.onFailure(::noteFailure)
        }
    }

    /** The same settings for a single feature, which can be stopped without the others. */
    fun forFeature(): HookConfigStore = HookConfigStore(module, shared ?: this)

    /**
     * Stops the feature this is for, until the process starts again: as if HyperGO was paused for it alone.
     * The others see the settings after [switchOff], as some of them make room for it. Main thread only.
     */
    fun stop(switchOff: (StatusBarConfig) -> StatusBarConfig) {
        val all = shared ?: return
        if (isStopped) return
        val wasEnabled = all.moduleEnabled
        isStopped = true
        if (wasEnabled) {
            for (it in all.changeListeners) if (it.store === this) runCatching { it.call(statusBar) }.onFailure(::noteFailure)
            for (it in all.systemChangeListeners) if (it.store === this) runCatching { it.call(system) }.onFailure(::noteFailure)
        }
        all.switchedOff += switchOff
        val before = all.statusBar
        val now = switchOff(before)
        if (now == before) return
        all.statusBar = now
        for (it in all.changeListeners) if (!it.store.isStopped) runCatching { it.call(now) }.onFailure(::noteFailure)
    }

    private fun noteFailure(cause: Throwable) =
        HookLogger.warn(module, "config_listener_failed", "reason=${cause.javaClass.simpleName}", cause)

    val isRemoteBound: Boolean
        get() = (shared ?: this).prefs != null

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
        (shared ?: this).changeListeners.add(Listener(this, callback))
    }

    /** Also called when HyperGO is paused or goes on: [moduleEnabled] tells which. */
    fun addOnSystemChangeListener(callback: (SystemModulesConfig) -> Unit) {
        (shared ?: this).systemChangeListeners.add(Listener(this, callback))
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
                if (feature != null) HookReport.recordLate(feature, install) else install()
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
            statusBar = switchedOff.fold(StatusBarConfig.inForce(sp)) { config, switchOff -> switchOff(config) }
            system = SystemModulesConfig.inForce(sp)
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
