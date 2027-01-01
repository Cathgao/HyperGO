package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.CustomLightCodec
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.MyDeviceRow
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SavedLook
import com.eggfine.hypergo.hook.core.WindowChoice
import com.eggfine.hypergo.hook.core.WindowRule
import com.eggfine.hypergo.hook.core.WindowScene
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.share.ImportDraft
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.toValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Going back to before a preset, an import or a reset, long after it. */
class BigChangeTest {
    private val app = FakeApp()

    /** With things that the user typed in, and that are never shared. */
    private val own = ConfigSnapshot().run {
        copy(
            statusBar = statusBar.copy(clockEnabled = true, clockPatternStatusBar = "EEE HH:mm", clockSegments = "{HH:mm} | size=13", rowOffsetYDp = -7.5f, fileRevision = 3),
            system = system.copy(
                gestureNav = system.gestureNav.copy(hiddenRecentsPackages = "com.a\ncom.b"),
                shareSearchNfc = system.shareSearchNfc.copy(appIconNames = "com.a\tA"),
                myDevice = system.myDevice.copy(enabled = true, titleText = "Mine", savedLooks = listOf(SavedLook("x", "{}"))),
                engineering = system.engineering.copy(hideLauncherIcon = true, safeModeFuseThreshold = 7)
            )
        )
    }

    private fun stored(config: ConfigSnapshot, others: Map<String, Any> = emptyMap()) =
        BackupContent(config.toValues() + (PrefKeys.MODULE_ENABLED to true) + others, 0L)

    /** Keeps it, closes HyperGO and opens it again. */
    private fun kept(before: BackupContent, after: BackupContent, kind: BigChange.Kind = BigChange.Kind.IMPORT, preset: HyperGoPreset? = null): BigChange {
        BigChangeStore(app).last = BigChange.of(kind, preset, 42L, before, after, ConfigSnapshot().toValues().keys)
        return BigChangeStore(app).last!!
    }

    private fun preview(change: BigChange, now: BackupContent, config: ConfigSnapshot): ImportDraft {
        val (before, after) = change.read()!!
        return Sharing.preview(change, before, after, config, now.values)
    }

    @Test fun everyPresetAndResetCanBeTakenBackLater() {
        val changes = HyperGoPreset.entries.map { it.applyTo(own) } + SettingCatalog.resetAll(own) + own.copy(statusBar = SettingCatalog.resetAll(own).statusBar)
        for (after in changes) {
            val draft = preview(kept(stored(own), stored(after)), stored(after), after)
            assertEquals(own, draft.result)
            assertNull(draft.backup)
            assertTrue(draft.risks.isEmpty())
        }
    }

    @Test fun whatChangedElsewhereSinceStays() {
        val after = HyperGoPreset.AD_FREE.applyTo(own)
        val now = after.copy(statusBar = after.statusBar.copy(clockShowSeconds = true))
        val draft = preview(kept(stored(own), stored(after)), stored(now), now)
        assertEquals(own.copy(statusBar = own.statusBar.copy(clockShowSeconds = true)), draft.result)
        assertTrue(draft.changes.none { it.titleRes == R.string.show_seconds })
    }

    @Test fun whatIsBackAlreadyIsNotListed() {
        val after = HyperGoPreset.AD_FREE.applyTo(own)
        assertEquals(0, preview(kept(stored(own), stored(after)), stored(own), own).availableCount)
    }

    private fun ConfigSnapshot.looks(vararg names: String) =
        copy(system = system.copy(myDevice = system.myDevice.copy(savedLooks = names.map { SavedLook(it, "{}") })))

    private val ConfigSnapshot.lookNames get() = system.myDevice.savedLooks.map { it.name }

    @Test fun templatesSavedSinceStay() {
        val change = kept(stored(own.looks("old", "both")), stored(own.looks("both", "imported")))
        val now = own.looks("both", "imported", "new")
        val draft = preview(change, stored(now), now)
        assertEquals(listOf("old", "both", "new"), draft.result.lookNames)
        assertTrue(draft.changedSince.isEmpty())
        // Nothing of it is listed a second time.
        assertEquals(0, preview(change, stored(draft.result), draft.result).availableCount)
        // One that was deleted since does not come back, and a change of something else leaves them alone.
        val fewer = own.looks("imported", "new")
        assertEquals(listOf("old", "new"), preview(change, stored(fewer), fewer).result.lookNames)
        val preset = HyperGoPreset.AD_FREE.applyTo(own).looks("x", "new")
        assertEquals(listOf("x", "new"), preview(kept(stored(own), stored(HyperGoPreset.AD_FREE.applyTo(own))), stored(preset), preset).result.lookNames)
    }

    @Test fun withoutRoomForAllTemplatesTheUserDecides() {
        val now = own.looks(*Array(MyDeviceConfig.MAX_SAVED_LOOKS) { "new$it" })
        val draft = preview(kept(stored(own.looks("old")), stored(own.looks())), stored(now), now)
        assertEquals(setOf(SettingCatalog.savedLooksEntry), draft.changedSince)
        assertEquals(now, draft.result)
        assertEquals(listOf("old"), draft.copy(selected = draft.changes.toSet()).result.lookNames)
    }

    @Test fun listsThatWereChangedAgainAreOnlyReplacedOnRequest() {
        val before = own.copy(system = own.system.run {
            copy(
                framework = framework.copy(appRefreshRates = "com.a:60"),
                flyme = flyme.copy(rules = listOf(rule("a")), scenes = setOf(WindowScene.entries.first())),
                myDevice = myDevice.copy(rows = listOf(MyDeviceRow("a", "1")))
            )
        })
        val after = SettingCatalog.resetAll(before)
        val now = after.copy(
            statusBar = after.statusBar.copy(rowOffsetYDp = 2f),
            system = after.system.run {
                copy(
                    framework = framework.copy(appRefreshRates = "com.b:90"),
                    shareSearchNfc = shareSearchNfc.copy(appIconNames = "com.b\tB"),
                    flyme = flyme.copy(rules = listOf(rule("b")), scenes = setOf(WindowScene.entries.last())),
                    myDevice = myDevice.copy(rows = listOf(MyDeviceRow("b", "2")))
                )
            }
        )
        val draft = preview(kept(stored(before), stored(after)), stored(now), now)
        assertEquals(
            setOf(R.string.app_refresh_rate_apps, R.string.rename_app_icons, R.string.fly_rules, R.string.fly_scenes, R.string.my_device_rows),
            draft.changedSince.mapTo(HashSet()) { it.titleRes }
        )
        assertTrue(draft.changes.containsAll(draft.changedSince))
        // Everything else goes back, also a number that was changed again.
        assertEquals(draft.changes.toSet() - draft.changedSince, draft.selected)
        val result = draft.result
        assertEquals(now.system.flyme.rules, result.system.flyme.rules)
        assertEquals(now.system.myDevice.rows, result.system.myDevice.rows)
        assertEquals("com.b\tB", result.system.shareSearchNfc.appIconNames)
        assertEquals(own.statusBar, result.statusBar)
        assertEquals(before, draft.copy(selected = draft.changes.toSet()).result)
    }

    private fun rule(from: String) = WindowRule(from, "", WindowScene.entries.first(), WindowChoice.entries.first())

    @Test fun aSmallImportLeavesWhatIsKeptAlone() {
        val reset = kept(stored(own), stored(SettingCatalog.resetAll(own)), BigChange.Kind.RESET_ALL)
        val changes = SettingCatalog.shareEntries.filter { it.differs(own, ConfigSnapshot()) }
        val import = ImportDraft(current = own, imported = ConfigSnapshot(), changes = changes, selected = changes.take(2).toSet())
        assertNull(import.keptAs(reset))
        // There is nothing better to go back to.
        assertEquals(BigChange.Kind.IMPORT, import.keptAs(null))
        val light = CustomLight("a", "a", LightEffect.FLOW, listOf(1, 2, 3, 4))
        assertNull(import.copy(selected = emptySet(), lights = listOf(light), selectedLights = setOf("a")).keptAs(reset))
        for (larger in listOf(
            import.copy(selected = changes.take(3).toSet()),
            import.copy(backup = BackupContent(mapOf("theme_mode" to "DARK"), 0L), withOthers = true),
            import.copy(alive = mapOf("wallpaper" to "a"), withAlive = true),
            import.copy(moduleEnabled = false, withModuleEnabled = true)
        )) assertEquals(BigChange.Kind.IMPORT, larger.keptAs(reset))
        assertEquals(BigChange.Kind.PRESET, import.copy(preset = HyperGoPreset.AD_FREE).keptAs(reset))
        assertNull(import.copy(selected = changes.toSet(), bigChange = reset).keptAs(reset))
    }

    @Test fun theMainSwitchHasALineOfItsOwn() {
        fun with(isOn: Boolean) = BackupContent(own.toValues() + (PrefKeys.MODULE_ENABLED to isOn), 0L)
        // It was paused before a reset turned it on.
        val back = preview(kept(with(false), with(true)), with(true), own)
        assertEquals(false, back.selectedModuleEnabled)
        assertNull(back.backup)
        assertEquals(1, back.count)
        assertEquals(0, preview(kept(with(false), with(true)), with(false), own).availableCount)

        val paused = Sharing.preview(with(false), own)
        assertEquals(false, paused.moduleEnabled)
        assertNull(paused.backup)
        // Only on request, as it stops everything.
        assertEquals(0, paused.count)
        assertEquals(1, paused.availableCount)
        assertEquals(1, paused.copy(withModuleEnabled = true).count)
        assertEquals(true, Sharing.preview(with(true), own, mapOf(PrefKeys.MODULE_ENABLED to false)).selectedModuleEnabled)
        assertNull(Sharing.preview(with(true), own).moduleEnabled)
    }

    @Test fun theRestOfTheAppComesBackAsWell() {
        val before = stored(own, mapOf("theme_mode" to "DARK"))
        val after = stored(own, mapOf("theme_mode" to "LIGHT", "festive_enabled" to false))
        val others = preview(kept(before, after), after, own).selectedOthers!!
        assertEquals(mapOf("theme_mode" to "DARK"), others.values)
        // It had no value, which is not the same as one that is on or off.
        assertEquals(setOf("festive_enabled"), others.removed)
    }

    @Test fun whatOnlyOlderVersionsStoredIsNoOtherSetting() {
        val before = stored(own, mapOf(PrefKeys.MOBILE_HIDE_NO_SIM to true))
        val hidden = own.copy(statusBar = own.statusBar.withNoSimHidden(true))
        val after = stored(SettingCatalog.resetAll(hidden))
        val draft = preview(kept(before, after), after, SettingCatalog.resetAll(hidden))
        assertNull("it comes back as the setting of today", draft.backup)
        assertEquals(hidden, draft.result)
    }

    @Test fun lightsMadeSinceStay() {
        fun light(id: String) = CustomLight(id, id, LightEffect.FLOW, listOf(1, 2, 3, 4))
        fun with(vararg ids: String) = stored(own, mapOf(HyperGoPreferences.KEY_LIGHTS to CustomLightCodec.encodeAll(ids.map(::light))))
        val others = preview(kept(with("a"), with("a", "imported")), with("a", "imported", "new"), own).selectedOthers!!
        assertEquals(listOf("a", "new"), CustomLightCodec.decodeAll(others.values[HyperGoPreferences.KEY_LIGHTS] as String).map { it.id })
    }

    @Test fun itRemembersWhatItWasAndIsGoneWhenTold() {
        val change = kept(stored(own), stored(HyperGoPreset.AD_FREE.applyTo(own)), BigChange.Kind.PRESET, HyperGoPreset.AD_FREE)
        assertEquals(BigChange.Kind.PRESET, change.kind)
        assertEquals(HyperGoPreset.AD_FREE, change.preset)
        assertEquals(42L, change.time)
        BigChangeStore(app).last = null
        assertNull(BigChangeStore(app).last)
    }
}
