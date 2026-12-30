package com.eggfine.hypergo.hook.rules.systemui.shade

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.DataSpace
import android.view.SurfaceControl
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Method

/** Where the wallpaper is put. Both ways are here, since only a phone can tell whether the cards of HyperOS look through to the first. */
internal enum class ShadePlace {
    /** A surface behind what the shade window draws and before the app, as a wallpaper lies on the lock screen. */
    UNDER_WINDOW,

    /** A view right after `shade_background`: the picture itself, or a `SurfaceView` that holds the mirror, as in Flyme. */
    IN_WINDOW
}

/** How the wallpaper looks for one frame. The same object is used again and again. */
internal class ShadeLook {
    /** Of everything together, which fades while HyperOS's own background takes over. */
    var cover = 0f

    /** Of the wallpaper alone. The app behind it stays blurred meanwhile. */
    var alpha = 0f
    var height = 0

    /** Of the wallpaper and of what shines through it, in pixels. */
    var blur = 0f
    var haze = 0f

    /** Blurs the app below the wallpaper and nothing else, in pixels. Then the two above do not count. */
    var below = 0f
}

/** The wallpaper behind the notifications. Only used on the main thread. */
internal interface ShadeLayer {
    /** Whether the window had a surface for it. */
    val hasParent: Boolean
    val hasHaze: Boolean

    /** Makes it. False while the window has no surface yet, which is worth another try with the next frame. */
    fun open(): Boolean

    fun picture(soft: Bitmap?, sharp: Bitmap?)

    /** Takes over [surface] and gives it back to the system in the end. */
    fun mirror(surface: SurfaceControl)

    fun show(look: ShadeLook)

    fun close()

    companion object {
        fun of(place: ShadePlace, source: ShadeSource, window: ViewGroup, backdrop: View): ShadeLayer = when {
            place == ShadePlace.UNDER_WINDOW -> SurfaceLayer(window.width, window.height, depth = -1) { windowSurface(window) }
            source == ShadeSource.PICTURE -> PictureLayer(window, backdrop)
            else -> HostedLayer(window, backdrop)
        }

        private fun windowSurface(window: View): SurfaceControl? =
            ReflectHelper.invokeMethod(window.rootSurfaceControl, "getSurfaceControl") as? SurfaceControl
    }
}

/** A tree of surfaces below the surface that [parent] returns. */
internal class SurfaceLayer(
    private val width: Int,
    private val height: Int,
    private val depth: Int,
    private val parent: () -> SurfaceControl?
) : ShadeLayer {
    private val transaction = SurfaceControl.Transaction()
    private val crop = Rect()

    /** Cut off at the lower edge of the sheet. Holds the other ones. */
    private var sheet: SurfaceControl? = null

    /** Has no picture and blurs whatever lies behind it, like Flyme's `wallpaper_blur_bg`. */
    private var haze: SurfaceControl? = null
    private var content: SurfaceControl? = null
    private var soft: SurfaceControl? = null
    private var sharp: SurfaceControl? = null
    private var mirror: SurfaceControl? = null

    private var hazeRadius = -1
    private var hazeDepth = 0
    private var ownRadius = -1

    /** The window gets another surface now and then, and what hangs on the old one is not seen any more. */
    private var parentId = -1

    private fun idOf(surface: SurfaceControl) = ReflectHelper.invokeMethod(surface, "getLayerId") as? Int ?: -1

    override var hasParent = false
        private set
    override val hasHaze: Boolean get() = haze != null

    override fun open(): Boolean {
        if (sheet != null) return true
        val owner = parent()?.takeIf { it.isValid } ?: return false
        hasParent = true
        val sheet = builder("sheet", owner).also { Hidden.asContainer(it) }.setHidden(true).build()
        this.sheet = sheet
        val content = builder("content", sheet).also { Hidden.asContainer(it) }.build()
        this.content = content
        // A new surface is hidden, and all that it holds with it. The sheet only comes with its first frame.
        transaction.setLayer(sheet, depth).setLayer(content, 0).setVisibility(content, true)
        parentId = idOf(owner)
        if (Hidden.canBlurBehind) builder("haze", sheet).let { made ->
            if (Hidden.asEffect(made)) haze = made.build().also { transaction.setLayer(it, -1).setVisibility(it, true) }
        }
        transaction.apply()
        return true
    }

    private fun builder(name: String, parent: SurfaceControl) =
        SurfaceControl.Builder().setName("HyperGO shade $name").setParent(parent)

    override fun picture(soft: Bitmap?, sharp: Bitmap?) {
        val content = content ?: return
        if (soft != null) this.soft = put(soft, this.soft ?: builder("soft", content).build(), 0)
        if (sharp != null) this.sharp = put(sharp, this.sharp ?: builder("sharp", content).build(), 1)
    }

    /** Fills the screen with the picture, whatever its size. */
    private fun put(picture: Bitmap, surface: SurfaceControl, layer: Int): SurfaceControl {
        val scale = maxOf(width / picture.width.toFloat(), height / picture.height.toFloat())
        val buffer = picture.hardwareBuffer
        try {
            transaction.setBuffer(surface, buffer)
            val space = picture.colorSpace?.dataSpace ?: DataSpace.DATASPACE_UNKNOWN
            if (space != DataSpace.DATASPACE_UNKNOWN) transaction.setDataSpace(surface, space)
            transaction.setScale(surface, scale, scale)
                .setPosition(surface, (width - picture.width * scale) / 2f, (height - picture.height * scale) / 2f)
                .setLayer(surface, layer)
                .setOpaque(surface, true)
                .setVisibility(surface, true)
                .apply()
        } finally {
            // The surface keeps what it needs of it.
            buffer.close()
        }
        return surface
    }

    override fun mirror(surface: SurfaceControl) {
        val content = content ?: return surface.release()
        val old = mirror
        mirror = surface
        transaction.reparent(surface, content).setLayer(surface, 0).setVisibility(surface, true)
        if (old != null) transaction.reparent(old, null)
        transaction.apply()
        old?.release()
    }

    override fun show(look: ShadeLook) {
        val sheet = sheet ?: return
        val content = content ?: return
        parent()?.takeIf { it.isValid }?.let { owner ->
            val id = idOf(owner)
            if (id == parentId) return@let
            parentId = id
            transaction.reparent(sheet, owner).setLayer(sheet, depth)
        }
        if (look.cover <= 0f || look.alpha <= 0f && look.haze <= 0f && look.below <= 0f) {
            transaction.setVisibility(sheet, false).apply()
            return
        }
        crop.set(0, 0, width, look.height)
        transaction.setCrop(sheet, crop).setAlpha(sheet, look.cover).setAlpha(content, look.alpha).setVisibility(sheet, true)
        sharp?.let { transaction.setAlpha(it, ShadeCurve.sharpness(look.blur)) }
        val isMirror = mirror != null
        if (isMirror && MIRROR_BLUR == MirrorBlur.OWN) blurOwn(content, look.blur.toInt())
        // Behind a picture that lets nothing through there is nothing worth blurring.
        // A mirror cannot be blurred by itself like a picture, so everything behind is blurred together with it.
        val isOver = isMirror && MIRROR_BLUR == MirrorBlur.HAZE && look.below <= 0f
        val isNeeded = isOver || look.alpha < 1f
        haze?.let {
            val depth = if (isOver) 1 else -1
            if (depth != hazeDepth) transaction.setLayer(it, depth)
            hazeDepth = depth
            blurBehind(it, if (look.below > 0f) look.below.toInt() else if (isNeeded) look.haze.toInt() else 0)
        }
        transaction.apply()
    }

    private fun blurBehind(surface: SurfaceControl, radius: Int) {
        if (radius == hazeRadius) return
        hazeRadius = radius
        Hidden.blurBehind(transaction, surface, radius)
    }

    private fun blurOwn(surface: SurfaceControl, radius: Int) {
        if (radius == ownRadius) return
        ownRadius = radius
        Hidden.blurOwn(transaction, surface, radius)
    }

    override fun close() {
        val all = listOfNotNull(mirror, sharp, soft, haze, content, sheet)
        mirror = null
        sharp = null
        soft = null
        haze = null
        content = null
        sheet = null
        hazeRadius = -1
        hazeDepth = 0
        ownRadius = -1
        // Without a parent they are gone from the screen, and with the last reference from the memory.
        for (surface in all) if (surface.isValid) transaction.reparent(surface, null)
        transaction.apply()
        for (surface in all) surface.release()
    }

    /** Two ways to blur the mirror, for the same reason as [ShadePlace]. */
    private enum class MirrorBlur { HAZE, OWN }

    /** What the SDK does not show of [SurfaceControl]. Each may be missing. */
    @SuppressLint("BlockedPrivateApi", "SoonBlockedPrivateApi")
    private object Hidden {
        private val int = Int::class.javaPrimitiveType!!
        private val container = find(SurfaceControl.Builder::class.java, "setContainerLayer")
        private val effect = find(SurfaceControl.Builder::class.java, "setEffectLayer")
        private val behind = find(SurfaceControl.Transaction::class.java, "setBackgroundBlurRadius", SurfaceControl::class.java, int)
        private val own = find(SurfaceControl.Transaction::class.java, "setSelfBlurRadius", SurfaceControl::class.java, int)

        val canBlurBehind: Boolean get() = effect != null && behind != null

        fun asContainer(builder: SurfaceControl.Builder) {
            container?.invoke(builder)
        }

        fun asEffect(builder: SurfaceControl.Builder): Boolean {
            (effect ?: return false).invoke(builder)
            return true
        }

        fun blurBehind(transaction: SurfaceControl.Transaction, surface: SurfaceControl, radius: Int) {
            behind?.invoke(transaction, surface, radius)
        }

        fun blurOwn(transaction: SurfaceControl.Transaction, surface: SurfaceControl, radius: Int) {
            own?.invoke(transaction, surface, radius)
        }

        private fun find(owner: Class<*>, name: String, vararg types: Class<*>): Method? =
            runCatching { owner.getDeclaredMethod(name, *types).apply { isAccessible = true } }.getOrNull()
    }

    private companion object {
        val MIRROR_BLUR = MirrorBlur.HAZE
    }
}

/** The picture as a view of the shade window. */
private class PictureLayer(private val window: ViewGroup, private val backdrop: View) : ShadeLayer {
    private val view = PictureView(window.context)
    override val hasParent: Boolean get() = view.parent != null
    override val hasHaze = false

    override fun open(): Boolean {
        view.placeAfter(backdrop, window)
        return true
    }

    override fun picture(soft: Bitmap?, sharp: Bitmap?) {
        if (soft != null) view.soft = soft
        if (sharp != null) view.sharp = sharp
        view.invalidate()
    }

    override fun mirror(surface: SurfaceControl) = surface.release()

    override fun show(look: ShadeLook) {
        view.alpha = look.cover * look.alpha
        view.show(look.height, ShadeCurve.sharpness(look.blur))
    }

    override fun close() = window.removeView(view)
}

private class PictureView(context: Context) : View(context) {
    var soft: Bitmap? = null
    var sharp: Bitmap? = null
    private var shownHeight = 0
    private var sharpness = 0f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val target = RectF()

    fun show(height: Int, sharpness: Float) {
        if (height == shownHeight && sharpness == this.sharpness) return
        shownHeight = height
        this.sharpness = sharpness
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.clipRect(0, 0, width, shownHeight)
        if (sharpness < 1f || sharp == null) draw(canvas, soft, 1f)
        if (sharpness > 0f) draw(canvas, sharp, sharpness)
    }

    private fun draw(canvas: Canvas, picture: Bitmap?, opacity: Float) {
        if (picture == null) return
        val scale = maxOf(width / picture.width.toFloat(), height / picture.height.toFloat())
        val left = (width - picture.width * scale) / 2f
        val top = (height - picture.height * scale) / 2f
        target.set(left, top, left + picture.width * scale, top + picture.height * scale)
        paint.alpha = (opacity * 255f).toInt()
        canvas.drawBitmap(picture, null, target, paint)
    }

    override fun hasOverlappingRendering() = false
}

/** Surfaces again, but below a `SurfaceView` of the shade window. */
private class HostedLayer(private val window: ViewGroup, private val backdrop: View) : ShadeLayer {
    private val host = SurfaceView(window.context)
    private val inner = SurfaceLayer(window.width, window.height, depth = 0) { host.surfaceControl }

    override val hasParent: Boolean get() = inner.hasParent
    override val hasHaze: Boolean get() = inner.hasHaze

    override fun open(): Boolean {
        host.placeAfter(backdrop, window)
        return inner.open()
    }

    override fun picture(soft: Bitmap?, sharp: Bitmap?) = inner.picture(soft, sharp)
    override fun mirror(surface: SurfaceControl) = inner.mirror(surface)
    override fun show(look: ShadeLook) = inner.show(look)

    override fun close() {
        inner.close()
        window.removeView(host)
    }
}

private fun View.placeAfter(backdrop: View, window: ViewGroup) {
    if (parent != null) return
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    val size = ViewGroup.LayoutParams.MATCH_PARENT
    window.addView(this, window.indexOfChild(backdrop) + 1, FrameLayout.LayoutParams(size, size))
}
