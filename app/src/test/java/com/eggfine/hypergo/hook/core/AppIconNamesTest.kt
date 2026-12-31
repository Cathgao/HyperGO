package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconNamesTest {
    @Test
    fun `nothing is renamed without names`() = assertEquals(emptyMap<String, String>(), AppIconNames.parse(""))

    @Test
    fun `names survive being stored`() {
        val text = AppIconNames.assign(AppIconNames.assign("", "a.b", "Chat, work: 1"), "c.d", "相机")
        assertEquals(mapOf("a.b" to "Chat, work: 1", "c.d" to "相机"), AppIconNames.parse(text))
    }

    @Test
    fun `a new name takes the place of the old one`() {
        val text = AppIconNames.assign("a.b\tOne\nc.d\tTwo", "a.b", "Three")
        assertEquals(listOf("a.b" to "Three", "c.d" to "Two"), AppIconNames.parse(text).toList())
    }

    @Test
    fun `an empty name gives the app its own one back`() {
        assertEquals("c.d\tTwo", AppIconNames.assign("a.b\tOne\nc.d\tTwo", "a.b", ""))
        assertEquals("", AppIconNames.assign("a.b\tOne", "a.b", " \t\n "))
        assertEquals("a.b\tOne", AppIconNames.assign("a.b\tOne", "x.y", ""))
    }

    @Test
    fun `a name cannot break the list`() {
        val text = AppIconNames.assign("", "a.b", "  One\tline\nc.d\tTwo\u2028\u0000 ")
        assertEquals(mapOf("a.b" to "One line c.d Two"), AppIconNames.parse(text))
    }

    @Test
    fun `a name has an end`() {
        val limit = AppIconNames.MAX_LENGTH
        assertEquals("x".repeat(limit), AppIconNames.parse("a.b\t" + "x".repeat(5000))["a.b"])
        assertEquals("x".repeat(limit), AppIconNames.shorten("x".repeat(limit)))
        // An emoji that no longer fits goes as a whole.
        assertEquals("x".repeat(limit - 1), AppIconNames.shorten("x".repeat(limit - 1) + "😀"))
        assertEquals("x".repeat(limit - 2) + "😀", AppIconNames.shorten("x".repeat(limit - 2) + "😀😀"))
        assertEquals("", AppIconNames.shorten(""))
    }

    @Test
    fun `lines that make no sense are left out`() {
        assertEquals(mapOf("a.b" to "One"), AppIconNames.parse("a.b\tOne\r\n\nc.d\n\tTwo\ne.f\t\ng.h\t  "))
    }
}
