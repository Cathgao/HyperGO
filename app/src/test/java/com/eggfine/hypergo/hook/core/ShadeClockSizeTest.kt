package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import com.eggfine.hypergo.ui.share.upgraded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Until the size worked without centering, it was kept under [OLD] also when nothing was centered any more. */
class ShadeClockSizeTest {
    private fun size(vararg values: Pair<String, Any>) = configOf(mapOf(*values)).statusBar.centerShadeClockScale

    private fun snapshot(isCentered: Boolean, size: Float) =
        ConfigSnapshot(statusBar = StatusBarConfig(centerShadeClock = isCentered, centerShadeClockScale = size))

    /** All settings as an older version stored them. */
    private fun older(isCentered: Boolean, size: Float) = snapshot(isCentered, 1f).toValues() - NEW + (OLD to size)

    @Test
    fun `a size of an older version only counts while the clock is centered`() {
        assertEquals(1.2f, size(CENTER to true, OLD to 1.2f), 0f)
        assertEquals(1f, size(CENTER to false, OLD to 1.2f), 0f)
        assertEquals(1f, size(OLD to 1.2f), 0f)
        assertEquals(1f, size(CENTER to true), 0f)
        assertEquals(1.3f, size(CENTER to true, OLD to 9f), 0f)
        assertEquals(1f, size(CENTER to true, OLD to Float.NaN), 0f)
        assertFalse(configOf(older(false, 1.2f)).statusBar.changesShadeClock)
    }

    @Test
    fun `a size without centering is kept`() {
        val values = snapshot(false, 1.2f).toValues()
        assertEquals(1.2f, values[NEW])
        assertFalse(OLD in values)
        // The older one stays on the phone, and no longer counts.
        for (isCentered in listOf(false, true)) for (size in listOf(1f, 1.2f)) {
            assertEquals(size, size(CENTER to isCentered, NEW to size, OLD to .8f), 0f)
        }
        val upgraded = configOf(older(true, 1.2f))
        assertEquals(upgraded, configOf(upgraded.toValues()))
    }

    @Test
    fun `a backup of an older version`() {
        for (mine in listOf(snapshot(false, 1.1f), snapshot(true, .8f), ConfigSnapshot())) {
            for ((isCentered, expected) in listOf(true to 1.2f, false to 1f)) {
                val draft = Sharing.preview(BackupContent(older(isCentered, 1.2f), 0L), mine)
                assertEquals(isCentered, draft.result.statusBar.centerShadeClock)
                assertEquals(expected, draft.result.statusBar.centerShadeClockScale, 0f)
                assertNull("the older one is not kept as something else", draft.backup)
            }
        }
        // A backup of today still has the older one if that was never cleared from the phone.
        val today = Sharing.preview(BackupContent(older(false, .8f) + (NEW to 1.2f), 0L), ConfigSnapshot())
        assertEquals(1.2f, today.result.statusBar.centerShadeClockScale, 0f)
        assertNull(today.backup)
    }

    @Test
    fun `a code of an older version`() {
        fun received(mine: ConfigSnapshot, vararg values: Pair<String, Any>) =
            Sharing.preview(SharedConfig(values = upgraded(mapOf(*values))), mine).result.statusBar
        for (mine in listOf(ConfigSnapshot(), snapshot(true, .8f))) {
            assertEquals(1.2f, received(mine, CENTER to true, OLD to 1.2f).centerShadeClockScale, 0f)
        }
        // Codes leave out what is at its default, so this clock was not centered.
        assertEquals(StatusBarConfig(clockEnabled = true), received(ConfigSnapshot(), "sb_clock_enabled" to true, OLD to 1.2f))
        assertEquals(1.2f, received(ConfigSnapshot(), NEW to 1.2f).centerShadeClockScale, 0f)
        val others = mapOf<String, Any>(CENTER to true)
        assertEquals(others, upgraded(others))
    }

    private companion object {
        const val CENTER = "sb_center_shade_clock"
        const val OLD = "sb_center_shade_clock_scale"
        const val NEW = "sb_shade_clock_scale"
    }
}
