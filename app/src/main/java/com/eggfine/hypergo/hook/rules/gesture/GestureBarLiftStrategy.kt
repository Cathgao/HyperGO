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
import kotlin.math.hypot

/**
 * The gesture bar follows a swipe up for a few dp and springs back when the finger lets go, and it gives
 * way like rubber when it is tapped.
 *
 * SystemUI draws the bar (`NavigationHandle`), but its window gets no touches: the launcher recognises the
 * gestures. So this watches the touches of the main display through `InputMonitorCompat`, as SystemUI
 * does elsewhere, and only while one of the two is on. The bar itself is moved while it is drawn.
 *
 * The launcher claims a swipe for itself, which ends it for everybody else who watches. The exception are
 * monitors whose name ends in [KEEPS_TOUCHES] (`GestureMonitorSpyWindow`, HyperOS 4.0.6.0).
 */
class GestureBarLiftStrategy : HookStrategy {
    override val id: String = "gesture_bar_lift"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bars: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var monitor: Any? = null

    /** Kept, as nothing else holds on to it. */
    private var receiver: Any? = null

    private class Spring(private val restDistance: Float) {
        var value = 0f
        var speed = 0f
        var goal = 0f
        val isResting: Boolean get() = value == goal && speed == 0f

        fun advance(seconds: Float, stiffness: Float, damping: Float) {
            var left = seconds
            while (left > 0f) {
                val dt = minOf(left, 0.004f)
                speed += ((goal - value) * stiffness - speed * damping) * dt
                value += speed * dt
                left -= dt
            }
            if (abs(goal - value) < restDistance && abs(speed) < restDistance * 20f) {
                value = goal
                speed = 0f
            }
        }

        fun reset() {
            value = 0f
            speed = 0f
            goal = 0f
        }
    }

    private var maxLiftDp = 0
    private var isBouncing = false
    private var startX = 0f
    private var startY = Float.NaN
    private var isPressed = false

    /** How far up the bar is, in pixels. */
    private val lift = Spring(restDistance = 0.1f)

    /** 1 while the bar is held down, below 0 when it swings back too far. */
    private val squeeze = Spring(restDistance = 0.004f)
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
            val isShown = config.moduleEnabled && !nav.hideGestureBar
            maxLiftDp = if (isShown && nav.gestureBarLift) nav.gestureBarLiftDp else 0
            isBouncing = isShown && nav.gestureBarBounce
            val isOn = maxLiftDp > 0 || isBouncing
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
                val isStill = lift.value == 0f && squeeze.value == 0f
                if (isStill || canvas == null || bar == null || bar !in bars) return@hookSafe chain.proceed()
                val count = canvas.save()
                canvas.translate(0f, -lift.value.coerceIn(-roomBelow(bar), roomAbove(bar)))
                canvas.scale(
                    1f - SQUEEZE_WIDTH * squeeze.value,
                    1f + SQUEEZE_HEIGHT * squeeze.value,
                    bar.width / 2f,
                    bar.height - (BAR_BOTTOM_DP + BAR_HEIGHT_DP / 2f) * density(bar)
                )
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
            .newInstance("hypergo-gesture-bar-$KEEPS_TOUCHES", Display.DEFAULT_DISPLAY)
        monitor = created
        receiver = ReflectHelper.invokeMethod(created, "getInputReceiver", Looper.getMainLooper(), Choreographer.getInstance(), listener)
    }

    private fun stopWatching() {
        ReflectHelper.invokeMethod(receiver, "dispose")
        ReflectHelper.invokeMethod(monitor, "dispose")
        receiver = null
        monitor = null
        startY = Float.NaN
        isPressed = false
        lift.goal = 0f
        squeeze.goal = 0f
        animate()
    }

    private fun onTouch(context: Context, event: MotionEvent) {
        val density = context.resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val bar = bars.firstOrNull { it.isAttachedToWindow }?.takeIf { it.isShown && it.alpha > 0f }
                val screen = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds ?: return
                val fromBottom = screen.height() - event.rawY
                startX = event.rawX
                startY = if (bar != null && fromBottom <= EDGE_DP * density) event.rawY else Float.NaN
                isPressed = isBouncing && !startY.isNaN() && bar != null && isOver(bar, event.rawX)
                if (isPressed) {
                    squeeze.goal = 1f
                    animate()
                }
            }

            MotionEvent.ACTION_MOVE -> if (!startY.isNaN()) {
                val pulled = (startY - event.rawY).coerceAtLeast(0f) / density
                // The further it is pulled, the less it moves.
                if (maxLiftDp > 0) lift.goal = maxLiftDp * density * (1f - exp(-pulled / PULL_DP))
                if (isPressed && hypot(event.rawX - startX, event.rawY - startY) > SLOP_DP * density) {
                    isPressed = false
                    squeeze.goal = 0f
                }
                animate()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!startY.isNaN()) {
                startY = Float.NaN
                lift.goal = 0f
                squeeze.goal = 0f
                // A short tap is over before the bar has given way much; it should still swing back visibly.
                if (isPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                    squeeze.value = maxOf(squeeze.value, 0.7f)
                    squeeze.speed = minOf(squeeze.speed, 0f)
                }
                isPressed = false
                animate()
            }
        }
    }

    private fun isOver(bar: View, x: Float): Boolean {
        val drawn = ReflectHelper.getFieldValue<Float>(bar, "mHandleWidth")?.takeIf { it > 0f } ?: bar.width.toFloat()
        val place = IntArray(2).also(bar::getLocationOnScreen)
        return abs(x - (place[0] + bar.width / 2f)) <= drawn / 2f + TAP_MARGIN_DP * density(bar)
    }

    private fun animate() {
        if (isRunning || (lift.isResting && squeeze.isResting)) return
        val bar = bars.firstOrNull { it.isAttachedToWindow } ?: return
        isRunning = true
        lastFrame = System.nanoTime()
        bar.postOnAnimation(step)
    }

    private val step = object : Runnable {
        override fun run() {
            val bar = bars.firstOrNull { it.isAttachedToWindow }
            if (bar == null) {
                lift.reset()
                squeeze.reset()
                isRunning = false
                return
            }
            val now = System.nanoTime()
            val seconds = ((now - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
            lastFrame = now
            // Close behind the finger, softer on the way back.
            if (startY.isNaN()) lift.advance(seconds, 260f, 25f) else lift.advance(seconds, 900f, 56f)
            if (isPressed) squeeze.advance(seconds, 900f, 50f) else squeeze.advance(seconds, 520f, 15f)
            isRunning = !(lift.isResting && squeeze.isResting)
            if (isRunning) bar.postOnAnimation(this)
            for (each in bars) if (each.isAttachedToWindow) each.invalidate()
        }
    }

    private companion object {
        const val BAR_BOTTOM_DP = 7.5f
        const val BAR_HEIGHT_DP = 5f
        const val EDGE_DP = 28f
        const val SLOP_DP = 10f
        const val TAP_MARGIN_DP = 16f

        /** `GestureMonitorSpyWindow` looks for it at the end of the name. */
        const val KEEPS_TOUCHES = "MultiTaskSwitch"

        const val SQUEEZE_WIDTH = 0.12f
        const val SQUEEZE_HEIGHT = 0.45f

        /** After this distance the bar has gone about two thirds of its way. */
        const val PULL_DP = 70f
    }
}
