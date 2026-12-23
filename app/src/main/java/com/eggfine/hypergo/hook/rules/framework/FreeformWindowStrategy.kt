package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Floating windows (`system_server`): number of open windows and pausing at the screen edge.
 *
 * Verified against `miui-services.jar` of Xiaomi 17 Pro (`OS4.0.6.0.XBLCNXM`):
 * 1. `unlockFreeformLimit`:
 *    `MiuiFreeFormStackDisplayStrategy.getMaxMiuiFreeFormStackCount(String, MiuiFreeFormActivityStack)I`
 *    returns 2 (1 in some split screen layouts). `onMiuiFreeFormStasckAdded` closes the bottom window
 *    when there are more. Desktop mode has a limit of its own (4) and 0 means "no floating windows";
 *    both stay as they are.
 * 2. `keepPinnedFreeformActive`:
 *    `MiuiFreeFormGestureController.needForegroundPin(MiuiFreeFormActivityStack)Z` decides whether a
 *    window docked at the edge keeps running. Only games, allowlisted apps and some apps that are
 *    playing audio do. `Miui-WindowManager-Shell.jar` asks through `shouldForegroundPin(int)`, so
 *    System UI needs no hook.
 */
class FreeformWindowStrategy : HookStrategy {
    override val id: String = "system_freeform_window"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.framework.isFreeformActive()

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val fw = config.system.framework

        if (fw.unlockFreeformLimit) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.MiuiFreeFormStackDisplayStrategy",
                module
            )?.let { cls ->
                val target = ReflectHelper.findMethodByNameOrR8(cls, "getMaxMiuiFreeFormStackCount", 2)
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                if (target == null) {
                    HookLogger.warn(module, "method_missing", "id=$id method=getMaxMiuiFreeFormStackCount")
                    return@let
                }
                ReflectHelper.hookSafe(module, "${id}_max_count", target) { chain ->
                    val stock = chain.proceed()
                    if (stock is Int && stock in 1 until DESKTOP_MODE_LIMIT &&
                        config.moduleEnabled && config.system.framework.unlockFreeformLimit
                    ) {
                        Int.MAX_VALUE
                    } else {
                        stock
                    }
                }?.let { handles.add(it) }
                // A private method with one caller may have been inlined into it.
                for (caller in ReflectHelper.findAllMethodsByNameOrR8(cls, "onMiuiFreeFormStasckAdded")) {
                    runCatching { module.deoptimize(caller) }
                }
            }
        }

        if (fw.keepPinnedFreeformActive) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.MiuiFreeFormGestureController",
                module
            )?.let { cls ->
                val target = ReflectHelper.findMethodByNameOrR8(cls, "needForegroundPin", 1)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                if (target == null) {
                    HookLogger.warn(module, "method_missing", "id=$id method=needForegroundPin")
                    return@let
                }
                ReflectHelper.hookSafe(module, "${id}_foreground_pin", target) { chain ->
                    if (config.moduleEnabled && config.system.framework.keepPinnedFreeformActive) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private companion object {
        const val DESKTOP_MODE_LIMIT = 4
    }
}
