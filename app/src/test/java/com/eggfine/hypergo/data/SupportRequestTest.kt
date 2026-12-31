package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportRequestTest {
    private fun usedOn(vararg days: Long) = days.fold(SupportRequest()) { request, day -> request.usedOn(day) }

    @Test
    fun `nobody is asked before the fifth day of use`() {
        assertFalse(usedOn(100, 100, 100, 100, 100, 100).isDue(100))
        assertFalse(usedOn(100, 101, 110, 150).isDue(150))
        assertTrue(usedOn(100, 101, 110, 150, 151).isDue(151))
    }

    @Test
    fun `later means once more after two months, and then never again`() {
        val once = usedOn(1, 2, 3, 4, 5).later(5)
        assertFalse(once.isDue(64))
        assertTrue(once.isDue(65))
        assertFalse(once.later(65).isDue(10_000))
    }

    @Test
    fun `who has helped is not asked again`() {
        assertFalse(usedOn(1, 2, 3, 4, 5).never().isDue(10_000))
    }

    @Test
    fun `it is stored as it is`() {
        val request = usedOn(1, 2, 3, 4, 5).later(20_000)
        assertEquals(request, SupportRequest.decode(request.encode()))
        for (text in listOf(null, "", "1 2", "a b c d")) assertEquals(SupportRequest(), SupportRequest.decode(text))
    }
}
