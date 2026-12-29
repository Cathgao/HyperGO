package com.eggfine.hypergo.hook.rules.island

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Android 17 Live Updates x HyperOS 4 Super Island 4.0, AI Notification Summary & Focus Unlock,
 * Island Gesture & Mini-Window Enhancement, and Lockscreen Flashlight Auto-On.
 *
 * Bytecode-verified against Xiaomi 17 Pro (`pandora`, `OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37):
 * - `_refs/com.android.systemui.apk` (`com.android.systemui`)
 * - `_refs/com.miui.notification.apk` (`com.miui.notification`)
 * - `_refs/miui.systemui.plugin.apk` (`miui.systemui.plugin`)
 *
 * Note on `miui.systemui.plugin` ClassLoader lifecycle:
 * HyperOS 4 loads `miui.systemui.plugin` BOTH inside `com.android.systemui` via `PluginInstance$PluginFactory` /
 * `DynamicIslandPluginController` AND in `miui.systemui.plugin`'s own component ClassLoader (e.g. `MiFlashlightActivity`).
 * `SharedPluginIslandInstaller` deduplicates per-ClassLoader identity so every hook installs at most once
 * regardless of which entry path loads the plugin first.
 */
class SystemUiLiveUpdatesStrategy : HookStrategy {
    override val id: String = "systemui_live_updates_island4"
    override val targetPackage: String = "com.android.systemui"

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. SystemUI NotificationSettingsManager -> unlock Focus Notification per-app states (-1 -> 1)
        // while preserving explicit user per-app OFF toggles (focusState == 0).
        val sysNotifSettingsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.notification.NotificationSettingsManager"
        )
        if (sysNotifSettingsCls != null) {
            for (methodName in listOf(
                "canShowFocusState",
                "canShowFocusStateApp",
                "canShowFocusMediaState",
                "canShowFocusCallKitState"
            )) {
                ReflectHelper.findMethodExactOrR8(
                    sysNotifSettingsCls,
                    methodName,
                    Context::class.java,
                    String::class.java
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_sys_$methodName", m) { chain ->
                        val orig = chain.proceed() as? Int ?: -1
                        if (orig == -1 &&
                            config.moduleEnabled &&
                            (config.system.island4.unlockAiNotifSummaryAndFocus ||
                                config.system.island4.bridgeProgressToIsland)
                        ) {
                            1
                        } else {
                            orig
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Bridge into miui.systemui.plugin ClassLoader hosted inside com.android.systemui
        installPluginBridgeHooks(module, classLoader, config, handles)

        return handles
    }

    private fun installPluginBridgeHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val tryBridgeFromInstance: (Any?) -> Unit = { pluginInstance ->
            if (pluginInstance != null) {
                val factory = ReflectHelper.getFieldValue<Any>(pluginInstance, "pluginFactory")
                val pkg = ReflectHelper.getFieldValue<String>(pluginInstance, "packageName")
                    ?: ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")?.packageName
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")?.packageName
                if (pkg == PLUGIN_PKG && factory != null) {
                    val pluginCl = ReflectHelper.invokeMethod(factory, "createClassLoader") as? ClassLoader
                    if (pluginCl != null) {
                        SharedPluginIslandInstaller.installOnce(module, pluginCl, config)
                    }
                }
            }
        }

        val pluginInstanceCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance"
        )
        if (pluginInstanceCls != null) {
            ReflectHelper.findMethodExactOrR8(pluginInstanceCls, "loadPlugin")?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_pi_load", m) { chain ->
                    tryBridgeFromInstance(chain.thisObject)
                }?.let { handles.add(it) }
            }
        }

        val pluginFactoryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
        )
        if (pluginFactoryCls != null) {
            val resolvePkg: (Any?, Context?) -> String? = { factory, ctx ->
                val appInfo = ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")
                val comp = ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "mComponentName")
                appInfo?.packageName ?: comp?.packageName ?: ctx?.packageName
            }

            ReflectHelper.findMethodExactOrR8(pluginFactoryCls, "createClassLoader")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pf_cl", m) { chain, result ->
                    val pluginCl = result as? ClassLoader ?: return@hookAfter
                    if (resolvePkg(chain.thisObject, null) == PLUGIN_PKG) {
                        SharedPluginIslandInstaller.installOnce(module, pluginCl, config)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(pluginFactoryCls, "createPluginContext")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pf_ctx", m) { chain, result ->
                    val ctx = result as? Context ?: return@hookAfter
                    if (resolvePkg(chain.thisObject, ctx) == PLUGIN_PKG) {
                        ctx.classLoader?.let { SharedPluginIslandInstaller.installOnce(module, it, config) }
                    }
                }?.let { handles.add(it) }
            }
        }

        val diPluginCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.DynamicIslandPluginController"
        )
        if (diPluginCtrlCls != null) {
            ReflectHelper.findMethodByNameOrR8(diPluginCtrlCls, "onPluginLoaded", 3)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_di_loaded", m) { chain ->
                    val plugin = chain.getArg(0)
                    val pluginCtx = chain.getArg(1) as? Context
                    val rawPlugin = ReflectHelper.getFieldValue<Any>(plugin, "mInstance") ?: plugin
                    val pluginCl = pluginCtx?.classLoader ?: rawPlugin?.javaClass?.classLoader
                    if (pluginCl != null) {
                        SharedPluginIslandInstaller.installOnce(module, pluginCl, config)
                    }
                }?.let { handles.add(it) }
            }
        }
    }
}
