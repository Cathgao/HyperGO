package com.eggfine.hypergo.hook.rules.downloads

import android.content.Context
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.File

/**
 * Purifies HyperOS 4 Download Provider (`com.android.providers.downloads`) by preventing
 * Xunlei SDK (`XLConfig` / `XLDownloadCfg`) from creating `.xlDownload` directories and debug logs
 * in external storage root (`/storage/emulated/0/.xlDownload`).
 *
 * Bytecode-verified against HyperOS 4.0.6.0 (`OS4.0.6.0.XBLCNXM`, SDK 37) `com.android.providers.downloads.apk`:
 * - `com.android.providers.downloads.config.XLConfig`:
 *   - `private static String logDir` (`<sdcard>/.xlDownload/dp.log`)
 *   - `public static String logSoDir` (`<sdcard>/.xlDownload/dp_so.log`)
 *   - `public static boolean isDebug()`
 *   - `public static void setDebug(Context, boolean, String)`
 *   - `public static void setSoDebug(boolean, String)`
 *   - `public static String getLogPath()` / `getLogSoPath()`
 * - `com.android.providers.downloads.config.DownloadSettings$XLSecureConfigSettings`:
 *   - `public static String getDpDebugLogPath(String)`
 * - Defense-in-depth `java.io.File.mkdir()` / `mkdirs()` guard scoped to `com.android.providers.downloads`.
 */
class DownloadProviderHookStrategy : HookStrategy {
    override val id: String = "download_provider_purify"
    override val targetPackage: String = "com.android.providers.downloads"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.downloads.blockXlDownloadDir
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val safeLogDir = "/data/user/0/com.android.providers.downloads/cache/xl_logs"
        val safeDpLogPath = "$safeLogDir/dp.log"
        val safeDpSoLogPath = "$safeLogDir/dp_so.log"

        // 1. Redirect XLConfig static log paths and suppress debug log initialization
        val xlConfigCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.providers.downloads.config.XLConfig"
        )
        if (xlConfigCls != null) {
            val origLogDir = ReflectHelper.getStaticFieldValue(xlConfigCls, "logDir") as? String
            val origLogSoDir = ReflectHelper.getStaticFieldValue(xlConfigCls, "logSoDir") as? String

            fun syncStaticLogPaths(blockXl: Boolean) {
                if (blockXl) {
                    ReflectHelper.setStaticFieldValue(xlConfigCls, "logDir", safeDpLogPath)
                    ReflectHelper.setStaticFieldValue(xlConfigCls, "logSoDir", safeDpSoLogPath)
                } else {
                    if (origLogDir != null) {
                        ReflectHelper.setStaticFieldValue(xlConfigCls, "logDir", origLogDir)
                    }
                    if (origLogSoDir != null) {
                        ReflectHelper.setStaticFieldValue(xlConfigCls, "logSoDir", origLogSoDir)
                    }
                }
            }

            syncStaticLogPaths(config.moduleEnabled && config.system.downloads.blockXlDownloadDir)
            config.addOnSystemChangeListener { sys ->
                syncStaticLogPaths(config.moduleEnabled && sys.downloads.blockXlDownloadDir)
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "isDebug")?.let { method ->
                if (method.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_xl_is_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                xlConfigCls,
                "setDebug",
                Context::class.java,
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { method ->
                if (method.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_xl_set_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                xlConfigCls,
                "setSoDebug",
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { method ->
                if (method.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_xl_set_so_debug", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "getLogPath")?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_get_log_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            safeDpLogPath
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(xlConfigCls, "getLogSoPath")?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_get_log_so_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            safeDpSoLogPath
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Sanitize persisted XLSecureConfigSettings debug_dp_path
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.providers.downloads.config.DownloadSettings\$XLSecureConfigSettings"
        )?.let { secureCfgCls ->
            ReflectHelper.findMethodExactOrR8(
                secureCfgCls,
                "getDpDebugLogPath",
                String::class.java
            )?.let { method ->
                if (method.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_xl_secure_log_path", method) { chain ->
                        if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                            val fallback = chain.args.getOrNull(0) as? String
                            if (fallback != null && !isXlExternalPath(fallback)) {
                                fallback
                            } else {
                                safeDpLogPath
                            }
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. Process-local File.mkdir / File.mkdirs guard blocking any /.xlDownload creation on external storage
        for (methodName in listOf("mkdir", "mkdirs")) {
            ReflectHelper.findMethodExactOrR8(File::class.java, methodName)?.let { method ->
                ReflectHelper.hookSafe(module, "${id}_file_$methodName", method) { chain ->
                    if (config.moduleEnabled && config.system.downloads.blockXlDownloadDir) {
                        val file = chain.thisObject as? File
                        if (file != null && isXlExternalPath(file.path)) {
                            return@hookSafe false
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun isXlExternalPath(path: String): Boolean {
        if (path.isEmpty()) return false
        val normalized = path.replace('\\', '/')
        return normalized.contains("/.xlDownload", ignoreCase = true) &&
            !normalized.startsWith("/data/")
    }
}
