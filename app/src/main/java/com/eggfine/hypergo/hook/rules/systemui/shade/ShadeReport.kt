package com.eggfine.hypergo.hook.rules.systemui.shade

import java.util.Locale

/** What became of one opening of the shade, for the log: one line when the wallpaper is there or stays away, one at the end. */
internal class ShadeReport(private val number: Int) {
    var source = ShadeSource.NONE
    var live = "-"
    var style = "-"
    var place = "-"

    /** Whether the shade window had a surface to put the wallpaper under, and whether the layer could be made. */
    var hasSurface = false
    var hasLayer = false

    /** Milliseconds until the picture or the mirror was there, and until the sharp picture was. -1 means never. */
    var readyMs = -1L
    var sharpMs = -1L

    /** How often the window manager was asked for the mirror. */
    var tries = 0

    /** Whether the shade window had asked for a wallpaper, without which commands get lost. */
    var hasFlag = false
    var hasHaze = false

    /** Whether the clock of the lock screen was still there. */
    var clock = "-"

    /** What the views of HyperOS say about their blur after it was taken over. */
    var blurState = "-"
    var taken = 0
    var open = 0f
    var mostOpen = 0f
    var frames = 0

    /** How often the way between notifications and control centre changed. */
    var swipes = 0

    /** How many frames of them came late, and what they cost here in all and at most, in microseconds. */
    var lateFrames = 0
    var swipeFrames = 0
    var cost = 0L
    var mostCost = 0L
    var commands = 0
    var lostCommands = 0
    var why = "-"

    var isOpeningWritten = false
        private set

    fun opening(): String {
        isOpeningWritten = true
        return "open n=$number source=${source.name.lowercase(Locale.ROOT)} live=$live style=$style place=$place " +
            "surface=${word(hasSurface)} layer=${word(hasLayer)} ready_ms=$readyMs tries=$tries p=${share(open)} " +
            "flag=${word(hasFlag)} haze=${word(hasHaze)} blur=$blurState clock=$clock why=$why"
    }

    fun closing(): String =
        "close n=$number p_max=${share(mostOpen)} ready_ms=$readyMs sharp_ms=$sharpMs frames=$frames swipes=$swipes late=$lateFrames/$swipeFrames cost_us=${if (swipeFrames > 0) cost / swipeFrames else 0}/$mostCost taken=$taken " +
            "flag=${word(hasFlag)} commands=$commands lost=$lostCommands blur=$blurState why=$why"

    private fun word(value: Boolean) = if (value) "yes" else "no"

    private fun share(value: Float) = String.format(Locale.ROOT, "%.2f", value)
}
