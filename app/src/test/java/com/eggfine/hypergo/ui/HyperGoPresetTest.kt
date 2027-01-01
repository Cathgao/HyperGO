package com.eggfine.hypergo.ui

import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.share.Sharing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperGoPresetTest {
    private val fresh = ConfigSnapshot()

    @Test fun adFreeTurnsOnThePageOfAdsAndNothingElse() {
        val page = SettingCatalog.onPage(HyperGoSubPage.ADS).toSet()
        val changed = Sharing.preview(HyperGoPreset.AD_FREE, fresh).changes
        assertEquals(page, changed.toSet())
        assertEquals(fresh, page.fold(HyperGoPreset.AD_FREE.applyTo(fresh)) { config, entry -> entry.copyInto(config, fresh) })
    }

    @Test fun theInstallPresetHasNoAds() {
        assertTrue(Sharing.preview(HyperGoPreset.FREE_INSTALL, fresh).changes.none { it.isOnPage(HyperGoSubPage.ADS) })
    }

    @Test fun theListShowsAllThatAPresetChanges() {
        val own = fresh.copy(
            statusBar = fresh.statusBar.copy(clockSegmentsEnabled = true, clockGeekMode = true, netSpeedStyle = 2, wifiCustomIconStyle = 1),
            system = fresh.system.copy(market = fresh.system.market.copy(skipSplashAd = true))
        )
        for (preset in HyperGoPreset.entries) for (config in listOf(fresh, own)) {
            val draft = Sharing.preview(preset, config)
            assertEquals(preset.name, preset.applyTo(config), draft.result)
            assertEquals(draft.changes.size, draft.count)
        }
    }

    @Test fun whatIsTakenOutStaysAsItWas() {
        val draft = Sharing.preview(HyperGoPreset.AD_FREE, fresh)
        val left = draft.changes.first()
        val result = draft.copy(selected = draft.selected - left).result
        assertTrue(!left.differs(result, fresh))
        assertEquals(listOf(left), draft.changes.filter { it.differs(result, draft.imported) })
    }

    @Test fun aSecondTimeThereIsNothingToChange() {
        for (preset in HyperGoPreset.entries) assertTrue(preset.name, Sharing.preview(preset, preset.applyTo(fresh)).changes.isEmpty())
    }

    @Test fun risksWouldBeAskedAboutUnlessTheyAreTakenOut() {
        for (preset in HyperGoPreset.entries) Sharing.preview(preset, fresh).let { draft ->
            assertEquals(preset.name, RiskySetting.entries.filter { it.isOn(draft.imported.system) }.toSet(), draft.risks.toSet())
        }
        val risky = fresh.copy(system = fresh.system.copy(updater = fresh.system.updater.copy(disableOtaValidate = true)))
        val changes = SettingCatalog.shareEntries.filter { it.differs(fresh, risky) }
        val draft = Sharing.preview(HyperGoPreset.AD_FREE, fresh).copy(imported = risky, changes = changes, selected = changes.toSet())
        assertEquals(1, draft.risks.size)
        assertTrue(draft.copy(selected = emptySet()).risks.isEmpty())
    }
}
