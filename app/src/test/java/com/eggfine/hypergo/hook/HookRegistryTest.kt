package com.eggfine.hypergo.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A strategy that nobody lists, or that is listed for another app, would simply never run. */
class HookRegistryTest {
    private class Strategy(val name: String, val packageName: String, val isSystemServer: Boolean)

    private val sources = File("src/main/java/com/eggfine/hypergo/hook").walk().filter { it.extension == "kt" }
        .associateWith { it.readText().replace("\r\n", "\n") }

    private val strategies = sources.flatMap { (file, text) ->
        // Its own ones, or else those of the files beside it.
        val constants = constantsOf(sources.filterKeys { it.parent == file.parent }.values.joinToString("\n")) + constantsOf(text)
        Regex("""(?:class|object) (\w+)[^\n{]*(?:\([^{]*?\))?\s*:\s*HookStrategy\s*\{""").findAll(text).map { found ->
            val body = text.substring(found.range.last).take(1500)
            val target = Regex("""targetPackage(?:: String)?(?:\s*get\(\))?\s*=\s*(\S+)""").find(body)!!.groupValues[1]
            val name = found.groupValues[1].let { if (it == "Strategy") "${file.nameWithoutExtension}.Strategy" else it }
            Strategy(name, constants[target] ?: target.trim('"'), Regex("""isSystemServer(?:: Boolean)?(?:\s*get\(\))?\s*=\s*true""").containsMatchIn(body))
        }
    }

    private fun constantsOf(text: String) =
        Regex("""const val (\w+)(?:: String)? = "([^"]+)"""").findAll(text).associate { it.groupValues[1] to it.groupValues[2] }

    private val registry = sources.entries.single { it.key.name == "HookRegistry.kt" }.value

    /** The names in the list that follows [start]. */
    private fun listed(start: String): List<String> {
        val from = registry.indexOf(start)
        assertTrue("no list for $start", from >= 0)
        val open = registry.indexOf("listOf(", from) + "listOf(".length
        var depth = 1
        var end = open
        while (depth > 0) when (registry[end++]) { '(' -> depth++; ')' -> depth-- }
        return Regex("""([A-Z]\w+(?:\.\w+)?)\(|(statusBarGestures)\b(?!:)""").findAll(registry.substring(open, end))
            .map { it.groupValues[1].ifEmpty { "StatusBarGestureStrategy" } }.toList()
    }

    @Test
    fun `every strategy is listed for its package`() {
        assertTrue(strategies.size > 100)
        for ((packageName, group) in strategies.groupBy { if (it.isSystemServer) "system" else it.packageName }) {
            val start = when (packageName) {
                "system" -> "fun system()"
                "com.android.systemui" -> "fun systemUi()"
                else -> "\"$packageName\" ->"
            }
            assertEquals(packageName, group.map { it.name }.sorted(), listed(start).sorted())
        }
    }

    /** HyperOS 4 runs Telecom within the system, and older versions in a process of its own. */
    @Test
    fun `Telecom is found in both places`() = HookRegistry.of("com.android.server.telecom").forEach {
        assertTrue(it.id, it.matchesProcess("system_server") && it.matchesProcess("com.android.server.telecom"))
        assertFalse(it.id, it.matchesProcess("com.android.phone"))
    }

    @Test
    fun `the bridge comes first`() = assertEquals("SystemBridge.Strategy", listed("fun system()").first())
}
