package com.eggfine.hypergo.ui.designsystem

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.IntSize
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReorderStateTest {
    private val rows = listOf(100, 100, 100, 100, 100)

    /** Draws a frame only when it is told to. */
    private class Frames : MonotonicFrameClock {
        private var time = 0L
        private val waiting = mutableListOf<(Long) -> Unit>()

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R =
            kotlinx.coroutines.suspendCancellableCoroutine { next ->
                waiting += { now -> if (next.isActive) next.resumeWith(runCatching { onFrame(now) }) }
            }

        fun draw() {
            time += 16_000_000L
            waiting.toList().also { waiting.clear() }.forEach { it(time) }
        }
    }

    private val frames = Frames()
    private val saved = mutableListOf("a", "b", "c", "d", "e")
    private var steps = 0
    private val state = ReorderState(saved.toList(), CoroutineScope(Dispatchers.Unconfined + frames)) { from, to ->
        steps++
        saved.add(to, saved.removeAt(from))
    }.apply { keys.forEach { measured(it, 100) } }

    /** Where a row is drawn. */
    private fun topOf(key: String) = state.keys.indexOf(key) * 100f + state.shiftOf(key)

    @Test
    fun `a row takes the place of the one it has passed by more than half`() {
        assertEquals(0, placeOf(54f, 0, rows))
        assertEquals(1, placeOf(56f, 0, rows))
        assertEquals(1, placeOf(154f, 0, rows))
        assertEquals(2, placeOf(146f, 2, rows))
        assertEquals(1, placeOf(144f, 2, rows))
    }

    @Test
    fun `a row does not go back and forth on the border`() {
        assertEquals(1, placeOf(56f, 0, rows))
        assertEquals(1, placeOf(46f, 1, rows))
        assertEquals(0, placeOf(44f, 1, rows))
    }

    @Test
    fun `a fast finger passes several rows at once, up to the ends`() {
        assertEquals(4, placeOf(400f, 0, rows))
        assertEquals(0, placeOf(0f, 4, rows))
        assertEquals(3, placeOf(300f, 0, rows))
    }

    @Test
    fun `the height of each row counts`() {
        val heights = listOf(50, 200, 50)
        assertEquals(0, placeOf(109f, 0, heights))
        assertEquals(1, placeOf(111f, 0, heights))
        assertEquals(1, placeOf(91f, 2, heights))
        assertEquals(1, placeOf(139f, 2, heights))
        assertEquals(2, placeOf(141f, 2, heights))
    }

    private fun speed(finger: Float, pickedUpAt: Float = 500f, top: Float = 200f, bottom: Float = 1000f) =
        edgeSpeed(finger, pickedUpAt, top, bottom, edge = 64f, slop = 8f, fastest = 1000f)

    @Test
    fun `the page scrolls near its edges, and faster closer to them`() {
        assertEquals(0f, speed(500f), 0f)
        assertEquals(0f, speed(936f), 0f)
        val down = listOf(940f, 960f, 980f, 1000f).map { speed(it) }
        assertTrue("$down", down.first() > 0f && down == down.sorted() && down.distinct().size == 4)
        assertEquals(1000f, down.last(), 0f)
        // The edge at the top is below the preview that stays there.
        assertEquals(0f, speed(264f), 0f)
        assertEquals(-1000f, speed(200f), 0f)
        // No faster outside of it
        assertEquals(1000f, speed(1100f), 0f)
        assertEquals(-1000f, speed(0f), 0f)
    }

    @Test
    fun `a row that was picked up near an edge only scrolls when it is dragged that way`() {
        assertEquals(0f, speed(980f, pickedUpAt = 980f), 0f)
        assertEquals(0f, speed(950f, pickedUpAt = 980f), 0f)
        assertEquals(0f, speed(986f, pickedUpAt = 980f), 0f)
        assertTrue(speed(989f, pickedUpAt = 980f) > 0f)
        assertEquals(0f, speed(220f, pickedUpAt = 220f), 0f)
        assertTrue(speed(205f, pickedUpAt = 220f) < 0f)
    }

    @Test
    fun `a small window keeps a middle that does not scroll`() {
        assertEquals(0f, speed(250f, pickedUpAt = 0f, top = 200f, bottom = 300f), 0f)
        assertEquals(0f, speed(250f, top = 300f, bottom = 300f), 0f)
    }

    @Test
    fun `it scrolls no further than to the ends of the list`() {
        assertEquals(20f, scrollWithin(20f, 100f, 2000f, 200f, 1000f), 0f)
        assertEquals(5f, scrollWithin(20f, 100f, 1005f, 200f, 1000f), 0f)
        assertEquals(0f, scrollWithin(20f, 100f, 900f, 200f, 1000f), 0f)
        assertEquals(-20f, scrollWithin(-20f, 100f, 2000f, 200f, 1000f), 0f)
        assertEquals(-5f, scrollWithin(-20f, 195f, 2000f, 200f, 1000f), 0f)
        assertEquals(0f, scrollWithin(-20f, 300f, 2000f, 200f, 1000f), 0f)
    }

    @Test
    fun `what was moved here is not taken for a change from somewhere else`() {
        val order = ShownOrder(listOf("a", "b", "c"))
        order.move(0, 1)
        order.move(1, 2)
        assertEquals(listOf("b", "c", "a"), order.keys)
        assertFalse(order.receive(listOf("a", "b", "c")))
        assertFalse(order.receive(listOf("b", "a", "c")))
        assertEquals(listOf("b", "c", "a"), order.keys)
        assertFalse(order.receive(listOf("b", "c", "a")))
        assertTrue(order.receive(listOf("c", "b", "a")))
        assertEquals(listOf("c", "b", "a"), order.keys)
    }

    @Test
    fun `a move that was not saved is not shown for long`() {
        val order = ShownOrder(listOf("a", "b"))
        order.move(0, 1)
        assertTrue(order.showSaved())
        assertEquals(listOf("a", "b"), order.keys)
        assertFalse(order.showSaved())
    }

    @Test
    fun `steps that cancel each other out leave nothing behind`() {
        val order = ShownOrder(listOf("a", "b"))
        order.move(0, 1)
        order.move(1, 0)
        assertFalse(order.showSaved())
        assertTrue(order.receive(listOf("b", "a")))
        assertEquals(listOf("b", "a"), order.keys)
    }

    @Test
    fun `a dragged row stays under the finger and the others make room without a jump`() {
        state.pickUp("a", 30f)
        var y = 30f
        val others = listOf("b", "c", "d", "e")
        var last = others.associateWith { topOf(it) }
        while (y < 430f) {
            y += 10f
            state.dragTo(y)
            assertEquals(y - 30f, topOf("a"), 0.01f)
            // Nothing has moved yet when another place is taken. It glides there in the frames after that.
            assertEquals(last, others.associateWith { topOf(it) })
            frames.draw()
            val now = others.associateWith { topOf(it) }
            others.forEach { assertTrue("$it ${last[it]} ${now[it]}", kotlin.math.abs(now.getValue(it) - last.getValue(it)) < 40f) }
            last = now
        }
        assertEquals(listOf("b", "c", "d", "e", "a"), state.keys)
        assertEquals(state.keys, saved)
        assertEquals(4, steps)
    }

    @Test
    fun `a row that was let go of glides to its place`() {
        state.pickUp("a", 50f)
        state.dragTo(175f)
        state.letGo()
        assertNull(state.dragged)
        val path = mutableListOf(topOf("a"))
        repeat(60) { frames.draw(); path += topOf("a") }
        assertEquals(125f, path.first(), 0f)
        assertTrue("$path", path.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 10f })
        assertEquals(100f, path.last(), 0.01f)
        assertEquals(listOf("b", "a", "c", "d", "e"), saved)
    }

    @Test
    fun `a row can be picked up again before it has settled`() {
        state.pickUp("a", 50f)
        state.dragTo(175f)
        state.letGo()
        repeat(3) { frames.draw() }
        val top = topOf("a")
        state.pickUp("a", 160f)
        repeat(3) { frames.draw() }
        assertEquals(top, topOf("a"), 0f)
        state.dragTo(170f)
        assertEquals(top + 10f, topOf("a"), 0.01f)
    }

    @Test
    fun `a row stays inside of the list`() {
        state.pickUp("c", 250f)
        state.dragTo(-400f)
        assertEquals(0f, topOf("c"), 0f)
        state.dragTo(2000f)
        assertEquals(400f, topOf("c"), 0f)
        // The finger has to come back to the row before it follows again.
        state.dragTo(450f)
        assertEquals(400f, topOf("c"), 0f)
        state.dragTo(440f)
        assertEquals(390f, topOf("c"), 0f)
    }

    @Test
    fun `an order from somewhere else ends the drag`() {
        state.pickUp("a", 50f)
        state.dragTo(175f)
        val other = listOf("e", "d", "c", "b", "a")
        state.receive(other)
        assertNull(state.dragged)
        state.dragTo(400f)
        state.letGo()
        assertEquals(other, state.keys)
        assertEquals(1, steps)
        other.forEach { assertEquals(0f, state.shiftOf(it), 0f) }
    }

    @Test
    fun `buttons move one place, and never off the list`() {
        state.step(0, -1)
        state.step(4, 5)
        assertEquals(0, steps)
        state.step(0, 1)
        assertEquals(listOf("b", "a", "c", "d", "e"), saved)
        // Both are still drawn where they were.
        assertEquals(0f, topOf("a"), 0f)
        assertEquals(100f, topOf("b"), 0f)
        repeat(60) { frames.draw() }
        assertEquals(100f, topOf("a"), 0.01f)
        assertEquals(0f, topOf("b"), 0.01f)
    }

    @Test
    fun `buttons do nothing while a row is dragged`() {
        state.pickUp("a", 50f)
        state.dragTo(160f)
        state.step(3, 4)
        assertEquals(listOf("b", "a", "c", "d", "e"), saved)
        assertEquals(110f, topOf("a"), 0.01f)
        state.letGo()
        state.step(3, 4)
        assertEquals(listOf("b", "a", "c", "e", "d"), saved)
    }

    /** Hands out [events], each with the fingers it has as (id, y, whether it is down). */
    private class Touches(events: List<List<Triple<Long, Float, Boolean>>>) : AwaitPointerEventScope {
        private var last = emptyMap<Long, Triple<Long, Float, Boolean>>()
        private val left = ArrayDeque(events)
        override val size = IntSize(800, 500)
        override val density = 1f
        override val fontScale = 1f
        override val viewConfiguration get() = error("not asked for")
        override var currentEvent = PointerEvent(emptyList())

        override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent {
            val fingers = left.removeFirst()
            currentEvent = PointerEvent(fingers.map { (id, y, isDown) ->
                val before = last[id]
                PointerInputChange(
                    PointerId(id), 16L, Offset(20f, y), isDown, 0L, Offset(20f, before?.second ?: y), before?.third ?: false, false
                )
            })
            last = fingers.associateBy { it.first }
            return currentEvent
        }
    }

    private fun follow(vararg events: List<Triple<Long, Float, Boolean>>, onDrag: (PointerInputChange) -> Unit): Boolean? {
        var result: Result<Boolean>? = null
        val block: suspend AwaitPointerEventScope.() -> Boolean = { followOnly(PointerId(1L), onDrag) }
        block.startCoroutine(Touches(events.toList()), Continuation(EmptyCoroutineContext) { result = it })
        return result?.getOrThrow()
    }

    @Test
    fun `another finger on the list does not take over the row`() {
        state.pickUp("a", 50f)
        val isReleased = follow(
            listOf(Triple(1L, 50f, true)),
            listOf(Triple(1L, 110f, true), Triple(2L, 450f, true)),
            listOf(Triple(1L, 110f, true), Triple(2L, 430f, true)),
            listOf(Triple(1L, 110f, false), Triple(2L, 430f, true)),
            listOf(Triple(2L, 400f, true))
        ) { state.dragTo(it.position.y) }
        state.letGo()
        assertEquals(true, isReleased)
        assertEquals(listOf("b", "a", "c", "d", "e"), saved)
        assertEquals(1, steps)
    }

    @Test
    fun `lifting another finger does not drop the row`() {
        val seen = mutableListOf<Float>()
        val isReleased = follow(
            listOf(Triple(1L, 50f, true), Triple(2L, 450f, true)),
            listOf(Triple(1L, 60f, true), Triple(2L, 450f, false)),
            listOf(Triple(1L, 70f, true)),
            listOf(Triple(1L, 70f, false))
        ) { seen += it.position.y }
        assertEquals(true, isReleased)
        assertEquals(listOf(60f, 70f), seen)
    }

    @Test
    fun `the row at a height is the one that is there`() {
        assertEquals("a", state.keyAt(0f))
        assertEquals("b", state.keyAt(100f))
        assertEquals("e", state.keyAt(499f))
        assertNull(state.keyAt(500f))
    }
}
