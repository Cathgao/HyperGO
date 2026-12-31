package com.eggfine.hypergo.hook.rules.gesture

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** What a drag of the bar below a window does when the finger leaves the screen. */
internal enum class WindowMove { NONE, DEFAULT, RESIZE, MINI, FULL, EDGE_LEFT, EDGE_RIGHT }

/**
 * The rules of Flyme 12.7 for the bar below a small window. A window begins as a light one, which a tap beside it closes. Once
 * it has been made smaller it is a free one, which stays. All lengths are in pixels.
 */
internal object FlymeWindowMoves {
    /** Per second and in dp: 1500 and 2000 px on the phones that Flyme is made for. */
    private const val FLING_LIGHT_DP = 500f
    private const val FLING_FREE_DP = 667f

    /** Less than this is a finger that has not quite kept still. */
    private const val STILL_DP = 9f

    /** Compared with the window as it has been opened. */
    private const val FULL_FROM = 1.1f
    private const val FREE_BELOW = .95f
    private const val MINI_UP_TO = .5f

    /** Under the finger a window becomes no smaller, as it will be a mini one by then. */
    private const val SMALLEST = .35f

    /**
     * @param size how wide the window is, compared with when it was opened
     * @param height of the window as it is
     * @param upright whether the screen is. Only then a window goes to the side.
     */
    fun release(dx: Float, dy: Float, vx: Float, vy: Float, free: Boolean, size: Float, height: Int, upright: Boolean, density: Float): WindowMove {
        val fling = (if (free) FLING_FREE_DP else FLING_LIGHT_DP) * density
        // A finger that turns back at the end has changed its mind, so the way it went has to agree.
        if (abs(vx) > abs(vy)) {
            if (upright && abs(vx) > fling && vx * dx > 0 && abs(dx) > abs(dy)) return if (vx > 0) WindowMove.EDGE_RIGHT else WindowMove.EDGE_LEFT
        } else if (abs(vy) > fling && vy * dy > 0 && abs(dy) > abs(dx)) {
            return if (vy > 0) WindowMove.FULL else WindowMove.MINI
        }
        if (abs(dy) <= STILL_DP * density || abs(dy) < abs(dx) || height <= 0) return WindowMove.NONE
        val after = size * factor(dy, height)
        return when {
            after > FULL_FROM -> WindowMove.FULL
            // HyperOS can make a light one smaller as well, from its corners.
            after >= FREE_BELOW -> if (free || size < FREE_BELOW) WindowMove.DEFAULT else WindowMove.NONE
            after > MINI_UP_TO -> WindowMove.RESIZE
            else -> WindowMove.MINI
        }
    }

    /** How much larger the window gets when its lower edge follows the finger. */
    fun factor(dy: Float, height: Int): Float = 1f + dy / height.coerceAtLeast(1)

    /**
     * Where a window is while the finger holds its bar and has gone [dx] and [dy]: the upper edge stays, the lower one follows,
     * and all of it goes sideways.
     *
     * @param width of the window when it was touched, and so [height]
     * @param screen how wide the screen is, which the window does not outgrow
     */
    fun follow(from: WindowPlace, width: Float, height: Float, dx: Float, dy: Float, screen: Int): WindowPlace {
        val factor = factor(dy, height.roundToInt()).coerceIn(SMALLEST, maxOf(1f, screen / width.coerceAtLeast(1f)))
        return WindowPlace((from.left + dx + width * (1 - factor) / 2).roundToInt(), from.top, from.scale * factor)
    }

    /** The left edge of a window that is just behind the side of the screen. */
    fun beyond(right: Boolean, width: Float, screen: Int): Int = if (right) screen else -ceil(width).toInt()

    /**
     * How far from the middle of a window its bar can be touched. HyperOS resizes a window by its corners, which reach up to
     * [CORNER_DP] into it (`resize_width`), and does so at the same time.
     */
    fun barReach(width: Int, dp: Float): Float = min(BAR_DP * dp, width / 2f - CORNER_DP * dp).coerceAtLeast(BAR_AT_LEAST_DP * dp)

    private const val BAR_DP = 44f
    private const val BAR_AT_LEAST_DP = 16f
    private const val CORNER_DP = 44f
}

/**
 * How Flyme 12.7 lays out a new small window, said with the values from which HyperOS works it out
 * (`MiuiFreeformLaunchConfig.getFreeformArg`). Lengths are in dp.
 */
internal object FlymeWindowShape {
    /** The kinds of value. */
    const val ASPECT = 0
    const val ORIGINAL = 1
    const val SCALE = 2
    const val TOP = 3
    const val LEFT = 4

    /** HyperOS has 20 dp divided by 1.1 or so. */
    const val CORNER_DP = 20f

    private const val TALL = .58f
    private const val WIDE = 1.778f

    /** Above and below a tall window on a turned screen. Flyme has 9 dp, where the bar would be in the way of going home. */
    private const val TURNED_MARGIN = 34f

    /** Tells HyperOS to put the window in the middle. */
    private const val CENTRED = -1f

    /**
     * @param upright whether the screen is
     * @param wide whether the window is wider than high
     * @param original how large HyperOS makes a window before it scales it down, as a part of [short]
     * @param short the shorter side of the screen
     */
    fun value(kind: Int, upright: Boolean, wide: Boolean, original: Float, short: Float, long: Float): Float? {
        if (original <= 0f || short <= 0f || long < short) return null
        val aspect = if (wide) WIDE else TALL
        val width = when {
            wide -> short - 24f
            upright -> short * .8f
            else -> (short - 2 * TURNED_MARGIN) * TALL
        }
        val height = width / aspect
        return when (kind) {
            ASPECT -> aspect
            SCALE -> (if (wide) height else width) / (short * original)
            TOP -> if (upright) ((long - height) * (if (wide) .45f else .4f) / long).coerceAtLeast(0f) else null
            LEFT -> if (upright) CENTRED else (if (wide) 36f else 33.6f) / long
            else -> null
        }
    }
}
