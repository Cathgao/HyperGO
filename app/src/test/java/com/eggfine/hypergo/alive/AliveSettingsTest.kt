package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.ui.FakeApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AliveSettingsTest {
    @Test
    fun `it is in use once the user chose something`() {
        val settings = AliveSettings.of(FakeApp())
        assertFalse(settings.isUsed)
        // A file that arrived.
        settings.change { }
        assertFalse(settings.isUsed)
        settings.change { putInt(PhotoSetup.LOCK, 0) }
        assertTrue(settings.isUsed)
    }
}
