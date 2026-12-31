package com.eggfine.hypergo.hook.rules.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AppIconNameStrategyTest {
    private class Item(val packageName: String, val label: String)

    private fun renamed(items: List<Item>, names: Map<String, String>) =
        changeSome(items) { item -> names[item.packageName]?.let { Item(item.packageName, it) } }

    @Test
    fun `the answer of the system stays when no app in it has another name`() {
        assertNull(renamed(emptyList(), mapOf("a.b" to "One")))
        assertNull(renamed(listOf(Item("a.b", "A"), Item("c.d", "C")), emptyMap()))
        assertNull(renamed(listOf(Item("a.b", "A")), mapOf("c.d" to "Two")))
    }

    @Test
    fun `only the apps with another name are copied, and the order stays`() {
        val items = listOf(Item("a.b", "A"), Item("c.d", "C"), Item("e.f", "E"), Item("c.d", "Second icon"))
        val all = renamed(items, mapOf("c.d" to "Two"))!!
        assertEquals(listOf("A", "Two", "E", "Two"), all.map { it.label })
        assertSame(items[0], all[0])
        assertSame(items[2], all[2])
        assertEquals(listOf("A", "C", "E", "Second icon"), items.map { it.label })
    }
}
