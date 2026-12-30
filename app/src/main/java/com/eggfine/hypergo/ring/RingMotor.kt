package com.eggfine.hypergo.ring

import android.content.Context
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/** Moves the motor of the phone. A new piece takes the place of the one before. */
internal interface RingMotor {
    /** Wakes the motor without being felt. The first piece would come late otherwise. */
    fun wake()

    /** Each event comes [RingEvent.at] minus [start] ms later. */
    fun play(events: List<RingEvent>, start: Int)
    fun stop()

    companion object {
        /** `null` on a phone without a motor. [usage] says which settings of the user apply. */
        fun of(context: Context, usage: Int = VibrationAttributes.USAGE_RINGTONE): RingMotor? {
            val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() } ?: return null
            return runCatching { RichTap.create(context, usage) }.getOrNull() ?: Plain(vibrator, usage)
        }
    }
}

/** The engine that Flyme wrote its scores for. HyperOS has it, too, and offers it to apps. */
private class RichTap(private val player: Any) : RingMotor {
    override fun wake() = play(listOf(RingEvent(0, 1, 50)), 0)

    override fun play(events: List<RingEvent>, start: Int) {
        val effect = EFFECT.getMethod("create", String::class.java).invoke(null, json(events, start)) ?: return
        PLAYER.getMethod("setDataSource", EFFECT).invoke(player, effect)
        PLAYER.getMethod("start").invoke(player)
    }

    override fun stop() {
        PLAYER.getMethod("stop").invoke(player)
    }

    private fun json(events: List<RingEvent>, start: Int): String {
        val pattern = JSONArray()
        for (e in events) {
            val parameters = JSONObject().put("Intensity", e.strength).put("Frequency", e.pitch)
            val event = JSONObject().put("Type", if (e.length > 0) "continuous" else "transient").put("RelativeTime", (e.at - start).coerceAtLeast(0))
            if (e.length > 0) {
                event.put("Duration", e.length)
                parameters.put("Curve", JSONArray().apply {
                    // The engine cuts the percent off, so it gets a little more than that.
                    for (p in e.curve) put(JSONObject().put("Time", p.at).put("Intensity", (p.strength + .5) / 100).put("Frequency", p.pitch))
                })
            }
            pattern.put(JSONObject().put("Event", event.put("Parameters", parameters)))
        }
        return JSONObject().put("Metadata", JSONObject().put("Version", 1)).put("Pattern", pattern).toString()
    }

    companion object {
        private val PLAYER by lazy { Class.forName("android.os.HapticPlayer") }
        private val EFFECT by lazy { Class.forName("android.os.DynamicEffect") }

        fun create(context: Context, usage: Int): RichTap? {
            if (PLAYER.getMethod("isAvailable").invoke(null) != true) return null
            val player = PLAYER.getConstructor().newInstance()
            fun set(field: String, value: Any) = runCatching { PLAYER.getDeclaredField(field).apply { isAccessible = true }.set(player, value) }.isSuccess
            // It calls the system on a thread of its own, and whatever goes wrong there would take the whole system down.
            if (!set("mExcutor", Careful) && Process.myUid() == Process.SYSTEM_UID) return null
            // It would count as a game otherwise, and what the user has set for ringtones would not apply.
            set("mAttributes", VibrationAttributes.createForUsage(usage))
            // It asks for the name of the app, which the system does not have for itself.
            set("mPackageName", context.opPackageName)
            return RichTap(player)
        }
    }
}

/** One after the other, and nothing gets out of it. */
private object Careful : ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, LinkedBlockingQueue()) {
    init {
        allowCoreThreadTimeOut(true)
    }

    override fun execute(command: Runnable) = super.execute { runCatching(command::run) }
}

/** Any other motor gets the same as steps of strength. */
private class Plain(private val vibrator: Vibrator, private val usage: Int) : RingMotor {
    override fun wake() = Unit

    override fun play(events: List<RingEvent>, start: Int) {
        val (times, strengths) = RingSteps.of(events, start)
        if (times.isEmpty()) return
        vibrator.vibrate(VibrationEffect.createWaveform(times, strengths, -1), VibrationAttributes.createForUsage(usage))
    }

    override fun stop() = vibrator.cancel()
}

internal object RingSteps {
    private const val TAP = 24
    private const val STEP = 20

    /** Lengths in ms and strengths from 0 to 255, for [VibrationEffect.createWaveform]. */
    fun of(events: List<RingEvent>, start: Int): Pair<LongArray, IntArray> {
        val times = ArrayList<Long>()
        val strengths = ArrayList<Int>()
        fun add(length: Int, strength: Int) {
            if (length <= 0) return
            if (strengths.lastOrNull() == strength) times[times.lastIndex] += length.toLong() else {
                times += length.toLong()
                strengths += strength
            }
        }
        var at = 0
        for ((i, e) in events.withIndex()) {
            val from = (e.at - start).coerceAtLeast(at)
            add(from - at, 0)
            // A tap is a whole one even when it is late. One that begins earlier than this one ends takes its place.
            val end = minOf(if (e.length > 0) e.at - start + e.length else from + TAP, events.getOrNull(i + 1)?.let { it.at - start } ?: Int.MAX_VALUE)
            if (e.length == 0) add(end - from, e.strength * 255 / 100) else {
                var t = from
                while (t < end) {
                    val step = minOf(STEP, end - t)
                    add(step, e.strength * curve(e.curve, t + step / 2 - (e.at - start)) * 255 / 10000)
                    t += step
                }
            }
            at = maxOf(at, end)
        }
        return times.toLongArray() to strengths.toIntArray()
    }

    private fun curve(points: List<RingPoint>, at: Int): Int {
        val i = points.indexOfFirst { it.at >= at }
        if (i <= 0) return points.getOrNull(maxOf(i, 0))?.strength ?: 100
        val (a, b) = points[i - 1] to points[i]
        return a.strength + (b.strength - a.strength) * (at - a.at) / (b.at - a.at).coerceAtLeast(1)
    }
}
