package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.TextView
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
    private val watched = listOfNotNull(header, clock, date, carrier, privacy)
    private var placement: ShadeClockLayout? = null
    private var progress = 0f
    private val timeOffset = Offset(clock)
    private val dateOffset = Offset(date)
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
        var side = maxOf(header.paddingLeft, header.paddingRight)
        // The carrier container may fill the entire row. Reserve only its visible children.
        fun reserve(view: View?, parentX: Int) {
            if (view == null || view.visibility != View.VISIBLE || view.width == 0) return
            val left = parentX + view.left
            val right = left + view.width
            side = maxOf(side, minOf(right, header.width - left) + (4f * density).toInt())
        }
        reserve(privacy, 0)
        if (carrier != null && carrier.visibility == View.VISIBLE) {
            for (i in 0 until carrier.childCount) reserve(carrier.getChildAt(i), carrier.left)
        }
        placement = ShadeClockLayout.fit(
            header.width, maxOf(header.paddingTop, topInset), header.height - header.paddingBottom,
            side, 2f * density, clock.box(), date.box(), header.layoutDirection == View.LAYOUT_DIRECTION_RTL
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
        dateOffset.apply(target.date.x * datePart, target.dateY(expansion, timePart), fade = fade)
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
            if (!applied || view.translationX != lastX || view.translationY != lastY) {
                x = view.translationX
                y = view.translationY
            }
            if (!applied || view.scaleX != lastSx || view.scaleY != lastSy) {
                sx = view.scaleX
                sy = view.scaleY
            }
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
            if (view.translationX == lastX && view.translationY == lastY) {
                view.translationX = x
                view.translationY = y
            }
            if (view.scaleX == lastSx && view.scaleY == lastSy) {
                view.scaleX = sx
                view.scaleY = sy
            }
            if (view.transitionAlpha == lastAlpha) view.transitionAlpha = alpha
            applied = false
        }
    }

    private fun restore() {
        timeOffset.reset()
        dateOffset.reset()
    }

    fun release() {
        watched.forEach { it.removeOnLayoutChangeListener(this) }
        restore()
    }
}
