package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.data.CustomLight

/** [undoItems] for the lights. */
internal fun undoLights(before: List<CustomLight>, after: List<CustomLight>, current: List<CustomLight>): List<CustomLight>? =
    undoItems(before, after, current, CustomLight.MAX_COUNT) { it.id }

/**
 * Undo only changes still present from this operation. A modified import is now a user's own
 * item. A backup can also replace or remove old ones, so restore those in their original order.
 * Return null if doing so would displace items saved since the import.
 */
internal fun <T> undoItems(before: List<T>, after: List<T>, current: List<T>, maxCount: Int, id: (T) -> String): List<T>? {
    if (before == after) return current
    if (after == current) return before

    val applied = after.associateBy(id)
    val now = current.associateBy(id)
    val originalIds = before.mapTo(HashSet(), id)
    val restored = before.mapNotNull { old ->
        val latest = now[id(old)]
        if (latest == applied[id(old)]) old else latest
    }
    val kept = current.filter { id(it) !in originalIds && it != applied[id(it)] }
    return (restored + kept).takeIf { it.size <= maxCount }
}
