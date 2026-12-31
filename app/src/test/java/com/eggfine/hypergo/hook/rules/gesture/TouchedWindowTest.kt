package com.eggfine.hypergo.hook.rules.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

/** The windows are those of a phone with the home screen, from the front to the back. */
class TouchedWindowTest {
    private class Window(
        val type: Int, val flags: Int = NOT_FOCUSABLE, val features: Int = 0, val mode: Int = FULLSCREEN,
        val isTouched: Boolean = true, val isLarge: Boolean = false
    )

    private fun isApp(vararg windows: Window): Boolean? {
        val verdict = TouchedWindow.Verdict()
        windows.any { verdict.add(TouchedWindow.isApp(it.type, it.flags, it.features, it.mode, it.isTouched, it.isLarge), it.features) }
        return verdict.isApp
    }

    private val home = Window(APP, flags = 0, isLarge = true)
    private val wallpaper = Window(WALLPAPER, flags = NOT_FOCUSABLE or NOT_TOUCHABLE, isLarge = true)

    @Test
    fun `an icon of the home screen is touched through all that only lies above it`() {
        assertEquals(true, isApp(home, wallpaper))
        assertEquals(true, isApp(
            Window(SCREEN_DECOR, flags = NOT_FOCUSABLE or NOT_TOUCHABLE, isLarge = true),
            Window(STATUS_BAR, isTouched = false),
            Window(SHADE, isTouched = false),
            Window(SHADE, flags = 0, features = NO_INPUT_CHANNEL, isLarge = true),
            Window(NAVIGATION_BAR, isTouched = false),
            home, wallpaper
        ))
    }

    /** The system still has the size from before it was scaled down, so it seems to lie below the touch. */
    @Test
    fun `the floating window itself is not in the way`() {
        assertEquals(true, isApp(Window(APP, flags = 0, mode = FREEFORM), home))
        assertEquals("nobody knows", null, isApp(Window(APP, flags = 0, mode = FREEFORM)))
    }

    @Test
    fun `what is in front of the apps keeps its touches`() {
        assertEquals(false, isApp(Window(SHADE, flags = 0, isLarge = true), home))
        assertEquals("a notification that comes up", false, isApp(Window(SHADE), home))
        assertEquals("a dialog of the system", false, isApp(Window(DIALOG, flags = 0, isTouched = false), home))
        assertEquals("a floating button", false, isApp(Window(OVERLAY), home))
        assertEquals("a video in a corner", false, isApp(Window(APP, flags = 0, mode = PINNED), home))
        assertEquals("nobody takes it", null, isApp(wallpaper))
    }

    @Test
    fun `gestures from the side go on, and whoever watches everything does not matter`() {
        assertEquals("closes the window, but going back still works", null, isApp(Window(NAVIGATION_BAR_PANEL, features = SPY), home))
        assertEquals("the shade is open", false, isApp(Window(NAVIGATION_BAR_PANEL, features = SPY), Window(SHADE, flags = 0, isLarge = true), home))
        assertEquals(true, isApp(Window(NAVIGATION_BAR_PANEL, features = SPY, isTouched = false), home))
        assertEquals(true, isApp(Window(NAVIGATION_BAR_PANEL, features = SPY, isLarge = true), home))
    }

    @Test
    fun `menus and dialogs of apps count as the app`() {
        assertEquals(true, isApp(Window(APP_MENU), home))
        assertEquals(true, isApp(Window(APP_DIALOG, flags = 0, isTouched = false), home))
    }

    private companion object {
        const val APP = 1
        const val APP_DIALOG = 2
        const val APP_MENU = 1000
        const val STATUS_BAR = 2000
        const val DIALOG = 2008
        const val WALLPAPER = 2013
        const val SCREEN_DECOR = 2024
        const val NAVIGATION_BAR = 2019
        const val NAVIGATION_BAR_PANEL = 2024
        const val OVERLAY = 2038
        const val SHADE = 2040

        const val NOT_FOCUSABLE = 0x8
        const val NOT_TOUCHABLE = 0x10
        const val NO_INPUT_CHANNEL = 1
        const val SPY = 4

        const val FULLSCREEN = 1
        const val PINNED = 2
        const val FREEFORM = 5
    }
}
