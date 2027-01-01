package com.eggfine.hypergo.hook.rules.systemui.shade

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.roundToInt

/** The notifications of Flyme 12.7 in the firmware of the Meizu 22. Sizes are in dp. */
internal object ShadeCards {
    /** `notification_corner_radius`, `notification_side_paddings` and `notification_divider_height` */
    const val CORNER = 28f
    const val SIDE = 20f
    const val GAP = 10f

    /** `mz_dismiss_view_size`, of which `button_expand_padding` on each side is empty, and `mz_dismiss_view_margin_bottom` */
    const val CLEAR = 66f
    const val CLEAR_RIM = 10f
    const val CLEAR_BELOW = 66f

    /** What lies over the blur behind a card. Without the blur less may shine through, which is `notification_bg_color_noblur`. */
    fun ground(isDark: Boolean, isBlurred: Boolean): Int =
        (if (isBlurred) 0xB2000000 else 0xE6000000).toInt() or if (isDark) 0x1A1A1A else 0xFFFFFF

    /**
     * Whether a card that HyperOS paints like one in the shade is one. Only with blur does it paint the lock screen in another
     * way, and there it does not for a focus notification that hides what it says.
     */
    fun isPainted(isBlurred: Boolean, isLocked: Boolean, isFocus: Boolean): Boolean = !isFocus && (isBlurred || !isLocked)

    /**
     * How far the list ends above the lower edge. HyperOS leaves the same room above the button as below it, which would
     * take the place of a whole notification now that the button is higher.
     */
    fun inset(native: Int, below: Int, height: Int): Int = if (native == 2 * below + height) below + height else native

    /** [now] if HyperOS has something of its own there, as on the small screens of foldables. */
    fun size(now: Int, native: Int, flyme: Int, isOn: Boolean): Int = if (now != native && now != flyme) now else if (isOn) flyme else native

    /** A card that drops in from above keeps the corners of HyperOS, as part of it is drawn with them in any case. */
    fun corner(native: Int, flyme: Int, isOn: Boolean, dropsIn: Boolean): Int = if (isOn && !dropsIn) flyme else native

    /** From where the tick starts, where it turns and where it ends, as in HyperOS but within the disc. */
    fun tick(side: Float, rim: Float): Path = Path().apply {
        val disc = side - 2 * rim
        moveTo(rim + .212f * disc, rim + .308f * disc)
        lineTo(rim + .452f * disc, rim + .644f * disc)
        lineTo(rim + .676f * disc, rim + .372f * disc)
    }
}

/**
 * The button that clears all: a white disc through whose cross one sees what is behind, the same by day and by night.
 *
 * HyperOS turns and fades its picture before the tick comes. Only the cross goes then, and the disc is filled.
 */
internal class ClearGlyph(private val side: Int, rim: Float) : Drawable() {
    private val whole = Path()
    private val disc = Path()
    private val cross = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shown = 255

    init {
        val middle = side / 2f
        val part = (side - 2 * rim) / 48f
        val arm = 5.8f * part
        val lines = Path().apply {
            moveTo(middle - arm, middle - arm)
            lineTo(middle + arm, middle + arm)
            moveTo(middle + arm, middle - arm)
            lineTo(middle - arm, middle + arm)
        }
        Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * part
        }.getFillPath(lines, cross)
        whole.addCircle(middle, middle, 23f * part, Path.Direction.CW)
        disc.op(whole, cross, Path.Op.DIFFERENCE)
    }

    override fun getIntrinsicWidth() = side
    override fun getIntrinsicHeight() = side

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        // The two parts would leave a fine line where they meet.
        fill(canvas, if (shown == 0) whole else disc, 0xFFFFFF, .8f)
        if (shown > 0) fill(canvas, cross, 0xFFFFFF, .8f * (255 - shown) / 255f)
        fill(canvas, cross, 0x000000, .2f * shown / 255f)
        canvas.restoreToCount(save)
    }

    private fun fill(canvas: Canvas, path: Path, colour: Int, alpha: Float) {
        if (alpha <= 0f) return
        paint.color = (alpha * 255).roundToInt() shl 24 or colour
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        shown = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
