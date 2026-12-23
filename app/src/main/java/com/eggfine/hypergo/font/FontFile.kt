package com.eggfine.hypergo.font

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the font workshop changes in a font. All lengths are in em, so they scale with the text size. */
data class FontAdjust(
    /** Size of the glyphs; the line height does not follow. */
    val scale: Float = 1f,
    /** Moves the glyphs down within the line. */
    val offset: Float = 0f,
    /** -100..100, see [axisDelta] and [strokeEm]. */
    val weight: Int = 0,
    /** Gives the font the line metrics of the system font. */
    val systemLineHeight: Boolean = true
) {
    /** How far the weight axis of a variable font moves. */
    val axisDelta: Int get() = weight * 2

    /** How much thicker every stroke of a font without a weight axis becomes. */
    val strokeEm: Float get() = weight * if (weight > 0) 0.0005f else 0.0002f
}

class WeightAxis(val min: Float, val default: Float, val max: Float) {
    /**
     * The ten weights HyperOS steps through, thin to heavy. The theme manager only treats a font as
     * variable when it comes with exactly ten.
     */
    val systemSteps: List<Int>
        get() {
            val steps = if (min == 150f && max == 700f) MI_STEPS else CSS_STEPS
            return steps.map { it.coerceIn(min.roundToInt(), max.roundToInt()) }
        }

    private companion object {
        val MI_STEPS = listOf(150, 200, 250, 305, 340, 400, 480, 540, 630, 700)
        val CSS_STEPS = listOf(100, 200, 300, 350, 400, 500, 550, 600, 700, 900)
    }
}

class FontFormatException(message: String) : Exception(message)

/** A TrueType or OpenType font, or the first font of a collection. */
class FontFile private constructor(private val sfntVersion: Int, private val tables: Map<String, Slice>) {

    private class Slice(val data: ByteArray, val start: Int = 0, val size: Int = data.size) {
        fun u8(at: Int) = data[start + at].toInt() and 0xFF
        fun u16(at: Int) = (u8(at) shl 8) or u8(at + 1)
        fun i16(at: Int) = u16(at).toShort().toInt()
        fun i32(at: Int) = (u16(at) shl 16) or u16(at + 2)
        fun fixed(at: Int) = i32(at) / 65536f
        fun copy() = data.copyOfRange(start, start + size)
    }

    private fun table(tag: String) = tables[tag] ?: throw FontFormatException("no '$tag' table")

    val unitsPerEm: Int = table("head").u16(18)
    val glyphCount: Int = table("maxp").u16(4)
    val weightAxis: WeightAxis? = findWeightAxis()

    /** Strokes can only be thickened in TrueType outlines. */
    val canChangeWeight: Boolean = weightAxis != null || ("glyf" in tables && "loca" in tables)

    val name: String = readName()

    private fun findWeightAxis(): WeightAxis? {
        if ("gvar" !in tables && "CFF2" !in tables) return null
        val fvar = tables["fvar"] ?: return null
        return (0 until fvar.u16(8)).map { fvar.u16(4) + it * fvar.u16(10) }
            .firstOrNull { fvar.i32(it) == TAG_WGHT }
            ?.let { WeightAxis(fvar.fixed(it + 4), fvar.fixed(it + 8), fvar.fixed(it + 12)) }
    }

    /** Whether the font itself can draw [codePoint], without the system fonts helping out. */
    fun covers(codePoint: Int): Boolean {
        val cmap = tables["cmap"] ?: return false
        return (0 until cmap.u16(2)).map { cmap.i32(4 + it * 8 + 4) }.distinct().any { at ->
            when (cmap.u16(at)) {
                4 -> coveredBySegments(cmap, at, codePoint)
                12 -> coveredByGroups(cmap, at, codePoint)
                else -> false
            }
        }
    }

    private fun coveredBySegments(cmap: Slice, at: Int, codePoint: Int): Boolean {
        val doubled = cmap.u16(at + 6)
        val ends = at + 14
        val starts = ends + doubled + 2
        val segment = (0 until doubled step 2).firstOrNull { cmap.u16(ends + it) >= codePoint } ?: return false
        if (cmap.u16(starts + segment) > codePoint) return false
        val delta = cmap.u16(starts + doubled + segment)
        val rangeAt = starts + doubled * 2 + segment
        val range = cmap.u16(rangeAt)
        if (range == 0) return (codePoint + delta) and 0xFFFF != 0
        return cmap.u16(rangeAt + range + (codePoint - cmap.u16(starts + segment)) * 2) != 0
    }

    private fun coveredByGroups(cmap: Slice, at: Int, codePoint: Int): Boolean =
        (0 until cmap.i32(at + 12)).map { at + 16 + it * 12 }
            .any { codePoint in cmap.i32(it)..cmap.i32(it + 4) }

    /** Writes the font with [adjust] applied and [title] as its name. */
    fun write(out: OutputStream, adjust: FontAdjust, title: String) {
        val result = LinkedHashMap<String, Slice>()
        // DSIG no longer matches, and the others hold values for the old em size
        for ((tag, table) in tables) if (tag !in DROPPED) result[tag] = table

        val head = table("head").copy()
        val hhea = table("hhea").copy()
        val stroke = (adjust.strokeEm * unitsPerEm).roundToInt()
        if (weightAxis == null && canChangeWeight && stroke != 0) {
            embolden(stroke, head, result)
        }
        if (weightAxis != null && adjust.axisDelta != 0) {
            result["fvar"] = Slice(shiftWeightAxis(adjust.axisDelta))
        }

        val em = (unitsPerEm / adjust.scale).roundToInt().coerceIn(16, 16384)
        head.put16(18, em)
        applyMetrics(head, hhea, em, adjust, result)
        result["hhea"] = Slice(hhea)
        result["head"] = Slice(head)
        tables["name"]?.let { result["name"] = Slice(rename(it, title)) }
        writeTables(out, head, result)
    }

    /**
     * Android reads the line height from `hhea`, or from `OS/2` when the font asks for it, and the padding
     * of the first and last line from the bounds in `head`. All of them get the same values.
     */
    private fun applyMetrics(head: ByteArray, hhea: ByteArray, em: Int, adjust: FontAdjust, result: MutableMap<String, Slice>) {
        val os2 = tables["OS/2"]
        val old = Slice(hhea)
        val typo = os2 != null && os2.size >= 78 && os2.u16(62) and USE_TYPO_METRICS != 0
        val ascent = if (typo) os2!!.i16(68) else old.i16(4)
        val descent = if (typo) os2!!.i16(70) else old.i16(6)
        val up = if (adjust.systemLineHeight) SYSTEM_ASCENT else ascent / unitsPerEm.toFloat()
        val down = if (adjust.systemLineHeight) SYSTEM_DESCENT else -descent / unitsPerEm.toFloat()
        val newAscent = ((up + adjust.offset) * em).roundToInt()
        val newDescent = -((down - adjust.offset) * em).roundToInt()

        hhea.put16(4, newAscent)
        hhea.put16(6, newDescent)
        if (adjust.systemLineHeight) hhea.put16(8, 0)
        head.put16(38, newDescent)
        head.put16(42, newAscent)
        if (os2 != null && os2.size >= 78) {
            result["OS/2"] = Slice(os2.copy().also {
                it.put16(68, newAscent)
                it.put16(70, newDescent)
                if (adjust.systemLineHeight) it.put16(72, 0)
                it.put16(74, newAscent.coerceAtLeast(0))
                it.put16(76, (-newDescent).coerceAtLeast(0))
            })
        }
    }

    /**
     * Relabels the weight axis: when the system asks for 400, a font moved by 50 answers with its 450.
     * The outlines stay as they are.
     */
    private fun shiftWeightAxis(delta: Int): ByteArray {
        val fvar = table("fvar")
        val out = fvar.copy()
        val axes = fvar.u16(4)
        val count = fvar.u16(8)
        val size = fvar.u16(10)
        val index = (0 until count).first { fvar.i32(axes + it * size) == TAG_WGHT }
        fun shift(at: Int) = out.put32(at, (fvar.i32(at) - delta * 65536).coerceAtLeast(65536))
        for (field in 4..12 step 4) shift(axes + index * size + field)
        val instances = axes + count * size
        for (i in 0 until fvar.u16(12)) shift(instances + i * fvar.u16(14) + 4 + index * 4)
        return out
    }

    // region Outlines

    private fun embolden(stroke: Int, head: ByteArray, result: MutableMap<String, Slice>) {
        val glyf = table("glyf")
        val loca = table("loca")
        val long = table("head").i16(50) != 0
        fun offset(glyph: Int) = if (long) loca.i32(glyph * 4) else loca.u16(glyph * 2) * 2

        val hmtx = table("hmtx")
        val metrics = hmtx.copy()
        val advances = table("hhea").u16(34)
        val newGlyf = GrowingBytes(glyf.size + glyf.size / 8)
        val newLoca = ByteArray((glyphCount + 1) * 4)
        for (glyph in 0 until glyphCount) {
            newLoca.put32(glyph * 4, newGlyf.size)
            val start = offset(glyph)
            val end = offset(glyph + 1)
            if (end - start < 10) continue
            val source = Slice(glyf.data, glyf.start + start, end - start)
            val moved = if (source.i16(0) >= 0) emboldenSimple(source, stroke, newGlyf) else copyComposite(source, stroke, newGlyf)
            newGlyf.align()
            // The left side bearing goes with the left edge, or the glyph would be drawn shifted
            val bearing = if (glyph < advances) glyph * 4 + 2 else advances * 4 + (glyph - advances) * 2
            if (bearing + 2 <= hmtx.size) metrics.put16(bearing, hmtx.i16(bearing) + moved)
        }
        newLoca.put32(glyphCount * 4, newGlyf.size)
        head.put16(50, 1)
        result["glyf"] = Slice(newGlyf.data, 0, newGlyf.size)
        result["loca"] = Slice(newLoca)
        result["hmtx"] = Slice(metrics)
        // The hinting programs were written for the old outlines
        HINTING.forEach(result::remove)
    }

    /** Returns how far the left edge moved. */
    private fun emboldenSimple(source: Slice, stroke: Int, out: GrowingBytes): Int {
        val contours = source.i16(0)
        if (contours == 0) return 0
        val ends = IntArray(contours) { source.u16(10 + it * 2) }
        val count = ends.last() + 1
        var at = 10 + contours * 2
        at += 2 + source.u16(at)

        val flags = IntArray(count)
        var i = 0
        while (i < count) {
            val flag = source.u8(at++)
            flags[i++] = flag
            if (flag and REPEAT != 0) repeat(source.u8(at++)) { if (i < count) flags[i++] = flag }
        }
        fun coordinates(short: Int, same: Int): IntArray {
            var value = 0
            return IntArray(count) {
                val flag = flags[it]
                when {
                    flag and short != 0 -> source.u8(at++).let { d -> value += if (flag and same != 0) d else -d }
                    flag and same == 0 -> { value += source.i16(at); at += 2 }
                }
                value
            }
        }
        val x = coordinates(X_SHORT, X_SAME)
        val y = coordinates(Y_SHORT, Y_SAME)

        val newX = x.copyOf()
        val newY = y.copyOf()
        var area = 0L
        var first = 0
        for (end in ends) {
            var previous = end
            for (p in first..end) {
                area += (y[p] - y[previous]).toLong() * (x[p] + x[previous])
                previous = p
            }
            first = end + 1
        }
        if (area != 0L) {
            // Fonts drawn the wrong way round would get thinner
            val half = stroke / 2f
            val clockwise = area < 0
            first = 0
            for (end in ends) {
                offsetContour(x, y, newX, newY, first, end, half, clockwise)
                first = end + 1
            }
        }

        out.write16(contours)
        out.write16(newX.min())
        out.write16(newY.min())
        out.write16(newX.max())
        out.write16(newY.max())
        ends.forEach(out::write16)
        out.write16(0)
        writePoints(newX, newY, flags, out)
        return newX.min() - source.i16(2)
    }

    /** Moves every point of a contour outwards by [strength], as FreeType does for synthetic bold. */
    private fun offsetContour(
        x: IntArray, y: IntArray, outX: IntArray, outY: IntArray,
        first: Int, last: Int, strength: Float, clockwise: Boolean
    ) {
        if (last - first < 2) return
        for (p in first..last) {
            var a = p
            do a = if (a == first) last else a - 1 while (a != p && x[a] == x[p] && y[a] == y[p])
            var b = p
            do b = if (b == last) first else b + 1 while (b != p && x[b] == x[p] && y[b] == y[p])
            if (a == p || b == p) continue
            var inX = (x[p] - x[a]).toFloat()
            var inY = (y[p] - y[a]).toFloat()
            var nextX = (x[b] - x[p]).toFloat()
            var nextY = (y[b] - y[p]).toFloat()
            val inLength = sqrt(inX * inX + inY * inY)
            val nextLength = sqrt(nextX * nextX + nextY * nextY)
            inX /= inLength; inY /= inLength
            nextX /= nextLength; nextY /= nextLength

            // A contour that turns back on itself has no outside at that point
            val d = 1 + inX * nextX + inY * nextY
            if (d <= 0.0625f) continue
            val side = if (clockwise) 1f else -1f
            val q = (nextY * inX - nextX * inY) * side
            val length = min(inLength, nextLength)
            val factor = if (strength * q <= length * d) strength / d else length / q
            outX[p] = x[p] + (-(inY + nextY) * side * factor).roundToInt()
            outY[p] = y[p] + ((inX + nextX) * side * factor).roundToInt()
        }
    }

    private fun writePoints(x: IntArray, y: IntArray, oldFlags: IntArray, out: GrowingBytes) {
        fun bits(delta: Int, short: Int, same: Int) = when {
            delta == 0 -> same
            abs(delta) < 256 -> if (delta > 0) short or same else short
            else -> 0
        }
        val flags = IntArray(x.size) { i ->
            val dx = x[i] - if (i == 0) 0 else x[i - 1]
            val dy = y[i] - if (i == 0) 0 else y[i - 1]
            (oldFlags[i] and (ON_CURVE or OVERLAP)) or bits(dx, X_SHORT, X_SAME) or bits(dy, Y_SHORT, Y_SAME)
        }
        var i = 0
        while (i < flags.size) {
            var run = 1
            while (i + run < flags.size && run < 256 && flags[i + run] == flags[i]) run++
            if (run > 2) {
                out.write8(flags[i] or REPEAT)
                out.write8(run - 1)
            } else {
                repeat(run) { out.write8(flags[i]) }
            }
            i += run
        }
        for (values in arrayOf(x, y)) {
            var previous = 0
            for (value in values) {
                val delta = value - previous
                previous = value
                if (delta == 0) continue
                if (abs(delta) < 256) out.write8(abs(delta)) else out.write16(delta)
            }
        }
    }

    /** The parts are other glyphs, which are already bolder; only the bounds and the hinting change. */
    private fun copyComposite(source: Slice, stroke: Int, out: GrowingBytes): Int {
        val half = (stroke / 2f).roundToInt()
        out.write16(source.i16(0))
        out.write16(source.i16(2) - half)
        out.write16(source.i16(4) - half)
        out.write16(source.i16(6) + half)
        out.write16(source.i16(8) + half)
        var at = 10
        do {
            val flags = source.u16(at)
            val size = 4 + (if (flags and ARGS_ARE_WORDS != 0) 4 else 2) + when {
                flags and HAS_SCALE != 0 -> 2
                flags and HAS_XY_SCALE != 0 -> 4
                flags and HAS_MATRIX != 0 -> 8
                else -> 0
            }
            out.write16(flags and HAS_INSTRUCTIONS.inv())
            for (i in 2 until size) out.write8(source.u8(at + i))
            at += size
        } while (flags and MORE_COMPONENTS != 0)
        return -half
    }

    // endregion

    // region Names

    private fun readName(): String {
        val table = tables["name"] ?: return ""
        val strings = table.u16(4)
        return (0 until table.u16(2)).map { 6 + it * 12 }
            .filter { table.u16(it) == 3 && table.u16(it + 6) in NAME_PRIORITY }
            // The Chinese name first, then the full family name
            .minByOrNull { NAME_PRIORITY.indexOf(table.u16(it + 6)) + if (table.u16(it + 4) == LANG_CHINESE) 0 else 10 }
            ?.let { String(table.data, table.start + strings + table.u16(it + 10), table.u16(it + 8), Charsets.UTF_16BE) }
            ?.trim().orEmpty()
    }

    /** Replaces the family names; copyright and license stay. */
    private fun rename(table: Slice, title: String): ByteArray {
        class Record(val platform: Int, val encoding: Int, val language: Int, val id: Int, val text: ByteArray)

        val strings = table.u16(4)
        val records = (0 until table.u16(2)).map { 6 + it * 12 }.mapNotNull { at ->
            val id = table.u16(at + 6)
            val language = table.u16(at + 4)
            if (id in FAMILY_NAMES || language >= 0x8000) return@mapNotNull null
            val start = table.start + strings + table.u16(at + 10)
            val end = start + table.u16(at + 8)
            if (end > table.data.size) return@mapNotNull null
            Record(table.u16(at), table.u16(at + 2), language, id, table.data.copyOfRange(start, end))
        }.toMutableList()
        val postScript = title.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }.ifEmpty { "HyperGOFont" }.take(63)
        for (language in intArrayOf(LANG_ENGLISH, LANG_CHINESE)) {
            for ((id, text) in listOf(1 to title, 2 to "Regular", 3 to "$title; HyperGO", 4 to title, 6 to postScript)) {
                records += Record(3, 1, language, id, text.toByteArray(Charsets.UTF_16BE))
            }
        }
        records.sortWith(compareBy({ it.platform }, { it.encoding }, { it.language }, { it.id }))

        val text = ByteArrayOutputStream()
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeShort(0)
            writeShort(records.size)
            writeShort(6 + records.size * 12)
            for (record in records) {
                writeShort(record.platform)
                writeShort(record.encoding)
                writeShort(record.language)
                writeShort(record.id)
                writeShort(record.text.size)
                writeShort(text.size())
                text.write(record.text)
            }
            write(text.toByteArray())
        }
        return bytes.toByteArray()
    }

    // endregion

    private fun writeTables(out: OutputStream, head: ByteArray, result: Map<String, Slice>) {
        val sorted = result.toSortedMap()
        val count = sorted.size
        val directory = ByteArray(12 + count * 16)
        val power = Integer.highestOneBit(count)
        directory.put32(0, sfntVersion)
        directory.put16(4, count)
        directory.put16(6, power * 16)
        directory.put16(8, Integer.numberOfTrailingZeros(power))
        directory.put16(10, (count - power) * 16)
        head.put32(8, 0)
        var offset = directory.size
        var sum = 0
        sorted.entries.forEachIndexed { i, (tag, table) ->
            val checksum = checksum(table)
            val at = 12 + i * 16
            tag.forEachIndexed { c, char -> directory[at + c] = char.code.toByte() }
            directory.put32(at + 4, checksum)
            directory.put32(at + 8, offset)
            directory.put32(at + 12, table.size)
            sum += checksum
            offset += (table.size + 3) and 3.inv()
        }
        sum += checksum(Slice(directory))
        head.put32(8, CHECKSUM_MAGIC - sum)

        out.write(directory)
        val padding = ByteArray(3)
        for (table in sorted.values) {
            out.write(table.data, table.start, table.size)
            out.write(padding, 0, -table.size and 3)
        }
    }

    private fun checksum(table: Slice): Int {
        var sum = 0
        val whole = table.size and 3.inv()
        var at = 0
        while (at < whole) {
            sum += table.i32(at)
            at += 4
        }
        for (i in at until table.size) sum += table.u8(i) shl (24 - (i - at) * 8)
        return sum
    }

    private class GrowingBytes(capacity: Int) {
        var data = ByteArray(capacity.coerceAtLeast(1024))
            private set
        var size = 0
            private set

        fun write8(value: Int) {
            if (size == data.size) data = data.copyOf(size + size / 4)
            data[size++] = value.toByte()
        }

        fun write16(value: Int) {
            write8(value shr 8)
            write8(value)
        }

        fun align() {
            while (size and 3 != 0) write8(0)
        }
    }

    companion object {
        /** Line metrics of MiSans, in em. */
        const val SYSTEM_ASCENT = 1.044f
        const val SYSTEM_DESCENT = 0.282f

        private const val TAG_WGHT = 0x77676874
        private const val TAG_COLLECTION = 0x74746366
        private const val TAG_CFF = 0x4F54544F
        private const val TAG_TRUE = 0x74727565
        private const val CHECKSUM_MAGIC = 0xB1B0AFBA.toInt()
        private const val USE_TYPO_METRICS = 0x80

        private const val ON_CURVE = 0x01
        private const val X_SHORT = 0x02
        private const val Y_SHORT = 0x04
        private const val REPEAT = 0x08
        private const val X_SAME = 0x10
        private const val Y_SAME = 0x20
        private const val OVERLAP = 0x40

        private const val ARGS_ARE_WORDS = 0x01
        private const val HAS_SCALE = 0x08
        private const val MORE_COMPONENTS = 0x20
        private const val HAS_XY_SCALE = 0x40
        private const val HAS_MATRIX = 0x80
        private const val HAS_INSTRUCTIONS = 0x100

        private const val LANG_ENGLISH = 0x409
        private const val LANG_CHINESE = 0x804
        private val NAME_PRIORITY = listOf(16, 1, 4)
        private val FAMILY_NAMES = setOf(1, 2, 3, 4, 6, 16, 17, 18, 21, 22, 25)

        private val DROPPED = setOf("DSIG", "hdmx", "VDMX", "LTSH", "MVAR")
        private val HINTING = listOf("fpgm", "prep", "cvt ", "cvar")

        /** @throws FontFormatException when [data] is not a font Android can use */
        fun parse(data: ByteArray): FontFile = try {
            val file = Slice(data)
            val start = if (file.i32(0) == TAG_COLLECTION) file.i32(12) else 0
            val version = file.i32(start)
            if (version != 0x00010000 && version != TAG_CFF && version != TAG_TRUE) throw FontFormatException("not a font")
            val tables = (0 until file.u16(start + 4)).associate { i ->
                val at = start + 12 + i * 16
                val tag = String(data, at, 4, Charsets.ISO_8859_1)
                val offset = file.i32(at + 8)
                val size = file.i32(at + 12)
                if (offset < 0 || size < 0 || offset > data.size - size) throw FontFormatException("'$tag' is cut off")
                tag to Slice(data, offset, size)
            }
            FontFile(version, tables)
        } catch (_: IndexOutOfBoundsException) {
            throw FontFormatException("cut off")
        }

        private fun ByteArray.put16(at: Int, value: Int) {
            this[at] = (value shr 8).toByte()
            this[at + 1] = value.toByte()
        }

        private fun ByteArray.put32(at: Int, value: Int) {
            put16(at, value shr 16)
            put16(at + 2, value)
        }
    }
}
