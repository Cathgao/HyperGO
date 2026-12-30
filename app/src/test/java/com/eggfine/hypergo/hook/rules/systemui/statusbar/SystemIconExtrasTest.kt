package com.eggfine.hypergo.hook.rules.systemui.statusbar

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemIconExtrasTest {
    private val icons = listOf("alarm", "network_speed", "mobile", "wifi")

    /** The icons on both sides of a text that has [iconsAfter] icons between itself and the battery. */
    private fun split(iconsAfter: Int) = SystemIconExtras.firstAfter(icons.size, iconsAfter).let { icons.take(it) to icons.drop(it) }

    @Test
    fun `the text stands before that many icons`() {
        assertEquals(icons to emptyList<String>(), split(0))
        assertEquals(listOf("alarm", "network_speed") to listOf("mobile", "wifi"), split(2))
    }

    @Test
    fun `with fewer icons it is before all of them`() {
        assertEquals(emptyList<String>() to icons, split(4))
        assertEquals(emptyList<String>() to icons, split(12))
        assertEquals(0, SystemIconExtras.firstAfter(0, 3))
    }
}
