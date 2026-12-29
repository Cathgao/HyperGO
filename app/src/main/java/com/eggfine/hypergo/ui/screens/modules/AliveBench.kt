package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import androidx.compose.runtime.*
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoFiles
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.Renderers
import com.eggfine.hypergo.alive.scene.WordBook
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.alive.scene.WordStyle
import kotlin.math.abs

/** Steps that can be taken back. */
private const val STEPS = 60

/** The design in the workshop with its history, and what of it is being looked at. */
@Stable
internal class Bench(
    private val context: Context, private val state: MutableState<AliveDesign?>, scene: MutableState<AliveScene>, night: MutableState<Boolean>,
    private val past: MutableList<AliveDesign>, start: AliveDesign
) {
    val design: AliveDesign get() = state.value!!
    var scene by scene
    var night by night
    val series = start.series
    private var held by mutableStateOf<AliveDesign?>(null)

    /** The design without what a finger is doing to it right now. */
    val calm: AliveDesign get() = held ?: design

    /** Changes when the colours change other than by the bars. */
    var tick by mutableIntStateOf(0)
        private set

    val base: List<FloatArray>? = if (AliveKnobs.hasScenes(series)) Renderers.scenes(context, AliveCatalog.find(start.base)) else null
    val now: List<FloatArray>? by derivedStateOf { base?.let { AliveKnobs.scenes(design, it) } }
    val canUndo: Boolean get() = past.isNotEmpty()

    /** On the way, as while a finger moves. [settle] makes one step of it. */
    fun live(next: AliveDesign) {
        if (held == null) held = design
        state.value = next
    }

    fun settle() {
        held?.let { if (it != design) { past += it; if (past.size > STEPS) past.removeAt(0) } }
        held = null
    }

    fun change(next: AliveDesign) {
        live(next)
        settle()
        tick++
    }

    fun undo() {
        if (past.isEmpty()) return
        state.value = past.removeAt(past.lastIndex)
        tick++
    }

    // Numbers

    fun usual(knob: NumberKnob): Float = when {
        knob.key == AliveKnobs.BANDS -> AliveKnobs.musicLook(null, AliveCatalog.find(design.base).variant).bands.toFloat()
        knob.perScreen && base != null -> knob.read(base[place(scene, night)])
        else -> knob.usual
    }

    fun number(knob: NumberKnob): Float = design.numbers[knob.slot(scene)] ?: usual(knob)
    fun number(key: String): Float = number(AliveKnobs.number(series, key))

    /** With [near], a value that would read the same as the usual one is the usual one. */
    fun set(knob: NumberKnob, value: Float, near: Boolean = true) {
        val slot = knob.slot(scene)
        val next = value.coerceIn(knob.range(scene))
        live(design.copy(numbers = if (near && abs(next - usual(knob)) < .0051f) design.numbers - slot else design.numbers + (slot to next)))
    }

    /** Follows a finger, which moves by less than a slider would show. */
    fun move(key: String, by: Float) = AliveKnobs.number(series, key).let { set(it, number(it) + by, near = false) }

    /** Several at once, as one step. */
    fun choose(vararg numbers: Pair<String, Number>, color: Pair<String, Int>? = null) = change(design.copy(
        numbers = design.numbers + numbers.map { (key, value) -> key to value.toFloat() },
        colors = if (color == null || color.first in design.colors) design.colors else design.colors + color
    ))

    fun write(vararg texts: Pair<String, String?>) = change(design.copy(
        texts = texts.fold(design.texts) { all, (key, text) -> if (text == null) all - key else all + (key to text) }
    ))

    // Colours

    private fun place(scene: AliveScene, night: Boolean) = scene.ordinal + if (night) 3 else 0

    /** The colour that would be changed now, as it is where it belongs. */
    fun color(knob: ColorKnob): Int {
        val late = night && design.ownNight
        return when {
            series == AliveSeries.WORD -> words(late).colorOf(knob.key)
            series == AliveSeries.PHOTO -> design.colors[knob.key] ?: photoColor(knob.key)
            now == null -> design.colors[knob.key] ?: 0x808080
            else -> AliveKnobs.colorAt(now!![place(if (design.ownScreens) scene else AliveScene.KEYGUARD, late)], knob.main)
        }
    }

    fun paint(knob: ColorKnob, color: Int) = live(design.copy(colors = design.colors + (design.slot(knob.key, scene, night) to color), shuffle = false))

    fun isPainted(knob: ColorKnob) = series != AliveSeries.MUSIC && design.slot(knob.key, scene, night) in design.colors

    fun forget(knob: ColorKnob) = change(design.copy(colors = design.colors - design.slot(knob.key, scene, night)))

    /** Backgrounds stay black on the always-on display. */
    fun colors(keys: List<String>): List<ColorKnob> = AliveKnobs.colors(series).filter { it.key in keys && (it.asleep > 0f || !design.ownScreens || scene != AliveScene.AOD) }

    /** Goes to a screen where there is something to see of [ball]. */
    fun lookAt(ball: Int) {
        val opacity = AliveKnobs.number(series, AliveKnobs.ofBall(ball, AliveKnobs.OPACITY))
        if (number(opacity) > 0f) return
        val before = scene
        scene = listOf(AliveScene.UNLOCKED, AliveScene.KEYGUARD).firstOrNull { scene = it; number(opacity) > 0f } ?: before
    }

    fun lookAt(knob: ColorKnob) {
        when {
            // The text is only seen on the always-on display, and the strokes everywhere else.
            series == AliveSeries.WORD -> if (knob.key.startsWith("ink")) scene = AliveScene.AOD else if (scene == AliveScene.AOD) scene = AliveScene.KEYGUARD
            design.ownScreens || series == AliveSeries.PHOTO -> Unit
            knob.asleep == 0f && scene == AliveScene.AOD -> scene = AliveScene.KEYGUARD
            series == AliveSeries.BUBBLE && knob.key.startsWith("ball") -> lookAt(knob.key[4].digitToInt())
        }
    }

    // Photo

    /** What the effects are, in any case with the files that are there. */
    val photo: PhotoSetup? by derivedStateOf { if (series == AliveSeries.PHOTO) PhotoSetup.of(context, design) else null }
    val photoFiles: PhotoFiles? by derivedStateOf { photo?.files }

    /** The three colours of the photo that the home screen shows. Set once they are known. */
    var photoColors by mutableStateOf<IntArray?>(null)

    /** Whether the home screen shows a photo of its own. */
    val ownHome: Boolean get() = PhotoSetup.HOME_PHOTO in design.texts

    /** The new photo goes to the screen that is shown, and starts in its middle. */
    fun placePhoto(token: String, home: Boolean = ownHome && scene == AliveScene.UNLOCKED) {
        change(design.copy(
            texts = design.texts + ((if (home) PhotoSetup.HOME_PHOTO else PhotoSetup.PHOTO) to token),
            numbers = design.numbers - if (home) PhotoSetup.HOME_SHIFT else PhotoSetup.SHIFT
        ))
    }

    private fun photoColor(key: String): Int = photoColors?.get(if (key.startsWith("play")) key.last().digitToInt() - 1 else 0) ?: 0x808080

    // Words

    private val styles by lazy { WordBook.of(context).styles }
    private fun words(late: Boolean): WordStyle = styles[number(WordSetup.STYLE).toInt().coerceIn(styles.indices)].with(design, late)

    /** Whether the strokes are chosen and not here yet. */
    fun needsStrokes() = design.texts[WordSetup.FONT] == WordFont.ORIGINAL && !OriginalFiles.hasStrokes(context)
}
