package com.eggfine.hypergo.alive

import com.eggfine.hypergo.alive.AliveSchedule.Mode
import com.eggfine.hypergo.alive.AliveSchedule.Part
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AliveScheduleTest {
    private val day = LocalDate.of(2027, 3, 1)
    private fun at(hour: Int, minute: Int = 0, days: Long = 0) = LocalDateTime.of(day.plusDays(days), LocalTime.of(hour, minute))
    private val all: (String) -> Boolean = { true }

    @Test fun nothingIsDueWhileItIsOff() {
        assertNull(AliveSchedule(list = listOf("a")).due(at(12), all))
        assertNull(AliveSchedule(list = listOf("a")).next(at(12)))
        assertNull(AliveSchedule(Mode.DAILY).due(at(12), all))
        assertNull(AliveSchedule(Mode.TIMES).next(at(12)))
    }

    @Test fun everyDayHasItsTurn() {
        val daily = AliveSchedule(Mode.DAILY, listOf("a", "b", "c"))
        val shown = (0L until 6).map { daily.due(at(12, days = it), all)!! }
        assertEquals(shown.take(3).map { it.wallpaper }, shown.drop(3).map { it.wallpaper })
        assertEquals(setOf("a", "b", "c"), shown.map { it.wallpaper }.toSet())
        assertEquals(6, shown.map { it.turn }.toSet().size)
        // The same all day long.
        assertEquals(daily.due(at(0), all), daily.due(at(23, 59), all))
    }

    @Test fun theDayBeginsWhenTheUserSaysSo() {
        val daily = AliveSchedule(Mode.DAILY, listOf("a", "b", "c"), LocalTime.of(7, 30))
        assertEquals(daily.due(at(12, days = -1), all), daily.due(at(7, 29), all))
        assertNotEquals(daily.due(at(7, 29), all), daily.due(at(7, 30), all))
        assertEquals(at(7, 30), daily.next(at(7, 29)))
        assertEquals(at(7, 30, days = 1), daily.next(at(7, 30)))
    }

    @Test fun mixedTurnsNeverRepeatTooSoon() {
        for (count in 1..9) {
            val list = (1..count).map { "w$it" }
            val daily = AliveSchedule(Mode.DAILY, list, shuffled = true)
            val shown = (0L until 400).map { daily.due(at(12, days = it), all)!!.wallpaper }
            if (count > 1) shown.zipWithNext { one, next -> assertNotEquals("$count", one, next) }
            assertEquals(list.toSet(), shown.take(2 * count).toSet())
            for (wallpaper in list) assertTrue("$count", shown.count { it == wallpaper } in 400 / count - 3..400 / count + 3)
        }
    }

    @Test fun aChangedPlanLeavesAloneWhatWasChosenByHand() {
        val now = at(12)
        val daily = AliveSchedule(Mode.DAILY, listOf("a", "b", "c"))
        val done = daily.due(now, all)!!.turn
        assertEquals(done, daily.copy(list = daily.list + "d").turnAfter(daily, done, now, all))
        assertEquals(done, daily.copy(shuffled = true).turnAfter(daily, done, now, all))
        // Not yet done, or another way to change.
        assertNull(daily.turnAfter(daily, "", now, all))
        assertNull(AliveSchedule(Mode.TIMES, times = AliveSchedule.FIRST_TIMES).turnAfter(daily, done, now, all))
        val times = AliveSchedule(Mode.TIMES, times = listOf(Part(LocalTime.of(6, 0), "a"), Part(LocalTime.of(21, 0), "b")))
        val turn = times.due(now, all)!!.turn
        assertEquals(turn, times.copy(times = times.times + Part(LocalTime.of(23, 0), "c")).turnAfter(times, turn, now, all))
        val earlier = times.copy(times = listOf(Part(LocalTime.of(5, 0), "a"), Part(LocalTime.of(21, 0), "b")))
        assertEquals(earlier.due(now, all)!!.turn, earlier.turnAfter(times, turn, now, all))
        // The part of the day that it is now gets another one, so that one is wanted now.
        assertNull(times.copy(times = listOf(Part(LocalTime.of(6, 0), "x"), Part(LocalTime.of(21, 0), "b"))).turnAfter(times, turn, now, all))
    }

    @Test fun theLastPartLastsOverMidnight() {
        val times = AliveSchedule(Mode.TIMES, times = listOf(Part(LocalTime.of(6, 0), "morning"), Part(LocalTime.of(21, 0), "night")))
        assertEquals("night", times.due(at(5, 59), all)!!.wallpaper)
        assertEquals("morning", times.due(at(6), all)!!.wallpaper)
        assertEquals("night", times.due(at(21), all)!!.wallpaper)
        // It is one and the same turn before and after midnight.
        assertEquals(times.due(at(23), all), times.due(at(2, days = 1), all))
        assertNotEquals(times.due(at(23), all)!!.turn, times.due(at(23, days = 1), all)!!.turn)
        assertEquals(at(21), times.next(at(6)))
        assertEquals(at(6, days = 1), times.next(at(21)))
    }

    @Test fun whatCannotBeShownIsPassedOver() {
        val daily = AliveSchedule(Mode.DAILY, listOf("gone", "here"))
        for (n in 0L..5) assertEquals("here", daily.due(at(12, days = n)) { it == "here" }!!.wallpaper)
        val times = AliveSchedule(Mode.TIMES, times = listOf(Part(LocalTime.of(6, 0), "here"), Part(LocalTime.of(12, 0), "gone")))
        assertEquals("here", times.due(at(15)) { it == "here" }!!.wallpaper)
        assertNull(daily.due(at(12)) { false })
    }

    @Test fun partsAreStoredAndDamagedOnesLeftOut() {
        assertEquals(AliveSchedule.FIRST_TIMES, AliveSchedule.partsOf(AliveSchedule.textOf(AliveSchedule.FIRST_TIMES)))
        assertEquals(listOf(Part(LocalTime.of(1, 0), "b"), Part(LocalTime.of(2, 0), "a")), AliveSchedule.partsOf("120 a;60 b;60 c;1440 d;-1 e;x f;70;80 A/../b;;"))
        assertEquals(emptyList<Part>(), AliveSchedule.partsOf(""))
        assertEquals(LocalTime.of(23, 59), AliveSchedule.timeOf(99999))
    }

    @Test fun theFirstChoiceExists() {
        val ids = AliveCatalog.all.map { it.id }
        assertTrue(ids.containsAll(AliveSchedule.FIRST_LIST + AliveSchedule.FIRST_TIMES.map { it.wallpaper }))
        // Nothing of it has to be fetched.
        for (id in AliveSchedule.FIRST_LIST + AliveSchedule.FIRST_TIMES.map { it.wallpaper }) assertNull(AliveCatalog.find(id).pack)
    }

    // Passing a design on

    @Test fun photosAndFontsStayOnThePhone() {
        val photo = AliveDesign("own_1", "a", "photo_1", numbers = mapOf("light.keyguard" to .123456f), texts = mapOf(PhotoSetup.PHOTO to "0123456789ab", PhotoSetup.HOME_PHOTO to "ba9876543210"))
        assertTrue(photo.hasFiles)
        assertTrue(photo.forOthers().texts.isEmpty())
        assertEquals(.123f, photo.forOthers().numbers.getValue("light.keyguard"), 0f)
        val words = AliveDesign("own_1", "a", "word_1", texts = mapOf(WordSetup.TEXT to "你好", WordSetup.FONT to "0123456789ab", WordSetup.FONT_NAME to "Mine"))
        assertTrue(words.hasFiles)
        assertEquals(mapOf(WordSetup.TEXT to "你好"), words.forOthers().texts)
        val plain = words.copy(texts = mapOf(WordSetup.TEXT to "你好", WordSetup.FONT to "serif"))
        assertFalse(plain.hasFiles)
        assertEquals(plain.texts, plain.forOthers().texts)
    }

    @Test fun whatIsPassedOnCanBeReadAgain() {
        for (base in AliveKnobs.SERIES.map { AliveCatalog.of(it).first() }) {
            val design = AliveDesign("own_abc", "Name", base.id).forOthers()
            assertEquals(design, AliveDesignText.readOne(AliveDesignText.write(design)))
        }
    }

    @Test fun onlyWordsWithTheOriginalStrokesNeedThePack() {
        fun pack(font: String?) = AliveDesign("own_1", "a", "word_1", texts = if (font == null) emptyMap() else mapOf(WordSetup.FONT to font)).wallpaper().pack
        assertEquals(AlivePack.STROKES, AliveCatalog.find("word_1").pack)
        assertEquals(AlivePack.STROKES, pack(WordFont.ORIGINAL))
        assertNull(pack(null))
        assertNull(pack("serif"))
        assertNull(pack("0123456789ab"))
    }
}
