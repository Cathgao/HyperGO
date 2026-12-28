package com.eggfine.hypergo.ui.tribute

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import com.eggfine.hypergo.alive.AliveCatalog
import com.eggfine.hypergo.alive.AliveScene
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.PriorityQueue
import kotlin.coroutines.CoroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Runs coroutines without waiting: time jumps to whatever comes next. */
@OptIn(InternalCoroutinesApi::class)
private class Hurry : CoroutineDispatcher(), Delay {
    private class Job(val at: Long, val order: Long, val run: Runnable) { var off = false }

    private val jobs = PriorityQueue<Job>(compareBy({ it.at }, { it.order }))
    private var order = 0L
    var now = 0L
        private set

    private fun add(after: Long, run: Runnable) = Job(now + after, order++, run).also { jobs += it }

    override fun dispatch(context: CoroutineContext, block: Runnable) { add(0, block) }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        add(timeMillis) { with(continuation) { resumeUndispatched(Unit) } }
    }
    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val job = add(timeMillis, block)
        return DisposableHandle { job.off = true }
    }

    fun run(until: Long, stop: () -> Boolean = { false }) {
        // What was changed from outside, as by a finger.
        Snapshot.sendApplyNotifications()
        while (!stop()) {
            val next = jobs.peek()?.takeIf { it.at <= until } ?: return
            jobs.poll()
            now = next.at
            if (!next.off) next.run.run()
            // Compose tells its readers about changes with every frame.
            Snapshot.sendApplyNotifications()
        }
    }

    val frames = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            kotlinx.coroutines.delay(16)
            return onFrame(now * 1_000_000)
        }
    }

    fun scope() = CoroutineScope(this + frames + SupervisorJob())
}

class AgesTest {
    private val sizes = listOf(360f to 640f, 375f to 817f, 411f to 914f, 430f to 760f, 320f to 720f)

    private class Set(val w: Float, val h: Float, ask: Ask) {
        val time = Hurry()
        val scope = time.scope()
        val scenes = ArrayList<AliveScene>()
        val feels = ArrayList<Feel>()
        val tones = ArrayList<Tone>()
        val trick = ask.make(Craft(w, h, scope, emptyMap(), emptyMap(), AGES.first { ask in it.asks }.era, { scenes += it }, { feels += it }, { tones += it }))
        fun drag(points: List<Offset>, slow: Long = 0) {
            trick.down(points[0].x, points[0].y)
            time.run(time.now + 40 + slow)
            for (i in 1 until points.size) for (n in 1..8) {
                val p = points[i - 1] + (points[i] - points[i - 1]) * (n / 8f)
                trick.move(p.x, p.y)
                time.run(time.now + 16)
            }
            trick.up(points.last().x, points.last().y)
        }
        fun done(within: Long = 4000): Boolean { time.run(time.now + within) { trick.done }; return trick.done.also { scope.cancel() } }
    }

    @Test
    fun blueFingerFinishesEveryFeatureOnEveryScreen() {
        for ((w, h) in sizes) for (ask in Ask.entries) {
            val set = Set(w, h, ask)
            var shown = false
            val hand = Hand { set.trick }
            set.scope.launch { set.trick.show(hand); shown = true }
            set.time.run(12_000) { shown }
            assertTrue("$ask on $w x $h does not end", shown)
            val took = set.time.now
            assertTrue("$ask on $w x $h is not done after its show", set.done())
            assertTrue("$ask takes $took ms", took in 300..5200)
            assertTrue("$ask never answers the finger", set.feels.contains(Feel.DONE))
        }
    }

    @Test
    fun nothingIsDoneBeforeAFingerComes() {
        for (ask in Ask.entries) {
            val set = Set(375f, 817f, ask)
            assertFalse("$ask", set.done(8000))
        }
    }

    @Test
    fun userCanDoItInTheirOwnWay() {
        // From the dot, but only a little: the phone stays locked.
        Set(375f, 817f, Ask.UNLOCK).run { drag(listOf(Offset(187f, 770f), Offset(187f, 720f))); assertFalse(done()) }
        Set(375f, 817f, Ask.UNLOCK).run { drag(listOf(Offset(200f, 760f), Offset(260f, 500f))); assertTrue(done()); assertEquals(listOf(AliveScene.UNLOCKED), scenes) }
        // From somewhere else nothing happens.
        Set(375f, 817f, Ask.UNLOCK).run { drag(listOf(Offset(187f, 400f), Offset(187f, 100f))); assertFalse(done()) }
        Set(375f, 817f, Ask.CORNER).run { drag(listOf(Offset(100f, 800f), Offset(100f, 500f))); assertFalse(done()) }
        Set(375f, 817f, Ask.CORNER).run { drag(listOf(Offset(360f, 800f), Offset(300f, 560f), Offset(187f, 300f))); assertFalse("let go beside the apps", done()) }
        // A light touch only goes back, a press goes home.
        Set(375f, 817f, Ask.M_BACK).run { drag(listOf(Offset(187f, 773f))); assertFalse(done()) }
        Set(375f, 817f, Ask.M_BACK).run { drag(listOf(Offset(187f, 773f)), slow = 500); assertTrue(done()) }
    }

    @Test
    fun twoFingersZoomAndOneFindsTheMenu() {
        Set(375f, 817f, Ask.PINCH).run { trick.down(150f, 400f); trick.pinch(1.1f); trick.release(); assertFalse("hardly larger", done()) }
        Set(375f, 817f, Ask.PINCH).run { trick.down(150f, 400f); trick.pinch(3f); trick.release(); assertTrue(done()) }
        // Held too shortly there is no menu, and nothing opens.
        Set(375f, 817f, Ask.PRESS).run { drag(listOf(Offset(140f, 360f))); assertFalse(done()) }
        // The menu stays when the finger leaves, and a tap chooses.
        Set(375f, 817f, Ask.PRESS).run {
            trick.down(140f, 360f); time.run(time.now + 800); trick.up(140f, 360f); time.run(time.now + 300)
            assertFalse(trick.done)
            drag(listOf(Offset(150f, 440f)))
            assertTrue(done())
        }
    }

    @Test
    fun knowsTheLetterC() {
        fun arc(from: Double, sweep: Double) = List(30) { val a = (from + sweep * it / 29) * PI; Offset(180f + 70f * cos(a).toFloat(), 400f + 80f * sin(a).toFloat()) }
        assertTrue(isC(arc(-.25, -1.5)))
        assertFalse("the wrong way round", isC(arc(.25, 1.5)))
        assertFalse("a stroke down", isC(List(30) { Offset(180f, 300f + it * 6f) }))
        assertFalse("too small", isC(arc(-.25, -1.5).map { Offset(180f + (it.x - 180f) * .2f, 400f + (it.y - 400f) * .2f) }))
        assertFalse(isC(emptyList()))
    }

    @Test
    fun everyFeatureHasItsPlace() {
        assertEquals(Ask.entries.toList(), AGES.flatMap { it.asks.toList() })
        assertEquals(AGES.map { it.year }.sorted(), AGES.map { it.year })
        assertEquals(12, AGES.size)
        assertEquals(24, DRAWN.toSet().size)
    }

    @Test
    fun nothingComesBeforeItsTime() {
        for (age in AGES) {
            // Alive came with Flyme 8, in 2019. Before that the phones had pictures that stood still.
            assertEquals(age.name, age.year >= 2019, age.wallpaper != null)
            assertEquals(age.name, age.year < 2019, age.era.lock != null)
            // One shape for all icons came with Flyme 9, and those icons are the bundled ones.
            assertEquals(age.name, age.year < 2021, age.era.number > 0)
            if (age.year < 2021) assertEquals("Flyme ${age.era.number}", age.name)
            assertEquals(age.name, age.year < 2021, age.era.desk.values.none { it.startsWith("com.") })
        }
        val alive = AGES.mapNotNull { it.wallpaper }
        assertEquals(alive.size, alive.toSet().size)
        for (id in alive) {
            assertEquals(id, AliveCatalog.find(id).id)
            assertNull("has to be fetched first", AliveCatalog.find(id).pack)
        }
        val before = AGES.filter { it.wallpaper == null }.map { it.era }
        assertEquals("every generation has its own look", before.size, before.toSet().size)
        assertEquals(before.size, before.map { it.lock }.toSet().size)
        // What lies on a home screen can be drawn.
        File("src/main/res/raw/flyme_age_icons.zip").inputStream().use(AgeIcons::load)
        for (era in AGES.map { it.era }.toSet()) if (era.number > 0) for (name in era.desk.values)
            assertTrue("${era.number}/$name", AgeIcons.has("${era.number}/$name") || name == "calendar" && AgeIcons.has("${era.number}/page"))
        for (era in AGES.map { it.era }.toSet()) assertTrue("room for the icons", era.desk.keys.all { it >= 20 || it < era.rows * 4 })
    }

    @Test
    fun storyRunsFromTheDotToTheDot() {
        val seen = generateSequence<Cue>(Cue.Dot) { it.next().takeIf { next -> next != Cue.Rest } }.toList()
        assertEquals(Cue.Open(0), seen[1])
        assertEquals(AGES.size, seen.count { it is Cue.Open })
        assertEquals(Ask.entries.size, seen.count { it is Cue.Try })
        assertEquals(Cue.Back, seen.last())
        assertEquals(Cue.Open(0), Cue.Rest.next())
        assertEquals(Cue.Try(1, 0), Cue.Try(1, 1).previous())
        assertEquals(Cue.Open(0), Cue.Try(1, 0).previous())
        assertEquals(Cue.Open(0), Cue.Open(0).previous())
    }

    @Test
    fun indexFindsTheGenerationUnderTheFinger() {
        for (i in AGES.indices) assertEquals(i, ageAt(400f + (i + .5f - 6) * 30f, 400f, 30f))
        assertEquals(0, ageAt(-50f, 400f, 30f))
        assertEquals(11, ageAt(900f, 400f, 30f))
    }

    private class Dark : Backdrop {
        val ages = ArrayList<Age>()
        override fun scene(scene: AliveScene, animate: Boolean) = Unit
        override suspend fun change(age: Age) { ages += age; delay(80) }
    }

    @Test
    fun playsByItselfToTheEnd() {
        val time = Hurry()
        val scope = time.scope()
        val back = Dark()
        val heard = ArrayList<Tone>()
        val show = AgeShow(scope, back, { heard += it }) { }
        val seen = ArrayList<Cue>()
        scope.launch { show.run() }
        time.run(400_000) { if (seen.lastOrNull() != show.cue) seen += show.cue; show.cue == Cue.Rest && show.last.value == 1f }
        assertEquals(Cue.Rest, seen.last())
        assertEquals(Ask.entries.size, seen.count { it is Cue.Try })
        assertEquals(AGES, back.ages)
        assertEquals(AGES.map { it.tone } + Tone.PIANO, heard.filter { it.ring })
        assertEquals("one step of the wheel for each number", 11, heard.count { it == Tone.WHEEL })
        assertTrue(heard.contains(Tone.UNLOCK) && heard.contains(Tone.HOLD) && heard.contains(Tone.TOUCH))
        assertTrue("takes ${time.now} ms", time.now in 90_000..260_000)
        assertEquals(1f, show.dot.value, 0f)
        assertEquals(0f, show.phone.value, 0f)
        assertEquals(0f, show.mark.value, 0f)
        scope.cancel()
    }

    @Test
    fun jumpsAndTouchesNeverLeaveItStuck() {
        val time = Hurry()
        val scope = time.scope()
        val show = AgeShow(scope, Dark(), { }) { }
        scope.launch { show.run() }
        val random = java.util.Random(7)
        repeat(300) {
            time.run(time.now + random.nextInt(1800))
            when (random.nextInt(5)) {
                0 -> if (show.phone.value > .5f) show.go(Cue.Open(random.nextInt(12)))
                1 -> show.next()
                2 -> show.previous()
                else -> if (show.down(random.nextInt(375).toFloat(), random.nextInt(817).toFloat())) {
                    time.run(time.now + 60)
                    show.move(random.nextInt(375).toFloat(), random.nextInt(817).toFloat())
                    time.run(time.now + random.nextInt(500))
                    show.up(random.nextInt(375).toFloat(), random.nextInt(817).toFloat())
                }
            }
        }
        // Whatever happened, the picture is whole again a moment later.
        show.go(Cue.Open(4))
        time.run(time.now + 6000) { show.cue is Cue.Try && show.content.value == 1f }
        assertEquals(Cue.Try(4, 0), show.cue)
        time.run(time.now + 1000)
        assertEquals(1f, show.phone.value, 0f)
        assertEquals(0f, show.veil.value, 0f)
        assertEquals(0f, show.mark.value, 0f)
        assertEquals(0f, show.flow.value, 0f)
        assertEquals(0f, show.dot.value, 0f)
        assertEquals(0f, show.last.value, 0f)
        scope.cancel()
    }

    /** As the settings of phones of that time name it, from Flyme 2 on. */
    @Test
    fun everyGenerationRingsAsItsPhonesDid() {
        val rings = AGES.associate { it.name.removePrefix("Flyme ") to it.tone }
        assertEquals(Tone.CRYSTAL, rings["1"])
        for (n in 2..4) assertEquals(Tone.DREAM, rings["$n"])
        for (n in 5..7) assertEquals(Tone.FLYME, rings["$n"])
        assertEquals(Tone.AWAITED, rings["8"])
        assertEquals(Tone.PIANO, rings["10"])
        assertEquals(Tone.PASSION, rings["AIOS 2"])
        assertTrue(AGES.all { it.tone.ring })
        assertEquals("every sound is another file", Tone.entries.size, Tone.entries.map { it.file }.toSet().size)
        for (tone in Tone.entries) assertTrue("$tone", tone.level in .2f..1f)
    }

    /** Plays on through generations that share a ringtone, and starts over only when another one comes. */
    @Test
    fun theSameRingtoneGoesOn() {
        val log = ArrayList<String>()
        val rings = Rings { tone ->
            object : Ring {
                override fun play() { log += "play $tone" }
                override fun pause() { log += "pause $tone" }
                override fun end() { log += "end $tone" }
            }
        }
        AGES.forEach { rings.play(it.tone) }
        assertEquals(listOf("play CRYSTAL", "end CRYSTAL", "play DREAM", "end DREAM", "play FLYME", "end FLYME", "play AWAITED", "end AWAITED", "play PIANO", "end PIANO", "play PASSION"), log)
        log.clear()
        rings.pause(); rings.pause(); rings.resume(); rings.resume(); rings.play(Tone.PASSION)
        assertEquals(listOf("pause PASSION", "play PASSION"), log)
        log.clear()
        // Another number while a call has the word: it is heard afterwards.
        rings.pause(); rings.play(Tone.DREAM); rings.resume(); rings.end(); rings.end()
        assertEquals(listOf("pause PASSION", "end PASSION", "play DREAM", "end DREAM"), log)
        // Closed and opened again.
        log.clear(); rings.play(Tone.DREAM)
        assertEquals(listOf("play DREAM"), log)
    }

    /** Whoever picks a number hears it, whichever it is and wherever they come from. */
    @Test
    fun pickedNumbersAreHeard() {
        val time = Hurry()
        val scope = time.scope()
        val heard = ArrayList<Tone>()
        val show = AgeShow(scope, Dark(), { heard += it }) { }
        scope.launch { show.run() }
        time.run(20_000) { show.cue is Cue.Try && show.phone.value == 1f }
        for (i in listOf(6, 2, 11, 0, 6)) {
            heard.clear()
            show.go(Cue.Open(i))
            time.run(time.now + 2500)
            assertTrue("$i: $heard", AGES[i].tone in heard)
        }
        scope.cancel()
    }
}
