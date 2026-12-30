package com.eggfine.hypergo.alive

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/** Plain Kotlin easing so that the render thread and unit tests need no Android interpolators. */
internal fun interface Ease {
    fun at(t: Float): Float

    companion object {
        val Linear = Ease { it }
        /** What an animation without its own curve uses. */
        val Standard = Ease { (cos((it + 1f) * PI.toFloat()) / 2f) + .5f }

        fun cubic(x1: Float, y1: Float, x2: Float, y2: Float) = Ease { t ->
            if (t <= 0f) 0f else if (t >= 1f) 1f else curve(solve(t, x1, x2), y1, y2)
        }

        private fun curve(s: Float, a: Float, b: Float): Float {
            val r = 1f - s
            return 3f * r * r * s * a + 3f * r * s * s * b + s * s * s
        }

        private fun solve(x: Float, x1: Float, x2: Float): Float {
            var low = 0f
            var high = 1f
            var s = x
            repeat(24) {
                val error = curve(s, x1, x2) - x
                if (abs(error) < 1e-5f) return s
                if (error > 0f) high = s else low = s
                s = (low + high) / 2f
            }
            return s
        }
    }
}

/**
 * One group of values that moves on its own clock. [via] bends the path of the first two values of
 * the group through a control point.
 */
internal class Track(
    val range: IntRange, val duration: Int, val ease: Ease = Ease.Standard,
    val delay: Int = 0, val via: FloatArray? = null
)

/** All numbers of a scene in one array, with a transition that can be interrupted at any point. */
internal class Motion(initial: FloatArray) {
    val now: FloatArray = initial.copyOf()
    private var from = initial
    private var to = initial
    private var tracks: List<Track> = emptyList()
    private var elapsed = 0f

    val running: Boolean get() = tracks.isNotEmpty()

    fun jump(target: FloatArray) {
        tracks = emptyList()
        target.copyInto(now)
    }

    fun animate(target: FloatArray, moves: List<Track>) {
        from = now.copyOf()
        to = target
        tracks = moves
        elapsed = 0f
    }

    /** Goes to the place between [start] and [end] that belongs to [share]. Every track keeps its curve, but none its time. */
    fun place(start: FloatArray, end: FloatArray, moves: List<Track>, share: Float) {
        tracks = emptyList()
        for (track in moves) {
            val t = track.ease.at(share)
            for (i in track.range) now[i] = start[i] + (end[i] - start[i]) * t
        }
    }

    fun advance(seconds: Float): Boolean {
        if (tracks.isEmpty()) return false
        elapsed += seconds * 1000f
        var busy = false
        for (track in tracks) {
            val raw = if (track.duration <= 0) 1f else (elapsed - track.delay) / track.duration
            if (raw < 1f) busy = true
            val t = track.ease.at(raw.coerceIn(0f, 1f))
            for (i in track.range) now[i] = from[i] + (to[i] - from[i]) * t
            track.via?.let { via ->
                val r = 1f - t
                for (k in via.indices) {
                    val i = track.range.first + k
                    now[i] = r * r * from[i] + 2f * r * t * via[k] + t * t * to[i]
                }
            }
        }
        if (!busy) {
            to.copyInto(now)
            tracks = emptyList()
        }
        return busy
    }
}

/**
 * How far a finger has pulled the notification shade over the wallpaper, from 0 to 1. After the finger let go it goes the
 * rest of the way by itself, at the pace of the original.
 */
internal class Pull {
    var share = 0f
        private set
    var active = false
        private set
    private var goal = -1f

    fun at(share: Float) {
        this.share = share.coerceIn(0f, 1f)
        goal = -1f
        active = true
    }

    fun letGo(open: Boolean) {
        if (active) goal = if (open) 1f else 0f
    }

    fun stop() {
        active = false
        goal = -1f
    }

    /** Whether it moved by itself. It has done so for the last time once it is no longer [active]. */
    fun advance(seconds: Float): Boolean {
        if (!active || goal < 0f) return false
        val step = seconds / FULL_WAY
        share = if (goal > share) (share + step).coerceAtMost(goal) else (share - step).coerceAtLeast(goal)
        if (share == goal) stop()
        return true
    }

    private companion object {
        const val FULL_WAY = .5f
    }
}

/** Runs at full speed after an event, then slows down over the last seconds and stops. */
internal class Awake {
    private var left = 0f
    private var fade = 1f

    /** Keeps running, for a preview that is on the screen. */
    var endless = false

    val speed: Float get() = if (endless) 1f else if (left <= 0f) 0f else (left / fade).coerceAtMost(1f)

    fun wake(seconds: Float, slowDown: Float = 3f) {
        left = seconds
        fade = slowDown.coerceAtLeast(.1f)
    }

    fun advance(seconds: Float) {
        left = (left - seconds).coerceAtLeast(0f)
    }
}

/** Follows its goal like a weight on a spring. [damping] 1 comes to rest without swinging. */
internal class Spring(var value: Float = 0f) {
    var goal = value
    var damping = 1f
    var stiffness = 100f
    private var pace = 0f

    fun jump(to: Float) {
        value = to
        goal = to
        pace = 0f
    }

    fun to(goal: Float, damping: Float, stiffness: Float) {
        this.goal = goal
        this.damping = damping
        this.stiffness = stiffness
    }

    /** Returns true while it moves. [rest] is the distance nobody can see. */
    fun advance(seconds: Float, rest: Float = .002f): Boolean {
        if (value == goal && pace == 0f) return false
        val drag = 2f * damping * sqrt(stiffness)
        val steps = (seconds / .002f).toInt() + 1
        val step = seconds / steps
        repeat(steps) {
            pace += (stiffness * (goal - value) - drag * pace) * step
            value += pace * step
        }
        if (abs(goal - value) < rest && abs(pace) < rest * 10f) jump(goal)
        return value != goal
    }
}
