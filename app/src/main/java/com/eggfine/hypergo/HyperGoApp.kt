package com.eggfine.hypergo

import android.app.Application
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class RunningTargetInfo(
    val pid: Int,
    val uid: Int,
    val processName: String,
    val stateName: String
)

data class FrameworkStatus(
    val isBound: Boolean = false,
    val frameworkName: String = "",
    val frameworkVersion: String = "",
    val frameworkVersionCode: Long = 0L,
    val apiVersion: Int = 0,
    val scopes: List<String> = emptyList(),
    val supportsRemote: Boolean = false,
    val supportsSystemScope: Boolean = false,
    val supportsHotReload: Boolean = false,
    val runningTargetCount: Int = 0,
    val runningTargets: List<RunningTargetInfo> = emptyList(),
    val lastError: String? = null
)

class HyperGoApp : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        private const val MIRROR_DIR_NAME = "remote_mirror"
        private const val MAX_MIRROR_READ_BYTES = 8 * 1024 * 1024
        private val mainHandler = Handler(Looper.getMainLooper())

        @Volatile
        lateinit var instance: HyperGoApp
            private set

        @Volatile
        var xposedService: XposedService? = null
            private set

        private val _frameworkStatus = MutableStateFlow(FrameworkStatus())
        val frameworkStatus: StateFlow<FrameworkStatus> = _frameworkStatus.asStateFlow()

        private val _remoteFileVersion = MutableStateFlow(0)
        val remoteFileVersion: StateFlow<Int> = _remoteFileVersion.asStateFlow()

        fun refreshFrameworkStatus() {
            val svc = xposedService
            if (svc == null) {
                _frameworkStatus.value = FrameworkStatus(isBound = false)
                return
            }
            val props = runCatching { svc.frameworkProperties }.getOrDefault(0L)
            val apiVer = runCatching { svc.apiVersion }.getOrDefault(0)
            val scopes = runCatching { svc.scope }.getOrDefault(emptyList())
            val runningInfos = if (apiVer >= 102) {
                runCatching {
                    svc.runningTargets.map { t ->
                        RunningTargetInfo(
                            pid = runCatching { t.pid }.getOrDefault(0),
                            uid = runCatching { t.uid }.getOrDefault(0),
                            processName = runCatching { t.processName }.getOrDefault(""),
                            stateName = runCatching { t.state.name }.getOrDefault("UNKNOWN")
                        )
                    }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            _frameworkStatus.value = FrameworkStatus(
                isBound = true,
                frameworkName = runCatching { svc.frameworkName }.getOrDefault("LSPosed"),
                frameworkVersion = runCatching { svc.frameworkVersion }.getOrDefault(""),
                frameworkVersionCode = runCatching { svc.frameworkVersionCode }.getOrDefault(0L),
                apiVersion = apiVer,
                scopes = scopes,
                supportsRemote = (props and XposedService.PROP_CAP_REMOTE) != 0L,
                supportsSystemScope = (props and XposedService.PROP_CAP_SYSTEM) != 0L,
                supportsHotReload = apiVer >= 102,
                runningTargetCount = runningInfos.size,
                runningTargets = runningInfos
            )
        }

        fun getRemotePrefsOrNull(): SharedPreferences? {
            val svc = xposedService ?: return null
            return runCatching { svc.getRemotePreferences(PrefKeys.REMOTE_PREFS_GROUP) }.getOrNull()
        }

        fun writeRemoteBoolean(key: String, value: Boolean): Boolean {
            val remote = getRemotePrefsOrNull() ?: return false
            return runCatching {
                remote.edit().putBoolean(key, value).apply()
                true
            }.onFailure(::recordError).getOrDefault(false)
        }

        fun readRemoteBoolean(key: String, defaultValue: Boolean): Boolean? {
            val remote = getRemotePrefsOrNull() ?: return null
            return runCatching { remote.getBoolean(key, defaultValue) }.getOrNull()
        }

        fun writeRemoteStatusBarConfig(config: StatusBarConfig): Boolean {
            val remote = getRemotePrefsOrNull() ?: return false
            return runCatching {
                val editor = remote.edit()
                config.writeTo(editor)
                editor.apply()
                true
            }.onFailure(::recordError).getOrDefault(false)
        }

        fun readRemoteStatusBarConfig(): StatusBarConfig? {
            val remote = getRemotePrefsOrNull() ?: return null
            return runCatching { StatusBarConfig.fromPreferences(remote) }.getOrNull()
        }

        fun writeRemoteSystemConfig(config: SystemModulesConfig): Boolean {
            val remote = getRemotePrefsOrNull() ?: return false
            return runCatching {
                val editor = remote.edit()
                config.writeTo(editor)
                editor.apply()
                true
            }.onFailure(::recordError).getOrDefault(false)
        }

        fun readRemoteSystemConfig(): SystemModulesConfig? {
            val remote = getRemotePrefsOrNull() ?: return null
            return runCatching { SystemModulesConfig.fromPreferences(remote) }.getOrNull()
        }

        fun readAllRemotePrefsSnapshot(): Map<String, Any?> {
            val remote = getRemotePrefsOrNull() ?: return emptyMap()
            return runCatching { remote.all.toSortedMap() }.getOrDefault(emptyMap())
        }

        fun requestMissingScopes(
            scopes: List<String>,
            onResult: (Boolean, String) -> Unit
        ) {
            val svc = xposedService
            if (svc == null) {
                onResult(false, "LSPosed 服务未绑定")
                return
            }
            if (scopes.isEmpty()) {
                onResult(true, "所有声明作用域均已激活")
                return
            }
            runCatching {
                svc.requestScope(
                    scopes,
                    object : XposedService.OnScopeEventListener {
                        override fun onScopeRequestApproved(approved: MutableList<String>) {
                            mainHandler.post {
                                refreshFrameworkStatus()
                                onResult(true, "已请求添加 ${approved.size} 项作用域")
                            }
                        }

                        override fun onScopeRequestFailed(message: String) {
                            mainHandler.post {
                                onResult(false, "请求未通过：$message")
                            }
                        }
                    }
                )
            }.onFailure { t ->
                onResult(false, "无法发起作用域请求：${t.message ?: t.javaClass.simpleName}")
            }
        }

        fun triggerHotReloadTargets(onResult: (String) -> Unit) {
            val svc = xposedService
            if (svc == null) {
                onResult("LSPosed 服务未绑定")
                return
            }
            val api = runCatching { svc.apiVersion }.getOrDefault(0)
            if (api < 102) {
                onResult("当前框架 API $api 不支持热重载（需要 API 102+）")
                return
            }
            val targets = runCatching { svc.runningTargets }.getOrDefault(emptyList())
            if (targets.isEmpty()) {
                onResult("当前无运行中的可热重载目标进程")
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
                                    refreshFrameworkStatus()
                                    onResult("热重载完成：成功 $succeeded / $total")
                                }
                            }
                        }
                    }
                }.onFailure {
                    synchronized(this) {
                        completed++
                        if (completed == total) {
                            mainHandler.post {
                                refreshFrameworkStatus()
                                onResult("热重载完成：成功 $succeeded / $total")
                            }
                        }
                    }
                }
            }
        }

        private fun resolveMirrorFile(fileName: String): File? {
            if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return null
            if (!::instance.isInitialized) return null
            val dir = File(instance.filesDir, MIRROR_DIR_NAME)
            if (!dir.exists()) {
                runCatching { dir.mkdirs() }
            }
            return File(dir, fileName)
        }

        /**
         * Writes bytes (e.g. imported custom TTF font or custom SVG) to LSPosed Remote Files
         * and mirrors them locally under `filesDir/remote_mirror/<fileName>` so UI previews
         * immediately reflect custom assets whether or not XposedService is currently bound.
         */
        fun writeRemoteFile(fileName: String, bytes: ByteArray): Boolean {
            if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return false
            resolveMirrorFile(fileName)?.let { mirror ->
                runCatching { mirror.writeBytes(bytes) }
            }
            _remoteFileVersion.value = _remoteFileVersion.value + 1

            val svc = xposedService ?: return false
            return runCatching {
                svc.openRemoteFile(fileName).use { pfd ->
                    FileOutputStream(pfd.fileDescriptor).use { out ->
                        out.channel.truncate(0)
                        out.write(bytes)
                        out.flush()
                    }
                }
                true
            }.onFailure(::recordError).getOrDefault(false)
        }

        fun deleteRemoteFile(fileName: String): Boolean {
            if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return false
            resolveMirrorFile(fileName)?.let { mirror ->
                runCatching { if (mirror.exists()) mirror.delete() }
            }
            _remoteFileVersion.value = _remoteFileVersion.value + 1

            val svc = xposedService ?: return false
            return runCatching { svc.deleteRemoteFile(fileName) }.getOrDefault(false)
        }

        /**
         * Returns the local mirror `File` for `fileName`, hydrating it from `XposedService.openRemoteFile`
         * if not yet cached locally.
         */
        fun getMirroredRemoteFile(fileName: String): File? {
            val mirror = resolveMirrorFile(fileName) ?: return null
            if (mirror.exists() && mirror.isFile && mirror.length() > 0L) {
                return mirror
            }
            val svc = xposedService ?: return null
            val fetched = runCatching {
                svc.openRemoteFile(fileName).use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            if (total + n > MAX_MIRROR_READ_BYTES) break
                            out.write(buf, 0, n)
                            total += n
                        }
                        out.toByteArray()
                    }
                }
            }.getOrNull()
            if (fetched != null && fetched.isNotEmpty()) {
                runCatching { mirror.writeBytes(fetched) }
                if (mirror.exists() && mirror.length() > 0L) {
                    return mirror
                }
            }
            return null
        }

        fun readRemoteFileBytes(fileName: String): ByteArray? {
            val mirror = getMirroredRemoteFile(fileName) ?: return null
            return runCatching { mirror.readBytes().takeIf { it.isNotEmpty() } }.getOrNull()
        }

        private fun syncMirroredFilesOnBind(service: XposedService) {
            if (!::instance.isInitialized) return
            val dir = File(instance.filesDir, MIRROR_DIR_NAME)
            val files = dir.listFiles() ?: return
            for (f in files) {
                if (!f.isFile || f.length() <= 0L || f.length() > MAX_MIRROR_READ_BYTES) continue
                runCatching {
                    val bytes = f.readBytes()
                    service.openRemoteFile(f.name).use { pfd ->
                        FileOutputStream(pfd.fileDescriptor).use { out ->
                            out.channel.truncate(0)
                            out.write(bytes)
                            out.flush()
                        }
                    }
                }
            }
        }

        private fun recordError(t: Throwable) {
            _frameworkStatus.value = _frameworkStatus.value.copy(
                lastError = t.message ?: t.javaClass.simpleName
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        runCatching {
            XposedServiceHelper.registerListener(this)
        }
    }

    override fun onServiceBind(service: XposedService) {
        xposedService = service
        runCatching {
            com.eggfine.hypergo.data.HyperGoPreferences(this).syncOnServiceBind()
            syncMirroredFilesOnBind(service)
        }
        _remoteFileVersion.value = _remoteFileVersion.value + 1
        refreshFrameworkStatus()
    }

    override fun onServiceDied(service: XposedService) {
        if (xposedService === service) {
            xposedService = null
            refreshFrameworkStatus()
        }
    }
}
