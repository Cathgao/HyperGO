package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.rules.systemui.notifcc.FlymeSheetList.Kind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sheets of Flyme behind Wi-Fi, mobile data, Bluetooth and the other tiles. */
class FlymeSheetTest {
    private val shut = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f)
    private val open = floatArrayOf(1f, 1f, 1f, 0f, 1f, 1f)

    @Test
    fun `the sheet opens by the times of Flyme`() {
        val motion = SheetMotion()
        motion.start(true)
        motion.at(5000L)
        assertArrayEquals("the first picture is the start", shut, motion.now, 0f)
        motion.at(5100L)
        assertEquals("the card has gone", 0f, motion.now[3], 0f)
        assertEquals("the ground is there", 1f, motion.now[2], 0f)
        assertEquals("and what is on it only begins", 0f, motion.now[SheetMotion.NEW], 0f)
        assertTrue(motion.now[SheetMotion.SIZE] in .2f..1f)
        motion.at(5300L)
        assertEquals(1f, motion.now[SheetMotion.NEW], 1e-3f)
        motion.at(5350L)
        assertArrayEquals(open, motion.now, 1e-3f)
        motion.end()
        assertArrayEquals(open, motion.now, 0f)
    }

    @Test
    fun `the sheet turns into the card again`() {
        val motion = SheetMotion()
        motion.start(true)
        motion.end()
        motion.start(false)
        motion.at(0L)
        assertArrayEquals(open, motion.now, 0f)
        motion.at(40L)
        assertEquals("what is on the sheet goes at once", 0f, motion.now[SheetMotion.NEW], 0f)
        assertEquals("before the card comes", 0f, motion.now[3], 0f)
        motion.at(200L)
        assertEquals("the control centre is back", 0f, motion.now[SheetMotion.AWAY], 0f)
        motion.at(350L)
        assertArrayEquals(shut, motion.now, 1e-3f)
    }

    /** Somebody taps beside the sheet while it still opens. */
    @Test
    fun `the way back starts where the sheet is`() {
        val motion = SheetMotion()
        motion.start(true)
        motion.at(0L)
        motion.at(90L)
        val here = motion.now.copyOf()
        motion.start(false)
        motion.at(200L)
        assertArrayEquals(here, motion.now, 1e-6f)
        motion.at(550L)
        assertArrayEquals(shut, motion.now, 1e-3f)
        motion.reset()
        assertArrayEquals(shut, motion.now, 0f)
    }

    @Test
    fun `the sheet fits the screen`() {
        assertEquals(1107 to 1536, SheetMotion.size(1220, 2656, 3f))
        assertEquals("on its side", 1086 to 1021, SheetMotion.size(2656, 1220, 3f))
        assertEquals("not wider than a phone", 1100, SheetMotion.size(2200, 2500, 2.5f).first)
    }

    /** The speeds of the fan are few, and a sheet as high as the one of Wi-Fi would be half empty. */
    @Test
    fun `the sheet of another tile is as high as HyperOS says`() {
        assertEquals(1536, SheetMotion.height("wifi", 1134, 1536))
        assertEquals(1134, SheetMotion.height(FlymeSheets.OTHER, 1134, 1536))
        assertEquals("but not higher than the others", 1021, SheetMotion.height(FlymeSheets.OTHER, 1134, 1021))
        assertEquals("or as high as what is in it", -2, SheetMotion.height(FlymeSheets.OTHER, -2, 1536))
    }

    @Test
    fun `the ring goes on without a jump`() {
        val (start, sweep) = FlymeRing.arc(0f)
        assertEquals(-90f, start, 0f)
        assertEquals(0f, sweep, 0f)
        assertEquals(330f, FlymeRing.arc(.5f).first, 0f)
        assertEquals(FlymeRing.arc(.4999f).second, FlymeRing.arc(.5f).second, .1f)
        val (end, rest) = FlymeRing.arc(1f)
        assertEquals("two turns", 630f, end, 0f)
        assertEquals(0f, rest, 0f)
    }

    private fun list(kind: Kind, vararg items: String) = FlymeSheetList.arrange(
        kind, items.toList(), { !it.startsWith("#") }, { it.endsWith("*") }, { "[$it]" }
    )

    @Test
    fun `networks have the headings of Flyme`() {
        assertEquals(
            listOf("[saved]", "used*", "home*", "office*", "[nearby]", "cafe", "hotspot"),
            list(Kind.WIFI, "used*", "#saved", "home*", "office*", "#nearby", "hotspot", "cafe")?.let { it.dropLast(2) + it.takeLast(2).sorted() }
        )
        assertEquals(listOf("[nearby]", "cafe"), list(Kind.WIFI, "#nearby", "cafe"))
        assertEquals(listOf("[saved]", "used*"), list(Kind.WIFI, "used*"))
        assertNull("nothing to show", list(Kind.WIFI))
        assertNull(list(Kind.WIFI, "#nearby"))
    }

    @Test
    fun `the other lists keep their order`() {
        assertEquals(listOf("[paired]", "watch*", "car*"), list(Kind.BT, "watch*", "car*"))
        assertEquals("one heading is enough", listOf("[paired]", "watch*", "car*"), list(Kind.BT, "watch*", "#saved", "car*"))
        assertNull(list(Kind.BT))
        assertNull(list(Kind.CELL, "one*", "two", "#more"))
        assertNull("without the words", FlymeSheetList.arrange(Kind.BT, listOf("car"), { true }, { true }, { null }))
    }
}
