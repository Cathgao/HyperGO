package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** Pixel offsets relative to the layout supplied by SystemUI, before its expansion animation. */
internal data class ShadeClockLayout(
    val time: Shift,
    val date: Shift,
    private val aboveClock: Float,
    /** Outer edge to keep fixed when the carrier shares the centered date row. */
    val carrierEdge: Int? = null
) {
    val moveCarrierWithDate get() = carrierEdge != null
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int) {
        val centerX get() = left + width * .5f
        val centerY get() = top + height * .5f
        val right get() = left + width
        val bottom get() = top + height
    }

    data class Shift(val x: Float, val y: Float, val scale: Float = 1f)

    /** Swap rows only at the fade midpoint. A transparent date must not catch clock taps. */
    fun dateY(expansion: Float, timePart: Float): Float =
        if (expansion < SWAP) 0f else aboveClock + (date.y - aboveClock) * timePart

    companion object {
        const val SWAP = .62f

        /** The carrier shares the stock date row. A long operator name need not narrow the time row. */
        fun fit(
            width: Int, top: Int, bottom: Int, sideInset: Int, gap: Float,
            clock: Box, date: Box, rtl: Boolean, carriers: List<Box> = emptyList(), privacy: Box? = null
        ): ShadeClockLayout? {
            val available = width - 2 * sideInset
            if (available <= 0 || clock.width <= 0 || clock.height <= 0 ||
                date.width !in 1..available || date.height <= 0
            ) return null
            val center = width * .5f
            val margin = gap * 2
            fun Box.hits(rowCenter: Float, halfWidth: Float, y: Float, h: Float) =
                left < rowCenter + halfWidth + margin && right > rowCenter - halfWidth - margin &&
                    this.top < y + h + gap && this.bottom > y - gap

            fun place(end: Float, maxWidth: Float, compact: Boolean = false): ShadeClockLayout? {
                val room = end - top - gap - date.height
                val scale = minOf(1.08f, maxWidth / clock.width, room / clock.height)
                if (scale < .80f) return null
                val h = clock.height * scale
                val timeTop = end - h
                val dateTop = timeTop - gap - date.height
                fun Box.blocksClock() = hits(center, clock.width * scale / 2, timeTop, h)
                fun Box.blocksDate() = hits(center, date.width / 2f, dateTop, date.height.toFloat())
                if (privacy != null && (privacy.blocksClock() || privacy.blocksDate())) return null
                var edge: Int? = null
                var dateScale = 1f
                if (carriers.any { it.blocksClock() || it.blocksDate() }) {
                    val left = carriers.minOf { it.left }
                    val right = carriers.maxOf { it.right }
                    edge = if (left >= center) right else if (right <= center) left else return null
                    // With a long lunar date, shrink both labels equally around their respective
                    // anchors. The date stays centered and the operator stays at the outer edge.
                    val space = kotlin.math.abs(edge - center) - margin
                    dateScale = minOf(1f, space / (date.width / 2f + right - left))
                    if (dateScale < (if (compact) .84f else 1f)) return null
                    val dy = dateTop - date.top
                    for (label in carriers) {
                        if (label.top + dy < top - .5f || label.bottom + dy > timeTop ||
                            privacy?.hits(label.centerX, label.width / 2f, label.top + dy, label.height.toFloat()) == true
                        ) return null
                    }
                }
                return layout(clock, date, rtl, scale, center, end, gap, edge, dateScale)
            }

            place(bottom.toFloat(), available.toFloat())?.let { return it }
            // A wide date (e.g. with lunar text) can still fit above the carrier, or between the edges.
            val obstacles = if (privacy == null) carriers else carriers + privacy
            val limit = obstacles.minOfOrNull { it.top } ?: return null
            place(minOf(bottom.toFloat(), limit - gap), available.toFloat())?.let { return it }
            place(bottom.toFloat(), available.toFloat(), compact = true)?.let { return it }
            val inset = obstacles.maxOf { minOf(it.right, width - it.left) } + margin
            return place(bottom.toFloat(), minOf(available.toFloat(), width - 2 * inset))
        }

        private fun layout(
            clock: Box, date: Box, rtl: Boolean, scale: Float, center: Float, bottom: Float,
            gap: Float, carrierEdge: Int?, dateScale: Float
        ): ShadeClockLayout {
            val clockHeight = clock.height * scale
            // RowTransforms scales about the start edge, not the middle of the text.
            val pivotCompensation = clock.width * .5f * (1f - scale) * if (rtl) -1f else 1f
            return ShadeClockLayout(
                time = Shift(
                    center - clock.centerX + pivotCompensation,
                    bottom - clockHeight * .5f - clock.centerY,
                    scale
                ),
                date = Shift(center - date.centerX, bottom - clockHeight - gap - date.height * .5f - date.centerY, dateScale),
                aboveClock = clock.top - gap - date.height - date.top,
                carrierEdge = carrierEdge
            )
        }

        /** The stock header switches to full-size text at 0.5. Let the date move up first. */
        fun progress(expansion: Float, start: Float, end: Float = 1f): Float {
            val t = ((expansion - start) / (end - start)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
