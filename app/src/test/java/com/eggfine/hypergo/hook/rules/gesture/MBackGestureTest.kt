package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.SettingReader
import com.eggfine.hypergo.hook.core.SettingWriter
import com.eggfine.hypergo.hook.rules.gesture.MBackGesture.Trigger
import org.junit.Assert.*
import org.junit.Test

class MBackGestureTest {
    private fun down() = MBackGesture().apply { down(100f, 450f, 1000L, 400, 10) }

    @Test fun shortContactOnlyFiresOnUp() {
        val press = down()
        press.move(106f, 458f)
        assertNull(press.hold(1399))
        assertEquals(Trigger.TAP, press.up(99f, 448f, 1399))
        assertNull(press.hold(1500))
        assertNull(press.up(99f, 448f, 1510))
    }

    @Test fun heldContactFiresOnceEvenIfUpIsDelayed() {
        val press = down()
        assertEquals(Trigger.HOLD, press.hold(1400))
        assertNull(press.hold(2000))
        assertNull(press.up(100f, 450f, 2400))
        assertFalse(press.waiting)
        assertEquals(Trigger.HOLD, down().up(100f, 450f, 1400))
    }

    @Test fun swipesCannotComeBackAndBecomeTaps() {
        for ((x, y) in listOf(100f to 439f, 111f to 450f, 89f to 450f, 100f to 461f, 108f to 458f)) {
            val press = down()
            press.move(x, y)
            press.move(100f, 450f)
            assertNull(press.hold(1500))
            assertNull(press.up(100f, 450f, 1700))
            assertNull(down().up(x, y, 1070))
        }
    }

    @Test fun cancelledContactCannotFireAndNextContactUsesItsOwnDeadline() {
        val press = down()
        press.cancel()
        assertNull(press.hold(1900))
        assertNull(press.up(100f, 450f, 2000))
        press.down(120f, 460f, 2200, 800, 12)
        assertEquals(3000L, press.deadline)
        assertNull(press.hold(2600))
        assertEquals(Trigger.TAP, press.up(120f, 460f, 2900))
    }

    @Test fun shapeFitsShortEdgeSmallWindowsAndLargeScreens() {
        assertEquals(240f, MBackPill.width(3f, 1080f), .01f)
        assertEquals(240f, MBackPill.width(3f, 2424f), .01f)
        assertEquals(80f, MBackPill.width(1f, 1200f), .01f)
        assertEquals(64f, MBackPill.width(1f, 64f), .01f)
        assertEquals(300, GestureNavConfig(mBackHold = KeyShortcut(KeyAction.HOME)).mBackTimeout)
        assertEquals(500, GestureNavConfig().mBackTimeout)
        assertEquals(620, GestureNavConfig(mBackHoldMs = 620).mBackTimeout)
        for (h in 8..48) {
            val center = MBackPill.centerY(h.toFloat(), 1f)
            val radius = MBackPill.HEIGHT_DP * .5f
            assertTrue(center - radius >= 0 && center + radius <= h)
        }
    }

    @Test fun unrelatedGestureSettingsAreRestoredWhenDisabled() {
        val base = GestureNavConfig(hideGestureBar = true, gestureBarBounce = true, customGestureBarSize = true)
        val on = base.copy(mBackEnabled = true)
        assertFalse(on.gestureBarHidden)
        assertTrue(on.isAnyActive())
        assertTrue(on.copy(mBackEnabled = false).gestureBarHidden)
        assertEquals(base, on.copy(mBackEnabled = false))
    }

    @Test fun olderBackupsAndUnknownActionsUseSafeDefaults() {
        for (sp in listOf(emptyMap(), mapOf("nav_mback_tap" to "unknown", "nav_mback_hold" to "old"))) {
            val nav = GestureNavConfig().stored(SettingReader(MapPreferences(sp)))
            assertFalse(nav.mBackEnabled)
            assertEquals(KeyShortcut(KeyAction.BACK), nav.mBackTap)
            assertEquals(KeyShortcut(KeyAction.ASSISTANT), nav.mBackHold)
        }
    }

    private val choices = KeyTrigger.MBACK_TAP.actions.map { KeyShortcut(it, if (it == KeyAction.APP) "com.a.b" else "") }

    @Test fun assignmentsAreIndependentAndMayBeIdenticalOrDisabled() {
        for (tap in choices) for (hold in choices) {
            val nav = GestureNavConfig(mBackEnabled = true, mBackTap = tap, mBackHold = hold, mBackHaptics = false)
            val prefs = collectValues { nav.stored(SettingWriter(it)) }
            assertEquals(nav, GestureNavConfig().stored(SettingReader(MapPreferences(prefs))))
        }
    }

    @Test fun restrictedActionsAndExplicitNoneStayDisabled() {
        assertFalse(KeyAction.NONE.allowed(0, 0))
        assertFalse(KeyAction.HOME.allowed(0x00200000, 0))
        assertTrue(KeyAction.BACK.allowed(0x00200000, 0))
        assertFalse(KeyAction.BACK.allowed(0x00400000, 0))
        assertFalse(KeyAction.RECENTS.allowed(0x01000000, 0))
        assertFalse(KeyAction.ASSISTANT.allowed(0x02000000, 0))
        assertFalse(KeyAction.CONTROL_CENTER.allowed(0, 1))
        assertTrue(KeyAction.NOTIFICATIONS.allowed(0, 1))
        assertFalse(KeyAction.NOTIFICATIONS.allowed(0, 4))
        assertFalse(KeyAction.CONTROL_CENTER.allowed(0x00010000, 0))
        // Nothing may leave an app that is pinned to the screen.
        for (action in listOf(KeyAction.APP, KeyAction.CAMERA)) assertFalse(action.allowed(0x00200000, 0))
        assertFalse(KeyAction.XIAOAI.allowed(0x02000000, 0))
        assertTrue(KeyAction.FLASHLIGHT.allowed(0x03e10000, 7))
    }

    @Test fun thePillIsPlainWhiteOrBlack() {
        assertEquals(0xffffffff.toInt(), mBackInk(0xccffffff.toInt()))
        assertEquals(0xffffffff.toInt(), mBackInk(0xfff2f2f2.toInt()))
        assertEquals(0xff000000.toInt(), mBackInk(0x99000000.toInt()))
        assertEquals(0xff000000.toInt(), mBackInk(0xff333333.toInt()))
        // On the way from one to the other it passes through grey, and a hidden bar stays hidden.
        val grey = mBackInk(0xff7f7f7f.toInt())
        assertEquals(255, grey ushr 24)
        assertTrue((grey and 255) in 100..155)
        assertEquals(0, mBackInk(0) ushr 24)
    }
}
