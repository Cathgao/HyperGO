package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.content.Context
import com.eggfine.hypergo.hook.compat.SecurityAddTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONObject

/**
 * Game Booster & SecurityAdd toolbox purification strategy for HyperOS 4 (`com.miui.securityadd`).
 *
 * Bytecode-verified against HyperOS 4.0.6.0 (`OS4.0.6.0.XBLCNXM`, SDK 37) `com.miui.securityadd.apk`:
 * 1. `com.miui.gamebooster.SysInfoUtil.getConfigrationJson(Context) -> String`:
 *    - Rewrites `"is_international": true` in the returned configuration JSON so Game Booster
 *      suppresses CN Game Center ad feeds, promotional banners, and mini-game recommendations
 *      without needing a global `JSONObject.put` hook.
 * 2. `com.miui.gamebooster.xunyou.XunyouNewUserDialogHelper`:
 *    - `showXunyouNewUserDialog(Activity)` & `showPrivacyConfirmDialog(Activity)` -> no-op
 *      to suppress Xunyou accelerator promotional popups.
 * 3. `com.market.internal.DesktopRecommendManager`:
 *    - Blocks background `loadDesktopRecommendInfo` requests when toolbox purification is active.
 */
class SecurityAddToolboxStrategy : HookStrategy {
    override val id: String = "security_add_toolbox_clean"
    override val targetPackage: String = "com.miui.securityadd"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Force is_international = true in Game Booster SysInfoUtil.getConfigrationJson(Context)
        SecurityAddTargets.configuration.find(classLoader)?.let { configJsonMethod ->
            ReflectHelper.hookSafe(module, "${id}_gb_config_json", configJsonMethod) { chain ->
                val raw = chain.proceed() as? String ?: return@hookSafe null
                if (!config.moduleEnabled || !config.system.security.cleanSidebarGameVideoToolbox) {
                    return@hookSafe raw
                }
                runCatching {
                    JSONObject(raw).put("is_international", true).toString()
                }.getOrDefault(raw)
            }?.let(handles::add)
        }

        // 2. Suppress Xunyou accelerator promotional new-user & privacy dialogs
        for (m in listOfNotNull(SecurityAddTargets.offerXunyou.find(classLoader), SecurityAddTargets.askXunyouPrivacy.find(classLoader))) {
            ReflectHelper.hookSafe(module, "${id}_xunyou_${m.name}", m) { chain ->
                if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }

        // 3. Block Market SDK DesktopRecommendManager recommendation fetches inside SecurityAdd
        ReflectHelper.loadClassOrNull(classLoader, "com.market.internal.DesktopRecommendManager")
            ?.let { recCls ->
                for (m in recCls.declaredMethods) {
                    if (m.name == "loadDesktopRecommendInfo" && m.returnType == Void.TYPE) {
                        m.isAccessible = true
                        ReflectHelper.hookSafe(module, "${id}_desktop_rec_${m.parameterCount}", m) { chain ->
                            if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let(handles::add)
                    }
                }
            }

        return handles
    }
}
