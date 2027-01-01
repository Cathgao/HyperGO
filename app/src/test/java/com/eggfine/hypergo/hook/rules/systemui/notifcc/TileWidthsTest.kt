package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.SettingReader
import com.eggfine.hypergo.hook.core.SettingWriter
import org.junit.Assert.*
import org.junit.Test

class TileWidthsTest {
    @Test fun switchIsOffByDefaultAndSurvivesPreferenceRoundTrip() {
        val defaults = NotifAndControlCenterConfig().stored(SettingReader(MapPreferences(emptyMap())))
        assertFalse(defaults.ccEditTileWidths)
        val config = defaults.copy(ccEditTileWidths = true, ccCustomTileColumns = 5)
        val saved = collectValues { config.stored(SettingWriter(it)) }
        assertEquals(true, saved["ncc_cc_edit_tile_widths"])
        assertEquals(config, NotifAndControlCenterConfig().stored(SettingReader(MapPreferences(saved))))
        assertTrue(defaults.copy(ccEditTileWidths = true).isAnyActive())
    }

    @Test fun gridUsesLogicalCellsAndClampsSettingsFromAWiderLayout() {
        for ((cols, span) in listOf(3 to 12, 4 to 4, 5 to 20, 6 to 12)) {
            assertEquals(span / cols, TileWidths.span(span, cols, 0))
            assertEquals(2 * span / cols, TileWidths.span(span, cols, 2))
            assertEquals(span, TileWidths.span(span, cols, 6))
        }
    }

    @Test fun resizeSnapsAtHalfACellAndMirrorsInRtl() {
        assertEquals(1, TileWidths.dragged(1, 45f, 100f, 4, false))
        assertEquals(2, TileWidths.dragged(1, 54f, 100f, 4, false))
        assertEquals(3, TileWidths.dragged(2, -106f, 100f, 4, true))
        assertEquals(4, TileWidths.dragged(2, 301f, 100f, 4, false))
        assertEquals(1, TileWidths.dragged(2, -301f, 100f, 4, false))
    }
}
