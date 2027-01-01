package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** `hideOverlayAlertNotification`: no notification that an app is shown over others, by `AlertWindowNotification.post()V`. */
internal fun HookStrategy.installOverlayAlertNotificationHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.AlertWindowNotification")?.let { cls ->
        ReflectHelper.findMethodExactOrR8(cls, "post")
            ?.takeIf { it.returnType == Void.TYPE }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_hide_overlay_notif", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.hideOverlayAlertNotification) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }
}
