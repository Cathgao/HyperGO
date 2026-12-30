package com.eggfine.hypergo.hook.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The table that changes one length of the control centre. Android refuses it whole when a size in it is wrong. */
class ResTableTest {
    private val name = "control_center_universal_corner_radius"
    private val table = ResTable.length(0x7f0700b3, "miui.systemui.plugin", name, 36)
    private val data = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)

    private fun chunks(from: Int, until: Int): List<Triple<Int, Int, Int>> {
        val found = mutableListOf<Triple<Int, Int, Int>>()
        var at = from
        while (at < until) {
            found += Triple(data.getShort(at).toInt(), at, data.getInt(at + 4))
            at += data.getInt(at + 4)
        }
        assertEquals("the chunks end where they should", until, at)
        return found
    }

    @Test
    fun `every chunk is as long as it says`() {
        assertEquals(2, data.getShort(0).toInt())
        assertEquals(table.size, data.getInt(4))
        val (values, app) = chunks(12, table.size)
        assertEquals(1, values.first)
        assertEquals(0x200, app.first)
        assertEquals(0x7f, data.getInt(app.second + 8))
        val inside = chunks(app.second + 288, table.size)
        assertEquals(listOf(1, 1, 0x202), inside.take(3).map { it.first })
        assertTrue(inside.drop(3).all { it.first == 0x201 })
        assertEquals("the types", inside[0].second, app.second + data.getInt(app.second + 268))
        assertEquals("the names", inside[1].second, app.second + data.getInt(app.second + 276))
        assertTrue(table.toString(Charsets.US_ASCII).contains(name))
    }

    @Test
    fun `the length is the only one and the same on all screens`() {
        val app = chunks(12, table.size)[1]
        val all = chunks(app.second + 288, table.size).filter { it.first == 0x201 }
        val widths = all.map { (_, at, size) ->
            assertEquals(7, data.get(at + 8).toInt())
            assertEquals(0xb4, data.getInt(at + 12))
            val starts = at + data.getShort(at + 2)
            for (i in 0 until 0xb3) assertEquals(-1, data.getInt(starts + 4 * i))
            assertEquals(0, data.getInt(starts + 4 * 0xb3))
            val entry = at + data.getInt(at + 16)
            assertEquals(size, entry - at + 16)
            assertEquals("a length", 5, data.get(entry + 11).toInt())
            assertEquals("36 dp", 36 shl 8 or 1, data.getInt(entry + 12))
            data.getShort(at + 20 + 30).toInt()
        }
        // The ones that the app has values of its own for must be among them.
        assertTrue(widths.containsAll(listOf(0, 304, 340)))
        assertEquals(widths.sorted().distinct(), widths)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no nonsense`() {
        ResTable.length(0x7f000001, "a", "b", 1)
    }
}
