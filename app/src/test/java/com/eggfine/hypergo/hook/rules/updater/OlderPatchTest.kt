package com.eggfine.hypergo.hook.rules.updater

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class OlderPatchTest {
    private val usual = arrayOf("FILE_HASH=lURPCIkIAjtMOyB/EjQcl8zDzqtD6Ta3tJef6G/+z2k=", "FILE_SIZE=871903868", "METADATA_HASH=tBvj43QOB0Jn++JojcpVdbRLz0qdAuL+uTkSy7hokaw=", "METADATA_SIZE=70604")

    @Test
    fun `everything else stays as it is`() = assertArrayEquals(usual + "SPL_DOWNGRADE=1", allowingOlderPatch(usual))

    @Test
    fun `the engine refuses a name that comes twice`() {
        assertArrayEquals(usual + "SPL_DOWNGRADE=1", allowingOlderPatch(usual + "SPL_DOWNGRADE=1"))
        assertArrayEquals(usual + "SPL_DOWNGRADE=1", allowingOlderPatch(arrayOf("SPL_DOWNGRADE=0") + usual))
    }

    @Test
    fun `nothing else is needed`() = assertArrayEquals(arrayOf("SPL_DOWNGRADE=1"), allowingOlderPatch(emptyArray()))
}
