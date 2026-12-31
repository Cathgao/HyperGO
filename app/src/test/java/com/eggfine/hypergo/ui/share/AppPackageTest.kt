package com.eggfine.hypergo.ui.share

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.random.Random

class AppPackageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file(name: String, size: Int) = File(folder.root, name).apply { writeBytes(Random(size).nextBytes(size)) }

    @Test
    fun `the name says which app and version it is`() {
        assertEquals("微信_8.0.50.apk", AppPackage.fileNameOf("微信", "8.0.50", "com.tencent.mm", "apk"))
        assertEquals("com.example.apks", AppPackage.fileNameOf("  ", "", "com.example", "apks"))
        assertEquals("a b c_1 2.apk", AppPackage.fileNameOf("a/b\n: c", "1/2", "com.example", "apk"))
        assertEquals("hidden_1.apk", AppPackage.fileNameOf("..hidden", "1.", "com.example", "apk"))
        assertEquals("a".repeat(59) + "_1.apk", AppPackage.fileNameOf("a".repeat(59) + "\uD83D\uDE00", "1", "com.example", "apk"))
    }

    @Test
    fun `several files leave as one`() {
        val base = file("base.apk", 100)
        assertEquals("App_1.apk", AppPackage("com.example", "App", "1", listOf(base)).fileName)
        val split = AppPackage("com.example", "", "1", listOf(base, file("split_config.zh.apk", 50)))
        assertEquals("com.example_1.apks", split.fileName)
        assertEquals("com.example", split.label)
        assertEquals(150, split.size)
        assertEquals("application/vnd.android.package-archive", AppFileProvider.typeOf("App_1.apk"))
        assertEquals("application/octet-stream", AppFileProvider.typeOf("App_1.apks"))
    }

    @Test
    fun `a bundle holds every file as it is`() {
        val files = listOf(file("base.apk", 700_000), file("split_config.arm64_v8a.apk", 1), file("split_empty.apk", 0))
        val bundle = File(folder.root, "all.apks")
        val steps = ArrayList<Long>()
        AppPackage.bundle(files, bundle.outputStream(), steps::add)
        assertEquals(steps.sorted(), steps)
        assertEquals(2 * files.sumOf { it.length() }, steps.last())
        ZipFile(bundle).use { zip ->
            assertEquals(files.map { it.name }, zip.entries().asSequence().map { it.name }.toList())
            for (file in files) {
                val entry = zip.getEntry(file.name)
                assertEquals(ZipEntry.STORED, entry.method)
                assertArrayEquals(file.readBytes(), zip.getInputStream(entry).readBytes())
            }
        }
        // Some installers read it from front to back.
        ZipInputStream(bundle.inputStream()).use { zip ->
            for (file in files) {
                assertEquals(file.name, zip.nextEntry?.name)
                assertArrayEquals(file.readBytes(), zip.readBytes())
            }
        }
    }

    @Test
    fun `cancelling ends the work`() {
        val stop = IllegalStateException("cancelled")
        val thrown = runCatching {
            AppPackage.bundle(listOf(file("base.apk", 900_000)), File(folder.root, "all.apks").outputStream()) { throw stop }
        }.exceptionOrNull()
        assertEquals(stop, thrown)
    }

    @Test
    fun `old bundles go and recent ones stay`() {
        val now = 1_800_000_000_000
        val hour = TimeUnit.HOURS.toMillis(1)
        assertFalse(Bundles.isOld("${now - hour / 2}", hour, now))
        assertTrue(Bundles.isOld("${now - hour * 2}", hour, now))
        assertTrue(Bundles.isOld("${now + hour}", hour, now))
        assertTrue(Bundles.isOld("else", hour, now))
    }
}
