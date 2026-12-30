package com.eggfine.hypergo.hook.rules.framework

import android.os.Binder
import android.view.SurfaceControl
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * A live wallpaper that only the lock screen has, behind the notifications of an unlocked phone.
 *
 * Unlocked, HyperOS hides its window, and there is nothing to mirror. Flyme shows it as well while the notifications are
 * open, and so does this: it lies below the wallpaper of the home screen, where nobody sees it, and System UI gets a mirror
 * of it. This follows `WallpaperController.updateWallpaperTokens` of Flyme 12.7.
 *
 * All of this runs under the lock of the window manager, so there is nothing in here that waits or asks anybody.
 * Verified against HyperOS 4.0.6 and 4.0.10.
 */
class LockWallpaperStrategy : HookStrategy {
    override val id = "shade_lock_wallpaper"
    override val targetPackage = "system"
    override val isSystemServer = true

    /** The `WallpaperWindowToken` that has to stay visible now, and the process that may see it. */
    @Volatile
    private var shown = WeakReference<Any>(null)

    @Volatile
    private var viewer = -1

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        config.whenSystemNeeds({ it.notifCc.shadeWallpaper }) { hook(module, classLoader, config, handles) }
        return handles
    }

    private fun hook(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore, handles: MutableList<XposedInterface.HookHandle>) {
        val boolean = Boolean::class.javaPrimitiveType!!
        val controller = ReflectHelper.loadClassOrNull(classLoader, WM + "WallpaperControllerImpl", module) ?: return
        val token = ReflectHelper.loadClassOrNull(classLoader, WM + "WallpaperWindowToken", module) ?: return
        val service = ReflectHelper.loadClassOrNull(classLoader, WM + "WindowManagerService", module) ?: return
        val update = ReflectHelper.findMethodByNameOrR8(controller, "updateWallpaperTokens", 4) ?: return
        val show = ReflectHelper.findMethodExactOrR8(token, "updateWallpaperWindows", boolean) ?: return
        val mirror = ReflectHelper.findMethodExactOrR8(service, "mirrorWallpaperSurface", Int::class.javaPrimitiveType!!) ?: return

        fun isOn() = config.moduleEnabled && config.system.notifCc.shadeWallpaper && !SafeModeFuse.isTripped(FUSE)
        fun <T> guarded(run: () -> T): T? = runCatching(run).onFailure { SafeModeFuse.recordFailure(module, FUSE, it) }.getOrNull()

        ReflectHelper.hookBefore(module, "${id}_update", update) { chain ->
            shown = WeakReference(
                if (!isOn() || chain.getArg(2) != true || chain.getArg(3) == true) null else guarded { wanted(chain.getArg(1)) }
            )
        }?.let(handles::add) ?: return
        ReflectHelper.hookSafe(module, "${id}_show", show) { chain ->
            val mine = shown.get()
            if (mine != null && mine === chain.thisObject && chain.getArg(0) == false) chain.proceed(arrayOf<Any?>(true)) else chain.proceed()
        }?.let(handles::add)
        ReflectHelper.hookSafe(module, "${id}_mirror", mirror) { chain ->
            if (chain.getArg(0) != LOCK_WALLPAPER) return@hookSafe chain.proceed()
            val mine = shown.get()
            if (mine == null || Binder.getCallingUid() != viewer) return@hookSafe null
            guarded {
                val surface = ReflectHelper.invokeMethod(mine, "getSurfaceControl") as? SurfaceControl
                if (surface?.isValid == true) MIRROR.invoke(null, surface) else null
            }
        }?.let(handles::add)
        // They lie in two archives, but may be compiled as one.
        runCatching { module.deoptimize(update) }
    }

    /** Null unless the notifications ask for a wallpaper, and the lock screen has one of its own. */
    private fun wanted(result: Any?): Any? {
        val target = ReflectHelper.getFieldValue<Any>(result, "wallpaperTarget") ?: return null
        if (ReflectHelper.getFieldValue<WindowManager.LayoutParams>(target, "mAttrs")?.type != NOTIFICATION_SHADE) return null
        val top = ReflectHelper.getFieldValue<Any>(result, "mTopWallpaper")
        fun tokenOf(name: String) = ReflectHelper.getFieldValue<Any>(ReflectHelper.getFieldValue<Any>(top, name), "mToken")
        val lock = tokenOf("mTopShowWhenLockedWallpaper") ?: return null
        if (lock === tokenOf("mTopHideWhenLockedWallpaper")) return null
        viewer = ReflectHelper.invokeMethod(target, "getOwningUid") as? Int ?: ReflectHelper.getFieldValue<Int>(target, "mOwnerUid") ?: return null
        return lock
    }

    companion object {
        /** In place of a display, for the lock screen's wallpaper instead of the one on top. No display has this number. */
        const val LOCK_WALLPAPER = 0x4847
        private const val WM = "com.android.server.wm."
        private const val FUSE = "shade_lock_wallpaper"

        /** `TYPE_NOTIFICATION_SHADE` */
        private const val NOTIFICATION_SHADE = 2040
        private val MIRROR by lazy { SurfaceControl::class.java.getMethod("mirrorSurface", SurfaceControl::class.java) }
    }
}
