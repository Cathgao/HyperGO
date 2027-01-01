package com.eggfine.hypergo.hook.rules.systemui.notifcc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HiddenLooksTest {
    private val hidden = Look(8, 0f)
    private val shown = Look(0, 1f)
    private val looks = HiddenLooks<Any>(hidden)
    private val view = Any()

    @Test fun whatWeHaveNotHiddenStaysAsItIs() {
        assertNull(looks.release(view, shown))
        // As while a privacy prompt takes the place of the carrier.
        assertNull(looks.release(view, hidden))
    }

    @Test fun aViewComesBackAsItWas() {
        looks.keep(view, Look(4, 0.5f))
        assertEquals(Look(4, 0.5f), looks.release(view, hidden))
        assertNull(looks.release(view, hidden))
    }

    @Test fun whatTheSystemHidItselfStaysHidden() {
        looks.keep(view, hidden)
        assertEquals(hidden, looks.release(view, hidden))
    }

    @Test fun hidingAgainDoesNotTakeOurOwnLookForTheOneOfTheSystem() {
        looks.keep(view, shown)
        looks.keep(view, hidden)
        assertEquals(shown, looks.release(view, hidden))
    }

    @Test fun whatTheSystemSetsMeanwhileCounts() {
        looks.keep(view, shown)
        // The prompt comes: the system hides the view, which looks just as if we had.
        looks.keep(view, hidden, isVisibilitySet = true)
        assertEquals(Look(8, 1f), looks.release(view, hidden))

        looks.keep(view, shown)
        looks.keep(view, hidden, isAlphaSet = true)
        assertEquals(Look(0, 0f), looks.release(view, hidden))
    }

    @Test fun whatNoLongerLooksHiddenIsFromTheSystem() {
        looks.keep(view, Look(0, 0f))
        // The control center fades in while the view is gone.
        looks.keep(view, Look(8, 0.7f))
        assertEquals(Look(0, 0.7f), looks.release(view, hidden))
        looks.keep(view, Look(0, 0f))
        assertEquals(shown, looks.release(view, Look(8, 1f)))
    }

    @Test fun aViewMadeAnewHasNothingFromTheOneBefore() {
        looks.keep(view, Look(4, 0.5f))
        val next = Any()
        assertNull(looks.release(next, shown))
        looks.keep(next, shown)
        assertEquals(shown, looks.release(next, hidden))
        assertEquals(Look(4, 0.5f), looks.release(view, hidden))
    }
}
