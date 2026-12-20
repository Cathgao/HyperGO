package com.eggfine.hypergo.hook.core

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Routes package/process and system_server lifecycle events to registered HookStrategy instances
 * with idempotent installation guards, SafeModeFuse circuit breaking, and clean teardown.
 */
class HookRouter(private val strategies: List<HookStrategy>) {
    private val installedKeys = ConcurrentHashMap.newKeySet<String>()
    private val activeHandles = CopyOnWriteArrayList<XposedInterface.HookHandle>()

    fun dispatchSystemServerStarting(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        val matched = strategies.filter { it.isSystemServer }
        if (matched.isEmpty()) return
        if (!config.moduleEnabled) {
            HookLogger.info(module, "route_skipped", "package=system reason=module_disabled")
            return
        }
        installStrategies(
            module = module,
            matched = matched,
            packageName = "system",
            processName = "system_server",
            classLoader = classLoader,
            config = config
        )
    }

    fun dispatchPackageReady(
        module: XposedModule,
        packageName: String,
        processName: String?,
        classLoader: ClassLoader,
        config: HookConfigStore,
        apkPath: String? = null
    ) {
        val matched = strategies.filter {
            !it.isSystemServer &&
                it.targetPackage == packageName &&
                it.matchesProcess(processName)
        }
        if (matched.isEmpty()) {
            if (config.debugLogEnabled) {
                HookLogger.info(
                    module,
                    "route_skipped",
                    "package=$packageName process=$processName reason=no_strategy"
                )
            }
            return
        }

        if (!config.moduleEnabled) {
            HookLogger.info(
                module,
                "route_skipped",
                "package=$packageName process=$processName reason=module_disabled"
            )
            return
        }

        val engineering = config.system.engineering
        DexKitCacheManager.beginPackage(
            module = module,
            packageName = packageName,
            apkPath = apkPath,
            classLoader = classLoader,
            cacheEnabled = engineering.dexKitCacheEnabled,
            cacheEpoch = engineering.dexKitCacheEpoch
        )
        try {
            installStrategies(
                module = module,
                matched = matched,
                packageName = packageName,
                processName = processName,
                classLoader = classLoader,
                config = config
            )
        } finally {
            DexKitCacheManager.endPackage()
        }
    }

    private fun installStrategies(
        module: XposedModule,
        matched: List<HookStrategy>,
        packageName: String,
        processName: String?,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        for (strategy in matched) {
            if (SafeModeFuse.isTripped(strategy.id)) {
                HookLogger.warn(
                    module,
                    "strategy_skipped",
                    "id=${strategy.id} package=$packageName process=$processName reason=fuse_tripped"
                )
                continue
            }
            if (!strategy.isEnabled(config)) {
                if (config.debugLogEnabled) {
                    HookLogger.info(
                        module,
                        "strategy_skipped",
                        "id=${strategy.id} package=$packageName process=$processName reason=disabled"
                    )
                }
                continue
            }
            val guardKey = "${strategy.id}@$packageName@$processName"
            if (!installedKeys.add(guardKey)) {
                continue
            }

            try {
                val handles = strategy.install(module, classLoader, config)
                activeHandles.addAll(handles)
                HookLogger.info(
                    module,
                    "strategy_installed",
                    "id=${strategy.id} package=$packageName process=$processName hooks=${handles.size}"
                )
            } catch (t: Throwable) {
                installedKeys.remove(guardKey)
                SafeModeFuse.recordFailure(module, strategy.id, t)
                HookLogger.error(
                    module,
                    "strategy_failed",
                    "id=${strategy.id} package=$packageName process=$processName",
                    t
                )
            }
        }
    }

    fun clearAll() {
        for (handle in activeHandles) {
            runCatching { handle.unhook() }
        }
        activeHandles.clear()
        installedKeys.clear()
    }
}
