package com.eggfine.hypergo.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** A text that is missing in a language appears in English, and one with another placeholder ends in a crash. */
class LanguagesTest {
    private val english = texts(File("src/main/res/values"))
    private val folders = File("src/main/res").listFiles { file -> File(file, "strings.xml").exists() && file.name != "values" }!!
    private val others = folders.associate { it.name to texts(it) }

    private fun texts(folder: File, name: String = "strings.xml"): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(folder, name)).documentElement.childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    /** Which value goes where: %1$s counts by its number, a plain %s by its position. */
    private fun placeholders(text: String): List<String> {
        var next = 0
        return PLACEHOLDER.findAll(text).map { found ->
            val (number, type) = found.destructured
            number.ifEmpty { "${++next}" } + type
        }.distinct().sorted().toList()
    }

    @Test
    fun `every language has every text`() {
        assertEquals(6, others.size)
        for ((language, texts) in others) {
            assertEquals("missing in $language", emptySet<String>(), english.keys - texts.keys)
            assertEquals("only in $language", emptySet<String>(), texts.keys - english.keys)
        }
    }

    @Test
    fun `every language has the same words to search by`() {
        val file = "strings_search.xml"
        val words = texts(File("src/main/res/values"), file)
        assertTrue(words.size > 200)
        assertEquals(6, folders.size)
        val problems = folders.sorted().flatMap { folder ->
            val own = texts(folder, file)
            (words.keys - own.keys).map { "$it is missing in res/${folder.name}/$file" } +
                (own.keys - words.keys).map { "$it is only in res/${folder.name}/$file: add it to all languages or remove it" } +
                own.filterValues { it.isBlank() }.keys.map { "$it is empty in res/${folder.name}/$file" }
        }
        assertTrue(problems.joinToString("\n", "\n", "\n"), problems.isEmpty())
    }

    @Test
    fun `every text takes the same values`() {
        assertTrue(english.values.any { placeholders(it).isNotEmpty() })
        for ((language, texts) in others) for ((name, text) in texts) {
            assertEquals("$name in $language", placeholders(english.getValue(name)), placeholders(text))
        }
    }

    /** Texts are written with commas, brackets or short sentences instead. Comments may have one. */
    @Test
    fun `no text is divided by a middle dot`() {
        // SegmentTokens has it among the separators that users write themselves.
        val files = File("src/main").walkTopDown().filter { it.extension == "kt" && it.name != "SegmentTokens.kt" || it.extension == "xml" }.toList()
        assertTrue(files.any { it.name == "strings.xml" } && files.any { it.extension == "kt" })
        val found = files.flatMap { file ->
            file.readLines().map { it.trim() }.filter { line -> DOT.containsMatchIn(line) && COMMENT.none(line::startsWith) }.map { "${file.path}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    /** One thing has one name, here the line at the bottom of the screen. Whoever searches for its other names still finds it. */
    @Test
    fun `the gesture bar has one name`() {
        val folder = File("src/main/res/values-zh-rCN")
        for (name in listOf("小白条", "底部横条")) {
            assertEquals(emptyMap<String, String>(), texts(folder).filter { (key, text) -> name in text && !key.startsWith("release_") })
            assertTrue(name, texts(folder, "strings_search.xml").values.any { name in it })
        }
    }

    private companion object {
        val PLACEHOLDER = Regex("""(?<!%)%(?:(\d+)\$)?\d*(?:\.\d+)?([sdf])""")
        val DOT = Regex("""[·•]|\\u(?i:00b7|2022)""")
        val COMMENT = listOf("//", "/*", "*", "<!--")
    }
}
