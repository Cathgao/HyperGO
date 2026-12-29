package com.eggfine.hypergo.hook.rules.island

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Direct scope strategy for `miui.systemui.plugin` (covers standalone `MiFlashlightActivity` process
 * as well as direct plugin package loads, sharing idempotent ClassLoader deduplication with
 * [SystemUiLiveUpdatesStrategy]).
 */
class PluginIslandAndFlashlightStrategy : HookStrategy {
    override val id: String = "plugin_island4_and_flashlight"
    override val targetPackage: String = PLUGIN_PKG
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        return SharedPluginIslandInstaller.installOnce(module, classLoader, config)
    }
}
