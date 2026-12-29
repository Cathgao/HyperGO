package com.eggfine.hypergo.ui.search

import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rows of the search refer to the catalog by their texts, so a row that moves must move in both. */
class FeatureSearchTest {
    private val rows = FeatureSearchIndex.allFeatures

    @Test
    fun `ids are unique, as pinned rows are stored by them`() = assertEquals(emptyList<String>(), rows.groupBy { it.id }.filter { it.value.size > 1 }.keys.toList())

    @Test
    fun `every switch is known to the catalog`() {
        val switches = rows.filter { it.isSwitch }
        assertTrue(switches.size > 200)
        for (row in switches) assertNotNull(row.id, row.switch)
    }

    @Test
    fun `switches say what they were turned to`() {
        val untouched = ConfigSnapshot()
        val allOn = SettingCatalog.entries.fold(untouched) { config, entry -> entry.switch?.turn?.invoke(config, true) ?: config }
        for (row in rows) {
            val switch = row.switch ?: continue
            for (config in listOf(untouched, allOn)) for (on in listOf(true, false)) {
                assertEquals("${row.id} $on", on, switch.isOn(switch.turn(config, on)))
            }
        }
    }
}
