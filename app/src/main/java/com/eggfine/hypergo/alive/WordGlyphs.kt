package com.eggfine.hypergo.alive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathIterator
import android.graphics.RectF
import android.icu.lang.UCharacter
import android.util.Log
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.zip.ZipFile
import kotlin.math.abs

/** An outline in a box 300 wide and 400 high, and how much of the box it covers. */
internal class WordOutline(val path: Path, val bounds: RectF, val ink: Float) {
    val part = WordPart(bounds.width() / 300f, bounds.height() / 300f, ink)
}

/** One character. [advance] is its width in text sizes. */
internal class WordGlyph(val advance: Float, val outlines: List<WordOutline>)

/**
 * Takes characters apart. Chinese ones come with the strokes of the original. Letters and numerals are not among them,
 * so the outline of the system font is cut where its parts do not touch.
 */
internal class WordGlyphs(context: Context, font: WordFont) {
    /** Only the original comes with strokes. */
    private val strokes = if (font.isOriginal) OriginalFiles.strokes(context) else null
    private val small = createBitmap(SMALL_WIDTH, SMALL_HEIGHT, Bitmap.Config.ALPHA_8)
    private val canvas = Canvas(small)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pixels = ByteBuffer.allocate(small.rowBytes * SMALL_HEIGHT)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 300f
        typeface = font.typeface()
    }

    fun of(characters: List<String>): List<WordGlyph> {
        val book = if (strokes?.isFile == true) runCatching { ZipFile(strokes) }.getOrNull() else null
        return try {
            characters.map { text -> book?.let { original(it, text) } ?: font(text) }
        } finally {
            book?.close()
        }
    }

    private fun original(book: ZipFile, text: String): WordGlyph? = runCatching {
        val entry = book.getEntry(text) ?: return null
        val list = JSONObject(book.getInputStream(entry).bufferedReader().use { it.readText() }).getJSONArray("s")
        val outlines = (0 until list.length()).map { list.getString(it) }.filter { it.isNotBlank() }
            .mapNotNull { outline(PathParser.createPathFromPathData(it)) }
        WordGlyph(1f, outlines).takeIf { outlines.isNotEmpty() }
    }.onFailure { Log.w("HyperGoAlive", "strokes", it) }.getOrNull()

    private fun font(text: String): WordGlyph {
        val whole = Path()
        // Ideographs fill the same part of the box as the original ones. Others stand in the middle of theirs.
        val width = pen.measureText(text)
        pen.getTextPath(text, 0, text.length, 0f, 300f, whole)
        val advance = (width / 300f).coerceIn(.25f, 1.6f)
        val outlines = split(whole).mapNotNull(::outline)
        return WordGlyph(advance, outlines)
    }

    private fun outline(path: Path): WordOutline? {
        val bounds = RectF()
        path.computeBounds(bounds, true)
        if (bounds.width() < 1f || bounds.height() < 1f) return null
        small.eraseColor(0)
        canvas.save()
        canvas.scale(SMALL_WIDTH / 300f, SMALL_HEIGHT / 400f)
        // Wide letters reach past the box, so they are measured from its corner.
        canvas.translate(minOf(0f, 300f - bounds.right) - minOf(0f, bounds.left), 0f)
        canvas.drawPath(path, fill)
        canvas.restore()
        pixels.rewind()
        small.copyPixelsToBuffer(pixels)
        val covered = pixels.array().count { (it.toInt() and 255) > 200 }
        if (covered < 4) return null
        return WordOutline(path, bounds, covered / (SMALL_WIDTH * SMALL_HEIGHT).toFloat())
    }

    private class Contour(val path: Path, val points: FloatArray) {
        val area: Float
        val bounds = RectF().also { path.computeBounds(it, true) }

        init {
            var sum = 0f
            for (i in points.indices step 2) {
                val k = (i + 2) % points.size
                sum += points[i] * points[k + 1] - points[k] * points[i + 1]
            }
            area = sum / 2f
        }

        fun holds(x: Float, y: Float): Boolean {
            var inside = false
            for (i in points.indices step 2) {
                val k = (i + 2) % points.size
                val y1 = points[i + 1]
                val y2 = points[k + 1]
                if ((y1 > y) != (y2 > y) && x < points[i] + (y - y1) / (y2 - y1) * (points[k] - points[i])) inside = !inside
            }
            return inside
        }
    }

    /** Every outer contour becomes a part of its own and takes its holes along. */
    private fun split(whole: Path): List<Path> {
        val contours = contours(whole).filter { it.points.size >= 6 && abs(it.area) > 1f }
        val largest = contours.maxByOrNull { abs(it.area) } ?: return emptyList()
        val (outer, holes) = contours.partition { it.area > 0f == largest.area > 0f }
        val parts = outer.map { Path(it.path) }
        for (hole in holes) {
            val owner = outer.indices.filter { outer[it].holds(hole.points[0], hole.points[1]) }.minByOrNull { abs(outer[it].area) }
            if (owner != null) parts[owner].addPath(hole.path)
        }
        return parts
    }

    private fun contours(whole: Path): List<Contour> {
        val out = ArrayList<Contour>()
        var path = Path()
        val points = ArrayList<Float>()
        val p = FloatArray(8)
        fun finish() {
            if (points.size >= 6) out += Contour(path, points.toFloatArray())
            path = Path()
            points.clear()
        }
        fun curve(steps: Int, at: (Float, Int) -> Float) {
            for (n in 1..steps) {
                points += at(n / steps.toFloat(), 0)
                points += at(n / steps.toFloat(), 1)
            }
        }
        val walk = whole.pathIterator
        while (walk.hasNext()) when (walk.next(p, 0)) {
            PathIterator.VERB_MOVE -> { finish(); path.moveTo(p[0], p[1]); points += p[0]; points += p[1] }
            PathIterator.VERB_LINE -> { path.lineTo(p[2], p[3]); points += p[2]; points += p[3] }
            PathIterator.VERB_QUAD -> {
                path.quadTo(p[2], p[3], p[4], p[5])
                curve(6) { t, k -> (1 - t) * (1 - t) * p[k] + 2 * t * (1 - t) * p[2 + k] + t * t * p[4 + k] }
            }
            PathIterator.VERB_CUBIC -> {
                path.cubicTo(p[2], p[3], p[4], p[5], p[6], p[7])
                curve(8) { t, k ->
                    val r = 1 - t
                    r * r * r * p[k] + 3 * r * r * t * p[2 + k] + 3 * r * t * t * p[4 + k] + t * t * t * p[6 + k]
                }
            }
            PathIterator.VERB_CLOSE -> path.close()
        }
        finish()
        return out
    }

    companion object {
        private const val SMALL_WIDTH = 100
        private const val SMALL_HEIGHT = 133

        /** What the user sees as one character. */
        fun characters(text: String): List<String> {
            val iterator = android.icu.text.BreakIterator.getCharacterInstance()
            iterator.setText(text)
            val out = ArrayList<String>()
            var start = iterator.first()
            while (true) {
                val end = iterator.next()
                if (end == android.icu.text.BreakIterator.DONE) break
                out += text.substring(start, end)
                start = end
            }
            return out
        }

        /** Ideographs and kana may be broken anywhere, words only as a whole. */
        fun breaksAnywhere(character: String): Boolean {
            val point = character.codePointAt(0)
            return Character.isIdeographic(point) || UCharacter.UnicodeBlock.of(point).let {
                it == UCharacter.UnicodeBlock.HIRAGANA || it == UCharacter.UnicodeBlock.KATAKANA || it == UCharacter.UnicodeBlock.HANGUL_SYLLABLES
            }
        }
    }
}
