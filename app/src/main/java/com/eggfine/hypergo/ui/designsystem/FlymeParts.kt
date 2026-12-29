package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApps
import kotlin.math.roundToInt

/** AloneTabContainer: separate capsules. Their fill fades over, the text changes at once. */
@Composable
internal fun FlymeTabs(names: List<String>, selected: Int, modifier: Modifier = Modifier, select: (Int) -> Unit) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    Row(modifier.fillMaxWidth().heightIn(min = 55.dp).padding(horizontal = 15.dp, vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        names.forEachIndexed { i, name ->
            val on = i == selected
            val fill by animateColorAsState(if (on) c.accent else tones.track, tween(300, easing = FastOutSlowInEasing), label = "tab")
            Text(name, Modifier.weight(1f, fill = false).clip(CircleShape).background(fill)
                .selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { select(i) }
                .padding(horizontal = if (names.size == 2) 47.dp else 25.dp, vertical = 10.dp),
                color = if (on) Color.White else c.primaryText, fontSize = 13.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** MzButton: the one main action of a page. */
@Composable
internal fun FlymeFootButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    val tones = LocalFlymeTones.current
    val source = remember { MutableInteractionSource() }
    val hold by rememberFlymeHold(source)
    Box(modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 48.dp)
        .graphicsLayer { scaleX = 1f - .05f * hold; scaleY = scaleX }
        .clip(RoundedCornerShape(12.dp)).background(if (enabled) LocalHyperGoColors.current.accent else tones.track)
        .clickable(source, FlymePress(tones.pressed), enabled, role = Role.Button, onClick = click)
        .padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) tones.onBrand else tones.offText, fontSize = 17.sp, lineHeight = 23.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

/** LoadingView with the text below its ring. */
@Composable
internal fun FlymeLoading(modifier: Modifier = Modifier) {
    val c = LocalHyperGoColors.current
    val soft = LocalFlymeTones.current.soft
    val turn by rememberInfiniteTransition(label = "loading").animateFloat(0f, 1f, infiniteRepeatable(tween(1760, easing = LinearEasing)), label = "turn")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(26.dp)) {
            val line = 3.5.dp.toPx()
            val start = if (turn < .5f) -90f + 840f * turn else 330f + 600f * (turn - .5f)
            val sweep = if (turn < .5f) -288f * turn else -144f + 288f * (turn - .5f)
            val at = Offset(line / 2, line / 2)
            val box = Size(size.width - line, size.height - line)
            drawArc(soft, 0f, 360f, false, at, box, style = Stroke(line))
            drawArc(c.accent, start, sweep, false, at, box, style = Stroke(line, cap = StrokeCap.Round))
        }
        Text(stringResource(R.string.loading_apps), color = c.secondaryText, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    }
}

/** A row that acts at once instead of leading on. It has no arrow and speaks in the accent. */
@Composable
internal fun FlymeCommand(title: String, summary: String? = null, enabled: Boolean = true, click: () -> Unit) {
    val c = LocalHyperGoColors.current
    val ink = c.accent
    Column(Modifier.fillMaxWidth().hyperGoSearchHighlight(LocalHighlightedItemTitle.current == title)
        .clickable(enabled, role = Role.Button, onClick = click).padding(16.dp)) {
        Text(title, color = if (enabled) ink else ink.copy(.2f), fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        if (!summary.isNullOrBlank()) Text(summary, color = c.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

/** Apps in the order in which they appear. A line follows the finger on its handle. */
@Composable
internal fun FlymeOrderSheet(show: Boolean, title: String, packages: List<String>, dismiss: () -> Unit, confirm: (List<String>) -> Unit) =
    FlymeSheet(show, title, dismiss, gap = 22.dp) {
        val context = LocalContext.current
        val c = LocalHyperGoColors.current
        val strong = LocalFlymeTones.current.strong
        val view = LocalView.current
        val row = with(LocalDensity.current) { ROW.toPx() }
        var order by remember { mutableStateOf(packages) }
        var held by remember { mutableStateOf<String?>(null) }
        var shift by remember { mutableFloatStateOf(0f) }
        fun move(pkg: String, by: Int): Boolean {
            val from = order.indexOf(pkg)
            val to = from + by
            if (from < 0 || to !in order.indices) return false
            order = order.toMutableList().apply { add(to, removeAt(from)) }
            return true
        }
        val up = stringResource(R.string.move_up)
        val down = stringResource(R.string.move_down)
        order.forEach { pkg ->
            key(pkg) {
                val label = remember { InstalledApps.label(context, pkg) }
                Row(Modifier.fillMaxWidth().height(ROW).zIndex(if (held == pkg) 1f else 0f)
                    .graphicsLayer { translationY = if (held == pkg) shift else 0f }
                    .background(if (held == pkg) c.elevatedSurface else c.cardSurface).padding(start = 21.dp, end = 9.dp)
                    .semantics(mergeDescendants = true) {
                        customActions = listOf(CustomAccessibilityAction(up) { move(pkg, -1) }, CustomAccessibilityAction(down) { move(pkg, 1) })
                    },
                    verticalAlignment = Alignment.CenterVertically) {
                    FlymeAppIcon(pkg, null, 36.dp)
                    Text(label, Modifier.weight(1f).padding(horizontal = 16.dp), color = c.primaryText, fontSize = 17.sp, lineHeight = 22.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Canvas(Modifier.size(48.dp).pointerInput(pkg) {
                        detectVerticalDragGestures(onDragStart = { held = pkg; shift = 0f }, onDragEnd = { held = null }, onDragCancel = { held = null }) { change, y ->
                            change.consume()
                            shift += y
                            val steps = (shift / row).roundToInt()
                            if (steps != 0 && move(pkg, steps)) {
                                shift -= steps * row
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.SEGMENT_TICK)
                            }
                        }
                    }) {
                        for (i in -1..1) drawLine(strong, center + Offset(-8.dp.toPx(), i * 5.dp.toPx()), center + Offset(8.dp.toPx(), i * 5.dp.toPx()),
                            1.8.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.cancel), dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(stringResource(R.string.ok), { confirm(order) }, Modifier.weight(1f), primary = true, destructive = false, enabled = true)
        }
    }

private val ROW = 60.dp
