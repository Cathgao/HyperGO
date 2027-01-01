package com.eggfine.hypergo.ui

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.CustomLightCodec
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SavedLook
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

    @Test fun theRestOfTheAppComesBackAsWell() {
        val before = stored(own, mapOf("theme_mode" to "DARK"))
        val after = stored(own, mapOf("theme_mode" to "LIGHT", "festive_enabled" to false)).let { BackupContent(it.values + (PrefKeys.MODULE_ENABLED to false), 0L) }
        val others = preview(kept(before, after), after, own).selectedOthers!!
        assertEquals(mapOf("theme_mode" to "DARK", PrefKeys.MODULE_ENABLED to true), others.values)
        // It had no value, which is not the same as one that is on or off.
        assertEquals(setOf("festive_enabled"), others.removed)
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
