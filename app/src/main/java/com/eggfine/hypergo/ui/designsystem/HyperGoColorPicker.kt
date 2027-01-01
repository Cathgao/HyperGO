package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.key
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
import com.eggfine.flymex.FlymeColorItem
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import top.yukonga.miuix.kmp.basic.HsvColorPicker
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.saveable.rememberSaveable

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
    ColorItem(title, listOf(value)) { close ->
        ColorPickerContent(value = value, defaultValue = defaultValue) {
            close()
            onValueConfirm(it)
        }
    }
}

/**
 * Like [HyperGoColorItem], for what stands on a background that can be light or dark. The same window can choose a colour
 * of its own for a light one; [onLight] is `null` as long as there is none.
 */
@Composable
fun HyperGoBackgroundColorItem(
    title: String,
    value: String,
    onLight: String?,
    defaultValue: String,
    onValueConfirm: (value: String, onLight: String?) -> Unit
) = ColorItem(title, listOfNotNull(value, onLight)) { close ->
    fun confirm(color: String, light: String?) {
        close()
        onValueConfirm(color, light)
    }
    var usual by rememberSaveable { mutableStateOf(value) }
    var light by rememberSaveable { mutableStateOf(onLight) }
    var editsLight by rememberSaveable { mutableStateOf(false) }
    if (light != null) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            HyperGoSegmentedTabs(
                options = listOf(stringResource(R.string.dark_background), stringResource(R.string.light_background)),
                selectedIndex = if (editsLight) 1 else 0,
                onSelect = { editsLight = it == 1 }
            )
        }
    }
    key(editsLight) {
        ColorPickerContent(
            value = light?.takeIf { editsLight } ?: usual,
            defaultValue = defaultValue,
            onChange = { if (editsLight) light = it else usual = it },
            below = {
                HyperGoSwitchItem(
                    title = stringResource(R.string.color_on_light),
                    summary = if (light != null) stringResource(R.string.color_on_light_summary) else null,
                    checked = light != null,
                    onCheckedChange = { isOn ->
                        light = if (isOn) usual else null
                        editsLight = isOn
                    }
                )
            }
        ) { if (editsLight) confirm(usual, it) else confirm(it, light) }
    }
}

/** A row with [codes], the first one in words as well. [picker] is the content of the window and gets what closes it. */
@Composable
private fun ColorItem(title: String, codes: List<String>, picker: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var showPicker by rememberSaveable { mutableStateOf(false) }

    HyperGoActionItem(
        title = title,
        trailingText = codes.first(),
        trailingContent = codes.mapNotNull(::parseColorCode).ifEmpty { null }?.let { colors ->
            {
                for (color in colors) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(1.dp, LocalHyperGoColors.current.divider, CircleShape)
                    )
                }
            }
        },
        onClick = { showPicker = true }
    )

    HyperGoBottomSheet(show = showPicker, title = title, onDismiss = { showPicker = false }) {
        picker { showPicker = false }
    }
}

/** @param onChange gets every valid colour on the way to the one that is confirmed */
@Composable
private fun ColorPickerContent(
    value: String,
    defaultValue: String,
    onChange: (String) -> Unit = {},
    below: (@Composable () -> Unit)? = null,
    onConfirm: (String) -> Unit
) {
    var code by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val typedColor = parseColorCode(code.text)
    var color by remember { mutableStateOf(typedColor ?: parseColorCode(defaultValue) ?: Color.White) }

    Column(Modifier.padding(horizontal = 16.dp)) {
        HsvColorPicker(
            color = color,
            onColorChanged = {
                color = it
                val text = formatColorCode(it)
                code = TextFieldValue(text, TextRange(text.length))
                onChange(text)
            }
        )
        Spacer(Modifier.height(16.dp))
        HyperGoDialogTextField(
            value = code,
            onValueChange = { input ->
                code = input
                parseColorCode(input.text)?.let {
                    color = it
                    onChange(formatColorCode(it))
                }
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
    }
    if (below == null) Spacer(Modifier.height(16.dp)) else below()
    Column(Modifier.padding(horizontal = 16.dp)) {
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
