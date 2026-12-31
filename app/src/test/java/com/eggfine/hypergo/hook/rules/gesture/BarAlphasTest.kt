package com.eggfine.hypergo.hook.rules.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarAlphasTest {
    private val bar = Any()

    @Test
    fun `a hidden bar still knows whether the system shows it`() {
        val alphas = BarAlphas<Any>()
        assertEquals(0f, alphas.set(bar, 1f, isHidden = true))
        assertEquals("a swipe down may start here", 1f, alphas.wanted(bar))
        assertEquals(0f, alphas.set(bar, 0f, isHidden = true))
        assertEquals("the system has put the bar away", 0f, alphas.wanted(bar))
    }

    @Test
    fun `the alpha of a bar that is not hidden is its own`() {
        val alphas = BarAlphas<Any>()
        alphas.set(bar, 1f, isHidden = true)
        assertEquals(.5f, alphas.set(bar, .5f, isHidden = false))
        assertNull(alphas.wanted(bar))
    }

    @Test
    fun `each of the two bars has its own`() {
        val alphas = BarAlphas<Any>()
        alphas.set(bar, 0f, isHidden = true)
        assertNull(alphas.wanted(Any()))
    }
}
