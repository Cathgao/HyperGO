package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.data.CustomLight

/**
 * Undo only changes still present from this operation. A modified import is now a user's own
 * light. A backup can also replace or remove old lights, so restore those in their original order.
 * Return null if doing so would displace lights saved since the import.
 */
internal fun undoLights(
    before: List<CustomLight>,
    after: List<CustomLight>,
    current: List<CustomLight>
): List<CustomLight>? {
    if (before == after) return current
    if (after == current) return before

    val applied = after.associateBy { it.id }
    val now = current.associateBy { it.id }
    val originalIds = before.mapTo(HashSet()) { it.id }
    val restored = before.mapNotNull { old ->
        val latest = now[old.id]
        if (latest == applied[old.id]) old else latest
    }
    val kept = current.filter { it.id !in originalIds && it != applied[it.id] }
    return (restored + kept).takeIf { it.size <= CustomLight.MAX_COUNT }
}
