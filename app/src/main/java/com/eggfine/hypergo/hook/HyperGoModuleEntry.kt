package com.eggfine.hypergo.hook

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Modern libxposed API 102 module entry point declared in META-INF/xposed/java_init.list.
 * Routes both normal app scopes (`onPackageReady`) and `system_server` (`onSystemServerStarting`),
 * and supports opt-in Hot Reload for non-critical app targets.
 */
class HyperGoModuleEntry : XposedModule() {

    @Volatile
    private var loadedProcess: String? = null

    /** What [onPackageReady] was called with, to install it again in the code that a hot reload brings. */
    private val readyPackages = ArrayList<Array<Any?>>()

    private val configStore by lazy { HookConfigStore(this) }

    private val router = HookRouter()

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        HookLogger.attach(this)
        loadedProcess = param.processName
        HookLogger.process = param.processName
        configStore.isSystemServer = param.isSystemServer
        configStore.init()
        HookLogger.info(
            this,
            "module_loaded",
            "process=${param.processName} api=${getApiVersion()} framework=${getFrameworkName()} enabled=${configStore.moduleEnabled}"
        )
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        loadedProcess = "system_server"
        HookLogger.process = "system_server"
        configStore.isSystemServer = true
        router.dispatchSystemServerStarting(
            module = this,
            classLoader = param.classLoader,
            config = configStore
        )
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        configStore.init()
        val apkPath = if (loadedProcess == "system_server" || param.packageName == "android") {
            null
        } else {
            runCatching { param.applicationInfo.sourceDir }.getOrNull()
        }
        install(param.packageName, param.classLoader, apkPath)
    }

    private fun install(packageName: String, classLoader: ClassLoader, apkPath: String?) {
        readyPackages += arrayOf(packageName, classLoader, apkPath)
        router.dispatchPackageReady(
            module = this,
            packageName = packageName,
            processName = loadedProcess,
            classLoader = classLoader,
            config = configStore,
            apkPath = apkPath
        )
    }

    override fun onHotReloading(param: XposedModuleInterface.HotReloadingParam): Boolean {
        val proc = loadedProcess
        // Protect SystemUI & system_server from hot-reloading active view/handler references
        if (proc == "com.android.systemui" || proc == "system_server" || proc == "android") {
            return false
        }
        if (!configStore.system.engineering.enableHotReload) {
            return false
        }
        configStore.release()
        router.clearAll()
        ReflectHelper.clearCaches()
        DexKitCacheManager.clearInMemoryCache()
        HookReport.clear()
        // Only classes of the system: those of the module are other ones after the reload.
        param.setSavedInstanceState(arrayOf(proc, readyPackages.toTypedArray()))
        HookLogger.info(this, "hot_reloading", "process=$proc accepted=true")
        return true
    }

    override fun onHotReloaded(param: XposedModuleInterface.HotReloadedParam) {
        HookLogger.attach(this)
        val state = param.savedInstanceState as? Array<*>
        loadedProcess = state?.getOrNull(0) as? String ?: param.processName
        HookLogger.process = loadedProcess.orEmpty()
        for (handle in param.oldHookHandles) {
            runCatching { handle.unhook() }
        }
        configStore.init()
        val packages = (state?.getOrNull(1) as? Array<*>).orEmpty().filterIsInstance<Array<*>>()
        for ((packageName, classLoader, apkPath) in packages) {
            install(packageName as String, classLoader as ClassLoader, apkPath as String?)
        }
        HookLogger.info(this, "hot_reloaded", "process=$loadedProcess packages=${packages.size}")
    }
}
