package com.eggfine.hypergo.hook

import com.eggfine.hypergo.hook.core.CrashGuard
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.PostGuard
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.SystemBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Routes package/process and system_server lifecycle events to registered HookStrategy instances
 * with idempotent installation guards, the [CrashGuard], a [HookReport] and clean teardown.
 */
class HookRouter {
    /** The strategies of each package that came up in this process. */
    private val strategies = ConcurrentHashMap<String, List<HookStrategy>>()
    private val installedKeys = ConcurrentHashMap.newKeySet<String>()
    private val activeHandles = CopyOnWriteArrayList<XposedInterface.HookHandle>()

    /** Whether [CrashGuard] has been asked about this process. */
    private var isAsked = false

    fun dispatchSystemServerStarting(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        if (!config.moduleEnabled) {
            HookLogger.info(module, "route_skipped", "package=system reason=module_disabled")
            return
        }
        HookReport.begin(CrashGuard.SYSTEM, SYSTEM_SERVER)
        val boot = CrashGuard.onBoot(module, config.system.engineering.safeModeFuseEnabled)
        // Apps that live in this process, like Telecom, follow what was decided for the system.
        isAsked = true
        HookReport.isPaused = boot != CrashGuard.Boot.NORMAL
        if (boot == CrashGuard.Boot.NOTHING) return
        installStrategies(
            module = module,
            matched = HookRegistry.system().filter { !HookReport.isPaused || it is SystemBridge.Strategy },
            packageName = CrashGuard.SYSTEM,
            processName = SYSTEM_SERVER,
            classLoader = classLoader,
            config = config
        )
        HookReport.publish()
    }

    fun dispatchPackageReady(
        module: XposedModule,
        packageName: String,
        processName: String?,
        classLoader: ClassLoader,
        config: HookConfigStore,
        apkPath: String? = null
    ) {
        val matched = strategies.getOrPut(packageName) { HookRegistry.of(packageName) }.filter { it.matchesProcess(processName) }
        if (matched.isEmpty()) {
            HookLogger.debug { "event=route_skipped package=$packageName process=$processName reason=no_strategy" }
            // The app wants to know about every process that runs, to tell which ones are out of date.
            if (config.moduleEnabled && HookReport.begin(packageName, processName ?: packageName)) HookReport.publish()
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

        val process = processName ?: packageName
        val engineering = config.system.engineering
        HookReport.begin(packageName, process)
        // Most apps have nothing switched on. They need not wait for an answer of the system.
        if (matched.none { it.isEnabled(config) }) {
            installStrategies(module, matched, packageName, processName, classLoader, config)
            HookReport.publish()
            return
        }
        if (!isAsked) {
            isAsked = true
            if (engineering.safeModeFuseEnabled && !SystemBridge.mayStart(packageName, process)) {
                HookReport.isPaused = true
                HookLogger.error(module, "crash_guard", "target=$packageName process=$process result=paused")
                HookReport.publish()
            }
        }
        if (HookReport.isPaused) return
        // A failure in system_server is left to CrashGuard: nobody has tried there what this does.
        if (!config.isSystemServer) PostGuard.install(module)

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
        HookReport.publish()
    }

    private fun installStrategies(
        module: XposedModule,
        matched: List<HookStrategy>,
        packageName: String,
        processName: String?,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        HookReport.know(matched)
        for (strategy in matched) {
            if (!strategy.isEnabled(config)) {
                if (!strategy.isInternal) HookReport.setState(strategy.id, HookReport.State.OFF)
                HookLogger.debug { "event=strategy_skipped id=${strategy.id} package=$packageName process=$processName reason=disabled" }
                continue
            }
            val guardKey = "${strategy.id}@$packageName@$processName"
            if (!installedKeys.add(guardKey)) {
                continue
            }

            val own = config.forFeature()
            PostGuard.register(strategy)
            SafeModeFuse.onStop(strategy.id) { own.stop(strategy::switchedOff) }
            HookReport.record(strategy.id) { feature ->
                try {
                    val handles = strategy.install(module, classLoader, own)
                    activeHandles.addAll(handles)
                    val state = when {
                        handles.isNotEmpty() -> HookReport.State.WORKING
                        feature.missing.isNotEmpty() -> HookReport.State.NOT_FOUND
                        // Asked for nothing, as all of its settings are off.
                        else -> HookReport.State.OFF
                    }
                    if (!strategy.isInternal) HookReport.setState(strategy.id, state, handles.size)
                    val details = "id=${strategy.id} package=$packageName process=$processName hooks=${handles.size}"
                    if (state == HookReport.State.NOT_FOUND && !strategy.isInternal) {
                        HookLogger.warn(module, "strategy_found_nothing", "$details missing=${feature.missing.joinToString("; ")}")
                    } else {
                        HookLogger.info(module, "strategy_installed", details)
                        if (feature.missing.isNotEmpty()) {
                            HookLogger.debug { "event=not_found id=${strategy.id} ${feature.missing.joinToString("; ")}" }
                        }
                    }
                } catch (t: Throwable) {
                    installedKeys.remove(guardKey)
                    HookReport.failed(feature, HookReport.INSTALL, t)
                    HookLogger.error(
                        module,
                        "strategy_failed",
                        "id=${strategy.id} package=$packageName process=$processName",
                        t
                    )
                }
            }
        }
    }

    fun clearAll() {
        for (handle in activeHandles) {
            runCatching { handle.unhook() }
        }
        activeHandles.clear()
        installedKeys.clear()
        strategies.clear()
    }

    companion object {
        const val SYSTEM_SERVER = "system_server"
    }
}
