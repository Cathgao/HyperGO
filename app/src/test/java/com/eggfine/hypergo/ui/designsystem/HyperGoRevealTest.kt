package com.eggfine.hypergo.ui.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperGoRevealTest {
    /** What may come and go at once: lists that grow by a row, and parts of a list that never changes. */
    private val atOnce = setOf(
        "style.rows.size < MyDeviceConfig.MAX_ROWS", "spec.slot == \"alarm_clock\"", "position < count - 1", "isLimited",
        "shadeClockObstacle != null", "lights.isNotEmpty()", "reordering && canReorder"
    )

    @Test
    fun `rows below a switch come out from under it`() {
        val pages = File("src/main/java/com/eggfine/hypergo/ui/screens").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(pages.sumOf { Regex("""\bHyperGoReveal\(""").findAll(it.readText()).count() } > 50)
        // A divider first thing in the block means that rows follow.
        val group = Regex("""\bif \((.*)\) \{\n\s*(?:if \(.*\) )?HyperGoDivider\(\)""")
        val found = pages.flatMap { page -> group.findAll(page.readText()).map { it.groupValues[1] }.filter { it !in atOnce }.map { "${page.name}: $it" } }
        assertEquals(emptyList<String>(), found)
    }
}
