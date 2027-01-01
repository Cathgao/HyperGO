package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.ArrayList

/**
 * `cleanSidebarGameVideoToolbox`: no recommended apps in the sidebar and no messages of Game Turbo.
 * `liftVideoToolboxHeatLimit`: the video toolbox takes the phone for a cool one.
 */
internal fun HookStrategy.installToolboxAndSidebarHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 1. Sidebar recommended apps loader
    SecurityCenterTargets.sidebarApps.find(classLoader)?.let { method ->
        if (ArrayList::class.java.isAssignableFrom(method.returnType)) {
            ReflectHelper.hookSafe(module, "${id}_sidebar_no_recommend", method) { chain ->
                if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                    ArrayList<Any>()
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }
    }

    // 2. Game Turbo floating startup & wild-mode toast suppression
    for (m in SecurityCenterTargets.showGameToast.mapNotNull { it.find(classLoader) }) {
        if (m.returnType == Void.TYPE) {
            ReflectHelper.hookSafe(module, "${id}_game_toast_${m.name}", m) { chain ->
                if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }
    }

    // 3. Video Toolbox thermal threshold override
    SecurityCenterTargets.boardTemperature.find(classLoader)?.let { tempMethod ->
        ReflectHelper.hookSafe(module, "${id}_video_temp_normal", tempMethod) { chain ->
            if (config.moduleEnabled && config.system.security.liftVideoToolboxHeatLimit) {
                25.0f
            } else {
                chain.proceed()
            }
        }?.let(handles::add)
    }
}
