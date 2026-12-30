package com.eggfine.hypergo.hook.core

/** A place on the grid of the control centre, counted in cells from the upper start corner. */
data class CcCell(val key: String, val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    fun meets(o: CcCell) = x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

data class CcSize(val w: Int, val h: Int)

/**
 * Where the cards of the control centre are. Only cards and tiles that are wider than one cell have a place here. The
 * other tiles fill what is left, in the order that HyperOS keeps, so its own edit mode goes on working.
 *
 * [hidden] cards are not shown. Whatever is neither placed nor hidden follows after the last row, as nothing may get lost.
 * [groups] says which tiles are in a card that holds several of them, in their order.
 */
data class CcLayout(val cells: List<CcCell>, val hidden: Set<String> = emptySet(), val groups: Map<String, List<String>> = emptyMap()) {
    operator fun get(key: String) = cells.firstOrNull { it.key == key }
    val rows get() = cells.maxOfOrNull { it.bottom } ?: 0

    fun encode(): String = buildString {
        append(VERSION)
        for (c in cells) append('\n').append(c.key).append(' ').append(c.x).append(' ').append(c.y).append(' ').append(c.w).append(' ').append(c.h)
        for (key in hidden) append("\n-").append(key)
        for ((key, specs) in groups) if (specs.isNotEmpty()) append("\n=").append(key).append(' ').append(specs.joinToString(" "))
    }

    /** The tiles that the group [key] has room for. More of them may be kept, for when it gets larger again. */
    fun shown(key: String): List<String> = this[key]?.let { groups[key].orEmpty().take(CcSlots.room(CcSize(it.w, it.h))) }.orEmpty()

    /** All tiles that are in a group, so that they need not be shown elsewhere as well. */
    fun grouped(): Set<String> = groups.keys.flatMapTo(linkedSetOf(), ::shown)

    /** Puts [specs] into the group [key]. Each tile is only in one place, so it leaves other groups, and its own card goes. */
    fun fill(key: String, specs: List<String>): CcLayout {
        val mine = specs.distinct().take(MAX_GROUP)
        val cards = mine.map { CARD + it }.filter { sizes(it).isNotEmpty() && it.removePrefix(CARD) in OWN_CARDS }
        return copy(
            cells = cells.filter { it.key !in cards && it.key.removePrefix(TILE) !in mine },
            hidden = hidden + cards,
            groups = groups.filterKeys { it != key }.mapValues { (_, others) -> others - mine.toSet() } + (key to mine)
        )
    }

    /** A name for another group, null when there are enough of them. */
    fun freeGroup(): String? = GROUPS.firstOrNull { this[it] == null }

    /**
     * Puts [key] there. One of the same size that is in the way changes places with it, everything else makes room
     * downwards. Rows that nobody needs afterwards are closed only where [tiles] do not fill them.
     */
    fun with(key: String, x: Int, y: Int, size: CcSize): CcLayout {
        val at = CcCell(key, x.coerceIn(0, COLUMNS - size.w), y.coerceIn(0, MAX_ROW), size.w, size.h)
        val old = this[key]
        val others = cells.filter { it.key != key }
        val met = others.filter { it.meets(at) }
        val only = met.singleOrNull()
        if (old != null && only != null && only.w == at.w && only.h == at.h && old.w == at.w && old.h == at.h) {
            return copy(cells = cells.map { when (it.key) { key -> it.copy(x = only.x, y = only.y); only.key -> it.copy(x = old.x, y = old.y); else -> it } })
        }
        val done = mutableListOf(at)
        for (c in others.sortedWith(compareBy({ it.y }, { it.x }))) {
            var moved = c
            while (true) {
                val wall = done.firstOrNull { it.meets(moved) } ?: break
                moved = moved.copy(y = wall.bottom)
            }
            done += moved
        }
        return copy(cells = done.filter { it.y <= MAX_ROW }.sortedWith(ORDER), hidden = hidden - key)
    }

    /** Adds [key] at the first place where it fits. */
    fun plus(key: String, size: CcSize): CcLayout {
        val at = firstFree(cells, size, 0)
        return copy(cells = (cells.filter { it.key != key } + CcCell(key, at.first, at.second, size.w, size.h)).sortedWith(ORDER), hidden = hidden - key)
    }

    /**
     * Takes [key] away. A card has to be hidden, or it would come back after the last row; a tile is just small again, and
     * so are those of a group.
     */
    fun minus(key: String) = copy(
        cells = cells.filter { it.key != key },
        hidden = if (key.startsWith(TILE) || key in GROUPS) hidden else hidden + key,
        groups = groups - key
    )

    /** Moves everything from [row] on up or down, for closing a gap or opening one. */
    fun shift(row: Int, by: Int) = copy(cells = cells.map { if (it.y >= row) it.copy(y = (it.y + by).coerceIn(0, MAX_ROW)) else it })

    companion object {
        const val COLUMNS = 4
        const val MAX_ROW = 30

        /** How round cards may be, in dp */
        val CORNERS = 12..36
        private const val VERSION = "1"
        private const val MAX_CELLS = 40
        private const val MAX_GROUP = 8

        const val MEDIA = "media"
        const val BRIGHTNESS = "brightness"
        const val VOLUME = "volume"
        const val HOME = "mihome"
        const val DEVICES = "devices"
        const val CARD = "card:"
        const val TILE = "tile:"
        /** Cards that HyperOS does not have. */
        const val RINGER = "hg:ringer"
        const val NETWORK = "hg:net"

        /** Cards with tiles of the user's choice in them */
        val GROUPS = List(6) { "hg:group${it + 1}" }

        /** HyperOS shows these as cards and has no small tiles for them. */
        private val OWN_CARDS = setOf("wifi", "cell")

        // Cards that only the control centre of Flyme has
        const val FLYME_MEDIA = "fly:media"
        const val FLYME_DND = "fly:dnd"
        const val FLYME_HUB = "fly:hub"

        private val ORDER = compareBy<CcCell>({ it.y }, { it.x })

        /** What a card can look like. The first size is the one that it starts with. */
        fun sizes(key: String): List<CcSize> = when {
            key == MEDIA -> listOf(CcSize(2, 2), CcSize(4, 1), CcSize(3, 2), CcSize(4, 2))
            key == BRIGHTNESS || key == VOLUME -> listOf(CcSize(1, 2), CcSize(1, 3), CcSize(2, 2))
            key == HOME -> listOf(CcSize(4, 1), CcSize(3, 1), CcSize(2, 1))
            key == DEVICES -> listOf(CcSize(4, 1))
            key == RINGER -> listOf(CcSize(2, 1), CcSize(3, 1), CcSize(4, 1))
            key == NETWORK -> listOf(CcSize(2, 2), CcSize(3, 2), CcSize(4, 2))
            key in GROUPS -> listOf(CcSize(2, 2), CcSize(2, 1), CcSize(3, 1), CcSize(4, 1), CcSize(4, 2))
            key.startsWith(CARD) -> listOf(CcSize(2, 1), CcSize(3, 1), CcSize(4, 1))
            key.startsWith(TILE) -> listOf(CcSize(2, 1), CcSize(3, 1), CcSize(4, 1), CcSize(2, 2))
            else -> emptyList()
        }

        /** `null` for nothing and for everything that cannot be shown: then the control centre stays as HyperOS made it. */
        fun parse(text: String?): CcLayout? {
            val lines = text?.lineSequence()?.map(String::trim)?.filter(String::isNotEmpty)?.toList().orEmpty()
            if (lines.firstOrNull() != VERSION) return null
            val cells = mutableListOf<CcCell>()
            val hidden = linkedSetOf<String>()
            val groups = linkedMapOf<String, List<String>>()
            for (line in lines.drop(1)) {
                if (line.startsWith("=")) {
                    val part = line.drop(1).split(' ').filter(String::isNotEmpty)
                    val taken = groups.values.flatten()
                    val key = part.firstOrNull() ?: continue
                    if (key in GROUPS && key !in groups) groups[key] = part.drop(1).distinct().filter { it !in taken }.take(MAX_GROUP)
                    continue
                }
                if (line.startsWith("-")) {
                    val key = line.drop(1)
                    if (sizes(key).isNotEmpty() && !key.startsWith(TILE) && key !in GROUPS) hidden += key
                    continue
                }
                val part = line.split(' ')
                if (part.size != 5 || cells.size == MAX_CELLS) continue
                val n = part.drop(1).map { it.toIntOrNull() ?: -1 }
                val cell = CcCell(part[0], n[0], n[1], n[2], n[3])
                if (CcSize(cell.w, cell.h) !in sizes(cell.key) || cell.x < 0 || cell.right > COLUMNS || cell.y !in 0..MAX_ROW) continue
                if (cells.any { it.key == cell.key || it.meets(cell) }) continue
                cells += cell
            }
            val keys = cells.mapTo(hashSetOf()) { it.key }
            hidden -= keys
            return if (cells.isEmpty()) null else CcLayout(cells.sortedWith(ORDER), hidden, groups.filter { it.key in keys && it.value.isNotEmpty() })
        }

        /** The first place at or below [from] where [size] meets none of [taken]. */
        fun firstFree(taken: List<CcCell>, size: CcSize, from: Int): Pair<Int, Int> {
            var y = from
            while (true) {
                for (x in 0..COLUMNS - size.w) if (taken.none { it.meets(CcCell("", x, y, size.w, size.h)) }) return x to y
                y++
            }
        }

        /** Like HyperOS arranges its cards. */
        val STOCK = CcLayout(listOf(
            CcCell(CARD + "wifi", 0, 0, 2, 1), CcCell(CARD + "cell", 2, 0, 2, 1),
            CcCell(MEDIA, 0, 1, 2, 2), CcCell(BRIGHTNESS, 2, 1, 1, 2), CcCell(VOLUME, 3, 1, 1, 2),
            CcCell(DEVICES, 0, 3, 4, 1), CcCell(HOME, 0, 4, 4, 1)
        ))

        /** The first page of Flyme 12.7. Below it follow the small tiles. */
        val FLYME = CcLayout(listOf(
            CcCell(NETWORK, 0, 0, 2, 2), CcCell(FLYME_MEDIA, 2, 0, 2, 2), CcCell(FLYME_DND, 0, 2, 2, 1),
            CcCell(BRIGHTNESS, 2, 2, 1, 2), CcCell(VOLUME, 3, 2, 1, 2), CcCell(FLYME_HUB, 0, 3, 2, 1)
        ), setOf(CARD + "wifi", CARD + "cell", MEDIA, HOME, DEVICES))

        /** The media card and the network beside each other, the ringer below, and tiles around them. */
        val MIXED = CcLayout(listOf(
            CcCell(MEDIA, 0, 0, 2, 2), CcCell(NETWORK, 2, 1, 2, 2), CcCell(RINGER, 0, 2, 2, 1),
            CcCell(BRIGHTNESS, 2, 3, 1, 2), CcCell(VOLUME, 3, 3, 1, 2), CcCell(TILE + "flashlight", 2, 5, 2, 1),
            CcCell(HOME, 0, 6, 4, 1), CcCell(DEVICES, 0, 7, 4, 1)
        ), setOf(CARD + "wifi", CARD + "cell"))

        private const val MILINK = "custom(com.milink.service/com.milink.ui.service.MiLinkTileService)"

        /** The switches for connections in one card, and two narrow cards with three switches each beside it. */
        val SWITCHES = CcLayout(listOf(
            CcCell(GROUPS[0], 0, 0, 2, 2), CcCell(GROUPS[1], 2, 0, 2, 1), CcCell(GROUPS[2], 2, 1, 2, 1),
            CcCell(MEDIA, 0, 2, 2, 2), CcCell(BRIGHTNESS, 2, 2, 1, 2), CcCell(VOLUME, 3, 2, 1, 2),
            CcCell(HOME, 0, 4, 4, 1), CcCell(DEVICES, 0, 5, 4, 1)
        ), setOf(CARD + "wifi", CARD + "cell"), linkedMapOf(
            GROUPS[0] to listOf("airplane", "cell", "wifi", "bt", MILINK, "gps", "nfc"),
            GROUPS[1] to listOf("rotation", "night", "autobrightness"),
            GROUPS[2] to listOf("quietmode", "mute", "vibrate")
        ))

        /** Two large cards with switches, beside the media card and the sliders. */
        val BLOCKS = CcLayout(listOf(
            CcCell(GROUPS[0], 0, 0, 2, 2), CcCell(MEDIA, 2, 0, 2, 2),
            CcCell(GROUPS[1], 0, 2, 2, 2), CcCell(BRIGHTNESS, 2, 2, 1, 2), CcCell(VOLUME, 3, 2, 1, 2),
            CcCell(DEVICES, 0, 4, 4, 1), CcCell(HOME, 0, 5, 4, 1)
        ), setOf(CARD + "wifi", CARD + "cell"), linkedMapOf(
            GROUPS[0] to listOf("wifi", "cell", "bt", "quietmode", MILINK, "airplane", "gps"),
            GROUPS[1] to listOf("night", "autobrightness", "nfc", "rotation")
        ))
    }
}
