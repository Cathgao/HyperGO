package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.rules.systemui.statusbar.mobileBooleanVisibility
import org.junit.Assert.*
import org.junit.Test
import java.util.Date
import java.util.Locale

class StatusBarOptionsTest {
    @Test fun hidingVolteNeverReplacesThePairFlowWithBoolean() {
        val sb = StatusBarConfig(mobileHideVolte = true)
        assertFalse("getVolteVisibleGlobal" in mobileBooleanVisibility)
        assertTrue(mobileBooleanVisibility.values.none { it(sb) })
        val noService = sb.copy(mobileHideVolteNoService = true)
        assertEquals(setOf("getVolteNoService"), mobileBooleanVisibility.filterValues { it(noService) }.keys)
    }

    @Test fun nothingSavedAppliesWhilePaused() {
        val saved = mapOf<String, Any?>(PrefKeys.STACKED_SIGNAL_ENABLED to true)
        assertTrue(StatusBarConfig.inForce(MapPreferences(saved)).stackedSignalEnabled)
        assertEquals(StatusBarConfig(), StatusBarConfig.inForce(MapPreferences(saved + (PrefKeys.MODULE_ENABLED to false))))
    }

    @Test fun stackedSignalLeavesTheLabelsToComeBack() {
        for (large in listOf(false, true)) for (standalone in 0..2) {
            val sb = StatusBarConfig(stackedSignalEnabled = true, stackedSignalShowLargeType = large, mobileStandaloneType = standalone)
            assertTrue(mobileBooleanVisibility.values.none { it(sb) })
        }
    }

    @Test fun performanceColorIsOptInAndRespectsExistingBatteryWarnings() {
        val normal = FusedIconState(level = 68)
        val fast = normal.copy(isPerformanceMode = true)
        val ink = 0x70FFFFFF
        val defaults = FusedIconStyle()
        assertEquals(ink, defaults.edgeColor(fast, ink))
        val custom = defaults.copy(color = 0x998877, performanceColor = 0x120ABC)
        assertEquals(0xFF998877.toInt(), custom.edgeColor(normal, ink))
        assertEquals(0xFF120ABC.toInt(), custom.edgeColor(fast, ink))
        assertEquals(0xFF998877.toInt(), custom.copy(performanceColor = null).edgeColor(fast, ink))
        assertEquals(0xFF30D158.toInt(), custom.edgeColor(fast.copy(isCharging = true, level = 16), ink))
        assertEquals(0xFFFF453A.toInt(), custom.edgeColor(fast.copy(level = 20), ink))
        assertEquals(0xFFFFB03A.toInt(), custom.edgeColor(fast.copy(isSaving = true), ink))
        assertEquals(0xFF120ABC.toInt(), custom.copy(lowColor = null).edgeColor(fast.copy(level = 10), ink))
    }

    @Test fun networkTypeCanBeSizedWhereverItIsShown() {
        val pill = FusedIconStyle()
        assertEquals(100, pill.typeSize)
        assertTrue("instead of the Wi-Fi sign", pill.showsType)
        assertTrue(pill.copy(middle = FusedMiddle.TYPE).showsType)
        val level = pill.copy(middle = FusedMiddle.LEVEL)
        assertFalse(level.showsType)
        assertTrue(level.copy(top = FusedSlot.TYPE).showsType)
        assertTrue(level.copy(bottom = FusedSlot.TYPE).showsType)
    }

    @Test fun onlyAdvancedSuffixesAreStyledWithoutChangingTheOperatorMapping() {
        val a = FiveGaStyle(enabled = true, size = 60, width = 80, lift = 75, spacing = 10)
        for (name in listOf("5GA", "5G-A", "5G‑A", "5G A")) assertTrue(a.matches(name))
        for (name in listOf("", "A", "5G", "4G", "5G+", "5G++", "5Ge", "5GA+", "DATA", "4GA")) {
            assertFalse(a.matches(name))
        }
        assertFalse(a.copy(enabled = false).matches("5GA"))
        assertEquals(6.8f, a.suffixWidth(10f, 20f), .001f)
        assertEquals(3f, a.rise(10f), .001f)
        val plain = a.copy(size = 100, width = 100, spacing = 0)
        assertEquals(10f, plain.suffixWidth(10f, 20f), .001f)
        assertEquals(0f, plain.rise(10f), .001f)
    }

    @Test fun stylePersistsWhileDisabledAndInvalidImportsAreBounded() {
        val legacy = StatusBarConfig.fromPreferences(MapPreferences(emptyMap()))
        assertFalse(legacy.fiveGa.enabled)
        val active = legacy.copy(fiveGa = FiveGaStyle(true, 64, 108, 89, 12), netSpeedHideThresholdKb = 2048)
        assertEquals(legacy.activeFeatureCount() + 1, active.activeFeatureCount())
        for (config in listOf(active, active.copy(fiveGa = active.fiveGa.copy(enabled = false)))) {
            val read = StatusBarConfig.fromPreferences(MapPreferences(collectValues(config::writeTo)))
            assertEquals(config.fiveGa, read.fiveGa)
            assertFalse(read.mobileCustomTypeEnabled)
            assertEquals(legacy.mobileCustomTypeNames, read.mobileCustomTypeNames)
            assertEquals(2048, read.netSpeedHideThresholdKb)
        }
        val values = mapOf(
            PrefKeys.FIVE_GA_SIZE to -100, PrefKeys.FIVE_GA_WIDTH to 999,
            PrefKeys.FIVE_GA_LIFT to 300, PrefKeys.FIVE_GA_SPACING to -1,
            PrefKeys.NET_SPEED_HIDE_THRESHOLD_KB to Int.MAX_VALUE
        )
        val read = StatusBarConfig.fromPreferences(MapPreferences(values))
        assertEquals(FiveGaStyle(false, 50, 130, 100, 0), read.fiveGa)
        assertEquals(2048, read.netSpeedHideThresholdKb)
    }

    @Test fun dateFormatterPreservesQuotedLiteralsAndRejectsInvalidPatterns() {
        val now = Date()
        val year = java.text.SimpleDateFormat("yyyy", Locale.ROOT).format(now)
        assertEquals("$year {lunar}", SegmentTokens.dateText("yyyy '{lunar}'", now, Locale.ROOT))
        assertNull(SegmentTokens.dateText("yyyy '", now, Locale.ROOT))
        assertNull(SegmentTokens.dateText("   ", now, Locale.ROOT))
    }

    @Test fun lunarSwitchPreservesCustomFieldsAndQuotedTextWithoutStartingSecondsTicker() {
        val pattern = "M/d EEE '{lunar}' {shichen}"
        val added = SegmentTokens.toggleLunarDate(pattern, "EEE", true)
        assertFalse(SegmentTokens.hasLunarDate(pattern))
        assertTrue(SegmentTokens.hasLunarDate(added))
        assertEquals("$pattern {lunar}", added)
        assertEquals(added, SegmentTokens.toggleLunarDate(added, "EEE", true))
        assertEquals(pattern, SegmentTokens.toggleLunarDate(added, "EEE", false))
        assertEquals("MMM d {lunar}", SegmentTokens.toggleLunarDate("", "MMM d", true))
        assertFalse(SegmentTokens.dateHasSeconds("$added 'seconds'"))
        assertTrue(SegmentTokens.dateHasSeconds("$added HH:mm:ss"))
    }
}
