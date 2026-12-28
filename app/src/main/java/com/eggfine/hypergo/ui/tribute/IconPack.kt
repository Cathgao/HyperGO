package com.eggfine.hypergo.ui.tribute

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eggfine.hypergo.hook.rules.theme.IconShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Turns a generation of icons into an icon package as the themes of HyperOS have it. The home screen, the settings and
 * all other apps read their icons from there, each by the name of its app.
 */
internal object IconPack {
    /** As large as the icons that HyperOS brings itself, and they fill their picture just as much. */
    const val SIZE = 235

    /** The canvas of the moving calendar of HyperOS. */
    private const val LEAF = 351

    /** Goes up when the icons or what comes with them change, so that a package in use can be replaced by a better one. */
    const val VERSION = 3

    /** Written into the package: the generation, the [VERSION], and whether all icons have its outline. */
    fun mark(age: IconAge, all: Boolean) = "${age.number}.$VERSION.${if (all) 1 else 0}"

    /** The pens of the icons are shared, so only one icon is drawn at a time. */
    val drawing = Dispatchers.Default.limitedParallelism(1)

    /** Four times as large at first, or the round edges of what is cut out would be jagged. */
    fun picture(art: Art, size: Int, fine: Int = 4): Bitmap {
        var now = ImageBitmap(size * fine, size * fine).also { sheet ->
            val side = (size * fine).toFloat()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(sheet), Size(side, side)) {
                withTransform({ scale(side / 100f, side / 100f, Offset.Zero) }) { art() }
            }
        }.asAndroidBitmap()
        while (now.width > size) now = Bitmap.createScaledBitmap(now, now.width / 2, now.height / 2, true).also { now.recycle() }
        return now
    }

    private fun png(art: Art, size: Int): ByteArray {
        val picture = picture(art, size)
        return ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it); picture.recycle() }.toByteArray()
    }

    suspend fun build(context: Context, age: IconAge, all: Boolean): ByteArray = withContext(drawing) {
        AgeIcons.load(context)
        val firmware = if (age == IconAge.TWELVE) SystemIcons.Firmware.load(context) else null
        ByteArrayOutputStream().also { out ->
            write(out, age, all, leaf(age, firmware, all), { png(shaped(age, it, firmware, all), SIZE) }) { png(it, LEAF) }
        }.toByteArray()
    }

    /** As it is seen: within the outline of the home screen. */
    fun shaped(age: IconAge, app: SystemApp, firmware: SystemIcons.Firmware?, all: Boolean): Art {
        if (app == SystemApp.CALENDAR) leaf(age, firmware, all)?.let { return it.art() }
        val outline = SystemIcons.path(SystemIcons.outline(age, all))
        val art = SystemIcons.art(age, app, firmware)
        return if (SystemIcons.fills(age, app)) cut(outline, art) else within(outline, art)
    }

    private fun leaf(age: IconAge, firmware: SystemIcons.Firmware?, all: Boolean): Leaf? {
        val outline = SystemIcons.path(SystemIcons.outline(age, all))
        val leaf = SystemIcons.leaf(age, firmware) ?: return null
        return if (SystemIcons.fills(age, SystemApp.CALENDAR)) Leaf(cut(outline, leaf.page), leaf.week, leaf.fold?.let { cut(outline, it) }, leaf.number) else leaf.grown(room(outline, leaf.page))
    }

    private fun cut(outline: Path, art: Art): Art = { clipPath(outline) { art() } }

    /** What has a shape of its own keeps it, a little smaller where the outline would take its corners. */
    private fun within(outline: Path, art: Art): Art = room(outline, art).let { if (it == 1f) art else grown(it, art) }

    private fun room(outline: Path, art: Art): Float {
        val inside = alphas { drawPath(outline, Color.Black) }
        for (step in 0..9) {
            val by = 1f - step * .02f
            val icon = alphas(grown(by, art))
            // Single dots on the edge are only the rounding of its pixels.
            if (icon.indices.count { icon[it] > 150 && inside[it] < 60 } <= 4) return by
        }
        return .8f
    }

    private fun alphas(art: Art): IntArray {
        val picture = picture(art, 100, fine = 1)
        return IntArray(100 * 100).also { picture.getPixels(it, 0, 100, 0, 0, 100, 100); picture.recycle() }.apply { for (i in indices) this[i] = this[i] ushr 24 }
    }

    /** Apart from the drawing, so that it can be tested. */
    fun write(out: OutputStream, age: IconAge, all: Boolean, leaf: Leaf?, icon: (SystemApp) -> ByteArray, page: (Art) -> ByteArray) {
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            put(IconShelf.MARK, mark(age, all).toByteArray())
            put("transform_config.xml", config(SystemIcons.outline(age, all)).toByteArray())
            for (app in SystemApp.entries) {
                val picture = if (app == SystemApp.CALENDAR && leaf != null) page(still(leaf)) else icon(app)
                for (name in app.icons) put("res/drawable-xxhdpi/$name.png", picture)
            }
            if (age == IconAge.FIVE) {
                val parts = CLOCK.map { page(AgeIcons.art("${age.number}/clock_$it")) }
                for (name in SystemApp.CLOCK.icons) {
                    put("fancy_icons/$name/manifest.xml", clock().toByteArray())
                    CLOCK.forEachIndexed { i, part -> put("fancy_icons/$name/$part.png", parts[i]) }
                }
            }
            if (leaf == null) return
            // The date has to change by itself, and a still would show one day for ever.
            val manifest = calendar(leaf).toByteArray()
            val fold = leaf.fold?.let(page)
            val back = page(leaf.page)
            val days = List(31) { day -> page { leaf.number(this, day + 1) } }
            for (name in SystemApp.CALENDAR.icons) {
                val folder = "fancy_icons/$name/"
                put("${folder}manifest.xml", manifest)
                put("${folder}bg.png", back)
                fold?.let { put("${folder}fold.png", it) }
                days.forEachIndexed { i, picture -> put("${folder}num_${i + 1}.png", picture) }
            }
        }
    }

    private val CLOCK = listOf("bg", "hour", "minute", "second")

    /** The clock of Flyme 5 went by its three hands, like `ClockDrawable` in its framework turns them. */
    fun clock(): String = buildString {
        append("""<?xml version="1.0" encoding="utf-8"?>
<Icon version="1" frameRate="0" width="$LEAF" height="$LEAF" screenWidth="1080" useVariableUpdater="DateTime.Second">
    <Image x="$LEAF/2" y="$LEAF/2" align="center" alignV="center" src="bg.png" />
""")
        for ((hand, turn) in listOf("hour" to "#hour12 * 30 + #minute / 2", "minute" to "#minute * 6", "second" to "#second * 6"))
            append("""    <Image x="$LEAF/2" y="$LEAF/2" align="center" alignV="center" pivotX="$LEAF/2" pivotY="$LEAF/2" rotation="$turn" src="$hand.png" />
""")
        append("</Icon>\n")
    }

    /**
     * Without an outline HyperOS falls back to the look of old themes: icons of other apps get smaller and lie on a
     * white plate that shows at their edges. Layers are off, as they have a black ground that round icons would reveal.
     */
    fun config(outline: String) = """<?xml version="1.0" encoding="UTF-8"?>
<IconTransform>
    <Config name="SupportLayerIcon" value="false" />
    <Config name="UseDynamicIcon" value="false" />
    <Config name="ConfigIconMask" value="$outline" />
</IconTransform>
"""

    /** Where nothing can move, the calendar shows the last day of the year. */
    private fun still(leaf: Leaf): Art = leaf.art({ LocalDate.of(2025, 12, 31) }, ::language)
    private fun language(): Locale = runCatching { Resources.getSystem().configuration.locales[0] }.getOrNull() ?: Locale.getDefault()

    /** In the words of the calendar that HyperOS brings. */
    fun calendar(leaf: Leaf): String = buildString {
        append("""<?xml version="1.0" encoding="utf-8"?>
<Icon version="1" frameRate="0" width="$LEAF" height="$LEAF" screenWidth="1080" useVariableUpdater="DateTime.Day">
    <ExternalCommands>
        <Trigger action="resume">
            <FrameRateCommand rate="5" />
            <FrameRateCommand rate="0" delay="10" />
        </Trigger>
        <Trigger action="back_home_start">
            <FrameRateCommand rate="60" />
        </Trigger>
        <Trigger action="back_home_finish">
            <FrameRateCommand rate="0" delay="1000" />
        </Trigger>
    </ExternalCommands>
    <Image x="$LEAF/2" y="$LEAF/2" align="center" alignV="center" src="bg.png" />
    <Image x="$LEAF/2" y="$LEAF/2" align="center" alignV="center" src="num.png" srcid="#date" />
""")
        if (leaf.fold != null) append("""    <Image x="$LEAF/2" y="$LEAF/2" align="center" alignV="center" src="fold.png" />
""")
        leaf.week?.let {
            val y = (it.y * LEAF / 100).toInt()
            val size = (it.size * LEAF / 100).toInt()
            val color = "#%08X".format(Locale.ROOT, it.color.value.shr(32).toLong())
            append("""    <Text name="week" pivotX="#week.text_width/2" pivotY="#week.text_height/2" scale="min(1,${LEAF * 7 / 10}/#week.text_width)" x="$LEAF/2" y="$y" align="center" alignV="center" size="$size" fontFamily="mipro-medium" color="$color" textExp="formatDate('E',#time_sys)" />
""")
        }
        append("</Icon>\n")
    }
}
