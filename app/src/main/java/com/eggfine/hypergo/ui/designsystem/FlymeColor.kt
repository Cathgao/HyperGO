package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The colours of ColorPickerPreference. */
private val SWATCHES = listOf(
    0xFFFFFFFF, 0xFFFF5757, 0xFFFF833E, 0xFFFFF066, 0xFFF051E0, 0xFFABF137, 0xFF59E742, 0xFF50F0F2, 0xFF26CBFF, 0xFFC13DFF
).map { Color(it) }
internal val HUES = List(25) { Color.hsv(it * 15f % 360f, 1f, 1f) }

/** The swatches lie on the card itself and work at a touch. The last one opens the wheel for any other colour. */
@Composable
internal fun FlymeColorItem(title: String, value: String, defaultValue: String, confirm: (String) -> Unit) {
    val c = LocalHyperGoColors.current
    var custom by remember { mutableStateOf(false) }
    val now = parseColorCode(value)
    val swatches = remember(defaultValue) { (listOfNotNull(parseColorCode(defaultValue)) + SWATCHES).distinct().take(9) }
    Column(Modifier.fillMaxWidth().hyperGoSearchHighlight(LocalHighlightedItemTitle.current == title).padding(16.dp)) {
        Text(title, color = c.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        Column(Modifier.padding(top = 16.dp, bottom = 4.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            for (row in 0..1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (i in row * 5 until row * 5 + 5) {
                    val color = swatches.getOrNull(i)
                    if (color != null) Swatch(color, color == now, formatColorCode(color)) { confirm(formatColorCode(color)) }
                    else Swatch(null, now != null && now !in swatches, stringResource(R.string.custom)) { custom = true }
                }
            }
        }
    }
    FlymeColorWindow(custom, title, now ?: Color.White, { custom = false }, confirm)
}

/** The wheel with the code of the colour below it. */
@Composable
internal fun FlymeColorWindow(show: Boolean, title: String, start: Color, dismiss: () -> Unit, confirm: (String) -> Unit) =
    FlymePickerWindow(show, dismiss) {
        ColorWheel(title, start, dismiss) {
            dismiss()
            confirm(it)
        }
    }

@Composable
private fun Swatch(color: Color?, selected: Boolean, name: String, click: () -> Unit) {
    val rest = if (LocalIsDarkTheme.current) Color(0x0FFFFFFF) else Color(0x08000000)
    Canvas(Modifier.size(44.dp).selectable(selected, null, null, role = Role.RadioButton, onClick = click)
        .semantics { contentDescription = name }) {
        if (color != null) drawCircle(color, 18.dp.toPx())
        else drawCircle(Brush.sweepGradient(HUES, center), 18.dp.toPx())
        drawCircle(if (selected) Color(0xFF1368FB) else rest, 21.dp.toPx(), style = Stroke(2.dp.toPx()))
    }
}

/** FlymePalettePopupActivity: a ring of hues, below it saturation and brightness. */
@Composable
private fun ColumnScope.ColorWheel(title: String, start: Color, cancel: () -> Unit, confirm: (String) -> Unit) {
    val c = LocalHyperGoColors.current
    val focus = LocalFocusManager.current
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var saturation by remember { mutableFloatStateOf(first[1]) }
    var light by remember { mutableFloatStateOf(first[2]) }
    fun code() = formatColorCode(Color.hsv(hue, saturation, light))
    var text by remember { mutableStateOf(TextFieldValue(code())) }
    val valid = parseColorCode(text.text) != null
    fun moved() { text = code().let { TextFieldValue(it, TextRange(it.length)) } }
    FlymePickerBar(title, cancel, valid) { confirm(formatColorCode(parseColorCode(text.text) ?: return@FlymePickerBar)) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 24.dp, bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        val outline = c.divider
        val wheel = stringResource(R.string.color_hue)
        Canvas(Modifier.size(216.dp).pointerInput(Unit) {
            follow({ abs((it - center()).getDistance() - 88.dp.toPx()) <= 24.dp.toPx() }) {
                val d = it - center()
                hue = ((atan2(d.y, d.x) * 180f / PI.toFloat()) + 360f) % 360f
                moved()
            }
        }.semantics {
            contentDescription = wheel
            progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..359f)
            setProgress { hue = it.coerceIn(0f, 359f); moved(); true }
        }) {
            val ring = 88.dp.toPx()
            drawCircle(Brush.sweepGradient(HUES, center), ring, style = Stroke(40.dp.toPx()))
            drawCircle(Color.hsv(hue, saturation, light), 45.dp.toPx())
            drawCircle(outline, 45.dp.toPx(), style = Stroke(1.dp.toPx()))
            val a = hue * PI.toFloat() / 180f
            thumb(center + Offset(cos(a) * ring, sin(a) * ring), outline)
        }
        Spacer(Modifier.height(24.dp))
        ColorBar(stringResource(R.string.color_saturation), saturation, listOf(Color.White, Color.hsv(hue, 1f, 1f))) { saturation = it; moved() }
        Spacer(Modifier.height(20.dp))
        ColorBar(stringResource(R.string.color_brightness), 1f - light, listOf(Color.White, Color.Black), fallsOff = true) { light = 1f - it; moved() }
        Spacer(Modifier.height(32.dp))
        FlymePanelInput(text, { next ->
            text = next
            parseColorCode(next.text)?.let {
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(it.toArgb(), hsv)
                if (hsv[1] > 0f && hsv[2] > 0f) hue = hsv[0]
                saturation = hsv[1]
                light = hsv[2]
            }
        }, stringResource(R.string.color_code), KeyboardOptions(capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false, imeAction = ImeAction.Done), KeyboardActions(onDone = { focus.clearFocus() }), true, Modifier,
            error = if (valid) null else stringResource(R.string.color_code_invalid, formatColorCode(start)))
    }
}

/** [finish] follows when the finger leaves. A bar that [fallsOff] starts with the most of what its [name] says. */
@Composable
internal fun ColorBar(
    name: String, value: Float, colors: List<Color>, height: Dp = 40.dp, finish: () -> Unit = {}, fallsOff: Boolean = false, change: (Float) -> Unit
) {
    val amount = if (fallsOff) 1f - value else value
    val outline = LocalHyperGoColors.current.divider
    val move by rememberUpdatedState(change)
    val done by rememberUpdatedState(finish)
    Canvas(Modifier.fillMaxWidth().height(height).pointerInput(Unit) {
        slide({ done() }) { move(((it.x / size.width - CAP) / (1f - 2 * CAP)).coerceIn(0f, 1f)) }
    }.semantics {
        contentDescription = name
        stateDescription = "${(amount * 100).roundToInt()}%"
        progressBarRangeInfo = ProgressBarRangeInfo(amount, 0f..1f)
        setProgress { target -> target.coerceIn(0f, 1f).let { change(if (fallsOff) 1f - it else it) }; finish(); true }
    }) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Brush.horizontalGradient(colors, size.width * CAP, size.width * (1f - CAP)), cornerRadius = round)
        drawRoundRect(outline, cornerRadius = round, style = Stroke(1.dp.toPx()))
        thumb(Offset(size.width * (CAP + (1f - 2 * CAP) * value.coerceIn(0f, 1f)), center.y), outline)
    }
}

/** The solid ends of a bar. */
private const val CAP = .06f

private fun DrawScope.thumb(at: Offset, outline: Color) {
    drawCircle(Color.White, 14.dp.toPx(), at, style = Stroke(4.dp.toPx()))
    drawCircle(outline, 16.dp.toPx(), at, style = Stroke(1.dp.toPx()))
    drawCircle(outline, 12.dp.toPx(), at, style = Stroke(1.dp.toPx()))
}

private fun PointerInputScope.center() = Offset(size.width / 2f, size.height / 2f)

private suspend fun PointerInputScope.follow(starts: (Offset) -> Boolean, move: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    if (!starts(down.position)) return@awaitEachGesture
    down.consume()
    move(down.position)
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        change.consume()
        if (!change.pressed) break
        move(change.position)
    }
}

/** Follows a finger that goes sideways, or goes to where it taps. One that goes up or down scrolls the page. */
private suspend fun PointerInputScope.slide(done: () -> Unit, move: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
        change.consume()
        move(change.position)
    }
    if (start != null) {
        horizontalDrag(start.id) {
            it.consume()
            move(it.position)
        }
        done()
    } else currentEvent.changes.firstOrNull { it.id == down.id }?.let {
        if (it.changedToUp() && (it.position - down.position).getDistance() < viewConfiguration.touchSlop) {
            it.consume()
            move(it.position)
            done()
        }
    }
}
