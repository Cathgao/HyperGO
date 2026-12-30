package com.eggfine.hypergo.alive.scene

import android.content.Context
import android.opengl.GLES30.*
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.Ease
import com.eggfine.hypergo.alive.Motion
import com.eggfine.hypergo.alive.Pull
import com.eggfine.hypergo.alive.Track
import com.eggfine.hypergo.alive.gl.GlMesh
import com.eggfine.hypergo.alive.gl.Shapes
import org.json.JSONArray
import org.json.JSONObject

/** Draws one wallpaper. Every call arrives on the render thread with the GL context in place. */
internal abstract class AliveRenderer {
    protected var width = 1
        private set
    protected var height = 1
        private set
    protected val screen: GlMesh by lazy { Shapes.screen().mesh() }

    /** How long the picture keeps moving after the phone changes its state. */
    open fun awakeSeconds(scene: AliveScene): Float = 10f

    /** Whether nothing moves in [scene] once the way there is over. What still changes it asks for with [redraw]. */
    open fun still(scene: AliveScene): Boolean = false

    /** Whether it keeps moving for as long as the lock screen is asked if it is still there, which is all the time. */
    open val neverRestsOnLock: Boolean get() = true

    /** How long the picture takes to come to rest. */
    open val slowDown: Float get() = 3f

    open fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    abstract fun show(scene: AliveScene, dark: Boolean, animate: Boolean)

    /** [speed] falls from 1 to 0 when the picture comes to rest. Returns true while a transition runs. */
    abstract fun advance(seconds: Float, speed: Float): Boolean

    abstract fun draw()

    open fun framesPerSecond(speed: Float, moving: Boolean): Int = 60

    /** Asks for a new picture although nothing moves. Set by the stage. */
    var redraw: () -> Unit = {}

    /** How far the phone is turned sideways and upright: the share of gravity along each side, -1 to 1. */
    open fun tilt(x: Float, y: Float) = Unit

    /** Whether music is playing. */
    open fun playing(playing: Boolean) = Unit

    /**
     * A finger pulls the notification shade over the home screen: [share] is 0 for the home screen and 1 for the lock
     * screen. Returns false where the picture does not follow it, but changes as usual once the shade is half open.
     */
    open fun pull(share: Float): Boolean = false

    /** The finger let go, and the shade opens or closes by itself. */
    open fun letGo(open: Boolean) = Unit

    /** Moves the photo of the lock screen and the one of the home screen while a finger drags it, each 0 to 1. */
    open fun place(lock: Float, home: Float) = Unit

    /** Called when the wallpaper becomes visible or hidden. */
    open fun visible(visible: Boolean) = Unit

    /** Frees what does not belong to the GL context, for when the context is already gone. */
    open fun release() = Unit

    open fun delete() {
        release()
        screen.delete()
    }
}

/** A wallpaper whose scenes are plain lists of numbers: three for the day and three for the night. */
internal abstract class SceneRenderer(private var scenes: List<FloatArray>) : AliveRenderer() {
    protected val motion = Motion(scenes[0])
    protected val v: FloatArray get() = motion.now
    private var scene: AliveScene? = null
    private var dark = false
    private val pull = Pull()
    private var pulledFrom = scenes[0]
    private var pulledTo = scenes[0]

    /** Whether a finger on the notification shade moves the picture. Then these values follow it evenly, and the others along their curves. */
    protected open val evenly: IntRange? get() = null

    private fun numbers(scene: AliveScene) = scenes[scene.ordinal + if (dark) 3 else 0]

    final override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        val before = this.scene
        // The finger decides how the picture looks.
        if (pull.active && animate && dark == this.dark && scene != AliveScene.AOD) {
            this.scene = scene
            return
        }
        pull.stop()
        this.scene = scene
        this.dark = dark
        val target = numbers(scene)
        if (!animate || before == null) motion.jump(target)
        else motion.animate(target, tracks(before, scene))
    }

    final override fun pull(share: Float): Boolean {
        val even = evenly ?: return false
        val scene = scene
        if (scene == null || scene == AliveScene.AOD) return false
        if (!pull.active) {
            // It may still be on its way somewhere, and starts from there.
            val here = motion.now.copyOf()
            pulledFrom = if (scene == AliveScene.UNLOCKED) here else numbers(AliveScene.UNLOCKED)
            pulledTo = if (scene == AliveScene.UNLOCKED) numbers(AliveScene.KEYGUARD) else here
        }
        pull.at(share)
        follow(even)
        return true
    }

    final override fun letGo(open: Boolean) = pull.letGo(open)

    private fun follow(even: IntRange) {
        val moves = tracks(AliveScene.UNLOCKED, AliveScene.KEYGUARD)
            .map { if (it.range.first in even) Track(it.range, it.duration, Ease.Linear) else it }
        motion.place(pulledFrom, pulledTo, moves, pull.share)
    }

    /** Moves the numbers on, and says whether they still change. */
    protected fun step(seconds: Float): Boolean {
        val even = evenly
        if (even == null || !pull.active) return motion.advance(seconds)
        if (!pull.advance(seconds)) return false
        follow(even)
        if (!pull.active) {
            val open = pull.share > .5f
            val here = if (open) AliveScene.KEYGUARD else AliveScene.UNLOCKED
            scene = here
            // The way may have begun somewhere between two scenes.
            motion.animate(numbers(here), tracks(if (open) AliveScene.UNLOCKED else AliveScene.KEYGUARD, here))
        }
        return true
    }

    /** The same wallpaper with other numbers, at once. */
    fun take(scenes: List<FloatArray>) {
        this.scenes = scenes
        pull.stop()
        scene?.let { motion.jump(scenes[it.ordinal + if (dark) 3 else 0]) }
    }

    protected abstract fun tracks(from: AliveScene, to: AliveScene): List<Track>
}

/** The numbers behind the scenes, see `assets/alive/scenes.json`. */
internal class SceneBook(text: String) {
    private val book = JSONObject(text)

    fun scenes(series: String, variant: Int): List<FloatArray> {
        val lists = book.getJSONObject(series).getJSONArray(variant.toString())
        return List(lists.length()) { lists.getJSONArray(it).floats() }
    }

    /** Every flavour looks like the second one at night. */
    fun bubble(variant: Int): List<FloatArray> = scenes("bubble", variant) + scenes("bubble", 2)

    private fun JSONArray.floats() = FloatArray(length()) { getDouble(it).toFloat() }

    companion object {
        @Volatile
        private var loaded: SceneBook? = null

        fun of(context: Context): SceneBook = loaded ?: SceneBook(
            context.assets.open("alive/scenes.json").bufferedReader().use { it.readText() }
        ).also { loaded = it }
    }
}

internal inline fun blending(block: () -> Unit) {
    glEnable(GL_BLEND)
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
    block()
    glDisable(GL_BLEND)
}

internal inline fun culling(block: () -> Unit) {
    glEnable(GL_CULL_FACE)
    block()
    glDisable(GL_CULL_FACE)
}

internal inline fun solidly(block: () -> Unit) {
    glEnable(GL_DEPTH_TEST)
    block()
    glDisable(GL_DEPTH_TEST)
}
