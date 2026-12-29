package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Direct plugin-side entry for `miui.systemui.plugin` (Control Center + MIUI Volume Dialog).
 * Shares idempotent per-ClassLoader hook state with `SystemUiNotifAndCcStrategy`.
 */
class PluginControlCenterStrategy : HookStrategy {
    override val id: String = "plugin_control_center"
    override val targetPackage: String = "miui.systemui.plugin"
    override val matchAllSubProcesses: Boolean = true

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = SharedPluginControlCenterInstaller.installIfNeeded(module, classLoader, config)
        config.observe({ it.notifCc }) {
            mainHandler.post {
                SharedPluginControlCenterInstaller.applyLivePluginConfigChanges(config)
            }
        }
        return handles
    }
}
