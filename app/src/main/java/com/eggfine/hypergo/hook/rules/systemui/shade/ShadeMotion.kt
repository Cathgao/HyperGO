package com.eggfine.hypergo.hook.rules.systemui.shade

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** What lies behind the notifications. */
internal enum class ShadeSource {
    /** A picture of the lock screen's wallpaper. */
    PICTURE,

    /** The live wallpaper itself, a second time. */
    MIRROR,

    /** The same for one that only the lock screen has. The window manager has to be asked for it in another way. */
    LOCK_MIRROR,

    /** Nothing that can be shown, so that HyperOS blurs as ever. */
    NONE;

    val isMirror get() = this == MIRROR || this == LOCK_MIRROR

    companion object {
        /**
         * [lock] and [home] are the components of live wallpapers, null for pictures. Without a wallpaper of its own the
         * lock screen shows that of the home screen. A live one that only the lock screen has is asleep once the phone
         * is unlocked, unless `LockWallpaperStrategy` keeps it awake.
         */
        fun of(hasOwnLock: Boolean, lock: String?, home: String?): ShadeSource {
            val onHome = home?.takeUnless(::isStock)
            val shown = if (hasOwnLock) lock?.takeUnless(::isStock) else onHome
            return when (shown) {
                null -> PICTURE
                onHome -> MIRROR
                else -> LOCK_MIRROR
            }
        }

        /** HyperOS also shows pictures with a service. Its one for the lock screen turns transparent after unlocking. */
        fun isStock(component: String): Boolean =
            component.startsWith("com.miui.miwallpaper") || component.startsWith("com.android.systemui/")
    }
}

/**
 * Where everything is while the shade is open by a share from 0 to 1, measured in Flyme 12.7, `LockscreenWallpaperManager`.
 * Nothing in this file knows Android, so that tests can run it.
 */
internal object ShadeCurve {
    /** In pixels, whatever the density. */
    const val BLUR = 80f

    /** How far [value] is on the way [from]..[to], which may also lead down. */
    fun share(from: Float, to: Float, value: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

    /** The wallpaper stands still, and its lower edge comes down with the finger. */
    fun height(open: Float, full: Int): Int = (full * open.coerceIn(0f, 1f)).toInt().coerceAtLeast(1)

    fun alpha(open: Float, isLandscape: Boolean): Float = if (isLandscape) 1f else share(.02f, .8f, open)

    /** It becomes sharp on the last third of the way. In landscape it never does. */
    fun blur(open: Float, isLandscape: Boolean): Float = if (isLandscape) BLUR else BLUR * share(1f, .7f, open)

    /** The notifications hang on the lower edge. They do not follow the spring beyond the end. */
    fun offset(open: Float, full: Int): Float = (min(open, 1f) - 1f) * full

    /**
     * How much of the wallpaper there is between the control centre, 0, and the notifications, 1. At the end of a swipe,
     * when [swiped] is null, the panel that was left closes, which must not bring the wallpaper back.
     */
    fun side(before: Float, swiped: Float?): Float = swiped ?: if (before < .5f) 0f else 1f

    /**
     * How much of its own blur HyperOS has back at [side]. It lies over the wallpaper and would blur that, too, so it only
     * comes while next to nothing is left of it.
     */
    fun handover(side: Float): Float = 1f - share(0f, .3f, side)

    /**
     * How much of a full blur lies below the wallpaper meanwhile. Two blurs, one on the other, add up like the sides of a
     * right angle, so that the app behind is blurred the same all the way.
     */
    fun below(side: Float): Float = handover(side).let { sqrt(1f - it * it) }

    /** Left on the way, because the panel was about to close and then stayed, the wallpaper comes back within [RETURN_S]. */
    fun returning(side: Float, seconds: Float): Float = (side + seconds / RETURN_S).coerceAtMost(1f)
    private const val RETURN_S = .15f

    /** How much of the sharp picture covers the soft one for a [blur] in between. */
    fun sharpness(blur: Float): Float = 1f - (blur / BLUR).coerceIn(0f, 1f)
}

/** A spring that is worked out instead of stepped, so that it does not depend on the frame rate. */
internal class SheetSpring {
    var goal = 0f
        private set
    private var rate = 0f
    private var decay = 0f
    private var a = 0f
    private var b = 0f

    /** [pace] is how fast it moves already, in shares per second. */
    fun start(from: Float, goal: Float, pace: Float, stiffness: Float, damping: Float) {
        this.goal = goal
        val natural = sqrt(stiffness)
        decay = damping * natural
        rate = natural * sqrt(1f - damping * damping)
        a = from - goal
        b = (pace.coerceIn(-MOST_PACE, MOST_PACE) + decay * a) / rate
    }

    fun toward(from: Float, isOpening: Boolean, pace: Float) =
        if (isOpening) start(from, 1f, pace, OPEN_STIFFNESS, OPEN_DAMPING) else start(from, 0f, pace, CLOSE_STIFFNESS, CLOSE_DAMPING)

    fun at(seconds: Float): Float = goal + exp(-decay * seconds) * (a * cos(rate * seconds) + b * sin(rate * seconds))

    /** Nobody can see what is left of the way. */
    fun isDone(seconds: Float): Boolean = exp(-decay * seconds) * (abs(a) + abs(b)) < REST

    companion object {
        const val OPEN_STIFFNESS = 200f
        const val OPEN_DAMPING = .81f

        /** Flyme has 200 here, too. HyperOS hides the window after its own spring of .35 seconds, which would cut that off. */
        const val CLOSE_STIFFNESS = 320f
        const val CLOSE_DAMPING = .95f
        const val MOST_PACE = 8f
        const val REST = .001f
    }
}

/**
 * Turns what HyperOS counts, the way of the finger in pixels from where the panel rests, into how far the sheet is open.
 * An open panel rests at the threshold of 200 pixels, not at the height of the screen, so only differences count.
 */
internal class PullTrack {
    var restHeight = 0f
        private set
    var pace = 0f
        private set
    private var isPulling = false
    private var fromOpen = 0f
    private var fromHeight = 0f
    private var lastOpen = 0f
    private var lastAt = 0L

    /** The finger pulled to [height]; the sheet was open by [open] until now. Times are in milliseconds. */
    fun pull(height: Float, full: Int, open: Float, now: Long): Float {
        if (!isPulling) {
            isPulling = true
            fromOpen = open
            fromHeight = restHeight
            lastOpen = open
            lastAt = now
            pace = 0f
        }
        val next = (fromOpen + (height - fromHeight) / full.coerceAtLeast(1)).coerceIn(0f, 1f)
        if (now > lastAt) {
            val current = (next - lastOpen) * 1000f / (now - lastAt)
            pace += (current - pace) * .6f
            lastOpen = next
            lastAt = now
        }
        return next
    }

    /** The panel rests at [height] or goes there. Returns how fast the finger was when it let go. */
    fun rest(height: Float, now: Long): Float {
        val left = if (isPulling && now - lastAt < STILL_MS) pace else 0f
        isPulling = false
        restHeight = height
        pace = 0f
        return left
    }

    private companion object {
        /** A finger that stopped sends nothing more. */
        const val STILL_MS = 60L
    }
}

/**
 * Decides during a swipe between both panels whether the wallpaper looks as on the lock screen or as on the home screen. It
 * changes as soon as it is clear where the finger goes, so that it moves along, and again when the finger turns back.
 */
internal class SceneTurn {
    var isLock = true
        private set

    /** The furthest that the finger came since the last change. */
    private var furthest = 1f

    /** The notifications begin to show at [side], with the wallpaper as on the lock screen. */
    fun begin(side: Float) {
        isLock = true
        furthest = side
    }

    /** Returns whether the wallpaper has to change now that the finger is at [side]. */
    fun move(side: Float): Boolean {
        furthest = if (isLock) maxOf(furthest, side) else min(furthest, side)
        val turns = if (isLock) side < furthest - STEP else side > furthest + STEP
        if (!turns) return false
        isLock = !isLock
        furthest = side
        return true
    }

    private companion object {
        const val STEP = .2f
    }
}

/** Decides what of the way of the shade is worth telling the wallpaper, which costs a call to the window manager each time. */
internal class CommandPace {
    private var lastAt = Long.MIN_VALUE / 2
    private var lastPlace = -1
    private var lastPhase = -1
    private var lastOpen = false

    fun reset() {
        lastAt = Long.MIN_VALUE / 2
        lastPlace = -1
        lastPhase = -1
    }

    fun takes(open: Float, phase: Int, staysOpen: Boolean, now: Long): Boolean {
        val place = placeOf(open)
        val isNews = phase != lastPhase || staysOpen != lastOpen
        val isEnd = (place == 0 || place == FULL) && place != lastPlace
        if (!isNews && !isEnd && (now - lastAt < GAP_MS || abs(place - lastPlace) < STEP)) return false
        lastAt = now
        lastPlace = place
        lastPhase = phase
        lastOpen = staysOpen
        return true
    }

    companion object {
        const val AWAY = 0
        const val FINGER = 1
        const val MOVES = 2
        const val RELEASED = 3

        const val FULL = 10_000

        /** Every second frame at 120 Hz. */
        const val GAP_MS = 16L
        const val STEP = 50

        /** What the window manager hears before the shade counts as standing on the wallpaper is lost, so the last word is said again. */
        val REPEATS = longArrayOf(100L, 300L)

        fun placeOf(open: Float): Int = (open.coerceIn(0f, 1f) * FULL).roundToInt()
    }
}

/** Blurs a small picture by averaging each row and column three times, which looks like a real blur. */
internal object SoftPicture {
    /** Of the picture's width. It is drawn eight times as large. */
    const val PART = 8

    /** Comes close to a blur of 80 pixels in the large picture. */
    const val RADIUS = 5

    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int = RADIUS): IntArray {
        var current = pixels
        repeat(3) {
            current = averaged(current, width, height, radius)
            current = averaged(current, height, width, radius)
        }
        return current
    }

    /** Averages along the rows and turns rows into columns, so that doing it twice covers both. */
    private fun averaged(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        val out = IntArray(pixels.size)
        val count = radius * 2 + 1
        for (y in 0 until height) {
            val row = y * width
            var red = 0
            var green = 0
            var blue = 0
            for (x in -radius..radius) {
                val colour = pixels[row + x.coerceIn(0, width - 1)]
                red += colour shr 16 and 0xFF
                green += colour shr 8 and 0xFF
                blue += colour and 0xFF
            }
            for (x in 0 until width) {
                out[x * height + y] = OPAQUE or (red / count shl 16) or (green / count shl 8) or (blue / count)
                val next = pixels[row + (x + radius + 1).coerceAtMost(width - 1)]
                val gone = pixels[row + (x - radius).coerceAtLeast(0)]
                red += (next shr 16 and 0xFF) - (gone shr 16 and 0xFF)
                green += (next shr 8 and 0xFF) - (gone shr 8 and 0xFF)
                blue += (next and 0xFF) - (gone and 0xFF)
            }
        }
        return out
    }

    private const val OPAQUE = 0xFF shl 24
}
