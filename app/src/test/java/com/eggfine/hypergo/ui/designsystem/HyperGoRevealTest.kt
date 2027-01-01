package com.eggfine.hypergo.ui.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperGoRevealTest {
    /** What may come and go at once: results of a search, lists that grow by a row, and what does not change while the page is open. */
    private val atOnce = setOf(
        "settings.isNotEmpty() || isLimited", "apps.isNotEmpty()", "phone.isNotEmpty()", "shadeClockObstacle != null",
        "reordering && canReorder", "position < count - 1", "rememberNotificationIconsOff()", "spec.slot == \"alarm_clock\"", "lights.isNotEmpty()",
        "style.rows.size < MyDeviceConfig.MAX_ROWS", "style.savedLooks.size < MyDeviceConfig.MAX_SAVED_LOOKS", "!nav.mBackEnabled"
    )

    @Test
    fun `rows below a switch come out from under it`() {
        val pages = File("src/main/java/com/eggfine/hypergo/ui/screens").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(pages.sumOf { Regex("""\bHyperGoReveal\(""").findAll(it.readText()).count() } > 50)
        // A divider soon after the start of the block means that rows follow.
        val group = Regex("""\b(?:if \((.*)\)|(MyDeviceConfig\.[A-Z_]+) ->) \{\n(?:.*\n){0,4}?\s*(?:if \(.*\) )?HyperGoDivider\(\)""")
        val found = pages.flatMap { page ->
            group.findAll(page.readText()).map { it.groupValues[1] + it.groupValues[2] }.filter { it !in atOnce }.map { "${page.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `rows that leave do not read what their switch changed`() {
        val kept = Regex("""\brememberWhile\(""")
        assertTrue(File("src/main/java/com/eggfine/hypergo/ui/screens").walkTopDown().filter { it.extension == "kt" }.sumOf { kept.findAll(it.readText()).count() } >= 6)
        val clock = File("src/main/java/com/eggfine/hypergo/ui/screens/statusbar/StatusBarPagesA.kt").readText()
        // That pattern is the one of the system as soon as the clock is not centered any more.
        assertTrue("config.shadeDatePattern" !in clock && "centered.shadeDatePattern" in clock)
    }

    @Test
    fun `rows fade without a buffer of their own, which was empty for a frame`() {
        val reveal = File("src/main/java/com/eggfine/hypergo/ui/designsystem/HyperGoReveal.kt").readText()
        assertTrue("CompositingStrategy.ModulateAlpha" in reveal && !Regex("""\bfade(In|Out)\(""").containsMatchIn(reveal))
    }
}
