package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OsVersionTest {
    private fun of(code: String = "", name: String = "", incremental: String = "") = OsVersion.of(code, name, incremental, "AP3A.1")

    @Test
    fun `any of the three properties tells HyperOS 4`() {
        assertTrue(of(code = "4").isHyperOs4)
        assertTrue(of(name = "OS4.0").isHyperOs4)
        assertTrue(of(incremental = "OS4.0.10.0.WPCCNXM").isHyperOs4)
        assertTrue(of(incremental = "4.0.10").isHyperOs4)
    }

    @Test
    fun `other systems are not HyperOS 4`() {
        assertFalse(of().isHyperOs4)
        assertFalse(of(code = "816", name = "OS3.0", incremental = "OS3.0.4.0.WNCCNXM").isHyperOs4)
    }

    @Test
    fun `without HyperOS the version of the build is shown`() {
        assertEquals("OS3.0.4.0", of(incremental = "OS3.0.4.0").name)
        assertEquals("AP3A.1", of().name)
    }
}
