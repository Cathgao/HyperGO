package com.eggfine.hypergo.ui.tribute

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.eggfine.hypergo.alive.AliveCatalog
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** What the story does to the wallpaper. */
internal interface Backdrop {
    fun scene(scene: AliveScene, animate: Boolean = true)
    suspend fun change(age: Age)
}

/** Alive where there was Alive. The generations before it had pictures, and those only fade. */
internal class AliveBackdrop(private val stage: AliveStage, private val scope: CoroutineScope, private val paint: suspend (Era) -> Stills?) : Backdrop {
    var stills by mutableStateOf<Stills?>(null)
        private set

    /** From the lock screen to the home screen. */
    val home = Animatable(0f)
    val light = Animatable(0f)
    /** A picture comes a little closer when its generation opens. */
    val near = Animatable(1f)
    private var awake = false

    fun awake(on: Boolean) {
        awake = on
        stage.visible(on && stills == null)
    }

    override fun scene(scene: AliveScene, animate: Boolean) {
        if (stills == null) return stage.show(scene, animate)
        val lit = if (scene == AliveScene.AOD) 0f else 1f
        val open = if (scene == AliveScene.UNLOCKED) 1f else 0f
        scope.launch { if (animate) light.animateTo(lit, tween(900, easing = Even)) else light.snapTo(lit) }
        scope.launch { if (animate && light.value > 0f) home.animateTo(open, tween(800, easing = Even)) else home.snapTo(open) }
    }

    override suspend fun change(age: Age) {
        light.snapTo(0f)
        home.snapTo(0f)
        if (age.wallpaper == null) {
            stage.visible(false)
            stills = paint(age.era)
            scope.launch { near.snapTo(1.16f); near.animateTo(1f, tween(3400, easing = Arrive)) }
            return
        }
        stills = null
        stage.visible(awake)
        stage.select(AliveCatalog.find(age.wallpaper))
        stage.show(AliveScene.AOD, false)
        // Until its first picture is there, the screen stays dark.
        withTimeoutOrNull(1500) { suspendCancellableCoroutine { done -> stage.ready { done.resume(Unit) } } }
    }
}

/** Turns the generations into one long movement. Everything that is drawn reads its state from here. */
internal class AgeShow(
    private val scope: CoroutineScope, private val backdrop: Backdrop, private val sound: (Tone) -> Unit, private val feel: (Feel) -> Unit
) {
    var cue by mutableStateOf<Cue>(Cue.Dot)
        private set

    /** 0 while the picture fills the screen, 1 when it has become the small phone. */
    val phone = Animatable(0f)
    val veil = Animatable(1f)
    /** The name of the generation, first large and alone, then small under its numeral. */
    val mark = Animatable(0f)
    val rise = Animatable(0f)
    val content = Animatable(0f)
    val dot = Animatable(0f)
    val press = Animatable(0f)
    /** Which generation the numeral shows. In between while they run back. */
    val count = Animatable(0f)
    /** The colours that flow over the picture while they run back. */
    val flow = Animatable(0f)
    val words = Animatable(0f)
    val last = Animatable(0f)

    private class Play(val trick: Trick, val job: Job)

    private var play by mutableStateOf<Play?>(null)
    val trick get() = play?.trick
    val hand = Hand { play?.trick }
    private var showing: Job? = null

    var width = 375f
    var height = 817f
    var icons: Map<String, androidx.compose.ui.graphics.ImageBitmap> = emptyMap()
    var texts: Map<Int, String> = emptyMap()
    /** The ideas behind the generations, in the user's language. */
    var captions: Map<Int, String> = emptyMap()

    private var touching by mutableStateOf(false)
    /** Counts the touches of the user on what can be tried out. */
    private var touches by mutableLongStateOf(0L)

    /** Whether light things would get lost on the whole picture. */
    val dark by derivedStateOf { (cue as? Cue.Open)?.let { AGES[it.age].era.dark } == true && veil.value < .5f }

    val hint by derivedStateOf { cue == Cue.Rest || cue == Cue.Dot }

    /** Counts every step. Somebody may leave a generation and be back before anything noticed. */
    private var turn by mutableLongStateOf(0L)

    fun go(to: Cue) { cue = to; turn++ }
    fun next() { if (cue != Cue.Back) go(cue.next()) }
    fun previous() = go(cue.previous())

    // ---- The user's finger ----

    fun down(x: Float, y: Float): Boolean {
        when (val now = cue) {
            Cue.Dot, Cue.Rest -> { feel(Feel.TAP); scope.launch { press.animateTo(1f, tween(120)); press.animateTo(0f, tween(420)) }; go(Cue.Open(0)); return false }
            is Cue.Open -> { if (mark.value > .6f) go(now.next()); return false }
            Cue.Back -> return false
            is Cue.Try -> Unit
        }
        if (content.value < .5f) return false
        // A finger takes over from the blue one, and gets everything as it was at the start.
        if (showing?.isActive == true) {
            showing?.cancel()
            scope.launch { hand.hide() }
            renew((cue as Cue.Try))
        }
        touching = true
        touches++
        trick?.down(x, y)
        return true
    }

    fun move(x: Float, y: Float) { if (touching) trick?.move(x, y) }
    fun up(x: Float, y: Float) { if (touching) { touching = false; trick?.up(x, y) } }
    fun pinch(by: Float) { if (touching) trick?.pinch(by) }
    fun release() { if (touching) { touching = false; trick?.release() } }

    // ---- The story ----

    suspend fun run() {
        while (true) {
            val now = cue
            val count = turn
            // Any step ends this one at once.
            coroutineScope {
                val act = launch { act(now) }
                snapshotFlow { turn }.first { it != count }
                act.cancel()
            }
        }
    }

    private suspend fun act(now: Cue) = when (now) {
        Cue.Dot -> dark()
        is Cue.Open -> open(now)
        is Cue.Try -> tryOut(now)
        Cue.Back -> back()
        Cue.Rest -> rest()
    }

    private suspend fun dark() {
        veil.snapTo(1f)
        dot.animateTo(1f, tween(900, 300, Even))
        delay(4200)
        press.animateTo(1f, tween(220, easing = Even))
        scope.launch { press.animateTo(0f, tween(420, easing = Even)) }
        go(Cue.Open(0))
    }

    private suspend fun open(now: Cue.Open) = coroutineScope {
        val age = AGES[now.age]
        // The first name and the last one get the whole of the opening film.
        val whole = now.age == 0 || age.name == "Flyme AIOS 2"
        launch { hand.hide() }
        launch { words.animateTo(0f, tween(260, easing = Even)) }
        launch { last.animateTo(0f, tween(260, easing = Even)) }
        launch { flow.animateTo(0f, tween(260, easing = Even)) }
        launch { mark.animateTo(0f, tween(180, easing = Even)) }
        launch { content.animateTo(0f, tween(220, easing = Even)) }
        if (veil.value < 1f) {
            // The picture grows out of the phone while its light draws together.
            backdrop.scene(AliveScene.AOD)
            launch { phone.animateTo(0f, tween(620, easing = Arrive)) }
            veil.animateTo(1f, tween(520, 160, Even))
        } else phone.snapTo(0f)
        play?.job?.cancel()
        play = null
        backdrop.change(age)
        sound(age.tone)
        launch { dot.animateTo(0f, tween(500, easing = Even)) }
        mark.snapTo(0f)
        count.snapTo(now.age.toFloat())
        rise.snapTo(if (whole || age.mark == null) 0f else 1f)
        launch { veil.animateTo(0f, tween(700, easing = Even)) }
        delay(120)
        // From the first arc to the ball, and through its glowing edge into its colours when the numeral comes.
        backdrop.scene(AliveScene.KEYGUARD)
        feel(Feel.TICK)
        delay(900)
        if (whole) {
            mark.animateTo(1f, tween(620, easing = Even))
            delay(700)
            backdrop.scene(AliveScene.UNLOCKED)
            rise.animateTo(1f, tween(900, easing = Glide))
        } else {
            backdrop.scene(AliveScene.UNLOCKED)
            mark.animateTo(1f, tween(620, easing = Even))
        }
        delay(if (whole) 1300 else 1500)
        go(now.next())
    }

    private suspend fun tryOut(now: Cue.Try) = coroutineScope {
        launch { hand.hide() }
        launch { mark.animateTo(0f, tween(220, easing = Even)) }
        if (content.value > 0f) content.animateTo(0f, tween(180, easing = Even))
        // A jump may come from the middle of an opening.
        launch { dot.animateTo(0f, tween(200)) }
        renew(now)
        launch { veil.animateTo(0f, tween(260, easing = Even)) }
        launch { phone.animateTo(1f, tween(680, easing = Arrive)) }
        delay(if (phone.value < .5f) 260 else 0)
        content.animateTo(1f, tween(320, easing = Even))
        var first = true
        var before = touches
        while (trick?.done != true) {
            val quiet = if (first) 1100L else 3600L
            val touched = withTimeoutOrNull(quiet) { snapshotFlow { touches != before || touching || trick?.done == true }.first { it } } == true
            if (touched) {
                snapshotFlow { touching }.first { !it }
                before = touches
                first = false
                // Leaves time to see what became of it.
                withTimeoutOrNull(900) { snapshotFlow { trick?.done == true }.first { it } }
                continue
            }
            if (!first) renew(now)
            val shown = scope.launch { trick?.show(hand) }
            showing = shown
            try {
                shown.join()
                withTimeoutOrNull(2600) { snapshotFlow { trick?.done == true || touches != before }.first { it } }
            } finally {
                shown.cancel()
            }
            first = false
        }
        delay(if (touches > 0 && before == touches) 1700 else 1400)
        // Somebody who still plays with it is left alone.
        while (touching) { snapshotFlow { touching }.first { !it }; delay(1600) }
        go(now.next())
    }

    private fun renew(now: Cue.Try) {
        play?.job?.cancel()
        val job = Job(scope.coroutineContext.job)
        val own = CoroutineScope(scope.coroutineContext + job)
        val craft = Craft(width, height, own, icons, texts, AGES[now.age].era, { backdrop.scene(it) }, {
            if (it == Feel.TAP) sound(Tone.TOUCH)
            feel(it)
        }, sound)
        val trick = AGES[now.age].asks[now.step].make(craft)
        play = Play(trick, job)
        backdrop.scene(trick.scene)
    }

    /** Numbers and colours run back through the generations until there is only the dot. */
    private suspend fun back() = coroutineScope {
        launch { hand.hide() }
        launch { content.animateTo(0f, tween(220, easing = Even)) }
        backdrop.scene(AliveScene.UNLOCKED)
        // The last ringtone plays on until the sentence is finished.
        count.snapTo(AGES.lastIndex.toFloat())
        rise.snapTo(1f)
        launch { flow.animateTo(1f, tween(700, easing = Even)) }
        phone.animateTo(0f, tween(680, easing = Arrive))
        play?.job?.cancel()
        play = null
        mark.animateTo(1f, tween(420, easing = Even))
        launch { words.animateTo(1f, tween(900, 500, Even)) }
        delay(500)
        var shown = AGES.lastIndex
        count.animateTo(0f, tween(5200, easing = CubicBezierEasing(.45f, 0f, .25f, 1f))) {
            val now = value.roundToInt()
            if (now != shown) { shown = now; feel(Feel.TICK); sound(Tone.WHEEL) }
        }
        delay(700)
        launch { mark.animateTo(0f, tween(700, easing = Even)) }
        launch { words.animateTo(0f, tween(700, 300, Even)) }
        veil.animateTo(1f, tween(1300, easing = Even))
        flow.snapTo(0f)
        backdrop.scene(AliveScene.AOD, false)
        go(Cue.Rest)
    }

    private suspend fun rest() = coroutineScope {
        veil.snapTo(1f)
        mark.snapTo(0f)
        words.snapTo(0f)
        launch { dot.animateTo(1f, tween(900, easing = Even)) }
        delay(500)
        feel(Feel.PRESS)
        sound(Tone.PIANO)
        last.animateTo(1f, tween(1500, easing = Even))
    }

    private companion object {
        val Glide = CubicBezierEasing(.4f, 0f, .2f, 1f)
    }
}
