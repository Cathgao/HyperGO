package com.eggfine.hypergo.data

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.HyperGoApp.Companion.str
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RunningTargetInfo(
    val pid: Int,
    val uid: Int,
    val processName: String,
    val stateName: String,
    /** The version of HyperGO in it; 0 when LSPosed does not say. */
    val moduleVersion: Long = 0
)

data class FrameworkStatus(
    val isBound: Boolean = false,
    val frameworkName: String = "",
    val frameworkVersion: String = "",
    val apiVersion: Int = 0,
    val scopes: List<String> = emptyList(),
    val runningTargetCount: Int = 0,
    val runningTargets: List<RunningTargetInfo> = emptyList()
)

/** The connection to LSPosed: what it says about itself, and the settings that it hands on to the hooked apps. */
object Framework : XposedServiceHelper.OnServiceListener {
    private val mainHandler = Handler(Looper.getMainLooper())

    /** LSPosed may already call back while the app starts, on the main thread. One thread keeps the order. */
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "HyperGO-framework") }

    @Volatile
    var service: XposedService? = null
        private set

    /** Until the settings of this connection are compared, those of LSPosed may be empty or old. */
    @Volatile
    private var isSynced = false

    private val current = MutableStateFlow(FrameworkStatus())
    val status: StateFlow<FrameworkStatus> = current.asStateFlow()

    override fun onServiceBind(service: XposedService) {
        isSynced = false
        this.service = service
        worker.execute {
            runCatching {
                val prefs = HyperGoPreferences(HyperGoApp.instance)
                val pulled = try { prefs.syncOnServiceBind() } finally { isSynced = true }
                RunningConfigStore(HyperGoApp.instance).confirmWithFramework(prefs.readSystemConfig(), prefs.moduleEnabled, pulled)
            }
            // The home page counts the scopes as soon as it hears of the connection.
            runCatching { ModuleScopes.prepare() }
            refresh()
            runCatching { RemoteFiles.deliver(service) }
        }
    }

    override fun onServiceDied(service: XposedService) {
        if (this.service !== service) return
        this.service = null
        worker.execute(::refresh)
    }

    fun refresh() {
        val svc = service
        if (svc == null) {
            current.value = FrameworkStatus(isBound = false)
            return
        }
        val targets = readRunningTargets()
        current.value = FrameworkStatus(
            isBound = true,
            frameworkName = runCatching { svc.frameworkName }.getOrDefault("LSPosed"),
            frameworkVersion = runCatching { svc.frameworkVersion }.getOrDefault(""),
            apiVersion = runCatching { svc.apiVersion }.getOrDefault(0),
            scopes = runCatching { svc.scope }.getOrDefault(emptyList()),
            runningTargetCount = targets.size,
            runningTargets = targets
        )
    }

    fun readRunningTargets(): List<RunningTargetInfo> = runCatching {
        service?.runningTargets.orEmpty().map { t ->
            RunningTargetInfo(
                pid = runCatching { t.pid }.getOrDefault(0),
                uid = runCatching { t.uid }.getOrDefault(0),
                processName = runCatching { t.processName }.getOrDefault(""),
                stateName = runCatching { t.state.name }.getOrDefault("UNKNOWN"),
                moduleVersion = runCatching { t.loadedVersionCode }.getOrDefault(0)
            )
        }
    }.getOrDefault(emptyList())

    // region Settings

    /** `null` without a connection. */
    val remotePrefs: SharedPreferences?
        get() = service?.let { svc -> runCatching { svc.getRemotePreferences(PrefKeys.REMOTE_PREFS_GROUP) }.getOrNull() }

    fun writeBoolean(key: String, value: Boolean): Boolean = write { edit().putBoolean(key, value).apply() }

    fun writeStatusBarConfig(config: StatusBarConfig): Boolean = write { editChanged(config::writeTo) }

    fun writeSystemConfig(config: SystemModulesConfig): Boolean = write { editChanged(config::writeTo) }

    fun readBoolean(key: String, defaultValue: Boolean): Boolean? = read { getBoolean(key, defaultValue) }

    fun readStatusBarConfig(): StatusBarConfig? = read(StatusBarConfig::fromPreferences)

    fun readSystemConfig(): SystemModulesConfig? = read(SystemModulesConfig::fromPreferences)

    private fun write(action: SharedPreferences.() -> Unit): Boolean {
        val remote = remotePrefs ?: return false
        return runCatching { remote.action() }.isSuccess
    }

    private fun <T> read(action: SharedPreferences.() -> T): T? =
        remotePrefs?.takeIf { isSynced }?.let { remote -> runCatching { remote.action() }.getOrNull() }

    // endregion

    fun requestMissingScopes(
        scopes: List<String>,
        onResult: (Boolean, String) -> Unit
    ) {
        val svc = service
        if (svc == null) {
            onResult(false, str(R.string.lsposed_not_connected))
            return
        }
        if (scopes.isEmpty()) {
            onResult(true, str(R.string.all_scopes_active))
            return
        }
        runCatching {
            svc.requestScope(
                scopes,
                object : XposedService.OnScopeEventListener {
                    override fun onScopeRequestApproved(approved: MutableList<String>) {
                        mainHandler.post {
                            refresh()
                            onResult(true, str(R.string.scopes_requested, approved.size))
                        }
                    }

                    override fun onScopeRequestFailed(message: String) {
                        mainHandler.post {
                            onResult(false, str(R.string.scope_request_rejected, message))
                        }
                    }
                }
            )
        }.onFailure { t ->
            onResult(false, str(R.string.scope_request_error, t.message ?: t.javaClass.simpleName))
        }
    }

    fun triggerHotReloadTargets(onResult: (String) -> Unit) {
        val svc = service
        if (svc == null) {
            onResult(str(R.string.lsposed_not_connected))
            return
        }
        val targets = runCatching { svc.runningTargets }.getOrDefault(emptyList())
        if (targets.isEmpty()) {
            onResult(str(R.string.hot_reload_no_targets))
            return
        }
        var completed = 0
        var succeeded = 0
        val total = targets.size
        for (target in targets) {
            runCatching {
                svc.hotReloadModule(target, null) { _, result ->
                    synchronized(this) {
                        completed++
                        if (result.status.name == "SUCCEEDED") {
                            succeeded++
                        }
                        if (completed == total) {
                            mainHandler.post {
                                refresh()
                                onResult(str(R.string.hot_reload_done, succeeded, total))
                            }
                        }
                    }
                }
            }.onFailure {
                synchronized(this) {
                    completed++
                    if (completed == total) {
                        mainHandler.post {
                            refresh()
                            onResult(str(R.string.hot_reload_done, succeeded, total))
                        }
                    }
                }
            }
        }
    }
}
