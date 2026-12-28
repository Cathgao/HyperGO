package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_DOUBLE_TAP
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_HOLD
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_SWIPE_DOWN
import com.eggfine.hypergo.hook.core.KeyTrigger.BAR_TAP
import kotlin.math.abs

/**
 * Tells the gestures on the gesture bar apart. A tap only has to wait for a second one where a double tap does
 * something, and one touch produces at most one gesture.
 *
 * @param slop how far a finger that rests may move
 * @param swipe how far down it has to go
 */
internal class BarGesture(private val slop: Float, private val swipe: Float, private val holdMs: Long = 300L) {

    /** When [timeout] has to be asked, or [NEVER]. */
    var deadline = NEVER
        private set

    private var wanted: Set<KeyTrigger> = emptySet()
    private var isDown = false
    private var isResting = false
    private var isSecond = false
    private var downAt = 0L
    private var downX = 0f
    private var downY = 0f
    private var tapAt = NEVER
    private var tapX = 0f

    /** Returns the tap before it when this touch turns out not to belong to it. */
    fun down(x: Float, y: Float, time: Long, wanted: Set<KeyTrigger>): KeyTrigger? {
        val hadTap = tapAt != NEVER
        isSecond = hadTap && time - tapAt <= DOUBLE_TAP_MS && abs(x - tapX) <= slop * 4
        tapAt = NEVER
        val left = if (hadTap && !isSecond) BAR_TAP.takeIf { it in this.wanted } else null
        this.wanted = wanted
        isDown = true
        isResting = true
        downAt = time
        downX = x
        downY = y
        deadline = if (BAR_HOLD in wanted && !isSecond) time + holdMs else NEVER
        return left
    }

    fun move(x: Float, y: Float): KeyTrigger? {
        if (!isDown) return null
        val across = abs(x - downX)
        val down = y - downY
        if (BAR_SWIPE_DOWN in wanted && down > maxOf(swipe, slop) && down > across) return finish(BAR_SWIPE_DOWN)
        if (isResting && across * across + down * down > slop * slop) {
            isResting = false
            deadline = NEVER
        }
        // Upwards and sideways belong to the launcher.
        if (!isResting && (down <= 0f || across > down)) cancel()
        return null
    }

    fun up(x: Float, y: Float, time: Long): KeyTrigger? {
        move(x, y)?.let { return it }
        if (!isDown) return null
        val length = time - downAt
        return when {
            !isResting -> finish(null)
            BAR_HOLD in wanted && !isSecond && length >= holdMs -> finish(BAR_HOLD)
            length >= LONGEST_TAP_MS -> finish(null)
            isSecond -> finish(BAR_DOUBLE_TAP)
            BAR_DOUBLE_TAP in wanted -> {
                finish(null)
                tapAt = time
                tapX = x
                deadline = time + DOUBLE_TAP_MS
                null
            }
            else -> finish(BAR_TAP.takeIf { it in wanted })
        }
    }

    fun timeout(now: Long): KeyTrigger? = when {
        now < deadline -> null
        isDown -> finish(BAR_HOLD)
        else -> finish(BAR_TAP.takeIf { it in wanted })
    }

    /** The next touch is somewhere else: a tap that still waits for a second one was all there is. */
    fun leave(): KeyTrigger? = finish(BAR_TAP.takeIf { !isDown && tapAt != NEVER && it in wanted })

    fun cancel() {
        finish(null)
    }

    private fun finish(trigger: KeyTrigger?): KeyTrigger? {
        isDown = false
        deadline = NEVER
        tapAt = NEVER
        return trigger
    }

    companion object {
        const val NEVER = Long.MAX_VALUE
        const val DOUBLE_TAP_MS = 250L
        private const val LONGEST_TAP_MS = 400L
    }
}
