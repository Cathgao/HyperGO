package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.ceil

/**
 * The line above the tiles while they are edited: what it is, and the button that ends it.
 *
 * It is the header of HyperOS, which comes, goes and ends the editing by itself. Here it only gets the words, the sizes and
 * the place that they have in `mz_status_bar_header` of Flyme. The tiles below it are dressed by [FlymeTiles], and their
 * order, their places and the way they are dragged stay those of HyperOS, as its list has headings and tiles that are not
 * in the panel, which no layout of ours knows.
 */
internal class FlymeEditor(private val skin: FlymeSkin) {
    /** `CustomizeHeaderController`, once it was dressed */
    private var dressed = WeakReference<Any?>(null)

    /** The room between the lines of the title, which no text appearance brings back */
    private val lines = FlymeKept<TextView, Pair<Float, Float>>(0f to 1f)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val owner = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "header.CustomizeHeaderController", skin.module)
        // Right before it is seen, and after HyperOS has dressed it anew.
        for ((method, count) in listOf("transitionFrom" to 2, "onConfigurationChanged" to 1, "onMaterialModeChanged" to 1)) {
            skin.after(handles, owner, method, count) { it, _ -> sync(it) }
        }
    }

    fun refresh() {
        dressed.get()?.let(::sync)
    }

    private fun sync(controller: Any) {
        val panel = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "mainPanelController"), "get")
        val isWanted = skin.active() && skin.suits(ReflectHelper.invokeMethod(panel, "getStyle"))
        if (!isWanted && dressed.get() !== controller) return
        val binding = ReflectHelper.getFieldValue<Any>(controller, "binding")
        val box = ReflectHelper.getFieldValue<View>(binding, "customizeHeader") ?: return
        val title = ReflectHelper.getFieldValue<TextView>(binding, "customizeTitle") ?: return
        val button = ReflectHelper.getFieldValue<ImageView>(binding, "completeButton") ?: return
        dressed = WeakReference(controller.takeIf { isWanted })
        // HyperOS only asks for the height of its headers when the screen changes, and not when the look does.
        val headers = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "headerController"), "get")
        (ReflectHelper.invokeMethod(headers, "getLayoutParams") as? FrameLayout.LayoutParams)?.let {
            if (it.height > 0 && box.layoutParams?.height != it.height) box.layoutParams = FrameLayout.LayoutParams(it)
        }
        if (isWanted) dress(box, title, button) else undress(controller, box, title, button)
    }

    private fun dress(box: View, title: TextView, button: ImageView) {
        val look = PanelLook(box.context)
        val ink = skin.header.ink
        // The line ends where the tiles do.
        val side = look.size("control_center_universal_margin", 7f).toInt()
        box.setPadding(side, box.paddingTop, side, box.paddingBottom)
        skin.word("edit")?.let(title::setText)
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, look.dp(20f))
        lines.keep(title, title.lineSpacingExtra to title.lineSpacingMultiplier)
        title.setLineSpacing(0f, 1f)
        title.typeface = FlymeDraw.weight(500)
        title.setTextColor(ink)
        val words = look.text("qs_control_customize_save_text").ifBlank { button.contentDescription?.toString().orEmpty() }
        if (words.isBlank()) return
        skin.plain(button)
        button.background = null
        button.scaleType = ImageView.ScaleType.CENTER
        button.setImageDrawable(FlymePill(box.context, words, ink))
    }

    private fun undress(controller: Any, box: View, title: TextView, button: ImageView) {
        val look = PanelLook(box.context)
        val side = look.size("customize_header_inside_padding", 12f).toInt()
        box.setPadding(side, box.paddingTop, side, box.paddingBottom)
        look.text("qs_customize_header_title").takeIf { it.isNotBlank() }?.let(title::setText)
        look.style("TextAppearance.Header.Title").takeIf { it != 0 }?.let(title::setTextAppearance)
        lines.take(title)?.let { (extra, factor) -> title.setLineSpacing(extra, factor) }
        button.scaleType = ImageView.ScaleType.FIT_CENTER
        button.setImageDrawable(look.drawable("ic_header_edit_mode_complete"))
        button.background = look.drawable("ic_header_edit_mode_complete_background")
        // Its material, which needs more than a picture
        ReflectHelper.invokeMethod(controller, "updateBlendStyle", true)
    }
}

/** What something of HyperOS was like before it became [ours], for as long as the view is there. */
internal class FlymeKept<K : Any, V>(private val ours: V) {
    private val kept = WeakHashMap<K, V>()

    /** Called before each change. What is ours already says nothing about how it was. */
    fun keep(key: K, now: V) {
        if (now != ours) kept[key] = now
    }

    /** How it was, if that is not how it is. */
    fun take(key: K): V? = kept.remove(key)
}

/** A word on a light ground with round ends, as on the button that ends the editing. */
internal class FlymePill(context: Context, private val words: String, ink: Int) : Drawable() {
    private val look = PanelLook(context)
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = look.dp(13f)
        textAlign = Paint.Align.CENTER
    }
    private val wide = ceil(text.measureText(words) + look.dp(2 * 15f)).toInt()
    private val high = ceil(text.fontMetrics.run { bottom - top } + look.dp(2 * 4f)).toInt()

    override fun getIntrinsicWidth() = wide
    override fun getIntrinsicHeight() = high

    override fun draw(canvas: Canvas) {
        val b = bounds
        val corner = minOf(look.dp(16f), b.height() / 2f)
        canvas.drawRoundRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), corner, corner, ground)
        val metrics = text.fontMetrics
        canvas.drawText(words, b.exactCenterX(), b.exactCenterY() - (metrics.ascent + metrics.descent) / 2, text)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** What stands on the corner of a tile that is edited: it can be taken away, or added. Drawn on a field of 24 by 24. */
internal class FlymeBadge(val isAdded: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val unit = minOf(bounds.width(), bounds.height()) / 24f
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        fun bar(dx: Float, dy: Float) = canvas.drawRoundRect(x - dx * unit, y - dy * unit, x + dx * unit, y + dy * unit, .5f * unit, .5f * unit, paint)
        paint.color = if (isAdded) TAKE else ADD
        canvas.drawCircle(x, y, 9 * unit, paint)
        paint.color = -1
        bar(5f, 1f)
        if (!isAdded) bar(1f, 5f)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        const val TAKE = 0xFFFF0000.toInt()
        const val ADD = 0xFF35C44F.toInt()

        /** The side of the badge, and how far it stands out beyond the corner of the tile, in dp */
        const val SIDE = 24f
        const val BEYOND = 8f
    }
}
