package com.eggfine.hypergo.ui.festive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.light.LocalLightCovered
import com.eggfine.hypergo.ui.light.MAX_GRAPHIC_WIDTH
import com.eggfine.hypergo.ui.light.TreeShape
import com.eggfine.hypergo.ui.light.canMove
import kotlinx.coroutines.delay

/** Where the cards and the tree of a page are, for [CapyWorld]. */
internal class SnowField(val capy: CapyWorld, private val density: Float, private val isRtl: Boolean) {
    private var page: LayoutCoordinates? = null

    fun placePage(coordinates: LayoutCoordinates) {
        page = coordinates
        capy.width = coordinates.size.width / density
    }

    fun placeCard(ledge: Ledge, card: LayoutCoordinates, inset: Float) {
        val bounds = page?.takeIf { it.isAttached }?.localBoundingBoxOf(card, clipBounds = false) ?: return
        capy.place(ledge, bounds.left / density + inset, bounds.top / density, bounds.width / density - 2 * inset, bounds.height / density)
    }

    /** The tree behind the page, at the end of the line on a wide screen. */
    fun placeTree(tree: TreeShape) {
        val unit = capy.width.coerceAtMost(MAX_GRAPHIC_WIDTH.value)
        if (unit > 0f) capy.tree = TreePlace(tree, if (isRtl) 0f else capy.width - unit, 0f, unit, isRtl)
    }

    /** The tree in the [card] with the module status. */
    fun placeTree(tree: TreeShape, card: LayoutCoordinates) {
        val bounds = page?.takeIf { it.isAttached }?.localBoundingBoxOf(card, clipBounds = false) ?: return
        capy.tree = TreePlace(tree, bounds.left / density, bounds.top / density, bounds.width / density, isRtl)
    }
}

internal val LocalSnowField = compositionLocalOf<SnowField?> { null }

/** Snow gathers on the upper edge of this card during a [Festivity]. */
@Composable
internal fun Modifier.catchesSnow(): Modifier {
    val field = LocalSnowField.current ?: return this
    val ledge = remember(field) { Ledge() }
    DisposableEffect(field, ledge) {
        field.capy.add(ledge)
        onDispose { field.capy.remove(ledge) }
    }
    // The cards of the app keep this distance from the edge of the screen.
    val inset = if (LocalUiStyle.current == UiStyle.MIUIX) 12f else 16f
    return onGloballyPositioned { field.placeCard(ledge, it, inset) }
}

/** A tap on the logo throws up the snow in it. */
@Composable
internal fun Modifier.whirlsSnow(): Modifier {
    val festivity = LocalFestivity.current?.takeIf { it.festival.hasCapy } ?: return this
    val context = LocalContext.current
    return pointerInput(festivity) {
        detectTapGestures {
            if (festivity.festival.isTree) festivity.scenery.whirl() else festivity.tap(canMove(context))
        }
    }
}

/** A page that scrolls. With a [festivity] there is snow on its cards, and Capy. */
@Composable
internal fun SnowyPage(festivity: Festivity?, scroll: ScrollState, modifier: Modifier, content: @Composable () -> Unit) {
    if (festivity == null || festivity.isPreview || !festivity.festival.hasCapy) {
        val page = if (festivity?.festival == Festival.QINGMING) {
            val quiet = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(.08f) }) }
            modifier.graphicsLayer { colorFilter = quiet }
        } else modifier
        Box(page.verticalScroll(scroll)) { content() }
        return
    }
    val capy = festivity.capy
    val density = LocalDensity.current.density
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val field = remember(capy, density, isRtl) { SnowField(capy, density, isRtl) }
    val haptic = LocalHapticFeedback.current
    val isPageLit = LocalIsOnLight.current
    val hasTree = festivity.festival.isTree && LocalUiStyle.current == UiStyle.MIUIX
    val frame = remember { mutableIntStateOf(0) }
    val speech = remember(capy) { mutableIntStateOf(0) }
    LaunchedEffect(speech.intValue) {
        if (speech.intValue != 0) {
            delay(2500L)
            speech.intValue = 0
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isCovered = LocalLightCovered.current
    LaunchedEffect(capy, field, isCovered, hasTree) {
        capy.rtl = isRtl
        capy.expectsTree = hasTree
        if (!hasTree) capy.tree = null
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            if (!canMove(context)) {
                capy.settle()
                frame.intValue++
                return@repeatOnLifecycle
            }
            while (!isCovered) {
                if (!capy.isLively) delay(CALM_PAUSE_MS)
                withFrameNanos { now ->
                    if (isPageLit) festivity.homeTree?.let(field::placeTree)
                    capy.bottom = (scroll.value + scroll.viewportSize) / density
                    capy.advance(((now - last) / 1e9f).coerceIn(0f, 0.05f))
                    last = now
                    frame.intValue++
                }
            }
        }
    }

    CompositionLocalProvider(LocalSnowField provides field) {
        Box(
            modifier
                .verticalScroll(scroll)
                .onPlaced(field::placePage)
                .pointerInput(capy) {
                    playWith(festivity) {
                        haptic.performHapticFeedback(it)
                        if (it == HapticFeedbackType.SegmentTick && festivity.festival == Festival.DEVELOPER_BIRTHDAY) {
                            speech.intValue++
                        }
                    }
                }
        ) {
            content()
            val isDark = LocalIsDarkTheme.current
            Canvas(Modifier.matchParentSize().graphicsLayer()) {
                frame.intValue
                drawIntoCanvas {
                    val canvas = it.nativeCanvas
                    canvas.save()
                    canvas.scale(density, density)
                    capy.draw(canvas, isDark)
                    canvas.restore()
                }
            }
            if (speech.intValue > 0) CapyReply(capy) { frame.intValue }
        }
    }
}

/** Anchor the reply to Capy even when the card moves, without recomposing on every frame. */
@Composable
private fun CapyReply(capy: CapyWorld, frame: () -> Int) {
    val colors = LocalHyperGoColors.current
    Text(
        text = stringResource(R.string.festive_reply),
        color = colors.pageBackground,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, child.height) {
                    frame()
                    val left = (capy.x * density - child.width / 2f).toInt()
                    val top = ((capy.y - 53f) * density).toInt() - child.height
                    child.place(left.coerceIn(0, constraints.maxWidth - child.width), top.coerceAtLeast(0))
                }
            }
            .widthIn(max = 234.dp)
            .drawBehind {
                frame()
                val center = capy.x * density
                val left = (center - size.width / 2).coerceIn(0f, (capy.width * density - size.width).coerceAtLeast(0f))
                val x = (center - left).coerceIn(0f, size.width)
                val tip = 7.dp.toPx()
                drawPath(Path().apply {
                    moveTo(x - tip, size.height - 1f)
                    lineTo(x, size.height + tip)
                    lineTo(x + tip, size.height - 1f)
                    close()
                }, colors.primaryText)
            }
            .background(colors.primaryText, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** Capy is quiet: about 30 pictures a second are enough. */
private const val CALM_PAUSE_MS = 24L
private const val LONGEST_TAP_MS = 400L

/**
 * Capy and the present take the touches that hit them. All others stay with the page, which is only watched:
 * a tap that nothing else wants throws a snowball, and one on a card shakes off its snow.
 */
private suspend fun PointerInputScope.playWith(festivity: Festivity, feel: (HapticFeedbackType) -> Unit) = awaitEachGesture {
    val capy = festivity.capy
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val start = down.position / density
    when {
        capy.isOnCapy(start.x, start.y) -> {
            down.consume()
            val tracker = VelocityTracker().apply { addPointerInputChange(down) }
            var isHeld = false
            while (true) {
                val change = nextOf(down, PointerEventPass.Initial) ?: break
                change.consume()
                tracker.addPointerInputChange(change)
                val speed = tracker.calculateVelocity()
                val at = change.position / density
                if (!isHeld && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    isHeld = true
                    capy.grab()
                    feel(HapticFeedbackType.LongPress)
                }
                // Held at the hat, a little above the finger.
                if (isHeld) capy.drag(at.x, at.y + GRIP, speed.x / density)
                if (!change.pressed) {
                    if (isHeld) {
                        // A finger that rests before it lifts just drops it.
                        val rested = change.uptimeMillis - change.previousUptimeMillis > REST_MS
                        capy.letGo(if (rested) 0f else speed.x / density, if (rested) 0f else speed.y / density)
                    } else {
                        capy.tap()
                        feel(HapticFeedbackType.SegmentTick)
                    }
                    return@awaitEachGesture
                }
            }
            if (isHeld) capy.letGo(0f, 0f)
        }

        capy.isOnGift(start.x, start.y) -> {
            down.consume()
            while (true) {
                val change = nextOf(down, PointerEventPass.Initial) ?: break
                change.consume()
                if (!change.pressed) {
                    capy.unwrap()
                    feel(HapticFeedbackType.Confirm)
                    break
                }
            }
        }

        else -> {
            var isTaken = false
            while (true) {
                val change = nextOf(down, PointerEventPass.Final) ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (change.isConsumed) isTaken = true
                if (change.pressed) continue
                if (change.uptimeMillis - down.uptimeMillis > LONGEST_TAP_MS) break
                val card = capy.ledgeAt(start.x, start.y)
                when {
                    card != null -> capy.shake(card)
                    isTaken -> Unit
                    capy.tree?.contains(start.x, start.y) == true -> {
                        festivity.scenery.chase()
                        capy.shakeTree()
                    }
                    else -> capy.aimAt(start.x, start.y)
                }
                break
            }
        }
    }
}

private const val GRIP = 14f
private const val REST_MS = 60L

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.nextOf(
    down: PointerInputChange,
    pass: PointerEventPass
): PointerInputChange? = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id }

private operator fun Offset.div(density: Float) = Offset(x / density, y / density)
