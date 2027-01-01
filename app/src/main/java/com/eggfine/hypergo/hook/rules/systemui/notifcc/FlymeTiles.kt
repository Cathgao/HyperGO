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
import android.widget.ImageView
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import java.util.Collections
import java.util.WeakHashMap

/**
 * The small tiles: filled completely, with the picture and the name inside.
 *
 * Only a view is laid into the tile of HyperOS. That tile keeps the taps, the long presses, the haptics, the scale while
 * it is touched and everything that TalkBack reads. While the tiles are edited it also keeps its badge, which only gets
 * another picture and another place, and what a tap on either of them does.
 */
internal class FlymeTiles(private val skin: FlymeSkin) {
    /** Every small tile of the panel */
    private val tiles: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val badges = FlymeBadges(::mark, ::unmark)

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        val tile = ReflectHelper.loadClassOrNull(skin.loader, "miui.systemui.controlcenter.qs.tileview.QSTileItemView", skin.module) ?: return
        skin.after(handles, tile, "updateState", 3) { view, chain -> sync(view as View, chain.getArg(2) == true) }
        skin.after(handles, tile, "onModeChanged", 2) { view, chain -> sync(view as View, chain.getArg(1) == true) }
        for ((method, count) in listOf("onStyleChanged" to 1, "onTextModeChanged" to 2, "onConfigurationChanged" to 1, "updateSize" to 0)) {
            skin.after(handles, tile, method, count) { view, _ -> sync(view as View, false) }
        }
        // What only matters while the tiles are edited
        for (method in listOf("updateAdded", "updateRemovable", "updateCustomizeState")) {
            skin.after(handles, tile, method, 2) { view, chain -> if (skin.active() && mode(view as View) == EDIT) sync(view, chain.getArg(1) == true) }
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
                if (view != null && FlymeFace.of(view) != null) chain.proceed(arrayOf<Any?>(press(view))) else chain.proceed()
            }?.let(handles::add)
        }
        skin.loosen(ReflectHelper.loadClassOrNull(skin.loader, FlymeSkin.PANEL + "MainPanelContent"), "onSpreadChange")
    }

    fun refresh() {
        for (view in tiles.toList()) sync(view, true)
    }

    private fun mode(view: View) = ReflectHelper.getFieldValue<Enum<*>>(view, "mode")?.name

    private fun press(view: View) = (if (mode(view) == EDIT) .05f else .1f) * maxOf(view.width, view.height, side(view))

    /** The height of a tile with the room around it, which is as wide as it is high. */
    private fun side(view: View) = ReflectHelper.getFieldValue<Int>(view, "containerHeight") ?: 0

    private fun holder(view: View) = ReflectHelper.invokeMethod(view, "getTouchAnimator")

    private fun wanted(view: View): Boolean = skin.active() && !SafeModeFuse.isTripped(FUSE) &&
        mode(view).let { it == "NORMAL" || it == EDIT && !SafeModeFuse.isTripped(EDIT_FUSE) } &&
        skin.suits(ReflectHelper.getFieldValue<Any>(view, "style"))

    private fun sync(view: View, animate: Boolean) {
        // The panel of the brightness has such tiles as well, which nobody presses for the main panel.
        if (view !in tiles) {
            if (holder(view)?.javaClass?.simpleName != "QSItemViewHolder") return
            tiles += view
        }
        val worn = FlymeFace.of(view)
        try {
            val isWanted = wanted(view)
            // A view that showed a tile to be added may be used again for one of the panel, of which nothing is known yet.
            if (!isWanted || edit(view) == FlymeFace.Edit.NOT) badges.sync(view, FlymeFace.Edit.NOT)
            if (!isWanted) {
                if (worn != null) undress(view, worn)
                return
            }
            val states = states(view).ifEmpty { return }
            show(view, worn ?: dress(view as ViewGroup), states, animate)
        } catch (error: Throwable) {
            skin.warn("tile", error)
            // Without the editor the tiles can still be those of Flyme.
            val isOver = SafeModeFuse.recordFailure(skin.module, if (mode(view) == EDIT) EDIT_FUSE else FUSE, error)
            for (other in if (isOver) tiles.toList() else listOf(view)) FlymeFace.of(other)?.let { runCatching { undress(other, it) } }
        }
    }

    private fun edit(view: View) = FlymeFace.Edit.of(mode(view), ReflectHelper.getFieldValue<Boolean>(view, "added"))

    private fun states(view: View): List<Any> =
        edit(view).states(ReflectHelper.getFieldValue<Any>(view, "state")) { ReflectHelper.getFieldValue<Any>(view, "customizeState") }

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

    private fun show(view: View, face: FlymeFace, states: List<Any>, animate: Boolean) {
        val (icon, label) = parts(view)
        // TalkBack reads the icon, and only as long as it is not quite invisible.
        checkNotNull(icon).alpha = HIDDEN
        label?.visibility = View.INVISIBLE
        val height = side(view)
        val margin = (face.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        size(view, height)
        size(face, height - 2 * margin)
        val edit = edit(view)
        badges.sync(view, edit)
        val isOther = (face.edit == FlymeFace.Edit.NOT) != (edit == FlymeFace.Edit.NOT)
        face.show(states, edit, animate && view.isShown)
        if (isOther) ReflectHelper.invokeMethod(holder(view), "setScaleFactor", press(view))
    }

    private fun badge(view: View) = ReflectHelper.getFieldValue<ImageView>(ReflectHelper.invokeMethod(view, "getBinding"), "mark")

    /** HyperOS shows and hides it, and puts its own picture back whenever the tile goes from one list to the other. */
    private fun mark(view: View, isAdded: Boolean) {
        val mark = badge(view) ?: return
        val look = PanelLook(view.context)
        if ((mark.drawable as? FlymeBadge)?.isAdded != isAdded) mark.setImageDrawable(FlymeBadge(isAdded))
        val margin = look.size("control_center_universal_margin", 7f).toInt()
        place(mark, look.dp(FlymeBadge.SIDE).toInt(), margin - look.dp(FlymeBadge.BEYOND).toInt())
    }

    /** The picture may be that of HyperOS again by now, but the size and the place are not. */
    private fun unmark(view: View) {
        val mark = badge(view) ?: return
        val look = PanelLook(view.context)
        (mark.drawable as? FlymeBadge)?.let { ours ->
            look.drawable(if (ours.isAdded) "ic_qs_tile_mark_remove" else "ic_qs_tile_mark_add")?.let(mark::setImageDrawable)
        }
        place(mark, look.size("qs_tile_item_edit_mark_size", 26f).toInt(), look.size("qs_tile_item_edit_margin", 3.67f).toInt())
    }

    private fun place(mark: View, side: Int, margin: Int) {
        val lp = mark.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (lp.width == side && lp.topMargin == margin && lp.marginEnd == margin) return
        lp.width = side
        lp.height = side
        lp.topMargin = margin
        lp.marginEnd = margin
        mark.layoutParams = lp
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
        badges.sync(view, FlymeFace.Edit.NOT)
        // The name and the height, as the mode and the style of HyperOS want them.
        ReflectHelper.invokeMethod(view, "changeExpand")
        ReflectHelper.invokeMethod(holder(view), "setScaleFactor", PanelLook(view.context).size("scale_factor", 13f))
    }

    private companion object {
        const val FUSE = "fly_tiles"
        const val EDIT_FUSE = "fly_tiles_edit"
        const val EDIT = "EDIT"

        const val MUTE = "mute"

        /** Drawn as nothing. A view with an alpha of 0 is not there for TalkBack. */
        const val HIDDEN = .003f
    }
}

/** Remembers of which tiles the badge was changed, as neither the tile nor the badge itself tells for sure. */
internal class FlymeBadges<T : Any>(private val mark: (T, isAdded: Boolean) -> Unit, private val unmark: (T) -> Unit) {
    private val marked: MutableSet<T> = Collections.newSetFromMap(WeakHashMap())

    fun sync(tile: T, edit: FlymeFace.Edit) {
        if (edit != FlymeFace.Edit.NOT) {
            // First of all, as it may fail half way.
            marked += tile
            mark(tile, edit == FlymeFace.Edit.ADDED)
        } else if (marked.remove(tile)) unmark(tile)
    }
}

/** What a small tile of Flyme looks like. T is the side of the tile. */
@SuppressLint("ViewConstructor")
internal class FlymeFace(context: Context, private val skin: FlymeSkin) : View(context) {
    /** Whether the tile is edited, and whether it is in the panel then or one of those below that can be added */
    enum class Edit {
        NOT, ADDED, OFFERED;

        /**
         * Flyme leaves the tiles of the panel as they are while it is edited. One that cannot be used at the moment can be
         * moved nevertheless, and one that is not in the panel is never on.
         */
        fun level(now: Int): Int = when (this) {
            NOT -> now
            ADDED -> now.coerceAtLeast(1)
            OFFERED -> 1
        }

        /** What the tile says, and what the editor of HyperOS found out about it, which is all there is about one that was never added. */
        fun states(own: Any?, listed: () -> Any?): List<Any> = when (this) {
            NOT -> listOfNotNull(own)
            ADDED -> listOfNotNull(own, listed())
            OFFERED -> listOfNotNull(listed(), own)
        }

        companion object {
            fun of(mode: String?, isAdded: Boolean?): Edit = if (mode != "EDIT") NOT else if (isAdded == false) OFFERED else ADDED
        }
    }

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
    var edit = Edit.NOT
        private set

    /** The colour of the tile at the moment */
    val ground: Int get() = fade[0]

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

    /** The first of [states] counts, and the others only for what it does not say. */
    fun show(states: List<Any>, edit: Edit, animate: Boolean) {
        this.edit = edit
        fun words(field: String) = states.firstNotNullOfOrNull { ReflectHelper.getFieldValue<CharSequence>(it, field)?.takeIf(CharSequence::isNotBlank) }?.toString().orEmpty()
        val next = words("spec")
        val isSame = next == spec && generation == skin.generation
        // Flyme has one tile for all that the ringer can do, which is never off.
        val ringer = if (next == "mute" && skin.glyphs.has("bell")) skin.ringer.state(context) else -1
        val nextArt = if (ringer >= 0) RINGER[ringer] else FlymeFiles.nameOf(next)
        val nextLevel = edit.level(if (ringer >= 0) 2 else ReflectHelper.getFieldValue<Int>(states.first(), "state") ?: 0)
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
        picture = own ?: states.firstNotNullOfOrNull(skin::picture)
        val colors = FlymeColors(context)
        when (level) {
            2 -> fade.show(animate && isSame, if (next in YELLOW) colors.yellow else colors.blue, WHITE, WHITE)
            1 -> fade.show(animate && isSame, colors.card, colors.iconOff, colors.nameOff)
            else -> fade.show(animate && isSame, colors.card, colors.iconNone, colors.nameNone)
        }
        name = (if (ringer >= 0) skin.word(RINGER[ringer]) else null) ?: words("label")
        fit()
        // Nobody could tell the tiles that can be added apart without their names.
        label(if (skin.noLabels && edit == Edit.NOT) 0f else 1f, animate && isSame)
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
        val corner = look.dp(FlymeSkin.CORNER)
        paint.color = ground
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner, paint)
        write(canvas)
    }

    /** The picture and the name, without the ground */
    fun write(canvas: Canvas) {
        val w = width.toFloat()
        val t = height.toFloat()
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

    companion object {
        private const val WHITE = -1

        /** The view that lies in a tile of HyperOS, if there is one */
        fun of(tile: View?) = (tile as? ViewGroup)?.getChildAt(0) as? FlymeFace

        /** The ones that are yellow when they are on */
        private val YELLOW = setOf("autobrightness", "batterysaver", "powersaver", "papermode", "flashlight")

        /** The pictures and the words for silent, vibrating and ringing */
        private val RINGER = listOf("mute", "shake", "bell")
    }
}
