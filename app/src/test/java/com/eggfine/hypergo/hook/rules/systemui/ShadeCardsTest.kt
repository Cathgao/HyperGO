package com.eggfine.hypergo.hook.rules.systemui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeCards
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.flymeDestination
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The notifications of Flyme. Pixels are those of a screen with three to a dp. */
class ShadeCardsTest {
    @Test
    fun `less of what is behind a card shows where nothing blurs it`() {
        assertEquals(0xB2FFFFFF.toInt(), ShadeCards.ground(isDark = false, isBlurred = true))
        assertEquals(0xB21A1A1A.toInt(), ShadeCards.ground(isDark = true, isBlurred = true))
        assertEquals(0xE6FFFFFF.toInt(), ShadeCards.ground(isDark = false, isBlurred = false))
        assertEquals(0xE61A1A1A.toInt(), ShadeCards.ground(isDark = true, isBlurred = false))
    }

    @Test
    fun `cards on the lock screen keep their colour, also without blur`() {
        assertFalse(ShadeCards.isPainted(isBlurred = false, isLocked = true, isFocus = false))
        assertTrue(ShadeCards.isPainted(isBlurred = false, isLocked = false, isFocus = false))
        assertTrue("another effect paints the lock screen then", ShadeCards.isPainted(isBlurred = true, isLocked = false, isFocus = false))
        for (isBlurred in listOf(true, false)) assertFalse("focus", ShadeCards.isPainted(isBlurred, isLocked = false, isFocus = true))
    }

    @Test
    fun `a size changes with the switch and back`() {
        val native = 42
        val flyme = 60
        assertEquals(flyme, ShadeCards.size(native, native, flyme, isOn = true))
        assertEquals("read once more", flyme, ShadeCards.size(flyme, native, flyme, isOn = true))
        assertEquals(native, ShadeCards.size(flyme, native, flyme, isOn = false))
        assertEquals("never touched", native, ShadeCards.size(native, native, flyme, isOn = false))
    }

    @Test
    fun `a card that drops in from above keeps its corners`() {
        assertEquals(72, ShadeCards.corner(native = 72, flyme = 84, isOn = true, dropsIn = true))
        assertEquals(84, ShadeCards.corner(native = 72, flyme = 84, isOn = true, dropsIn = false))
        assertEquals(72, ShadeCards.corner(native = 72, flyme = 84, isOn = false, dropsIn = false))
    }

    @Test
    fun `a size of its own stays, as on a small screen`() {
        for (isOn in listOf(true, false)) assertEquals(17, ShadeCards.size(17, 42, 60, isOn))
    }

    @Test
    fun `the list ends where the button begins`() {
        assertEquals(396, ShadeCards.inset(native = 2 * 198 + 198, below = 198, height = 198))
        assertEquals("no button, or on its side", 20, ShadeCards.inset(native = 20, below = 198, height = 198))
    }

    @Test
    fun `it is off until somebody turns it on, and old backups leave it off`() {
        assertFalse(ConfigSnapshot().system.notifCc.shadeCards)
        assertFalse(configOf(mapOf("ncc_shade_wallpaper" to true)).system.notifCc.shadeCards)
        val on = configOf(mapOf("ncc_shade_cards" to true))
        assertTrue(on.system.notifCc.shadeCards && on.system.notifCc.isAnyActive())
        assertEquals(on, configOf(on.toValues()))
    }

    @Test
    fun `it is found on the page of the notification shade`() {
        val entry = SettingCatalog.entries.single { it.titleRes == R.string.fly_shade_cards }
        assertEquals(HyperGoSubPage.FLYME_SHADE, flymeDestination(entry))
        assertEquals(RestartScope.SYSTEM_UI, entry.scope)
    }
}
