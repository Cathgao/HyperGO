package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize

// The fold of Flyme, as FlymeFold of FlymeX has it. That one brings a row of its own to touch.
private val FlymeEnter = expandVertically(tween(400, easing = CubicBezierEasing(.2f, 0f, .2f, 1f)), Alignment.Top)
private val FlymeExit = shrinkVertically(tween(350, easing = CubicBezierEasing(.4f, 0f, .4f, 1f)), Alignment.Top)

private val Enter: EnterTransition =
    expandVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top) + fadeIn(HyperGoMotion.fade())
private val Exit: ExitTransition =
    shrinkVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top) + fadeOut(HyperGoMotion.fade())

/**
 * Rows that are only there while [visible], which another setting of the page decides. They come out from under what is
 * above them and go back there. Those that are there as the page opens do not move.
 *
 * On their way out the rows are still drawn, but with the settings as they are by then, so they cannot be used any more.
 * What they show must not depend on [visible]: see [rememberWhile] for a value that changes along with it.
 */
@Composable
fun HyperGoReveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(visible) }
    state.targetState = visible
    val tracker = LocalHighlightTracker.current
    if (tracker != null && !state.isIdle) DisposableEffect(tracker) {
        tracker.movingRows++
        onDispose { tracker.movingRows-- }
    }
    val isFlyme = LocalFlymeControls.current
    AnimatedVisibility(
        visibleState = state,
        enter = if (isFlyme) FlymeEnter else Enter,
        exit = if (isFlyme) FlymeExit else Exit,
        label = "reveal"
    ) {
        Box {
            Column(if (visible) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clearAndSetSemantics {}, content = content)
            // Keeps touches from the rows, but not from the page.
            if (!visible) Box(Modifier.matchParentSize().pointerInput(Unit) {})
        }
    }
}

/** [value] as it was when the rows of a [HyperGoReveal] were [visible] last, for as long as they still can be seen. */
@Composable
internal fun <T> rememberWhile(visible: Boolean, value: T): T {
    val kept = remember { Kept(value) }
    if (visible) kept.value = value
    return kept.value
}

private class Kept<T>(var value: T)
