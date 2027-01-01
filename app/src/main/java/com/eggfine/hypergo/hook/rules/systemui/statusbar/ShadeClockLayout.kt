package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** Pixel offsets relative to the layout supplied by SystemUI, before its expansion animation. */
internal data class ShadeClockLayout(
    val time: Shift,
    val date: Shift,
    private val aboveClock: Float,
    /** Outer edge to keep fixed when the carrier shares the centered date row. */
    val carrierEdge: Int? = null,
    val carrierDy: Float = 0f,
    /** The step that was chosen for the date, which a row shared with the carrier can shrink further. */
    val dateSize: Float = 1f,
    /** Otherwise only the clock has another size, and everything stays at the start edge. */
    val isCentered: Boolean = true
) {
    val moveCarrierWithDate get() = carrierEdge != null
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int) {
        val centerX get() = left + width * .5f
        val centerY get() = top + height * .5f
        val right get() = left + width
        val bottom get() = top + height
    }

    data class Shift(val x: Float, val y: Float, val scale: Float = 1f)

    /** What keeps the clock from being centered. [code] goes to the app, so never rename it. */
    enum class Obstacle(val code: String) {
        PRIVACY("privacy"), DATE("date"), CARRIER("carrier"), TIME("time"), HEIGHT("height");

        companion object {
            fun of(code: String) = entries.firstOrNull { it.code == code }
        }
    }

    /** Swap rows only at the fade midpoint. A transparent date must not catch clock taps. */
    fun dateY(expansion: Float, timePart: Float): Float =
        if (expansion < SWAP) 0f else aboveClock + (date.y - aboveClock) * timePart

    companion object {
        const val SWAP = .62f

        /** The date of SystemUI has 13dp, so it never gets smaller than about 9dp. */
        private const val MIN_DATE = .72f
        private const val DATE_STEPS = 4

        /** Text size in the status bar compared to the one in the open shade: 14dp and 48dp. */
        private const val COLLAPSED = 14f / 48

        /** The carrier shares the stock date row. A long operator name need not narrow the time row. */
        fun fit(
            width: Int, top: Int, bottom: Int, sideInset: Int, gap: Float,
            clock: Box, date: Box, rtl: Boolean, carriers: List<Box> = emptyList(), privacy: Box? = null,
            size: Float = 1f, lastDateSize: Float = 1f
        ): ShadeClockLayout? {
            val available = width - 2 * sideInset
            if (available <= 0 || clock.width <= 0 || clock.height <= 0 || date.width <= 0 || date.height <= 0) return null
            val requested = allowed(size)
            val center = width * .5f
            val margin = gap * 2
            fun Box.hits(rowCenter: Float, halfWidth: Float, y: Float, h: Float) =
                left < rowCenter + halfWidth + margin && right > rowCenter - halfWidth - margin &&
                    this.top < y + h + gap && this.bottom > y - gap

            fun place(end: Float, maxWidth: Float, dateSize: Float, compact: Boolean = false): ShadeClockLayout? {
                val dateWidth = date.width * dateSize
                val dateHeight = date.height * dateSize
                if (dateWidth > available) return null
                val room = end - top - gap - dateHeight
                val scale = minOf(1.08f * requested, maxWidth / clock.width, room / clock.height)
                if (scale < .70f) return null
                val h = clock.height * scale
                val timeTop = end - h
                val dateTop = timeTop - gap - dateHeight
                fun Box.blocksClock() = hits(center, clock.width * scale / 2, timeTop, h)
                fun Box.blocksDate() = hits(center, dateWidth / 2f, dateTop, dateHeight)
                if (privacy != null && (privacy.blocksClock() || privacy.blocksDate())) return null
                var edge: Int? = null
                var dateScale = dateSize
                var carrierDy = 0f
                if (carriers.any { it.blocksClock() || it.blocksDate() }) {
                    val left = carriers.minOf { it.left }
                    val right = carriers.maxOf { it.right }
                    edge = when {
                        left >= center -> right
                        right <= center -> left
                        compact -> if (rtl) left else right
                        else -> return null
                    }
                    // With a long lunar date, shrink both labels equally around their respective
                    // anchors. The date stays centered and the operator stays at the outer edge.
                    val space = kotlin.math.abs(edge - center) - margin
                    dateScale = minOf(dateSize, space / (date.width / 2f + right - left))
                    if (dateScale < (if (compact) MIN_DATE else dateSize)) return null
                    // Operators can use a different font and baseline from the date.
                    val carrierCenter = (carriers.minOf { it.top } + carriers.maxOf { it.bottom }) * .5f
                    carrierDy = date.centerY - carrierCenter
                    val rowCenter = dateTop + dateHeight * .5f
                    for (label in carriers) {
                        val y = rowCenter + (label.top - carrierCenter) * dateScale
                        val hh = label.height * dateScale
                        val x = edge + (label.centerX - edge) * dateScale
                        if (y < top - .5f || y + hh > timeTop ||
                            privacy?.hits(x, label.width * dateScale / 2f, y, hh) == true
                        ) return null
                    }
                }
                return layout(clock, date, rtl, scale, center, end, gap, edge, dateSize, dateScale, carrierDy)
            }

            fun place(dateSize: Float): ShadeClockLayout? {
                place(bottom.toFloat(), available.toFloat(), dateSize)?.let { return it }
                // A wide date (e.g. with lunar text) can still fit above the carrier, or between the edges.
                val obstacles = if (privacy == null) carriers else carriers + privacy
                val limit = obstacles.minOfOrNull { it.top } ?: return null
                place(minOf(bottom.toFloat(), limit - gap), available.toFloat(), dateSize)?.let { return it }
                place(bottom.toFloat(), available.toFloat(), dateSize, compact = true)?.let { return it }
                val inset = obstacles.maxOf { minOf(it.right, width - it.left) } + margin
                return place(bottom.toFloat(), minOf(available.toFloat(), width - 2 * inset), dateSize)
            }
            // A smaller date is better than none in the center.
            for (step in 0..DATE_STEPS) {
                val dateSize = 1f - step * (1f - MIN_DATE) / DATE_STEPS
                val placed = place(dateSize) ?: continue
                // At the limit, a date that gets a little wider and narrower would jump between two sizes.
                if (lastDateSize < dateSize && place(dateSize * (1f + gap / date.width)) == null) {
                    place(lastDateSize)?.let { return it }
                }
                return placed
            }
            return null
        }

        /** What the user could do something about, for a header where [fit] finds no place. */
        fun obstacle(
            width: Int, top: Int, bottom: Int, sideInset: Int, gap: Float,
            clock: Box, date: Box, rtl: Boolean, carriers: List<Box>, privacy: Box?, size: Float
        ): Obstacle {
            // The chip only shows now and then, so the others count without it.
            fun fits(time: Box = clock, day: Box = date, labels: List<Box> = carriers, chip: Box? = null) =
                fit(width, top, bottom, sideInset, gap, time, day, rtl, labels, chip, size) != null
            if (privacy != null && fits()) return Obstacle.PRIVACY
            if (carriers.isNotEmpty() && fits(labels = emptyList())) {
                // They share a row, where the date takes half of its width from the carrier's side.
                val labels = carriers.maxOf { it.right } - carriers.minOf { it.left }
                return if (date.width / 2 >= labels) Obstacle.DATE else Obstacle.CARRIER
            }
            if (fits(time = clock.copy(width = clock.width / 2))) return Obstacle.TIME
            if (fits(day = date.copy(width = date.width / 2, height = date.height / 2))) return Obstacle.DATE
            return Obstacle.HEIGHT
        }

        /** The stock header with a clock of another size, or `null` to leave it as it is. */
        fun resize(
            width: Int, top: Int, sideInset: Int, gap: Float, clock: Box, date: Box, rtl: Boolean,
            carriers: List<Box> = emptyList(), privacy: Box? = null, size: Float = 1f
        ): ShadeClockLayout? {
            val requested = allowed(size)
            if (requested == 1f || clock.width <= 0 || clock.height <= 0 || date.height <= 0 || date.top <= clock.top) return null
            // The digits keep their line, and grow up to the status bar before they come closer to the date.
            val floor = (carriers.minOfOrNull { it.top } ?: date.top).coerceAtMost(date.top) - gap
            val edge = if (rtl) maxOf(sideInset.toFloat(), privacy?.let { it.right + 2 * gap } ?: 0f)
            else minOf((width - sideInset).toFloat(), privacy?.let { it.left - 2 * gap } ?: width.toFloat())
            val room = if (rtl) clock.right - edge else edge - clock.left
            val scale = if (requested < 1f) requested
            else minOf(requested, room / clock.width, (floor - top) / clock.height).coerceAtLeast(1f)
            if (scale == 1f) return null
            val height = clock.height * scale
            val timeTop = (clock.bottom - height).let { if (scale > 1f) maxOf(it, top.toFloat()) else it }
            return ShadeClockLayout(
                time = Shift(0f, timeTop + height * .5f - clock.centerY, scale),
                date = Shift(0f, 0f), aboveClock = 0f, isCentered = false
            )
        }

        private fun allowed(size: Float) = (size.takeIf { it.isFinite() } ?: 1f).coerceIn(.7f, 1.3f)

        private fun layout(
            clock: Box, date: Box, rtl: Boolean, scale: Float, center: Float, bottom: Float,
            gap: Float, carrierEdge: Int?, dateSize: Float, dateScale: Float, carrierDy: Float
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
                date = Shift(center - date.centerX, bottom - clockHeight - gap - date.height * dateSize * .5f - date.centerY, dateScale),
                aboveClock = clock.top - gap - date.height - date.top,
                carrierEdge = carrierEdge,
                carrierDy = carrierDy,
                dateSize = dateSize
            )
        }

        /** The stock header switches to full-size text at 0.5. Let the date move up first. */
        fun progress(expansion: Float, start: Float, end: Float = 1f): Float {
            val t = ((expansion - start) / (end - start)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /**
         * Factor for the scale SystemUI gives the clock, so that it still grows steadily with the finger
         * and never turns around on the way to a smaller size.
         */
        fun resizeFactor(expansion: Float, scale: Float): Float {
            val part = ((expansion - .5f) / .5f).coerceIn(0f, 1f)
            return 1f + (scale - 1f) * part / (COLLAPSED + (1f - COLLAPSED) * expansion.coerceIn(0f, 1f))
        }
    }
}
