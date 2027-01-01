package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OtherModulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val own = setOf("system", "com.android.systemui")

    private fun apk(vararg entries: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }

    private fun module(name: String, vararg scopes: String) = OtherModule(name, "org.example.$name", "1.0", scopes.toSet())

    @Test
    fun `a module is known by what is in its package`() {
        val entry = "META-INF/xposed/java_init.list" to "org.example.Entry"
        assertNull(OtherModules.scopesIn(apk("classes.dex" to "")))
        assertNull(OtherModules.scopesIn(folder.newFile()))
        assertNull(OtherModules.scopesIn(File(folder.root, "gone")))
        assertEquals(emptySet<String>(), OtherModules.scopesIn(apk(entry)))
        assertEquals(own, OtherModules.scopesIn(apk(entry, "META-INF/xposed/scope.list" to "system\r\n\n# more\n com.android.systemui")))
    }

    /** HyperGO is one itself. */
    @Test
    fun `it reads the names that modules really use`() {
        val root = File("src/main/resources")
        val files = root.walk().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath to it.readText() }.toList()
        assertEquals(true, OtherModules.scopesIn(apk(*files.toTypedArray()))?.containsAll(own))
    }

    @Test
    fun `only modules for the same apps are named`() {
        val modules = listOf(module("bar", "com.android.systemui"), module("core", "android"), module("chat", "com.example.chat"), module("silent"))
        assertEquals(
            "bar 1.0（org.example.bar）、core 1.0（org.example.core）。另有 1 个模块没写明改哪些应用",
            OtherModules.describe(modules, own)
        )
        assertEquals("没看到", OtherModules.describe(listOf(module("chat", "com.example.chat")), own))
        assertEquals("取不到，没有读取应用列表的权限", OtherModules.describe(null, own))
    }
}
