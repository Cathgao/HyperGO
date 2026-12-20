package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Thermal throttling & background killer controls for HyperOS 4 PowerKeeper (`com.miui.powerkeeper`).
 *
 * Verified against HyperOS 4.0.6.0 `com.miui.powerkeeper.apk`:
 * - `com.miui.powerkeeper.feedbackcontrol.ThermalManager`: `isThermalKillAllowed`, `isAllowedKillPkg`,
 *   `getNinetyFpsThermalLimit`, `checkThermalStateChange`, `checkAndKillAbnormalProcesses`,
 *   `ThermalPerfLimitsArraySend`
 * - `com.miui.powerkeeper.controller.KillProcessController`: `shouldKillByCheckerPolicy`, `addKillUidLocked`
 */
class PowerKeeperHookStrategy : HookStrategy {
    override val id: String = "powerkeeper_thermal_and_bg"
    override val targetPackage: String = "com.miui.powerkeeper"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        val fw = config.system.framework
        return config.moduleEnabled && (fw.disableThermalKillAndLimit || fw.disableBackgroundAutoKill)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val fw = config.system.framework

        if (fw.disableThermalKillAndLimit) {
            val thermalCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.powerkeeper.feedbackcontrol.ThermalManager"
            ) ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.powerkeeper.thermal.ThermalManager",
                module
            )
            thermalCls?.let { cls ->
                val returnFalseMethods = listOf(
                    "isThermalKillAllowed",
                    "isAllowedKillPkg",
                    "getNinetyFpsThermalLimit"
                )
                for (name in returnFalseMethods) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_thermal_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.disableThermalKillAndLimit) {
                                    false
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }

                val voidNoOpMethods = listOf(
                    "checkThermalStateChange",
                    "checkAndKillAbnormalProcesses",
                    "ThermalPerfLimitsArraySend"
                )
                for (name in voidNoOpMethods) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name)
                        .filter { it.returnType == Void.TYPE }
                        .forEach { m ->
                            ReflectHelper.hookSafe(module, "${id}_thermal_${name}_${m.parameterCount}", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.disableThermalKillAndLimit) {
                                    null
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                }
            }
        }

        if (fw.disableBackgroundAutoKill || fw.disableThermalKillAndLimit) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.powerkeeper.controller.KillProcessController",
                module
            )?.let { cls ->
                for (name in listOf("shouldKillByCheckerPolicy", "addKillUidLocked")) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_kill_ctrl_$name", m) { chain ->
                                val c = config.system.framework
                                if (config.moduleEnabled && (c.disableBackgroundAutoKill || c.disableThermalKillAndLimit)) {
                                    false
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }
            }
        }

        return handles
    }
}
