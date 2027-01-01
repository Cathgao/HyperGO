package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** `hideLowBattery20Dialog`: no dialog, sound or notification for a low battery. `PowerSaveService` runs in `.remote`. */
internal fun HookStrategy.installLowBatteryHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    for ((name, target) in listOf(
        "low_bat_dialog" to SecurityCenterTargets.showLowBattery,
        "low_bat_sound" to SecurityCenterTargets.playLowBattery,
        "low_bat_notice" to SecurityCenterTargets.notifyLowBattery
    )) {
        val method = target.find(classLoader) ?: continue
        ReflectHelper.hookSafe(module, "${id}_$name", method) { chain ->
            if (config.moduleEnabled && config.system.security.hideLowBattery20Dialog) {
                null
            } else {
                chain.proceed()
            }
        }?.let(handles::add)
    }
}
