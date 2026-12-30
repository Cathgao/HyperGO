package com.eggfine.hypergo.alive

import android.content.Context
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import com.eggfine.hypergo.alive.gl.GlContext
import com.eggfine.hypergo.alive.scene.AliveRenderer
import com.eggfine.hypergo.alive.scene.Renderers
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Draws a wallpaper on its own thread. Both the system wallpaper and the preview in the app use it.
 * All public functions may be called from any thread.
 */
class AliveStage(context: Context, private val endless: Boolean = false) {
    private val app = context.applicationContext
    private val thread = HandlerThread("HyperGoAlive", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    internal val handler = Handler(thread.looper)

    private var gl: GlContext? = null
    private var renderer: AliveRenderer? = null
    private var wallpaper = AliveCatalog.default
    private var scene = AliveScene.UNLOCKED
    private var dark = false
    private var visible = false
    private var playing = false
    private var width = 0
    private var height = 0
    private val awake = Awake()
    private var moving = false
    private var last = 0L
    private var waiting = false

    /** On the way into the always-on scene. The system already calls the wallpaper hidden, but it may be seen. */
    private var resting = false
    private val rested = Runnable {
        if (!resting) return@Runnable
        // The screen may have given no more frames. What stays must be the last picture of the way.
        if (moving) renderer?.show(scene, dark, false)
        paint()
        rest()
    }
    private var failures = 0

    /** Called on the drawing thread when an event brings the picture to life and when it has come to rest. */
    @Volatile
    var onAwake: (Boolean) -> Unit = {}
    private val frame = Choreographer.FrameCallback(::onFrame)

    fun attach(surface: Surface, width: Int, height: Int) = post {
        this.width = width
        this.height = height
        val gl = gl ?: GlContext().also { gl = it }
        if (gl.window(surface)) {
            renderer?.resize(width, height)
            ensureRenderer()
            paint()
            wake()
        }
    }

    fun resize(width: Int, height: Int) = post {
        this.width = width
        this.height = height
        renderer?.resize(width, height)
        paint()
        wake()
    }

    /** Returns once the surface is no longer in use, as the system demands. */
    fun detach() {
        val done = CountDownLatch(1)
        handler.post {
            stop()
            gl?.leave()
            done.countDown()
        }
        done.await(2, TimeUnit.SECONDS)
    }

    /** Only the last one of several in a row is drawn, as while a finger moves a slider. */
    fun select(wallpaper: AliveWallpaper) {
        wanted = wallpaper
        handler.removeCallbacks(choose)
        handler.post(choose)
    }

    @Volatile
    private var wanted = wallpaper
    private val choose = Runnable { safely(::take) }

    private fun take() {
        val next = wanted
        val old = wallpaper
        val renderer = renderer
        if (old == next && renderer != null) return
        wallpaper = next
        if (renderer != null && gl?.ready == true && Renderers.adopt(app, renderer, old, next)) {
            paint()
            wake()
        } else reload()
    }

    /** Calls back, from the drawing thread, once everything that was asked for before is done. */
    fun ready(done: () -> Unit) = post(done)

    /** Builds the picture again, for example after its photo or text changed. */
    fun refresh() = post(::reload)

    fun show(scene: AliveScene, animate: Boolean = true) = post {
        val changed = this.scene != scene
        this.scene = scene
        if (changed || !animate) renderer?.show(scene, dark, animate)
        if (changed) {
            handler.removeCallbacks(rested)
            resting = scene == AliveScene.AOD && !endless
            if (resting) handler.postDelayed(rested, REST_MS)
        }
        // A lock screen is asked again and again whether it is still there. That does not change a still picture.
        if (changed || !animate || renderer?.let { it.still(scene) || !it.neverRestsOnLock } != true) wake()
    }

    /** A finger pulls the notification shade, or let go of it, see [AliveRenderer.pull]. */
    fun pull(share: Float) = post { if (renderer?.pull(share) == true) wake() }

    fun letGo(open: Boolean) = post {
        val renderer = renderer ?: return@post
        renderer.letGo(open)
        wake()
    }

    fun dark(dark: Boolean) = post {
        if (this.dark == dark) return@post
        this.dark = dark
        renderer?.show(scene, dark, visible)
        wake()
    }

    fun visible(visible: Boolean) = post {
        if (this.visible == visible) return@post
        this.visible = visible
        renderer?.visible(visible)
        if (visible) wake() else if (!resting) stop()
    }

    fun playing(playing: Boolean) = post {
        if (this.playing == playing) return@post
        this.playing = playing
        renderer?.playing(playing)
        wake()
    }

    /** Shows the photos of the photo wallpaper at another place, without storing it. */
    fun place(lock: Float, home: Float) = post {
        val renderer = renderer ?: return@post
        if (gl?.ready != true) return@post
        renderer.place(lock, home)
        paint()
        wake()
    }

    /** The share of gravity along the short and the long side of the phone, -1 to 1. */
    fun tilt(x: Float, y: Float) = post { renderer?.tilt(x, y) }

    fun release() {
        handler.post {
            stop()
            drop()
            gl?.delete()
            gl = null
            thread.quitSafely()
        }
    }

    private fun post(action: () -> Unit) {
        handler.post { safely(action) }
    }

    private fun safely(action: () -> Unit) {
        try {
            action()
        } catch (error: Throwable) {
            Log.w(TAG, "stage", error)
        }
    }

    private fun reload() {
        if (gl?.ready != true) {
            stale = true
            return
        }
        drop()
        ensureRenderer()
        paint()
        wake()
    }

    /** The picture has to be built again once there is a surface. */
    private var stale = false

    private fun ensureRenderer() {
        if (stale) drop()
        if (renderer != null || gl?.ready != true) return
        stale = false
        renderer = Renderers.create(app, wallpaper).also {
            it.redraw = { schedule() }
            it.resize(width, height)
            it.playing(playing || endless)
            it.show(scene, dark, false)
            it.visible(visible)
        }
    }

    private fun drop() {
        val old = renderer ?: return
        renderer = null
        // Without a surface the GL objects go together with the context.
        runCatching { if (gl?.ready == true) old.delete() else old.release() }
    }

    private fun wake() {
        val renderer = renderer ?: return
        awake.endless = endless && !renderer.still(scene)
        awake.wake(renderer.awakeSeconds(scene), renderer.slowDown)
        schedule()
        if (waiting) onAwake(true)
    }

    private fun schedule() {
        if (waiting || !visible && !resting || gl?.ready != true) return
        waiting = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun rest() {
        handler.removeCallbacks(rested)
        resting = false
        if (!visible) stop()
    }

    private fun stop() {
        waiting = false
        last = 0L
        Choreographer.getInstance().removeFrameCallback(frame)
        onAwake(false)
    }

    private fun onFrame(now: Long) {
        waiting = false
        val renderer = renderer ?: return
        if (!visible && !resting || gl?.ready != true) return
        try {
            val speed = awake.speed
            val pause = 1_000_000_000L / renderer.framesPerSecond(speed, moving).coerceAtLeast(1)
            if (last != 0L && now - last < pause - 2_000_000L) return schedule()
            val seconds = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceAtMost(.1f)
            last = now
            awake.advance(seconds)
            moving = renderer.advance(seconds, speed)
            paint()
            if (moving || awake.speed > 0f) schedule() else { last = 0L; onAwake(false) }
            if (!moving && resting && !visible) rest()
            failures = 0
        } catch (error: Throwable) {
            Log.w(TAG, "frame", error)
            if (++failures < 3) schedule()
        }
    }

    private fun paint() {
        val renderer = renderer ?: return
        val gl = gl?.takeIf { it.ready } ?: return
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        renderer.draw()
        gl.swap()
    }

    private companion object {
        const val TAG = "HyperGoAlive"
        const val REST_MS = 3000L
    }
}
