package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppRefreshRatesTest {
    @Test
    fun `what is chosen is read again`() {
        val text = AppRefreshRates.assign(AppRefreshRates.assign("", 60, listOf("a.b", "c.d")), 120, listOf("e.f"))
        assertEquals("a.b:60,c.d:60,e.f:120", text)
        assertEquals(mapOf("a.b" to 60, "c.d" to 60, "e.f" to 120), AppRefreshRates.parse(text))
    }

    @Test
    fun `an app has one rate only`() =
        assertEquals("c.d:60,a.b:120", AppRefreshRates.assign("a.b:60,c.d:60", 120, listOf("a.b")))

    @Test
    fun `an app that is no longer chosen is gone, and the others stay`() {
        assertEquals("c.d:120,a.b:60", AppRefreshRates.assign("a.b:60,x.y:60,c.d:120", 60, listOf("a.b")))
        assertEquals("", AppRefreshRates.assign("a.b:60", 60, emptyList()))
    }

    @Test
    fun `broken parts are skipped`() =
        assertEquals(mapOf("a.b" to 90), AppRefreshRates.parse("a.b:90,,c.d,e.f:,:60,g.h:fast,i.j:0,k.l:-60,m.n:10"))

    @Test
    fun `only rates that the screen has are offered`() {
        val modes = listOf(1f, 10f, 24f, 60.000004f, 59.94f, 90f, 120.00001f, 120f)
        assertEquals(listOf(60, 90, 120), AppRefreshRates.offered(modes, null))
        assertEquals(listOf(60, 120), AppRefreshRates.offered(modes, intArrayOf(120, 60)))
        // Higher ones that games get in another way are no modes of the screen.
        assertEquals(listOf(60, 120), AppRefreshRates.offered(modes, intArrayOf(165, 120, 60)))
    }

    @Test
    fun `a list of the system that does not fit the screen is left out`() {
        assertEquals(listOf(60, 90), AppRefreshRates.offered(listOf(60f, 90f), intArrayOf()))
        assertEquals(listOf(60, 90), AppRefreshRates.offered(listOf(60f, 90f), intArrayOf(144)))
        assertEquals(emptyList<Int>(), AppRefreshRates.offered(emptyList(), intArrayOf(60)))
    }
}
