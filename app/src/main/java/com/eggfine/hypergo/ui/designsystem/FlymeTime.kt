package com.eggfine.hypergo.ui.designsystem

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
import androidx.compose.ui.res.stringResource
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
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** TimePicker2 of Flyme in a panel: two wheels that go round, always with 24 hours. */
@Composable
internal fun FlymeTimeSheet(show: Boolean, title: String, start: LocalTime, dismiss: () -> Unit, confirm: (LocalTime) -> Unit) =
    FlymeSheet(show, title, dismiss, gap = 14.dp, toasts = true) {
        val hour = rememberWheel(24, start.hour)
        val minute = rememberWheel(60, start.minute)
        val sound = rememberWheelSound()
        // Hours come before minutes in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.align(Alignment.CenterHorizontally)) {
                Wheel(hour, 24, stringResource(R.string.time_hour), sound)
                Wheel(minute, 60, stringResource(R.string.time_minute), sound)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.cancel), dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(stringResource(R.string.ok), { confirm(LocalTime.of(hour.middle.mod(24), minute.middle.mod(60))) }, Modifier.weight(1f),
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
    val c = LocalHyperGoColors.current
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

/** The step of the wheel, out of Flyme's firmware. Silent without the sounds, and when the phone is. */
@Composable
private fun rememberWheelSound(): () -> Unit {
    val context = LocalContext.current
    val sound = remember { WheelSound(context) }
    DisposableEffect(sound) { onDispose(sound::release) }
    return sound::play
}

private class WheelSound(context: Context) {
    private val file = File(FlymePack.SOUNDS.home(context), "sound_wheel.ogg")
    private val pool = if (!file.isFile || context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL) null
        else SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
    private val id = pool?.load(file.path, 1) ?: 0

    fun play() { pool?.play(id, .8f, .8f, 0, 0, 1f) }
    fun release() { pool?.release() }
}
