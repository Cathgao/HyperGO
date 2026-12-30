package com.eggfine.hypergo.ring

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingScoreTest {
    private fun taps(vararg at: Int, length: Int = 10_000) = RingScore("x", length, at.map { RingEvent(it, 100, 50) })

    @Test
    fun readsWhatThePackHolds() {
        val scores = RingScore.parse("#01_Piano 12650\n10 100 54\n821 48 65 155 0,0,0 2,100,0 155,0,-39\n#14_Tumbler 5000\n#ring_phone 3000\n0 100 50\n")
        assertEquals(listOf("01_Piano", "14_Tumbler", "ring_phone"), scores.keys.toList())
        val piano = scores.getValue("01_Piano")
        assertEquals(12650, piano.length)
        assertEquals(listOf(10 to 35, 821 to 976), piano.events.map { it.at to it.end })
        assertEquals(-39, piano.events[1].curve.last().pitch)
        assertTrue(scores.getValue("14_Tumbler").events.isEmpty())
    }

    @Test
    fun leavesOutWhatTheMotorWouldRefuse() {
        val lines = listOf("x 1 2", "5 101 50", "5 50", "-1 50 50", "5 50 50 6000 0,0,0 6000,0,0", "5 50 50 100 0,0,0 99,0,0", "5 50 50 100 3,0,0 100,0,0", "5 50 50 100 0,0 100,0,0")
        assertTrue(RingScore.parse("#a 100\n" + lines.joinToString("\n")).getValue("a").events.isEmpty())
        assertTrue(RingScore.parse("5 50 50\n#b\n5 50 50").isEmpty())
    }

    @Test
    fun knowsTheFilesOfFlyme() {
        assertEquals("01_Piano", RingScore.nameOf("01_Piano.ogg"))
        assertEquals("001_Coming_call", RingScore.nameOf("001_Coming_call.ogg"))
        assertEquals("01_Piano", RingScore.nameOf("01_Piano (2).ogg"))
        assertNull(RingScore.nameOf("Piano.ogg"))
        // One of the user that only looks like it.
        assertNull(RingScore.nameOf("01_Intro.ogg"))
        assertEquals(43, RingScore.NAMES.toSet().size)
        assertTrue(RingScore.NAMES.all { RingScore.nameOf("$it.ogg") == it })
        assertNull(RingScore.nameOf("01_Piano.mp3"))
    }

    @Test
    fun soundsOfNotificationsAreOfTheirOwn() {
        assertEquals(32, RingScore.TONES.toSet().size)
        assertTrue(RingScore.TONES.all { RingScore.nameOf("$it.ogg", RingScore.TONES) == it && RingScore.nameOf("$it.ogg") == null })
        assertEquals("11_Drop", RingScore.nameOf("11_Drop (1).ogg", RingScore.TONES))
        assertNull(RingScore.nameOf("01_Piano.ogg", RingScore.TONES))
    }

    @Test
    fun aQuieterSoundIsAWeakerTouch() {
        val score = RingScore.parse("#a 500\n10 100 54\n80 48 65 155 0,0,0 2,100,0 155,0,-39\n").getValue("a")
        assertEquals(listOf(50, 24), score.scaled(.5f).events.map { it.strength })
        assertEquals(score.events[1].curve, score.scaled(.5f).events[1].curve)
        assertTrue(score === score.scaled(1f))
    }

    /** System UI says twice when a sound begins: at once and then more exactly. */
    @Test
    fun theMotorWaitsForTheSound() {
        ToneClock.heard("a", zero = 160, now = 100)
        val heard = requireNotNull(ToneClock.await("a", since = 90, patience = 0))
        assertEquals(160, heard.zero)
        ToneClock.heard("a", zero = 151, now = 190)
        assertEquals("the same one is put right", 151, heard.zero)
        assertNull("another sound", ToneClock.await("b", since = 90, patience = 0))
        assertNull("one from before", ToneClock.await("a", since = 101, patience = 20))
        ToneClock.heard("a", zero = 2060, now = 2000)
        assertEquals("the next one does not move the last", 151, heard.zero)
        assertEquals(2060, requireNotNull(ToneClock.await("a", since = 1990, patience = 0)).zero)
        Thread { Thread.sleep(30); ToneClock.heard("c", zero = 3000, now = 3000) }.start()
        assertEquals(3000, requireNotNull(ToneClock.await("c", since = 2900, patience = 2000)).zero)
    }

    @Test
    fun cutsALongScoreWhereItPauses() {
        // Taps every 100 ms, with a pause after the tenth.
        val score = taps(*IntArray(24) { it * 100 + if (it >= 10) 500 else 0 })
        assertEquals(10, score.piece(0).size)
        assertEquals(14, score.piece(10).size)
        // Without any pause it takes as many as it may.
        assertEquals(RingScore.MOST, taps(*IntArray(60) { it * 50 }).piece(3).size)
    }

    /** Plays [score] with a clock that moves on by [late] more than it was asked to, and returns when each event is felt. */
    private fun play(score: RingScore, passes: Int = 1, begin: Int = 1, late: Int = 0): List<Int> {
        val cue = RingCue(score)
        val felt = ArrayList<Int>()
        var time = begin
        while (time < score.length * passes) {
            when (val step = cue.at(time % score.length)) {
                is RingCue.Step.Wait -> {
                    assertTrue(step.ms > 0)
                    time += step.ms + late
                }
                is RingCue.Step.Play -> {
                    assertTrue(step.events.size <= RingScore.MOST)
                    // The motor drops the rest of a piece for the next one.
                    val now = time + RingCue.LATENCY
                    felt.removeAll { it > now }
                    felt += step.events.map { now + (it.at - step.start).coerceAtLeast(0) }
                    time += 1
                }
            }
        }
        return felt
    }

    @Test
    fun everyEventComesInTime() {
        val at = IntArray(120) { 60 + it * 73 }
        assertEquals(at.toList(), play(taps(*at)))
        assertEquals(at.toList(), play(taps(*at), late = 6).map { t -> at.minBy { kotlin.math.abs(it - t) }.also { assertTrue(kotlin.math.abs(it - t) <= 25) } })
    }

    @Test
    fun startsOverWithTheRingtone() {
        val at = intArrayOf(100, 400, 2000)
        assertEquals(List(3) { pass -> at.map { it + pass * 3000 } }.flatten(), play(taps(*at, length = 3000), passes = 3))
    }

    @Test
    fun theFirstTouchMayBeALittleLate() {
        val felt = play(taps(0, 300, length = 1000), passes = 2)
        assertEquals(4, felt.size)
        assertTrue(felt[0] in 0..45 && felt[2] in 1000..1045)
        assertEquals(listOf(300, 1300), listOf(felt[1], felt[3]))
    }

    @Test
    fun leavesOutWhatIsOver() {
        // The ringtone is already at 500 ms.
        assertEquals(listOf(600, 900), play(taps(100, 300, 600, 900, length = 1000), begin = 500))
    }

    @Test
    fun repeatsWithoutAGap() {
        val twice = taps(0, 500, length = 3000).repeated(2)
        assertEquals(6000, twice.length)
        assertEquals(listOf(0, 500, 3000, 3500), twice.events.map { it.at })
    }

    @Test
    fun stepsForOtherMotors() {
        val hum = RingEvent(200, 50, 50, 40, listOf(RingPoint(0, 0, 0), RingPoint(40, 100, 0)))
        val (times, strengths) = RingSteps.of(listOf(RingEvent(100, 100, 50), hum), 50)
        assertArrayEquals(longArrayOf(50, 24, 76, 20, 20), times)
        assertArrayEquals(intArrayOf(0, 255, 0, 31, 95), strengths)
        // It is late, and whole all the same.
        assertArrayEquals(longArrayOf(24), RingSteps.of(listOf(RingEvent(30, 100, 50)), 50).first)
        // A tap ends where the next one begins.
        assertArrayEquals(longArrayOf(10, 24), RingSteps.of(listOf(RingEvent(0, 100, 50), RingEvent(10, 50, 50)), 0).first)
    }
}
