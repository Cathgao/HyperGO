package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import java.util.Collections
import java.util.WeakHashMap

/**
 * The small tiles: filled completely, with the picture and the name inside.
 *
 * Only a view is laid into the tile of HyperOS. That tile keeps the taps, the long presses, the haptics, the scale while
 * it is touched and everything that TalkBack reads. While the tiles are edited the view is gone and the tile is as HyperOS
 * made it.
 */
internal class FlymeTiles(private val skin: FlymeSkin) {
    /** Every small tile of the panel */
    private val tiles: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val tile = ReflectHelper.loadClassOrNull(skin.loader, "miui.systemui.controlcenter.qs.tileview.QSTileItemView", skin.module) ?: return
        skin.after(handles, tile, "updateState", 3) { view, chain -> sync(view as View, chain.getArg(2) == true) }
        for ((method, count) in listOf("onModeChanged" to 2, "onStyleChanged" to 1, "onTextModeChanged" to 2, "onConfigurationChanged" to 1, "updateSize" to 0)) {
            skin.after(handles, tile, method, count) { view, _ -> sync(view as View, false) }
        }

        val click = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "qs.QSRecord\$clickAction\$1", skin.module)
        click?.let { ReflectHelper.findMethodExactOrR8(it, "invoke", View::class.java) }?.let { method ->
            ReflectHelper.hookSafe(skin.module, "fly_tile_click", method) { chain ->
                val record = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                val view = chain.getArg(0) as? View
                if (view == null || !skin.active() || ReflectHelper.getFieldValue<Enum<*>>(record, "mode")?.name != "NORMAL") return@hookSafe chain.proceed()
                val spec = "" + ReflectHelper.invokeMethod(record, "getSpec")
                skin.clicked(spec)
                if (spec != MUTE || !skin.glyphs.has("bell")) return@hookSafe chain.proceed()
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                skin.turnRinger(view.context)
                null
            }?.let(handles::add)
        }

        // A touched tile of HyperOS gets smaller by the same length whatever its size, one of Flyme gets to nine tenths.
        val holder = ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "recyclerview.MainPanelItemViewHolder", skin.module)
        ReflectHelper.findMethodExactOrR8(holder ?: return, "setScaleFactor", Float::class.javaPrimitiveType!!)?.let { method ->
            ReflectHelper.hookSafe(skin.module, "fly_tile_press", method) { chain ->
                val view = ReflectHelper.getFieldValue<View>(chain.thisObject, "itemView")
                if (view != null && face(view) != null) chain.proceed(arrayOf<Any?>(press(view))) else chain.proceed()
            }?.let(handles::add)
        }
        skin.loosen(ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "MainPanelContent"), "onSpreadChange")
    }

    fun refresh() {
        for (view in tiles.toList()) sync(view, true)
    }

    private fun face(view: View) = (view as? ViewGroup)?.getChildAt(0) as? FlymeFace

    private fun press(view: View) = .1f * maxOf(view.width, view.height, side(view))

    /** The height of a tile with the room around it, which is as wide as it is high. */
    private fun side(view: View) = ReflectHelper.getFieldValue<Int>(view, "containerHeight") ?: 0

    private fun holder(view: View) = ReflectHelper.invokeMethod(view, "getTouchAnimator")

    private fun wanted(view: View): Boolean = skin.active() && !SafeModeFuse.isTripped(FUSE) &&
        ReflectHelper.getFieldValue<Enum<*>>(view, "mode")?.name == "NORMAL" &&
        skin.suits(ReflectHelper.getFieldValue<Any>(view, "style"))

    private fun sync(view: View, animate: Boolean) {
        // The panel of the brightness has such tiles as well, which nobody presses for the main panel.
        if (view !in tiles) {
            if (holder(view)?.javaClass?.simpleName != "QSItemViewHolder") return
            tiles += view
        }
        val worn = face(view)
        try {
            if (!wanted(view)) {
                if (worn != null) undress(view, worn)
                return
            }
            val state = ReflectHelper.getFieldValue<Any>(view, "state") ?: return
            show(view, worn ?: dress(view as ViewGroup), state, animate)
        } catch (error: Throwable) {
            skin.warn("tile", error)
            val isOver = SafeModeFuse.recordFailure(skin.module, FUSE, error)
            for (other in if (isOver) tiles.toList() else listOf(view)) face(other)?.let { runCatching { undress(other, it) } }
        }
    }

    private fun parts(view: View) = ReflectHelper.invokeMethod(view, "getBinding").let {
        ReflectHelper.getFieldValue<View>(it, "iconFrame") to ReflectHelper.getFieldValue<View>(it, "tileLabel")
    }

    private fun dress(view: ViewGroup): FlymeFace {
        val margin = PanelLook(view.context).size("control_center_universal_margin", 7f).toInt()
        check(side(view) > 2 * margin) { "size of the tile" }
        val face = FlymeFace(view.context, skin)
        view.addView(face, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, side(view) - 2 * margin, Gravity.TOP).apply { setMargins(margin, margin, margin, margin) })
        // The holder has its factor from the time before the view was there.
        ReflectHelper.invokeMethod(holder(view), "setScaleFactor", press(view))
        return face
    }

    private fun show(view: View, face: FlymeFace, state: Any, animate: Boolean) {
        val (icon, label) = parts(view)
        // TalkBack reads the icon, and only as long as it is not quite invisible.
        checkNotNull(icon).alpha = HIDDEN
        label?.visibility = View.INVISIBLE
        val height = side(view)
        val margin = (face.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        size(view, height)
        size(face, height - 2 * margin)
        face.show(state, animate && view.isShown)
    }

    private fun size(view: View, height: Int) {
        val lp = view.layoutParams ?: return
        if (height <= 0 || lp.height == height) return
        lp.height = height
        view.layoutParams = lp
    }

    private fun undress(view: View, face: FlymeFace) {
        (view as ViewGroup).removeView(face)
        parts(view).first?.alpha = 1f
        // The name and the height, as the mode and the style of HyperOS want them.
        ReflectHelper.invokeMethod(view, "changeExpand")
        ReflectHelper.invokeMethod(holder(view), "setScaleFactor", PanelLook(view.context).size("scale_factor", 13f))
    }

    private companion object {
        const val FUSE = "fly_tiles"

        const val MUTE = "mute"

        /** Drawn as nothing. A view with an alpha of 0 is not there for TalkBack. */
        const val HIDDEN = .003f
    }
}

/** What a small tile of Flyme looks like. T is the side of the tile. */
@SuppressLint("ViewConstructor")
internal class FlymeFace(context: Context, private val skin: FlymeSkin) : View(context) {
    private val look = PanelLook(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = FlymeDraw.weight(400)
    }

    /** Ground, picture and name */
    private val fade = FlymeFade(this, 3)
    private var spec: String? = null
    private var generation = -1

    /** Flyme's name for the picture, and the picture. */
    private var art: String? = null
    private var own: Drawable? = null
    private var level = -1
    private var film: FlymeFilm? = null
    private var filmAt = 0L
    private var picture: Drawable? = null
    private var name = ""
    private var fitted = ""

    /** How much of the name is there, 0 to 1. */
    private var named = if (skin.noLabels) 0f else 1f
    private var goal = named
    private var run: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
    }

    fun show(state: Any, animate: Boolean) {
        val next = ReflectHelper.getFieldValue<String>(state, "spec").orEmpty()
        val isSame = next == spec && generation == skin.generation
        // Flyme has one tile for all that the ringer can do, which is never off.
        val ringer = if (next == "mute" && skin.glyphs.has("bell")) skin.ringer.state(context) else -1
        val nextArt = if (ringer >= 0) RINGER[ringer] else FlymeFiles.nameOf(next)
        val nextLevel = if (ringer >= 0) 2 else ReflectHelper.getFieldValue<Int>(state, "state") ?: 0
        if (!isSame) film = null
        else if (nextArt != art || nextLevel != level) {
            film = skin.film(next, if (ringer >= 0) nextArt.orEmpty() else nextArt + if (nextLevel == 2) "_on" else "_off")
            filmAt = SystemClock.uptimeMillis()
        }
        if (!isSame || nextArt != art) own = nextArt?.let { skin.glyphs.still(context, it) }
        spec = next
        generation = skin.generation
        art = nextArt
        level = nextLevel
        picture = own ?: skin.picture(state)
        val colors = FlymeColors(context)
        when (level) {
            2 -> fade.show(animate && isSame, if (next in YELLOW) colors.yellow else colors.blue, WHITE, WHITE)
            1 -> fade.show(animate && isSame, colors.card, colors.iconOff, colors.nameOff)
            else -> fade.show(animate && isSame, colors.card, colors.iconNone, colors.nameNone)
        }
        name = (if (ringer >= 0) skin.word(RINGER[ringer]) else null) ?: ReflectHelper.getFieldValue<CharSequence>(state, "label")?.toString().orEmpty()
        fit()
        label(if (skin.noLabels) 0f else 1f, animate && isSame)
        invalidate()
    }

    private fun fit() {
        val metrics = resources.displayMetrics
        ink.textSize = minOf(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 10f, metrics), look.dp(13f))
        fitted = TextUtils.ellipsize(name, ink, look.dp(56f), TextUtils.TruncateAt.END).toString()
    }

    private fun label(to: Float, animate: Boolean) {
        if (to == goal && (animate || run == null)) return
        goal = to
        run?.cancel()
        run = null
        if (!animate) {
            named = to
            return
        }
        run = ValueAnimator.ofFloat(named, to).apply {
            duration = 210
            addUpdateListener {
                named = it.animatedValue as Float
                if (it.animatedFraction >= 1f) run = null
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val t = height.toFloat()
        val corner = look.dp(FlymeSkin.CORNER)
        paint.color = fade[0]
        canvas.drawRoundRect(0f, 0f, w, t, corner, corner, paint)

        val isLarge = resources.configuration.fontScale > 1.18f
        val metrics = ink.fontMetrics
        val bottom = t * (1f - if (isLarge) .13f else .16f) - metrics.descent
        val top = bottom + metrics.ascent
        if (named > 0f && fitted.isNotEmpty()) {
            ink.color = fade[2]
            ink.alpha = (ink.alpha * named).toInt()
            canvas.drawText(fitted, w / 2, bottom, ink)
        }

        // In the middle of the room above the name, and without the name in the middle of the tile
        val above = (t * (if (isLarge) .06f else .08f) + top) / 2
        val y = t / 2 + (above - t / 2) * named
        // The pictures of HyperOS fill their field.
        val (wide, high) = if (own == null) 22f to 22f else FlymeFiles.field(art.orEmpty())
        film?.let {
            if (it.draw(canvas, SystemClock.uptimeMillis() - filmAt, w / 2, y, look.dp(high), fade[1])) return postInvalidateOnAnimation()
            film = null
        }
        val it = picture ?: return
        val dx = look.dp(wide / 2)
        val dy = look.dp(high / 2)
        it.setBounds((w / 2 - dx).toInt(), (y - dy).toInt(), (w / 2 + dx).toInt(), (y + dy).toInt())
        it.setTint(fade[1])
        it.draw(canvas)
    }

    override fun hasOverlappingRendering() = false

    private companion object {
        const val WHITE = -1

        /** The ones that are yellow when they are on */
        val YELLOW = setOf("autobrightness", "batterysaver", "powersaver", "papermode", "flashlight")

        /** The pictures and the words for silent, vibrating and ringing */
        val RINGER = listOf("mute", "shake", "bell")
    }
}
