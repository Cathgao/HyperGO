package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.graphics.Rect
import android.graphics.Region
import android.os.Binder
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.function.Predicate

/**
 * Whether a touch beside a floating window would go to an app or the home screen, and not to the shade, a notification
 * that has just come up, the volume or anything else in front of them.
 *
 * SystemUI sees every touch but not whom it is for. The window manager knows (`services.jar`, HyperOS 4.0.6.0):
 * `DisplayContent.getWindow(Predicate)` goes through the windows from the front to the back, just as
 * `getTouchableWinAtPointLocked` does. That one cannot be used itself: it takes a floating window for as large as it was
 * before it was scaled down.
 */
internal object TouchedWindow {
    private const val TX = 0x00484746 // "HGF"
    private const val TOKEN = "com.eggfine.hypergo.touched.v1"
    private const val OP_IS_APP = 0
    private const val IS_OTHER = 0
    private const val IS_APP = 1
    private const val UNKNOWN = 2
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    /**
     * Called in SystemUI. `null` when the system does not answer, or when an app gets the touch but a gesture of the system
     * could begin with it as well, so that nobody may take it.
     */
    fun isApp(x: Int, y: Int): Boolean? =
        when (SystemBridge.callTx(TX, TOKEN, OP_IS_APP, { writeInt(x); writeInt(y) }) { readInt() }) {
            IS_APP -> true
            IS_OTHER -> false
            else -> null
        }

    class Strategy : HookStrategy {
        override val id = "touched_window"
        override val targetPackage = "system"
        override val isSystemServer = true
        override val isInternal = true

        override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
            val display = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.DisplayContent", module) ?: return emptyList()
            if (ReflectHelper.findMethodExactOrR8(display, "getWindow", Predicate::class.java) == null) {
                HookLogger.warn(module, "method_missing", "id=$id method=getWindow")
                return emptyList()
            }
            SystemBridge.register(TX) { windowService, data, reply ->
                data.enforceInterface(TOKEN)
                val isKnown = data.readInt() == OP_IS_APP && config.moduleEnabled && isFromSystemUi(windowService)
                if (isKnown) {
                    val isApp = find(windowService, data.readInt(), data.readInt())
                    reply.writeNoException()
                    reply.writeInt(when (isApp) { true -> IS_APP; false -> IS_OTHER; null -> UNKNOWN })
                }
                isKnown
            }
            return emptyList()
        }

        private fun isFromSystemUi(service: Any): Boolean {
            val uid = Binder.getCallingUid()
            val context = ReflectHelper.getFieldValue<Context>(service, "mContext") ?: return false
            val identity = Binder.clearCallingIdentity()
            return try {
                SYSTEM_UI_PACKAGE in context.packageManager.getPackagesForUid(uid).orEmpty()
            } finally {
                Binder.restoreCallingIdentity(identity)
            }
        }
    }

    private fun find(service: Any, x: Int, y: Int): Boolean? {
        val lock = ReflectHelper.getFieldValue<Any>(service, "mGlobalLock") ?: return null
        val verdict = Verdict()
        synchronized(lock) {
            val display = ReflectHelper.invokeMethod(service, "getDefaultDisplayContentLocked") ?: return null
            val screen = ReflectHelper.invokeMethod(display, "getBounds") as? Rect ?: return null
            val region = Region()
            ReflectHelper.invokeMethod(display, "getWindow", Predicate<Any> { window ->
                val attrs = ReflectHelper.getFieldValue<WindowManager.LayoutParams>(window, "mAttrs")
                if (attrs == null || ReflectHelper.invokeMethod(window, "isVisible") != true) return@Predicate false
                region.setEmpty()
                ReflectHelper.invokeMethod(window, "getTouchableRegion", region)
                val features = ReflectHelper.getFieldValue<Int>(attrs, "inputFeatures") ?: 0
                val isApp = isApp(
                    type = attrs.type,
                    flags = attrs.flags,
                    features = features,
                    mode = ReflectHelper.invokeMethod(window, "getWindowingMode") as? Int ?: 0,
                    isTouched = region.contains(x, y),
                    isLarge = region.bounds.let { it.width() > screen.width() / 2 && it.height() > screen.height() / 2 }
                )
                if (isApp == false) HookLogger.debug { "event=touch_left_alone window=${attrs.title} type=${attrs.type}" }
                verdict.add(isApp, features)
            })
        }
        return verdict.isApp
    }

    /** What all windows together make of a touch, from the front to the back. */
    class Verdict {
        private var isWatched = false
        private var answer: Boolean? = null

        /** @return whether the ones behind it do not matter any more */
        fun add(isApp: Boolean?, features: Int): Boolean {
            if (isApp == false && features and SPY != 0) isWatched = true else answer = isApp
            return answer != null
        }

        val isApp: Boolean? get() = if (isWatched && answer == true) null else answer
    }

    /** What one window makes of a touch. `null` if it does not take it, so the next one behind it decides. */
    fun isApp(type: Int, flags: Int, features: Int, mode: Int, isTouched: Boolean, isLarge: Boolean): Boolean? = when {
        flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0 || features and NO_INPUT_CHANNEL != 0 -> null
        // Whoever asks knows where these really are, and that the touch is beside them.
        mode == WINDOWING_MODE_FREEFORM -> null
        // A window that lets others have the outside of it only gets what is inside.
        !isTouched && flags and LEAVES_OUTSIDE != 0 -> null
        // It only watches. A narrow one is there for a gesture, like going back from the side, which must go on.
        features and SPY != 0 -> if (isLarge) null else false
        else -> type in WindowManager.LayoutParams.FIRST_APPLICATION_WINDOW..WindowManager.LayoutParams.LAST_SUB_WINDOW &&
            mode != WINDOWING_MODE_PINNED
    }

    private const val LEAVES_OUTSIDE = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

    // Hidden constants of WindowManager.LayoutParams and WindowConfiguration.
    private const val NO_INPUT_CHANNEL = 1
    private const val SPY = 4
    private const val WINDOWING_MODE_PINNED = 2
    private const val WINDOWING_MODE_FREEFORM = 5
}
