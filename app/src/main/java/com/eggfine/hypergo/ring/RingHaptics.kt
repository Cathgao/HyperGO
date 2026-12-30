package com.eggfine.hypergo.ring

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock

/** Lets the motor play along with a ringtone, on a thread of its own. */
internal class RingHaptics(private val motor: RingMotor) {
    private var thread: HandlerThread? = null
    private var run: Run? = null

    /**
     * Follows [position], the place in ms where the ringtone is heard, or `null` when it cannot say. It is asked on the
     * thread of this. When nothing is heard for [silence] ms, it goes on with [other], or without one it is over.
     */
    @Synchronized
    fun start(score: RingScore, other: RingScore? = null, silence: Long = SILENCE, position: () -> Int?) {
        stop()
        if (score.events.isEmpty()) return
        val thread = HandlerThread("HyperGO-Ring").also { thread = it }
        thread.start()
        val handler = Handler(thread.looper)
        run = Run(handler, score, other, silence, position).also { handler.post(it) }
    }

    /** The rhythm over and over, for as long as a phone may ring. */
    fun repeat(score: RingScore) {
        val start = SystemClock.elapsedRealtime() + WARM_UP
        start(endless(score)) { (SystemClock.elapsedRealtime() - start).toInt() }
    }

    private fun endless(score: RingScore) = score.repeated((LONGEST / score.length).toInt())

    /** Returns whether there was something to stop. */
    @Synchronized
    fun stop(): Boolean {
        val run = run ?: return false
        this.run = null
        run.isOver = true
        thread?.quitSafely()
        thread = null
        runCatching { motor.stop() }
        return true
    }

    private inner class Run(
        private val handler: Handler, score: RingScore, private var other: RingScore?, private val silence: Long, private var position: () -> Int?
    ) : Runnable {
        private var cue = RingCue(score)
        private val begun = SystemClock.elapsedRealtime()
        private var heard = begun
        private var isAwake = false
        private var isMoving = false
        @Volatile
        var isOver = false

        override fun run() {
            if (isOver) return
            val again = try {
                next()
            } catch (_: Throwable) {
                // Without a motor it is still a ringtone.
                END
            }
            if (again == END) synchronized(this@RingHaptics) { if (run === this) stop() } else if (!isOver) handler.postDelayed(this, again.toLong())
        }

        private fun next(): Int {
            if (!isAwake) {
                isAwake = true
                move { motor.wake() }
            }
            val now = SystemClock.elapsedRealtime()
            val at = position()
            if (at != null) heard = now
            // A call never rings that long, so whoever started this has forgotten it.
            if (now - begun > LONGEST) return END
            if (now - heard > silence) {
                cue = RingCue(endless(other ?: return END))
                other = null
                position = { (SystemClock.elapsedRealtime() - now).toInt() }
                isMoving = true
                heard = now
                return 1
            }
            // The sound takes a while to come out at first.
            if (at == null || !isMoving && at == 0 && now - begun < START) return POLL
            isMoving = true
            when (val step = cue.at(at)) {
                is RingCue.Step.Wait -> return step.ms.coerceAtLeast(1)
                is RingCue.Step.Play -> move { motor.play(step.events, step.start) }
            }
            return 1
        }

        /** Nothing may come after the end. */
        private inline fun move(action: () -> Unit) = synchronized(this@RingHaptics) { if (!isOver) action() }
    }

    private companion object {
        const val END = -1
        const val POLL = 8
        const val START = 600L
        const val WARM_UP = 150L
        const val SILENCE = 2500L
        const val LONGEST = 5 * 60_000L
    }
}
