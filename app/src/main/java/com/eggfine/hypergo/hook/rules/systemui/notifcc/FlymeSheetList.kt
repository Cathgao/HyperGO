package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Array as ReflectArray

/**
 * The rows on Flyme's sheets, see [FlymeSheets]. They belong to System UI and not to the plugin with the control centre, so
 * this is installed once, no matter how often the plugin is loaded.
 *
 * HyperOS fills the rows and gets the taps. Here they are dressed after that, by the layouts of Flyme's connectivity
 * settings: `access_point_view_dialog` for networks, and `qs_detail_item` for everything else.
 */
internal object FlymeSheetList {
    private const val LIST = "com.android.systemui.qs.QSDetailContent"
    private const val TICK = "hypergo_tick"
    private const val SWITCH = "hypergo_switch"

    enum class Kind(val suffix: String) { WIFI("Wifi"), CELL("Cellular"), BT("Bluetooth") }

    @Volatile private var skin: FlymeSkin? = null
    private var isInstalled = false

    fun install(skin: FlymeSkin, handles: MutableList<XposedInterface.HookHandle>) {
        this.skin = skin
        val app = ReflectHelper.currentApplication() ?: return
        if (isInstalled || app.packageName != "com.android.systemui") return
        fun type(name: String) = ReflectHelper.loadClassOrNull(app.classLoader, LIST + name, skin.module)
        val list = type("") ?: return
        val adapter = type("\$Adapter") ?: return
        val holder = type("\$ItemHolder") ?: return
        val item = type("\$Item") ?: return
        val int = Int::class.javaPrimitiveType!!
        val bind = ReflectHelper.findMethodExactOrR8(adapter, "onBindViewHolder", holder, int) ?: return skin.warn("missing=onBindViewHolder")
        val change = adapter.declaredMethods.firstOrNull { it.name == "onBindViewHolder" && it.parameterCount == 3 }
        skin.loosen(adapter, "onBindViewHolder")
        for ((name, method) in listOf("bind" to bind, "change" to change)) ReflectHelper.hookAfter(skin.module, "fly_sheet_$name", method ?: continue) { chain, _ ->
            bound(chain.thisObject, chain.getArg(0), chain.getArg(1) as Int)
        }?.let(handles::add)

        val items = ReflectArray.newInstance(item, 0).javaClass
        val heading = type("\$TextDividerItem")
        val fill = ReflectHelper.findMethodExactOrR8(list, "handleSetItems", items)
        if (heading != null && fill != null) {
            skin.loosen(list, "access\$handleSetItems")
            skin.loosen(type("\$uiHandler\$1"), "handleMessage")
            ReflectHelper.hookSafe(skin.module, "fly_sheet_items", fill) { chain ->
                val sorted = runCatching { sorted(chain.thisObject, chain.getArg(0) as? Array<*>, item, heading) }.getOrNull()
                if (sorted == null) chain.proceed() else chain.proceed(arrayOf(sorted))
            }?.let(handles::add)
        }
        isInstalled = true
    }

    private fun kind(list: Any?): Kind? {
        val suffix = ReflectHelper.getFieldValue<String>(list, "suffix")
        return Kind.entries.firstOrNull { it.suffix == suffix }
    }

    private fun kindOf(item: Any?) = item?.javaClass?.name?.substringAfterLast('$')

    // region What is listed

    private fun sorted(list: Any?, items: Array<*>?, type: Class<*>, heading: Class<*>): Any? {
        val skin = skin?.takeIf { it.active() } ?: return null
        val kind = kind(list) ?: return null
        val make = heading.declaredConstructors.firstOrNull { it.parameterCount == 1 }?.apply { isAccessible = true } ?: return null
        val now = arrange(
            kind, items?.filterNotNull() ?: return null, { kindOf(it) == "SelectableItem" },
            { ReflectHelper.getFieldValue<Boolean>(it, "selectable") == true }
        ) { word -> skin.word(word)?.let { make.newInstance(it) } } ?: return null
        val result = ReflectArray.newInstance(type, now.size)
        now.forEachIndexed { index, it -> ReflectArray.set(result, index, it) }
        return result
    }

    /**
     * Flyme has a heading above the networks it knows, of which the one in use is the first, and one above the others.
     * Above all Bluetooth devices it says that they are paired. The headings of HyperOS go. Null leaves the list as it is.
     */
    fun <T : Any> arrange(kind: Kind, items: List<T>, isRow: (T) -> Boolean, isKnown: (T) -> Boolean, heading: (String) -> T?): List<T>? {
        val rows = items.filter(isRow)
        if (rows.isEmpty()) return null
        return when (kind) {
            Kind.CELL -> null
            Kind.BT -> listOf(heading("paired") ?: return null) + rows
            Kind.WIFI -> {
                val (known, others) = rows.partition(isKnown)
                buildList {
                    if (known.isNotEmpty()) add(heading("saved") ?: return null)
                    addAll(known)
                    if (others.isNotEmpty()) add(heading("nearby") ?: return null)
                    addAll(others)
                }
            }
        }
    }

    // endregion

    // region How it looks

    /** The list itself, and what it shows while it is empty */
    fun dress(list: View, colors: FlymeColors) {
        if (kind(list) == null) return
        val look = PanelLook(list.context)
        list.setPadding(0, 0, 0, 0)
        ReflectHelper.getFieldValue<View>(list, "itemList")?.isScrollbarFadingEnabled = true
        ReflectHelper.getFieldValue<ImageView>(list, "emptyIcon")?.let {
            size(it, look.dp(80f).toInt())
            it.imageTintList = ColorStateList.valueOf(colors.empty)
        }
        ReflectHelper.getFieldValue<TextView>(list, "emptyText")?.let {
            put(it, 14f, 400, colors.faint)
            it.alpha = 1f
            (it.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = look.dp(8f).toInt()
        }
    }

    private fun bound(adapter: Any?, holder: Any?, position: Int) {
        val skin = skin?.takeIf { it.active() } ?: return
        val list = ReflectHelper.getFieldValue<Any>(adapter, "this\$0")
        val kind = kind(list) ?: return
        val view = ReflectHelper.getFieldValue<View>(holder, "itemView") ?: return
        val item = ReflectHelper.getFieldValue<Array<*>>(list, "items")?.getOrNull(position)
        val colors = FlymeColors(view.context)
        when (kindOf(holder)) {
            "SelectableItemHolder" -> row(skin, view as LinearLayout, holder, item, kind, colors)
            "ToggleItemHolder" -> toggle(skin, view as LinearLayout, holder, colors)
            "TextDividerItemHolder" -> heading(view as TextView, kind, colors)
        }
    }

    private fun row(skin: FlymeSkin, view: LinearLayout, holder: Any?, item: Any?, kind: Kind, colors: FlymeColors) {
        val look = PanelLook(view.context)
        fun px(dp: Float) = look.dp(dp).toInt()
        val isNetwork = kind == Kind.WIFI
        val isChosen = ReflectHelper.getFieldValue<Boolean>(item, "selected") == true
        bare(skin, view, if (isNetwork) px(12f) else 0, if (isNetwork) px(4f) else 0, if (isNetwork) px(14f) else px(24f))
        view.minimumHeight = px(if (isNetwork) 66f else 73.5f)
        if (isNetwork && isChosen) view.background = InsetDrawable(FlymeDraw.ground(colors.chosen, look.dp(6f)), 0, px(2f), 0, px(2f))

        ReflectHelper.getFieldValue<ImageView>(holder, "icon")?.let {
            size(it, px(if (isNetwork) 24f else 28f))
            (it.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = if (isNetwork) 0 else px(1f)
            it.imageTintList = ColorStateList.valueOf(colors.ink)
        }
        val title = ReflectHelper.getFieldValue<TextView>(holder, "title")
        (title?.parent as? View)?.let { texts ->
            (texts.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                marginStart = px(if (isNetwork) 10f else 6f)
                topMargin = px(if (isNetwork) 12f else 8f)
                bottomMargin = topMargin
            }
        }
        texts(title, listOf(ReflectHelper.getFieldValue(holder, "summary"), ReflectHelper.getFieldValue(holder, "secondarySummary")), colors)

        // HyperOS marks a network that asks for a password at the end of the row, Flyme on its picture.
        val mark = ReflectHelper.getFieldValue<ImageView>(holder, "icon2")
        if (isNetwork && mark?.visibility == View.VISIBLE) {
            mark.visibility = View.GONE
            ReflectHelper.getFieldValue<ImageView>(holder, "icon")?.let { it.setImageDrawable(LockedPicture(it.drawable ?: return@let)) }
        }
        tick(view, isChosen, px(if (isNetwork) 24f else 28f), colors)
        view.requestLayout()
    }

    private fun toggle(skin: FlymeSkin, view: LinearLayout, holder: Any?, colors: FlymeColors) {
        val look = PanelLook(view.context)
        bare(skin, view, 0, 0, look.dp(24f).toInt())
        view.minimumHeight = look.dp(73.5f).toInt()
        texts(ReflectHelper.getFieldValue(holder, "title"), listOf(ReflectHelper.getFieldValue(holder, "summary")), colors)
        val button = ReflectHelper.getFieldValue<CompoundButton>(holder, "toggle") ?: return
        val switch = view.findViewWithTag<FlymeSwitch>(SWITCH) ?: FlymeSwitch(view.context).also {
            it.tag = SWITCH
            view.addView(it, LinearLayout.LayoutParams(look.dp(40f).toInt(), look.dp(22f).toInt()).apply { marginStart = look.dp(16f).toInt() })
        }
        switch.follow(button, colors)
        view.requestLayout()
    }

    private fun heading(view: TextView, kind: Kind, colors: FlymeColors) {
        val look = PanelLook(view.context)
        val side = look.dp(if (kind == Kind.WIFI) 20f else 24f).toInt()
        put(view, 13f, 500, colors.faint)
        view.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        view.setPaddingRelative(side, if (kind == Kind.WIFI) look.dp(18f).toInt() else 0, side, if (kind == Kind.WIFI) look.dp(8f).toInt() else 0)
        (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.height = if (kind == Kind.WIFI) ViewGroup.LayoutParams.WRAP_CONTENT else look.dp(34f).toInt()
            it.marginStart = 0
            it.marginEnd = 0
            it.topMargin = 0
            it.bottomMargin = 0
            view.layoutParams = it
        }
    }

    /** Takes away the plate of HyperOS, and what blurs behind it. */
    private fun bare(skin: FlymeSkin, view: View, beside: Int, above: Int, inside: Int) {
        skin.plain(view)
        view.background = null
        view.clipToOutline = false
        view.outlineProvider = ViewOutlineProvider.BACKGROUND
        view.setPaddingRelative(inside, 0, inside, 0)
        (view.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
            marginStart = beside
            marginEnd = beside
            topMargin = above
            bottomMargin = above
        }
    }

    private fun texts(title: TextView?, below: List<TextView?>, colors: FlymeColors) {
        title?.let {
            put(it, 17f, 500, colors.ink)
            it.maxLines = 1
            it.ellipsize = TextUtils.TruncateAt.END
        }
        for (it in below.filterNotNull()) {
            put(it, 12f, 400, colors.faint)
            (it.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = PanelLook(it.context).dp(3f).toInt()
        }
    }

    private fun put(view: TextView, size: Float, weight: Int, color: Int) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        view.typeface = FlymeDraw.weight(weight)
        view.setTextColor(color)
    }

    private fun size(view: View, side: Int) {
        val lp = view.layoutParams ?: return
        if (lp.width == side && lp.height == side) return
        lp.width = side
        lp.height = side
        view.layoutParams = lp
    }

    private fun tick(view: LinearLayout, isChosen: Boolean, side: Int, colors: FlymeColors) {
        val old = view.findViewWithTag<ImageView>(TICK)
        if (old == null && !isChosen) return
        val tick = old ?: ImageView(view.context).also {
            it.tag = TICK
            it.setImageDrawable(TickPicture())
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            view.addView(it, LinearLayout.LayoutParams(side, side).apply { marginStart = PanelLook(view.context).dp(4f).toInt() })
        }
        size(tick, side)
        tick.imageTintList = ColorStateList.valueOf(colors.discOn)
        tick.visibility = if (isChosen) View.VISIBLE else View.GONE
    }

    // endregion
}

/** Something plain that is drawn in one colour. */
private abstract class PlainPicture : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
        invalidateSelf()
    }

    override fun setTintList(tint: ColorStateList?) {
        paint.color = tint?.defaultColor ?: 0xFF000000.toInt()
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Says which row is in use. */
private class TickPicture : PlainPicture() {
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val unit = bounds.width() / 28f
        fun x(at: Float) = bounds.left + at * unit
        fun y(at: Float) = bounds.top + at * unit
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.6f * unit
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        path.rewind()
        path.moveTo(x(6.8f), y(14.1f))
        path.lineTo(x(11.4f), y(18.6f))
        path.lineTo(x(22.1f), y(7.8f))
        canvas.drawPath(path, paint)
    }
}

/** The strength of a network with a small lock in the free corner. */
private class LockedPicture(private val signal: Drawable) : PlainPicture() {
    override fun getIntrinsicWidth() = signal.intrinsicWidth
    override fun getIntrinsicHeight() = signal.intrinsicHeight

    override fun setTintList(tint: ColorStateList?) {
        signal.setTintList(tint)
        super.setTintList(tint)
    }

    override fun draw(canvas: Canvas) {
        signal.bounds = bounds
        signal.draw(canvas)
        val unit = bounds.width() / 24f
        fun x(at: Float) = bounds.left + at * unit
        fun y(at: Float) = bounds.top + at * unit
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(x(17.9f), y(17f), x(23.1f), y(20.2f), .6f * unit, .6f * unit, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .9f * unit
        canvas.drawArc(x(19.15f), y(14.9f), x(21.85f), y(17.6f), 180f, 180f, false, paint)
        canvas.drawLine(x(19.15f), y(16.2f), x(19.15f), y(17.3f), paint)
        canvas.drawLine(x(21.85f), y(16.2f), x(21.85f), y(17.3f), paint)
    }
}
