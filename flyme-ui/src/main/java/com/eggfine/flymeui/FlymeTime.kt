package com.eggfine.flymeui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * TimePicker2 of Flyme in a panel: two wheels that go round, always with 24 hours. [tick] is the sound of each step.
 * They are silent without it, and when the phone is.
 */
@Composable
fun FlymeTimeSheet(
    show: Boolean, title: String, start: LocalTime, dismiss: () -> Unit, tick: File? = null, confirm: (LocalTime) -> Unit
) =
    FlymeSheet(show, title, dismiss, gap = 14.dp, toasts = true) {
        val hour = rememberWheel(24, start.hour)
        val minute = rememberWheel(60, start.minute)
        val sound = rememberWheelSound(tick)
        val texts = LocalFlymeTexts.current
        // Hours come before minutes in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.align(Alignment.CenterHorizontally)) {
                Wheel(hour, 24, texts.hour, sound)
                Wheel(minute, 60, texts.minute, sound)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(texts.cancel, dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(texts.ok, { confirm(LocalTime.of(hour.middle.mod(24), minute.middle.mod(60))) }, Modifier.weight(1f),
                primary = true, destructive = false, enabled = true)
        }
    }

private const val ROWS = 5
/** Far enough from both ends for any thumb. */
private const val ROUNDS = 400
private val ITEM = 40.dp

/** The row in the middle. Two lie above it. */
private val LazyListState.middle: Int get() {
    val height = layoutInfo.visibleItemsInfo.firstOrNull()?.size?.coerceAtLeast(1) ?: return firstVisibleItemIndex + ROWS / 2
    return firstVisibleItemIndex + ROWS / 2 + (firstVisibleItemScrollOffset.toFloat() / height).roundToInt()
}

@Composable
private fun rememberWheel(count: Int, start: Int) = rememberLazyListState(count * ROUNDS / 2 + start - ROWS / 2)

@Composable
private fun Wheel(state: LazyListState, count: Int, unit: String, sound: () -> Unit) {
    val c = LocalFlymeColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val pale = c.primaryText.copy(.1f)
    val pixels = with(LocalDensity.current) { ITEM.toPx() }
    val now by remember(state) { derivedStateOf { state.middle.mod(count) } }
    LaunchedEffect(state) {
        var last = state.middle
        snapshotFlow { state.middle }.collect {
            if (it != last && state.isScrollInProgress) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                sound()
            }
            last = it
        }
    }
    Box(Modifier.size(90.dp, ITEM * ROWS).clearAndSetSemantics {
        contentDescription = unit
        stateDescription = "$now"
        progressBarRangeInfo = ProgressBarRangeInfo(now.toFloat(), 0f..count - 1f, count - 2)
        setProgress { target -> scope.launch { state.scrollToItem(count * ROUNDS / 2 + target.roundToInt().coerceIn(0, count - 1) - ROWS / 2) }; true }
    }) {
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            // The list fades over one row at both ends.
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f / ROWS to Color.Black, 1f - 1f / ROWS to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }, state, flingBehavior = rememberSnapFlingBehavior(state)) {
            items(count * ROUNDS) { i ->
                // How many rows it is away from the middle.
                val away = { abs((i - state.firstVisibleItemIndex - ROWS / 2) * pixels - state.firstVisibleItemScrollOffset) / pixels }
                Box(Modifier.fillMaxWidth().height(ITEM).clickable(remember { MutableInteractionSource() }, null) { scope.launch { state.animateScrollToItem(i - ROWS / 2) } },
                    contentAlignment = Alignment.Center) {
                    val near by remember(i) { derivedStateOf { away().coerceIn(0f, 1f) } }
                    Text("%02d".format(i % count), Modifier.graphicsLayer { scaleX = (1f - .15f * away()).coerceAtLeast(0f); scaleY = scaleX },
                        color = lerp(c.primaryText, pale, near), fontSize = with(LocalDensity.current) { 28.dp.toSp() }, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Text(unit, Modifier.align(Alignment.CenterStart).padding(start = 66.dp, top = 9.dp), color = c.primaryText, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun rememberWheelSound(tick: File?): () -> Unit {
    val context = LocalContext.current
    val sound = remember(tick) { WheelSound(context, tick) }
    DisposableEffect(sound) { onDispose(sound::release) }
    return sound::play
}

private class WheelSound(context: Context, file: File?) {
    private val pool = if (file?.isFile != true || context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL) null
        else SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
    private val id = if (file == null) 0 else pool?.load(file.path, 1) ?: 0

    fun play() { pool?.play(id, .8f, .8f, 0, 0, 1f) }
    fun release() { pool?.release() }
}
