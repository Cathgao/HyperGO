package com.eggfine.hypergo.hook.rules.systemui.media

import com.eggfine.hypergo.hook.core.MediaProgress
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class MediaCardTest {
    private val size = 48

    private fun cover(pixel: (Int, Int) -> Int) = IntArray(size * size) { pixel(it % size, it / size) }

    private fun prepared(pixel: (Int, Int) -> Int) = cover(pixel).also { CoverTones.prepare(it, size, size) }

    private fun light(pixel: Int): Double {
        fun part(shift: Int): Double {
            val value = (pixel shr shift and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
    }

    /** How well white of the opacity of [ink] stands out on [ground]. */
    private fun contrast(ink: Int, ground: Int): Double {
        val share = (ink ushr 24) / 255.0
        fun part(shift: Int) = (255 * share + (ground shr shift and 0xFF) * (1 - share)).toInt() shl shift
        return (light(part(16) or part(8) or part(0)) + 0.05) / (light(ground) + 0.05)
    }

    @Test
    fun textStaysReadableOnEveryCover() {
        val covers = listOf<(Int, Int) -> Int>(
            { _, _ -> -1 },
            { _, _ -> 0xFFFFF000.toInt() },
            { _, _ -> 0xFF00FFFF.toInt() },
            { _, _ -> 0xFF00FF00.toInt() },
            { _, _ -> 0xFFFF00FF.toInt() },
            { x, _ -> if (x < size / 2) -1 else 0xFF000000.toInt() },
            { x, y -> if ((x / 4 + y / 4) % 2 == 0) -1 else 0xFFFF2020.toInt() },
            { _, _ -> 0xFF101010.toInt() }
        )
        for (cover in covers) for (ground in prepared(cover)) {
            assertTrue(contrast(MediaFace.TITLE, ground) >= 4.5)
            assertTrue(contrast(MediaFace.ARTIST, ground) >= 3.0)
            assertTrue(contrast(MediaFace.TIME, ground) >= 2.7)
        }
    }

    @Test
    fun backgroundIsSoftAndOpaque() {
        val sharp: (Int, Int) -> Int = { x, _ -> if (x < size / 2) -1 else 0xFF000000.toInt() }
        val made = prepared(sharp)
        assertTrue(made.all { it ushr 24 == 0xFF })
        val row = made.copyOfRange(0, size).map { it and 0xFF }
        assertTrue(row.zipWithNext().all { (a, b) -> a >= b && a - b < 25 })
        // The edges stay as bright as they were instead of fading into the dark around the picture.
        assertEquals(row[0], row[4])
    }

    @Test
    fun darkCoversLoseLessThanBrightOnes() {
        val dark = cover { _, _ -> 0xFF202020.toInt() }
        assertTrue(CoverTones.share(dark) > CoverTones.share(cover { _, _ -> -1 }))
        // A few bright spots do not darken the whole picture.
        val spots = cover { x, y -> if (x < 6 && y < 6) -1 else 0xFF202020.toInt() }
        assertEquals(CoverTones.share(dark), CoverTones.share(spots), 0f)
    }

    @Test
    fun transparentPartsBecomeBlack() = assertTrue(prepared { _, _ -> 0x00FFFFFF }.all { it and 0xFFFFFF == 0 })

    @Test
    fun waveStaysOnItsLineAtBothEndsAndWhilePaused() {
        val width = 120f
        for (step in 0..20) {
            val moved = step * Wave.LENGTH / 20
            assertEquals(0f, Wave.offset(0f, width, moved, 1f), 0.001f)
            assertEquals(0f, Wave.offset(width, width, moved, 1f), 0.001f)
            for (x in 0..120) {
                assertTrue(abs(Wave.offset(x.toFloat(), width, moved, 1f)) <= Wave.HEIGHT)
                assertEquals(0f, Wave.offset(x.toFloat(), width, moved, 0f), 0f)
            }
        }
        assertTrue((0..120).any { abs(Wave.offset(it.toFloat(), width, 0f, 1f)) > Wave.HEIGHT * 0.9f })
        // At the very start of a song there is no room for it.
        assertEquals(0f, Wave.offset(0f, 0f, 0f, 1f), 0f)
    }

    @Test
    fun waveComesAndGoesGently() {
        var swing = 0f
        repeat(10) { swing = Wave.towards(swing, true, 16, 320f) }
        assertEquals(0.5f, swing, 0.001f)
        repeat(30) { swing = Wave.towards(swing, false, 16, 320f) }
        assertEquals(0f, swing, 0f)
    }

    @Test
    fun hyperOsKeepsItsCardUntilSomethingIsChosen() {
        assertFalse(NotifAndControlCenterConfig().changesMediaCard)
        assertTrue(NotifAndControlCenterConfig(mediaHideOutput = true).changesMediaCard)
        assertTrue(NotifAndControlCenterConfig(mediaProgress = MediaProgress.LINE).changesMediaCard)
        assertEquals(MediaProgress.SYSTEM, MediaProgress.clean(7))
        assertEquals(MediaProgress.WAVE, MediaProgress.clean(2))
    }

    private fun Fades<String>.at(now: Long, isAnimated: Boolean = true) = buildList { each(now, isAnimated) { item, share -> add(item to share) } }

    @Test
    fun firstCoverIsThereAtOnce() {
        val fades = Fades<String>(400f)
        fades.add("a", 1000)
        assertEquals(listOf("a" to 1f), fades.at(1000))
        assertFalse(fades.isMoving)
        fades.clear()
        fades.add("b", 5000)
        assertEquals(listOf("b" to 1f), fades.at(5000))
    }

    @Test
    fun skippingDuringAFadeGoesOnFromThere() {
        val fades = Fades<String>(400f)
        fades.add("a", 0)
        fades.add("b", 1000)
        assertEquals(listOf("a" to 1f, "b" to 0.5f), fades.at(1200))
        fades.add("c", 1200)
        assertEquals(listOf("a" to 1f, "b" to 0.5f, "c" to 0f), fades.at(1200))
        assertEquals(listOf("a" to 1f, "b" to 0.75f, "c" to 0.25f), fades.at(1300))
        assertEquals(listOf("b" to 1f, "c" to 0.5f), fades.at(1400))
        assertEquals(listOf("c" to 1f), fades.at(1600))
        assertFalse(fades.isMoving)
    }

    @Test
    fun coversDoNotPileUpOutOfSight() {
        val fades = Fades<String>(400f)
        for (i in 0..50) fades.add("$i", i * 1000L)
        assertEquals(listOf("49" to 1f, "50" to 0f), fades.at(50_000))
    }

    @Test
    fun coversChangeAtOnceWithoutAnimations() {
        val fades = Fades<String>(400f)
        fades.add("a", 0)
        fades.add("b", 1000)
        assertEquals(listOf("b" to 1f), fades.at(1000, isAnimated = false))
        assertFalse(fades.isMoving)
    }
}
