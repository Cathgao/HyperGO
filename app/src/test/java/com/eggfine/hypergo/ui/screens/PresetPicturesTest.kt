package com.eggfine.hypergo.ui.screens

import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetPicturesTest {
    @Test fun `every preset has something to show`() {
        for (preset in HyperGoPreset.entries) {
            val after = preset.applyTo(ConfigSnapshot())
            assertTrue(preset.name, after.statusBar != StatusBarConfig() || mostChangedPages(after).isNotEmpty())
        }
    }

    @Test fun `the page with the most changes comes first`() {
        val changed = ConfigSnapshot().run {
            copy(system = system.copy(
                market = system.market.copy(skipSplashAd = true, blockPageAndSearchAds = true),
                packageInstaller = system.packageInstaller.copy(showExtendedApkInfo = true)
            ))
        }
        assertEquals(HyperGoSubPage.ADS, mostChangedPages(changed).first())
        assertEquals(2, mostChangedPages(changed).size)
        assertTrue(mostChangedPages(ConfigSnapshot()).isEmpty())
    }

    @Test fun `the picture of a preset keeps what has been set up already`() {
        val mine = ConfigSnapshot(StatusBarConfig(clockShowSeconds = true, dualRowEnabled = true))
        val shown = statusBarWith(HyperGoPreset.IPHONE_ISLAND, mine)
        assertTrue(shown.clockShowSeconds && shown.dualRowEnabled && shown.islandAlwaysOn)
    }
}
