package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** `allowAllRotations`: the screen turns upside down as well, with `DisplayRotation.getAllowAllRotations()I`. */
internal fun HookStrategy.installAllRotationsHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.DisplayRotation", module)?.let { cls ->
        ReflectHelper.findMethodExactOrR8(cls, "getAllowAllRotations")
            ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_all_rotations", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.allowAllRotations) {
                        1
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
