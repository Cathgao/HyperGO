package com.eggfine.hypergo.data

import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.share.toValues
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What is stored on the phones of others, in their backups and in codes they shared has to stay readable.
 *
 * `setting_types.txt` holds the name and type of every setting that was ever published. When a setting was
 * renamed or got another type on purpose, first make sure that the old one is still read, as
 * `StatusBarConfig.fromPreferences` does for others. Then, and before a release with new settings, write the
 * file again and commit it: `UPDATE_SETTING_TYPES=1 ./gradlew :app:testDebugUnitTest --rerun --tests '*SettingTypesTest'`
 */
class SettingTypesTest {
    private val defaults = ConfigSnapshot().toValues()
    private val types = SettingTypes.of()

    private fun lines() = types.toSortedMap().map { (key, types) -> "$key ${types.map { it.simpleName }.sorted().joinToString("|")}" }

    @Test
    fun `published settings keep their name and type`() {
        if (System.getenv("UPDATE_SETTING_TYPES") == "1") File("src/test/resources/setting_types.txt").writeText(lines().joinToString("\n", postfix = "\n"))
        val published = javaClass.getResource("/setting_types.txt")!!.readText().lines().filter { it.isNotBlank() }
        assertTrue(published.size > 400)
        assertEquals("Renamed, removed or of another type, see SettingTypesTest", emptyList<String>(), published - lines().toSet())
    }

    @Test
    fun `everything is read with the type it is stored with`() {
        for ((key, value) in defaults) assertEquals(key, setOf(value.javaClass), types[key])
        assertEquals(defaults, SettingTypes.fitting(defaults))
    }

    private fun backup(vararg entries: Pair<String, Pair<String, Any>>) = JSONObject().put("schema", 1).put("exportedAt", 5L).put("entries", JSONObject().apply {
        for ((key, entry) in entries) put(key, JSONObject().put("t", entry.first).put("v", entry.second))
    }).toString()

    @Test
    fun `values of the wrong type are left out and counted`() {
        val read = BackupAndRestoreHelper.parse(backup(
            "app_theme" to ("i" to 1), "festive_enabled" to ("s" to "yes"), "module_enabled" to ("i" to 0), "ui_style" to ("b" to true),
            "theme_mode" to ("s" to "DARK"), "update_check_enabled" to ("b" to false)
        ))!!
        assertEquals(mapOf("theme_mode" to "DARK", "update_check_enabled" to false), read.values)
        assertEquals(4, read.skipped)
    }

    @Test
    fun `values that are not what they say they are`() {
        val read = BackupAndRestoreHelper.parse(backup(
            "festive_enabled" to ("b" to "yes"), "theme_mode" to ("s" to 3), "app_theme" to ("x" to "GLASS"), "update_check_enabled" to ("b" to false)
        ))!!
        assertEquals(mapOf("update_check_enabled" to false), read.values)
        assertEquals(3, read.skipped)
        assertNull(BackupAndRestoreHelper.parse(backup("festive_enabled" to ("s" to "yes"))))
    }

    @Test
    fun `the choices for the Alive wallpapers are counted too`() {
        val root = JSONObject(backup("update_check_enabled" to ("b" to false)))
        root.put("alive", JSONObject(backup("wallpaper" to ("i" to 3), "designs" to ("s" to ""), "from_later" to ("i" to 1))).getJSONObject("entries"))
        val read = BackupAndRestoreHelper.parse(root.toString())!!
        assertEquals(mapOf("designs" to "", "from_later" to 1), read.alive)
        assertEquals(1, read.skipped)
    }

    @Test
    fun `any setting of the wrong type is found`() {
        for ((key, value) in defaults) {
            val wrong: Any = if (value is String) 1 else "1"
            assertFalse(key, key in SettingTypes.fitting(defaults + (key to wrong)))
        }
    }

    @Test
    fun `a backup as it was always written comes through whole`() {
        val entries = JSONObject()
        val values = defaults + mapOf("app_theme" to "GLASS", "a_setting_from_long_ago" to 7, "another_one" to "text")
        for ((key, value) in values) {
            val type = when (value) { is Boolean -> "b"; is Int -> "i"; is Float -> "f"; is Long -> "l"; else -> "s" }
            entries.put(key, JSONObject().put("t", type).put("v", if (value is Float) value.toDouble() else value))
        }
        entries.put("_hypergo_needs_remote_sync", JSONObject().put("t", "b").put("v", true))
        val read = BackupAndRestoreHelper.parse(JSONObject().put("entries", entries).toString(2))!!
        assertEquals(values, read.values)
        assertEquals(0, read.skipped)
    }
}
