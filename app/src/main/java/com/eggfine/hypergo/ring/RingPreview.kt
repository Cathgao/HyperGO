package com.eggfine.hypergo.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.eggfine.hypergo.data.FlymePack
import java.io.File

/**
 * Plays a ringtone once, the way it would ring, with the motor going along. [changed] gets the one that is heard, or
 * `null` when it is over. Main thread only.
 */
internal class RingPreview(private val context: Context, private val changed: (FlymeRing?) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val haptics by lazy { RingMotor.of(context)?.let(::RingHaptics) }
    private var scores: Map<String, RingScore>? = null
    private var player: MediaPlayer? = null

    private val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(usage)
        .setOnAudioFocusChangeListener({ if (it < 0) stop() }, main).build()

    fun play(ring: FlymeRing) {
        stop()
        changed(ring)
        // Flyme waits this long, so that a quick look through the list stays silent.
        main.postDelayed({ start(ring) }, PAUSE)
    }

    private fun start(ring: FlymeRing) {
        val player = MediaPlayer()
        this.player = player
        runCatching {
            player.setAudioAttributes(usage)
            player.setDataSource(ring.file(context).path)
            player.setOnCompletionListener { stop() }
            player.setOnErrorListener { _, _, _ -> stop(); true }
            player.setOnPreparedListener {
                audio.requestAudioFocus(focus)
                player.start()
                if (vibrates(context, audio)) accompany(ring, player)
            }
            player.prepareAsync()
        }.onFailure { stop() }
    }

    private fun accompany(ring: FlymeRing, player: MediaPlayer) {
        val haptics = haptics ?: return
        val scores = scores ?: runCatching { RingScore.parse(File(FlymePack.RINGS.home(context), FlymePack.SCORES).readText()) }.getOrDefault(emptyMap()).also { scores = it }
        val score = scores[ring.name] ?: return
        if (score.events.isEmpty()) haptics.repeat(scores[RingScore.DEFAULT] ?: return)
        else haptics.start(score) { runCatching { if (player.isPlaying) player.currentPosition else null }.getOrNull() }
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        haptics?.stop()
        player?.let {
            it.release()
            audio.abandonAudioFocusRequest(focus)
        }
        player = null
        changed(null)
    }

    companion object {
        private const val PAUSE = 300L

        /** Whether the phone vibrates when it rings, as it is set now. */
        fun vibrates(context: Context, audio: AudioManager = context.getSystemService(AudioManager::class.java)): Boolean = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> true
            AudioManager.RINGER_MODE_NORMAL -> Settings.System.getInt(context.contentResolver, Settings.System.VIBRATE_WHEN_RINGING, 1) != 0
            else -> false
        }
    }
}
