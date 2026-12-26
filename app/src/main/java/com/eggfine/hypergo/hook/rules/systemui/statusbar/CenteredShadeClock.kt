package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.TextView
import androidx.core.view.isVisible
import com.eggfine.hypergo.hook.core.HookLogger

/**
 * A portrait notification header owns both views. Keep their original parent, text, policy
 * visibility, listeners and constraints. In particular, do not resize the shade or its list.
 */
internal class CenteredShadeClock(
    private val header: ViewGroup,
    val clock: TextView,
    private val date: TextView,
    private val carrier: ViewGroup?,
    private val privacy: View?
) : View.OnLayoutChangeListener {
    private val watched = buildList {
        addAll(listOfNotNull(header, clock, date, carrier, privacy))
        if (carrier != null) for (i in 0 until carrier.childCount) add(carrier.getChildAt(i))
    }
    private var placement: ShadeClockLayout? = null
    private var progress = 0f
    private val timeOffset = Offset(clock)
    private val dateOffset = Offset(date)
    private val carrierOffset = carrier?.let(::Offset)
    private var failed = false

    init {
        measure()
        watched.forEach { it.addOnLayoutChangeListener(this) }
    }

    /** Recompute only on layout, e.g. after a time, font, orientation or carrier change. */
    override fun onLayoutChange(
        v: View, l: Int, t: Int, r: Int, b: Int, oldL: Int, oldT: Int, oldR: Int, oldB: Int
    ) {
        if (failed) return
        runCatching {
            measure()
            update(progress)
        }.onFailure {
            failed = true
            release()
            HookLogger.debug { "event=shade_clock_layout_failed reason=${it.javaClass.simpleName}" }
        }
    }

    private fun measure() {
        placement = null
        if (header.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT ||
            clock.parent !== header || date.parent !== header ||
            clock.visibility != View.VISIBLE || date.visibility != View.VISIBLE
        ) return

        val density = header.resources.displayMetrics.density
        val topInset = header.rootWindowInsets?.getInsetsIgnoringVisibility(
            WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
        )?.top ?: 0
        fun View.occupied() = isVisible && width > 0 && height > 0
        val labels = buildList {
            if (carrier != null && carrier.occupied()) {
                for (i in 0 until carrier.childCount) {
                    val label = carrier.getChildAt(i)
                    if (label.occupied()) add(ShadeClockLayout.Box(
                        carrier.left + label.left, carrier.top + label.top, label.width, label.height
                    ))
                }
            }
        }
        placement = ShadeClockLayout.fit(
            header.width, maxOf(header.paddingTop, topInset), header.height - header.paddingBottom,
            maxOf(header.paddingLeft, header.paddingRight), 2f * density, clock.box(), date.box(),
            header.layoutDirection == View.LAYOUT_DIRECTION_RTL, labels, privacy?.takeIf { it.occupied() }?.box()
        )
    }

    private fun View.box() = ShadeClockLayout.Box(left, top, width, height)

    /** SystemUI owns the expansion and shade-switch transforms. Add our offset to its
     * latest values. Real view properties move touch and accessibility bounds as well. */
    fun update(expansion: Float = progress) {
        progress = expansion
        val target = placement
        if (failed || target == null || expansion <= .5f) {
            restore()
            return
        }
        val timePart = ShadeClockLayout.progress(expansion, ShadeClockLayout.SWAP)
        val datePart = ShadeClockLayout.progress(expansion, .50f)
        timeOffset.apply(target.time.x * timePart, target.time.y * timePart, 1f + (target.time.scale - 1f) * timePart)
        // Leave the host's Folme alpha intact. Move the date from below to above
        // at the instant it fades out rather than passing it across the digits.
        val fade = if (expansion < ShadeClockLayout.SWAP) {
            1f - ShadeClockLayout.progress(expansion, .50f, ShadeClockLayout.SWAP)
        } else {
            ShadeClockLayout.progress(expansion, ShadeClockLayout.SWAP, .92f)
        }
        val dateY = target.dateY(expansion, timePart)
        val dateScale = if (expansion < ShadeClockLayout.SWAP) 1f else target.date.scale
        dateOffset.apply(target.date.x * datePart, dateY, dateScale, fade)
        val edge = target.carrierEdge
        if (edge != null && carrier != null) {
            val correction = (edge - carrier.left - carrier.pivotX) * (1f - dateScale)
            carrierOffset?.apply(correction, dateY, dateScale, fade)
        } else carrierOffset?.reset()
    }

    private class Offset(private val view: View) {
        private var x = 0f
        private var y = 0f
        private var sx = 1f
        private var sy = 1f
        private var alpha = 1f
        private var applied = false
        private var lastX = 0f
        private var lastY = 0f
        private var lastSx = 1f
        private var lastSy = 1f
        private var lastAlpha = 1f

        fun apply(dx: Float, dy: Float, factor: Float = 1f, fade: Float = 1f) {
            // A layout pass can repeat without SystemUI writing anything. Do not
            // add our own shift a second time or undo a later change from the host.
            if (!applied || view.translationX != lastX) x = view.translationX
            if (!applied || view.translationY != lastY) y = view.translationY
            if (!applied || view.scaleX != lastSx) sx = view.scaleX
            if (!applied || view.scaleY != lastSy) sy = view.scaleY
            if (!applied || view.transitionAlpha != lastAlpha) alpha = view.transitionAlpha
            lastX = x + dx
            lastY = y + dy
            lastSx = sx * factor
            lastSy = sy * factor
            lastAlpha = alpha * fade
            applied = true
            view.translationX = lastX
            view.translationY = lastY
            if (view.scaleX != lastSx) view.scaleX = lastSx
            if (view.scaleY != lastSy) view.scaleY = lastSy
            if (view.transitionAlpha != lastAlpha) view.transitionAlpha = lastAlpha
        }

        fun reset() {
            if (!applied) return
            if (view.translationX == lastX) view.translationX = x
            if (view.translationY == lastY) view.translationY = y
            if (view.scaleX == lastSx) view.scaleX = sx
            if (view.scaleY == lastSy) view.scaleY = sy
            if (view.transitionAlpha == lastAlpha) view.transitionAlpha = alpha
            applied = false
        }
    }

    private fun restore() {
        timeOffset.reset()
        dateOffset.reset()
        carrierOffset?.reset()
    }

    fun release() {
        watched.forEach { it.removeOnLayoutChangeListener(this) }
        restore()
    }
}
