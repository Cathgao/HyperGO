package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.UpdaterConfig
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.Sharing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskySettingTest {
    private fun with(updater: UpdaterConfig) = ConfigSnapshot().let { it.copy(system = it.system.copy(updater = updater)) }
    private fun risksOf(updater: UpdaterConfig) = RiskySetting.entries.filter { it.isOn(with(updater).system) }

    @Test
    fun `looking for updates of another model is asked about`() {
        assertEquals(listOf(RiskySetting.OTHER_MODEL), risksOf(UpdaterConfig(spoofModDevice = "pandora")))
        // The versions alone still get the updates of this model.
        assertEquals(emptyList<RiskySetting>(), risksOf(UpdaterConfig(spoofAndroidVersion = "17", spoofOsVersion = "OS4.0.6.0.XBLCNXM")))
        assertEquals(emptyList<RiskySetting>(), risksOf(UpdaterConfig(spoofModDevice = "  ")))
    }

    @Test
    fun `it is also asked about when it comes from somebody else`() {
        val entry = SettingCatalog.entries.single { it.titleRes == R.string.spoof_device_codename_mod_device }
        val draft = Sharing.preview(SharedConfig(values = mapOf("upd_spoof_mod_device" to "pandora")), ConfigSnapshot())
        assertEquals(listOf(entry), draft.changes)
        assertFalse(entry in draft.selected)
        assertTrue(RiskySetting.OTHER_MODEL in draft.copy(selected = setOf(entry)).risks)
    }
}
