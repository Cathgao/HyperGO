package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The idle island grows a little under the finger and springs back when it is let go, with one short
 * vibration. A swipe that merely starts there, such as the one that opens the notification shade, does
 * not vibrate.
 *
 * @param view draws the island, with the size changed by [applyTo]
 */
internal class IslandBounce(private val view: () -> View?) {
    /** How far the island has grown: 0 at rest, 1 while held. Overshoots in both directions. */
    private var growth = 0f
    private var speed = 0f
    private var goal = 0f
    private var isRunning = false
    private var lastFrame = 0L

    private var lastEvent = 0L
    private var pressedAt = 0L
    private var downX = 0f
    private var downY = 0f
    private var isPressed = false
    private var hasVibrated = false

    private val vibrateWhenHeld = Runnable { if (isPressed) vibrate() }
    private val letGo = Runnable { moveTo(0f) }

    /** @param bounds where the island is on screen, or `null` while it is not shown */
    inline fun onTouch(event: MotionEvent, bounds: () -> RectF?) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val rect = bounds()
            if (rect != null) press(event, rect)
        } else {
            follow(event)
        }
    }

    fun press(event: MotionEvent, island: RectF) {
        // The shade passes some events on to the status bar, which then sees them a second time.
        if (event.eventTime == lastEvent) return
        lastEvent = event.eventTime
        val host = view() ?: return
        // As with any small button, a touch right next to it counts.
        val slack = SLACK_DP * host.resources.displayMetrics.density
        if (event.rawX !in island.left - slack..island.right + slack || event.rawY > island.bottom + slack) return
        isPressed = true
        hasVibrated = false
        pressedAt = event.eventTime
        downX = event.rawX
        downY = event.rawY
        host.removeCallbacks(letGo)
        host.postDelayed(vibrateWhenHeld, HOLD_MS)
        moveTo(1f)
    }

    fun follow(event: MotionEvent) {
        if (!isPressed) return
        val host = view() ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(host.context).scaledTouchSlop
                if (hypot(event.rawX - downX, event.rawY - downY) > slop) release(host, 0L)
            }

            MotionEvent.ACTION_UP -> {
                vibrate()
                // A quick tap would be over before anything is to be seen.
                release(host, (MIN_PRESS_MS - (event.eventTime - pressedAt)).coerceAtLeast(0L))
            }

            MotionEvent.ACTION_CANCEL -> release(host, 0L)
        }
    }

    private fun release(host: View, delay: Long) {
        isPressed = false
        host.removeCallbacks(vibrateWhenHeld)
        host.postDelayed(letGo, delay)
    }

    private fun vibrate() {
        if (hasVibrated) return
        hasVibrated = true
        view()?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }

    private fun moveTo(value: Float) {
        goal = value
        if (isRunning) return
        val host = view() ?: return
        isRunning = true
        lastFrame = System.nanoTime()
        host.postOnAnimation(step)
    }

    private val step = object : Runnable {
        override fun run() {
            val host = view()
            if (host == null || !host.isAttachedToWindow) {
                growth = goal
                speed = 0f
                isRunning = false
                return
            }
            val now = System.nanoTime()
            var left = ((now - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
            lastFrame = now
            // Small steps keep a stiff spring stable at any frame rate.
            while (left > 0f) {
                val dt = minOf(left, 0.004f)
                speed += ((goal - growth) * STIFFNESS - speed * DAMPING) * dt
                growth += speed * dt
                left -= dt
            }
            if (abs(growth - goal) < 0.002f && abs(speed) < 0.02f) {
                growth = goal
                speed = 0f
                isRunning = false
            } else {
                host.postOnAnimation(this)
            }
            host.invalidate()
        }
    }

    /** Resizes [island] around its middle. */
    fun applyTo(island: RectF) {
        if (growth == 0f) return
        val dx = island.width() * GROW_WIDTH / 2f * growth
        val dy = island.height() * GROW_HEIGHT / 2f * growth
        island.inset(-dx, -dy)
    }

    private companion object {
        const val GROW_WIDTH = 0.09f
        const val GROW_HEIGHT = 0.13f

        /** About a quarter of a second to swing once, and one clear overshoot. */
        const val STIFFNESS = 520f
        const val DAMPING = 20f
        const val MIN_PRESS_MS = 90L
        const val HOLD_MS = 80L
        const val SLACK_DP = 4f
    }
}
