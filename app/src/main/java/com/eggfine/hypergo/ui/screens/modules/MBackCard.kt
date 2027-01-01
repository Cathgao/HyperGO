package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.eggfine.flymex.FlymeChoice
import com.eggfine.flymex.FlymeCommand
import com.eggfine.flymex.FlymeGroup
import com.eggfine.flymex.FlymeToggle
import com.eggfine.flymex.LocalFlymeTones
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.MBackAction
import com.eggfine.hypergo.hook.rules.gesture.MBackButton
import com.eggfine.hypergo.hook.rules.gesture.MBackGesture
import com.eggfine.hypergo.ui.designsystem.HyperGoFlymeTheme
import com.eggfine.hypergo.hook.rules.gesture.mBackInk
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import kotlin.math.roundToInt
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import kotlinx.coroutines.delay

@Composable
internal fun MBackCard(nav: GestureNavConfig, onUpdate: UpdateSystem, showSwitch: Boolean = true) = HyperGoFlymeTheme {
    FlymeGroup {
        if (showSwitch) FlymeToggle(
            title = stringResource(R.string.mback_title),
            summary = stringResource(R.string.mback_summary),
            checked = nav.mBackEnabled,
            onCheckedChange = { v -> onUpdate.gestureNav { it.copy(mBackEnabled = v) } }
        )
        if (nav.mBackEnabled) {
            MBackPreview(nav)
            val actions = FlymeActions
            val names = actions.map { stringResource(it.labelRes) }
            FlymeChoice(
                title = stringResource(R.string.mback_tap),
                options = names,
                selectedIndex = actions.indexOf(nav.mBackTap),
                onSelectedIndexChange = { i -> onUpdate.gestureNav { it.copy(mBackTap = actions[i]) } }
            )
            FlymeChoice(
                title = stringResource(R.string.mback_hold),
                options = names,
                selectedIndex = actions.indexOf(nav.mBackHold),
                onSelectedIndexChange = { i -> onUpdate.gestureNav { it.copy(mBackHold = actions[i]) } }
            )
            FlymeToggle(
                title = stringResource(R.string.mback_haptics),
                checked = nav.mBackHaptics,
                onCheckedChange = { v -> onUpdate.gestureNav { it.copy(mBackHaptics = v) } }
            )
            HyperGoSliderItem(
                title = stringResource(R.string.mback_time),
                value = nav.mBackHoldMs.toFloat(),
                valueRange = 200f..1000f, defaultValue = 0f, unitSuffix = "ms", isInteger = true,
                unsetPosition = nav.copy(mBackHoldMs = 0).mBackTimeout.toFloat(),
                valueLabel = {
                    if (it < 200f) stringResource(R.string.default_value) + " " + nav.copy(mBackHoldMs = 0).mBackTimeout + " ms"
                    else "${it.roundToInt()} ms"
                },
                onValueChangeFinished = { v -> onUpdate.gestureNav { it.copy(mBackHoldMs = if (v < 200f) 0 else v.roundToInt()) } }
            )
            HyperGoSliderItem(
                title = stringResource(R.string.mback_width),
                value = nav.mBackWidth.toFloat(), valueRange = 48f..140f, defaultValue = 80f,
                unitSuffix = "dp", isInteger = true, valueLabel = { "${it.roundToInt()} dp" },
                onValueChangeFinished = { v -> onUpdate.gestureNav { it.copy(mBackWidth = v.roundToInt()) } }
            )
            if (nav.mBackTap != MBackAction.BACK || nav.mBackHold != MBackAction.ASSISTANT ||
                !nav.mBackHaptics || nav.mBackWidth != 80 || nav.mBackHoldMs != 0) {
                val replace = LocalReplaceWithUndo.current
                FlymeCommand(stringResource(R.string.restore_defaults)) {
                    replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.mback_title))) {
                        onUpdate.gestureNav {
                            it.copy(mBackTap = MBackAction.BACK, mBackHold = MBackAction.ASSISTANT,
                                mBackHaptics = true, mBackHoldMs = 0, mBackWidth = 80)
                        }
                    }
                }
            }
        }
    }
}

private val FlymeActions = listOf(
    MBackAction.BACK, MBackAction.HOME, MBackAction.RECENTS,
    MBackAction.NOTIFICATIONS, MBackAction.CONTROL_CENTER, MBackAction.LOCK,
    MBackAction.SCREENSHOT, MBackAction.ASSISTANT, MBackAction.RECOGNIZE_SCREEN,
    MBackAction.CORNER, MBackAction.INDEX, MBackAction.HOVER, MBackAction.FREEFORM, MBackAction.NONE
)

@Composable
private fun MBackPreview(nav: GestureNavConfig) {
    var result by remember(nav) { mutableStateOf<MBackGesture.Trigger?>(null) }
    LaunchedEffect(result) {
        if (result != null) {
            delay(1600)
            result = null
        }
    }
    val colors = LocalHyperGoColors.current
    val hint = stringResource(R.string.mback_preview)
    val feedback = when (result) {
        MBackGesture.Trigger.TAP -> stringResource(R.string.mback_tap) + " → " + stringResource(nav.mBackTap.labelRes)
        MBackGesture.Trigger.HOLD -> stringResource(R.string.mback_hold) + " → " + stringResource(nav.mBackHold.labelRes)
        null -> hint
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)
            .background(LocalFlymeTones.current.track, RoundedCornerShape(10.dp))
    ) {
        BasicText(
            feedback,
            modifier = Modifier.align(Alignment.TopCenter).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 50.dp),
            style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                color = if (result == null) colors.secondaryText else colors.primaryText)
        )
        AndroidView(
            factory = { SampleHandle(it) },
            modifier = Modifier.align(Alignment.BottomCenter).width((nav.mBackWidth + 10).dp).height(48.dp),
            update = { view ->
                view.contentDescription = hint
                view.ink = mBackInk(colors.primaryText.toArgb())
                view.widthDp = nav.mBackWidth
                view.holdTime = nav.mBackTimeout
                view.isHapticFeedbackEnabled = nav.mBackHaptics
                view.setOnClickListener {
                    if (nav.mBackTap != MBackAction.NONE) it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    result = MBackGesture.Trigger.TAP
                }
                view.setOnLongClickListener {
                    result = MBackGesture.Trigger.HOLD
                    true
                }
                view.invalidate()
            }
        )
    }
}

/** The sample uses the same recognizer, timing and drawing but only reports the chosen action. */
private class SampleHandle(context: Context) : View(context) {
    var ink = 0
    var widthDp = 80
    var holdTime = 300
    private val button = MBackButton { _, trigger ->
        if (trigger == MBackGesture.Trigger.HOLD) performLongClick() else performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) button.down(this, event, holdTime) else button.next(event)
        return true
    }

    override fun onDraw(canvas: Canvas) = button.draw(this, canvas, ink, widthDp)

    override fun onDetachedFromWindow() {
        button.reset()
        super.onDetachedFromWindow()
    }
}
