package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** This far into a neighbour a dragged row takes its place. Over half, so that it does not go back and forth on the border. */
private const val TAKES_PLACE_AT = 0.55f

/** From an edge of what can be seen of the page. Closer to it, the page scrolls by itself. */
private val EDGE = 64.dp

/** In a second, with the finger right at the edge. */
private val FASTEST = 600.dp

/** From the start of a row. What is dragged from here needs no long press. */
internal val REORDER_HANDLE_WIDTH = 52.dp

/** The place of a row with its top at [top] that is at [from] in rows with these [heights]. */
internal fun placeOf(top: Float, from: Int, heights: List<Int>): Int {
    val bottom = top + heights[from]
    var place = from
    var start = heights.take(from).sum()
    while (place > 0 && top < start - heights[place - 1] * TAKES_PLACE_AT) start -= heights[--place]
    if (place < from) return place
    var end = heights.take(from + 1).sum()
    while (place < heights.lastIndex && bottom > end + heights[place + 1] * TAKES_PLACE_AT) end += heights[++place]
    return place
}

/**
 * How fast to scroll in a second, towards the end of the page when above 0, for a [finger] between [top] and [bottom].
 * A row that was picked up at [pickedUpAt] close to an edge does not scroll before it is dragged further that way.
 */
internal fun edgeSpeed(finger: Float, pickedUpAt: Float, top: Float, bottom: Float, edge: Float, slop: Float, fastest: Float): Float {
    // The middle of a small window stays still.
    val reach = minOf(edge, (bottom - top) / 3f)
    if (reach <= 0f) return 0f
    val into = when {
        finger > bottom - reach && finger > pickedUpAt + slop -> finger - (bottom - reach)
        finger < top + reach && finger < pickedUpAt - slop -> finger - (top + reach)
        else -> 0f
    }
    val closeness = (into / reach).coerceIn(-1f, 1f)
    return closeness * abs(closeness) * fastest
}

/** As much of [distance] as there is to see of a list from [listTop] to [listBottom] beyond [top] and [bottom]. */
internal fun scrollWithin(distance: Float, listTop: Float, listBottom: Float, top: Float, bottom: Float): Float =
    if (distance > 0f) distance.coerceAtMost((listBottom - bottom).coerceAtLeast(0f))
    else distance.coerceAtLeast((listTop - top).coerceAtMost(0f))

/** The order to show. What was moved here comes back from the settings a moment later, and maybe not every step of it. */
internal class ShownOrder(private var saved: List<String>) {
    var keys by mutableStateOf(saved)
        private set
    private val underway = ArrayDeque<List<String>>()

    fun move(from: Int, to: Int) {
        keys = keys.toMutableList().apply { add(to, removeAt(from)) }
        underway += keys
    }

    /** Takes over the [order] that is saved now. Returns whether it was changed somewhere else. */
    fun receive(order: List<String>): Boolean {
        if (order == saved) return false
        saved = order
        val own = underway.indexOf(order)
        if (own >= 0) {
            repeat(own + 1) { underway.removeFirst() }
            return false
        }
        return showSaved()
    }

    /** Shows what is saved, as nothing is underway any more. Returns whether that is something else. */
    fun showSaved(): Boolean {
        underway.clear()
        if (keys == saved) return false
        keys = saved
        return true
    }
}

/**
 * Moves the rows of a list with a finger or a button, and scrolls the page it is in.
 *
 * Every step goes to [onMove] at once. So what is shown is also what is saved, no matter how a drag ends.
 */
@Stable
internal class ReorderState(
    saved: List<String>,
    private val scope: CoroutineScope,
    private val onMove: (from: Int, to: Int) -> Unit
) {
    private class Row {
        var height = 0

        /** From the place of the row to where it is drawn. */
        var shift by mutableFloatStateOf(0f)
        var speed = 0f
        var settling: Job? = null
    }

    private val order = ShownOrder(saved)
    private val rows = HashMap<String, Row>()
    private var scrolling: Job? = null

    val keys: List<String> get() = order.keys

    var dragged by mutableStateOf<String?>(null)
        private set

    /** Stays above the others until it has settled, and that is until another one is picked up. */
    var onTop by mutableStateOf<String?>(null)
        private set

    // From the top of the list, and all of them only while a row is dragged.
    private var finger = 0f
    private var grip = 0f

    // From the top of the window, where a finger stays while the list scrolls.
    private var fingerInRoot = 0f
    private var pickedUpAt = 0f

    /** Scrolls what the list is in, whichever kind of container that is. */
    val dispatcher = NestedScrollDispatcher()
    private var coordinates: LayoutCoordinates? = null
    var density = Density(1f)
    var slop = 0f

    /** How much of the window is covered by the bars of the page. */
    var coveredTop = 0f
    var coveredBottom = 0f

    private fun row(key: String) = rows.getOrPut(key) { Row() }

    fun shiftOf(key: String): Float = row(key).shift

    fun measured(key: String, height: Int) {
        row(key).height = height
    }

    private fun heights() = keys.map { row(it).height }

    private fun placeOfRow(key: String): Float = keys.takeWhile { it != key }.sumOf { row(it).height }.toFloat()

    fun keyAt(y: Float): String? {
        var bottom = 0
        return keys.firstOrNull { key ->
            bottom += row(key).height
            y < bottom
        }
    }

    /** Takes over the order that is saved now. A drag ends when that was changed somewhere else. */
    fun receive(saved: List<String>) {
        if (order.receive(saved)) reset()
    }

    /** What was moved should have come back from the settings by now. */
    fun showSaved() {
        if (order.showSaved()) reset()
    }

    private fun reset() {
        dragged = null
        for (row in rows.values) {
            row.settling?.cancel()
            row.shift = 0f
            row.speed = 0f
        }
    }

    /** What a button does. Nothing while a finger drags a row, as the two would pull in different directions. */
    fun step(from: Int, to: Int) {
        if (dragged == null) move(from, to)
    }

    /** Moves a row to another place, and the rows it passes make room. */
    private fun move(from: Int, to: Int) {
        if (from !in keys.indices || to !in keys.indices || from == to) return
        val before = keys.associateWith { placeOfRow(it) }
        order.move(from, to)
        for (key in keys) {
            val gap = before.getValue(key) - placeOfRow(key)
            if (gap != 0f && key != dragged) settle(row(key), gap)
        }
        onMove(from, to)
    }

    /** Lets a row glide to its place, from [gap] further away than where it is drawn now. */
    private fun settle(row: Row, gap: Float = 0f) {
        row.settling?.cancel()
        row.shift += gap
        row.settling = scope.launch {
            animate(row.shift, 0f, row.speed, HyperGoMotion.drag(0.5f)) { shift, speed ->
                row.shift = shift
                row.speed = speed
            }
            row.speed = 0f
        }
    }

    /** [y] is from the top of the list. */
    fun pickUp(key: String, y: Float) {
        val row = row(key)
        row.settling?.cancel()
        row.speed = 0f
        grip = y - placeOfRow(key) - row.shift
        dragged = key
        onTop = key
        finger = y
        fingerInRoot = y + topInRoot()
        pickedUpAt = fingerInRoot
    }

    fun dragTo(y: Float) {
        if (dragged == null) return
        fingerInRoot = y + topInRoot()
        follow(y)
        if (scrolling?.isActive != true && scrollNow(1f) != 0f) scrolling = scope.launch { scrollAtEdge() }
    }

    /** The row stays where it has got to. Returns whether there still was one. */
    fun letGo(): Boolean {
        val key = dragged ?: return false
        dragged = null
        scrolling?.cancel()
        settle(row(key))
        return true
    }

    /** The list was laid out. It may have moved by more than it was scrolled, when a title above it shrinks as well. */
    fun placed(at: LayoutCoordinates) {
        coordinates = at
        val key = dragged ?: return
        // Not a moment to change the order, as that would only be laid out in the next frame.
        finger = fingerInRoot - topInRoot()
        row(key).shift = topOfDragged(key) - placeOfRow(key)
    }

    private fun follow(y: Float) {
        val key = dragged ?: return
        finger = y
        val top = topOfDragged(key)
        val from = keys.indexOf(key)
        move(from, placeOf(top, from, heights()))
        row(key).shift = top - placeOfRow(key)
    }

    /** Under the finger, but never out of the list. */
    private fun topOfDragged(key: String): Float = (finger - grip).coerceIn(0f, (heights().sum() - row(key).height).toFloat())

    private fun topInRoot(): Float = coordinates?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f

    /** What to scroll by in this many [seconds]. */
    private fun scrollNow(seconds: Float): Float {
        val list = coordinates?.takeIf { it.isAttached } ?: return 0f
        // What is scrolled out of the page is cut off.
        val seen = list.boundsInRoot()
        val top = maxOf(seen.top, coveredTop)
        val bottom = minOf(seen.bottom, list.findRootCoordinates().size.height - coveredBottom)
        val speed = with(density) { edgeSpeed(fingerInRoot, pickedUpAt, top, bottom, EDGE.toPx(), slop, FASTEST.toPx()) }
        val listTop = list.positionInRoot().y
        return scrollWithin(speed * seconds, listTop, listTop + list.size.height, top, bottom)
    }

    private suspend fun scrollAtEdge() {
        var last = withFrameNanos { it }
        while (dragged != null) {
            val scrolled = withFrameNanos { now ->
                val distance = scrollNow(((now - last) / 1e9f).coerceAtMost(0.05f))
                last = now
                if (distance == 0f) return@withFrameNanos 0f
                // The list only moves later in this frame, but the row has to be where the finger is by then.
                val y = fingerInRoot - topInRoot()
                scrollBy(distance).also { follow(y + it) }
            }
            if (scrolled == 0f) return
        }
    }

    /** Returns how far the page went. Not as if by a finger, or a sheet would be dragged along. */
    private fun scrollBy(distance: Float): Float {
        val wanted = Offset(0f, -distance)
        val before = dispatcher.dispatchPreScroll(wanted, NestedScrollSource.SideEffect)
        val after = dispatcher.dispatchPostScroll(before, wanted - before, NestedScrollSource.SideEffect)
        return -(before + after).y
    }
}

/** A row is dragged by its handle, or after a long press anywhere else. The buttons in it keep their touches. */
internal suspend fun PointerInputScope.detectReorder(state: ReorderState, isRtl: Boolean, haptics: HyperGoHaptics) {
    val handle = REORDER_HANDLE_WIDTH.toPx()
    awaitEachGesture {
        val down = awaitFirstDown()
        val key = state.keyAt(down.position.y) ?: return@awaitEachGesture
        val fromStart = if (isRtl) size.width - down.position.x else down.position.x
        val start = if (fromStart < handle) awaitDragOrLongPress(down) else awaitLongPressOrCancellation(down.id)
        // Both go on with another finger when this one is lifted, but that one lies on another row.
        if (start?.id != down.id) return@awaitEachGesture
        haptics.pickUp()
        state.pickUp(key, start.position.y)
        var isReleased = false
        var isDropped = false
        try {
            isReleased = followOnly(down.id) { change ->
                change.consume()
                state.dragTo(change.position.y)
            }
        } finally {
            isDropped = state.letGo()
        }
        if (isReleased && isDropped) haptics.done()
    }
}

private suspend fun AwaitPointerEventScope.awaitDragOrLongPress(down: PointerInputChange): PointerInputChange? = try {
    withTimeout(viewConfiguration.longPressTimeoutMillis) {
        awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> if (change.id == down.id) change.consume() }
    }
} catch (_: PointerEventTimeoutCancellationException) {
    currentEvent.changes.firstOrNull { it.id == down.id && it.pressed }
}

/**
 * Calls [onDrag] until the [finger] is lifted, and returns false when it was taken away instead. Unlike `drag`, it does not
 * go on with another finger that is still down. That one keeps its touches, so it can scroll the page.
 */
internal suspend fun AwaitPointerEventScope.followOnly(finger: PointerId, onDrag: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == finger }
        if (change == null || change.isConsumed) return false
        if (change.changedToUpIgnoreConsumed()) return true
        if (change.positionChangedIgnoreConsumed()) onDrag(change)
    }
}
