package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `disableClipboardToast`: no message when an app reads the clipboard.
 * - `com.android.server.clipboard.ClipboardServiceStubImpl`: `isNeedToast`, `onShowAccessToast`
 */
internal fun HookStrategy.installClipboardToastHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.clipboard.ClipboardServiceStubImpl",
        module
    )?.let { cls ->
        for (name in listOf("isNeedToast", "onShowAccessToast")) {
            ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_clip_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableClipboardToast) {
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
