package com.eggfine.hypergo.alive.scene

import android.os.SystemClock
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.gl.GlProgram
import com.eggfine.hypergo.alive.gl.Shaders
import java.io.File
import kotlin.math.min

/**
 * A flower that lights up on the lock screen and goes on opening on the home screen. The film starts
 * in the dark, rests at [REST] while the phone is locked, and only runs to its end after the phone
 * has been locked for a moment.
 */
internal class FilmRenderer(file: File) : AliveRenderer() {
    private val program = GlProgram(Shaders.SCREEN_VERTEX, Shaders.FILM)
    private val film = Film(file) { redraw() }
    private var scene = AliveScene.UNLOCKED
    private var lockedSince = 0L
    private var stopAt = REST

    override fun framesPerSecond(speed: Float, moving: Boolean) = 90

    override fun awakeSeconds(scene: AliveScene) = .5f

    /** Every picture of the film announces itself. */
    override fun still(scene: AliveScene) = true

    override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        val last = this.scene
        this.scene = scene
        val now = SystemClock.elapsedRealtime()
        when {
            scene == AliveScene.AOD -> film.rest(0L)
            !animate -> { lockedSince = now; film.rest(REST) }
            scene == AliveScene.KEYGUARD -> {
                lockedSince = now
                stopAt = REST
                if (last != AliveScene.KEYGUARD) film.startFrom(0L)
            }
            last == AliveScene.KEYGUARD -> {
                stopAt = if (now - lockedSince >= 3000L) Long.MAX_VALUE else REST
                film.run { if (it.currentPosition < stopAt) it.start() }
            }
            last == AliveScene.AOD -> { stopAt = REST; film.run { it.start() } }
        }
    }

    override fun visible(visible: Boolean) {
        if (!film.ready || film.finished) return
        if (!visible) film.pause() else if (scene != AliveScene.AOD && film.position < stopAt) film.run { it.start() }
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        if (!film.playing) return false
        if (film.position < stopAt) return true
        if (film.late) film.rest(stopAt) else film.pause()
        return film.playing
    }

    override fun draw() {
        film.update()
        val here = width.toFloat() / height
        program.use()
        program.texture("uFilm", film.picture)
        program.matrix("uMatrix", film.matrix)
        program.set("uPart", min(1f, here / film.aspect), min(1f, film.aspect / here))
        program.set("uLight", if (film.drawn) 1f else 0f)
        screen.draw()
    }

    override fun release() = film.release()

    override fun delete() {
        film.picture.delete()
        program.delete()
        super.delete()
    }

    private companion object {
        const val REST = 3756L
    }
}
