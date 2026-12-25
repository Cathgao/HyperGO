package com.eggfine.hypergo.ui.light

import android.animation.ValueAnimator
import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.ui.festive.mix
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** True while another page covers the light, which then stands still. */
val LocalLightCovered = compositionLocalOf { false }

/** A page is drawn at most this many pixels wide and scaled up: nobody sees the difference in soft light. */
private const val MAX_PAGE_WIDTH = 900

/** On a tablet or an unfolded phone the graphic stays as large as on a wide phone. */
internal val MAX_GRAPHIC_WIDTH = 440.dp

/** The light flows slowly, so about 30 pictures a second are enough while nothing else happens. */
private const val IDLE_PAUSE_MS = 24L

/**
 * Draws [look], and blends into it when it changes.
 *
 * [scrolled] is how far the content has moved up; the graphic moves along, so that text never runs
 * across it.
 */
@Composable
internal fun Light(
    look: LightLook,
    modifier: Modifier = Modifier,
    isPage: Boolean = false,
    version: VersionLight? = null,
    festivity: Festivity? = null,
    scrolled: () -> Float = { 0f }
) {
    val painter = remember(look.effect, look.holiday) { LightPainter(look) }
    val season = festivity?.takeIf { look.holiday != null }
    val scenery = season?.scenery
    val snows = remember { mutableStateOf(true) }
    val isCovered = LocalLightCovered.current
    val currentVersion by rememberUpdatedState(version)
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val wasCentered = remember { mutableStateOf(look.isCentered) }

    LaunchedEffect(painter, look, isCovered, scenery, version?.isOpen, version?.taps, version?.selected) {
        val moves = canMove(context)
        // A mark that is mirrored cannot turn into a logo that is not.
        painter.show(look, animate = moves && (!isRtl || look.isCentered == wasCentered.value))
        wasCentered.value = look.isCentered
        snows.value = moves
        if (!moves) {
            scenery?.settle()
            currentVersion?.settle()
            painter.redraw()
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!canMove(context)) return@repeatOnLifecycle
            var last = withFrameNanos { it }
            while (true) {
                val isBusy = painter.isBlending || currentVersion?.isBusy == true
                if (!isBusy) {
                    if (isCovered || (!painter.isMoving && scenery == null)) break
                    delay(IDLE_PAUSE_MS)
                }
                withFrameNanos { now ->
                    val seconds = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                    if (scenery != null) {
                        val tree = look.holiday?.isTree == true
                        scenery.advance(seconds, if (tree) painter.tree() else null, tree)
                    }
                    painter.advance(seconds, currentVersion)
                    last = now
                }
            }
        }
    }

    val layer = rememberGraphicsLayer()
    // In a layer of its own, so that a new frame of the light does not draw what lies around it again.
    val surface = if (season == null || look.isCentered) modifier else modifier.onGloballyPositioned {
        season.target.plane = it
        season.target.mirrored = isRtl
    }
    Canvas(surface.graphicsLayer()) {
        if (size.minDimension < 1f) return@Canvas
        val unit = size.width.coerceAtMost(MAX_GRAPHIC_WIDTH.toPx())
        val start = (size.width - unit) * if (look.isCentered) 0.5f else 1f
        val scale = if (isPage) (MAX_PAGE_WIDTH / size.width).coerceAtMost(1f) else 1f
        // Text starts on the right in some languages. The marks then go to the left, the logo stays as it is.
        val isMirrored = isRtl && !look.isCentered
        scale(scaleX = if (isMirrored) -1f else 1f, scaleY = 1f) {
            if (scale == 1f) {
                with(painter) { draw(unit, start, scrolled(), version) }
                season?.let { drawScenery(it, painter.tree(), unit, start, scrolled(), isPage, version, snows.value, look, isMirrored) }
                return@scale
            }
            val small = IntSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
            layer.compositingStrategy = CompositingStrategy.Offscreen
            layer.pivotOffset = Offset.Zero
            layer.scaleX = size.width / small.width
            layer.scaleY = size.height / small.height
            layer.record(small) {
                with(painter) { draw(unit * scale, start * scale, scrolled() * scale, version) }
            }
            drawLayer(layer)
            season?.let { drawScenery(it, painter.tree(), unit, start, scrolled(), isPage, version, snows.value, look, isMirrored) }
        }
    }
}

/** Snow, and what hangs on the [tree]. */
private fun DrawScope.drawScenery(
    season: Festivity,
    tree: TreeShape?,
    unit: Float,
    start: Float,
    scrolled: Float,
    isPage: Boolean,
    version: VersionLight?,
    snows: Boolean,
    look: LightLook,
    mirrored: Boolean
) {
    val isDark = look.isDark
    val scenery = season.scenery
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        canvas.save()
        canvas.scale(density, density)
        val height = size.height / density
        if (!season.festival.isTree) {
            if (snows && version?.isVisible != true) {
                season.weather.draw(canvas, size.width / density, height, scenery.time, isDark, tree?.shown ?: 1f)
            }
            if (tree != null && tree.risen > 0f && tree.shown > 0f && version?.isVisible != true) {
                val scale = tree.size * unit / density
                val x = (start + tree.at[0] * unit) / density
                val y = (tree.at[1] * unit - scrolled) / density
                if (!look.isCentered) {
                    season.target.x = x
                    season.target.y = y
                    season.target.radius = (scale * .36f).coerceAtLeast(24f)
                }
                canvas.translate(x, y)
                canvas.scale(if (mirrored) -scale else scale, scale)
                val alpha = (tree.shown * 255).toInt()
                if (alpha < 255) canvas.saveLayerAlpha(-.6f, -.6f, .6f, .6f, alpha)
                season.art?.draw(
                    canvas, tree.spin / (Math.PI / 2).toFloat(), tree.logo > .5f, isDark, look.customInk,
                    scenery.time, scenery.pulse, season.number, season.opened
                )
                if (alpha < 255) canvas.restore()
            }
            canvas.restore()
            return@drawIntoCanvas
        }
        if (tree == null) {
            canvas.restore()
            return@drawIntoCanvas
        }
        // Pages without the tree are for reading.
        val strength = (scenery.age / 1.4f).coerceIn(0f, 1f) * mix(0.5f, 1f, tree.shown)
        scenery.drawSnow(canvas, size.width / density, height, strength, if (isPage) 250f else height, snows, isDark)
        if (version?.isVisible != true) {
            canvas.translate(start / density, -scrolled / density)
            scenery.drawBowl(canvas, tree, unit / density, isDark)
            scenery.drawLights(canvas, tree, unit / density, isDark)
        }
        canvas.restore()
    }
}

/** Follows the system: no motion with animations turned off or while saving power. */
internal fun canMove(context: Context): Boolean =
    ValueAnimator.areAnimatorsEnabled() &&
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true
