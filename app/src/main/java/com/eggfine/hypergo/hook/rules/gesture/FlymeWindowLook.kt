package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.content.res.Resources
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * New small windows get the size, place and corners of Flyme.
 *
 * HyperOS works out the place with `MiuiMultiWindowUtils` in whichever process opens the window: the system, System UI, or
 * Security for the sidebar. All of them take their numbers from `MiuiFreeformLaunchConfig.getFreeformArg` and keep the result
 * within the screen afterwards. The home screen has no Java code of its own that could be asked. Tablets and the inner screen
 * of foldables stay as they are.
 */
internal object FlymeWindowLook {
    private const val CONFIG = "android.util.MiuiFreeformLaunchConfig"
    private const val UTILS = "android.util.MiuiMultiWindowUtils"

    /** `MiuiMultiWindowUtils.getScreenType`: 0 is the outer screen of a foldable, 1 a phone. */
    private val PHONES = 0..1

    /** `FREEFORM_ROUND_CORNER / 1.414` */
    private const val STOCK_CORNER_DP = 25.8f / 1.414f

    fun isOn(config: HookConfigStore) = config.moduleEnabled && config.system.flyme.windowLook

    fun size(id: String, module: XposedModule, loader: ClassLoader, config: HookConfigStore): XposedInterface.HookHandle? {
        val method = ReflectHelper.loadClassOrNull(loader, CONFIG, module)?.let { ReflectHelper.findMethodByNameOrR8(it, "getFreeformArg", 4) }
        if (method == null) {
            HookLogger.warn(module, "method_missing", "id=$id method=getFreeformArg")
            return null
        }
        return ReflectHelper.hookSafe(module, "${id}_size", method) { chain ->
            val stock = chain.proceed()
            val upright = chain.getArg(0) as? Boolean
            val wide = chain.getArg(1) as? Boolean
            val screen = chain.getArg(2) as? Int
            val kind = chain.getArg(3) as? Int
            if (!isOn(config) || upright == null || wide == null || screen !in PHONES || kind == null || kind == FlymeWindowShape.ORIGINAL) return@hookSafe stock
            val original = method.invoke(null, upright, wide, screen, FlymeWindowShape.ORIGINAL) as? Float ?: return@hookSafe stock
            val metrics = Resources.getSystem().displayMetrics
            val width = metrics.widthPixels / metrics.density
            val height = metrics.heightPixels / metrics.density
            FlymeWindowShape.value(kind, upright, wide, original, minOf(width, height), maxOf(width, height)) ?: stock
        }
    }

    fun corners(id: String, module: XposedModule, loader: ClassLoader, config: HookConfigStore): XposedInterface.HookHandle? {
        val utils = ReflectHelper.loadClassOrNull(loader, UTILS, module) ?: return null
        val method = ReflectHelper.findMethodExactOrR8(utils, "getFreeformRoundCorner", Context::class.java) ?: return null
        return ReflectHelper.hookSafe(module, "${id}_corners", method) { chain ->
            val stock = chain.proceed()
            val isPhone = isOn(config) && (ReflectHelper.invokeStaticMethod(utils, "getScreenType", chain.getArg(0)) as? Int) in PHONES
            if (isPhone && stock is Float) stock * FlymeWindowShape.CORNER_DP / STOCK_CORNER_DP else stock
        }
    }
}

class FlymeWindowSystemStrategy : HookStrategy {
    override val id = "flyme_window_look"
    override val targetPackage = "system"
    override val isSystemServer = true
    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore) =
        listOfNotNull(FlymeWindowLook.size(id, module, classLoader, config))
}

class FlymeWindowSystemUiStrategy : HookStrategy {
    override val id = "flyme_window_look_ui"
    override val targetPackage = "com.android.systemui"
    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore) =
        listOfNotNull(FlymeWindowLook.size(id, module, classLoader, config), FlymeWindowLook.corners(id, module, classLoader, config))
}

class FlymeWindowSidebarStrategy : HookStrategy {
    override val id = "flyme_window_look_sidebar"
    override val targetPackage = "com.miui.securitycenter"
    override val matchAllSubProcesses = true
    override val isInternal = true
    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore) =
        listOfNotNull(FlymeWindowLook.size(id, module, classLoader, config))
}
