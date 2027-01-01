package com.eggfine.hypergo.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * tools/compat/names.py wrote down which names of the system are in which version of HyperOS. These tests see to it that the
 * code is not written with any other, as a wrong name does nothing at all, and nobody would tell before a user does.
 */
class SystemNamesTest {
    private class Rule(val kind: String, val pattern: Regex, val each: Regex?)

    private data class Use(val file: String, val kind: String, val name: String)

    private fun lines(name: String) = javaClass.getResourceAsStream("/system_names/$name")!!.bufferedReader().readLines()

    private val rules = lines("patterns.txt").filter { it.isNotEmpty() && it[0] != '#' }.map { it.split('\t') }
        .map { Rule(it[0], Regex(it[1]), it.getOrNull(2)?.let(::Regex)) }

    /** Why a name may be missing. */
    private val exempt = lines("exempt.txt").filter { it.isNotEmpty() && it[0] != '#' }.map { it.split('\t') }
        .associate { Use(it[0], it[1], it[2]) to it.getOrElse(3) { "" } }

    private val versions = lines("names.txt").first { it.startsWith("# versions ") }.removePrefix("# versions ").split(' ')

    /** The versions that have a name, by its kind and itself. */
    private val known: Map<Pair<String, String>, Set<String>> = buildMap {
        var kind = ""
        var there = emptySet<String>()
        for (line in lines("names.txt")) when {
            line.startsWith("#") -> Unit
            line.startsWith("[") -> line.trim('[', ']').split(' ').let { kind = it[0]; there = it.drop(1).map { v -> v.trimEnd('?') }.toSet() }
            else -> put(kind to line, there)
        }
    }

    // What follows does the same as names.py.

    private val tokens = Regex(""""{3}[\s\S]*?"{3}|"[^"\\\n]*(?:\\.[^"\\\n]*)*"|//[^\n]*|/\*[\s\S]*?\*/""")
    private val constant = Regex("""\bval (\w+)(?:: String)? = "([^"\n]+)"""")
    private val inserted = Regex("""(?<!\\)\$(?:\{(?:\w+\.)?(\w+)\}|(\w+))""")

    private fun insert(text: String, constants: Map<String, String>) = inserted.replace(text) {
        constants[it.groupValues[1].ifEmpty { it.groupValues[2] }] ?: it.value
    }

    private fun constantsOf(text: String) = constant.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }

    private fun usesIn(texts: Map<File, String>): Map<Use, Int> {
        val plain = texts.mapValues { (_, text) ->
            tokens.replace(text) { if (it.value[0] == '"') it.value else it.value.replace(Regex("""[^\n]"""), " ") }
        }
        val beside = plain.entries.groupBy({ it.key.parent }, { constantsOf(it.value) })
        val found = linkedMapOf<Use, Int>()
        for ((file, text) in plain) {
            var constants = beside.getValue(file.parent).fold(emptyMap<String, String>()) { all, one -> all + one } + constantsOf(text)
            repeat(3) { constants = constants.mapValues { insert(it.value, constants) } }
            val code = insert(text, constants).replace("\\$", "$")
            fun note(kind: String, name: String, at: Int) = found.putIfAbsent(Use(file.name, kind, name), code.take(at).count { it == '\n' } + 1)
            for (rule in rules) for (match in rule.pattern.findAll(code)) {
                val last = match.groups[match.groups.size - 1]!!
                if (rule.each == null) note(rule.kind, last.value, last.range.first)
                else for (one in rule.each.findAll(last.value)) note(rule.kind, one.groupValues[1], last.range.first + one.range.first)
            }
        }
        return found
    }

    private val uses = usesIn(
        File("src/main/java/com/eggfine/hypergo/hook").walk().sorted()
            .filter { it.extension == "kt" && it.parentFile?.name != "compat" && it.name != "ReflectHelper.kt" }
            .associateWith { it.readText().replace("\r\n", "\n") }
    )

    /** What is wrong with the names in [uses]. */
    private fun problems(uses: Map<Use, Int>) = uses.filterKeys { it !in exempt }.mapNotNull { (use, line) ->
        val there = known[use.kind to use.name]
        when {
            there == null -> "${use.file}:$line  ${use.kind} ${use.name} is not known"
            versions.last() !in there -> "${use.file}:$line  ${use.kind} ${use.name} is gone in ${versions.last()}"
            else -> null
        }
    }

    @Test
    fun `every name is one that the system has`() {
        assertTrue("only ${uses.size} names were found in the code", uses.size > 2000)
        assertEquals(HELP, "", problems(uses).joinToString("\n"))
    }

    @Test
    fun `every exemption is still needed and says why`() {
        assertEquals("Without a reason in exempt.txt", emptyList<Use>(), exempt.filterValues { it.isBlank() }.keys.toList())
        assertEquals(
            "The code does not use these any more. Take them out of app/src/test/resources/system_names/exempt.txt",
            "", exempt.keys.filter { it !in uses }.joinToString("\n") { "${it.file}  ${it.kind} ${it.name}" }
        )
    }

    @Test
    fun `names are read out of the code`() {
        val code = """
            private const val SHELL = "com.android.wm"
            // invokeMethod(it, "inComment")
            val url = "https://example.com" // getFieldValue<Any>(it, "inCommentToo")
            loadClassOrNull(classLoader, "${'$'}SHELL.Windows\${'$'}Inner")
            ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(host.get(), "mOuter"), "getInner", 1)
            ReflectHelper.findMethodExactOrR8(
                owner,
                "onSeveralLines"
            )
            for (name in listOf("first", "second")) use(name)
            for ((name, count) in listOf("third" to 1)) use(name, count)
            watch("onWatched", 2)
            skin.after(handles, tile, "onHandled", 2) { view, _ -> sync(view) }
            val spec = words("inWords")
            startActivity("com.example.action.VIEW_IT")
        """.trimIndent()
        assertEquals(
            setOf("class com.android.wm.Windows\$Inner", "field mOuter", "method getInner", "method onSeveralLines",
                "member first", "member second", "member third", "method onWatched", "method onHandled", "field inWords"),
            usesIn(mapOf(File("hook/Some.kt") to code)).keys.map { "${it.kind} ${it.name}" }.toSet()
        )
    }

    @Test
    fun `a wrong name is told`() {
        val wrong = usesIn(mapOf(File("hook/Some.kt") to "\nReflectHelper.invokeMethod(it, \"getNoSuchThing\")"))
        assertEquals(listOf("Some.kt:2  method getNoSuchThing is not known"), problems(wrong))
    }

    private companion object {
        const val HELP = "Nothing is known of these names, or HyperOS does not have them any more. If they are right, run " +
            "`python tools/compat/names.py --write` with the apps of tools/compat/archive.py. If they are missing on purpose, " +
            "add them to app/src/test/resources/system_names/exempt.txt with the reason. See docs/compat.md"
    }
}
