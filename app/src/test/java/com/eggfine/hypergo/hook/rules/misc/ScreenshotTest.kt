package com.eggfine.hypergo.hook.rules.misc

import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import org.junit.Assert.*
import org.junit.Test

class ScreenshotTest {
    @Test fun onlyDefaultDisplayFullCaptures() {
        assertTrue(isStandardScreenshot(0, null, null, null))
        assertTrue(isStandardScreenshot(0, null, emptyArray<String>(), null))
        assertFalse(isStandardScreenshot(1, null, null, null))
        assertFalse(isStandardScreenshot(0, Any(), null, null))
        assertFalse(isStandardScreenshot(0, null, null, "PartialScreenshot"))
        assertFalse(isStandardScreenshot(0, null, arrayOf("GlobalScreenshotShow"), null))
    }

    @Test fun optInIsIndependentOfOtherCaptureSettings() {
        val defaults = SystemModulesConfig()
        val row = requireNotNull(FeatureSearchIndex.byId("screenshot_hide_status_bar"))
        val switch = requireNotNull(row.switch)
        val read = { config: SystemModulesConfig -> switch.isOn(ConfigSnapshot(system = config)) }
        val write = { config: SystemModulesConfig, on: Boolean -> switch.turn(ConfigSnapshot(system = config), on).system }
        assertFalse(read(defaults))
        val enabled = write(defaults, true)
        assertTrue(read(enabled))
        assertEquals(defaults.framework, enabled.framework)
        assertEquals(defaults, write(enabled, false))
        val entry = SettingCatalog.onPage(row.targetPage).single { it.titleRes == row.titleRes }
        assertEquals(RestartScope.SCREENSHOT, entry.scope)
        assertEquals(listOf("com.miui.screenshot"), entry.scope?.packages)
    }
}
