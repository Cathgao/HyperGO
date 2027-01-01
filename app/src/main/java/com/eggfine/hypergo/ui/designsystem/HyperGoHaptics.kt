package com.eggfine.hypergo.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * What can be felt in HyperGO, so that the same action feels the same on every page and in every theme.
 * The controls of miuix and FlymeX vibrate by themselves, in the same way.
 */
@Stable
internal class HyperGoHaptics(private val feedback: HapticFeedback) {
    /** A switch was turned [on] or off. */
    fun switch(on: Boolean) = feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** Something went one step or one place further. */
    fun step() = feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** A held item comes loose and follows the finger. */
    fun pickUp() = feedback.performHapticFeedback(HapticFeedbackType.LongPress)

    /** An item was put down, or something has worked. */
    fun done() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)
}

@Composable
internal fun rememberHyperGoHaptics(): HyperGoHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { HyperGoHaptics(feedback) }
}
