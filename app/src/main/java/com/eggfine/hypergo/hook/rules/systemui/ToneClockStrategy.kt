package com.eggfine.hypergo.hook.rules.systemui

import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlin.concurrent.thread

/**
 * Tells the system when the sound of a notification begins, so that `FlymeToneStrategy` can keep the motor in time with it.
 *
 * `NotificationPlayer` loads each sound on a thread of its own and starts it there. The sound comes out a little later. This
 * is guessed at first, as the motor may have to move at once, and put right when the player knows its place.
 */
class ToneClockStrategy : HookStrategy {
    override val id = "flyme_tone_clock"
    override val targetPackage = "com.android.systemui"

    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val start = runCatching { MediaPlayer::class.java.getMethod("start") }.getOrNull() ?: return emptyList()
        return listOfNotNull(ReflectHelper.hookAfter(module, id, start) { chain, _ ->
            val maker = Thread.currentThread()
            if (maker.javaClass.name != MAKER || !config.moduleEnabled) return@hookAfter
            val sound = ReflectHelper.getFieldValue<Uri>(ReflectHelper.getFieldValue<Any>(maker, "mCmd"), "uri")?.toString() ?: return@hookAfter
            val player = chain.thisObject as? MediaPlayer ?: return@hookAfter
            RingBridge.heard(sound, SystemClock.elapsedRealtime() + OUT_LOUD_MS)
            // This thread has more to do.
            thread(name = "HyperGO-tone") { runCatching { follow(player, sound) } }
        })
    }

    /** It may be over and gone at any time, which ends this, too. */
    private fun follow(player: MediaPlayer, sound: String) {
        repeat(TRIES) {
            val place = player.currentPosition
            if (place > 0) return RingBridge.heard(sound, SystemClock.elapsedRealtime() - place)
            Thread.sleep(PAUSE_MS)
        }
    }

    private companion object {
        const val MAKER = "com.android.systemui.media.NotificationPlayer\$CreationAndCompletionThread"
        const val OUT_LOUD_MS = 60L
        const val TRIES = 40
        const val PAUSE_MS = 8L
    }
}
