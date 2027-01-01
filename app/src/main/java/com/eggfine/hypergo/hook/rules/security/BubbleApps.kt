package com.eggfine.hypergo.hook.rules.security

import android.content.Context
import android.content.Intent
import android.util.ArrayMap
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor

/** `unlockBubbleWhitelist`: lists every app with an icon among those that can open in a bubble, switched off at first. */
internal class BubbleApps(private val id: String) {
    @Volatile
    private var lastBubbleUnlockState: Int = -1

    @Suppress("UNCHECKED_CAST")
    fun installBubbleAppListHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val settingsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.bubbles.settings.BubblesSettings"
        ) ?: return
        val bubbleAppCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.bubbles.settings.BubbleApp"
        ) ?: return

        val bubbleAppCtor: Constructor<*> = runCatching {
            bubbleAppCls.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        }.getOrNull() ?: return

        val setCheckedMethod = ReflectHelper.findMethodExactOrR8(
            bubbleAppCls,
            "setChecked",
            Boolean::class.javaPrimitiveType!!
        )
        val contextField = ReflectHelper.findFieldOrNull(settingsCls, "mContext")
        val userIdField = ReflectHelper.findFieldOrNull(settingsCls, "mCurrentUserId")
        val mapField = ReflectHelper.findFieldOrNull(settingsCls, "mBubbleAppMaps")
        val initAppsMethod = ReflectHelper.findMethodExactOrR8(settingsCls, "initBubbleApps")

        ReflectHelper.findMethodExactOrR8(settingsCls, "getDefaultBubbles")?.let { getDefaultMethod ->
            ReflectHelper.hookSafe(module, "${id}_bubble_default_apps", getDefaultMethod) { chain ->
                val map = chain.proceed() as? ArrayMap<String, Any> ?: return@hookSafe null
                val unlocked = config.moduleEnabled && config.system.security.unlockBubbleWhitelist
                lastBubbleUnlockState = if (unlocked) 1 else 0
                if (!unlocked) return@hookSafe map

                val instance = chain.thisObject ?: return@hookSafe map
                val ctx = (runCatching { contextField?.get(instance) as? Context }.getOrNull())
                    ?: return@hookSafe map
                val userId = (runCatching { userIdField?.getInt(instance) }.getOrNull()) ?: 0

                val extraPkgs = LinkedHashSet<String>()
                runCatching {
                    val multiWinCls = ReflectHelper.loadClassOrNull(classLoader, "android.util.MiuiMultiWindowUtils")
                    if (multiWinCls != null) {
                        val freeformList = ReflectHelper.invokeStaticMethod(
                            multiWinCls,
                            "getFreeformSuggestionList",
                            ctx
                        ) as? List<*>
                        freeformList?.forEach { p -> (p as? String)?.takeIf { it.isNotBlank() }?.let(extraPkgs::add) }
                    }
                }
                runCatching {
                    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    ctx.packageManager.queryIntentActivities(launcherIntent, 0).forEach { ri ->
                        ri.activityInfo?.packageName?.takeIf { it.isNotBlank() }?.let(extraPkgs::add)
                    }
                }

                for (pkg in extraPkgs) {
                    if (!map.containsKey(pkg)) {
                        val appObj = runCatching { bubbleAppCtor.newInstance(pkg, userId) }.getOrNull() ?: continue
                        runCatching { setCheckedMethod?.invoke(appObj, false) }
                        map[pkg] = appObj
                    }
                }
                map
            }?.let(handles::add)
        }

        ReflectHelper.findMethodExactOrR8(settingsCls, "getSupportBubbleApps")?.let { supportMethod ->
            ReflectHelper.hookBefore(module, "${id}_bubble_sync_toggle", supportMethod) { chain ->
                val instance = chain.thisObject ?: return@hookBefore
                val desired = if (config.moduleEnabled && config.system.security.unlockBubbleWhitelist) 1 else 0
                if (lastBubbleUnlockState != -1 && lastBubbleUnlockState != desired) {
                    lastBubbleUnlockState = desired
                    val appMap = runCatching { mapField?.get(instance) as? ArrayMap<*, *> }.getOrNull()
                    if (appMap != null && initAppsMethod != null) {
                        runCatching {
                            appMap.clear()
                            initAppsMethod.invoke(instance)
                        }
                    }
                }
            }?.let(handles::add)
        }
    }
}
