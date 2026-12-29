package com.eggfine.hypergo.alive.scene

import android.content.Context
import android.opengl.GLES30.*
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.Motion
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

    final override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        val target = scenes[scene.ordinal + if (dark) 3 else 0]
        val before = this.scene
        this.scene = scene
        this.dark = dark
        if (!animate || before == null) motion.jump(target)
        else motion.animate(target, tracks(before, scene))
    }

    /** The same wallpaper with other numbers, at once. */
    fun take(scenes: List<FloatArray>) {
        this.scenes = scenes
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
