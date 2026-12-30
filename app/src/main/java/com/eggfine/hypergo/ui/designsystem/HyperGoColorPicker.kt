package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.eggfine.flymeui.FlymeColorItem
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import top.yukonga.miuix.kmp.basic.HsvColorPicker
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** A setting that holds a colour such as "#FFFFFF" or, with transparency, "#80FFFFFF". */
@Composable
fun HyperGoColorItem(
    title: String,
    value: String,
    defaultValue: String,
    onValueConfirm: (String) -> Unit
) {
    if (LocalFlymeControls.current) {
        FlymeColorItem(title, parseColorCode(value), parseColorCode(defaultValue)) { onValueConfirm(formatColorCode(it)) }
        return
    }
    var showPicker by remember { mutableStateOf(false) }

    HyperGoActionItem(
        title = title,
        trailingText = value,
        trailingContent = parseColorCode(value)?.let { color ->
            {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(1.dp, LocalHyperGoColors.current.divider, CircleShape)
                )
            }
        },
        onClick = { showPicker = true }
    )

    HyperGoBottomSheet(show = showPicker, title = title, onDismiss = { showPicker = false }) {
        ColorPickerContent(value = value, defaultValue = defaultValue) {
            showPicker = false
            onValueConfirm(it)
        }
    }
}

@Composable
private fun ColorPickerContent(value: String, defaultValue: String, onConfirm: (String) -> Unit) {
    var code by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val typedColor = parseColorCode(code.text)
    var color by remember { mutableStateOf(typedColor ?: parseColorCode(defaultValue) ?: Color.White) }

    Column(Modifier.padding(horizontal = 16.dp)) {
        HsvColorPicker(
            color = color,
            onColorChanged = {
                color = it
                val text = formatColorCode(it)
                code = TextFieldValue(text, TextRange(text.length))
            }
        )
        Spacer(Modifier.height(16.dp))
        HyperGoDialogTextField(
            value = code,
            onValueChange = { input ->
                code = input
                parseColorCode(input.text)?.let { color = it }
            },
            placeholder = stringResource(R.string.color_code),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { typedColor?.let { onConfirm(formatColorCode(it)) } })
        )
        if (typedColor == null) {
            val message = stringResource(R.string.color_code_invalid, defaultValue)
            val modifier = Modifier.padding(start = 4.dp, top = 6.dp)
            if (LocalUiStyle.current == UiStyle.MIUIX) {
                MiuixText(
                    text = message,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                    modifier = modifier
                )
            } else {
                M3Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = modifier
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HyperGoDialogButton(
                text = stringResource(R.string.use_default_color),
                onClick = { onConfirm(defaultValue) },
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                enabled = typedColor != null,
                onClick = { typedColor?.let { onConfirm(formatColorCode(it)) } },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Reads RRGGBB or AARRGGBB, with or without "#". */
internal fun parseColorCode(text: String): Color? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 && digits.length != 8) return null
    val argb = digits.toLongOrNull(16)?.takeIf { digits.all { c -> c.isLetterOrDigit() } } ?: return null
    return Color(if (digits.length == 6) argb or 0xFF000000 else argb)
}

internal fun formatColorCode(color: Color): String {
    val argb = color.toArgb()
    return if (color.alpha >= 1f) "#%06X".format(null, argb and 0xFFFFFF) else "#%08X".format(null, argb)
}
