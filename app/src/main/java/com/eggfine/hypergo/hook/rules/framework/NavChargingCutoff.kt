package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `unlockNavChargingCutoff`: the phone goes on charging during navigation.
 * - `com.android.server.MiuiBatteryIntelligence.isSupportNavigationCharge()Z`
 * - `com.android.server.MiuiBatteryIntelligence$BatteryNotificationListernerService`:
 *   `isNavigationStatus`, `isTargetEnvironment`, `sendNavigationBroadcast`
 */
internal fun HookStrategy.installUnlockNavChargingCutoffHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.MiuiBatteryIntelligence",
        module
    )?.let { biCls ->
        ReflectHelper.findMethodExactOrR8(biCls, "isSupportNavigationCharge")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_nav_chg_support", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }

    // Exact real-device HyperOS 4 inner class spelling: `BatteryNotificationListernerService`
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.MiuiBatteryIntelligence\$BatteryNotificationListernerService"
    )?.let { navListenerCls ->
        for (name in listOf("isNavigationStatus", "isTargetEnvironment")) {
            ReflectHelper.findAllMethodsByNameOrR8(navListenerCls, name)
                .filter { it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_nav_chg_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        ReflectHelper.findMethodExactOrR8(navListenerCls, "sendNavigationBroadcast")
            ?.takeIf { it.returnType == Void.TYPE }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_nav_chg_send_broadcast", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
