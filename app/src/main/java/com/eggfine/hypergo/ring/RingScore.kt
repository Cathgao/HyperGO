package com.eggfine.hypergo.ring

/** One point of a curve: [at] in ms from the start of its event, [strength] in percent of it, [pitch] added to it. */
class RingPoint(val at: Int, val strength: Int, val pitch: Int)

/** A tap, or with a [length] a hum that follows its [curve]. [at] is in ms from the start of the ringtone, the rest goes from 0 to 100. */
class RingEvent(val at: Int, val strength: Int, val pitch: Int, val length: Int = 0, val curve: List<RingPoint> = emptyList()) {
    /** A tap takes the motor this long. */
    val end get() = at + if (length > 0) length else TAP

    private companion object {
        const val TAP = 25
    }
}

/**
 * How the motor accompanies a ringtone of [length] ms. Flyme has one for each of its own, written by hand.
 * They come with the ringtones as text: a line `#name length`, then a line for each event.
 */
class RingScore(val name: String, val length: Int, val events: List<RingEvent>) {
    /**
     * The events from [first] on that go to the motor in one piece. It takes no more than [MOST] of them,
     * so a longer score is cut where it pauses the longest.
     */
    fun piece(first: Int): List<RingEvent> {
        if (events.size - first <= MOST) return events.subList(first, events.size)
        var cut = first + MOST
        var widest = Int.MIN_VALUE
        var end = events[first].end
        for (i in first + 1..first + MOST) {
            val pause = events[i].at - end
            // Of equal pauses the later one, and never a crumb.
            if (i >= first + LEAST && pause >= widest) {
                widest = pause
                cut = i
            }
            end = maxOf(end, events[i].end)
        }
        return events.subList(first, cut)
    }

    /** The same over and over, [times] in a row. */
    fun repeated(times: Int) = RingScore(name, length * times, List(times) { i ->
        events.map { RingEvent(it.at + i * length, it.strength, it.pitch, it.length, it.curve) }
    }.flatten())

    /** The same, but weaker by [scale]. */
    fun scaled(scale: Float) = if (scale >= 1f) this else RingScore(name, length, events.map { RingEvent(it.at, (it.strength * scale).toInt().coerceIn(0, 100), it.pitch, it.length, it.curve) })

    companion object {
        const val MOST = 16
        private const val LEAST = 6

        /** The rhythm that Flyme gives to ringtones of others, and how often it does. */
        const val DEFAULT = "ring_phone"
        const val DEFAULT_EVERY = 3000

        /** The name in Flyme of a sound file, also after a copy of it was numbered. Null when it is none of [names]. */
        fun nameOf(file: String, names: List<String> = NAMES): String? = FILE.matchEntire(file)?.groupValues?.get(1)?.takeIf { it in names }

        /** As in `system_ringtone_value_list` of Flyme 12. */
        val NAMES = listOf(
            "001_Coming_call", "002_Flyme_lang", "00_Awaited", "01_Piano", "02_Digital", "03_Flyme", "04_Music_box", "05_Technology",
            "06_Guitar", "07_Marimba", "08_Mischief", "09_Crystal", "10_Progress", "11_The_kittens", "12_Morning_song", "13_Call_of_love",
            "14_Tumbler", "15_Journey_begins", "16_New_life", "17_Heartbeat", "18_East_Ville_memory", "19_Waltz", "20_The_cantor", "21_Passion",
            "22_Journey", "23_Game", "24_Rain_dance", "25_Twilight_dance", "26_Foredawn", "27_Home", "28_Blues", "29_Dash",
            "30_Machine", "31_Telephone", "32_Beeper", "33_After_school", "34_Mario", "35_Nighty_night", "36_Soaring", "37_Childhood",
            "38_Morning_run", "39_Sweetheart", "40_Curtain_call"
        )

        /** The sounds of notifications, in the same list. */
        val TONES = listOf(
            "001_Bell", "002_Celesta", "01_Triumph", "02_Reminder", "03_Doorbell", "04_Promotion", "05_Little_Crystal", "06_Arrival",
            "07_Cleverer", "08_Agile", "09_Red_Wine_Cork", "10_Tapping", "11_Drop", "12_Connect", "13_Spining", "14_Gift", "15_Blow",
            "16_Pure", "17_Beating", "18_Naughty", "19_Chocolate", "20_Code_Word", "21_Corner", "22_Empire", "23_Jump", "24_Laputa",
            "25_Meteor", "26_Ripples", "27_Shining", "28_Silent_Night", "29_The_North_Star", "30_The_time_tunne"
        )

        private val FILE = Regex("""(\d{2,3}_[A-Za-z_]+?)(?: ?\(\d+\))?\.ogg""")

        /** By name. A line that makes no sense is left out. */
        fun parse(text: String): Map<String, RingScore> {
            val scores = LinkedHashMap<String, RingScore>()
            var name = ""
            var length = 0
            val events = ArrayList<RingEvent>()
            fun close() {
                if (name.isNotEmpty() && length > 0) scores[name] = RingScore(name, length, events.sortedBy { it.at })
                events.clear()
            }
            for (line in text.lineSequence()) {
                if (line.startsWith('#')) {
                    close()
                    val head = line.substring(1).trim().split(' ')
                    name = head[0]
                    length = head.getOrNull(1)?.toIntOrNull() ?: 0
                } else {
                    event(line)?.let(events::add)
                }
            }
            close()
            return scores
        }

        private fun event(line: String): RingEvent? {
            val parts = line.trim().split(' ')
            val (at, strength, pitch) = numbers(parts.take(3))?.takeIf { it.size == 3 } ?: return null
            if (at < 0 || strength !in 0..100 || pitch !in 0..100) return null
            if (parts.size == 3) return RingEvent(at, strength, pitch)
            val length = parts[3].toIntOrNull()?.takeIf { it in 1..LONGEST } ?: return null
            val curve = parts.drop(4).map { point -> numbers(point.split(','))?.takeIf { it.size == 3 }?.let { RingPoint(it[0], it[1], it[2]) } ?: return null }
            // The motor wants a curve that goes from the start to the end.
            if (curve.size < 2 || curve.first().at != 0 || curve.last().at != length) return null
            return RingEvent(at, strength, pitch, length, curve)
        }

        private fun numbers(texts: List<String>): List<Int>? = texts.map { it.toIntOrNull() ?: return null }

        /** The motor takes no longer hum. */
        private const val LONGEST = 5000
    }
}

/**
 * Decides what goes to the motor and when, by the place where the ringtone really is. So both stay together,
 * however often the ringtone starts over, and nothing is left of a moment in which it was held up.
 */
class RingCue(private val score: RingScore, private val latency: Int = LATENCY) {
    sealed interface Step {
        /** Ask again after this many ms. */
        data class Wait(val ms: Int) : Step
        /** Give [events] to the motor now. Each comes [RingEvent.at] minus [start] ms later. */
        class Play(val events: List<RingEvent>, val start: Int) : Step
    }

    private var next = 0
    private var last = 0
    private var busy = 0

    /** With the ringtone at [position] ms. */
    fun at(position: Int): Step {
        if (position < last - JUMP) {
            next = 0
            busy = 0
        }
        last = position
        val soon = position + latency
        // Nobody feels that one is a little late, but one that is long over is left out.
        while (next < score.events.size && score.events[next].at < soon - LATE) next++
        // Near its end the ringtone may start over at any time.
        val event = score.events.getOrNull(next) ?: return Step.Wait((score.length - position).coerceIn(CLOSE, LOOK))
        val time = event.at - soon
        if (busy > position && time > 0) return Step.Wait(minOf(busy - position, time, LOOK))
        if (time > AHEAD) return Step.Wait(minOf(time - AHEAD, LOOK).coerceAtLeast(1))
        val piece = score.piece(next)
        next += piece.size
        busy = piece.maxOf { it.end }
        return Step.Play(piece, soon)
    }

    companion object {
        /** From the call to the first movement. Measured on a Xiaomi 17 Pro with its sensors. */
        const val LATENCY = 25
        /** A piece may wait this long in the motor, so a late wake-up here does no harm. */
        private const val AHEAD = 400
        private const val LATE = 45
        private const val LOOK = 200
        private const val CLOSE = 15
        private const val JUMP = 300
    }
}
