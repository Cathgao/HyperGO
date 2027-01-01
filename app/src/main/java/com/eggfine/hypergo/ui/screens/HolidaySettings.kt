package com.eggfine.hypergo.ui.screens

import android.text.format.DateFormat
import android.view.ContextThemeWrapper
import android.widget.NumberPicker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@Composable
internal fun HolidaySettings(state: HyperGoUiState, enable: (Boolean) -> Unit, save: (MonthDay?) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "MMMMd") }
    val title = stringResource(R.string.festive_my_birthday)
    val privacy = stringResource(R.string.festive_private)
    var browsing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    HyperGoSectionTitle(stringResource(R.string.festive_section))
    HyperGoCard {
        HyperGoSwitchItem(
            title = stringResource(R.string.festive_effect),
            summary = stringResource(R.string.festive_summary),
            checked = state.festiveEnabled,
            onCheckedChange = enable
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.festive_gallery),
            summary = stringResource(R.string.festive_gallery_note),
            onClick = { browsing = true }
        )
        HyperGoDivider()
        HyperGoActionItem(
            title = title, summary = privacy,
            trailingText = state.birthday?.format(DateTimeFormatter.ofPattern(pattern, locale))
                ?: stringResource(R.string.not_set),
            onClick = { editing = true }
        )
    }
    if (browsing) FestivalGallery(state) { browsing = false }
    if (!editing) return
    val dark = LocalIsDarkTheme.current
    val pickerTheme = if (dark) android.R.style.Theme_Material else android.R.style.Theme_Material_Light
    var date by remember { mutableStateOf(state.birthday ?: MonthDay.now()) }
    HyperGoModalDialog(
        show = true, title = title, summary = privacy, onDismissRequest = { editing = false },
        content = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                val monthFirst = pattern.indexOfAny(charArrayOf('M', 'L')) < pattern.indexOf('d')
                for (month in listOf(monthFirst, !monthFirst)) {
                    AndroidView(
                        factory = { context ->
                            NumberPicker(ContextThemeWrapper(context, pickerTheme)).apply {
                                textColor = if (dark) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                                minValue = 1
                                maxValue = if (month) 12 else date.month.maxLength()
                                if (month) displayedValues = java.time.Month.values().map {
                                    it.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
                                }.toTypedArray()
                                setOnValueChangedListener { _, _, n ->
                                    date = if (month) date.withMonth(n) else date.withDayOfMonth(n)
                                }
                            }
                        },
                        update = {
                            if (!month) it.maxValue = date.month.maxLength()
                            it.value = if (month) date.monthValue else date.dayOfMonth
                        }
                    )
                }
            }
        },
        actions = {
            if (state.birthday != null) HyperGoDialogButton(
                stringResource(R.string.clear), { save(null); editing = false }, Modifier.weight(1f)
            )
            HyperGoDialogButton(stringResource(R.string.cancel), { editing = false }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.ok), { save(date); editing = false }, Modifier.weight(1f), isPrimary = true)
        }
    )
}
