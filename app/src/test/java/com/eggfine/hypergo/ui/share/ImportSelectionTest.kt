package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.SavedLook
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.*
import org.junit.Test

class ImportSelectionTest {
    private fun config(look: MyDeviceConfig) = ConfigSnapshot().run {
        copy(system = system.copy(myDevice = look))
    }
    private val mine = config(MyDeviceConfig(
        enabled = true, scene = DeviceScene.DUST, backgroundColors = listOf(1, 2, 3, 4),
        savedLooks = listOf(SavedLook("Mine", "{}"))
    ))
    private val other = config(MyDeviceConfig(
        enabled = true, scene = DeviceScene.LINES, backgroundColors = listOf(5, 6, 7, 8),
        hideWarranty = true, titleColorStart = 0x885544
    ))
    private val backup = BackupContent(mapOf("festive_enabled" to false), 1L)

    @Test fun advancedLabelAndShadeDateCanBeImportedIndependently() {
        val sb = mine.statusBar.copy(
            fiveGa = FiveGaStyle(true, 70, 95, 50, 15),
            centerShadeClock = true, centerShadeDatePattern = "M/d {lunar}"
        )
        val incoming = mine.copy(statusBar = sb)
        val rows = SettingCatalog.backupEntries.filter { it.differs(mine, incoming) }
        val all = ImportDraft(current = mine, imported = incoming, changes = rows, selected = rows.toSet())
        assertEquals(incoming, all.result)
        val onlyA = rows.filter { it.titleRes == R.string.five_ga_style || it.titleRes == R.string.five_ga_size }
        val selected = all.copy(selected = onlyA.toSet()).result.statusBar
        assertEquals(FiveGaStyle(enabled = true, size = 70), selected.fiveGa)
        assertFalse(selected.centerShadeClock)
        assertEquals("", selected.centerShadeDatePattern)
    }

    @Test fun namesOfIconsAreOnlySharedAndTakenOnRequest() {
        val named = mine.copy(system = mine.system.run { copy(shareSearchNfc = shareSearchNfc.copy(appIconNames = "com.a\tA")) })
        val draft = Sharing.draft(named, HyperGoSubPage.SHARE_SEARCH, emptyList())
        val names = draft.entries.single { it.titleRes == R.string.rename_app_icons }
        assertTrue(Sharing.isPersonal(names, named))
        assertFalse(names in draft.selected)
        val withoutNames = Sharing.create(Sharing.draft(ConfigSnapshot(), HyperGoSubPage.SHARE_SEARCH, emptyList()))
        assertTrue(Sharing.preview(withoutNames, named).changes.isEmpty())
    }

    @Test fun restoreOnlyTheCheckedClockAndKeepLaterEdits() {
        val incoming = other.copy(statusBar = other.statusBar.copy(centerShadeClock = true))
        val rows = SettingCatalog.backupEntries.filter { it.differs(mine, incoming) }
        val clock = rows.single { it.titleRes == R.string.center_shade_clock }
        val draft = ImportDraft(current = mine, imported = incoming, changes = rows,
            selected = setOf(clock), backup = backup, withOthers = false)
        assertTrue(SettingCatalog.savedLooksEntry in rows)
        assertEquals(mine.system, draft.result.system)
        assertTrue(draft.result.statusBar.centerShadeClock)
        assertEquals(1, draft.count)
        val current = mine.copy(statusBar = mine.statusBar.copy(clockShowSeconds = true))
        assertTrue(draft.applyTo(current).statusBar.clockShowSeconds)
        assertEquals(mine, draft.copy(selected = emptySet()).result)
        assertEquals(incoming, draft.copy(selected = rows.toSet()).result)
    }

    @Test fun warrantySelectionNeverCarriesDeviceAppearanceOrTemplates() {
        val draft = Sharing.draft(other, HyperGoSubPage.MY_DEVICE, emptyList())
        val warranty = draft.entries.single { it.titleRes == R.string.my_device_warranty_hide }
        val onlyWarranty = draft.copy(selected = setOf(warranty))
        assertEquals(MyDeviceConfig(hideWarranty = true), onlyWarranty.shown.system.myDevice)
        val incoming = ImportDraft(current = mine, imported = other, changes = draft.entries,
            selected = setOf(warranty))
        assertEquals(mine.system.myDevice.copy(hideWarranty = true), incoming.result.system.myDevice)
        assertEquals(mine, incoming.copy(selected = emptySet()).result)
        assertFalse(SettingCatalog.savedLooksEntry in Sharing.draft(mine, null, emptyList()).entries)
        assertEquals(mine.system.myDevice.savedLooks,
            SettingCatalog.resetPage(HyperGoSubPage.MY_DEVICE, mine).system.myDevice.savedLooks)
    }

    @Test fun resetAllKeepsWhatTheUserStoredAndCanBeUndone() {
        val before = mine.copy(
            statusBar = mine.statusBar.copy(clockEnabled = true, fileRevision = 3),
            system = mine.system.run { copy(myDevice = myDevice.copy(imageRevision = 2), gestureNav = gestureNav.copy(hiddenRecentsPackages = "com.a")) }
        )
        val after = SettingCatalog.resetAll(before)
        assertEquals(listOf(SavedLook("Mine", "{}")), after.system.myDevice.savedLooks)
        assertEquals(listOf(SettingCatalog.savedLooksEntry), SettingCatalog.backupEntries.filter { it.isModified(after) })
        // Hooks that run would take the next import for the one that they know already.
        assertEquals(3, after.statusBar.fileRevision)
        assertEquals(2, after.system.myDevice.imageRevision)
        val undone = SettingCatalog.backupEntries.filter { it.differs(before, after) }.fold(after) { config, entry -> entry.copyInto(config, before) }
        assertEquals(before, undone)
    }

    @Test fun invisibleSettingsAreNotAppliedBySelectingALight() {
        val shared = ImportDraft(current = mine, imported = other, changes = emptyList(), selected = emptySet(),
            lights = listOf(light("a")), selectedLights = setOf("a"))
        assertEquals(mine, shared.result)
        assertEquals(1, shared.count)
        assertEquals(0, shared.lightRoom(12))
        assertEquals(1, shared.lightRoom(11))
    }

    @Test fun backupOptionsCountEvenWithNoPageChanges() {
        val draft = ImportDraft(current = mine, imported = mine, changes = emptyList(), selected = emptySet(),
            backup = backup, withOthers = true)
        assertEquals(1, draft.count)
        assertEquals(1, draft.availableCount)
        assertEquals(0, draft.copy(withOthers = false).count)
    }

    private fun light(id: String) = CustomLight(id, id, LightEffect.FLOW, listOf(1, 2, 3, 4))

    @Test fun undoImportKeepsNewLightsAndEditsMadeLater() {
        val original = light("old")
        val imported = listOf(light("a"), light("b"))
        val extra = light("new")
        val after = listOf(original) + imported
        assertEquals(listOf(original, extra), undoLights(listOf(original), after, after + extra))
        val edited = imported.first().copy(name = "edited")
        assertEquals(listOf(edited, extra), undoLights(listOf(original), after, listOf(edited, extra)))
    }

    @Test fun undoBackupRestoresReplacedAndRemovedLightsWithoutDroppingNewOnes() {
        val before = listOf(light("a"), light("b"))
        val after = listOf(light("b").copy(name = "from backup"))
        val extra = light("new")
        assertEquals(before + extra, undoLights(before, after, after + extra))
        assertEquals(listOf(extra), undoLights(before, before, listOf(extra)))
        assertNull(undoLights((1..12).map { light(it.toString()) }, emptyList(), listOf(extra)))
    }
}
