package com.eggfine.hypergo.hook.core

import org.json.JSONArray
import org.json.JSONObject

enum class RowZone(val code: String, val isLeft: Boolean, val isTop: Boolean) {
    TOP_LEFT("tl", isLeft = true, isTop = true),
    TOP_RIGHT("tr", isLeft = false, isTop = true),
    BOTTOM_LEFT("bl", isLeft = true, isTop = false),
    BOTTOM_RIGHT("br", isLeft = false, isTop = false);

    /** The zone in the same row on the other side. */
    val opposite: RowZone get() = entries.first { it.isTop == isTop && it.isLeft != isLeft }
}

/** Something that can be put into a zone of the two-row status bar. */
sealed interface RowItem {
    val key: String

    data object Clock : RowItem {
        override val key = "clock"
    }

    /** Notification icons; the system view that draws them only works on the left side. */
    data object Notifications : RowItem {
        override val key = "notif"
    }

    /** The system battery; the system view only works on the right side. */
    data object Battery : RowItem {
        override val key = "battery"
    }

    /** One status icon, or with [OTHERS] all that are not placed on their own. */
    data class Icon(val slot: String) : RowItem {
        override val key get() = "$PREFIX$slot"

        companion object {
            const val PREFIX = "icon:"
            const val OTHERS = "others"
        }
    }

    /** A custom text, see [DualRowLayout.texts]. */
    data class Text(val id: String) : RowItem {
        override val key get() = "$PREFIX$id"

        companion object {
            const val PREFIX = "text:"
        }
    }

    /** Whether the item can be on that side of the status bar. */
    fun fits(zone: RowZone): Boolean = when (this) {
        Notifications -> zone.isLeft
        Battery -> !zone.isLeft
        else -> true
    }

    companion object {
        val ICON_SLOTS = listOf("network_speed", "bluetooth", "wifi", "mobile", Icon.OTHERS)

        /**
         * Items that always exist; only texts can be added and removed. Lazy, because this runs as part of
         * creating the first of these objects, when they are still `null`.
         */
        val FIXED: List<RowItem> by lazy { listOf(Clock, Notifications) + ICON_SLOTS.map { Icon(it) } + Battery }

        fun parse(key: String): RowItem? = when {
            key == Clock.key -> Clock
            key == Notifications.key -> Notifications
            key == Battery.key -> Battery
            key.startsWith(Icon.PREFIX) -> Icon(key.removePrefix(Icon.PREFIX)).takeIf { it.slot in ICON_SLOTS }
            key.startsWith(Text.PREFIX) -> Text(key.removePrefix(Text.PREFIX)).takeIf { it.id.isNotBlank() }
            else -> null
        }
    }
}

/**
 * What the two rows of the status bar show. Items are listed from the start to the end of the screen.
 *
 * Always normalized: every fixed item is in exactly one zone where it can work, status icons of a
 * zone are next to each other because the system lays them out as one group, and notification icons
 * come last because they take the space that is left.
 */
data class DualRowLayout(
    val zones: Map<RowZone, List<RowItem>>,
    /** The code of each custom text, see [SegmentCodec]. */
    val texts: Map<String, String> = emptyMap()
) {
    fun items(zone: RowZone): List<RowItem> = zones[zone].orEmpty()

    fun zoneOf(item: RowItem): RowZone? = zones.entries.firstOrNull { item in it.value }?.key

    fun iconSlots(zone: RowZone): List<String> = items(zone).filterIsInstance<RowItem.Icon>().map { it.slot }

    /** Moves [item] to [index] in [zone], or to the other side of that row when it cannot be there. */
    fun moved(item: RowItem, zone: RowZone, index: Int): DualRowLayout {
        val target = if (item.fits(zone)) zone else zone.opposite
        val before = items(target).take(index).count { it != item }
        val rest = zones.mapValues { (_, items) -> items - item }
        val list = rest[target].orEmpty().toMutableList()
        list.add(before.coerceIn(0, list.size), item)
        return copy(zones = rest + (target to list)).normalized()
    }

    fun withText(id: String, code: String, zone: RowZone? = null): DualRowLayout {
        val item = RowItem.Text(id)
        val placed = zoneOf(item) != null
        return copy(
            zones = if (placed) zones else {
                val target = zone ?: RowZone.BOTTOM_LEFT
                zones + (target to items(target) + item)
            },
            texts = texts + (id to code)
        ).normalized()
    }

    fun withoutText(id: String): DualRowLayout = copy(
        zones = zones.mapValues { (_, items) -> items - RowItem.Text(id) },
        texts = texts - id
    ).normalized()

    fun nextTextId(): String = generateSequence(1) { it + 1 }.map { it.toString() }.first { it !in texts }

    fun normalized(): DualRowLayout {
        val seen = mutableSetOf<RowItem>()
        val result = RowZone.entries.associateWith { mutableListOf<RowItem>() }
        for (zone in RowZone.entries) {
            for (item in items(zone)) {
                if (item is RowItem.Text && item.id !in texts) continue
                if (!seen.add(item)) continue
                result.getValue(if (item.fits(zone)) zone else zone.opposite) += item
            }
        }
        for (item in RowItem.FIXED - seen) {
            val zone = DEFAULT_ZONES.entries.first { item in it.value }.key
            result.getValue(zone) += item
        }
        for (text in texts.keys.map { RowItem.Text(it) } - seen) {
            result.getValue(RowZone.BOTTOM_LEFT) += text
        }
        return copy(zones = result.mapValues { (zone, items) -> grouped(items, zone) })
    }

    private fun grouped(items: List<RowItem>, zone: RowZone): List<RowItem> {
        val icons = items.filterIsInstance<RowItem.Icon>()
        val out = mutableListOf<RowItem>()
        for (item in items) {
            when {
                item is RowItem.Icon -> if (item == icons.first()) out += icons
                item != RowItem.Notifications -> out += item
            }
        }
        if (RowItem.Notifications in items) out += RowItem.Notifications
        // In the first row the system draws the battery after the icons.
        val lastIcon = out.indexOfLast { it is RowItem.Icon }
        if (zone == RowZone.TOP_RIGHT && out.indexOf(RowItem.Battery) in 0 until lastIcon) {
            out.remove(RowItem.Battery)
            out.add(lastIcon, RowItem.Battery)
        }
        return out
    }

    fun encode(): String = JSONObject().apply {
        for (zone in RowZone.entries) put(zone.code, JSONArray(items(zone).map { it.key }))
        put(KEY_TEXTS, JSONObject(texts))
    }.toString()

    companion object {
        private const val KEY_TEXTS = "texts"

        private val DEFAULT_ZONES: Map<RowZone, List<RowItem>> = mapOf(
            RowZone.TOP_LEFT to listOf(RowItem.Clock),
            RowZone.BOTTOM_LEFT to listOf(RowItem.Notifications),
            RowZone.TOP_RIGHT to RowItem.ICON_SLOTS.map { RowItem.Icon(it) } + RowItem.Battery,
            RowZone.BOTTOM_RIGHT to emptyList()
        )

        fun decode(code: String): DualRowLayout = runCatching {
            val json = JSONObject(code)
            val zones = RowZone.entries.associateWith { zone ->
                val keys = json.optJSONArray(zone.code) ?: JSONArray()
                (0 until keys.length()).mapNotNull { RowItem.parse(keys.optString(it)) }
            }
            val texts = json.optJSONObject(KEY_TEXTS)
            val codes = texts?.keys()?.asSequence()?.associateWith { texts.optString(it) }.orEmpty()
            DualRowLayout(zones, codes).normalized()
        }.getOrElse { DualRowPreset.TIME_AND_NOTIFICATIONS.layout }
    }
}

/** Layouts to start from. */
enum class DualRowPreset(val layout: DualRowLayout) {
    /** Time above notification icons, battery values under the status icons. */
    TIME_AND_NOTIFICATIONS(
        DualRowLayout(
            zones = mapOf(
                RowZone.TOP_LEFT to listOf(RowItem.Clock),
                RowZone.BOTTOM_LEFT to listOf(RowItem.Notifications),
                RowZone.TOP_RIGHT to RowItem.ICON_SLOTS.map { RowItem.Icon(it) } + RowItem.Battery,
                RowZone.BOTTOM_RIGHT to listOf(RowItem.Text("1"))
            ),
            texts = mapOf("1" to "{temp}℃ {power}W | size=9.5 weight=500")
        ).normalized()
    ),

    /** The single row as it is, with the date and battery values below. */
    DATE_BELOW(
        DualRowLayout(
            zones = mapOf(
                RowZone.TOP_LEFT to listOf(RowItem.Clock, RowItem.Notifications),
                RowZone.BOTTOM_LEFT to listOf(RowItem.Text("1")),
                RowZone.TOP_RIGHT to RowItem.ICON_SLOTS.map { RowItem.Icon(it) } + RowItem.Battery,
                RowZone.BOTTOM_RIGHT to listOf(RowItem.Text("2"))
            ),
            texts = mapOf(
                "1" to "{M/d EEE} | size=9.5 weight=500",
                "2" to "{temp}℃ {power}W | size=9.5 weight=500"
            )
        ).normalized()
    ),

    /** Signal and battery on top, everything else in the second row. */
    SPLIT_ICONS(
        DualRowLayout(
            zones = mapOf(
                RowZone.TOP_LEFT to listOf(RowItem.Clock),
                RowZone.BOTTOM_LEFT to listOf(RowItem.Text("1"), RowItem.Notifications),
                RowZone.TOP_RIGHT to listOf(RowItem.Icon("wifi"), RowItem.Icon("mobile"), RowItem.Battery),
                RowZone.BOTTOM_RIGHT to listOf(
                    RowItem.Icon(RowItem.Icon.OTHERS), RowItem.Icon("bluetooth"), RowItem.Icon("network_speed")
                )
            ),
            texts = mapOf("1" to "{M/d EEE} | size=9.5 weight=500")
        ).normalized()
    )
}
