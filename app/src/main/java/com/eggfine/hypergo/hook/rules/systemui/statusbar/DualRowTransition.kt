package com.eggfine.hypergo.hook.rules.systemui.statusbar

/** The two header batteries can have different measure specs from the status bar battery. */
internal object DualRowTransition {
    private const val FADE_DISTANCE = 0.1f

    fun snapshotAlpha(expansion: Float): Float = (1f - expansion / FADE_DISTANCE).coerceIn(0f, 1f)

    fun iconScale(
        collapsed: Float,
        rowScale: Float,
        statusHeight: Float,
        headerHeight: Float,
        measuredHeight: Float
    ): Float? {
        if (statusHeight <= 0f || headerHeight <= 0f || measuredHeight <= 0f || rowScale <= 0f) return null
        val row = 1f + (rowScale - 1f) * collapsed
        val target = headerHeight + (statusHeight * rowScale - headerHeight) * collapsed
        return (target / (measuredHeight * row)).takeIf { it.isFinite() && it > 0f }
    }
}
