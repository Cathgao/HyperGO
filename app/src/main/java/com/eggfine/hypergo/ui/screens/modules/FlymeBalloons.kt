package com.eggfine.hypergo.ui.screens.modules

import android.animation.ValueAnimator
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

internal fun ramp(time: Float, start: Float, end: Float): Float {
    val u = ((time - start) / (end - start)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

/** Coordinates within the moving cluster, in units of its width. */
private class Balloon(
    val x: Float, val y: Float, val width: Float, val color: Color, val depth: Float = 1f
) {
    val outline = Path()
    val phase = x * 11f + y * 6f
}

/** The classic wallpaper uses soft, round silhouettes tapering to a small curved neck. */
internal class FlymeSky {
    private val thread = Path()
    private val mint = Balloon(.29f, .08f, .285f, Color(0xFF00E4BD))
    private val azure = Balloon(.47f, .22f, .27f, Color(0xFF009AFF))
    private val lemon = Balloon(.40f, -.137f, .302f, Color(0xFFFFE224))
    private val amber = Balloon(.485f, -.298f, .24f, Color(0xFFFFB51F))
    private val rose = Balloon(.63f, -.126f, .273f, Color(0xFFFF287D))
    private val violet = Balloon(.635f, .074f, .351f, Color(0xFF7919C9))
    private val balloons = listOf(
        Balloon(.085f, -.34f, .105f, Color(0xFFC3FFE4), .6f),
        Balloon(.863f, -.52f, .132f, Color(0xFFDFE3FF), .5f),
        Balloon(.096f, .46f, .228f, Color(0xFFCBF8FF), .76f),
        Balloon(.912f, .21f, .162f, Color(0xFFB6FFEC), .7f),
        Balloon(.748f, .53f, .097f, Color(0xFFD4F2FF), .52f),
        Balloon(.216f, -.61f, .145f, Color(0xFFCAEAFF), .53f),
        mint, azure, lemon, amber, rose, violet
    )

    fun draw(scope: DrawScope, progress: Float, alpha: Float) = with(scope) {
        if (progress !in 0f..1f || alpha <= 0f) return@with
        val span = min(size.width, size.height * .81f)
        val time = progress * (PI * 2).toFloat()
        val lift = (.50f - progress) * (size.height + 1.55f * span)
        for (b in balloons) {
            val near = b.depth == 1f
            val phase = time + b.phase
            val d = b.width * span
            val x = center.x + span * (b.x - .5f + .035f * sin(time - 1f) + .018f * sin(phase))
            val y = center.y + lift * (.75f + .25f * b.depth) + span * (b.y + .016f * sin(phase * 1.2f))
            val tip = x + .043f * d * sin(phase - .85f)
            b.outline.apply {
                reset()
                moveTo(x, y - d * .60f)
                cubicTo(x + d * .32f, y - d * .60f, x + d * .5f, y - d * .34f, x + d * .5f, y - d * .065f)
                cubicTo(x + d * .5f, y + d * .24f, tip + d * .103f, y + d * .60f, tip, y + d * .60f)
                cubicTo(tip - d * .103f, y + d * .60f, x - d * .5f, y + d * .24f, x - d * .5f, y - d * .065f)
                cubicTo(x - d * .5f, y - d * .34f, x - d * .32f, y - d * .60f, x, y - d * .60f)
                close()
            }
            if (near) {
                val bottom = y + d * .60f
                val swing = d * .06f * sin(phase - 1.3f)
                thread.reset()
                thread.moveTo(tip, bottom)
                thread.cubicTo(tip, bottom + d * .2f, tip + swing, bottom + d * .4f, tip + swing, bottom + d * .63f)
                drawPath(thread, Color.White.copy(alpha = alpha * .56f), style = Stroke(.55.dp.toPx()))
            }
            drawPath(b.outline, b.color, alpha * (if (near) .86f else .46f))
            // Match the luminous colour mixing at the intersections as the balloons drift apart.
            when (b) {
                azure -> mix(azure, mint, Color(0xFF55FB69), alpha)
                lemon -> mix(lemon, mint, Color(0xFFE9FF04), alpha)
                amber -> mix(amber, lemon, Color(0xFFFF8500), alpha)
                rose -> {
                    mix(rose, amber, Color(0xFFFF6853), alpha)
                    mix(rose, lemon, Color(0xFFFF7056), alpha)
                }
                violet -> {
                    mix(violet, rose, Color(0xFF69289F), alpha)
                    mix(violet, azure, Color(0xFF633CFF), alpha)
                }
            }
        }
    }

    private fun DrawScope.mix(front: Balloon, back: Balloon, color: Color, alpha: Float) {
        clipPath(back.outline) { drawPath(front.outline, color, .84f * alpha) }
    }
}

@Composable
internal fun rememberFlymeSky() = remember { FlymeSky() }

/**
 * A short, non-interactive overlay. No input handlers and no frame loop once the sky clears. The very first visit
 * fetches the ringtones and icons and goes straight into the generations of Flyme, and the balloons wait until those are
 * closed and the page is really there.
 */
@Composable
internal fun FlymeArrival() {
    val context = LocalContext.current
    val missing = missingPacks()
    var later by rememberSaveable { mutableStateOf(AgesSeen(context).later) }
    if (missing.isNotEmpty() && !later) {
        val leave = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        // So that nothing of the page is seen before the window is there.
        Box(Modifier.fillMaxSize().background(LocalHyperGoColors.current.pageBackground))
        return FlymeFetchWindow(missing, stringResource(R.string.fly_fetch_title), stringResource(R.string.fly_fetch_text), back = { leave?.onBackPressed() }) {
            AgesSeen(context).later = true
            later = true
        }
    }
    var first by rememberSaveable { mutableStateOf(missing.isEmpty() && !AgesSeen(context).seen) }
    if (first) return FirstAges { first = false }
    var finished by rememberSaveable { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    if (finished) return
    val sky = rememberFlymeSky()
    val clock = remember { Animatable(0f) }
    val dark = LocalIsDarkTheme.current
    val atmosphere = remember(dark) {
        Brush.verticalGradient(if (dark) listOf(Color(0xFF142861), Color(0xFF1A83BD))
            else listOf(Color(0xFF4899FF), Color(0xFFA9E8FF)))
    }
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(2850, delayMillis = 110, easing = LinearEasing))
        finished = true
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val fade = ramp(t, 0f, .15f) * (1f - ramp(t, .69f, 1f))
        drawRect(atmosphere, alpha = .33f * fade)
        sky.draw(this, t, .88f * fade)
    }
}
