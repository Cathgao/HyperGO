package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.Configuration
import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.TextView
import androidx.core.view.isVisible
import com.eggfine.hypergo.hook.core.HookLogger

/**
 * A portrait notification header owns both views. Keep their original parent, text, policy
 * visibility, listeners and constraints. In particular, do not resize the shade or its list.
 *
 * Without [isCentered] only the clock gets another size, at the place SystemUI has for it.
 */
internal class CenteredShadeClock(
    private val header: ViewGroup,
    val clock: TextView,
    private val date: TextView,
    private val carrier: ViewGroup?,
    private val privacy: View?,
    /** Gets what is in the way of the centered clock in the open shade, or `null` when it fits. */
    private val onPlaced: (ShadeClockLayout.Obstacle?) -> Unit = {}
) : View.OnLayoutChangeListener, View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private val watched = buildList {
        addAll(listOfNotNull(header, clock, date, privacy))
        fun watch(view: View) {
            add(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) watch(view.getChildAt(i))
        }
        if (carrier != null) watch(carrier)
    }
    private val position = IntArray(2)
    private var observer: ViewTreeObserver? = null
    private var dirty = true
    private var placement: ShadeClockLayout? = null
    private var progress = 0f
    private var size = 1f
    private var isCentered = true
    private var inkOffset = 0f
    private var dateSize = 1f
    var released = false
        private set
    private val timeOffset = Offset(clock)
    private val dateOffset = Offset(date)
    private val carrierOffset = carrier?.let(::Offset)

    init {
        watched.forEach { it.addOnLayoutChangeListener(this) }
        header.addOnAttachStateChangeListener(this)
    }

    override fun onLayoutChange(
        v: View, l: Int, t: Int, r: Int, b: Int, oldL: Int, oldT: Int, oldR: Int, oldB: Int
    ) {
        // SystemUI changes the time from fixed height to wrap_content halfway through expansion.
        // Wait for the entire header (including the carrier children) to finish layout.
        dirty = true
    }

    override fun onViewAttachedToWindow(v: View) {
        dirty = true
        update()
    }

    override fun onViewDetachedFromWindow(v: View) = release()

    private fun stopObserving() {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        observer = null
    }

    override fun onPreDraw(): Boolean {
        if (released || progress <= .5f) return true
        runCatching {
            if (dirty) {
                dirty = false
                measure()
            }
            // Folme can write the original position after onExpansionChanged returned.
            // A steady frame neither measures the views nor requests another layout.
            applyPosition()
        }.onFailure {
            release()
            HookLogger.debug { "event=shade_clock_layout_failed reason=${it.javaClass.simpleName}" }
        }
        return true
    }

    fun update(expansion: Float = progress, scale: Float = size, centered: Boolean = isCentered) {
        if (released) return
        if (scale != size || centered != isCentered || (progress <= .5f && expansion > .5f) || (progress < 1f && expansion >= 1f)) {
            dirty = true
        }
        if (progress <= .5f) dateSize = 1f
        progress = expansion
        size = scale
        if (centered != isCentered) {
            isCentered = centered
            restore()
            if (!centered) onPlaced(null)
        }
        if (expansion <= .5f) {
            stopObserving()
            restore()
            return
        }
        if (!header.isAttachedToWindow) return
        if (observer?.isAlive != true) {
            observer = header.viewTreeObserver.also { it.addOnPreDrawListener(this) }
        }
        if (dirty) header.invalidate() else applyPosition()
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
        header.getLocationInWindow(position)
        val top = maxOf(header.paddingTop, topInset - position[1])
        fun View.occupied() = isVisible && width > 0 && height > 0
        val labels = buildList {
            // MiuiCarrierTextLayout is measured EXACTLY to all space after the date. Only
            // its visible TextViews and separator occupy that space, even on a single SIM.
            fun collect(view: View, x: Int, y: Int) {
                if (!view.occupied()) return
                val left = x + view.left
                val top = y + view.top
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) collect(view.getChildAt(i), left, top)
                } else if (view !is TextView || view.text.isNotBlank()) {
                    add(ShadeClockLayout.Box(left, top, view.width, view.height))
                }
            }
            if (carrier != null) collect(carrier, 0, 0)
        }
        val time = timeBox(density)
        inkOffset = time.centerY - (clock.top + clock.height * .5f)
        val bottom = header.height - header.paddingBottom
        val inset = maxOf(header.paddingLeft, header.paddingRight)
        val rtl = header.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val chip = privacy?.takeIf { it.occupied() }?.box()
        val gap = 2f * density
        if (isCentered) {
            placement = ShadeClockLayout.fit(header.width, top, bottom, inset, gap, time, date.box(), rtl, labels, chip, size, dateSize)
            dateSize = placement?.dateSize ?: 1f
            // The header can still be in between two layouts before the shade is open.
            if (progress >= 1f) onPlaced(
                if (placement != null) null
                else ShadeClockLayout.obstacle(header.width, top, bottom, inset, gap, time, date.box(), rtl, labels, chip, size)
            )
        } else {
            placement = ShadeClockLayout.resize(header.width, top, inset, gap, time, date.box(), rtl, labels, chip, size)
        }
        HookLogger.debug {
            "event=shade_clock_layout size=${header.width}x${header.height} top=$top time=$time " +
                "date=${date.box()} carriers=${labels.size} placed=${placement != null}"
        }
    }

    // The 64dp container includes large font padding. Reserve the actual digits plus a
    // breathing margin without changing the text size that SystemUI animates.
    private fun timeBox(density: Float): ShadeClockLayout.Box {
        val text = clock.text
        if (clock.lineCount != 1 || clock.baseline < 0 || text.isNullOrBlank()) return clock.box()
        val ink = Rect()
        clock.paint.getTextBounds(text.toString(), 0, text.length, ink)
        val pad = kotlin.math.ceil(2f * density).toInt()
        val top = maxOf(0, clock.baseline + ink.top - pad)
        val bottom = minOf(clock.height, clock.baseline + ink.bottom + pad)
        if (ink.isEmpty || bottom <= top) return clock.box()
        return ShadeClockLayout.Box(clock.left, clock.top + top, clock.width, bottom - top)
    }

    private fun View.box() = ShadeClockLayout.Box(left, top, width, height)

    /** SystemUI owns the expansion and shade-switch transforms. Add our offset to its
     * latest values. Real view properties move touch and accessibility bounds as well. */
    private fun applyPosition() {
        val expansion = progress
        val target = placement
        if (target == null) {
            restore()
            return
        }
        if (!target.isCentered) {
            val factor = ShadeClockLayout.resizeFactor(expansion, target.time.scale)
            val part = ShadeClockLayout.progress(expansion, .5f)
            timeOffset.apply(0f, target.time.y * part + inkOffset * (1f - factor), factor)
            return
        }
        val timePart = ShadeClockLayout.progress(expansion, ShadeClockLayout.SWAP)
        val datePart = ShadeClockLayout.progress(expansion, .50f)
        val timeScale = 1f + (target.time.scale - 1f) * timePart
        timeOffset.apply(
            target.time.x * timePart,
            target.time.y * timePart + inkOffset * (1f - timeScale), timeScale
        )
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
            val dy = if (expansion < ShadeClockLayout.SWAP) 0f else target.carrierDy
            carrierOffset?.apply(correction, dateY + dy, dateScale, fade)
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
            if (view.translationX != lastX) view.translationX = lastX
            if (view.translationY != lastY) view.translationY = lastY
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
        if (released) return
        released = true
        stopObserving()
        header.removeOnAttachStateChangeListener(this)
        watched.forEach { it.removeOnLayoutChangeListener(this) }
        restore()
        onPlaced(null)
    }
}
