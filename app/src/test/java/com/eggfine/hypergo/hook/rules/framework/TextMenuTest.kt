package com.eggfine.hypergo.hook.rules.framework

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMenuTest {
    private class Entry(val packageName: String?, val uid: Int = 0)

    private fun List<Entry>.without(vararg hidden: String, caller: Int = -1) =
        withoutHidden(this, hidden.toSet(), { it.packageName }, { it.uid == caller })

    private val processText = "android.intent.action.PROCESS_TEXT"

    @Test
    fun `only the question for the whole menu is answered differently`() {
        assertTrue(asksForTextMenu(processText, null, null, null))
        assertFalse(asksForTextMenu(processText, "a tapped entry", null, null))
        assertFalse(asksForTextMenu(processText, null, "one.app", null))
        assertFalse(asksForTextMenu(processText, null, null, "another intent"))
        for (action in listOf(null, "android.intent.action.VIEW", "android.intent.action.SEND", "android.intent.action.MAIN")) {
            assertFalse("$action", asksForTextMenu(action, null, null, null))
        }
    }

    @Test
    fun `hidden apps go and the others keep their order`() {
        val entries = listOf(Entry("translate"), Entry("search"), Entry("notes"), Entry("translate"), Entry(null))
        assertEquals(listOf("search", "notes", null), entries.without("translate").map { it.packageName })
        assertEquals(5, entries.size)
    }

    @Test
    fun `nothing is copied when no hidden app is there`() {
        val entries = listOf(Entry("search"), Entry("notes"))
        assertSame(entries, entries.without())
        assertSame(entries, entries.without("translate"))
        assertSame(entries, entries.without("search", "notes", caller = 0))
    }

    @Test
    fun `a hidden app still has its own entry within itself`() {
        val entries = listOf(Entry("translate", 10_100), Entry("search", 10_200))
        assertEquals(listOf("translate"), entries.without("translate", "search", caller = 10_100).map { it.packageName })
        assertEquals(emptyList<String>(), entries.without("translate", "search", caller = 10_300).map { it.packageName })
    }
}
