package com.eggfine.hypergo.hook.rules.gesture

import android.app.KeyguardManager
import android.content.Context
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs

/** The gesture bars (`NavigationHandle`) of the main display. Main thread only. */
internal object GestureBars {
    const val VIEW_CLASS = "com.android.systemui.navigationbar.gestural.NavigationHandle"

    val views: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    /**
     * The one that can be seen. SystemUI always has two, one for each orientation, and makes both of them anew with every
     * rotation. The other one is attached as well, but hidden, and its context still knows the screen as it was when the
     * navigation bar was made.
     */
    val shown: View? get() = views.firstOrNull { it.isAttachedToWindow && it.isShown && it.alpha > .1f }

    val current: View?
        get() = views.firstOrNull { it.isAttachedToWindow && it.isShown && wantedAlpha(it) > .1f }
            ?: views.firstOrNull { it.isAttachedToWindow }

    /** What the system wants, also while HyperGO hides the bar. */
    val alphas = BarAlphas<View>()

    /**
     * How visible the system wants [bar] to be. While HyperGO hides the bar its own alpha is always 0, which says nothing
     * about whether the bar has a place on the screen at the moment, as opposed to a full-screen app for instance.
     */
    fun wantedAlpha(bar: View): Float = alphas.wanted(bar) ?: bar.alpha

    /** An already committed hold must not turn into a second gesture. */
    var heldSince = -1L
    @Volatile var oneHanded = false
    var panelVisible = false
    var openPanel: ((FlymeEdge.Kind) -> Unit)? = null
    var toggleHover: (() -> Unit)? = null

    /** The `NavigationBar` of the main display, once there is one. */
    var navigation = WeakReference<Any>(null)
    var onNavigation: (() -> Unit)? = null

    /** The bar in [root] as long as it can be seen and the phone is used with gestures. */
    fun handleOf(controller: Any, root: View): View? {
        if (ReflectHelper.getFieldValue<Int>(controller, "mNavBarMode") != 2 ||
            ReflectHelper.getFieldValue<Boolean>(controller, "mScreenPinningActive") == true
        ) return null
        val navView = ReflectHelper.getFieldValue<View>(controller, "mView") ?: return null
        val dispatcher = ReflectHelper.invokeMethod(navView, "getHomeHandle")
        val bar = ReflectHelper.getFieldValue<View>(dispatcher, "mCurrentView")
            ?: views.firstOrNull { it.rootView === root && it.isShown } ?: return null
        return bar.takeIf { it.rootView === root && it.isAttachedToWindow && it.isShown &&
            it.windowVisibility == View.VISIBLE && it.alpha > .1f && it.width > 0 && it.height > 0 }
    }

    fun canAct(bar: View): Boolean {
        val context = bar.context
        return context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    }
}

/** The alpha that the system has given to bars which are hidden all the time. Main thread only. */
internal class BarAlphas<T : Any> {
    private val wanted = WeakHashMap<T, Float>()

    /** @return the alpha that [bar] gets when the system asks for [alpha] */
    fun set(bar: T, alpha: Float, isHidden: Boolean): Float {
        if (isHidden) wanted[bar] = alpha else wanted.remove(bar)
        return if (isHidden) 0f else alpha
    }

    /** `null` while the bar has the alpha of the system itself. */
    fun wanted(bar: T): Float? = wanted[bar]
}

/**
 * After a tap at the lower edge the launcher of HyperOS sends it once more, for the app below. Everybody who watches
 * sees both. The second one is injected, so it no longer comes from the touchscreen but from device -1, and its down
 * time may be the old one or a new one. A cancelled stream has no completed UP, so its replacement DOWN must still get
 * through.
 */
internal class CompletedTouch {
    private var device = -1
    private var time = -1L
    private var ended = 0L
    private var x = 0f
    private var y = 0f
    private var replay = -1L

    /** [now] is when the event arrived. */
    fun accept(deviceId: Int, downTime: Long, action: Int, px: Float, py: Float, now: Long): Boolean {
        if (downTime <= 0L) return true
        if (downTime == time || downTime == replay) return false
        if (action == MotionEvent.ACTION_DOWN && deviceId < 0 && device >= 0 && now - ended in 0L..REPLAY_MS &&
            abs(px - x) <= SAME_PLACE && abs(py - y) <= SAME_PLACE
        ) {
            replay = downTime
            return false
        }
        if (action == MotionEvent.ACTION_UP) {
            device = deviceId
            time = downTime
            ended = now
            x = px
            y = py
        }
        return true
    }

    private companion object {
        /** Faster than anybody taps again, and only looked at for touches that no finger made. */
        const val REPLAY_MS = 400L
        const val SAME_PLACE = 24f
    }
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

    /** The same, for going through with every event while somebody may leave. */
    private var receivers = emptyList<Pair<String, (MotionEvent) -> Unit>>()
    private val failed = mutableSetOf<String>()
    private var monitor: Any? = null

    /** Kept, as nothing else holds on to it. */
    private var receiver: Any? = null

    /**
     * Ends the touch for everybody else. Only called once a deliberate edge gesture has crossed both direction and
     * distance thresholds, or for a touch that cannot be meant for the app, see [FlymeWindows].
     */
    fun claim(): Boolean {
        val input = ReflectHelper.getFieldValue<Any>(monitor, "mInputMonitor") ?: return false
        val pilfer = ReflectHelper.findMethodExactOrR8(input.javaClass, "pilferPointers") ?: return false
        return runCatching { pilfer.invoke(input) }.onFailure {
            if (failed.add("claim")) android.util.Log.w("HyperGO-Gesture", "Unable to claim gesture", it)
        }.isSuccess
    }

    /** @param listener `null` to stop listening */
    fun listen(owner: String, classLoader: ClassLoader, listener: ((MotionEvent) -> Unit)?) {
        if (listener == null) {
            listeners.remove(owner)
            if (listeners.isEmpty()) stop()
        } else {
            if (monitor == null) start(classLoader)
            listeners[owner] = listener
        }
        receivers = listeners.map { it.key to it.value }
    }

    private fun start(classLoader: ClassLoader) {
        val completed = CompletedTouch()
        val monitorCls = classLoader.loadClass("com.android.systemui.shared.system.InputMonitorCompat")
        val listenerCls = classLoader.loadClass("com.android.systemui.shared.system.InputChannelCompat\$InputEventListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onInputEvent" -> {
                    (args?.getOrNull(0) as? MotionEvent)?.let { event ->
                        if (!completed.accept(event.deviceId, event.downTime, event.actionMasked, event.rawX, event.rawY, SystemClock.uptimeMillis())) {
                            // Once is enough to tell from a log that this phone does it.
                            if (failed.add("replay")) android.util.Log.i("HyperGO-Gesture", "Ignored a tap sent again by device ${event.deviceId}")
                            return@let
                        }
                        for ((name, each) in receivers) runCatching { each(event) }.onFailure {
                            if (failed.add(name)) android.util.Log.w("HyperGO-Gesture", "Touch callback failed: $name", it)
                        }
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
        receiver = ReflectHelper.invokeMethod(created, "getInputReceiver", Looper.getMainLooper(), Choreographer.getInstance(), listener)
        if (receiver == null) {
            ReflectHelper.invokeMethod(created, "dispose")
            error("Gesture input receiver unavailable")
        }
        monitor = created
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
