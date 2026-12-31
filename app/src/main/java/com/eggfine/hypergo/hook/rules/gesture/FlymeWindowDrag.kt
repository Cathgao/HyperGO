package com.eggfine.hypergo.hook.rules.gesture

import android.graphics.Rect
import android.view.MotionEvent
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Method

/** Where a window is and how much it is scaled down from the size its app has been given. */
internal data class WindowPlace(val left: Int, val top: Int, val scale: Float)

/**
 * Moves a window with the finger and lets it come to rest, the way HyperOS does while one of its corners is dragged
 * (`MiuiFreeformModeResizeHandler.handleResize`, HyperOS 4.0.10): the same animation is told of a touch that begins, goes on
 * and ends. Whatever has been begun has to end with [settle] or [handOver], or HyperOS takes the window for one that still
 * moves. Only on the executor of the shell.
 */
internal class FlymeWindowDrag private constructor(
    private val anim: Any,
    private val task: Any,
    private val start: Method,
    /** The window as its app knows it, before it is scaled down. */
    private val size: Rect,
    val from: WindowPlace
) {
    private var last = from

    val width get() = size.width() * from.scale
    val height get() = size.height() * from.scale

    fun isOf(other: Any) = other === task

    fun follow(to: WindowPlace) {
        last = to
        send(MotionEvent.ACTION_MOVE, to)
    }

    /** The window goes on to where it belongs by itself. */
    fun settle(to: WindowPlace) = send(MotionEvent.ACTION_UP, to)

    /** Leaves the window where it is. */
    fun stay() = settle(last)

    /** For another animation, which begins where the window is now and does not wait for this one. */
    fun handOver() {
        stay()
        ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(task, "getFolmeControl"), "updateBaseAnimParam", false)
        ReflectHelper.invokeMethod(task, "removeRunningAnimationType", RESIZE)
    }

    private fun send(action: Int, to: WindowPlace) {
        val target = start.parameterTypes[2].getDeclaredConstructor().newInstance()
        ReflectHelper.invokeMethod(target, "setAnimParam", Rect(size).apply { offsetTo(to.left, to.top) }, to.scale, to.scale, 0f)
        // Without this one the corners become square.
        ReflectHelper.invokeMethod(target, "setCornerRadius", ReflectHelper.invokeMethod(task, "getCornerRadius"))
        ReflectHelper.invokeMethod(task, "setActionMode", action)
        start.invoke(anim, RESIZE, task, target)
    }

    companion object {
        /** A kind of `MiuiFreeformModeAnimation.startGestureAnimation`. */
        private const val RESIZE = 3

        /** @return `null` when something else is going on with the window */
        fun begin(anim: Any, task: Any): FlymeWindowDrag? {
            val running = ReflectHelper.invokeMethod(task, "getAnimatingTypes") as? Collection<*> ?: return null
            if (running.any { it != RESIZE }) return null
            val start = ReflectHelper.findMethodByNameOrR8(anim.javaClass, "startGestureAnimation", 3) ?: return null
            val on = if (running.isEmpty()) "getBounds" to "getFreeformScale" else "getDestinationBounds" to "getDestinationScaleX"
            val bounds = ReflectHelper.invokeMethod(task, on.first) as? Rect ?: return null
            val scale = ReflectHelper.invokeMethod(task, on.second) as? Float ?: return null
            if (bounds.isEmpty || scale <= 0f) return null
            // HyperOS compares both when the touch ends, to see whether the window has become a mini one or a normal one again.
            ReflectHelper.invokeMethod(task, "setResizeDownMode", ReflectHelper.invokeMethod(task, "getMode"))
            val from = WindowPlace(bounds.left, bounds.top, scale)
            return FlymeWindowDrag(anim, task, start, bounds, from).also { it.send(MotionEvent.ACTION_DOWN, from) }
        }
    }
}
