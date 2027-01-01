package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import com.eggfine.hypergo.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A default is written in two ways only: 100% (default) where the value is known, and System default where the system decides. */
class DefaultWordingTest {
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    /** The texts of [folder], enough of an app to ask the catalog for its labels. */
    @Suppress("DEPRECATION")
    private class Texts(folder: String, private val names: Map<Int, String>) : Resources(null, null, null) {
        val all = File("src/main/res/$folder").listFiles { file -> file.extension == "xml" }!!.flatMap { file ->
            Regex("""<string name="(\w+)"[^>]*>([^<]*)</string>""").findAll(file.readText()).map { it.groupValues[1] to it.groupValues[2] }
        }.toMap()

        override fun getString(id: Int) = all.getValue(names.getValue(id))
        override fun getString(id: Int, vararg formatArgs: Any?) = getString(id).format(*formatArgs)
    }

    @Test
    fun `every setting names its default in one of two ways`() {
        for ((folder, word) in listOf("values-zh-rCN" to "默认", "values" to "default", "values-de" to "Standard")) {
            val texts = Texts(folder, names)
            val system = texts.all.getValue("system_default")
            val known = texts.all.getValue("value_default").substringAfter("s")
            assertTrue(listOf(system, known).all { word.lowercase() in it.lowercase() })
            val labels = SettingCatalog.entries.associateWith { it.valueText(texts, SettingEntry.DEFAULTS) }
            assertTrue(labels.size > 400)
            val others = labels.filterValues { word.lowercase() in it.lowercase() }
                .filterValues { !it.endsWith(system) && !it.endsWith(known) && !Regex(Regex.escape(system) + """[ （(].*[）)]""").matches(it) }
            assertEquals(emptyMap<String, String>(), others.map { (entry, label) -> entry.title(texts) to label }.toMap())
        }
    }

    @Test
    fun `no page calls its default just default`() {
        val uses = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().filter { "R.string.default_value" in it }.map { "${file.name}: ${it.trim()}" }
        }.toList()
        // The button that goes back to it.
        assertEquals(listOf("HyperGoComponents.kt: text = stringResource(R.string.default_value),"), uses)
    }
}
