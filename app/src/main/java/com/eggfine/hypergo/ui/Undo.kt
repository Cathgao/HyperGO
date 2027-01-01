package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog

/**
 * What can be taken back, step by step from the newest. It is kept for as long as the offer to undo is on screen; a change
 * made in the meantime adds a step, so trying two presets in a row still leads back to what was there before both.
 */
internal class UndoHistory<T : Any> {
    private val steps = ArrayDeque<Pair<Int, T>>()
    private var lastId = 0

    val newestId: Int? get() = steps.lastOrNull()?.first

    fun add(step: T) {
        steps.addLast(++lastId to step)
    }

    /** Gives the newest step a new id, for a message that offers it in place of the one on screen. */
    fun offerAgain() {
        steps.removeLastOrNull()?.let { (_, step) -> add(step) }
    }

    /** Removes and returns step [id], unless something newer has to be undone first. */
    fun take(id: Int): T? = if (newestId == id) steps.removeLast().second else null

    /** The offer for step [id] is gone. Nothing is lost when a newer one took its place. */
    fun offerEnded(id: Int) {
        if (newestId == id) steps.clear()
    }
}

/** Calls [onUndo] when [show] says that the button was tapped. However else the message goes, also with its coroutine, [onEnd] is called. */
internal suspend fun offerUndo(show: suspend () -> Boolean, onUndo: () -> Unit, onEnd: () -> Unit) {
    var isTapped = false
    try {
        isTapped = show()
    } finally {
        if (!isTapped) onEnd()
    }
    if (isTapped) onUndo()
}

/**
 * What the app looks like once an operation that changed [before] to [after] is undone. A theme that was chosen since stays:
 * each theme has a look of its own, and then only the stored one of the other theme changes.
 */
internal fun undoAppearance(before: Appearance, after: Appearance, current: Appearance): Appearance =
    if (current.theme == after.theme) before else current

/**
 * [current] without what an operation changed from [before] to [after]. Settings that it did not touch stay as they are now,
 * and with [keepsEdits] also those that were changed again since.
 */
internal fun undoConfig(before: ConfigSnapshot, after: ConfigSnapshot, current: ConfigSnapshot, keepsEdits: Boolean): ConfigSnapshot =
    if (current == after) before
    else SettingCatalog.backupEntries
        .filter { it.differs(before, after) && !(keepsEdits && it.differs(current, after)) }
        .fold(current) { config, entry -> entry.copyInto(config, before) }
