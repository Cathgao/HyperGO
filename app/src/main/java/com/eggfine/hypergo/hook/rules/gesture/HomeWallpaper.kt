package com.eggfine.hypergo.hook.rules.gesture

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.contextOfCurrentUser
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeInk
import java.util.concurrent.Executor
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Whether the wallpaper of the home screen is bright, for the letters of the index that stand on it. It asks once and then
 * again for every new wallpaper. Nothing is registered before [watch] and after [leave]. Belongs to the main thread.
 */
internal class HomeWallpaper(private val main: Handler, private val worker: Executor, private val onChange: (Boolean) -> Unit) {
    var isBright = false
        private set
    private var manager: WallpaperManager? = null
    private var turn = 0
    private val listener = WallpaperManager.OnColorsChangedListener { _, which ->
        // These colours can be those of another user.
        if (which and WallpaperManager.FLAG_SYSTEM != 0) ask()
    }

    fun watch(context: Context) {
        if (manager != null) return
        // Everybody has a wallpaper of their own. Without it the letters stay white.
        val found = contextOfCurrentUser(context.applicationContext ?: context)?.getSystemService(WallpaperManager::class.java) ?: return
        // The one of somebody else may be refused.
        if (runCatching { found.addOnColorsChangedListener(listener, main) }.isFailure) return
        manager = found
        ask()
    }

    private fun ask() {
        val asked = manager ?: return
        val ticket = ++turn
        worker.execute {
            val bright = runCatching { IndexInk.isBright(asked.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) }.getOrDefault(false)
            // A new wallpaper may have come first.
            main.post { if (ticket == turn) change(bright) }
        }
    }

    fun leave() {
        val watched = manager ?: return
        manager = null
        turn++
        isBright = false
        watched.removeOnColorsChangedListener(listener)
    }

    private fun change(bright: Boolean) {
        if (bright == isBright) return
        isBright = bright
        onChange(bright)
    }
}

/** When the letters and names of the index are black. */
internal object IndexInk {
    /** Black and white can be read equally well on this luminance. */
    private const val EVEN = .18

    /** HyperOS counts the colours of a picture. A live wallpaper may only say whether dark text suits it. */
    fun isBright(colours: WallpaperColors?): Boolean {
        val counts = (ReflectHelper.invokeMethod(colours, "getAllColors") as? Map<*, *>).orEmpty().entries
            .mapNotNull { (colour, count) -> (colour as? Int ?: return@mapNotNull null) to (count as? Int ?: return@mapNotNull null) }
        return isBright(counts) ?: ShadeInk.isBright(colours)
    }

    /**
     * `PrimaryColor.generateColorLight` of Flyme 12.7: more than 55 % of the picture is light and no more than 20 % dark.
     *
     * @param counts colours and how often they are there. Null when there is none.
     */
    fun isBright(counts: List<Pair<Int, Int>>): Boolean? {
        val all = counts.sumOf { it.second.toLong() }
        if (all <= 0) return null
        fun share(which: (Int) -> Boolean) = counts.sumOf { (colour, count) -> if (which(colour)) count.toLong() else 0L }.toFloat() / all
        return share(::isLight) > .55f && share(::isDark) <= .2f
    }

    private fun highest(colour: Int) = maxOf(colour shr 16 and 0xFF, colour shr 8 and 0xFF, colour and 0xFF)
    private fun lowest(colour: Int) = minOf(colour shr 16 and 0xFF, colour shr 8 and 0xFF, colour and 0xFF)

    private fun isLight(colour: Int): Boolean {
        val value = highest(colour) / 255f
        val saturation = if (highest(colour) == 0) 0f else 1f - lowest(colour).toFloat() / highest(colour)
        return saturation < .25f && value > .9f || saturation < .1f && value > .8f
    }

    private fun isDark(colour: Int) = highest(colour) / 255f < .3f

    /** The user can lay a colour over the wallpaper, as in `FlymeConfig.dim` and `FlymeConfig.backdrop`. Flyme has nothing like it. */
    fun isBlack(bright: Boolean, dim: Int, backdrop: Int): Boolean {
        val below = if (bright) 0xF2 else 0x50
        fun part(shift: Int): Double {
            val mixed = (below * (100 - dim) + (backdrop shr shift and 0xFF) * dim) / 100.0
            return (mixed.roundToInt() / 255.0).pow(2.2)
        }
        return .2126 * part(16) + .7152 * part(8) + .0722 * part(0) > EVEN
    }
}
