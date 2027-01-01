package com.eggfine.hypergo.ui.preview

import com.eggfine.hypergo.hook.core.BatteryCurrent
import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewSceneTest {
    /** The sign and the unit differ between phones, and there are settings for both. */
    @Test
    fun `the sample of charging keeps the unit and turns the sign`() {
        fun sample(raw: Int, isMicro: Boolean, ratio: Int) = chargingCurrent(BatteryCurrent(raw, isMicro), ratio)
        assertEquals(BatteryCurrent(-4_000_000, isMicro = true), sample(350_000, isMicro = true, ratio = 0))
        assertEquals(BatteryCurrent(4_000_000, isMicro = true), sample(-350_000, isMicro = true, ratio = 0))
        assertEquals(BatteryCurrent(-4_000, isMicro = false), sample(350, isMicro = false, ratio = 0))
        assertEquals(BatteryCurrent(4_000, isMicro = false), sample(0, isMicro = false, ratio = 0))
    }

    @Test
    fun `the sample of charging is 4 A with a small current as well`() {
        fun milliamps(isMicro: Boolean, ratio: Int) = chargingCurrent(BatteryCurrent(-15_000, isMicro), ratio).milliamps(ratio)
        assertEquals("the unit is known", 4000f, milliamps(isMicro = true, ratio = 0), 0f)
        assertEquals("the user chose it", 4000f, milliamps(isMicro = false, ratio = 2), 0f)
        assertEquals(4000f, milliamps(isMicro = false, ratio = 1), 0f)
        assertEquals("the wrong choice shows", 4_000_000f, milliamps(isMicro = true, ratio = 1), 0f)
    }
}
