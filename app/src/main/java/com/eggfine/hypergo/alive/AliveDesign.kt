package com.eggfine.hypergo.alive

import androidx.compose.runtime.Immutable
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import java.util.UUID
import kotlin.math.roundToInt

/**
 * A wallpaper the user made. It starts from one of the catalogue, its [base], and only what is different is stored.
 *
 * Colours are picked as they look on the lock screen by day. The other screens and the night take them over as much
 * darker or lighter as the original is there, unless they have their own. See [AliveKnobs] for the names.
 */
@Immutable
data class AliveDesign(
    val id: String,
    val name: String,
    val base: String,
    val colors: Map<String, Int> = emptyMap(),
    val numbers: Map<String, Float> = emptyMap(),
    /** The words of a text wallpaper, and the names of its files. */
    val texts: Map<String, String> = emptyMap(),
    /** Whether each screen has colours of its own, and whether the night does. */
    val ownScreens: Boolean = false,
    val ownNight: Boolean = false,
    /** Only for music: other colours every time it starts to play. */
    val shuffle: Boolean = false
) {
    val series: AliveSeries get() = AliveCatalog.find(base).series

    fun wallpaper(): AliveWallpaper = AliveCatalog.find(base).copy(own = this)

    /** Where a colour goes that is picked while [scene] is shown. */
    fun slot(knob: String, scene: AliveScene, night: Boolean): String = slot(knob, scene.takeIf { ownScreens }, night && ownNight)

    /** The colour for [knob] and the place where it was picked, the closest one first. */
    internal fun pick(knob: String, scene: AliveScene, night: Boolean): Pick? {
        for (n in if (night && ownNight) NIGHT_FIRST else DAY) for (s in if (ownScreens) listOf(scene, null) else listOf(null)) {
            colors[slot(knob, s, n)]?.let { return Pick(it, s ?: AliveScene.KEYGUARD, n) }
        }
        return null
    }

    internal class Pick(val color: Int, val scene: AliveScene, val night: Boolean)

    companion object {
        /** How many the user can make. A backup may bring more, and none is lost for that. */
        const val MAX_COUNT = 24
        const val MAX_STORED = 96
        const val PASSED_ON = "own_0"
        const val MAX_NAME_LENGTH = 24
        private val DAY = listOf(false)
        private val NIGHT_FIRST = listOf(true, false)

        fun slot(knob: String, scene: AliveScene?, night: Boolean): String =
            knob + (if (scene == null) "" else "." + scene.name.lowercase()) + if (night) ".night" else ""

        fun newId(): String = "own_" + UUID.randomUUID().toString().take(8)

        fun cleanName(name: String): String = name.filterNot { it.isISOControl() }.trim().take(MAX_NAME_LENGTH).trim()

        /** [name] with the next number that is still free. */
        fun freeName(name: String, taken: Collection<String>): String {
            val plain = name.replace(Regex(" \\d+$"), "")
            return generateSequence(2) { it + 1 }.map { n -> "${plain.take(MAX_NAME_LENGTH - "$n".length - 1).trim()} $n" }.first { it !in taken }
        }
    }
}

/** What of a design can be passed on: the photos and fonts stay here. */
internal fun AliveDesign.forOthers(): AliveDesign = copy(
    id = AliveDesign.PASSED_ON,
    // Nobody sees more than this.
    numbers = numbers.mapValues { (it.value * 1000f).roundToInt() / 1000f },
    texts = texts - PhotoSetup.PHOTO - PhotoSetup.HOME_PHOTO - (if (WordFont.isKnown(texts[WordSetup.FONT].orEmpty())) emptySet() else setOf(WordSetup.FONT, WordSetup.FONT_NAME))
)

/** Whether [forOthers] leaves something out. */
internal val AliveDesign.hasFiles: Boolean get() = forOthers().texts != texts

/** Stores designs as plain lines. What is unknown or out of range is left out. */
internal object AliveDesignText {
    fun write(designs: List<AliveDesign>): String = designs.joinToString("\n\n", transform = ::write)

    fun write(design: AliveDesign): String = buildList {
        add("design ${design.id} ${design.base}")
        add("name ${design.name}")
        if (design.ownScreens) add("screens")
        if (design.ownNight) add("night")
        if (design.shuffle) add("shuffle")
        design.colors.forEach { (key, color) -> add("color $key " + "%06X".format(null, color and 0xffffff)) }
        design.numbers.forEach { (key, number) -> add("number $key $number") }
        design.texts.forEach { (key, text) -> add("text $key " + text.replace("\\", "\\\\").replace("\n", "\\n")) }
    }.joinToString("\n")

    fun read(text: String): List<AliveDesign> =
        text.split("\n\n").mapNotNull(::readOne).distinctBy { it.id }.take(AliveDesign.MAX_STORED)

    fun readOne(text: String): AliveDesign? {
        var id = ""
        var base = ""
        var name = ""
        val flags = HashSet<String>()
        val colors = LinkedHashMap<String, Int>()
        val numbers = LinkedHashMap<String, Float>()
        val texts = LinkedHashMap<String, String>()
        for (line in text.lines()) {
            val parts = line.trim().split(' ')
            when (parts[0]) {
                "design" -> if (parts.size == 3) { id = parts[1]; base = parts[2] }
                "name" -> name = AliveDesign.cleanName(line.trim().removePrefix("name"))
                "color" -> if (parts.size == 3 && parts[2].length == 6) parts[2].toIntOrNull(16)?.let { colors[parts[1]] = it }
                "number" -> if (parts.size == 3) parts[2].toFloatOrNull()?.let { numbers[parts[1]] = it }
                "text" -> if (parts.size > 2) texts[parts[1]] = unfold(line.trim().substringAfter(parts[1] + " "))
                else -> flags += parts[0]
            }
        }
        if (!id.startsWith("own_") || AliveCatalog.all.none { it.id == base }) return null
        return AliveKnobs.clean(AliveDesign(id, name, base, colors, numbers, texts, "screens" in flags, "night" in flags, "shuffle" in flags))
    }

    /** A line may not end inside a text, so its breaks are written as two characters. */
    private fun unfold(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val next = text.getOrNull(i + 1)
            if (text[i] == '\\' && next != null) { append(if (next == 'n') '\n' else next); i += 2 } else append(text[i++])
        }
    }
}
