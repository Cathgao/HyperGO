package com.eggfine.hypergo.hook.rules.gesture

import org.junit.Assert.*
import org.junit.Test

class FlymeIndexInkTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val blue = 0xFF2F6FD0.toInt()
    private val sand = 0xFFF2E6D0.toInt()

    @Test fun theWallpaperIsBrightWhenMostOfItIsLight() {
        assertEquals(true, IndexInk.isBright(listOf(white to 100)))
        assertEquals(false, IndexInk.isBright(listOf(black to 100)))
        assertEquals(false, IndexInk.isBright(listOf(blue to 100)))
        assertEquals("pale but warm", true, IndexInk.isBright(listOf(sand to 60, blue to 40)))
    }

    /** `PrimaryColor.generateColorLight` of Flyme 12.7 */
    @Test fun theLimitsAreThoseOfFlyme() {
        assertEquals(false, IndexInk.isBright(listOf(white to 55, blue to 45)))
        assertEquals(true, IndexInk.isBright(listOf(white to 56, blue to 44)))
        assertEquals(true, IndexInk.isBright(listOf(white to 80, black to 20)))
        assertEquals("names cross the dark part", false, IndexInk.isBright(listOf(white to 79, black to 21)))
    }

    @Test fun aWallpaperWithoutColoursDecidesNothing() {
        assertNull(IndexInk.isBright(emptyList()))
        assertNull(IndexInk.isBright(listOf(white to 0)))
        assertFalse(IndexInk.isBright(null))
    }

    @Test fun theLettersFollowTheWallpaperAndWhatLiesOnIt() {
        assertTrue(IndexInk.isBlack(bright = true, dim = 0, backdrop = 0))
        assertFalse(IndexInk.isBlack(bright = false, dim = 0, backdrop = 0))
        // Black laid over a bright wallpaper by the user
        assertTrue(IndexInk.isBlack(bright = true, dim = 30, backdrop = 0))
        assertFalse(IndexInk.isBlack(bright = true, dim = 70, backdrop = 0))
        // And white over a dark one
        assertTrue(IndexInk.isBlack(bright = false, dim = 70, backdrop = 0xFFFFFF))
        assertFalse("above an app", IndexInk.isBlack(bright = false, dim = 45, backdrop = 0))
    }

    @Test fun allAppsStandInFourColumnsOnAPhone() {
        for (width in listOf(320f, 360f, 411f, 480f)) assertEquals("$width", 4, FlymeAppList.columns(width))
        assertEquals("on its side", 8, FlymeAppList.columns(914f))
        assertEquals("a tablet", 7, FlymeAppList.columns(800f))
    }
}
