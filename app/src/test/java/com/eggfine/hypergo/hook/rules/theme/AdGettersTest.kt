package com.eggfine.hypergo.hook.rules.theme

import com.eggfine.hypergo.hook.core.ReflectHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdGettersTest {
    /** The methods as 11.5.6.0 and 11.6.0.0 both have them. */
    @Suppress("unused", "UNUSED_PARAMETER")
    private class Response {
        fun getAdInfo(): String? = getAdInfo(false)
        fun getAdInfo(checkDislike: Boolean): String? = "ad"
        fun getAdInfos(checkDislike: Boolean): List<String>? = listOf("ad")
    }

    private class Other

    @After
    fun forget() = ReflectHelper.clearCaches()

    @Test fun findsWhatTheCardsCall() {
        val boolean = listOf<Class<*>?>(Boolean::class.javaPrimitiveType)
        assertEquals(boolean, AdGetters.one(Response::class.java)?.parameterTypes?.toList())
        assertEquals(boolean, AdGetters.all(Response::class.java)?.parameterTypes?.toList())
        assertNull(AdGetters.one(Other::class.java))
        assertNull(AdGetters.all(Other::class.java))
    }

    @Test fun adsStayAwayFromTheStart() {
        val gate = AdGate()
        assertEquals(listOf(true, true), listOf(gate.isShut(true), gate.isShut(true)))
    }

    @Test fun adsThatTheStoreAlreadyHasStayUntilItStartsAnew() {
        val gate = AdGate()
        assertEquals(listOf(true, false, false), listOf(gate.isShut(true), gate.isShut(false), gate.isShut(true)))
        assertEquals(true, AdGate().isShut(true))
    }
}
