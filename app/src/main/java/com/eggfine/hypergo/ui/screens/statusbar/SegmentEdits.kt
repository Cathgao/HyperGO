package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens

/** Puts [token] where the cursor is. Selected text is replaced, like when typing. */
internal fun TextFieldValue.withToken(token: String): TextFieldValue {
    val from = selection.min.coerceIn(0, text.length)
    val to = selection.max.coerceIn(0, text.length)
    return TextFieldValue(text.replaceRange(from, to, token), TextRange(from + token.length))
}

/** Whether a token was begun and not finished. Pairs of braces around a token are a text like any other. */
internal fun hasUnclosedToken(text: String): Boolean {
    var open = 0
    for (c in text) if (c == '{') open++ else if (c == '}' && open > 0) open--
    return open > 0
}

/** Whether nothing in [text] would be shown the way it was typed. */
internal fun isSavable(text: String): Boolean = !hasUnclosedToken(text) && SegmentTokens.invalidTokens(text).isEmpty()

/** With a copy of a segment right behind it. The copy is on the same line and takes over the line break. */
internal fun SegmentText.withCopyOf(index: Int): SegmentText {
    val segment = segments.getOrNull(index) ?: return this
    return copy(segments = segments.take(index) + segment.copy(lineBreak = false) + segment + segments.drop(index + 1))
}

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
