package com.eggfine.hypergo.alive

/**
 * Tells which scene belongs on the screen. The signals of the system come late, in changing order or, as the one
 * for a leaving lock screen since Android 17, not at all for ordinary apps.
 */
internal class SceneGuide(private val clock: () -> Long, private val locked: () -> Boolean) {
    var scene = AliveScene.UNLOCKED
        private set
    private var asleep = false

    /** The notification shade covers the screen, and behind it the wallpaper looks as on the lock screen. */
    private var shaded = false
    private var leftAt = Long.MIN_VALUE

    /** Worth asking [check] again after a moment: nobody may tell when the lock screen goes. */
    val watching: Boolean get() = !asleep && !shaded && scene == AliveScene.KEYGUARD

    fun sleep(): AliveScene {
        asleep = true
        shaded = false
        leftAt = Long.MIN_VALUE
        return move(AliveScene.AOD)
    }

    /** The screen is on or the wallpaper came back into view. */
    fun wake(): AliveScene {
        asleep = false
        // The lock screen still counts as locked while it moves away.
        val leaving = leftAt != Long.MIN_VALUE && clock() - leftAt < LEAVING_MS
        return move(if (shaded) AliveScene.KEYGUARD else if (leaving || !locked()) AliveScene.UNLOCKED else AliveScene.KEYGUARD)
    }

    /** The lock screen begins to go away. */
    fun leave(): AliveScene {
        asleep = false
        shaded = false
        leftAt = clock()
        return move(AliveScene.UNLOCKED)
    }

    /** The notification shade is more than half [open], or no longer. */
    fun shade(open: Boolean): AliveScene {
        if (asleep || open == shaded) return scene
        shaded = open
        return move(if (open || locked()) AliveScene.KEYGUARD else AliveScene.UNLOCKED)
    }

    /** Nothing covers a wallpaper that is hidden, even if nobody told that the shade closed. Returns whether it was open. */
    fun hide(): Boolean = shaded.also { shaded = false }

    /** Never goes back to the lock screen, so it cannot undo [leave]. */
    fun check(): AliveScene = if (watching && !locked()) move(AliveScene.UNLOCKED) else scene

    private fun move(to: AliveScene): AliveScene {
        scene = to
        return to
    }

    private companion object {
        const val LEAVING_MS = 1500L
    }
}
