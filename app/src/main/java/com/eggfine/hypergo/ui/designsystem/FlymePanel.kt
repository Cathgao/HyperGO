package com.eggfine.hypergo.ui.designsystem

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.eggfine.hypergo.R
import kotlinx.coroutines.flow.first

/** Dialog buttons carry their weight in the text. The fill stays a faint tone, also for the main one. */
@Composable
internal fun FlymePanelButton(
    text: String, click: () -> Unit, modifier: Modifier, primary: Boolean, destructive: Boolean, enabled: Boolean
) {
    val accent = LocalHyperGoColors.current.accent
    val ink = if (destructive) LocalFlymeTones.current.error else accent
    val background = if (destructive) Color(0x08FF0000) else if (primary) accent.copy(.05f) else LocalFlymeTones.current.button
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).background(background)
        .clickable(enabled = enabled, role = Role.Button, onClick = click)
        .padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
            color = if (enabled) ink else ink.copy(.25f))
    }
}

/** MzEditInputView: a filled field that looks the same with and without the cursor. */
@Composable
internal fun FlymePanelInput(
    value: TextFieldValue, change: (TextFieldValue) -> Unit, placeholder: String,
    options: KeyboardOptions, actions: KeyboardActions, singleLine: Boolean, modifier: Modifier, error: String? = null
) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    val shape = RoundedCornerShape(8.dp)
    Column {
        BasicTextField(
            value, change, modifier.fillMaxWidth().heightIn(min = 52.dp).background(tones.track, shape)
                .border(1.dp, if (error == null) Color.Transparent else tones.error, shape).padding(horizontal = 12.dp, vertical = 15.dp),
            singleLine = singleLine, textStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = c.primaryText),
            cursorBrush = SolidColor(c.accent), keyboardOptions = options, keyboardActions = actions,
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) Text(placeholder, color = tones.hint, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                    input()
                }
            }
        )
        AnimatedVisibility(error != null, enter = fadeIn(tween(300)), exit = fadeOut(tween(300))) {
            Text(error.orEmpty(), Modifier.padding(start = 12.dp, top = 3.dp), color = tones.error, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

/**
 * Keeps the window for as long as [leave] takes after [show] turned false, and brings no dim or motion of its own.
 * One that covers the page has to show the messages of the page itself: [toasts].
 */
@Composable
internal fun FlymeWindow(
    show: Boolean, dismiss: () -> Unit, enter: suspend () -> Unit, leave: suspend () -> Unit, onDark: Boolean = LocalIsDarkTheme.current,
    toasts: Boolean = false,
    content: @Composable () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    SideEffect { if (show) open = true }
    if (!show && !open) return
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.setWindowAnimations(0)
            window?.setDimAmount(0f)
            onDispose { }
        }
        val light = !onDark
        LaunchedEffect(window, light) {
            if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        LaunchedEffect(show) {
            if (show) enter() else {
                leave()
                open = false
            }
        }
        val messages = LocalFlymeToasts.current
        if (toasts && messages != null) Box(Modifier.fillMaxSize()) {
            content()
            FlymeToastHost(messages)
        } else content()
    }
}

/** Shades the page behind a window and closes it on a touch. */
@Composable
internal fun FlymeScrim(color: Color, amount: () -> Float, dismiss: () -> Unit) {
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(color, alpha = amount().coerceIn(0f, 1f)) }
        .clickable(remember { MutableInteractionSource() }, null, onClick = dismiss).clearAndSetSemantics {})
}

private val SheetIn = CubicBezierEasing(.25f, .24f, .19f, .99f)
private val SheetOut = CubicBezierEasing(.33f, 0f, .67f, 1f)

/** Dialog text stands in the middle while it fits on one line and starts at the edge otherwise. */
@Composable
internal fun FlymeDialogText(text: String, modifier: Modifier, color: Color, size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) {
    var single by remember(text) { mutableStateOf(true) }
    Text(text, modifier.fillMaxWidth(), color = color, fontSize = size, lineHeight = line, fontWeight = weight,
        textAlign = if (single) TextAlign.Center else TextAlign.Start, onTextLayout = { single = it.lineCount <= 1 })
}

/**
 * The alert of Flyme: a floating panel at the foot of the screen. Tall panels take a little longer to arrive.
 * [gap] lies between the title and the content, [foot] below the content. With [toasts], messages of the page show above it.
 */
@Composable
internal fun FlymeSheet(
    show: Boolean, title: String, dismiss: () -> Unit, gap: Dp = 24.dp, foot: Dp = 24.dp, toasts: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalHyperGoColors.current
    val dim = LocalFlymeTones.current.dim
    val away = remember { Animatable(1f) }
    var height by remember { mutableIntStateOf(0) }
    val screen = LocalWindowInfo.current.containerSize.height
    fun time(shortest: Int) = shortest + if (height < screen * .33f) 0 else if (height < screen * .65f) 50 else 100
    FlymeWindow(show, dismiss,
        enter = {
            snapshotFlow { height }.first { it > 0 }
            away.animateTo(0f, tween(time(250), easing = SheetIn))
        },
        leave = { away.animateTo(1.5f, tween(time(200), easing = SheetOut)) }, toasts = toasts
    ) {
        FlymeScrim(dim, { 1f - away.value }, dismiss)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
            val rest = WindowInsets.safeDrawing.getBottom(LocalDensity.current)
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = maxHeight * .92f)
                    .graphicsLayer { translationY = (size.height + rest) * away.value }
                    .padding(horizontal = 18.dp).padding(bottom = 18.dp)
                    .onSizeChanged { height = it.height }
                    .clip(RoundedCornerShape(16.dp)).background(c.cardSurface).pointerInput(Unit) {}.padding(bottom = foot)
            ) {
                FlymeDialogText(title, Modifier.padding(start = 24.dp, end = 24.dp, top = 38.dp, bottom = gap),
                    c.primaryText, 19.sp, 25.sp, FontWeight.Medium)
                content()
            }
        }
    }
}

/** MzListPreferenceDialogFragmentCompat: a touch on a line settles the choice, the foot of the panel leaves it as it was. */
@Composable
internal fun FlymeChoiceSheet(
    show: Boolean, title: String, options: List<String>, selected: Int, dismiss: () -> Unit, again: Boolean = false, select: (Int) -> Unit
) = FlymeSheet(show, title, dismiss, gap = 22.dp, foot = 0.dp) {
    val c = LocalHyperGoColors.current
    LazyColumn(Modifier.weight(1f, fill = false).selectableGroup(), rememberLazyListState((selected - 3).coerceAtLeast(0))) {
        items(options.size) { i ->
            val checked = i == selected
            val ink = if (checked) c.accent else c.primaryText
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(6.dp))
                .background(if (checked) Color(0x0D1368FB) else Color.Transparent)
                .selectable(checked, role = Role.RadioButton) {
                    if (!checked || again) select(i)
                    dismiss()
                }.padding(horizontal = 21.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(options[i], Modifier.weight(1f), color = ink, fontSize = 17.sp, lineHeight = 23.sp)
                if (checked) Icon(painterResource(R.drawable.flyme_single_choice), null, Modifier.padding(start = 12.dp).size(24.dp), ink)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    FlymeFootAction(stringResource(R.string.cancel), dismiss)
}

/** Lines that act at a touch, with the same foot as a choice. */
@Composable
internal fun FlymeActionSheet(show: Boolean, title: String, actions: List<Triple<String, Boolean, () -> Unit>>, dismiss: () -> Unit) =
    FlymeSheet(show, title, dismiss, gap = 22.dp, foot = 0.dp) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(actions.size) { i ->
                val (text, destructive, click) = actions[i]
                Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { dismiss(); click() }
                    .padding(horizontal = 21.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                    Text(text, color = if (destructive) LocalFlymeTones.current.error else LocalHyperGoColors.current.primaryText,
                        fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        FlymeFootAction(stringResource(R.string.cancel), dismiss)
    }

/** Below a list the button spans the whole foot of the panel. */
@Composable
internal fun FlymeFootAction(text: String, click: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = click).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = LocalHyperGoColors.current.accent, fontSize = 17.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

/** Flyme's filled seek bar has a 22 dp track, an inset 14 dp dot and no external thumb. */
@Composable
internal fun FlymeSeekBar(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: String,
    enabled: Boolean, highlighted: Boolean, change: (Float) -> Unit, finish: () -> Unit,
    exact: () -> Unit, reset: (() -> Unit)?
) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var width by remember { mutableIntStateOf(0) }
    val radius = with(LocalDensity.current) { 11.dp.toPx() }
    val span = range.endInclusive - range.start
    val position = (value - range.start) / span
    var finger by remember { mutableFloatStateOf(0f) }
    var end by remember { mutableFloatStateOf(position) }
    val touch = remember { MutableInteractionSource() }
    val dragged by touch.collectIsDraggedAsState()
    var pressed by remember { mutableStateOf(false) }
    val swell by animateFloatAsState(if (pressed || dragged) 1.05f else 1f, spring(.89f, 250f), label = "Flyme seek bar")
    fun move(x: Float) {
        finger = x
        val raw = if (rtl) width - x else x
        val at = ((raw - radius) / (width - radius * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
        // Only the two ends can be felt.
        if (at != end && (at == 0f || at == 1f)) view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        end = at
        change(range.start + span * at)
    }
    val tap by rememberUpdatedState<(Float) -> Unit> { move(it); finish() }
    Column(Modifier.fillMaxWidth().hyperGoSearchHighlight(highlighted).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 38.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeekLabel(title, c.secondaryText, Modifier.weight(1f))
            if (reset != null) SeekLabel(stringResource(R.string.reset), c.secondaryText,
                Modifier.clickable(remember { MutableInteractionSource() }, FlymeIconPress, role = Role.Button, onClick = reset).padding(vertical = 10.dp))
            SeekLabel(label, c.accent, Modifier.clickable(remember { MutableInteractionSource() }, FlymeIconPress,
                enabled = enabled, role = Role.Button, onClick = exact).padding(vertical = 10.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(46.dp).onSizeChanged { width = it.width }
            .graphicsLayer { scaleX = swell; scaleY = swell }
            .semantics {
                contentDescription = title
                stateDescription = label
                setProgress { target ->
                    if (enabled) { change(target.coerceIn(range)); finish() }
                    enabled
                }
            }.progressSemantics(value, range)
            .pointerInput(enabled) {
                if (enabled) detectTapGestures(onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                }) { tap(it.x) }
            }
            .draggable(
                state = rememberDraggableState { delta -> move(finger + delta) },
                orientation = Orientation.Horizontal, enabled = enabled, interactionSource = touch,
                onDragStarted = { move(it.x) }, onDragStopped = { finish() }
            )
        ) {
            val h = radius * 2f
            val top = center.y - radius
            val length = h + (size.width - h) * position.coerceIn(0f, 1f)
            val left = if (rtl) size.width - length else 0f
            drawRoundRect(tones.track, Offset(0f, top), Size(size.width, h), CornerRadius(radius))
            drawRoundRect(if (enabled) c.accent else c.accent.copy(.2f), Offset(left, top), Size(length, h), CornerRadius(radius))
            drawCircle(tones.onBrand, 7.dp.toPx(), Offset(if (rtl) left + radius else length - radius, center.y))
        }
    }
}

@Composable
private fun SeekLabel(text: String, color: Color, modifier: Modifier) =
    Text(text, modifier, color = color, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
