package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundLightTest {
    @Test fun `what the system passes on counts more than what the view remembers`() {
        // Going to sleep on a light wallpaper: the battery still remembers the light background.
        assertEquals(listOf(0.75f, 0.5f, 0f), listOf(0.75f, 0.5f, 0f).map { BackgroundLight.intensityOf(it, 1f) })
        assertEquals(1f, BackgroundLight.intensityOf(1f, 0f))
    }

    @Test fun `without something usable the view is asked`() {
        for (passed in listOf(null, "0.5", 1, 0.5)) assertEquals(0.25f, BackgroundLight.intensityOf(passed, 0.25f))
        assertEquals(0f, BackgroundLight.intensityOf(null, null))
    }

    @Test fun `colours can always be mixed with it`() {
        assertEquals(0f, BackgroundLight.intensityOf(Float.NaN, 1f))
        assertEquals(1f, BackgroundLight.intensityOf(1.5f, 0f))
        assertEquals(0f, BackgroundLight.intensityOf(-0.5f, 1f))
    }
}
