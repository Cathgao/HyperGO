package com.eggfine.hypergo.data

import com.eggfine.hypergo.ui.share.writeOrRemove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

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

    @Test
    fun `a file that could not be written is removed, but only when it was made for it`() {
        fun left(isNew: Boolean, fails: Boolean): Boolean {
            val file = File(folder.root, "picked.zip").apply { writeText("") }
            val isWritten = writeOrRemove(isNew, write = { file.writeText("half"); check(!fails) }, remove = { file.delete() })
            assertEquals(!fails, isWritten)
            return file.exists()
        }
        assertTrue(left(isNew = true, fails = false))
        assertTrue(left(isNew = false, fails = false))
        assertFalse(left(isNew = true, fails = true))
        assertTrue("the user had it before", left(isNew = false, fails = true))
        assertFalse("not every place can delete", writeOrRemove(isNew = true, write = { error("full") }, remove = { error("no") }))
    }
}
