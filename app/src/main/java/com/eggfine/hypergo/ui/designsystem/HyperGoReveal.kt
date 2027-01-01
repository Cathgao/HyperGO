package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize

// The fold of Flyme, as FlymeFold of FlymeX has it. That one brings a row of its own to touch.
private val FlymeEnter = expandVertically(tween(400, easing = CubicBezierEasing(.2f, 0f, .2f, 1f)), Alignment.Top)
private val FlymeExit = shrinkVertically(tween(350, easing = CubicBezierEasing(.4f, 0f, .4f, 1f)), Alignment.Top)

private val Enter = expandVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top)
private val Exit = shrinkVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top)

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
        val alpha = if (isFlyme) null else transition.animateFloat({ HyperGoMotion.fade() }, "alpha") { if (it == EnterExitState.Visible) 1f else 0f }
        // Not fadeIn and fadeOut, which draw the rows into a buffer of their own first. On the glass and miuix pages those
        // buffers were empty for one frame where one group leaves as another one comes, so that the rows blinked.
        Box(if (alpha == null) Modifier else Modifier.graphicsLayer { this.alpha = alpha.value; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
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
