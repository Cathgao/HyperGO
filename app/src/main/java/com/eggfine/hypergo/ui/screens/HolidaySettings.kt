package com.eggfine.hypergo.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.NumberPickerDefaults
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.roundToInt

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
    var date by remember { mutableStateOf(state.birthday ?: MonthDay.now()) }
    HyperGoModalDialog(
        show = true, title = title, summary = privacy, onDismissRequest = { editing = false },
        content = {
            val months = remember(locale) { Month.entries.map { it.getDisplayName(TextStyle.SHORT_STANDALONE, locale) } }
            val monthFirst = pattern.indexOfAny(charArrayOf('M', 'L')) < pattern.indexOf('d')
            Row(Modifier.fillMaxWidth()) {
                for (isMonth in listOf(monthFirst, !monthFirst)) {
                    if (isMonth) Wheel(date.monthValue, 1..12, label = { months[it - 1] }) { date = date.withMonth(it) }
                    else Wheel(date.dayOfMonth, 1..date.month.maxLength(), label = Int::toString) { date = date.onDay(it) }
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

/** The day wheel can still be turning when the month next to it gets shorter. */
internal fun MonthDay.onDay(day: Int): MonthDay = withDayOfMonth(day.coerceAtMost(month.maxLength()))

@Composable
private fun RowScope.Wheel(value: Int, range: IntRange, label: (Int) -> String, onChange: (Int) -> Unit) {
    val colors = LocalHyperGoColors.current
    NumberPicker(
        value = value,
        onValueChange = onChange,
        // It has nothing for screen readers.
        modifier = Modifier.weight(1f).clearAndSetSemantics {
            stateDescription = label(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1)
            setProgress { onChange(it.roundToInt().coerceIn(range)); true }
        },
        range = range,
        label = label,
        wrapAround = true,
        colors = NumberPickerDefaults.colors(selectedTextColor = colors.primaryText, unselectedTextColor = colors.secondaryText)
    )
}
