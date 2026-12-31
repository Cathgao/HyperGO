package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.rules.systemui.notifcc.IconPress.Next
import org.junit.Assert.assertEquals
import org.junit.Test

class IconPressTest {
    private val press = IconPress(slop = 24f, longPress = 400)

    @Test fun aShortTapIsForTheIcon() {
        assertEquals(Next.KEEP, press.down(true, 100f, 900f))
        // No finger is quite still.
        assertEquals(Next.KEEP, press.move(108f, 912f, 40, true))
        assertEquals(Next.TAP, press.up(120))
        assertEquals(Next.PASS, press.move(0f, 0f, 0, true))
    }

    @Test fun besideTheIconNothingChanges() {
        assertEquals(Next.PASS, press.down(false, 100f, 300f))
        assertEquals(Next.PASS, press.move(100f, 200f, 40, true))
        assertEquals(Next.PASS, press.up(80))
        assertEquals(Next.PASS, press.cancel())
    }

    @Test fun theSliderGetsAFingerThatMovesOnce() {
        press.down(true, 100f, 900f)
        assertEquals(Next.GIVE, press.move(100f, 870f, 60, true))
        assertEquals(Next.PASS, press.move(100f, 850f, 70, true))
        assertEquals(Next.PASS, press.up(90))
    }

    @Test fun theSliderGetsAFingerThatHyperOsTakesForADrag() {
        press.down(true, 100f, 900f)
        assertEquals(Next.GIVE, press.drag())
        assertEquals(Next.PASS, press.up(90))
        // Otherwise the slider would wait forever for the end of the drag.
        press.down(true, 100f, 900f)
        press.open()
        assertEquals(Next.GIVE, press.drag())
    }

    @Test fun aLongPressDoesNotSwitch() {
        press.down(true, 100f, 900f)
        assertEquals(Next.KEEP, press.move(100f, 901f, 400, true))
        assertEquals(Next.KEEP, press.move(100f, 700f, 900, true))
        assertEquals(Next.KEEP, press.up(1000))
        press.down(true, 100f, 900f)
        assertEquals(Next.KEEP, press.up(400))
        // Pressed firmly, it comes sooner.
        press.down(true, 100f, 900f)
        assertEquals(Next.KEEP, press.open())
        assertEquals(Next.KEEP, press.up(200))
    }

    @Test fun aReleaseJustAfterTheLargeSliderOpenedDoesNotSwitch() {
        press.down(true, 100f, 900f)
        assertEquals(true, press.isHeld)
        // HyperOS was faster than the event of the finger, which is still from before the long press.
        press.open()
        assertEquals(false, press.isHeld)
        assertEquals(Next.KEEP, press.up(399))
        press.down(true, 100f, 900f)
        press.open()
        assertEquals(Next.KEEP, press.move(100f, 700f, 399, true))
    }

    @Test fun aSecondFingerIsForTheSliderUntilTheLargeOneIsOpen() {
        press.down(true, 100f, 900f)
        assertEquals(Next.GIVE, press.another())
        assertEquals(Next.PASS, press.another())
        press.down(true, 100f, 900f)
        press.open()
        assertEquals(Next.KEEP, press.another())
        assertEquals(Next.KEEP, press.move(100f, 700f, 900, true))
        assertEquals(Next.KEEP, press.up(1000))
        press.down(false, 100f, 300f)
        assertEquals(Next.PASS, press.another())
    }

    @Test fun withoutALongPressASlowFingerStillMovesTheSlider() {
        press.down(true, 100f, 900f)
        assertEquals(Next.KEEP, press.move(100f, 899f, 700, false))
        assertEquals(Next.GIVE, press.move(100f, 860f, 800, false))
    }

    @Test fun aCancelledTapIsForgotten() {
        press.down(true, 100f, 900f)
        assertEquals(Next.KEEP, press.cancel())
        assertEquals(Next.PASS, press.up(50))
    }
}
