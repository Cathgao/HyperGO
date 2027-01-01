package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.hook.HookRouter
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Strategy contract for individual HyperGO feature hooks.
 * Each strategy declares its exact package/process target (or `isSystemServer = true`)
 * and returns registered handles for diagnostics and Hot Reload cleanup.
 */
interface HookStrategy {
    val id: String
    val targetPackage: String

    /**
     * Set true for multi-process apps (e.g. securitycenter / guardprovider / trustservice)
     * whose providers/services run in `:remote` or other sub-processes.
     */
    val matchAllSubProcesses: Boolean get() = false

    /**
     * Set true for strategies targeting `system_server` (installed in `onSystemServerStarting`).
     */
    val isSystemServer: Boolean get() = false

    /** Set true for parts that only serve other ones, so that nobody needs to read about them. */
    val isInternal: Boolean get() = false

    /** The classes of its own that have tasks for a `Handler`, so that it is known who fails there. */
    val helpers: List<Class<*>> get() = emptyList()

    /** What others should see in [config] once this feature was stopped, as it kept failing. */
    fun switchedOff(config: StatusBarConfig): StatusBarConfig = config

    fun matchesProcess(processName: String?): Boolean {
        if (processName == null) return true
        if (matchAllSubProcesses) {
            return processName == targetPackage || processName.startsWith("$targetPackage:")
        }
        return targetPackage == processName
    }

    /** For an app that HyperOS runs within the system. It had a process of its own before. */
    fun matchesSystemOr(processName: String?): Boolean = processName == null || processName == targetPackage || processName == HookRouter.SYSTEM_SERVER

    fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle>
}

/** Runs [action] in place of the method [name] of [owner]; the log says so when the system has no such method. */
internal fun HookStrategy.replaceMethod(
    module: XposedModule, owner: Class<*>, name: String, count: Int, action: (XposedInterface.Chain) -> Any?
): XposedInterface.HookHandle? {
    val method = ReflectHelper.findMethodByNameOrR8(owner, name, count)
    if (method == null) {
        HookLogger.warn(module, "method_missing", "id=$id method=$name")
        return null
    }
    return ReflectHelper.hookSafe(module, "${id}_$name", method, onIntercept = action)
}
