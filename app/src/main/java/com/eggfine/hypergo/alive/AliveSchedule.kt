package com.eggfine.hypergo.alive

import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

/** Which wallpaper is due when: another one each day, or one for each part of the day. */
internal data class AliveSchedule(
    val mode: Mode = Mode.OFF,
    /** For [Mode.DAILY], in the order in which they take turns. */
    val list: List<String> = emptyList(),
    val at: LocalTime = LocalTime.MIDNIGHT,
    /** Mixed, but each has its turn before one comes back. */
    val shuffled: Boolean = false,
    /** For [Mode.TIMES], sorted by the time at which they begin. */
    val times: List<Part> = emptyList()
) {
    enum class Mode { OFF, DAILY, TIMES }

    data class Part(val from: LocalTime, val wallpaper: String)

    /** [turn] is another one for every change, so that what the user chose in between stays until the next. */
    data class Due(val turn: String, val wallpaper: String)

    /** [here] tells which wallpapers can be shown. The others are passed over. */
    fun due(now: LocalDateTime, here: (String) -> Boolean): Due? = when (mode) {
        Mode.OFF -> null
        Mode.DAILY -> list.filter(here).takeIf { it.isNotEmpty() }?.let { all ->
            val day = dayOf(now)
            Due("d$day", all[turnOf(day, all.size)])
        }
        Mode.TIMES -> times.filter { here(it.wallpaper) }.takeIf { it.isNotEmpty() }?.let { all ->
            val part = all.lastOrNull { it.from <= now.toLocalTime() }
            // Before the first one it is still the last of the day before.
            val day = now.toLocalDate().toEpochDay() - if (part == null) 1 else 0
            (part ?: all.last()).let { Due("t$day.${it.from.toSecondOfDay() / 60}", it.wallpaper) }
        }
    }

    /** When something may be due again. */
    fun next(now: LocalDateTime): LocalDateTime? = when (mode) {
        Mode.OFF -> null
        Mode.DAILY -> listOf(at)
        Mode.TIMES -> times.map { it.from }
    }?.minOfOrNull { time -> now.toLocalDate().atTime(time).let { if (it > now) it else it.plusDays(1) } }

    /**
     * The turn that counts as done after the plan was changed from [before], where [done] was. What the user chose by
     * hand stays, unless the part of the day that it is now has got another wallpaper.
     */
    fun turnAfter(before: AliveSchedule, done: String, now: LocalDateTime, here: (String) -> Boolean): String? {
        if (mode != before.mode) return null
        val old = before.due(now, here)
        val new = due(now, here)
        if (old == null || new == null || done != old.turn) return null
        return new.turn.takeIf { new.wallpaper == old.wallpaper || mode == Mode.DAILY && it == old.turn }
    }

    private fun dayOf(now: LocalDateTime): Long = now.toLocalDate().toEpochDay() - if (now.toLocalTime() < at) 1 else 0

    private fun turnOf(day: Long, count: Int): Int {
        val place = day.mod(count)
        if (!shuffled || count < 3) return place
        val round = day.floorDiv(count.toLong())
        fun order(round: Long) = (0 until count).shuffled(Random(round * 7919 + count))
        val mine = order(round)
        // Not twice in a row where two rounds meet. The last one of a round stays, as the next round looks at it.
        return if (place > 1 || mine.first() != order(round - 1).last()) mine[place] else mine[1 - place]
    }

    companion object {
        const val MODE = "auto_mode"
        const val LIST = "auto_list"
        const val AT = "auto_at"
        const val SHUFFLED = "auto_shuffled"
        const val TIMES = "auto_times"
        const val TURN = "auto_turn"
        const val MAX_PARTS = 8

        private val ID = Regex("[a-z0-9_]{1,24}")

        fun of(settings: AliveSettings) = AliveSchedule(
            Mode.entries.getOrElse(settings.int(MODE)) { Mode.OFF },
            settings.text(LIST).split(' ').filter(ID::matches).distinct(),
            timeOf(settings.int(AT)),
            settings.int(SHUFFLED) == 1,
            partsOf(settings.text(TIMES))
        )

        fun timeOf(minutes: Int): LocalTime = LocalTime.ofSecondOfDay(minutes.coerceIn(0, 1439) * 60L)
        fun minutes(time: LocalTime): Int = time.hour * 60 + time.minute

        /** "360 flow_1;1080 cosmic_3" */
        fun partsOf(text: String): List<Part> = text.split(';').mapNotNull { part ->
            val (from, id) = part.split(' ').takeIf { it.size == 2 } ?: return@mapNotNull null
            val at = from.toIntOrNull()?.takeIf { it in 0..1439 } ?: return@mapNotNull null
            Part(timeOf(at), id).takeIf { ID.matches(id) }
        }.distinctBy { it.from }.sortedBy { it.from }.take(MAX_PARTS)

        fun textOf(parts: List<Part>): String = parts.joinToString(";") { "${minutes(it.from)} ${it.wallpaper}" }

        /** What to start with, so that turning it on already shows what it does. */
        val FIRST_LIST = listOf("flow_1", "cosmic_1", "ribbon_1", "bubble_1", "phoenix_3")
        val FIRST_TIMES = listOf(Part(LocalTime.of(6, 0), "ribbon_6"), Part(LocalTime.of(10, 0), "flow_2"), Part(LocalTime.of(17, 30), "flow_1"), Part(LocalTime.of(21, 0), "ribbon_5"))
    }
}
