package com.eggfine.hypergo.ui.designsystem

import android.graphics.Color as AndroidColor
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.eggfine.hypergo.data.UiStyle
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.anim.SinOutEasing
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

/** How things move in HyperGO, except for the parts of FlymeX, which move as in Flyme. */
internal object HyperGoMotion {
    /** A page that comes or goes, and the screen below it. */
    fun <T> page(visibilityThreshold: T? = null) =
        folmeSpring(damping = 0.92f, response = 0.30f, visibilityThreshold = visibilityThreshold)

    /** Rows that a switch shows or hides. It never goes too far, as everything below them moves along. */
    fun <T> reveal(visibilityThreshold: T? = null) =
        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, visibilityThreshold)

    /** What makes room for a dragged item, and the item itself once it is let go of. */
    fun <T> drag(visibilityThreshold: T? = null) = spring(dampingRatio = 0.85f, stiffness = 500f, visibilityThreshold)

    /** What changes without moving. */
    fun <T> fade() = tween<T>(durationMillis = 180, easing = SinOutEasing)
}

/**
 * How far the gesture back has moved each page. A page that closes keeps its entry until it has left the screen,
 * so that it slides away from where the finger let go of it.
 */
@Stable
internal class BackGesture<P : Any> {
    private data class Move(val progress: Float, val edge: Int)

    private val moves = mutableStateMapOf<P, Move>()

    fun progressOf(page: P?): Float = page?.let { moves[it] }?.progress ?: 0f

    fun isFromRight(page: P): Boolean = moves[page]?.edge == BackEventCompat.EDGE_RIGHT

    fun follow(page: P, progress: Float, edge: Int) {
        moves[page] = Move(progress.coerceIn(0f, 1f), edge)
    }

    /** [page] is where it belongs again, or has left the screen. */
    fun forget(page: P) {
        moves.remove(page)
    }

    /** Moves [page] back to where it belongs, as it stays open after all. */
    suspend fun putBack(page: P) {
        val from = moves[page] ?: return
        animate(from.progress, 0f, animationSpec = HyperGoMotion.page()) { progress, _ -> follow(page, progress, from.edge) }
        forget(page)
    }
}

/**
 * Closes the open [page]. With [showsPreview] it follows the [gesture] before it closes.
 *
 * [onBack] returns false when the page stays open, for example to ask something first.
 */
@Composable
internal fun <P : Any> PageBackHandler(page: P, showsPreview: Boolean, gesture: BackGesture<P>, onBack: () -> Boolean) {
    val openPage by rememberUpdatedState(page)
    PredictiveBackHandler(enabled = showsPreview) { events ->
        val moved = openPage
        try {
            events.collect { event -> gesture.follow(moved, event.progress, event.swipeEdge) }
        } catch (_: CancellationException) {
            gesture.forget(moved)
            return@PredictiveBackHandler
        }
        if (!onBack()) gesture.putBack(moved)
    }
    BackHandler(enabled = !showsPreview) { onBack() }
}

/** Moves a screen back a little while another one covers it, and does not draw it while it is [isHidden]. */
@Composable
internal fun Modifier.pushedBack(
    covered: Boolean, gestureProgress: () -> Float, enabled: Boolean, isHidden: () -> Boolean
): Modifier {
    val target = if (covered && enabled) 1f else 0f
    // Where it was drawn last. It goes on from there when the gesture that moved it is over.
    val lastDepth = remember { floatArrayOf(target) }
    val coveredFraction = remember(target) { Animatable(lastDepth[0]) }
    LaunchedEffect(coveredFraction) { coveredFraction.animateTo(target, HyperGoMotion.page()) }
    fun depth() = (coveredFraction.value * (1f - gestureProgress())).coerceIn(0f, 1f).also { lastDepth[0] = it }
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX
    val pushDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return this
        .graphicsLayer {
            val depth = depth()
            if (depth > 0.001f) {
                if (isMiuix) {
                    // Pure HyperOS horizontal -25% parallax without shrinking scale
                    translationX = -pushDirection * size.width * 0.25f * depth
                } else {
                    val s = 1f - 0.03f * depth
                    scaleX = s
                    scaleY = s
                    translationX = -pushDirection * size.width * 0.06f * depth
                }
            }
        }
        .drawWithContent {
            if (isHidden()) return@drawWithContent
            drawContent()
            val depth = depth()
            if (depth > 0.005f) drawRect(Color.Black.copy(alpha = 0.12f * depth))
        }
}
