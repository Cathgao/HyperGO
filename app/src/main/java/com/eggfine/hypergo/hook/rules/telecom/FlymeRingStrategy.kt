package com.eggfine.hypergo.hook.rules.telecom

import android.content.Context
import android.media.MediaPlayer
import android.media.Ringtone
import android.net.Uri
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.ring.RingHaptics
import com.eggfine.hypergo.ring.RingMotor
import com.eggfine.hypergo.ring.RingScore
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.Callable
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Lets the phone vibrate the way Flyme does when a ringtone of Flyme rings.
 *
 * On Flyme every ringtone of the system has its own score for the motor, and Telecom starts both anew at the end of the
 * ringtone. Whatever else rings, and a phone that only vibrates, gets one short rhythm every three seconds.
 * HyperOS decides whether to vibrate at all, and then asks `MiuiAsyncRingtonePlayer` to do it. At that moment the
 * ringtone already plays, so its own place tells where the motor has to be.
 */
class FlymeRingStrategy : HookStrategy {
    override val id = "flyme_ring"
    override val targetPackage = "com.android.server.telecom"

    /** Telecom lives in `system_server`, and there is one of it. */
    private var haptics: RingHaptics? = null
    @Volatile
    private var scores: Map<String, RingScore> = emptyMap()

    override fun matchesProcess(processName: String?) = matchesSystemOr(processName)

    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val player = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.telecom.MiuiAsyncRingtonePlayer", module) ?: return emptyList()
        val start = ReflectHelper.findMethodExactOrR8(player, "startVibrator", Vibrator::class.java, VibrationEffect::class.java,
            Int::class.javaPrimitiveType!!, VibrationAttributes::class.java)?.takeIf { it.returnType == Boolean::class.javaPrimitiveType } ?: return emptyList()
        val stop = ReflectHelper.findMethodExactOrR8(player, "stopVibrator") ?: return emptyList()
        return listOfNotNull(
            // The one that stops comes first: without it the other must not be there.
            ReflectHelper.hookSafe(module, "${id}_stop", stop) { chain ->
                runCatching { haptics?.stop() }
                chain.proceed()
            } ?: return emptyList(),
            ReflectHelper.hookSafe(module, "${id}_start", start) { chain ->
                val isOurs = config.moduleEnabled && runCatching { accompany(module, chain.thisObject!!, config) }
                    .onFailure { HookLogger.warn(module, "flyme_ring", "left to the system", it) }.getOrDefault(false)
                if (isOurs) true else chain.proceed()
            }
        )
    }

    /** Returns whether the motor is taken care of. */
    private fun accompany(module: XposedModule, player: Any, config: HookConfigStore): Boolean {
        val context = ReflectHelper.getFieldValue<Context>(player, "mContext") ?: return false
        val ringtone = ReflectHelper.getFieldValue<Ringtone>(ReflectHelper.getFieldValue<Any>(player, "mOwner"), "mRingtone")
        // Telecom holds its locks here, so nobody may wait long for the files of others. HyperOS does it its own way then.
        val found = lookUp.submit(Callable { find(context, ringtone, config) }).get(PATIENCE, TimeUnit.MILLISECONDS)
        val haptics = if (found == null) null else haptics ?: RingMotor.of(context)?.let(::RingHaptics)?.also { haptics = it }
        HookLogger.info(module, "flyme_ring", "name=${found?.name} sound=${ringtone != null} events=${found?.score?.events?.size} ours=${haptics != null}")
        if (found == null || haptics == null) return false
        // Flyme lacks the score of one of its own.
        if (ringtone != null && found.score != null && found.score.events.isNotEmpty()) haptics.start(found.score, found.rhythm, position = clock(ringtone, found.score.length))
        else haptics.repeat(found.rhythm)
        return true
    }

    private class Found(val name: String?, val score: RingScore?, val rhythm: RingScore)

    /** One at a time. While one hangs, the next is refused. */
    private val lookUp = ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS, SynchronousQueue()) { Thread(it, "HyperGO-Ring-look").apply { isDaemon = true } }

    /** `null` when it is none of ours. */
    private fun find(context: Context, ringtone: Ringtone?, config: HookConfigStore): Found? {
        // Without a sound the phone is set to vibrate only.
        val files = if (ringtone != null) listOf(ReflectHelper.getFieldValue<Uri>(ringtone, "mUri")?.let { RingBridge.fileOf(context, it) }) else RingBridge.set(context)
        val name = files.firstNotNullOfOrNull { it?.let(RingBridge.Kind.CALL::nameOf) }
        if (name == null && !config.system.flyme.ringOthers) return null
        if (scores.isEmpty() || name != null && name !in scores) {
            scores = config.readRemoteFileBytes(PrefKeys.REMOTE_FILE_RINGS)?.let { RingScore.parse(String(it)) }.orEmpty()
        }
        return Found(name, scores[name], scores[RingScore.DEFAULT] ?: return null)
    }

    private fun clock(ringtone: Ringtone, length: Int): () -> Int? {
        val sound = ReflectHelper.getFieldValue<MediaPlayer>(ringtone, "mLocalPlayer")
        if (sound != null) return { runCatching { if (sound.isPlaying) sound.currentPosition else null }.getOrNull() }
        // System UI plays it, and does not tell where. Flyme reckons with this delay, too.
        val begin = SystemClock.elapsedRealtime() + OUT_LOUD
        return { (SystemClock.elapsedRealtime() - begin).toInt().let { if (it < 0) it else it % length } }
    }

    private companion object {
        const val OUT_LOUD = 200L
        const val PATIENCE = 250L
    }
}
