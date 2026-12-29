package com.eggfine.hypergo.hook.rules.island

import android.app.Notification
import android.content.Context
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * AI Notification Summary & Focus Notification App List unlock in MIUI Notification Center
 * (`com.miui.notification` & `:remote`).
 *
 * Bytecode-verified against `_refs/com.miui.notification.apk`:
 * 1. `miui.notification.common.helper.SettingsHelper`:
 *    - `canShowFocus(Context, String): int`, `canShowFocusMedia(Context, String): int`,
 *      `canShowFocusCallKit(Context, String): int`, `getFoldImportance(String): int`:
 *      promotes `-1` (non-whitelisted / hidden from `FocusNotificationsActivity` by `AppListLoader.d(AppItem)`)
 *      to `1` so every installed app appears and is toggleable in Focus Notification settings while respecting `0` (user OFF).
 * 2. `miui.notification.common.util.SystemUtils`:
 *    - `getModelStatus(String, Context): Boolean? -> Boolean.TRUE` (prevents `AiNotificationSettingFragment.checkAiModelState()`
 *      from resetting `ai_notification_setting` to `0`).
 *    - `isMiAccountLogin(Context): boolean -> true` (bypasses mandatory Xiaomi Account login gate in `AiNotificationSettingFragment`).
 *    - `shouldSuppressFold(): boolean -> false` & `AggregateSettingHelper.isSupportFold(): boolean -> true`.
 */
class MiuiNotificationFocusStrategy : HookStrategy {
    override val id: String = "miui_notification_ai_and_focus"
    override val targetPackage: String = "com.miui.notification"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. SettingsHelper -> expose all installed apps in FocusNotificationsActivity & FocusSubNotificationsActivity
        val settingsHelperCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "miui.notification.common.helper.SettingsHelper"
        )
        if (settingsHelperCls != null) {
            for (methodName in listOf("canShowFocus", "canShowFocusMedia", "canShowFocusCallKit")) {
                ReflectHelper.findMethodExactOrR8(
                    settingsHelperCls,
                    methodName,
                    Context::class.java,
                    String::class.java
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_sh_$methodName", m) { chain ->
                        val orig = chain.proceed() as? Int ?: -1
                        if (orig == -1 && config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                            1
                        } else {
                            orig
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(settingsHelperCls, "getFoldImportance", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_sh_fold_importance", m) { chain ->
                    val orig = chain.proceed() as? Int ?: -1
                    if (orig == -1 && config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        1
                    } else {
                        orig
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. SystemUtils -> unlock AI Notification Summary model status, Mi Account gate, and smart fold
        val sysUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "miui.notification.common.util.SystemUtils"
        )
        if (sysUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(
                sysUtilsCls,
                "getModelStatus",
                String::class.java,
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ai_model_status", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        java.lang.Boolean.TRUE
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(sysUtilsCls, "isMiAccountLogin", Context::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ai_mi_account", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(sysUtilsCls, "shouldSuppressFold")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_suppress_fold", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. AggregateSettingHelper.isSupportFold() -> true
        val aggregateCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "miui.notification.common.helper.AggregateSettingHelper"
        )
        if (aggregateCls != null) {
            ReflectHelper.findMethodExactOrR8(aggregateCls, "isSupportFold")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_support_fold", m) { chain ->
                    if (config.moduleEnabled && config.system.island4.unlockAiNotifSummaryAndFocus) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
