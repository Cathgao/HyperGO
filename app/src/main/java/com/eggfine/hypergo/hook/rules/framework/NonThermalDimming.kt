package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableNonThermalDimming`: neither its content nor the battery makes the screen darker. Heat still does.
 * - `com.android.server.display.DisplayPowerControllerImpl`: `adjustBrightnessByBcbc`,
 *   `adjustBrightnessByOpr`, `applyWhitelistBrightnessCapForManual`, `isBatteryLevelLimitEnabled`,
 *   `updateBatteryBrightness`, `updateBrightnessByBatteryLevelAndPlugged`, `isSupportManualDynamicBrightness`
 * - `com.android.server.display.ManualMaxBrightnessController.isSupportManualDynamicRange()Z`
 * - `com.android.server.display.BrightnessRangeControllerImpl.isSupportDynamicRange()Z`
 */
internal fun HookStrategy.installDisableNonThermalDimmingHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // Strictly leaves adjustBrightnessByThermal untouched (preserves hardware thermal safety)
    // while disabling non-thermal BCBC, OPR, whitelist cap, cycle-count/low-battery clamp & indoor dynamic cap.
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.display.DisplayPowerControllerImpl",
        module
    )?.let { dpcCls ->
        val passthroughFloatMethods = listOf(
            "adjustBrightnessByBcbc",
            "adjustBrightnessByOpr",
            "applyWhitelistBrightnessCapForManual"
        )
        for (name in passthroughFloatMethods) {
            ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                .filter {
                    it.returnType == Float::class.javaPrimitiveType &&
                        it.parameterCount >= 1 &&
                        it.parameterTypes[0] == Float::class.javaPrimitiveType
                }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                            chain.getArg(0) as? Float ?: chain.proceed()
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        val falseBoolMethods = listOf(
            "isBatteryLevelLimitEnabled",
            "isSupportManualDynamicBrightness"
        )
        for (name in falseBoolMethods) {
            ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                .filter { it.returnType == Boolean::class.javaPrimitiveType && it.parameterCount == 0 }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        for (name in listOf("updateBatteryBrightness", "updateBrightnessByBatteryLevelAndPlugged")) {
            ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                .filter { it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                            chain.thisObject?.let { self ->
                                ReflectHelper.setFieldValue(self, "mLowBatteryLimitBrightness", 1.0f)
                            }
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }

    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.display.ManualMaxBrightnessController"
    )?.let { manualCls ->
        ReflectHelper.findMethodExactOrR8(manualCls, "isSupportManualDynamicRange")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_nondim_manual_dyn", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }

    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.display.BrightnessRangeControllerImpl"
    )?.let { rangeCls ->
        ReflectHelper.findMethodExactOrR8(rangeCls, "isSupportDynamicRange")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_nondim_range_dyn", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
