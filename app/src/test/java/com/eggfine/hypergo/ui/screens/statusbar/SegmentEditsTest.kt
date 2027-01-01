package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.eggfine.hypergo.hook.core.SegmentCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentEditsTest {
    private fun insert(text: String, selection: TextRange) = TextFieldValue(text, selection).withToken("{ss}").let { it.text to it.selection }

    @Test
    fun tokenReplacesTheSelection() {
        assertEquals("a {ss} c" to TextRange(6), insert("a bbb c", TextRange(2, 5)))
        // Selected from right to left.
        assertEquals("a {ss} c" to TextRange(6), insert("a bbb c", TextRange(5, 2)))
        assertEquals("{ss}" to TextRange(4), insert("abc", TextRange(0, 3)))
    }

    @Test
    fun tokenGoesToTheCursor() {
        assertEquals("ab{ss}c" to TextRange(6), insert("abc", TextRange(2)))
        assertEquals("abc{ss}" to TextRange(7), insert("abc", TextRange(3)))
        assertEquals("{ss}" to TextRange(4), insert("", TextRange.Zero))
    }

    @Test
    fun textWithAWrongTokenIsNotSaved() {
        for (text in listOf("", "HH:mm", "{HH:mm}", "{battery}% {days:L01-01}", "{{HH}}", "a } b")) assertTrue(text, isSavable(text))
        for (text in listOf("{foo_bar}", "{HH:mm} {}", "{days:99}")) assertFalse(text, isSavable(text))
    }

    @Test
    fun textIsNotSavedWhileATokenIsBeingTyped() {
        val token = "{battery}"
        for (length in 1 until token.length) {
            assertFalse(isSavable(token.take(length)))
            assertFalse(isSavable("${token.take(length)} {HH:mm}"))
        }
        assertTrue(isSavable("$token {HH:mm}"))
    }

    @Test
    fun copyKeepsTheStyleAndTheLines() {
        fun copied(code: String, index: Int) = SegmentCodec.encode(SegmentCodec.decode(code).text.withCopyOf(index))
        assertEquals("a | size=9 color=#FF8800\na | size=9 color=#FF8800\nb", copied("a | size=9 color=#FF8800\nb", 0))
        assertEquals("@ align=center\na | size=9\na | size=9 br\nb", copied("@ align=center\na | size=9 br\nb", 0))
        assertEquals("a | br\nb\nb", copied("a | br\nb", 1))
        assertEquals("a", copied("a", 4))
    }

    @Test
    fun movingKeepsAllSegments() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(2, 1))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(1, 2))
    }
}
