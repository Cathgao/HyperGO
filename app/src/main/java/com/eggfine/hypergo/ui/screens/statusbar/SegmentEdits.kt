package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Puts [token] where the cursor is. Selected text is replaced, like when typing. */
internal fun TextFieldValue.withToken(token: String): TextFieldValue {
    val from = selection.min.coerceIn(0, text.length)
    val to = selection.max.coerceIn(0, text.length)
    return TextFieldValue(text.replaceRange(from, to, token), TextRange(from + token.length))
}
