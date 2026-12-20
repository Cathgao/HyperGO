package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.content.Context
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONObject
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher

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
        val configJsonDesc = DexKitCacheManager.getOrFindMethod("secadd_gb_config_json") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("java.lang.String")
                        .paramTypes("android.content.Context")
                        .usingStrings("is_international", "gpu_enable")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(
            "com.miui.gamebooster.SysInfoUtil",
            "getConfigrationJson",
            listOf("android.content.Context")
        )

        val configJsonMethod = configJsonDesc.resolve(classLoader)
            ?: ReflectHelper.loadClassOrNull(classLoader, "com.miui.gamebooster.SysInfoUtil")
                ?.let { ReflectHelper.findMethodExactOrR8(it, "getConfigrationJson", Context::class.java) }

        if (configJsonMethod != null && configJsonMethod.returnType == String::class.java) {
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
        val xunyouDesc = DexKitCacheManager.getOrFindMethod("secadd_xunyou_new_user_dlg") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .returnType("void")
                        .paramTypes("android.app.Activity")
                        .usingStrings("gt_xunyou_net_privacy_alter_not_show")
                )
            ).singleOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        } ?: DexMethodDescriptor(
            "com.miui.gamebooster.xunyou.XunyouNewUserDialogHelper",
            "showXunyouNewUserDialog",
            listOf("android.app.Activity")
        )

        val xunyouCls = ReflectHelper.loadClassOrNull(classLoader, xunyouDesc.className)
            ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.miui.gamebooster.xunyou.XunyouNewUserDialogHelper"
            )
        if (xunyouCls != null) {
            for (methodName in listOf(xunyouDesc.methodName, "showXunyouNewUserDialog", "showPrivacyConfirmDialog").distinct()) {
                ReflectHelper.findMethodExactOrR8(xunyouCls, methodName, Activity::class.java)?.let { m ->
                    if (m.returnType == Void.TYPE) {
                        ReflectHelper.hookSafe(module, "${id}_xunyou_$methodName", m) { chain ->
                            if (config.moduleEnabled && config.system.security.cleanSidebarGameVideoToolbox) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let(handles::add)
                    }
                }
            }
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
