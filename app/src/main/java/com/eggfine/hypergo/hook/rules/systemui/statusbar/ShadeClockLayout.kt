package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** Pixel offsets relative to the layout supplied by SystemUI, before its expansion animation. */
internal data class ShadeClockLayout(
    val time: Shift,
    val date: Shift,
    private val aboveClock: Float
) {
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int) {
        val centerX get() = left + width * .5f
        val centerY get() = top + height * .5f
    }

    data class Shift(val x: Float, val y: Float, val scale: Float = 1f)

    /** Swap rows only at the fade midpoint. A transparent date must not catch clock taps. */
    fun dateY(expansion: Float, timePart: Float): Float =
        if (expansion < SWAP) 0f else aboveClock + (date.y - aboveClock) * timePart

    companion object {
        const val SWAP = .62f

        /** Use the existing header space. A cutout, privacy chip or long clock may leave too little room. */
        fun fit(
            width: Int, top: Int, bottom: Int, sideInset: Int, gap: Float,
            clock: Box, date: Box, rtl: Boolean
        ): ShadeClockLayout? {
            val available = width - 2 * sideInset
            if (available <= 0 || clock.width <= 0 || clock.height <= 0 ||
                date.width !in 1..available || date.height <= 0
            ) return null
            val room = bottom - top - gap - date.height
            val scale = minOf(1.08f, available.toFloat() / clock.width, room / clock.height)
            if (scale < .80f) return null
            val center = width * .5f
            val clockHeight = clock.height * scale
            // RowTransforms scales about the start edge, not the middle of the text.
            val pivotCompensation = clock.width * .5f * (1f - scale) * if (rtl) -1f else 1f
            return ShadeClockLayout(
                time = Shift(
                    center - clock.centerX + pivotCompensation,
                    bottom - clockHeight * .5f - clock.centerY,
                    scale
                ),
                date = Shift(center - date.centerX, bottom - clockHeight - gap - date.height * .5f - date.centerY),
                aboveClock = clock.top - gap - date.height - date.top
            )
        }

        /** The stock header switches to full-size text at 0.5. Let the date move up first. */
        fun progress(expansion: Float, start: Float, end: Float = 1f): Float {
            val t = ((expansion - start) / (end - start)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
