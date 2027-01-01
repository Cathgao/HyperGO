package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.rules.systemui.notifcc.FlymeFace.Edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    /** The view of a tile that could be added is used again for one of the panel, whatever is known about that one. */
    @Test
    fun `a badge goes back to what it was once and whenever it was changed`() {
        val log = mutableListOf<String>()
        val badges = FlymeBadges<String>({ tile, isAdded -> log += "$tile ${if (isAdded) "take" else "add"}" }, { log += "$it back" })
        badges.sync("fan", Edit.NOT)
        assertEquals("never changed", emptyList<String>(), log)
        badges.sync("fan", Edit.OFFERED)
        badges.sync("fan", Edit.ADDED)
        badges.sync("torch", Edit.ADDED)
        badges.sync("fan", Edit.NOT)
        badges.sync("fan", Edit.NOT)
        assertEquals(listOf("fan add", "fan take", "torch take", "fan back"), log)
    }

    @Test
    fun `a badge that was only changed in part goes back as well`() {
        var isBack = false
        val badges = FlymeBadges<String>({ _, _ -> error("half way") }, { isBack = true })
        assertTrue(runCatching { badges.sync("fan", Edit.ADDED) }.isFailure)
        badges.sync("fan", Edit.NOT)
        assertTrue(isBack)
    }

    /** The title is dressed again with every turn of the screen. */
    @Test
    fun `what was there first is what comes back`() {
        val lines = FlymeKept<String, Pair<Float, Float>>(0f to 1f)
        assertNull("it was never changed", lines.take("title"))
        lines.keep("title", 12f to 1f)
        lines.keep("title", 0f to 1f)
        assertEquals(12f to 1f, lines.take("title"))
        assertNull("only once", lines.take("title"))
        lines.keep("title", 0f to 1f)
        assertNull("it was the same before", lines.take("title"))
    }

    @Test
    fun `nobody asks the editor while nothing is edited`() {
        assertEquals(listOf("own"), Edit.NOT.states("own") { error("not now") })
    }
}
