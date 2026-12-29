package com.eggfine.hypergo.ui.designsystem

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.eggfine.hypergo.data.UiStyle
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

/** Closes the open page. With [showsPreview] the page follows the gesture before it closes. */
@Composable
internal fun PageBackHandler(showsPreview: Boolean, onProgress: (Float, edge: Int?) -> Unit, onBack: () -> Unit) {
    PredictiveBackHandler(enabled = showsPreview) { progressFlow ->
        try {
            progressFlow.collect { event -> onProgress(event.progress.coerceIn(0f, 1f), event.swipeEdge) }
            onProgress(0f, null)
            onBack()
        } catch (_: CancellationException) {
            onProgress(0f, null)
        }
    }
    BackHandler(enabled = !showsPreview, onBack = onBack)
}

/** Moves a screen back a little while another one covers it, and does not draw it while it is [isHidden]. */
@Composable
internal fun Modifier.pushedBack(
    covered: Boolean, gestureProgress: () -> Float, enabled: Boolean, isHidden: () -> Boolean
): Modifier {
    val coveredFraction = animateFloatAsState(
        targetValue = if (covered && enabled) 1f else 0f,
        animationSpec = folmeSpring(damping = 0.92f, response = 0.30f),
        label = "parallax_depth"
    )
    fun depth() = (coveredFraction.value * (1f - gestureProgress())).coerceIn(0f, 1f)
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
