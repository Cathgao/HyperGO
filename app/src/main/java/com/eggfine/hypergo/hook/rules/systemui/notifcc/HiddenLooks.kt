package com.eggfine.hypergo.hook.rules.systemui.notifcc

import java.util.WeakHashMap

/** The visibility and the alpha of a view. */
internal data class Look(val visibility: Int, val alpha: Float)

/**
 * How the views that we hide would look without us. The system goes on to show and hide them, so only what we have
 * hidden may come back, and as the system last had it. A view that is made anew has nothing from the one before it.
 */
internal class HiddenLooks<T : Any>(private val hidden: Look) {
    private val looks = WeakHashMap<T, Look>()

    /**
     * To be called with how [view] looks right before it is hidden, each time. What still is as [hidden] has it comes
     * from us, unless the system has just set it: see [isVisibilitySet] and [isAlphaSet].
     */
    @Synchronized
    fun keep(view: T, now: Look, isVisibilitySet: Boolean = false, isAlphaSet: Boolean = false) {
        looks[view] = merge(looks[view], now, isVisibilitySet, isAlphaSet)
    }

    /** What [view] gets back, or null if we have not hidden it. */
    @Synchronized
    fun release(view: T, now: Look): Look? = looks.remove(view)?.let { merge(it, now, false, false) }

    private fun merge(kept: Look?, now: Look, isVisibilitySet: Boolean, isAlphaSet: Boolean): Look {
        if (kept == null) return now
        return Look(
            if (isVisibilitySet || now.visibility != hidden.visibility) now.visibility else kept.visibility,
            if (isAlphaSet || now.alpha != hidden.alpha) now.alpha else kept.alpha
        )
    }
}
