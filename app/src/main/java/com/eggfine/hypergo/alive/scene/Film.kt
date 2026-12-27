package com.eggfine.hypergo.alive.scene

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.eggfine.hypergo.alive.gl.GlTexture
import java.io.File

/** A silent film whose frames arrive in [picture]. Needs a thread with a looper. */
internal class Film(private val file: File, private val fresh: () -> Unit) {
    val picture = GlTexture.film()
    val matrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var aspect = 1200f / 2670f
        private set
    /** Whether there is anything to show yet. */
    var drawn = false
        private set
    var finished = false
        private set
    private val feed = SurfaceTexture(picture.id)
    private val surface = Surface(feed)
    private var player: MediaPlayer? = null
    var ready = false
        private set
    private var closed = false
    private var waiting = false
    private var arrived = 0L
    /** The decoder cannot keep up, so the picture is behind the clock of the film. */
    val late: Boolean get() = SystemClock.uptimeMillis() - arrived > 150L
    /** What to do once the film is ready. */
    private var pending: (() -> Unit)? = null

    val playing: Boolean get() = ready && runCatching { player?.isPlaying }.getOrNull() == true
    val position: Long get() = if (ready) runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L else 0L

    init {
        feed.setOnFrameAvailableListener({ waiting = true; arrived = SystemClock.uptimeMillis(); fresh() }, Handler(Looper.myLooper()!!))
        open()
    }

    private fun open() {
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(file.path)
                setSurface(surface)
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aspect = w.toFloat() / h }
                setOnPreparedListener { ready = true; pending?.invoke(); pending = null }
                setOnCompletionListener {
                    finished = true
                    if (late) runCatching { it.seekTo(it.duration - 1L, MediaPlayer.SEEK_CLOSEST) }
                    fresh()
                }
                setOnErrorListener { failed, what, extra ->
                    Log.w(TAG, "film error $what $extra")
                    // The next scene opens the film again, for example after the media service came back.
                    if (player === failed) { ready = false; player = null; failed.release() }
                    true
                }
                prepareAsync()
            }
        }.onFailure { Log.w(TAG, "film", it) }.getOrNull()
    }

    fun run(action: (MediaPlayer) -> Unit) {
        if (closed) return
        if (player == null) open()
        finished = false
        val safe = { runCatching { player?.let(action) }.onFailure { Log.w(TAG, "film", it) }; Unit }
        if (ready) safe() else pending = safe
    }

    fun rest(at: Long) = run { if (it.isPlaying) it.pause(); it.seekTo(at, MediaPlayer.SEEK_CLOSEST) }

    fun startFrom(at: Long) = run { it.seekTo(at, MediaPlayer.SEEK_CLOSEST); it.start() }

    fun pause() {
        if (playing) runCatching { player?.pause() }
    }

    /** Takes over the newest frame. */
    fun update() {
        if (!waiting) return
        waiting = false
        feed.updateTexImage()
        feed.getTransformMatrix(matrix)
        drawn = true
    }

    fun release() {
        closed = true
        pending = null
        ready = false
        player?.release()
        player = null
        surface.release()
        feed.release()
    }

    private companion object {
        const val TAG = "HyperGoAlive"
    }
}
