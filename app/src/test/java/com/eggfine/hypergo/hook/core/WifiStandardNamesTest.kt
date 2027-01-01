package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiStandardNamesTest {
    @Test
    fun `each generation has its name`() {
        assertEquals(mapOf("4" to "4", "5" to "5", "6" to "6E", "7" to "7"), WifiStandardNames.parse("4:4, 5:5,6 : 6E ,7:7"))
        assertEquals(mapOf("7" to ""), WifiStandardNames.parse("7:"))
        assertEquals(emptyMap<String, String>(), WifiStandardNames.parse(""))
    }

    @Test
    fun `the last of several names counts, and only the plain number is a generation`() {
        assertEquals("BE", WifiStandardNames.parse("7:7,7:BE")["7"])
        assertEquals(null, WifiStandardNames.parse("07:x")["7"])
        assertEquals(mapOf("6" to "6"), WifiStandardNames.parse("6:6,7,7:a:b"))
    }
}
