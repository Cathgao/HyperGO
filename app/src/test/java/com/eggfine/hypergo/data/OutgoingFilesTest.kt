package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OutgoingFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a file that was just shared is not taken away from the app that reads it`() {
        val now = 1_800_000_000_000
        val minute = 60_000L
        for ((name, age) in mapOf("new" to 0L, "shared" to 59 * minute, "old" to 61 * minute)) {
            folder.newFile(name).setLastModified(now - age)
        }
        dropOldFiles(folder.root, now)
        assertEquals(setOf("new", "shared"), folder.root.list()!!.toSet())
    }
}
