package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.rules.systemui.notifcc.FlymeFace.Edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tiles of Flyme while they are edited. */
class FlymeEditorTest {
    @Test
    fun `a tile knows which list it is in`() {
        assertEquals(Edit.NOT, Edit.of("NORMAL", true))
        assertEquals("added or not, nobody edits", Edit.NOT, Edit.of("NORMAL", false))
        assertEquals("as before when nothing is known", Edit.NOT, Edit.of(null, null))
        assertEquals(Edit.ADDED, Edit.of("EDIT", true))
        assertEquals(Edit.OFFERED, Edit.of("EDIT", false))
        assertEquals(Edit.ADDED, Edit.of("EDIT", null))
    }

    /** HyperOS makes all tiles look off in its editor, Flyme only those that are not in the panel. */
    @Test
    fun `the tiles of the panel stay as they are`() {
        assertEquals(listOf(0, 1, 2), listOf(0, 1, 2).map(Edit.NOT::level))
        assertEquals("one that cannot be used can still be moved", listOf(1, 1, 2), listOf(0, 1, 2).map(Edit.ADDED::level))
        assertEquals(listOf(1, 1, 1), listOf(0, 1, 2).map(Edit.OFFERED::level))
    }

    @Test
    fun `a tile that was never added shows what the editor found out`() {
        assertEquals(listOf("own", "listed"), Edit.ADDED.states("own") { "listed" })
        assertEquals(listOf("listed", "own"), Edit.OFFERED.states("own") { "listed" })
        assertEquals(listOf("listed"), Edit.OFFERED.states(null) { "listed" })
        assertEquals(listOf("listed"), Edit.ADDED.states(null) { "listed" })
        assertEquals(listOf("own"), Edit.OFFERED.states("own") { null })
        assertTrue(Edit.ADDED.states(null) { null }.isEmpty())
    }

    @Test
    fun `nobody asks the editor while nothing is edited`() {
        assertEquals(listOf("own"), Edit.NOT.states("own") { error("not now") })
    }
}
