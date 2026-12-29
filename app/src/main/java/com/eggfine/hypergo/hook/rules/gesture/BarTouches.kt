package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Binder
import android.os.SystemClock
import android.view.InputEvent
import android.view.MotionEvent
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Keeps a tap on the gesture bar from the app below it.
 *
 * While the system has a shortcut for a double tap on its gesture line or for holding it, the launcher takes each touch
 * there. When no second tap has followed after 300 ms, it sends the tap again for the app (`inject_tap_at` of
 * `libapp_launcher.so`, HyperOS 4.0.6.0). By then the first one has led back to another page, which would be pressed
 * somewhere. The launcher has no code that could be hooked, but all it sends goes through `system_server`.
 */
internal object BarTouches {
    private const val TX = 0x00484742 // "HGB"
    private const val TOKEN = "com.eggfine.hypergo.bar.v1"
    private const val OP_KEEP = 0
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    private const val LAUNCHER_PACKAGE = "com.miui.home"

    /** Called in SystemUI at the beginning of a touch that belongs to the bar. */
    fun keep() = SystemBridge.send(TX, TOKEN, OP_KEEP) { }

    class Strategy : HookStrategy {
        override val id = "bar_touches"
        override val targetPackage = "system"
        override val isSystemServer = true
        override val isInternal = true

        private val kept = KeptTouch()

        override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
            val service = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.input.InputManagerService", module) ?: return emptyList()
            // They call each other. The first one that is asked decides.
            val methods = listOf("injectInputEvent", "injectInputEventToTarget").flatMap { ReflectHelper.findAllMethodsByNameOrR8(service, it) }
                .filter { it.returnType == Boolean::class.javaPrimitiveType && it.parameterTypes.firstOrNull() == InputEvent::class.java }
            if (methods.isEmpty()) {
                HookLogger.warn(module, "method_missing", "id=$id method=injectInputEvent")
                return emptyList()
            }
            SystemBridge.register(TX) { windowService, data, _ ->
                data.enforceInterface(TOKEN)
                val isKnown = data.readInt() == OP_KEEP && isFrom(SYSTEM_UI_PACKAGE, windowService)
                if (isKnown && config.moduleEnabled) kept.keep(SystemClock.uptimeMillis())
                isKnown
            }
            return methods.mapNotNull { method ->
                ReflectHelper.hookSafe(module, "${id}_${method.name}_${method.parameterCount}", method) { chain ->
                    val event = chain.getArg(0) as? MotionEvent ?: return@hookSafe chain.proceed()
                    val isAgain = kept.isAgain(event.downTime, event.actionMasked, SystemClock.uptimeMillis()) {
                        isFrom(LAUNCHER_PACKAGE, chain.thisObject)
                    }
                    if (isAgain) true else chain.proceed()
                }
            }
        }

        private fun isFrom(packageName: String, service: Any?): Boolean {
            val uid = Binder.getCallingUid()
            val context = ReflectHelper.getFieldValue<Context>(service, "mContext") ?: return false
            val identity = Binder.clearCallingIdentity()
            return try {
                packageName in context.packageManager.getPackagesForUid(uid).orEmpty()
            } finally {
                Binder.restoreCallingIdentity(identity)
            }
        }
    }
}

/** The last touch that was kept from the app. The tap that comes again may have another down time. */
internal class KeptTouch {
    private var time = NONE
    private var again = NONE

    @Synchronized
    fun keep(now: Long) {
        time = now
        again = NONE
    }

    /** Whether an event belongs to it. [isTrusted] is only asked for a DOWN that comes soon enough. */
    @Synchronized
    fun isAgain(downTime: Long, action: Int, now: Long, isTrusted: () -> Boolean): Boolean {
        if (action == MotionEvent.ACTION_DOWN) {
            val isAgain = time != NONE && now - time in 0L..LONGEST_MS && isTrusted()
            again = if (isAgain) downTime else NONE
            return isAgain
        }
        return again != NONE && downTime == again
    }

    private companion object {
        const val NONE = -1L

        /** A tap takes up to a second, and the launcher waits 300 ms for another one. */
        const val LONGEST_MS = 1500L
    }
}
