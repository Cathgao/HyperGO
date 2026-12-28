package com.eggfine.hypergo.hook.rules.theme

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** Lets [IconBridge] answer. It hooks nothing, and stays on without the module so that the icons can always go back. */
class FlymeIconsStrategy : HookStrategy {
    override val id = "flyme_icons"
    override val targetPackage = "system"
    override val isSystemServer = true
    override val isInternal = true

    override fun isEnabled(config: HookConfigStore) = true

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        IconBridge.register(module)
        return emptyList()
    }
}
