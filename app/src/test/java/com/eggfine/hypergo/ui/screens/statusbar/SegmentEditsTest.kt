package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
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
}
