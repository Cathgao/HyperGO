package com.eggfine.hypergo.alive.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30.*
import androidx.core.graphics.createBitmap
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.MusicColors.rgb
import com.eggfine.hypergo.alive.gl.*
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** How the words differ from the original, mostly as shares of it. [y] is where they stand on the always-on display. */
internal data class WordTune(
    val size: Float = 1f, val spacing: Float = 0f, val y: Float = .322f, val pieces: Float = 1f, val blur: Float = 1f, val lean: Float = 1f
)

/** What the words say and how they look. [late] has the colours of the night, unless they follow those of the day. */
internal class WordSetup(
    val text: String, val vertical: Boolean, val style: WordStyle, val set: WordSet, val seed: Int,
    val font: WordFont, val late: WordStyle? = null, val tune: WordTune = WordTune()
) {
    /** Whether a picture that is already there can turn into [other], as only colours differ. */
    fun fits(other: WordSetup) = text == other.text && vertical == other.vertical && set === other.set && seed == other.seed &&
        font.family == other.font.family && font.file == other.font.file && font.weight == other.font.weight &&
        style.blur.contentEquals(other.style.blur) && tune.copy(lean = 1f) == other.tune.copy(lean = 1f)

    companion object {
        const val TEXT = "word_text"
        const val FONT = "word_font"
        const val FONT_NAME = "word_font_name"
        const val WEIGHT = "word_weight"
        const val VERTICAL = "word_vertical"
        const val STYLE = "word_style"
        const val LAYOUT = "word_layout"
        const val DEFAULT_TEXT = "热爱无界"
        const val MAX_LENGTH = 16

        fun of(context: Context, design: AliveDesign? = null): WordSetup {
            val book = WordBook.of(context)
            if (design == null) return shared(context, book)
            fun number(key: String) = design.numbers[key] ?: AliveKnobs.number(AliveSeries.WORD, key).usual
            val style = book.styles[number(STYLE).toInt().coerceIn(book.styles.indices)]
            val seed = number(LAYOUT).toInt()
            return WordSetup(
                design.texts[TEXT] ?: DEFAULT_TEXT, number(VERTICAL) >= .5f, style.with(design, false), book.sets[seed.mod(book.sets.size)], seed,
                fontOf(context, design), if (design.ownNight) style.with(design, true) else null,
                WordTune(number(AliveKnobs.TEXT_SIZE), number(AliveKnobs.SPACING), number(AliveKnobs.TEXT_Y), number(AliveKnobs.PIECES), number(AliveKnobs.BLUR), number(AliveKnobs.LEAN))
            )
        }

        /** Without a choice, or without the file, the words are written with the font of the system. */
        fun fontOf(context: Context, design: AliveDesign): WordFont {
            val name = design.texts[FONT] ?: WordFont.SANS
            val weight = (design.numbers[WEIGHT] ?: 600f).toInt()
            return if (WordFont.isKnown(name)) WordFont(name, null, weight) else WordFont(WordFont.SANS, AliveFiles.font(context, name), weight)
        }

        private fun shared(context: Context, book: WordBook): WordSetup {
            val settings = AliveSettings.of(context)
            val layout = settings.int(LAYOUT)
            return WordSetup(
                settings.text(TEXT, DEFAULT_TEXT).ifBlank { DEFAULT_TEXT }, settings.int(VERTICAL, 1) == 1,
                book.styles[settings.int(STYLE).coerceIn(book.styles.indices)], book.sets[layout.mod(book.sets.size)], layout,
                WordFont(WordFont.ORIGINAL, null, 600)
            )
        }
    }
}

/** Colours of one style. Each cell has a colour at the top, one at the bottom and a blur. */
internal class WordStyle(
    val back: List<Int>, val text: List<Int>, val stops: FloatArray, val center: FloatArray?,
    val night: FloatArray, val from: IntArray, val to: IntArray, val blur: FloatArray
) {
    /** The colour that a knob of the workshop changes, as it is here. */
    fun colorOf(knob: String): Int = 0xffffff and when (knob) {
        "back1" -> back.first()
        "back2" -> back[back.size / 2]
        "back3" -> back.last()
        "ink1" -> text.first()
        "ink2" -> text.last()
        else -> from[LEADERS[knob.last().digitToInt() - 1]]
    }

    /**
     * With the colours of [design], which are three for the background, two for the text and three for the strokes. At
     * night they are darker, except for those that were picked for the night.
     */
    fun with(design: AliveDesign, night: Boolean): WordStyle {
        fun own(knob: String, late: Boolean) = design.colors[AliveDesign.slot(knob, null, late)]
        // Day and night turn into each other, so both have three colours as soon as one of them has a picked one.
        val ground = GROUND.any { own(it, false) != null || design.ownNight && own(it, true) != null }
        val day = painted(ground) { own(it, false) }
        return if (night) day.late().painted(ground) { own(it, true) } else day
    }

    private fun late(): WordStyle {
        fun strokes(colors: IntArray) = IntArray(colors.size) { colors[it] and 0xff000000.toInt() or nightOf(colors[it] and 0xffffff, 1) }
        return WordStyle(back.map { nightOf(it and 0xffffff, 0) }, text, stops, center, night, strokes(from), strokes(to), blur)
    }

    private fun painted(ground: Boolean, own: (String) -> Int?): WordStyle {
        fun now(knob: String) = own(knob) ?: colorOf(knob)
        fun strokes(colors: IntArray) = IntArray(colors.size) { cell ->
            val knob = "stroke${cell % 3 + 1}"
            val picked = own(knob)
            // How strong a colour is stays as it was, and so does how much lighter one end is.
            if (picked == null) colors[cell] else colors[cell] and 0xff000000.toInt() or AliveKnobs.adapt(picked, colorOf(knob), colors[cell] and 0xffffff)
        }
        return WordStyle(
            if (ground) GROUND.map(::now) else back,
            if (own("ink1") != null || own("ink2") != null) listOf(now("ink1"), now("ink2")) else text,
            if (ground) floatArrayOf(0f, if (back.size > 2) stops[back.size / 2] else .5f, 1f) else stops,
            center, night, strokes(from), strokes(to), blur
        )
    }

    /** How [color] looks at night. [kind] 0 is the background and 1 the strokes. */
    fun nightOf(color: Int, kind: Int): Int {
        val (h, s, l) = MusicColors.hsl(color)
        return MusicColors.rgb(h, (s * night[2 * kind]).coerceIn(0f, 1f), (l * night[2 * kind + 1]).coerceIn(0f, 1f))
    }

    private companion object {
        /** The strongest cell of each group of strokes. */
        val LEADERS = intArrayOf(6, 1, 2)
        val GROUND = listOf("back1", "back2", "back3")
    }
}

/** Where the parts go. In mirrored sets the colours of the left and right cells change places. */
internal class WordSet(val cells: List<WordCell>, val mirrored: Boolean)

/** The numbers behind the words, see `assets/alive/words.json`. */
internal class WordBook(text: String) {
    val styles: List<WordStyle>
    val sets: List<WordSet>

    init {
        val book = JSONObject(text)
        val list = book.getJSONArray("styles")
        styles = List(list.length()) { n ->
            val style = list.getJSONObject(n)
            fun colors(key: String) = style.getJSONArray(key).let { all -> List(all.length()) { all.getString(it).toInt(16) } }
            fun numbers(key: String) = style.optJSONArray(key)?.let { all -> FloatArray(all.length()) { all.getDouble(it).toFloat() } }
            val back = colors("back")
            val cells = style.getJSONArray("cells").let { all -> List(all.length()) { all.getString(it).split(' ') } }
            WordStyle(
                back, colors("text"), numbers("stops") ?: FloatArray(back.size) { it / (back.size - 1f) }, numbers("center"),
                numbers("night")!!, IntArray(cells.size) { cells[it][0].toLong(16).toInt() },
                IntArray(cells.size) { cells[it][1].toLong(16).toInt() }, FloatArray(cells.size) { cells[it][2].toFloat() }
            )
        }
        val layouts = book.getJSONArray("layouts")
        sets = List(layouts.length()) { n ->
            val points = layouts.getJSONObject(n).getJSONArray("points")
            val rules = layouts.getJSONObject(n).getJSONArray("cells")
            WordSet(List(points.length()) { cell ->
                val rule = rules.getJSONArray(cell)
                val all = points.getJSONArray(cell)
                WordCell(rule.getInt(0), rule.getDouble(1).toFloat(), rule.getInt(2), List(all.length()) {
                    floatArrayOf(all.getJSONArray(it).getDouble(0).toFloat(), all.getJSONArray(it).getDouble(1).toFloat())
                })
            }, n >= 4)
        }
    }

    companion object {
        @Volatile
        private var loaded: WordBook? = null

        fun of(context: Context): WordBook = loaded ?: WordBook(
            context.assets.open("alive/words.json").bufferedReader().use { it.readText() }
        ).also { loaded = it }
    }
}

/**
 * A short text on black. When the screen lights up, its strokes fly apart and settle as a picture;
 * unlocking brings the picture closer and softens it.
 */
internal class WordRenderer(context: Context, private var setup: WordSetup) : AliveRenderer() {
    private class Piece(val outline: WordOutline, val glyph: Int) {
        lateinit var spot: WordSpot
        var mask: GlTexture? = null
        /** Empty room around the shape in the mask, in text sizes. */
        var margin = 0f
        var homeX = 0f
        var homeY = 0f
        val x = Spring()
        val y = Spring()
        val size = Spring()
        val tiltX = Spring()
        val tiltY = Spring()
        var color = 9
    }

    private val style get() = setup.style
    private val back = GlProgram(Shaders.SCREEN_VERTEX, WordShaders.BACK)
    private val program = GlProgram(WordShaders.PIECE_VERTEX, WordShaders.PIECE_FRAGMENT)
    private val layer = GlProgram(Shaders.SCREEN_VERTEX, Shaders.LAYER)
    private val blur = Blur(screen)
    private var veil: GlTarget? = null

    private val pieces: List<Piece>
    private val advance: FloatArray
    private val space: FloatArray
    private val breaks: IntArray
    private lateinit var block: WordBlock
    private var blockLeft = 0f
    private var blockTop = 0f
    private var dp = 3f

    private var scene = AliveScene.AOD
    private val light = Spring()
    private val stroke = Spring()
    private val zoom = Spring(1f)
    private val body = Spring(1f)
    private val night = Spring()
    /** The text look of the parts that stay on the screen, and of the others. */
    private val near = Motion(floatArrayOf(1f))
    private val far = Motion(floatArrayOf(1f))

    private var zero: FloatArray? = null

    init {
        // A line break in the text counts for the character before it.
        val characters = ArrayList<String>()
        val rules = ArrayList<Int>()
        val gaps = HashSet<Int>()
        for (character in WordGlyphs.characters(setup.text.trim())) {
            when {
                character.any { it == '\n' } -> if (rules.isNotEmpty()) rules[rules.lastIndex] = 2
                character.isBlank() -> if (rules.isNotEmpty()) { rules[rules.lastIndex] = max(1, rules.last()); gaps += rules.lastIndex }
                else -> { characters += character; rules += if (WordGlyphs.breaksAnywhere(character)) 1 else 0 }
            }
        }
        val glyphs = WordGlyphs(context, setup.font).of(characters.take(WordSetup.MAX_LENGTH))
        val known = glyphs.indices.filter { glyphs[it].outlines.isNotEmpty() }
        advance = FloatArray(known.size) { glyphs[known[it]].advance }
        space = FloatArray(known.size) { if (known[it] in gaps) .3f else 0f }
        // A word that is followed by an ideograph may end there.
        breaks = IntArray(known.size) { n ->
            val i = known[n]
            if (rules[i] > 0 || i + 1 < characters.size && WordGlyphs.breaksAnywhere(characters[i + 1])) max(1, rules[i]) else 0
        }
        pieces = known.flatMapIndexed { n, i -> glyphs[i].outlines.map { Piece(it, n) } }
    }

    /** The same words in other colours, at once. */
    fun take(next: WordSetup): Boolean {
        if (!setup.fits(next)) return false
        setup = next
        return true
    }

    override fun awakeSeconds(scene: AliveScene) = .1f

    override fun still(scene: AliveScene) = true

    override fun framesPerSecond(speed: Float, moving: Boolean) = 120

    override fun resize(width: Int, height: Int) {
        val changed = width != this.width || height != this.height
        super.resize(width, height)
        if (!changed || pieces.isEmpty()) return
        veil?.delete()
        veil = null
        dp = min(width, height) / 360f
        val tune = setup.tune
        block = WordText.arrange(advance, space, breaks, setup.vertical, dp, tune.size, tune.spacing)
        blockLeft = (width - block.width) / 2f
        blockTop = height * tune.y - block.height / 2f
        // Large ones move away from the edge.
        if (tune != WordTune()) blockTop = blockTop.coerceIn(48f * dp, max(48f * dp, height - 48f * dp - block.height))
        val spots = WordScatter(width.toFloat(), height.toFloat(), dp, setup.set.cells, Random(setup.seed * 7919 + setup.text.hashCode()))
            .place(pieces.map { it.outline.part })
        pieces.forEachIndexed { i, piece ->
            piece.spot = spots[i].let { if (it.cell < 0) it else WordSpot(it.x, it.y, it.size * tune.pieces, it.cell) }
            piece.color = if (piece.spot.cell < 0) 9 else if (setup.set.mirrored) MIRROR[piece.spot.cell] else piece.spot.cell
            val glyph = piece.glyph
            // A narrow letter stands in the middle of its place in a column.
            val inset = if (setup.vertical) (1f - advance[glyph]) / 2f * block.size else 0f
            piece.homeX = blockLeft + block.x[glyph] + inset + piece.outline.bounds.centerX() / 300f * block.size
            piece.homeY = blockTop + block.y[glyph] + piece.outline.bounds.centerY() / 300f * block.size
            paint(piece)
            rest(piece)
        }
    }

    /** Draws the shape of a part once, sharp and soft. */
    private fun paint(piece: Piece) {
        piece.mask?.delete()
        val seen = piece.spot.cell >= 0
        val soft = if (seen) style.blur[piece.color] * setup.tune.blur * width / 1080f else 0f
        val size = max(block.size, if (seen) piece.spot.size * 1.1f else min(piece.spot.size, block.size * 1.5f))
        val bounds = piece.outline.bounds
        val pad = 2f + soft * 2.2f
        val scale = min(size / 300f, min((LIMIT - 2f * pad) / bounds.width(), (LIMIT - 2f * pad) / bounds.height()))
        val w = (bounds.width() * scale + 2f * pad).toInt() + 1
        val h = (bounds.height() * scale + 2f * pad).toInt() + 1
        piece.margin = pad / scale / 300f
        fun draw(radius: Float): IntArray {
            val picture = createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            canvas.translate(pad, pad)
            canvas.scale(scale, scale)
            canvas.translate(-bounds.left, -bounds.top)
            // The filter works in the space of the path.
            canvas.drawPath(piece.outline.path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                if (radius > .5f) maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
            })
            return IntArray(w * h).also { picture.getPixels(it, 0, w, 0, 0, w, h); picture.recycle() }
        }
        val sharp = draw(0f)
        val softened = if (soft > .5f) draw(soft) else sharp
        val bytes = ByteArray(w * h * 2)
        for (i in sharp.indices) {
            bytes[2 * i] = (sharp[i] ushr 24).toByte()
            bytes[2 * i + 1] = (softened[i] ushr 24).toByte()
        }
        piece.mask = GlTexture.of(bytes, 2, w, h, GL_CLAMP_TO_EDGE).also { it.shrinkable() }
    }

    private fun rest(piece: Piece) {
        val apart = scene != AliveScene.AOD
        piece.x.jump(if (apart) piece.spot.x else piece.homeX)
        piece.y.jump(if (apart) piece.spot.y else piece.homeY)
        piece.size.jump(if (apart) piece.spot.size else block.size)
        piece.tiltX.jump(0f)
        piece.tiltY.jump(0f)
    }

    override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        val before = this.scene
        this.scene = scene
        if (pulled && animate && scene != AliveScene.AOD) return night.to(if (dark) 1f else 0f, 1f, 150f)
        pulled = false
        val apart = scene != AliveScene.AOD
        val open = scene == AliveScene.UNLOCKED
        zero = null
        if (!animate) {
            light.jump(if (apart) 1f else 0f)
            stroke.jump(if (apart) 1f else 0f)
            zoom.jump(if (open) 1.2f else 1f)
            body.jump(if (open) .5f else 1f)
            night.jump(if (dark) 1f else 0f)
            near.jump(floatArrayOf(if (apart) 0f else 1f))
            far.jump(floatArrayOf(if (apart) 0f else 1f))
            if (::block.isInitialized) pieces.forEach(::rest)
            return
        }
        night.to(if (dark) 1f else 0f, 1f, 150f)
        light.to(if (apart) 1f else 0f, 1f, 100f)
        stroke.to(if (apart) 1f else 0f, 1f, 300f)
        zoom.to(if (open) 1.2f else 1f, 1f, if (open) 100f else 300f)
        body.to(if (open) .5f else 1f, 1f, 300f)
        if (apart != (before != AliveScene.AOD)) {
            val look = floatArrayOf(if (apart) 0f else 1f)
            near.animate(look, listOf(Track(0..0, 100, LOOK)))
            far.animate(look, listOf(Track(0..0, 100, LOOK, if (apart) 0 else 150)))
            if (::block.isInitialized) pieces.forEach { if (apart) fly(it) else gather(it) }
        }
        if (scene != AliveScene.KEYGUARD) pieces.forEach { it.tiltX.to(0f, 1f, 500f); it.tiltY.to(0f, 1f, 500f) }
    }

    private var pulled = false

    /** The view moves in while the notification shade comes down. The springs go the rest of the way. */
    override fun pull(share: Float): Boolean {
        if (scene == AliveScene.AOD) return false
        pulled = true
        zoom.jump(1.2f - .2f * share)
        body.jump(.5f + .5f * share)
        return true
    }

    override fun letGo(open: Boolean) {
        pulled = false
        if (scene == AliveScene.AOD) return
        zoom.to(if (open) 1f else 1.2f, 1f, if (open) 300f else 100f)
        body.to(if (open) 1f else .5f, 1f, 300f)
    }

    private fun fly(piece: Piece) {
        fun go(spring: Spring, goal: Float) = spring.to(goal, .78f + Random.nextFloat() * .07f, Random.nextInt(220, 261).toFloat())
        go(piece.x, piece.spot.x)
        go(piece.y, piece.spot.y)
        go(piece.size, piece.spot.size)
    }

    private fun gather(piece: Piece) {
        val force = if (piece.spot.cell < 0) 420f else Random.nextInt(300, 351).toFloat()
        val damping = (.9f - .05f * (block.size / dp - 24f) / 32f).coerceIn(.6f, .95f)
        piece.size.to(block.size, .9f, force)
        piece.x.to(piece.homeX, damping, force)
        piece.y.to(piece.homeY, damping, force)
    }

    override fun tilt(x: Float, y: Float) {
        if (scene != AliveScene.KEYGUARD || pieces.isEmpty()) return
        val turn = Math.toDegrees(asin(x).toDouble()).toFloat()
        val lean = Math.toDegrees(asin(y).toDouble()).toFloat()
        if (abs(turn) + abs(lean) > 90f) return
        val zero = zero ?: floatArrayOf(turn, lean).also { zero = it }
        var moved = false
        for (piece in pieces) {
            if (piece.spot.cell < 0) continue
            // Sharp parts seem nearer, so they move more.
            val reach = 35f * dp * (1f - style.blur[piece.color] / 20f) * setup.tune.lean
            val toX = (reach * (turn - zero[0]) / 80f).coerceIn(-reach, reach)
            val toY = (-reach * (lean - zero[1]) / 80f).coerceIn(-reach, reach)
            if (abs(toX - piece.tiltX.goal) + abs(toY - piece.tiltY.goal) < .5f) continue
            piece.tiltX.to(toX, 1f, 500f)
            piece.tiltY.to(toY, 1f, 500f)
            moved = true
        }
        if (moved) redraw()
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        var busy = light.advance(seconds) or stroke.advance(seconds) or zoom.advance(seconds) or
            body.advance(seconds) or night.advance(seconds) or near.advance(seconds) or far.advance(seconds)
        for (piece in pieces) {
            busy = busy or piece.x.advance(seconds, .1f) or piece.y.advance(seconds, .1f) or piece.size.advance(seconds, .1f) or
                piece.tiltX.advance(seconds, .1f) or piece.tiltY.advance(seconds, .1f)
        }
        return busy
    }

    override fun draw() {
        ground()
        if (pieces.isEmpty()) return
        val softness = 12f * width / 1080f * ((zoom.value - 1f) / .2f).coerceIn(0f, 1.2f)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        if (softness < .3f) strokes(body.value) else {
            val veil = veil ?: GlTarget(width, height).also { veil = it }
            veil.draw {
                glClearColor(0f, 0f, 0f, 0f)
                glClear(GL_COLOR_BUFFER_BIT)
                strokes(1f)
            }
            glDisable(GL_BLEND)
            // Android turns a radius into this deviation.
            val picture = blur.of(veil.texture, softness * .57735f + .5f)
            glEnable(GL_BLEND)
            layer.use()
            layer.texture("uPicture", picture)
            layer.set("uAlpha", body.value)
            screen.draw()
        }
        glDisable(GL_BLEND)
    }

    private fun ground() {
        back.use()
        val count = style.back.size
        val color = FloatArray(15)
        val stop = FloatArray(5)
        for (i in 0..4) {
            val k = min(i, count - 1)
            tone(style.back[k], 0, setup.late?.back?.get(k)).copyInto(color, i * 3)
            stop[i] = if (i < count) style.stops[k] else 1f + i
        }
        back.set3("uColor", color, 0, 5)
        back.set1("uStop", stop)
        back.set("uCenter", style.center?.get(0) ?: 0f, style.center?.get(1) ?: 0f, if (style.center == null) 0f else 1f)
        back.set("uSize", width.toFloat(), height.toFloat())
        back.set("uLight", light.value.coerceIn(0f, 1f))
        screen.draw()
    }

    /** A colour between day and night. [kind] 0 is the background and 1 the strokes. [own] is that of the night if it does not follow. */
    private fun tone(color: Int, kind: Int, own: Int?): FloatArray {
        val day = (color and 0xffffff).rgb()
        val n = night.value.coerceIn(0f, 1f)
        if (n == 0f) return day
        val late = (own?.and(0xffffff) ?: style.nightOf(color and 0xffffff, kind)).rgb()
        return FloatArray(3) { day[it] + (late[it] - day[it]) * n }
    }

    private fun strokes(alpha: Float) {
        program.use()
        program.set("uSize", width.toFloat(), height.toFloat())
        program.set("uZoom", zoom.value)
        program.set("uEdge", 114f * dp * .86f)
        program.set("uStroke", stroke.value.coerceIn(0f, 1f) * alpha)
        val inks = FloatArray(15)
        style.text.forEachIndexed { i, color -> (color and 0xffffff).rgb().copyInto(inks, i * 3) }
        program.set3("uInk", inks, 0, 5)
        program.set("uInks", style.text.size.toFloat())
        program.set("uAcross", if (setup.vertical) 1f else 0f)
        for (seen in 0..1) for (piece in pieces) if ((piece.spot.cell >= 0) == (seen == 1)) draw(piece)
    }

    private fun draw(piece: Piece) {
        val mask = piece.mask ?: return
        val size = piece.size.value
        val part = piece.outline.part
        val w = (part.width + 2f * piece.margin) * size
        val h = (part.height + 2f * piece.margin) * size
        val left = piece.x.value + piece.tiltX.value - w / 2f
        val top = piece.y.value + piece.tiltY.value - h / 2f
        if (left > width || top > height || left + w < 0f || top + h < 0f) return
        val text = (if (piece.spot.cell < 0) far else near).now[0]
        if (text <= 0f && stroke.value <= 0f) return
        program.set("uRect", left, top, w, h)
        val home = block.size
        program.set("uHome", (piece.homeX - blockLeft - (part.width / 2f + piece.margin) * home) / block.width,
            (piece.homeY - blockTop - (part.height / 2f + piece.margin) * home) / block.height,
            (part.width + 2f * piece.margin) * home / block.width, (part.height + 2f * piece.margin) * home / block.height)
        program.set("uInset", piece.margin * size / h, part.height * size / h)
        program.set("uText", text)
        val from = tone(style.from[piece.color], 1, setup.late?.from?.get(piece.color))
        val to = tone(style.to[piece.color], 1, setup.late?.to?.get(piece.color))
        program.set("uFrom", from[0], from[1], from[2], (style.from[piece.color] ushr 24) / 255f)
        program.set("uTo", to[0], to[1], to[2], (style.to[piece.color] ushr 24) / 255f)
        program.texture("uMask", mask)
        screen.draw()
    }

    override fun delete() {
        pieces.forEach { it.mask?.delete() }
        veil?.delete()
        blur.delete()
        back.delete()
        program.delete()
        layer.delete()
        super.delete()
    }

    private companion object {
        /** Longest side of a mask. */
        const val LIMIT = 900f
        val LOOK = Ease.cubic(.4f, 0f, .2f, 1f)
        val MIRROR = intArrayOf(1, 0, 3, 2, 6, 5, 4, 8, 7)
    }
}
