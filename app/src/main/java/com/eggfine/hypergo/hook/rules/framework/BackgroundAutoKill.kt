package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableBackgroundAutoKill`: `ProcessManagerService` ends no apps in the background.
 * - `com.android.server.am.ProcessManagerService`: `kill`, `killAllBackgroundExceptLocked`
 */
internal fun HookStrategy.installBackgroundAutoKillHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.am.ProcessManagerService", module)
        ?.let { cls ->
            for (name in listOf("kill", "killAllBackgroundExceptLocked")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_pms_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableBackgroundAutoKill) {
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
