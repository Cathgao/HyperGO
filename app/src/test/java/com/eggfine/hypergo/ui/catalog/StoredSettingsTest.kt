package com.eggfine.hypergo.ui.catalog

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.core.ShareSearchNfcConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A setting that is written under one name and read under another would be lost at the next start. */
class StoredSettingsTest {
    private val defaults = ConfigSnapshot()

    @Test
    fun `nothing stored gives the defaults`() = assertEquals(defaults, configOf(emptyMap()))

    @Test
    fun `the defaults survive being stored`() = assertEquals(defaults, configOf(defaults.toValues()))

    @Test
    fun `a size that is not a number gives the default`() {
        val sizes = defaults.toValues().filterValues { it is Float }.keys
        assertTrue(sizes.size > 20)
        // The looks of "My device" are text, which has no such numbers.
        for (key in sizes.filterNot { it.startsWith("mdev_") }) {
            for (size in listOf(Float.NaN, Float.POSITIVE_INFINITY)) assertEquals(key, defaults, configOf(mapOf(key to size)))
        }
    }

    @Test
    fun `every switch survives being stored`() {
        val stored = defaults.toValues()
        val switches = stored.filterValues { it is Boolean }.keys
        assertTrue(switches.size > 200)
        for (key in switches) {
            val turned = stored + (key to !(stored.getValue(key) as Boolean))
            val read = configOf(turned)
            assertEquals("$key is written but not read", turned[key], read.toValues()[key])
            assertTrue("$key changes nothing", read != defaults)
        }
    }

    @Test
    fun `the names of app icons survive being stored`() {
        val named = defaults.copy(system = defaults.system.copy(shareSearchNfc = ShareSearchNfcConfig(appIconNames = "a.b\tOne\nc.d\tTwo")))
        assertEquals(named, configOf(named.toValues()))
        val entry = SettingCatalog.entries.single { it.titleRes == R.string.rename_app_icons }
        assertEquals(defaults, entry.restoredToDefault(named))
        assertEquals(RestartScope.LAUNCHER, entry.scope)
    }

    @Test
    fun `every switch in the catalogue turns on and off`() {
        val switches = SettingCatalog.entries.filter { it.switch != null }
        assertTrue(switches.size > 200)
        for (entry in switches) {
            val switch = entry.switch!!
            val name = "${entry.page} ${entry.titleRes}"
            val before = switch.isOn(defaults)
            val turned = switch.turn(defaults, !before)
            assertEquals(name, !before, switch.isOn(turned))
            assertEquals(name, before, switch.isOn(switch.turn(turned, before)))
            // The look of that page is kept as JSON, which tests on the computer cannot read.
            if (entry.page != HyperGoSubPage.MY_DEVICE) assertEquals(name, !before, switch.isOn(configOf(turned.toValues())))
        }
    }
}
