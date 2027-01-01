package com.eggfine.hypergo.hook.rules.systemui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lets the PIN of the lock screen be entered in one go, by sliding from digit to digit as in Flyme.
 *
 * It listens at the digit where the finger comes down, which gets the whole touch. As long as the finger stays there it is an
 * ordinary touch and nothing changes. A digit is then typed by the click of its own key, just as for a real keyboard, so the
 * system still counts, shows and checks the PIN itself. The pads for the PIN and PUK of a SIM are left alone.
 */
class LockSlideStrategy : HookStrategy {
    override val id = "lock_screen_slide"
    override val targetPackage = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(LockSlides::class.java, Trail::class.java)

    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled && config.system.security.lockScreenSlidePin

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val pad = ReflectHelper.loadClassOrNull(classLoader, "com.android.keyguard.KeyguardPINView") ?: return emptyList()
        val key = ReflectHelper.loadClassOrNull(classLoader, "com.android.keyguard.NumPadKey") ?: return emptyList()
        // What a key does not have itself would be that of every view.
        val touch = ReflectHelper.findMethodExactOrR8(key, "onTouchEvent", MotionEvent::class.java)?.takeIf { it.declaringClass == key } ?: return emptyList()
        val slides = LockSlides(pad) { isEnabled(config) }
        return listOfNotNull(ReflectHelper.hookSafe(module, id, touch) { chain ->
            slides.touch(chain.thisObject as View, chain.getArg(0) as MotionEvent) { chain.proceed(arrayOf<Any?>(it)) }
        })
    }
}

/** Follows the touches of the keys of a [padType]. */
internal class LockSlides(private val padType: Class<*>, private val isOn: () -> Boolean) {
    private class Slide(val pad: ViewGroup, val keys: List<View>, val xs: FloatArray, val ys: FloatArray, val start: Int, val finger: Int, val path: SlidePath) {
        /** The digit that looks pressed because of the slide. */
        var held: View? = null
        var isSliding = false
        /** Nothing more is typed until the finger is up, as the PIN is being checked. */
        var isOver = false
        var trail: Trail? = null
    }

    private var slide: Slide? = null

    /** Touches that come from here. */
    private var isOwn = false

    /** Stands in for the `onTouchEvent` of a digit, which is [original]. */
    fun touch(key: View, event: MotionEvent, original: (MotionEvent) -> Any?): Any? {
        if (isOwn) return original(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // A second finger while the first one slides only taps.
            if (slide?.isSliding == true && slide?.pad?.isAttachedToWindow == true) return original(event)
            slide = null
            val next = if (isOn()) begin(key, event) else null
            return original(event).also {
                if (next == null) return@also
                // Sliding up from anywhere else still looks for the face again, but on the digits it is meant for them, as on the pattern.
                key.parent?.requestDisallowInterceptTouchEvent(true)
                slide = next
            }
        }
        val now = slide?.takeIf { it.keys[it.start] === key } ?: return original(event)
        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> move(now, key, event, original)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    slide = null
                    release(now)
                }
            }
        } catch (failure: Throwable) {
            slide = null
            runCatching { release(now) }
            throw failure
        }
        return if (now.isSliding) true else original(event)
    }

    private fun begin(key: View, event: MotionEvent): Slide? {
        val pad = generateSequence(key.parent) { it.parent }.firstOrNull(padType::isInstance) as? ViewGroup ?: return null
        // With TalkBack a finger that moves over the keys looks for one.
        if (key.context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true) return null
        val keys = ReflectHelper.getFieldValue<Array<View?>>(pad, "buttons")?.filterNotNull() ?: return null
        val start = keys.indexOf(key)
        if (start < 0 || keys.size != 10 || keys.any { !it.isShown || it.width == 0 } || !isListening(pad)) return null
        // Where they are laid out. They may still be on their way there, as they fly in one after the other.
        val box = Rect()
        val xs = FloatArray(keys.size)
        val ys = FloatArray(keys.size)
        keys.forEachIndexed { i, each ->
            box.set(0, 0, each.width, each.height)
            pad.offsetDescendantRectToMyCoords(each, box)
            xs[i] = box.exactCenterX()
            ys[i] = box.exactCenterY()
        }
        val radius = SlidePath.radius(xs, ys)
        if (radius <= 0f) return null
        val at = IntArray(2).also(pad::getLocationOnScreen)
        return Slide(pad, keys, xs, ys, start, event.getPointerId(0), SlidePath(xs, ys, radius, start, event.rawX - at[0], event.rawY - at[1]))
    }

    private fun move(now: Slide, key: View, event: MotionEvent, original: (MotionEvent) -> Any?) {
        // Another finger may be left when this one is up, and it did not slide there.
        val finger = event.findPointerIndex(now.finger)
        if (finger < 0) return
        val at = IntArray(2).also(now.pad::getLocationOnScreen)
        val dx = event.getRawX(finger) - event.getX(finger) - at[0]
        val dy = event.getRawY(finger) - event.getY(finger) - at[1]
        for (i in 0 until event.historySize) {
            enter(now, key, event, now.path.move(event.getHistoricalX(finger, i) + dx, event.getHistoricalY(finger, i) + dy), original)
        }
        enter(now, key, event, now.path.move(event.getX(finger) + dx, event.getY(finger) + dy), original)
    }

    private fun enter(now: Slide, key: View, event: MotionEvent, digits: List<Int>, original: (MotionEvent) -> Any?) {
        for (digit in digits) {
            if (now.isOver) return
            if (!now.isSliding) {
                // From here on it is no tap any more, and the first digit counts as well.
                now.isSliding = true
                withAction(event, MotionEvent.ACTION_CANCEL) { original(it) }
                type(now, now.start)
                if (now.isOver) return
            }
            release(now)
            press(now, now.keys[digit], event)
            type(now, digit)
        }
    }

    private fun type(now: Slide, digit: Int) {
        now.keys[digit].performClick()
        if (!isListening(now.pad)) now.isOver = true
        val trail = now.trail ?: trail(now)?.also { now.trail = it } ?: return
        trail.add(now.xs[digit], now.ys[digit])
    }

    /** With a touch in its middle the key looks and feels as if it was tapped. */
    private fun press(now: Slide, key: View, event: MotionEvent) {
        now.held = key
        val down = MotionEvent.obtain(event.downTime, event.eventTime, MotionEvent.ACTION_DOWN, key.width / 2f, key.height / 2f, 0)
        send(key, down)
    }

    private fun release(now: Slide) {
        val key = now.held ?: return
        now.held = null
        val time = SystemClock.uptimeMillis()
        send(key, MotionEvent.obtain(time, time, MotionEvent.ACTION_CANCEL, key.width / 2f, key.height / 2f, 0))
    }

    private fun send(key: View, event: MotionEvent) {
        isOwn = true
        try {
            key.onTouchEvent(event)
        } finally {
            isOwn = false
            event.recycle()
        }
    }

    private fun withAction(event: MotionEvent, action: Int, run: (MotionEvent) -> Unit) {
        val copy = MotionEvent.obtain(event)
        copy.action = action
        try { run(copy) } finally { copy.recycle() }
    }

    /** Whether the system takes digits: not while it checks a PIN, nor after too many wrong ones. */
    private fun isListening(pad: View) = ReflectHelper.getFieldValue<View>(pad, "mPasswordEntry")?.isEnabled == true

    private fun trail(now: Slide): Trail? {
        // Who hides the PIN while it is entered does not want it drawn either.
        val entry = ReflectHelper.getFieldValue<View>(now.pad, "mPasswordEntry")
        if (!ValueAnimator.areAnimatorsEnabled() || ReflectHelper.getFieldValue<Boolean>(entry, "mShowPassword") != true) return null
        val ink = ReflectHelper.getFieldValue<TextView>(now.keys[now.start], "mDigitText")?.currentTextColor ?: -1
        return Trail(now.pad, ink)
    }
}

/** The line that follows the finger from the middle of one digit to the next, and is gone soon after. */
private class Trail(private val pad: ViewGroup, ink: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        alpha = 0x2E
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 12 * pad.resources.displayMetrics.density
    }
    private val line = SlideLine()
    private val path = Path()
    private var isShown = false

    init {
        setBounds(0, 0, pad.width, pad.height)
    }

    fun add(x: Float, y: Float) {
        line.add(x, y, SystemClock.uptimeMillis())
        if (!isShown && line.isSeen(SystemClock.uptimeMillis())) {
            isShown = true
            pad.overlay.add(this)
        }
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val time = SystemClock.uptimeMillis()
        if (!line.isSeen(time)) {
            // Not while the overlay is being drawn.
            if (isShown) pad.post { if (!line.isSeen(SystemClock.uptimeMillis())) { isShown = false; pad.overlay.remove(this) } }
            return
        }
        path.rewind()
        line.points(time).forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        canvas.drawPath(path, paint)
        invalidateSelf()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Which digits a finger comes to, one after the other. It has to get near the middle of a digit, so that one can go between two others.
 * A digit cannot follow itself, as nobody could tell that from a finger that rests there.
 */
internal class SlidePath(private val xs: FloatArray, private val ys: FloatArray, private val radius: Float, first: Int, private var x: Float, private var y: Float) {
    private var last = first

    /** The new digits on the straight way to [toX] and [toY], as a fast finger is only seen now and then. */
    fun move(toX: Float, toY: Float): List<Int> {
        val met = xs.indices.mapNotNull { i -> reach(xs[i], ys[i], toX, toY)?.let { i to it } }.sortedBy { it.second }
        x = toX
        y = toY
        return met.map { it.first }.filter { digit -> (digit != last).also { last = digit } }
    }

    /** How far on the way it comes to the circle around [cx] and [cy], from 0 to 1, or `null` if it does not. */
    private fun reach(cx: Float, cy: Float, toX: Float, toY: Float): Float? {
        val fx = x - cx
        val fy = y - cy
        val outside = fx * fx + fy * fy - radius * radius
        if (outside <= 0f) return 0f
        val dx = toX - x
        val dy = toY - y
        val length = dx * dx + dy * dy
        if (length == 0f) return null
        val half = fx * dx + fy * dy
        val root = half * half - length * outside
        if (root < 0f) return null
        return ((-half - sqrt(root)) / length).takeIf { it in 0f..1f }
    }

    companion object {
        /** Small enough to get from 1 to 8 without 4 or 5, and as large as that allows, more or less. */
        fun radius(xs: FloatArray, ys: FloatArray): Float {
            var near = Float.MAX_VALUE
            for (i in xs.indices) for (j in 0 until i) near = min(near, hypot(xs[i] - xs[j], ys[i] - ys[j]))
            return if (near == Float.MAX_VALUE) 0f else near * .38f
        }
    }
}

/** The part of the line that can be seen: its head runs to each new digit at once, and its end follows more slowly. */
internal class SlideLine {
    private val xs = ArrayList<Float>()
    private val ys = ArrayList<Float>()
    private val heads = ArrayList<Long>()
    private val ends = ArrayList<Long>()

    fun add(x: Float, y: Float, time: Long) {
        if (xs.isNotEmpty()) {
            heads += max(time, heads.lastOrNull()?.plus(HEAD_MS) ?: time)
            ends += max(time, ends.lastOrNull()?.plus(END_MS) ?: time)
        }
        xs += x
        ys += y
    }

    fun isSeen(time: Long) = ends.isNotEmpty() && time < ends.last() + END_MS

    /** From its end to its head. */
    fun points(time: Long): List<Pair<Float, Float>> {
        if (!isSeen(time)) return emptyList()
        val end = place(ends, END_MS, time)
        val head = max(end, place(heads, HEAD_MS, time))
        return buildList {
            add(at(end))
            for (i in xs.indices) if (i > end && i < head) add(xs[i] to ys[i])
            add(at(head))
        }
    }

    /** The whole number is the digit it has passed, the rest is how far it is on its way to the next one. */
    private fun place(starts: List<Long>, takes: Long, time: Long): Float {
        val i = starts.indexOfLast { it <= time }
        return if (i < 0) 0f else i + min(1f, (time - starts[i]) / takes.toFloat())
    }

    private fun at(place: Float): Pair<Float, Float> {
        val i = min(place.toInt(), xs.size - 2)
        val part = place - i
        return xs[i] + (xs[i + 1] - xs[i]) * part to ys[i] + (ys[i + 1] - ys[i]) * part
    }

    private companion object {
        const val HEAD_MS = 100L
        const val END_MS = 220L
    }
}
