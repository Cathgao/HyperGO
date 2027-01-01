package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperGoHapticsTest {
    @Test
    fun `each action has its own feel`() {
        val felt = mutableListOf<HapticFeedbackType>()
        val haptics = HyperGoHaptics(object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                felt += hapticFeedbackType
            }
        })
        haptics.switch(true)
        haptics.switch(false)
        haptics.step()
        haptics.pickUp()
        haptics.done()
        assertEquals(
            listOf(
                HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff, HapticFeedbackType.SegmentTick,
                HapticFeedbackType.LongPress, HapticFeedbackType.Confirm
            ),
            felt
        )
    }

    /** That one is for the handles of selected text, and is hardly felt on some phones. */
    @Test
    fun `nothing borrows the feel of the text cursor`() {
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(sources.isNotEmpty())
        assertEquals(emptyList<String>(), sources.filter { "TextHandleMove" in it.readText() }.map { it.name })
    }

    @Test
    fun `every Material switch can be felt`() {
        val switches = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            Regex("""\bM3Switch\((.*?)\n *\)""", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).map { it.value }
        }.toList()
        assertTrue(switches.size >= 3)
        // One without a callback only shows the state of its row, which vibrates instead.
        assertEquals(emptyList<String>(), switches.filter { "haptics.switch" !in it && "onCheckedChange = null" !in it })
    }
}
