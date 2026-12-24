package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.exp

/**
 * The gesture bar follows a swipe up for a few dp and springs back when the finger lets go.
 *
 * SystemUI draws the bar (`NavigationHandle`), but its window gets no touches: the launcher recognises the
 * gestures. So this watches the touches of the main display through `InputMonitorCompat`, as SystemUI
 * does elsewhere, and only while the feature is on. The bar itself is moved while it is drawn.
 */
class GestureBarLiftStrategy : HookStrategy {
    override val id: String = "gesture_bar_lift"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bars: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var monitor: Any? = null

    /** Kept, as nothing else holds on to it. */
    private var receiver: Any? = null

    private var maxLiftDp = 0
    private var startY = Float.NaN
    private var lift = 0f
    private var speed = 0f
    private var goal = 0f
    private var isRunning = false
    private var lastFrame = 0L

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val barCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.navigationbar.gestural.NavigationHandle",
            module
        ) ?: return handles

        fun sync(context: Context) {
            val nav = config.system.gestureNav
            val isOn = config.moduleEnabled && nav.gestureBarLift && !nav.hideGestureBar
            maxLiftDp = if (isOn) nav.gestureBarLiftDp else 0
            if (isOn && monitor == null) {
                runCatching { watchTouches(classLoader, context) }
                    .onFailure { HookLogger.error(module, "gesture_bar_monitor_failed", "id=$id", it) }
            }
            if (!isOn) stopWatching()
        }

        ReflectHelper.findMethodExactOrR8(barCls, "onAttachedToWindow")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_attach", m) { chain, _ ->
                val bar = chain.thisObject as? View ?: return@hookAfter
                if (bar.display?.displayId != Display.DEFAULT_DISPLAY) return@hookAfter
                bars += bar
                sync(bar.context)
            }?.let { handles.add(it) }
        }
        ReflectHelper.findMethodExactOrR8(barCls, "onDraw", Canvas::class.java)?.let { m ->
            // Around the hook that recolours the bar.
            ReflectHelper.hookSafe(module, "${id}_draw", m, XposedInterface.PRIORITY_HIGHEST) { chain ->
                val canvas = chain.getArg(0) as? Canvas
                val bar = chain.thisObject as? View
                if (lift == 0f || canvas == null || bar == null || bar !in bars) return@hookSafe chain.proceed()
                val count = canvas.save()
                canvas.translate(0f, -lift.coerceIn(-roomBelow(bar), roomAbove(bar)))
                try {
                    chain.proceed()
                } finally {
                    canvas.restoreToCount(count)
                }
            }?.let { handles.add(it) }
        }
        config.addOnSystemChangeListener {
            mainHandler.post { bars.firstOrNull { it.isAttachedToWindow }?.let { sync(it.context) } }
        }
        return handles
    }

    // The window of the bar is only a little higher than the bar.
    private fun roomAbove(bar: View): Float = (bar.height - (BAR_BOTTOM_DP + BAR_HEIGHT_DP) * density(bar)).coerceAtLeast(0f)
    private fun roomBelow(bar: View): Float = BAR_BOTTOM_DP * density(bar)
    private fun density(view: View) = view.resources.displayMetrics.density

    private fun watchTouches(classLoader: ClassLoader, context: Context) {
        val monitorCls = classLoader.loadClass("com.android.systemui.shared.system.InputMonitorCompat")
        val listenerCls = classLoader.loadClass("com.android.systemui.shared.system.InputChannelCompat\$InputEventListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onInputEvent" -> {
                    (args?.getOrNull(0) as? MotionEvent)?.let { event -> runCatching { onTouch(context, event) } }
                    null
                }
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "GestureBarLift"
                else -> null
            }
        }
        val created = monitorCls.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .newInstance("hypergo-gesture-bar", Display.DEFAULT_DISPLAY)
        monitor = created
        receiver = ReflectHelper.invokeMethod(created, "getInputReceiver", Looper.getMainLooper(), Choreographer.getInstance(), listener)
    }

    private fun stopWatching() {
        ReflectHelper.invokeMethod(receiver, "dispose")
        ReflectHelper.invokeMethod(monitor, "dispose")
        receiver = null
        monitor = null
        startY = Float.NaN
        moveTo(0f)
    }

    private fun onTouch(context: Context, event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val bar = bars.firstOrNull { it.isAttachedToWindow }
                val height = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds?.height() ?: return
                // Where the launcher starts to look for a swipe as well.
                val edge = (bar?.height ?: 0).coerceAtLeast((EDGE_DP * context.resources.displayMetrics.density).toInt())
                startY = if (bar != null && bar.isShown && event.rawY >= height - edge) event.rawY else Float.NaN
            }

            MotionEvent.ACTION_MOVE -> if (!startY.isNaN()) {
                val density = context.resources.displayMetrics.density
                val pulled = (startY - event.rawY).coerceAtLeast(0f) / density
                // The further it is pulled, the less it moves.
                moveTo(maxLiftDp * density * (1f - exp(-pulled / PULL_DP)))
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!startY.isNaN()) {
                startY = Float.NaN
                moveTo(0f)
            }
        }
    }

    private fun moveTo(value: Float) {
        goal = value
        if (isRunning || (goal == lift && speed == 0f)) return
        val bar = bars.firstOrNull { it.isAttachedToWindow } ?: return
        isRunning = true
        lastFrame = System.nanoTime()
        bar.postOnAnimation(step)
    }

    private val step = object : Runnable {
        override fun run() {
            val bar = bars.firstOrNull { it.isAttachedToWindow }
            if (bar == null) {
                lift = 0f
                speed = 0f
                isRunning = false
                return
            }
            val now = System.nanoTime()
            var left = ((now - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
            lastFrame = now
            // Close behind the finger, softer on the way back.
            val stiffness = if (startY.isNaN()) 260f else 900f
            val damping = if (startY.isNaN()) 25f else 56f
            while (left > 0f) {
                val dt = minOf(left, 0.004f)
                speed += ((goal - lift) * stiffness - speed * damping) * dt
                lift += speed * dt
                left -= dt
            }
            if (abs(goal - lift) < 0.1f && abs(speed) < 2f) {
                lift = goal
                speed = 0f
                isRunning = false
            } else {
                bar.postOnAnimation(this)
            }
            for (each in bars) if (each.isAttachedToWindow) each.invalidate()
        }
    }

    private companion object {
        const val BAR_BOTTOM_DP = 7.5f
        const val BAR_HEIGHT_DP = 5f
        const val EDGE_DP = 22f

        /** After this distance the bar has gone about two thirds of its way. */
        const val PULL_DP = 70f
    }
}
