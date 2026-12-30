package com.eggfine.hypergo.hook.rules.systemui.shade

import android.app.WallpaperColors
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import kotlin.math.abs
import kotlin.math.pow

/**
 * Makes the header of the shade dark on a bright wallpaper, as Flyme does. In HyperOS it is always white.
 *
 * The time, the date, the carrier and the icons have their colours from different places, so the whole header is drawn
 * through one filter that turns light into dark and keeps the hue.
 */
internal class ShadeInk(private val header: View?) {
    private val paint = Paint()
    private var strength = 0f

    /** [strength] is 0 for the colours of HyperOS and 1 for the dark ones. */
    fun update(strength: Float) {
        val header = header ?: return
        val next = strength.coerceIn(0f, 1f)
        if (next == this.strength || abs(next - this.strength) < .01f && next > 0f && next < 1f) return
        this.strength = next
        if (next <= 0f) {
            header.setLayerType(View.LAYER_TYPE_NONE, null)
            return
        }
        paint.colorFilter = ColorMatrixColorFilter(matrix(next))
        header.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
    }

    companion object {
        /** Black is easier to read than white from here on. HyperOS stays white somewhat longer, and so does this. */
        private const val BRIGHT = .35f

        /** The share of the height that the header takes. */
        const val PART = 8

        /** Four rows of five, as Android wants them. Inverts the colours and turns the hue back to where it was. */
        fun matrix(strength: Float): FloatArray {
            val turned = floatArrayOf(
                .574f, -1.43f, -.144f, 0f, 255f,
                -.426f, -.43f, -.144f, 0f, 255f,
                -.426f, -1.43f, .856f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
            return FloatArray(20) { i -> (if (i % 6 == 0) 1f - strength else 0f) + turned[i] * strength }
        }

        /** The answer of the system for a wallpaper that nobody could look at yet. It is careful, so in doubt the text stays white. */
        fun isBright(colours: WallpaperColors?): Boolean =
            colours != null && colours.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0

        /** Whether white cannot be read on [colours], all of them opaque. */
        fun isBright(colours: IntArray, count: Int = colours.size): Boolean {
            if (count <= 0) return false
            var sum = 0.0
            for (i in 0 until count) sum += luminance(colours[i])
            return sum / count > BRIGHT
        }

        private fun luminance(colour: Int): Double {
            fun part(shift: Int) = ((colour shr shift and 0xFF) / 255.0).pow(2.2)
            return .2126 * part(16) + .7152 * part(8) + .0722 * part(0)
        }
    }
}
