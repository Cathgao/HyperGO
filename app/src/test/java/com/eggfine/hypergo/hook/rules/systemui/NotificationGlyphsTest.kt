package com.eggfine.hypergo.hook.rules.systemui

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphGrid
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphPack
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphPicture
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationGlyphs
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationGlyphs.Worth
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The pictures are drawn here, 192 pixels wide. What is expected of them was first seen in the prototype of the glyphs. */
class NotificationGlyphsTest {
    private val side = 192
    private val white = 0xFFFFFFFF.toInt()
    private val blue = 0xFF2060E0.toInt()

    private fun picture(colour: (Int, Int) -> Int) = GlyphPicture(side, side, IntArray(side * side) { colour(it % side, it / side) })

    /** A letter T, higher than wide. */
    private fun letter(x: Int, y: Int) = x in 70..121 && y in 40..59 || x in 86..105 && y in 60..151
    private fun disc(x: Int, y: Int, radius: Int) = (x - 96) * (x - 96) + (y - 96) * (y - 96) < radius * radius
    private fun ring(x: Int, y: Int) = disc(x, y, 60) && !disc(x, y, 24)
    private fun plus(x: Int, y: Int) = x in 86..105 && y in 66..125 || x in 66..125 && y in 86..105

    private fun mix(from: Int, to: Int, part: Float): Int {
        var colour = 0xFF shl 24
        for (shift in intArrayOf(16, 8, 0)) {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            colour = colour or ((a + (b - a) * part).toInt() shl shift)
        }
        return colour
    }

    private val letterOnBlue = picture { x, y -> if (letter(x, y)) white else blue }
    private val redRingOnWhite = picture { x, y -> if (ring(x, y)) 0xFFE03020.toInt() else white }

    private fun ink(mark: FloatArray) = BooleanArray(mark.size) { mark[it] > .5f }

    private fun assertAlike(expected: FloatArray, actual: FloatArray) {
        val a = ink(expected)
        val b = ink(actual)
        val both = a.indices.count { a[it] && b[it] }
        val either = a.indices.count { a[it] || b[it] }
        assertTrue("$both of $either", both > .95f * either)
    }

    /** Where the plate would be, next to its corner. */
    private fun isOnPlate(glyph: FloatArray, size: Int = 39) = glyph[2 * size + 2] > .9f

    @Test fun aMarkIsFoundOnAPlainPlate() {
        val mark = requireNotNull(NotificationGlyphs.mark(letterOnBlue))
        val box = requireNotNull(GlyphGrid(96).bounds(ink(mark)))
        assertEquals(35f, box.left.toFloat(), 2f)
        assertEquals(20f, box.top.toFloat(), 2f)
        assertEquals(26f, box.width.toFloat(), 3f)
        assertEquals(56f, box.height.toFloat(), 3f)

        val glyph = NotificationGlyphs.draw(mark, 39)
        assertFalse("nothing but the mark", isOnPlate(glyph))
        assertTrue("which is ink", glyph[19 * 39 + 19] > .9f)
        val drawn = requireNotNull(GlyphGrid(39).bounds(ink(glyph)))
        assertTrue("as large as it can be", drawn.height >= 36)
    }

    @Test fun thePlateMayChangeItsColourOrShape() {
        val plain = requireNotNull(NotificationGlyphs.mark(letterOnBlue))
        val gradient = picture { x, y -> if (letter(x, y)) white else mix(0xFF20A0F0.toInt(), 0xFF6030D0.toInt(), y / 191f) }
        assertAlike(plain, requireNotNull(NotificationGlyphs.mark(gradient)))
        val yellow = picture { x, y -> if (letter(x, y)) 0xFFF0D020.toInt() else mix(0xFF2060E0.toInt(), 0xFF203080.toInt(), x / 191f) }
        assertAlike(plain, requireNotNull(NotificationGlyphs.mark(yellow)))
        val withGround = picture { x, y -> if (letter(x, y)) white else if (y >= 176) 0xFFF0D020.toInt() else blue }
        assertAlike(plain, requireNotNull(NotificationGlyphs.mark(withGround)))
        val smaller = picture { x, y -> if (letter(x, y)) white else if (x in 10..181 && y in 10..181) blue else 0 }
        assertNotNull(NotificationGlyphs.mark(smaller))
    }

    /** A black figure with a white belly, on white, and a red scarf that goes from side to side. */
    @Test fun aBellyStaysClosed() {
        val red = 0xFFD83830.toInt()
        val icon = picture { x, y ->
            when {
                !disc(x, y, 70) -> white
                y in 70..86 -> red
                y > 86 && disc(x, y - 24, 34) -> white
                else -> 0xFF000000.toInt()
            }
        }
        val glyph = NotificationGlyphs.draw(requireNotNull(NotificationGlyphs.mark(icon)), 39)
        val belly = 27 * 39 + 19
        assertTrue("the belly is free", glyph[belly] < .1f)
        assertTrue("and does not run out", GlyphGrid(39).filled(ink(glyph))[belly])
    }

    @Test fun aBodyBelongsToItsHead() {
        val icon = picture { x, y -> if (disc(x, y + 26, 44) || y >= 124 && x in 60..131) white else 0xFFE02020.toInt() }
        val mark = requireNotNull(NotificationGlyphs.mark(icon))
        assertTrue("the head", mark[35 * 96 + 48] > .9f)
        assertTrue("the body, which reaches the edge", mark[80 * 96 + 48] > .9f)
    }

    @Test fun aDotOfAnotherColourStays() {
        val icon = picture { x, y -> if (letter(x, y)) white else if (disc(x + 50, y + 40, 10)) 0xFFFFE600.toInt() else 0xFFF05A20.toInt() }
        assertTrue(requireNotNull(NotificationGlyphs.mark(icon))[28 * 96 + 23] > .9f)
    }

    @Test fun ofTwoSignsTheFirstIsShown() {
        fun cross(x: Int, y: Int) = x in 45..56 && y in 66..125 || x in 21..80 && y in 86..105
        fun frame(x: Int, y: Int) = x in 104..163 && y in 66..125 && (x !in 116..151 || y !in 78..113)
        val mark = requireNotNull(NotificationGlyphs.mark(picture { x, y -> if (cross(x, y) || frame(x, y)) white else blue }))
        val box = requireNotNull(GlyphGrid(96).bounds(ink(mark)))
        assertTrue("${box.left} ${box.width}", box.left + box.width < 48)
    }

    @Test fun bannersDoNotCount() {
        val yellow = 0xFFF0D020.toInt()
        val icon = picture { x, y -> if (letter(x, y)) white else if (y >= 160) (if (x in 60..130 && y in 170..180) white else yellow) else blue }
        assertAlike(requireNotNull(NotificationGlyphs.mark(letterOnBlue)), requireNotNull(NotificationGlyphs.mark(icon)))
    }

    /** Black hair and eyes stay dark, and the skin stays free. As a sign it would be one dark blob. */
    @Test fun facesArePrinted() {
        val black = 0xFF101010.toInt()
        val icon = picture { x, y ->
            when {
                !disc(x, y, 66) -> 0xFFF07090.toInt()
                y < 66 -> black
                disc(x + 24, y - 4, 9) || disc(x - 24, y - 4, 9) || x in 76..115 && y in 128..136 -> black
                else -> 0xFFFBE0C8.toInt()
            }
        }
        val mark = requireNotNull(NotificationGlyphs.mark(icon))
        assertTrue("the hair", mark[24 * 96 + 48] > .9f)
        assertTrue("an eye", mark[50 * 96 + 36] > .9f)
        assertTrue("the skin", mark[56 * 96 + 48] < .1f)
    }

    @Test fun thinLinesAndGapsCanBeSeen() {
        // A ring of two pixels, and a disc with a gap of one, on the sheet of the marks.
        fun sheet(isInk: (Float) -> Boolean) = FloatArray(96 * 96) {
            val x = it % 96 - 47.5f
            val y = it / 96 - 47.5f
            if (isInk(kotlin.math.sqrt(x * x + y * y))) 1f else 0f
        }
        val ring = NotificationGlyphs.draw(sheet { it in 38f..40f }, 42)
        assertTrue("${ring.sum()}", ring.sum() > 2 * Math.PI * 17 * 2.4)
        val gap = NotificationGlyphs.draw(sheet { it < 24f || it in 25.2f..42f }, 42)
        assertTrue("${gap.toList().subList(20 * 42, 20 * 42 + 21).min()}", gap.toList().subList(20 * 42, 20 * 42 + 21).drop(3).min() < .4f)
    }

    @Test fun drawingsAreTakenAsTheyAre() {
        // As in the pictures of Flyme: 60 by 66 pixels with a plate of 36.
        val pixels = IntArray(60 * 66) { val x = it % 60; val y = it / 60; if (x in 12..47 && y in 15..50 && !(x in 27..32 && y in 21..44)) white else 0 }
        val glyph = requireNotNull(NotificationGlyphs.drawn(GlyphPicture(60, 66, pixels), 39))
        val box = requireNotNull(GlyphGrid(39).bounds(ink(glyph)))
        assertEquals("12 dp of 13", 36, box.width)
        assertEquals(36, box.height)
        assertTrue(glyph[19 * 39 + 19] < .1f)
        assertTrue("its edges are sharp", glyph.count { it > .1f && it < .9f } < 60)
        assertNull(NotificationGlyphs.drawn(GlyphPicture(60, 66, IntArray(60 * 66)), 39))
    }

    @Test fun thePackIsRead() {
        fun zip(vararg files: Pair<String, String>) = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { zip ->
                for ((name, text) in files) {
                    zip.putNextEntry(java.util.zip.ZipEntry(name))
                    zip.write(text.toByteArray())
                }
            }
        }.toByteArray()
        val pack = GlyphPack.unpack(zip("qq.png" to "1", "mm.png" to "2", "packages.txt" to "com.a qq\ncom.b mm\ncom.c qq\n"))
        assertEquals(setOf("com.a", "com.b", "com.c"), pack.keys)
        assertEquals("1", pack.getValue("com.c").decodeToString())
        assertTrue("no table", GlyphPack.unpack(zip("qq.png" to "1")).isEmpty())
        assertTrue("no picture", GlyphPack.unpack(zip("packages.txt" to "com.a qq\n")).isEmpty())
        assertTrue("another name", GlyphPack.unpack(zip("../qq.png" to "1", "packages.txt" to "")).isEmpty())
        assertTrue("not a zip", GlyphPack.unpack(byteArrayOf(1, 2, 3)).isEmpty())
    }

    @Test fun compactMarksStandAlone() {
        val glyph = NotificationGlyphs.draw(requireNotNull(NotificationGlyphs.mark(redRingOnWhite)), 39)
        assertFalse("no plate", isOnPlate(glyph))
        assertTrue("the ring", glyph[19 * 39 + 6] > .9f)
        assertTrue("its hole", glyph[19 * 39 + 19] < .1f)
    }

    @Test fun aSignOnADiscIsCutOut() {
        val icon = picture { x, y -> if (plus(x, y)) white else if (disc(x, y, 64)) 0xFF30A060.toInt() else white }
        val glyph = NotificationGlyphs.draw(requireNotNull(NotificationGlyphs.mark(icon)), 39)
        assertFalse(isOnPlate(glyph))
        assertTrue(glyph[19 * 39 + 4] > .9f)
        assertTrue(glyph[19 * 39 + 19] < .1f)
    }

    @Test fun whatSaysNothingGivesNoMark() {
        assertNull("a plate", NotificationGlyphs.mark(picture { _, _ -> blue }))
        assertNull("a disc", NotificationGlyphs.mark(picture { x, y -> if (disc(x, y, 50)) white else blue }))
        assertNull("nothing", NotificationGlyphs.mark(picture { _, _ -> 0 }))
        assertNull("a photo", NotificationGlyphs.mark(photo()))
        assertNull("noise", NotificationGlyphs.mark(Random(5).let { random -> picture { _, _ -> random.colour() } }))
    }

    /** The same numbers wherever this runs. */
    private class Random(private var seed: Int) {
        private fun next(): Int {
            seed = ((seed.toLong() * 1103515245L + 12345L) and 0x7FFFFFFFL).toInt()
            return (seed ushr 16) and 0xFF
        }

        fun colour(): Int = (0xFF shl 24) or (next() shl 16) or (next() shl 8) or next()
    }

    /** Soft patches of many colours. */
    private fun photo(): GlyphPicture {
        val random = Random(1)
        val patches = Array(13) { IntArray(13) { random.colour() } }
        return picture { x, y ->
            val column = x / 16
            val row = y / 16
            val across = x % 16 / 16f
            mix(
                mix(patches[row][column], patches[row][column + 1], across),
                mix(patches[row + 1][column], patches[row + 1][column + 1], across),
                y % 16 / 16f
            )
        }
    }

    @Test fun smallIconsAreJudged() {
        assertEquals(Worth.GOOD, NotificationGlyphs.judge(picture { x, y -> if (letter(x, y)) white else 0 }))
        assertEquals("any colour will do", Worth.GOOD, NotificationGlyphs.judge(picture { x, y -> if (ring(x, y)) blue else 0 }))
        assertEquals(Worth.GOOD, NotificationGlyphs.judge(picture { x, y -> if (letter(x, y)) 0xFF shl 24 else 0 }))
        assertEquals(Worth.PLATE, NotificationGlyphs.judge(picture { x, y -> if (x in 8..183 && y in 8..183) 0xFF808080.toInt() else 0 }))
        assertEquals(Worth.PLATE, NotificationGlyphs.judge(picture { x, y -> if (disc(x, y, 80)) white else 0 }))
        assertEquals(Worth.MARKED_PLATE, NotificationGlyphs.judge(letterOnBlue))
        assertEquals(Worth.MARKED_PLATE, NotificationGlyphs.judge(redRingOnWhite))
        val twoTones = picture { x, y -> if (!ring(x, y)) 0 else if (x < 96) white else 0xFF102060.toInt() }
        assertEquals(Worth.COLOURED, NotificationGlyphs.judge(twoTones))
        assertEquals(Worth.BLANK, NotificationGlyphs.judge(picture { _, _ -> 0 }))
        assertEquals(Worth.BLANK, NotificationGlyphs.judge(picture { _, _ -> 0x20FFFFFF }))
    }

    @Test fun ownDrawingsFillTheirBox() {
        val glyph = requireNotNull(NotificationGlyphs.own(picture { x, y -> if (letter(x, y)) white else 0 }, 39))
        val box = requireNotNull(GlyphGrid(39).bounds(ink(glyph)))
        assertEquals(39, box.height)
        assertTrue("its shape stays", abs(box.width - 18) <= 1)
        val black = requireNotNull(NotificationGlyphs.own(picture { x, y -> if (letter(x, y)) 0xFF shl 24 else 0 }, 39))
        assertArrayEquals("only the alpha counts", glyph, black, 0f)
        assertNull(NotificationGlyphs.own(picture { _, _ -> 0 }, 39))
    }

    @Test fun layersNeedNoPlate() {
        val mark = requireNotNull(NotificationGlyphs.markOfLayer(picture { x, y -> if (letter(x, y)) 0xFFE03020.toInt() else 0 }))
        assertAlike(requireNotNull(NotificationGlyphs.mark(letterOnBlue)), mark)
        assertNull("a layer that is a whole icon", NotificationGlyphs.markOfLayer(letterOnBlue))
        assertNull(NotificationGlyphs.markOfLayer(picture { _, _ -> 0 }))
    }

    @Test fun everySizeIsFilledWithinItsBounds() {
        val slim = requireNotNull(NotificationGlyphs.mark(letterOnBlue))
        val compact = requireNotNull(NotificationGlyphs.mark(redRingOnWhite))
        val sign = picture { x, y -> if (plus(x, y)) white else 0 }
        for (size in intArrayOf(16, 26, 39, 46, 160)) {
            val glyphs = listOf(
                NotificationGlyphs.draw(slim, size), NotificationGlyphs.draw(compact, size), NotificationGlyphs.bubble(size),
                requireNotNull(NotificationGlyphs.cutOut(sign, size)), requireNotNull(NotificationGlyphs.own(sign, size))
            )
            for (glyph in glyphs) {
                assertEquals(size * size, glyph.size)
                assertTrue(glyph.all { it in 0f..1f })
                val share = glyph.count { it > .5f } / glyph.size.toFloat()
                assertTrue("$share at $size", share > .15f && share < .9f)
            }
        }
        assertArrayEquals(intArrayOf(0x00FFFFFF, 0x80FFFFFF.toInt(), white), NotificationGlyphs.white(floatArrayOf(0f, .5f, 1f)))
    }

    @Test fun namesGiveTheirFirstLetter() {
        assertEquals("微", NotificationGlyphs.letterOf("微信"))
        assertEquals("A", NotificationGlyphs.letterOf(" [alipay]"))
        assertEquals("1", NotificationGlyphs.letterOf("12306"))
        assertNull(NotificationGlyphs.letterOf(""))
        assertNull(NotificationGlyphs.letterOf("!? …"))
    }

    /** Far more time than it takes, to notice only when something goes round in circles. */
    @Test fun manyIconsTakeNoTime() {
        val icons = listOf(letterOnBlue, redRingOnWhite, photo(), picture { x, y -> if (plus(x, y)) white else blue }, picture { _, _ -> blue })
        val start = System.nanoTime()
        repeat(5) {
            for (icon in icons) {
                NotificationGlyphs.judge(icon)
                NotificationGlyphs.mark(icon)?.let { mark -> NotificationGlyphs.draw(mark, 39) }
            }
        }
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("$seconds s", seconds < 5.0)
    }

    @Test fun theSettingsSurviveBeingStored() {
        val config = StatusBarConfig(notifGlyphs = true, notifGlyphOwnFirst = false, notifGlyphSkip = "com.a,com.b")
        val read = StatusBarConfig.fromPreferences(MapPreferences(collectValues(config::writeTo)))
        assertTrue(read.notifGlyphs)
        assertFalse(read.notifGlyphOwnFirst)
        assertEquals("com.a,com.b", read.notifGlyphSkip)
        assertEquals(StatusBarConfig().activeFeatureCount() + 1, read.activeFeatureCount())

        val typed = StatusBarConfig.fromPreferences(MapPreferences(mapOf(PrefKeys.NOTIF_GLYPH_SKIP to " com.a ,com.b;com.a\n")))
        assertEquals("com.a,com.b", typed.notifGlyphSkip)
        assertFalse(typed.notifGlyphs)
        assertTrue(typed.notifGlyphOwnFirst)
    }
}
