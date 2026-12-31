package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Which failures of the main thread an app survives, and that all others end it as before. */
class PostGuardTest {
    private val isOwn = { name: String -> name.startsWith("own.") }

    private val loop = arrayOf("android.os.Looper.loopOnce", "android.os.Looper.loop", "android.app.ActivityThread.main")
    private val dispatch = arrayOf("android.os.Handler.handleCallback", "android.os.Handler.dispatchMessageImpl", "android.os.Handler.dispatchMessage")
    private val frame = arrayOf("android.view.Choreographer.doFrame", "android.view.Choreographer\$FrameDisplayEventReceiver.run")
    private val receiver = arrayOf(
        "android.app.LoadedApk\$ReceiverDispatcher\$Args.lambda\$getRunnable\$0",
        "android.app.LoadedApk\$ReceiverDispatcher\$Args\$\$ExternalSyntheticLambda0.run"
    )

    private fun failure(vararg calls: String, cause: Throwable? = null) = RuntimeException("no", cause).apply {
        stackTrace = Array(calls.size) { StackTraceElement(calls[it].substringBeforeLast('.'), calls[it].substringAfterLast('.'), null, -1) }
    }

    private fun first(thrown: Throwable) = PostGuard.ownCall(thrown, isOwn)?.last()?.className

    @Test
    fun `a task of its own`() {
        assertEquals("own.Clock\$1", first(failure("own.Clock\$1.run", *dispatch, *loop)))
        assertEquals("own.Clock\$1", first(failure("java.util.ArrayList.get", "android.view.View.layout", "own.Clock.tick", "own.Clock\$1.run", *dispatch, *loop)))
    }

    @Test
    fun `a receiver of its own`() {
        val cause = failure("own.Net.onReceive", *receiver, *dispatch, *loop)
        assertEquals("own.Net", first(failure(*receiver, *dispatch, *loop, cause = cause)))
        val other = failure("com.android.systemui.Net.onReceive", *receiver, *dispatch, *loop)
        assertNull(first(failure(*receiver, *dispatch, *loop, cause = other)))
        assertNull(first(failure(*receiver, *dispatch, *loop)))
    }

    @Test
    fun `the system would be left half done`() {
        assertNull("drawing", first(failure("own.Icon.onDraw", "android.view.View.draw", "android.view.ViewRootImpl.doTraversal", *frame, *dispatch, *loop)))
        assertNull("animation", first(failure("own.Island.run", *frame, *dispatch, *loop)))
        assertNull("called by a task of the system", first(failure("own.Clock.hook", "com.android.systemui.Clock.update", *dispatch, *loop)))
        assertNull("a call right from another task", first(failure("own.Clock\$1.run", *dispatch, "com.android.systemui.Clock.update", *loop)))
    }

    @Test
    fun `failures of others`() {
        assertNull(first(failure("com.android.systemui.Clock.run", *dispatch, *loop)))
        assertNull(first(failure()))
        assertNull(first(failure("own.Clock.run", "java.lang.Thread.run")))
        assertNull("with a cause that is its own", first(failure("com.android.systemui.Clock.run", *dispatch, *loop, cause = failure("own.Clock\$1.run", *dispatch, *loop))))
    }

    @Test
    fun `the feature that was called, not the one that it uses`() {
        val features = mapOf("own.Clock" to "clock", "own.Battery" to "battery")
        val stack = PostGuard.ownCall(failure("own.Battery.read", "own.Clock.tick", "own.a.run", *dispatch, *loop), isOwn)
        assertNotNull(stack)
        assertEquals("clock", PostGuard.featureOf(stack!!, features))
        assertNull(PostGuard.featureOf(arrayOf(StackTraceElement("own.a", "run", null, -1)), features))
    }

    @Test
    fun `a release names the class of the task, not the one that all tasks share`() {
        fun where(vararg names: String) = PostGuard.whereOf(Array(names.size) { StackTraceElement(names[it], "a", null, -1) })
        assertEquals("FlymeWindows", where("com.eggfine.hypergo.hook.core.ReflectHelper", "com.eggfine.hypergo.hook.rules.gesture.FlymeWindows", "s80"))
        assertEquals("FlymeWindows\$1", where("com.eggfine.hypergo.hook.rules.gesture.FlymeWindows\$1", "com.eggfine.hypergo.hook.rules.systemui.a"))
        assertEquals("s80", where("java.util.ArrayList", "s80"))
        assertEquals("a", where("com.eggfine.hypergo.hook.rules.systemui.a"))
    }

    @Test
    fun `it goes on with the loop until something else fails`() {
        val own = failure("own.Clock\$1.run", *dispatch, *loop)
        val other = failure("com.android.systemui.Clock.run", *dispatch, *loop)
        val next = ArrayDeque(listOf(own, own, other))
        val noted = ArrayList<Throwable>()
        val ended = ArrayList<Throwable>()
        PostGuard({ _, thrown -> ended += thrown }, isOwn, { thrown, _ -> noted.add(thrown) }, { throw next.removeFirst() })
            .uncaughtException(Thread.currentThread(), own)
        assertEquals(3, noted.size)
        assertSame(other, ended.single())
    }

    @Test
    fun `it ends the app when it must not go on`() {
        val own = failure("own.Clock\$1.run", *dispatch, *loop)
        for (mayGoOn in listOf<(Throwable, Array<StackTraceElement>) -> Boolean>({ _, _ -> false }, { _, _ -> error("broken itself") })) {
            val ended = ArrayList<Throwable>()
            PostGuard({ _, thrown -> ended += thrown }, isOwn, mayGoOn, { error("not reached") }).uncaughtException(Thread.currentThread(), own)
            assertSame(own, ended.single())
        }
    }
}
