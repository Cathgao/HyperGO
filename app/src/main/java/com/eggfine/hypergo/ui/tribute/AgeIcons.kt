package com.eggfine.hypergo.ui.tribute

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as Argb
import androidx.collection.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.utils.IdleMemory
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.zip.ZipFile

/** An icon, drawn into a box of 100 by 100. */
internal typealias Art = DrawScope.() -> Unit

internal fun grown(by: Float, art: Art): Art = { withTransform({ scale(by, by, Offset(50f, 50f)) }) { art() } }

internal fun DrawScope.picture(image: ImageBitmap, x: Float = 0f, y: Float = 0f, w: Float = 100f, h: Float = 100f, alpha: Float = 1f) = withTransform({
    translate(x, y); scale(w / image.width, h / image.height, Offset.Zero)
}) { drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), alpha = alpha, filterQuality = FilterQuality.High) }

internal fun DrawScope.label(text: String, x: Float, y: Float, size: Float, c: Color, face: android.graphics.Typeface = Pens.medium) = drawIntoCanvas {
    val pen = Pens.of(face, size, c)
    it.nativeCanvas.drawText(text, x, y - (pen.ascent() + pen.descent()) / 2, pen)
}

/** The icon of the calendar: a [page], the day of the week and the date on it, and from Flyme 4 on a light [fold]. */
internal class Leaf(val page: Art, val week: Week?, val fold: Art? = null, val number: DrawScope.(day: Int) -> Unit) {
    /** Written in the middle of the page around [y]. */
    class Week(val y: Float, val size: Float, val color: Color)

    fun art(date: () -> LocalDate = LocalDate::now, locale: () -> Locale = Locale::getDefault): Art = {
        val today = date()
        page()
        week?.let { label(today.dayOfWeek.getDisplayName(TextStyle.SHORT, locale()), 50f, it.y, it.size, it.color) }
        number(today.dayOfMonth)
        fold?.invoke(this)
    }

    /** Everything on it by so much larger. */
    fun grown(by: Float) = Leaf(grown(by, page), week?.let { Week(50f + (it.y - 50f) * by, it.size * by, it.color) }, fold?.let { grown(by, it) }) { day -> grown(by) { number(day) }() }
}

/**
 * The icons that the phones of Flyme 1 to 8 came with, out of the firmware of their time: 1.1.8, 2.2.4, 3.2.1, 4.5.4,
 * 5.1.12, 6.7.12, 7.1.3 and 8.9.9. Every picture fills its square as far as the icon did, and those that were square
 * go to the corners, as whoever draws them cuts them.
 */
internal object AgeIcons {
    @Volatile private var files: Map<String, ByteArray> = emptyMap()
    private val pictures = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
        override fun create(key: String) = files[key]?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
    }
    private val filling = HashMap<String, Boolean>()

    init {
        IdleMemory.whenClosed { files = emptyMap(); pictures.evictAll() }
    }

    /** Does nothing while the icons have not been downloaded. */
    @Synchronized
    fun load(context: Context) {
        if (files.isEmpty() && FlymePack.ICONS.isHere(context)) load(FlymePack.ICONS.home(context))
    }

    /** Those of the generations lie in folders, unlike the ones for other apps. */
    fun load(pack: File) {
        files = ZipFile(pack).use { zip ->
            zip.entries().asSequence().filter { '/' in it.name }.associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
        }
    }

    fun has(name: String) = name in files
    fun picture(name: String): ImageBitmap? = pictures.get(name)

    /** Decodes them before they are drawn for the first time. */
    fun warm(age: Int) = files.keys.filter { it.startsWith("$age/") && !it.contains("/com.") }.forEach { picture(it) }

    /** Whether the icon is a square one. */
    fun fills(name: String): Boolean = synchronized(filling) {
        filling.getOrPut(name) {
            // Not worth remembering, as it can still arrive.
            val picture = picture(name)?.asAndroidBitmap() ?: return false
            val end = picture.width - 1
            listOf(0 to 0, end to 0, 0 to end, end to end).all { (x, y) -> Argb.alpha(picture.getPixel(x, y)) > 250 }
        }
    }

    /** The generations to ask for an icon, the own one first. Flyme 1 and 2 painted things, and all later ones were flat. */
    fun near(age: Int): List<Int> = (if (age <= 2) 1..2 else 3..8).sortedWith(compareBy({ kotlin.math.abs(it - age) }, { it }))

    /** The own icon, or where a generation had no such app, the one of the generation next to it. */
    fun find(age: Int, name: String): String? = near(age).map { "$it/$name" }.firstOrNull(::has)

    fun art(name: String): Art = { picture(name)?.let { picture(it) } }

    /** Where the numerals and the day of the week stand, in hundredths of the page. A one is [slim] in most of them. */
    private class Sheet(val top: Float, val high: Float, val wide: Float, val slim: Float, val week: Float, val size: Float, val ink: Long)

    private val sheets = mapOf(
        3 to Sheet(50.21f, 43.22f, 30.87f, 30.87f, 20.35f, 21.41f, 0xFF414141),
        4 to Sheet(41.5f, 44f, 35f, 23f, 24.06f, 24f, 0xFF414141),
        5 to Sheet(42.11f, 55.71f, 30f, 21.43f, 25.92f, 22.29f, 0xFF414141),
        6 to Sheet(42.08f, 62.37f, 27.24f, 22.94f, 25.83f, 22.37f, 0xFFD9433D),
        7 to Sheet(42.03f, 62.74f, 27.4f, 23.08f, 25.68f, 22.5f, 0xFFD9433D),
        8 to Sheet(39.43f, 60.42f, 26.39f, 26.39f, 21.51f, 21.38f, 0xFFF74244)
    )

    /** The generations whose calendar shows the date. In Flyme 1 it was only a picture. */
    val leaves = 2..8

    /** Built like `CalendarDrawable` of Flyme, with the numerals of each generation. */
    fun leaf(age: Int): Leaf? {
        if (age == 2) return Leaf(art("2/page"), Leaf.Week(13.6f, 17.5f, Color.White)) { label(it.toString(), 50f, 62f, 50f, Color(0xFF333333), Pens.bold) }
        val sheet = sheets[age] ?: return null
        return Leaf(art("$age/page"), Leaf.Week(sheet.week, sheet.size, Color(sheet.ink)), if (age in 4..6) art("$age/fold") else null) { day ->
            val digits = day.toString()
            fun wide(digit: Char) = if (digit == '1') sheet.slim else sheet.wide
            var x = 50f - digits.sumOf { wide(it).toDouble() }.toFloat() / 2
            for (digit in digits) {
                picture("$age/day_$digit")?.let { picture(it, x, sheet.top, wide(digit), sheet.high) }
                x += wide(digit)
            }
        }
    }
}
