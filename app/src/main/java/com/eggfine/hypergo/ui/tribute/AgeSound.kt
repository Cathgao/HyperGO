package com.eggfine.hypergo.ui.tribute

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RawRes
import com.eggfine.hypergo.R

/**
 * The sounds of Flyme itself, out of its firmware. A [ring] is the ringtone that a phone came with at that time, and
 * it plays on as long as its generations are shown. They were not mixed equally loud, so each has a [level].
 */
internal enum class Tone(@RawRes val file: Int, val level: Float, val ring: Boolean = true) {
    /** The default of Flyme 1. */
    CRYSTAL(R.raw.flyme_ring_crystal, .42f),
    /** Flyme Tune Dream, the default from Flyme 2 to 4. The system files of Flyme 4.5 call it Technology. */
    DREAM(R.raw.flyme_ring_dream, .39f),
    /** The default from Flyme 5.1 to 7, named after the system. */
    FLYME(R.raw.flyme_ring_flyme, .39f),
    /** Awaited, the default since Flyme 8. */
    AWAITED(R.raw.flyme_ring_awaited, .59f),
    /** Lang Lang played the tune of Flyme for Flyme 10. */
    PIANO(R.raw.flyme_ring_piano, .66f),
    /** Infinite Passion, the default of Flyme AIOS 2. */
    PASSION(R.raw.flyme_ring_passion, .54f),
    UNLOCK(R.raw.flyme_sound_unlock, 1f, false),
    /** The system's sound of a touch. */
    TOUCH(R.raw.flyme_sound_touch, .7f, false),
    /** Something is lifted out of a list. */
    HOLD(R.raw.flyme_sound_hold, 1f, false),
    /** One step of the wheel that numbers are picked with. */
    WHEEL(R.raw.flyme_sound_wheel, .8f, false)
}

/** One ringtone that starts over at its end. */
internal interface Ring {
    /** Goes on where it stopped, and comes up softly. */
    fun play()
    fun pause()
    /** Fades out and is gone. */
    fun end()
}

/** Which ringtone is heard. Generations that share one do not start it anew. */
internal class Rings(private val open: (Tone) -> Ring?) {
    private var tone: Tone? = null
    private var ring: Ring? = null
    private var away = false

    fun play(next: Tone) {
        if (next == tone) return
        ring?.end()
        tone = next
        ring = open(next)
        if (!away) ring?.play()
    }

    fun pause() {
        if (!away) ring?.pause()
        away = true
    }

    fun resume() {
        if (away) ring?.play()
        away = false
    }

    fun end() {
        ring?.end()
        ring = null
        tone = null
    }
}

/** Plays them. Stays silent when the phone is silent or plays music. Main thread only. */
internal class AgeSound(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    // Asked once: later it would hear itself, and so it would right after it was closed.
    private val quiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
        audio.isMusicActive && SystemClock.uptimeMillis() > ownUntil
    private val main = Handler(Looper.getMainLooper())
    private val ids = HashMap<Tone, Int>()
    private val ready = HashSet<Int>()

    private val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool = if (quiet) null else SoundPool.Builder().setMaxStreams(5).setAudioAttributes(usage).build()

    private val rings = Rings { tone -> if (quiet) null else runCatching { Playing(tone) }.getOrNull() }
    // A call or an alarm has the word, and afterwards the ringtone goes on.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(usage)
        .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_GAIN) rings.resume() else if (it != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) rings.pause() }, main).build()

    init {
        // All of them at once, as a number can be picked at any time. They are small.
        pool?.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready += id }
        pool?.let { pool -> Tone.entries.filter { !it.ring }.forEach { ids[it] = pool.load(context, it.file, 1) } }
        if (!quiet) audio.requestAudioFocus(focus)
    }

    fun play(tone: Tone) {
        if (tone.ring) return rings.play(tone)
        val id = ids[tone]?.takeIf(ready::contains) ?: return
        pool?.play(id, tone.level, tone.level, 0, 0, 1f)
    }

    fun pause() {
        rings.pause()
        if (!quiet) audio.abandonAudioFocusRequest(focus)
    }

    fun resume() {
        if (!quiet) audio.requestAudioFocus(focus)
        rings.resume()
    }

    fun release() {
        rings.end()
        ownUntil = SystemClock.uptimeMillis() + FADE_OUT + 400
        if (quiet) return
        audio.abandonAudioFocusRequest(focus)
        main.postDelayed({ pool?.release() }, FADE_OUT)
    }

    private inner class Playing(private val tone: Tone) : Ring {
        private var level = 0f
        private var fade: Runnable? = null
        private var isReady = false
        private var wanted = false
        private val player = MediaPlayer().apply {
            setAudioAttributes(usage)
            context.resources.openRawResourceFd(tone.file).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            isLooping = true
            setVolume(0f, 0f)
            setOnPreparedListener { isReady = true; if (wanted) play() }
            setOnErrorListener { _, _, _ -> isReady = false; true }
            prepareAsync()
        }

        override fun play() {
            wanted = true
            if (!isReady) return
            player.start()
            fadeTo(tone.level, FADE_IN) { }
        }

        override fun pause() {
            wanted = false
            if (isReady) fadeTo(0f, FADE_PAUSE) { player.pause() }
        }

        override fun end() {
            wanted = false
            if (isReady) fadeTo(0f, FADE_OUT) { player.release() } else player.release()
            isReady = false
        }

        private fun fadeTo(to: Float, time: Long, done: () -> Unit) {
            fade?.let(main::removeCallbacks)
            val from = level
            val start = SystemClock.uptimeMillis()
            fade = object : Runnable {
                override fun run() {
                    val t = ((SystemClock.uptimeMillis() - start) / time.toFloat()).coerceIn(0f, 1f)
                    level = from + (to - from) * t
                    player.setVolume(level, level)
                    if (t < 1f) main.postDelayed(this, 16) else done()
                }
            }.also(Runnable::run)
        }
    }

    private companion object {
        const val FADE_IN = 500L
        const val FADE_OUT = 700L
        const val FADE_PAUSE = 180L
        /** Until then, music may still be the last bit of its own. */
        var ownUntil = 0L
    }
}
