package com.eggfine.hypergo.ui.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What every page has to do, and what is easily forgotten on a new one. */
class PageFrameTest {
    private val sources = File("src/main/java/com/eggfine/hypergo/ui").walkTopDown().filter { it.extension == "kt" }.associate { it.name to it.readText() }

    @Test
    fun `a screen reader can jump to every group of a Flyme page`() {
        assertTrue("heading()" in sources.getValue("HyperGoFlyme.kt").substringAfter("fun HyperGoFlymeSection").substringBefore("\n\n"))
        val without = sources.filter { (name, text) -> name != "HyperGoFlyme.kt" && Regex("""\bFlymeSection\(""").containsMatchIn(text) }
        assertEquals(emptySet<String>(), without.keys)
    }

    @Test
    fun `a list below the top bar also keeps clear of the sides`() {
        // A list that only takes the room above and below would run under the camera and the navigation buttons in landscape.
        val own = Regex("""contentPadding = PaddingValues\(\s*top = [^\n]*calculateTopPadding""")
        assertEquals(emptySet<String>(), sources.filter { own.containsMatchIn(it.value) }.keys)
    }
}
