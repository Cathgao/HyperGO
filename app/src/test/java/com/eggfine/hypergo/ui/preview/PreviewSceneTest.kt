package com.eggfine.hypergo.ui.preview

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewSceneTest {
    /** The sign and the unit differ between phones, and there are settings for both. */
    @Test
    fun `the sample of charging keeps the unit and turns the sign`() {
        assertEquals(-4_000_000, chargingCurrent(350_000))
        assertEquals(4_000_000, chargingCurrent(-350_000))
        assertEquals(-4_000, chargingCurrent(350))
        assertEquals(4_000, chargingCurrent(0))
    }
}
