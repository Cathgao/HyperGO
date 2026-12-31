package com.eggfine.hypergo.hook.rules.gesture

import android.graphics.Rect
import android.view.MotionEvent
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Method
import kotlin.math.abs

/** Where a window is and how much it is scaled down from the size its app has been given. */
internal data class WindowPlace(val left: Int, val top: Int, val scale: Float)

/**
 * Who moves a window by its bar. HyperOS watches the same touch on another thread, may go on with it after it has been claimed
 * (see [GestureTouches]) and would move the window as well. So whoever decides first gets the whole touch. A touch is known by
 * its window and by where it has begun.
 */
internal class WindowBarOwner {
    private class Touch(val id: Int, val x: Float, val y: Float) {
        fun isAt(x: Float, y: Float) = abs(x - this.x) < 1f && abs(y - this.y) < 1f
        fun isAt(id: Int, x: Float, y: Float) = id == this.id && isAt(x, y)
    }

    private var ours: Touch? = null
    private var theirs: Touch? = null

    /** Whether HyperOS has already been told that the touch is ours. */
    private var isKept = false

    @Synchronized fun take(id: Int, x: Float, y: Float) {
        ours = Touch(id, x, y)
        isKept = false
    }

    /** For a new touch. */
    @Synchronized fun leave() { ours = null }

    /** For a touch that goes on without us. HyperOS cannot begin in the middle of it. */
    @Synchronized fun giveBack() { if (!isKept) ours = null }

    /** For HyperOS, before it does something. Without a claim of ours it gets the touch, until the finger is gone. */
    @Synchronized fun isOurs(id: Int, x: Float, y: Float): Boolean {
        if (theirs?.isAt(id, x, y) == true) return false
        if (ours?.isAt(id, x, y) == true) {
            isKept = true
            return true
        }
        theirs = Touch(id, x, y)
        return false
    }

    /** Whichever window HyperOS has found there. It also knows those that are none of our business. */
    @Synchronized fun isTheirs(x: Float, y: Float) = theirs?.isAt(x, y) == true
}

/**
 * Moves a window with the finger and lets it come to rest, the way HyperOS does while one of its corners is dragged
 * (`MiuiFreeformModeResizeHandler.handleResize`, HyperOS 4.0.10): the same animation is told of a touch that begins, goes on
 * and ends. Whatever has been begun has to end with [settle], [handOver] or [forget], or HyperOS takes the window for one that
 * still moves. Only on the executor of the shell.
 */
internal class FlymeWindowDrag private constructor(
    private val anim: Any,
    private val task: Any,
    private val start: Method,
    /** The window as its app knows it, before it is scaled down. */
    private val size: Rect,
    /** How wide and high the screen was. After a turn all places mean something else. */
    private val screen: Pair<Int, Int>?,
    val from: WindowPlace
) {
    private var last = from

    val width get() = size.width() * from.scale
    val height get() = size.height() * from.scale

    fun isOf(other: Any?) = other === task

    /** Not when the window has meanwhile become another kind of window, or the screen turns. HyperOS has placed it then. */
    fun canGoOn(screen: Pair<Int, Int>?): Boolean = screen == this.screen &&
        ReflectHelper.invokeMethod(task, "isNormalState") == true &&
        (ReflectHelper.invokeMethod(task, "getAnimatingTypes") as? Collection<*>)?.any { it in TURNS } != true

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
        forget()
    }

    /** Leaves the window to whoever has it now, without telling HyperOS of any place. */
    fun forget() {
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

        /** The kinds for a turn of the screen (`MiuiFreeformModeGestureHandler.handleMotionEvents`). */
        private val TURNS = setOf(10, 21)

        /** @return `null` when something else is going on with the window */
        fun begin(anim: Any, task: Any, screen: Pair<Int, Int>?): FlymeWindowDrag? {
            val running = ReflectHelper.invokeMethod(task, "getAnimatingTypes") as? Collection<*> ?: return null
            if (running.any { it != RESIZE }) return null
            val start = ReflectHelper.findMethodByNameOrR8(anim.javaClass, "startGestureAnimation", 3) ?: return null
            val on = if (running.isEmpty()) "getBounds" to "getFreeformScale" else "getDestinationBounds" to "getDestinationScaleX"
            val bounds = ReflectHelper.invokeMethod(task, on.first) as? Rect ?: return null
            val scale = ReflectHelper.invokeMethod(task, on.second) as? Float ?: return null
            if (bounds.isEmpty || scale <= 0f) return null
            // HyperOS compares both when the touch ends, to see whether the window has become a mini one or a normal one again.
            ReflectHelper.invokeMethod(task, "setResizeDownMode", ReflectHelper.invokeMethod(task, "getMode"))
            // Otherwise it goes back to where it was before the keyboard came, as soon as that is gone.
            ReflectHelper.invokeMethod(task, "setRestoreNormalBounds", Rect())
            val from = WindowPlace(bounds.left, bounds.top, scale)
            return FlymeWindowDrag(anim, task, start, bounds, screen, from).also { it.send(MotionEvent.ACTION_DOWN, from) }
        }
    }
}
