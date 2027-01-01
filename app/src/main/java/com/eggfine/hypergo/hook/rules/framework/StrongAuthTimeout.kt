package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableStrongAuthTimeout`: the lock screen does not ask for the PIN or password every 72 hours.
 * - `com.android.server.locksettings.LockSettingsStrongAuth`: `handleScheduleStrongAuthTimeout`,
 *   `rescheduleStrongAuthTimeoutAlarm`
 */
internal fun HookStrategy.installStrongAuthTimeoutHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.locksettings.LockSettingsStrongAuth",
        module
    )?.let { cls ->
        for (name in listOf("handleScheduleStrongAuthTimeout", "rescheduleStrongAuthTimeoutAlarm")) {
            ReflectHelper.findAllMethodsByNameOrR8(cls, name)
                .filter { it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_strong_auth_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableStrongAuthTimeout) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }
}
