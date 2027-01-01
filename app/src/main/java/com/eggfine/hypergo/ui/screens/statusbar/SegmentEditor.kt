package com.eggfine.hypergo.ui.screens.statusbar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.ui.catalog.half
import com.eggfine.hypergo.ui.catalog.tens
import com.eggfine.hypergo.ui.designsystem.WhileVisible
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryValues
import com.eggfine.hypergo.hook.core.SegmentCodec
import com.eggfine.hypergo.hook.core.SegmentError
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.TextSegment
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBackgroundColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDraggableReorderList
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.preview.SegmentTextPreview
import com.eggfine.hypergo.ui.preview.sampleWeather
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable

private const val DEFAULT_TEXT_COLOR = "#FF8800"
private const val DEFAULT_BACKGROUND_COLOR = "#333482FF"

/**
 * Edits a custom text: a preview, its segments, how lines are put together, and the same as code.
 * Belongs into a card or a sheet; the rows take the full width.
 * [currentRatio] is the setting for the unit of the current.
 */
@Composable
fun SegmentTextEditor(code: String, currentRatio: Int, onCodeChange: (String) -> Unit) {
    val text = remember(code) { SegmentCodec.decode(code).text }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var showCode by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    // Counts up with every segment that is opened, also while the sheet still slides out from the last one.
    var opened by rememberSaveable { mutableIntStateOf(0) }
    var hasUnsavedText by rememberSaveable { mutableStateOf(false) }
    var isDeleted by rememberSaveable { mutableStateOf(false) }
    val feedback = LocalHyperGoFeedback.current
    val duplicated = stringResource(R.string.segment_duplicated)
    val discarded = stringResource(R.string.segment_text_discarded)
    fun update(changed: SegmentText) = onCodeChange(SegmentCodec.encode(changed))
    fun open(index: Int) {
        opened++
        hasUnsavedText = false
        isDeleted = false
        editing = index
    }

    /** The sheet can still be used while it slides out. Once its segment was deleted, the next one is in that place. */
    fun edit(change: () -> Unit) {
        if (!isDeleted) change()
    }

    val replace = LocalReplaceWithUndo.current
    val now = rememberNow(if (SegmentTokens.paceOf(text) == SegmentTokens.Pace.SECOND) 1000L else 3000L)
    TextPreviewBox(text, now, currentRatio)

    val canReorder = text.segments.size > 1
    if (reordering && canReorder) {
        HyperGoDivider()
        SegmentOrder(text) { update(text.copy(segments = it)) }
    } else text.segments.forEachIndexed { index, segment ->
        HyperGoDivider()
        HyperGoActionItem(
            title = segment.text.ifBlank { stringResource(R.string.segment_empty) },
            summary = segmentSummary(segment, isLast = index == text.segments.lastIndex),
            trailingText = rememberRendered(segment.text, now, currentRatio),
            onClick = { open(index) }
        )
    }
    if (canReorder) {
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(if (reordering) R.string.collapse_order_list else R.string.segment_order),
            summary = if (reordering) stringResource(R.string.drag_handle_or_long_press_item) else null,
            onClick = { reordering = !reordering }
        )
    }
    HyperGoDivider()
    HyperGoActionItem(
        title = stringResource(R.string.segment_add),
        onClick = {
            update(text.copy(segments = text.segments + TextSegment("{HH:mm}")))
            open(text.segments.size)
        }
    )
    if (text.lineCount > 1) {
        HyperGoDivider()
        HyperGoDropdownItem(
            title = stringResource(R.string.two_line_alignment),
            options = listOf(
                stringResource(R.string.align_left),
                stringResource(R.string.align_center),
                stringResource(R.string.align_right)
            ),
            selectedIndex = text.align,
            onSelectedIndexChange = { update(text.copy(align = it)) }
        )
        HyperGoDivider()
        HyperGoSliderItem(
            title = stringResource(R.string.line_spacing),
            value = text.lineSpacing,
            valueRange = SegmentText.LINE_SPACING_RANGE,
            defaultValue = 1f,
            unitSuffix = "x",
            step = 0.05f,
            valueLabel = { "%.2fx".format(Locale.ROOT, it) },
            onValueChangeFinished = { update(text.copy(lineSpacing = (it * 20f).roundToInt() / 20f)) }
        )
    }
    HyperGoDivider()
    HyperGoActionItem(
        title = stringResource(R.string.segment_edit_code),
        summary = stringResource(R.string.segment_edit_code_summary),
        onClick = { showCode = true }
    )

    val index = editing
    HyperGoBottomSheet(
        show = index != null && index in text.segments.indices,
        title = stringResource(R.string.segment_edit),
        onDismiss = {
            editing = null
            if (hasUnsavedText) feedback(discarded)
            hasUnsavedText = false
        }
    ) {
        // The sheet keeps its last content while it slides out.
        var shown by remember { mutableIntStateOf(index ?: 0) }
        if (index != null) shown = index
        val segment = text.segments.getOrNull(shown) ?: return@HyperGoBottomSheet
        key(opened) {
            SegmentSettings(
                segment = segment,
                preview = { TextPreviewBox(text, now, currentRatio) },
                position = shown,
                count = text.segments.size,
                onUnsavedTextChange = { hasUnsavedText = it },
                onChange = { changed -> edit { update(text.copy(segments = text.segments.toMutableList().also { it[shown] = changed })) } },
                onMove = { to ->
                    edit {
                        update(text.copy(segments = text.segments.toMutableList().also { it.add(to, it.removeAt(shown)) }))
                        editing = to
                    }
                },
                onDuplicate = {
                    edit {
                        update(text.withCopyOf(shown))
                        editing = shown + 1
                        feedback(duplicated)
                    }
                },
                onDelete = {
                    edit {
                        isDeleted = true
                        editing = null
                        hasUnsavedText = false
                        replace(HyperGoApp.str(R.string.item_removed, segment.text.ifBlank { HyperGoApp.str(R.string.segment_empty) })) {
                            update(text.copy(segments = text.segments.filterIndexed { i, _ -> i != shown }))
                        }
                    }
                }
            )
        }
    }

    HyperGoBottomSheet(
        show = showCode,
        title = stringResource(R.string.segment_edit_code),
        onDismiss = { showCode = false }
    ) {
        CodeEditor(code, currentRatio) {
            showCode = false
            replace(HyperGoApp.str(R.string.item_replaced, HyperGoApp.str(R.string.segment_code))) { onCodeChange(it) }
        }
    }
}

/** The segments as a list to drag. Its buttons do the same for screen readers. */
@Composable
private fun SegmentOrder(text: SegmentText, onChange: (List<TextSegment>) -> Unit) {
    // Two segments can be equal, so each gets a number that stays with it while it is dragged.
    fun numbered() = text.segments.mapIndexed { index, segment -> index to segment }
    var order by remember { mutableStateOf(numbered()) }
    LaunchedEffect(text) {
        // What was dragged comes back a moment later. Anything else was changed somewhere else, like by a preset.
        delay(300L)
        if (order.map { it.second } != text.segments) order = numbered()
    }
    val empty = stringResource(R.string.segment_empty)
    HyperGoDraggableReorderList(
        items = order.map { (number, segment) -> "$number" to segment.text.ifBlank { empty } },
        onMove = { from, to ->
            order = order.moved(from, to)
            onChange(order.map { it.second })
        }
    )
}

@Composable
private fun SegmentSettings(
    segment: TextSegment,
    preview: @Composable () -> Unit,
    position: Int,
    count: Int,
    onUnsavedTextChange: (Boolean) -> Unit,
    onChange: (TextSegment) -> Unit,
    onMove: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    // Moving the segment keeps what was typed, as that may not be saved yet.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(segment.text, TextRange(segment.text.length))) }
    val invalid = remember(field.text) { SegmentTokens.invalidTokens(field.text) }
    val unclosed = remember(field.text) { hasUnclosedToken(field.text) }

    fun setText(value: TextFieldValue) {
        field = value
        val typed = value.text.replace("\n", " ")
        // The status bar would show a wrong token the way it was typed.
        val canSave = typed == segment.text || isSavable(typed)
        onUnsavedTextChange(!canSave)
        if (canSave && typed != segment.text) onChange(segment.copy(text = typed))
    }

    preview()
    Column(
        Modifier
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            HyperGoDialogTextField(
                value = field,
                onValueChange = ::setText,
                placeholder = stringResource(R.string.segment_text_hint)
            )
            if (invalid.isNotEmpty()) {
                SmallText(stringResource(R.string.segment_invalid_token, "{${invalid.first()}}"), isError = true)
            } else if (unclosed) {
                SmallText(stringResource(R.string.segment_unclosed_token), isError = true)
            } else if (remember(field.text) { SegmentTokens.needsWeather(field.text) }) {
                SmallText(stringResource(R.string.segment_weather_hint))
            }
            // Older versions saved wrong tokens as well. Such a text is in use, so only a change to it is unsaved.
            if ((invalid.isNotEmpty() || unclosed) && field.text != segment.text) {
                SmallText(stringResource(R.string.segment_text_unsaved), isError = true)
            }
        }
        TokenChips { token -> setText(field.withToken(token)) }
        HyperGoSliderItem(
            title = stringResource(R.string.font_size),
            value = segment.sizeSp,
            valueRange = TextSegment.SIZE_RANGE,
            defaultValue = 0f,
            unitSuffix = "sp",
            step = 0.5f,
            unsetPosition = 13.5f,
            valueLabel = { if (it < TextSegment.SIZE_RANGE.start) stringResource(R.string.default_value) else "${half(it)} sp" },
            onValueChangeFinished = { onChange(segment.copy(sizeSp = if (it < TextSegment.SIZE_RANGE.start) 0f else half(it))) }
        )
        HyperGoDivider()
        HyperGoSliderItem(
            title = stringResource(R.string.segment_weight),
            value = segment.weight.toFloat(),
            valueRange = 100f..900f,
            defaultValue = 0f,
            isInteger = true,
            step = 10f,
            unsetPosition = 400f,
            valueLabel = { if (it < 100f) stringResource(R.string.default_value) else "${tens(it)}" },
            onValueChangeFinished = { onChange(segment.copy(weight = if (it < 100f) 0 else tens(it))) }
        )
        HyperGoDivider()
        HyperGoSwitchItem(
            title = stringResource(R.string.segment_own_color),
            summary = stringResource(R.string.segment_own_color_summary),
            checked = segment.color != null,
            onCheckedChange = { on -> onChange(segment.copy(color = if (on) SegmentCodec.parseColor(DEFAULT_TEXT_COLOR) else null, colorOnLight = null)) }
        )
        segment.color?.let { color ->
            HyperGoDivider()
            HyperGoBackgroundColorItem(
                title = stringResource(R.string.segment_color),
                value = colorCode(color),
                onLight = segment.colorOnLight?.let(::colorCode),
                defaultValue = DEFAULT_TEXT_COLOR
            ) { code, light ->
                SegmentCodec.parseColor(code)?.let { onChange(segment.copy(color = it, colorOnLight = light?.let(SegmentCodec::parseColor))) }
            }
        }
        HyperGoDivider()
        HyperGoSwitchItem(
            title = stringResource(R.string.segment_background),
            checked = segment.backgroundColor != null,
            onCheckedChange = { on ->
                onChange(segment.copy(backgroundColor = if (on) SegmentCodec.parseColor(DEFAULT_BACKGROUND_COLOR) else null, backgroundOnLight = null))
            }
        )
        segment.backgroundColor?.let { color ->
            HyperGoDivider()
            HyperGoBackgroundColorItem(
                title = stringResource(R.string.segment_background_color),
                value = colorCode(color),
                onLight = segment.backgroundOnLight?.let(::colorCode),
                defaultValue = DEFAULT_BACKGROUND_COLOR
            ) { code, light ->
                SegmentCodec.parseColor(code)?.let {
                    onChange(segment.copy(backgroundColor = it, backgroundOnLight = light?.let(SegmentCodec::parseColor)))
                }
            }
            HyperGoDivider()
            DpSlider(R.string.segment_corner, segment.cornerDp, TextSegment.CORNER_RANGE, TextSegment.DEFAULT_CORNER_DP) {
                onChange(segment.copy(cornerDp = it))
            }
            HyperGoDivider()
            DpSlider(R.string.segment_padding_h, segment.paddingHDp, TextSegment.PADDING_RANGE, TextSegment.DEFAULT_PADDING_H_DP) {
                onChange(segment.copy(paddingHDp = it))
            }
            HyperGoDivider()
            DpSlider(R.string.segment_padding_v, segment.paddingVDp, TextSegment.PADDING_RANGE, TextSegment.DEFAULT_PADDING_V_DP) {
                onChange(segment.copy(paddingVDp = it))
            }
        }
        HyperGoDivider()
        DpSlider(R.string.segment_offset_x, segment.offsetXDp, TextSegment.OFFSET_RANGE, 0f) { onChange(segment.copy(offsetXDp = it)) }
        HyperGoDivider()
        DpSlider(R.string.segment_offset_y, segment.offsetYDp, TextSegment.OFFSET_RANGE, 0f) { onChange(segment.copy(offsetYDp = it)) }
        HyperGoDivider()
        HyperGoSliderItem(
            title = stringResource(R.string.segment_letter_spacing),
            value = segment.letterSpacing,
            valueRange = TextSegment.SPACING_RANGE,
            defaultValue = 0f,
            unitSuffix = "em",
            step = 0.02f,
            valueLabel = { "%.2f em".format(Locale.ROOT, it) },
            onValueChangeFinished = { onChange(segment.copy(letterSpacing = (it * 50f).roundToInt() / 50f)) }
        )
        if (position < count - 1) {
            HyperGoDivider()
            HyperGoSwitchItem(
                title = stringResource(R.string.segment_line_break),
                checked = segment.lineBreak,
                onCheckedChange = { onChange(segment.copy(lineBreak = it)) }
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HyperGoDialogButton(stringResource(R.string.move_up), { onMove(position - 1) }, Modifier.weight(1f), enabled = position > 0)
            HyperGoDialogButton(stringResource(R.string.move_down), { onMove(position + 1) }, Modifier.weight(1f), enabled = position < count - 1)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HyperGoDialogButton(stringResource(R.string.segment_duplicate), onDuplicate, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.segment_delete), onDelete, Modifier.weight(1f), isDestructive = true, enabled = count > 1)
        }
    }
}

@Composable
private fun DpSlider(
    @StringRes title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    onChange: (Float) -> Unit
) = HyperGoSliderItem(
    title = stringResource(title),
    value = value,
    valueRange = range,
    defaultValue = default,
    unitSuffix = "dp",
    step = 0.5f,
    valueLabel = { "${half(it)} dp" },
    onValueChangeFinished = { onChange(half(it)) }
)

private class TokenChip(val token: String, @StringRes val label: Int)

private val TOKEN_CHIPS = listOf(
    TokenChip("{HH:mm}", R.string.token_time),
    TokenChip("{ss}", R.string.token_seconds),
    TokenChip("{a}", R.string.token_period),
    TokenChip("{M/d}", R.string.token_date),
    TokenChip("{EEE}", R.string.token_weekday),
    TokenChip("{lunar}", R.string.token_lunar),
    TokenChip("{lunar_day}", R.string.token_lunar_day),
    TokenChip("{lunar_year}", R.string.token_lunar_year),
    TokenChip("{zodiac}", R.string.token_zodiac),
    TokenChip("{term}", R.string.token_solar_term),
    TokenChip("{shichen}", R.string.token_shichen),
    TokenChip("{battery}", R.string.token_battery),
    TokenChip("{temp}", R.string.token_temperature),
    TokenChip("{power}", R.string.token_power),
    TokenChip("{current}", R.string.token_current),
    TokenChip("{volt}", R.string.token_voltage),
    TokenChip("{weather}", R.string.token_weather),
    TokenChip("{weather_temp}", R.string.token_weather_temperature),
    TokenChip("{weather_high}", R.string.token_weather_high),
    TokenChip("{weather_low}", R.string.token_weather_low),
    TokenChip("{days:L01-01}", R.string.token_days_spring_festival),
    TokenChip("{days:L08-15}", R.string.token_days_mid_autumn),
    TokenChip("{days:10-01}", R.string.token_days_national_day),
    TokenChip("{days:01-01}", R.string.token_days_new_year)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TokenChips(onAdd: (String) -> Unit) {
    val colors = LocalHyperGoColors.current
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (chip in TOKEN_CHIPS) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.activeContainer)
                    .clickable { onAdd(chip.token) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                EditorText(stringResource(chip.label), colors.onActiveContainer)
            }
        }
    }
}

@Composable
private fun CodeEditor(code: String, currentRatio: Int, onConfirm: (String) -> Unit) {
    val context = LocalContext.current
    val feedback = LocalHyperGoFeedback.current
    val copied = stringResource(R.string.segment_code_copied)
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(code)) }
    val result = remember(field.text) { SegmentCodec.decode(field.text) }
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val now = rememberNow(1000L)

    TextPreviewBox(result.text, now, currentRatio)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
    ) {
        HyperGoDialogTextField(value = field, onValueChange = { field = it }, singleLine = false)
        for (error in result.errors.take(4)) SmallText(errorText(error), isError = true)
        if (result.text.segments.isEmpty()) SmallText(stringResource(R.string.segment_code_empty), isError = true)
        SmallText(stringResource(R.string.segment_code_help))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperGoDialogButton(
                text = stringResource(R.string.copy),
                onClick = {
                    clipboard.setPrimaryClip(ClipData.newPlainText("HyperGO", field.text))
                    feedback(copied)
                },
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.segment_code_paste),
                onClick = {
                    val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (pasted.isNotBlank()) field = TextFieldValue(pasted.trim(), TextRange(pasted.trim().length))
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        HyperGoDialogButton(
            text = stringResource(R.string.ok),
            isPrimary = true,
            enabled = result.errors.isEmpty() && result.text.segments.isNotEmpty(),
            onClick = { onConfirm(SegmentCodec.encode(result.text)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun errorText(error: SegmentError): String = stringResource(
    when (error.kind) {
        SegmentError.Kind.UNKNOWN_OPTION -> R.string.segment_error_option
        SegmentError.Kind.INVALID_VALUE -> R.string.segment_error_value
        SegmentError.Kind.INVALID_TOKEN -> R.string.segment_error_token
    },
    error.line,
    error.detail
)

@Composable
internal fun TextPreviewBox(text: SegmentText, nowMillis: Long, currentRatio: Int) {
    val colors = LocalHyperGoColors.current
    val typeface = remember { Typeface.create(Typeface.DEFAULT, 560, false) }
    // With colours for both, both have to be seen to choose them.
    val looks = if (text.hasColorsOnLight) listOf(Color.White to Color(0xFF1D1F23), Color(0xFF101216) to Color.White)
    else listOf(colors.elevatedSurface to colors.primaryText)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(12.dp))
    ) {
        for ((background, ink) in looks) Box(
            Modifier
                .fillMaxWidth()
                .background(background)
                .heightIn(min = if (looks.size > 1) 48.dp else 64.dp)
                .padding(if (looks.size > 1) 8.dp else 12.dp),
            contentAlignment = Alignment.Center
        ) {
            SegmentTextPreview(text, nowMillis, ink, PREVIEW_SCALE, typeface, currentRatio)
        }
    }
}

private const val PREVIEW_SCALE = 1.5f

@Composable
internal fun rememberNow(intervalMs: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    WhileVisible(intervalMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(intervalMs)
        }
    }
    return now
}

@Composable
internal fun rememberRendered(text: String, now: Long, currentRatio: Int): String {
    val context = LocalContext.current
    val weather = sampleWeather()
    return remember(text, now, weather, currentRatio) {
        val single = SegmentText(listOf(TextSegment(text)))
        val battery = if (SegmentTokens.needsBattery(single)) BatteryValues.read(context, currentRatio) else null
        SegmentTokens.render(text, Date(now), AppLanguage.systemLocale(context), battery, weather)
    }
}

@Composable
private fun segmentSummary(segment: TextSegment, isLast: Boolean): String? = listOfNotNull(
    segment.sizeSp.takeIf { it > 0f }?.let { "${half(it)} sp" },
    segment.weight.takeIf { it > 0 }?.toString(),
    segment.color?.let { listOfNotNull(it, segment.colorOnLight).joinToString(" / ", transform = ::colorCode) },
    stringResource(R.string.segment_line_break).takeIf { segment.lineBreak && !isLast }
).joinToString(stringResource(R.string.list_separator)).ifEmpty { null }

@Composable
internal fun SmallText(text: String, isError: Boolean = false) {
    val modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = if (isError) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = modifier
        )
    } else {
        M3Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}

@Composable
internal fun EditorText(text: String, color: Color, modifier: Modifier = Modifier) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(text = text, style = MiuixTheme.textStyles.footnote1, color = color, maxLines = 1, modifier = modifier)
    } else {
        M3Text(text = text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, modifier = modifier)
    }
}

private fun colorCode(color: Int): String =
    if (color ushr 24 == 0xFF) "#%06X".format(Locale.ROOT, color and 0xFFFFFF) else "#%08X".format(Locale.ROOT, color)
