package com.eggfine.hypergo.hook.rules.systemui.notifcc

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlymeGlyphsTest {
    /** As the pack is made: each plane as its difference from the one before. */
    private fun film(width: Int, height: Int, inked: Boolean, frames: List<List<ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        val head = DataOutputStream(out)
        head.writeShort(width)
        head.writeShort(height)
        head.writeShort(frames.size)
        head.writeByte(if (inked) 2 else 1)
        DeflaterOutputStream(head).use { body ->
            val before = List(if (inked) 2 else 1) { ByteArray(width * height) }
            for (planes in frames) for ((plane, old) in planes.zip(before)) {
                body.write(ByteArray(plane.size) { (plane[it] - old[it]).toByte() })
                plane.copyInto(old)
            }
        }
        return out.toByteArray()
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun framesComeBackAsTheyWere() {
        val frames = listOf(listOf(bytes(0, 255)), listOf(bytes(200, 10)), listOf(bytes(200, 0)))
        val reader = FilmReader(film(2, 1, false, frames))
        assertEquals(3, reader.count)
        assertNull(reader.ink)
        for (planes in frames) {
            assertTrue(reader.next())
            assertArrayEquals(planes[0], reader.alpha)
        }
        assertFalse(reader.next())
        assertEquals(2, reader.at)
    }

    @Test fun filmsWithTheirOwnShadesKeepThem() {
        val frames = listOf(listOf(bytes(255), bytes(80)), listOf(bytes(128), bytes(255)))
        val reader = FilmReader(film(1, 1, true, frames))
        for (planes in frames) {
            reader.next()
            assertArrayEquals(planes[0], reader.alpha)
            assertArrayEquals(planes[1], reader.ink)
        }
    }

    @Test(expected = IllegalArgumentException::class) fun nonsenseIsNoFilm() {
        FilmReader(film(0, 4, false, emptyList()))
    }

    private fun zip(vararg names: String) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for (name in names) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(name.toByteArray())
            }
        }
    }.toByteArray()

    @Test fun onlyTheRightFileIsTaken() {
        assertEquals(setOf("wifi.png", "bell.a8", "clock.ttf"), FlymeFiles.unpack(zip("wifi.png", "bell.a8", "clock.ttf")).keys)
        assertTrue(FlymeFiles.unpack(zip("wifi.png", "../wifi.png")).isEmpty())
        assertTrue(FlymeFiles.unpack(zip("sounds.png")).isEmpty())
        assertTrue(FlymeFiles.unpack("no zip".toByteArray()).isEmpty())
    }

    @Test fun tilesOfHyperOsHaveTheNamesOfFlyme() {
        assertEquals("mobile", FlymeFiles.nameOf("cell"))
        assertEquals("location", FlymeFiles.nameOf("gps"))
        assertEquals("dark", FlymeFiles.nameOf("night"))
        assertEquals("night", FlymeFiles.nameOf("papermode"))
        assertEquals("share", FlymeFiles.nameOf("custom(com.miui.mishare.connectivity/.tile.MiShareTileService)"))
        assertEquals("cast", FlymeFiles.nameOf("custom(com.milink.service/com.milink.ui.service.MiLinkTileService)"))
        assertEquals("screenrecord", FlymeFiles.nameOf("custom(com.miui.screenrecorder/.service.QuickService)"))
        // The one of an app that has nothing to do with Flyme keeps its own picture.
        assertNull(FlymeFiles.nameOf("custom(com.example/.Tile)"))
    }

    @Test fun lunarDaysReadAsInACalendar() {
        assertEquals("农历九月十八", FlymeDates.lunar(9, 18, false))
        assertEquals("农历正月初一", FlymeDates.lunar(1, 1, false))
        assertEquals("农历闰六月初十", FlymeDates.lunar(6, 10, true))
        assertEquals("农历冬月二十", FlymeDates.lunar(11, 20, false))
        assertEquals("农历腊月廿九", FlymeDates.lunar(12, 29, false))
        assertEquals("农历腊月三十", FlymeDates.lunar(12, 30, false))
    }

    /** From one panel to the other, the colour behind them goes along with the finger. */
    @Test
    fun theBackdropFollowsTheSwipe() {
        assertEquals(1f, FlymeBackdrop.share(1f, 1f, 0f), 0f)
        assertEquals(.5f, FlymeBackdrop.share(1f, 1f, .5f), 1e-6f)
        assertEquals(0f, FlymeBackdrop.share(1f, 1f, 1f), 0f)
        assertEquals("closed", 0f, FlymeBackdrop.share(0f, 0f, null), 0f)
        assertEquals("only this one", 1f, FlymeBackdrop.share(.4f, 0f, null), 0f)
    }
}
