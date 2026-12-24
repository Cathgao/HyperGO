package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Looper
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

/** The gesture bars (`NavigationHandle`) of the main display. Main thread only. */
internal object GestureBars {
    const val VIEW_CLASS = "com.android.systemui.navigationbar.gestural.NavigationHandle"

    val views: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    val current: View? get() = views.firstOrNull { it.isAttachedToWindow }
}

/**
 * Touches of the main display, for features that react to gestures at its lower edge.
 *
 * The window of the gesture bar gets none, as the launcher recognises the gestures. So they are watched
 * through `InputMonitorCompat`, as SystemUI does elsewhere, and only while somebody listens. The launcher
 * claims a swipe for itself, which ends it for everybody else who watches. The exception are monitors whose
 * name ends in [KEEPS_TOUCHES] (`GestureMonitorSpyWindow`, HyperOS 4.0.6.0). Main thread only.
 */
internal object GestureTouches {
    /** `GestureMonitorSpyWindow` looks for it at the end of the name. */
    private const val KEEPS_TOUCHES = "MultiTaskSwitch"

    private val listeners = LinkedHashMap<String, (MotionEvent) -> Unit>()
    private var monitor: Any? = null

    /** Kept, as nothing else holds on to it. */
    private var receiver: Any? = null

    /** @param listener `null` to stop listening */
    fun listen(owner: String, classLoader: ClassLoader, listener: ((MotionEvent) -> Unit)?) {
        if (listener == null) listeners.remove(owner) else listeners[owner] = listener
        if (listeners.isEmpty()) stop() else if (monitor == null) start(classLoader)
    }

    private fun start(classLoader: ClassLoader) {
        val monitorCls = classLoader.loadClass("com.android.systemui.shared.system.InputMonitorCompat")
        val listenerCls = classLoader.loadClass("com.android.systemui.shared.system.InputChannelCompat\$InputEventListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onInputEvent" -> {
                    (args?.getOrNull(0) as? MotionEvent)?.let { event ->
                        for (each in listeners.values.toList()) runCatching { each(event) }
                    }
                    null
                }
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "GestureTouches"
                else -> null
            }
        }
        val created = monitorCls.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .newInstance("hypergo-gestures-$KEEPS_TOUCHES", Display.DEFAULT_DISPLAY)
        monitor = created
        receiver = ReflectHelper.invokeMethod(created, "getInputReceiver", Looper.getMainLooper(), Choreographer.getInstance(), listener)
    }

    private fun stop() {
        ReflectHelper.invokeMethod(receiver, "dispose")
        ReflectHelper.invokeMethod(monitor, "dispose")
        receiver = null
        monitor = null
    }
}

/** How far the finger is above the lower edge of the screen. */
internal fun MotionEvent.fromBottom(context: Context): Float =
    (context.getSystemService(android.view.WindowManager::class.java)?.maximumWindowMetrics?.bounds?.height() ?: 0) - rawY
