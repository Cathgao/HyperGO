package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.eggfine.hypergo.hook.core.DualRowLayout
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone

/** Where a dragged item goes: into [zone] and before [next], or to the end of that zone. */
internal data class DropPlace(val zone: RowZone, val next: RowItem?)

/** How many of these [chips] come before [position] in reading order. */
internal fun chipsBefore(chips: List<Rect?>, position: Offset): Int = chips.count { rect ->
    rect != null && (rect.bottom < position.y || (rect.top <= position.y && rect.center.x < position.x))
}

/** The place [item] really gets. It may be another one than asked for, as some only work on one side and status icons stay together. */
internal fun DualRowLayout.placeOf(item: RowItem, zone: RowZone, index: Int): DropPlace? {
    val moved = moved(item, zone, index)
    val target = moved.zoneOf(item) ?: return null
    val items = moved.items(target)
    return DropPlace(target, items.getOrNull(items.indexOf(item) + 1))
}

/** The middle of the line for that place: in front of the [next] chip, behind the [last] one, or at the start of an [empty] zone. */
internal fun insertionLine(next: Rect?, last: Rect?, empty: Rect, gap: Float): Offset = when {
    next != null -> Offset(next.left - gap / 2f, next.center.y)
    last != null -> Offset(last.right + gap / 2f, last.center.y)
    else -> Offset(empty.left + gap / 2f, empty.center.y)
}
