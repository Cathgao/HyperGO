package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.ProgressBar
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import java.util.Collections
import java.util.WeakHashMap
import kotlin.concurrent.thread
import kotlin.math.ceil

/**
 * Brightness and volume: the whole tile is the track, and a plain blue rises in it with a straight edge. It is yellow
 * while the volume is boosted.
 *
 * Only the grounds, the corners and the icon change. The bar below them, which follows the finger, is that of HyperOS.
 */
internal class FlymeSliders(private val skin: FlymeSkin) {
    private val holders: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val dressed: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val icons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val slider = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "recyclerview.ToggleSliderViewHolder", skin.module) ?: return
        for ((method, count) in listOf("updateBlendBlur" to 1, "updateSize" to 0, "onConfigurationChanged" to 1, "setDisableState" to 1, "setInMirror" to 1, "setTopTextVisible" to 2)) {
            skin.after(handles, slider, method, count) { holder, _ -> sync(holder) }
        }
        skin.after(handles, slider.superclass, "updateStyle", 1) { holder, _ -> if (slider.isInstance(holder)) sync(holder) }
        skin.loosen(ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "volume.VolumeSliderController", skin.module), "setShowSuperVolumeText", "updateSuperVolume")

        // HyperOS gives the icon another colour once the bar is behind it.
        val icon = ReflectHelper.loadClassOrNull(skin.loader, "miui.systemui.controlcenter.widget.AnimateColorView", skin.module) ?: return
        for ((method, count) in listOf("updateIconColor" to 5, "updateIconColorWithGlass" to 4)) {
            val found = ReflectHelper.findMethodByNameOrR8(icon, method, count) ?: continue
            ReflectHelper.hookSafe(skin.module, "fly_slider_$method", found) { chain ->
                val view = chain.thisObject as? ImageView
                if (view != null && view in icons) { whiten(view); null } else chain.proceed()
            }?.let(handles::add)
        }
    }

    fun refresh() {
        for (holder in holders.toList()) sync(holder)
    }

    private fun wanted(holder: Any) = skin.active() && !SafeModeFuse.isTripped(FUSE) &&
        skin.suits(ReflectHelper.getFieldValue<Any>(holder, "style"))

    private fun sync(holder: Any) {
        holders += holder
        try {
            if (wanted(holder)) dress(holder) else if (holder in dressed) undress(holder)
        } catch (error: Throwable) {
            skin.warn("slider", error)
            val isOver = SafeModeFuse.recordFailure(skin.module, FUSE, error)
            for (other in if (isOver) dressed.toList() else listOf(holder)) runCatching { undress(other) }
        }
    }

    private class Parts(binding: Any?) {
        val track = checkNotNull(ReflectHelper.getFieldValue<View>(binding, "progressBg")) { "track" }
        val fill = checkNotNull(ReflectHelper.getFieldValue<View>(binding, "progress")) { "fill" }
        val icon = checkNotNull(ReflectHelper.getFieldValue<ImageView>(binding, "icon")) { "icon" }
        val slider = ReflectHelper.getFieldValue<ProgressBar>(binding, "slider")

        /** HyperOS writes how loud it is above the slider, but only while the volume is boosted. */
        val isBoosted = ReflectHelper.getFieldValue<View>(binding, "topText")?.visibility == View.VISIBLE
    }

    private fun parts(holder: Any) = Parts(ReflectHelper.invokeMethod(holder, "getBinding"))

    private fun dress(holder: Any) {
        val it = parts(holder)
        dressed += holder
        icons += it.icon
        val look = PanelLook(it.track.context)
        val colors = FlymeColors(it.track.context)
        val corner = look.dp(FlymeSkin.CORNER)
        skin.plain(it.track)
        skin.plain(it.fill)
        // Alone on the screen, while the brightness is changed, there is no blur behind it.
        val isAlone = ReflectHelper.getFieldValue<Boolean>(holder, "inMirror") == true
        it.track.background = FlymeDraw.ground(if (isAlone) colors.trackAlone else colors.track, corner)
        val isOff = ReflectHelper.getFieldValue<Boolean>(holder, "disableState") == true
        it.fill.background = FlymeDraw.ground(colors.fill(isOff, it.isBoosted), 0f)
        ReflectHelper.invokeMethod(holder, "setProgressRadius", 0f)
        ReflectHelper.invokeMethod(holder, "setOutlineRadius", corner)
        // The middle of Flyme's icon is 30 dp above the edge. The field of the icon of HyperOS is larger than Flyme's.
        val lp = it.icon.layoutParams as? ViewGroup.MarginLayoutParams
        val below = (look.dp(30f) - (lp?.height ?: 0) / 2f).toInt()
        if (lp != null && lp.height > 0 && lp.bottomMargin != below) {
            lp.bottomMargin = below
            it.icon.layoutParams = lp
        }
        whiten(it.icon)
        level(holder, it)
    }

    /** Flyme's icon of the sun or the loudspeaker lies over that of HyperOS, which goes on moving below it without being seen. */
    private fun level(holder: Any, parts: Parts) {
        val slider = parts.slider ?: return
        val parent = parts.icon.parent as? ViewGroup ?: return
        val old = levels[holder]
        if (old != null && old.generation == skin.generation) return old.place()
        old?.leave()
        levels -= holder
        val name = when (ReflectHelper.invokeMethod(holder, "getItemViewType")) {
            BRIGHTNESS -> "brightness"
            VOLUME -> "volume"
            else -> return
        }
        val film = skin.glyphs.film(name) ?: return
        levels[holder] = FlymeLevel(film, skin.generation, name == "volume", parts.icon, parent, slider).also { it.enter() }
    }

    private val levels = WeakHashMap<Any, FlymeLevel>()

    private fun whiten(icon: ImageView) {
        ReflectHelper.invokeMethod(icon, "recycle")
        skin.plain(icon)
        icon.drawable?.setTint(-1)
        icon.invalidate()
    }

    /** HyperOS puts its own look back. The icon gets its colour again when the controller binds it. */
    private fun undress(holder: Any) {
        dressed -= holder
        levels.remove(holder)?.leave()
        parts(holder).icon.let {
            icons -= it
            it.drawable?.setTintList(null)
        }
        ReflectHelper.invokeMethod(holder, "updateResources")
        ReflectHelper.invokeMethod(holder, "updateSize")
        ReflectHelper.invokeMethod(holder, "updateBlendBlur", false)
    }

    private companion object {
        const val FUSE = "fly_sliders"
        const val BRIGHTNESS = 274442
        const val VOLUME = 865269
    }
}

/** An icon whose picture belongs to the value of the slider. */
private class FlymeLevel(
    film: FlymeFilm, val generation: Int, private val isVolume: Boolean, private val icon: View, private val parent: ViewGroup, private val slider: ProgressBar
) : Drawable(), ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    private var pictures = emptyList<Bitmap>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = -1 }
    private val look = PanelLook(icon.context)
    private var shown = -1
    private var hasLeft = false

    init {
        // A hundred pictures would hold up the frame in which the panel opens.
        thread(name = "HyperGO-level") {
            val all = film.all()
            icon.post {
                if (hasLeft) return@post
                pictures = all
                icon.transitionAlpha = 0f
                icon.invalidate()
            }
        }
    }

    fun enter() {
        parent.overlay.add(this)
        icon.addOnAttachStateChangeListener(this)
        if (icon.isAttachedToWindow) onViewAttachedToWindow(icon)
        place()
    }

    fun leave() {
        hasLeft = true
        icon.transitionAlpha = 1f
        parent.overlay.remove(this)
        icon.removeOnAttachStateChangeListener(this)
        onViewDetachedFromWindow(icon)
    }

    override fun onViewAttachedToWindow(view: View) = icon.viewTreeObserver.addOnPreDrawListener(this)
    override fun onViewDetachedFromWindow(view: View) = icon.viewTreeObserver.removeOnPreDrawListener(this)

    /** In the middle of the icon of HyperOS */
    fun place() {
        val half = look.dp(12f)
        val x = icon.x + icon.width / 2f
        val y = icon.y + icon.height / 2f
        setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
    }

    override fun onPreDraw(): Boolean {
        if (pictures.isEmpty()) return true
        val part = (slider.progress - slider.min).toFloat() / (slider.max - slider.min).coerceAtLeast(1)
        val last = pictures.lastIndex
        // The loudspeaker is only crossed out when nothing at all is heard.
        val next = (if (isVolume) ceil(part * last) else (part * last)).toInt().coerceIn(0, last)
        if (next != shown) {
            shown = next
            invalidateSelf()
        }
        place()
        return true
    }

    override fun draw(canvas: Canvas) {
        pictures.getOrNull(shown)?.let { canvas.drawBitmap(it, null, bounds, paint) }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
