package com.eggfine.hypergo.alive

import com.eggfine.hypergo.ui.FakeApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AliveUndoTest {
    private val alive = AliveSettings.of(FakeApp())
    private fun design(id: String) = AliveDesign(id, id, AliveCatalog.of(AliveKnobs.SERIES.first()).first().id)
    private fun keep(vararg ids: String) = alive.change { putString(AliveSettings.DESIGNS, AliveDesignText.write(ids.map(::design))) }

    @Test fun wallpapersMadeAfterAnImportStayWhenItIsTakenBack() {
        keep("own_mine")
        val before = alive.saved()
        keep("own_imported", "own_mine")
        val after = alive.saved()
        keep("own_new", "own_imported", "own_mine")
        assertEquals(setOf(AliveSettings.DESIGNS), alive.undone(before, after).keys)
        alive.undo(before, after)
        assertEquals(setOf("own_mine", "own_new"), alive.designs.mapTo(HashSet()) { it.id })
        // Nothing of the import is left to take back.
        assertTrue(alive.undone(before, after).isEmpty())
        keep("own_imported", "own_mine")
        alive.undo(before, after)
        assertEquals(before, alive.saved())
    }
}
