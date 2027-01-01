package com.eggfine.hypergo.alive

import android.content.Context
import android.content.ContextWrapper
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.ui.BigChange
import com.eggfine.hypergo.ui.BigChangeStore
import com.eggfine.hypergo.ui.FakeApp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AliveFilesTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = object : ContextWrapper(null) {
        private val app = FakeApp()
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences(name, mode)
        override fun getNoBackupFilesDir(): File = folder.root
    }

    private fun photo(token: String, ageInDays: Int) = File(AliveSettings.folder(context), "own_$token.jpg").apply {
        writeText("x")
        setLastModified(System.currentTimeMillis() - ageInDays * 24 * 60 * 60 * 1000L)
    }

    private fun left() = AliveSettings.folder(context).list()!!.toSet()

    @Test fun aPhotoStaysAsLongAsTheUserCanGoBackToItsWallpaper() {
        val (kept, unused, recent) = listOf("0123456789ab", "ba9876543210", "aaaaaaaaaaaa")
        photo(kept, 2); photo(unused, 2); photo(recent, 0)
        val design = AliveDesign("own_before", "a", "photo_1", texts = mapOf(PhotoSetup.PHOTO to kept))
        val before = BackupContent(emptyMap(), 0L, mapOf(AliveSettings.DESIGNS to AliveDesignText.write(listOf(design))))
        BigChangeStore(context).last = BigChange.of(BigChange.Kind.IMPORT, null, 1L, before, BackupContent(emptyMap(), 0L), emptySet())
        AliveFiles.sweep(context)
        assertEquals(setOf("own_$kept.jpg", "own_$recent.jpg"), left())
        BigChangeStore(context).last = null
        AliveFiles.sweep(context)
        assertEquals(setOf("own_$recent.jpg"), left())
    }
}
