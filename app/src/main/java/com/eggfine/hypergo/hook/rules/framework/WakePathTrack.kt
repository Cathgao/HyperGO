package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableWakePathTrack`: HyperOS does not keep track of which app starts which.
 * - `com.android.server.am.MonitorWakePathCallController`: `shouldTrack`, `shouldTrackSystemCall`
 */
internal fun HookStrategy.installWakePathTrackHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.am.MonitorWakePathCallController",
        module
    )?.let { cls ->
        for (name in listOf("shouldTrack", "shouldTrackSystemCall")) {
            ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_wakepath_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableWakePathTrack) {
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
