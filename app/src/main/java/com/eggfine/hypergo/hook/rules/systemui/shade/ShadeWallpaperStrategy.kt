package com.eggfine.hypergo.hook.rules.systemui.shade

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * The wallpaper of the lock screen behind the notifications, as in Flyme: it comes down with the finger, blurred at first
 * and sharp once the shade is open. A picture is drawn, and a live wallpaper is mirrored, so that Alive goes on moving.
 *
 * Verified against HyperOS 4.0.6 and 4.0.10, whose classes are the same here:
 * - `NotificationPanelExpandController.notifyExpandHeightChanged(height, threshold, tracking, animate)` tells every step of
 *   the finger and where the panel comes to rest, `setVisible` that the window is hidden next.
 * - `ShadeBlendBlurControllerImpl` blurs the app behind the shade through its `BlurProvider` and `BlendBackground`.
 * - `NotificationShadeWindowControllerImpl` says with `FLAG_SHOW_WALLPAPER` that its window stands on the wallpaper. HyperOS
 *   does so only on the lock screen. Over an app a live wallpaper would sleep without it, and hear no commands.
 *
 * The hooks that run with every frame are there only once the switch has been on, and read [isOn] first.
 */
class ShadeWallpaperStrategy : HookStrategy {
    override val id: String = "shade_wallpaper"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(ShadeStage::class.java, ShadeWallpapers::class.java)

    /** What the rest needs, made when the switch is on for the first time. */
    private class Parts(module: XposedModule, classLoader: ClassLoader, host: ShadeHost, main: Handler) {
        private val worker = HandlerThread("HyperGO-shade", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper
        val wallpapers = ShadeWallpapers(module, classLoader, Handler(worker), main)
        val stage = ShadeStage(module, host, wallpapers, ShadeCommands(worker), PLACE)

        init {
            wallpapers.onChange = stage::onWallpaperChanged
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val host = ShadeHost()
    private lateinit var module: XposedModule
    private lateinit var config: HookConfigStore
    private lateinit var classLoader: ClassLoader

    @Volatile
    private var parts: Parts? = null

    /** The one thing that the hooks look at while the switch is off. */
    @Volatile
    private var isOn = false

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        this.module = module
        this.classLoader = classLoader
        this.config = config
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // Runs once, when SystemUI starts. Later there would be no way to find it.
        val blur = ReflectHelper.loadClassOrNull(classLoader, BLUR, module) ?: return handles
        ReflectHelper.findMethodByNameOrR8(blur, "start", 0)?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_start", method) { chain, _ ->
                host.blur = chain.thisObject
                main.post(::sync)
            }?.let(handles::add)
        }
        config.whenSystemNeeds({ it.notifCc.shadeWallpaper }) {
            installPanel(handles)
            installBlur(blur, handles)
            installWindow(handles)
            installSwipe(handles)
        }
        config.observe({ it.notifCc.shadeWallpaper to it.notifCc.shadeWallpaperFade }) { main.post(::sync) }
        return handles
    }

    /** Follows the settings, and starts once SystemUI has built its window. */
    private fun sync() {
        val settings = config.system.notifCc
        val blur = host.blur
        val wanted = config.moduleEnabled && settings.shadeWallpaper && blur != null
        if (!wanted) {
            isOn = false
            parts?.run {
                stage.end("off")
                wallpapers.stop()
            }
            return
        }
        val parts = parts ?: Parts(module, classLoader, host, main).also { parts = it }
        parts.stage.isFade = settings.shadeWallpaperFade
        if (isOn || parts.stage.isBroken || SafeModeFuse.isTripped(ShadeStage.FUSE)) return
        val context = ReflectHelper.getFieldValue<Context>(blur, "applicationContext") ?: ReflectHelper.currentApplication() ?: return
        parts.wallpapers.watch(context)
        isOn = true
    }

    /** Null while there is nothing to do, or when something calls from another thread than the views have. */
    private fun stage(): ShadeStage? =
        if (!isOn) null else parts?.stage?.takeUnless { it.isBroken || Looper.myLooper() !== Looper.getMainLooper() }

    private fun installPanel(handles: MutableList<XposedInterface.HookHandle>) {
        val panel = ReflectHelper.loadClassOrNull(classLoader, PANEL, module) ?: return
        val float = Float::class.javaPrimitiveType!!
        val boolean = Boolean::class.javaPrimitiveType!!
        ReflectHelper.findMethodExactOrR8(panel, "notifyExpandHeightChanged", float, float, boolean, boolean)?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_height", method) { chain, _ ->
                val stage = stage() ?: return@hookAfter
                stage.onHeight(
                    chain.thisObject ?: return@hookAfter,
                    chain.getArg(0) as Float, chain.getArg(1) as Float, chain.getArg(2) as Boolean, chain.getArg(3) as Boolean
                )
            }?.let(handles::add)
        }
        ReflectHelper.findMethodExactOrR8(panel, "setVisible", boolean)?.let { method ->
            // Before, as the wallpaper hears nothing any more once the window has gone.
            ReflectHelper.hookBefore(module, "${id}_visible", method) { chain ->
                val stage = stage() ?: return@hookBefore
                if (chain.getArg(0) == false) stage.onHidden()
            }?.let(handles::add)
        }
    }

    private fun installBlur(controller: Class<*>, handles: MutableList<XposedInterface.HookHandle>) {
        val provider = ReflectHelper.loadClassOrNull(classLoader, "$BLUR\$BlurProvider", module) ?: return
        val grey = ReflectHelper.loadClassOrNull(classLoader, "$BLUR\$BlendBackground", module) ?: return

        /** Hands on what [ShadeBlur] makes of the only argument. */
        fun change(owner: Class<*>, key: String, name: String, type: Class<*>, by: ShadeBlur.(Any?, Any?) -> Any?) {
            val method = ReflectHelper.findMethodExactOrR8(owner, name, type) ?: return
            ReflectHelper.hookSafe(module, "${id}_$key", method) { chain ->
                val blur = stage()?.blur ?: return@hookSafe chain.proceed()
                val wanted = chain.getArg(0)
                val given = blur.by(chain.thisObject, wanted)
                if (given == wanted) chain.proceed() else chain.proceed(arrayOf(given))
            }?.let(handles::add)
        }

        val boolean = Boolean::class.javaPrimitiveType!!
        change(provider, "ratio", "setBlurRatio", Float::class.javaPrimitiveType!!) { target, value -> ratio(target, value as Float) }
        change(provider, "blur_on", "setEnabled", boolean) { target, value -> enabled(target, value as Boolean) }
        change(provider, "through", "setPassBlur", boolean) { target, value -> lookingThrough(target, value as Boolean) }
        change(grey, "grey_on", "setEnabled", boolean) { target, value -> enabled(target, value as Boolean) }
        ReflectHelper.findMethodExactOrR8(grey, "applyBlendColors")?.let { method ->
            ReflectHelper.hookSafe(module, "${id}_grey", method) { chain ->
                val blur = stage()?.blur ?: return@hookSafe chain.proceed()
                blur.greyed(chain.thisObject) { chain.proceed() }
            }?.let(handles::add)
        }
        // Methods this short may have been inlined into whoever calls them.
        ReflectHelper.loadClassOrNull(classLoader, "$BLUR\$start\$2\$1")?.declaredMethods
            ?.forEach { if (it.name == "emit") runCatching { module.deoptimize(it) } }
        for (name in arrayOf("updateCombined", "updateBlendColors"))
            for (caller in ReflectHelper.findAllMethodsByNameOrR8(controller, name)) runCatching { module.deoptimize(caller) }
        for (name in arrayOf("setEnabled", "updateBlendColors"))
            for (caller in ReflectHelper.findAllMethodsByNameOrR8(grey, name)) runCatching { module.deoptimize(caller) }
    }

    private fun installWindow(handles: MutableList<XposedInterface.HookHandle>) {
        val window = ReflectHelper.loadClassOrNull(classLoader, WINDOW, module) ?: return
        ReflectHelper.findMethodExactOrR8(window, "applyWindowLayoutParams")?.let { method ->
            ReflectHelper.hookBefore(module, "${id}_window", method) { chain ->
                val stage = stage() ?: return@hookBefore
                val controller = chain.thisObject ?: return@hookBefore
                host.window = controller
                if (parts?.wallpapers?.known?.source?.isMirror != true) return@hookBefore
                val state = ReflectHelper.getFieldValue<Any>(controller, "mCurrentState")
                fun has(name: String) = ReflectHelper.getFieldValue<Boolean>(state, name) == true
                if (!has("panelVisible") || has("keyguardShowing") || has("dozing")) return@hookBefore
                val params = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(controller, "mLpChanged") ?: return@hookBefore
                // HyperOS works the flags out anew before each call, so it goes away by itself.
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                stage.isFlagged = true
            }?.let(handles::add)
        }
        for (name in arrayOf("apply", "batchApplyWindowLayoutParams"))
            for (caller in ReflectHelper.findAllMethodsByNameOrR8(window, name)) runCatching { module.deoptimize(caller) }
    }

    /** How far a finger has swiped from the control centre to the notifications. */
    private fun installSwipe(handles: MutableList<XposedInterface.HookHandle>) {
        val switcher = ReflectHelper.loadClassOrNull(classLoader, SWITCH, module) ?: return
        ReflectHelper.findMethodExactOrR8(switcher, "performProgressChanged")?.let { method ->
            ReflectHelper.hookAfter(module, "${id}_swipe", method) { chain, _ ->
                val stage = stage() ?: return@hookAfter
                val owner = chain.thisObject ?: return@hookAfter
                if (ReflectHelper.invokeMethod(owner, "getSwitching") == true) stage.onSwipe(ReflectHelper.invokeMethod(owner, "getSwitchProgress") as? Float)
            }?.let(handles::add)
        }
        ReflectHelper.findMethodExactOrR8(switcher, "setSwitching", Boolean::class.javaPrimitiveType!!)?.let { method ->
            // Before, as the panel that was left is closed in there.
            ReflectHelper.hookBefore(module, "${id}_swiped", method) { chain ->
                val stage = stage() ?: return@hookBefore
                if (chain.getArg(0) == false && ReflectHelper.invokeMethod(chain.thisObject, "getSwitching") == true) stage.onSwipe(null)
            }?.let(handles::add)
        }
        // These are short enough to have been inlined.
        for (caller in switcher.declaredMethods) if (caller.name != "dump") runCatching { module.deoptimize(caller) }
        ReflectHelper.loadClassOrNull(classLoader, "$SWITCH\$progressAnimator\$1")?.declaredMethods?.forEach { runCatching { module.deoptimize(it) } }
    }

    private companion object {
        const val PANEL = "com.android.systemui.shade.NotificationPanelExpandController"
        const val WINDOW = "com.android.systemui.shade.NotificationShadeWindowControllerImpl"
        const val BLUR = "com.miui.systemui.shade.blur.ShadeBlendBlurControllerImpl"
        const val SWITCH = "com.miui.systemui.shade.ShadeSwitchControllerImpl"

        /** To be changed if the cards of the notifications do not show the wallpaper through their glass. */
        val PLACE = ShadePlace.UNDER_WINDOW
    }
}
