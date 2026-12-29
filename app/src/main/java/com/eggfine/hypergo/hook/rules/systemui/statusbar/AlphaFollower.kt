package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.view.View
import android.view.ViewTreeObserver

/** How much is seen of a view that the system hides or fades by itself. */
internal val View.shownAlpha: Float get() = if (visibility == View.VISIBLE) alpha else 0f

/**
 * Lets [view] vanish and come back with [leader]. In a full screen app, in recents and on the always-on display the
 * system hides the clock, the notifications and the icons at the end one by one, and knows nothing of what was added.
 */
internal class AlphaFollower(private val view: View, private val leader: View) : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    private var observer: ViewTreeObserver? = null

    init {
        view.addOnAttachStateChangeListener(this)
        if (view.isAttachedToWindow) onViewAttachedToWindow(view)
    }

    override fun onViewAttachedToWindow(v: View) {
        onViewDetachedFromWindow(v)
        observer = v.viewTreeObserver.also { it.addOnPreDrawListener(this) }
    }

    override fun onViewDetachedFromWindow(v: View) {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        observer = null
    }

    /** In the same frame, also while the system animates it. */
    override fun onPreDraw(): Boolean {
        view.alpha = leader.shownAlpha
        return true
    }
}
