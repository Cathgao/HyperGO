package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OneHandedModesTest {
    private fun modes(hover: Boolean = false, key: Boolean = false, small: Boolean = false): OneHandedModes {
        val nav = GestureNavConfig(mBackEnabled = key).let { if (key) it.copy(mBackHold = KeyShortcut(KeyAction.HOVER)) else it }
        val config = SystemModulesConfig(gestureNav = nav, flyme = FlymeConfig(hover = hover), oneHanded = OneHandedConfig(enabled = small))
        return OneHandedModes(config.flyme.hover, config.flymeForButtons.hover, config.oneHanded.enabled)
    }

    @Test
    fun `mBack hovers while a swipe opens the small screen`() {
        val both = modes(key = true, small = true)
        assertTrue(both.swipes)
        assertFalse(both.hovers(isKey = false))
        assertTrue(both.hovers(isKey = true))
        assertTrue("neither ends the other one", both.allows(hovering = true) && both.allows(hovering = false))
    }

    @Test
    fun `a key alone leaves the swipe to others`() {
        val key = modes(key = true)
        assertFalse(key.swipes)
        assertTrue(key.hovers(isKey = true))
        assertTrue("a tile has nothing else to start", key.hovers(isKey = false))
    }

    @Test
    fun `hovering takes the swipe from the small screen`() {
        val config = modes(hover = true, small = true)
        assertTrue(config.hovers(isKey = false))
        assertFalse(config.allows(hovering = false))
    }

    @Test
    fun `the small screen alone never hovers`() {
        val small = modes(small = true)
        assertEquals(listOf(false, false), listOf(small.hovers(isKey = false), small.hovers(isKey = true)))
        assertFalse(small.allows(hovering = true))
    }
}
