package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy

/**
 * Wi-Fi, mobile data and Bluetooth below each other in one card. Each row is the tile of HyperOS: it says what the row
 * shows, and gets the taps and long presses, so the details open as they do from a tile.
 */
internal class NetworkCard(private val loader: ClassLoader) : CcCard {
    private class Row(val spec: String, val record: Any, val tile: Any) {
        var line: View? = null
        /** The icon of HyperOS, or [Disc] where it cannot be made. */
        var icon: View? = null
        var title: TextView? = null
        var status: TextView? = null
        var callback: Any? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private val callbackType by lazy { loader.loadClass("com.android.systemui.plugins.qs.QSTile\$Callback") }
    private var rows = emptyList<Row>()
    private var controllers: Pair<Any?, Any?> = null to null

    /** Made by the card because no list has it. */
    private var own: Any? = null
    private var holder: Any? = null
    private var opened: Row? = null
    private var listening = false

    override fun type() = 7340102
    override fun icon(): Any? = (opened ?: rows.firstOrNull())?.icon.takeIf { it !is Disc }
    override fun corner() = rows.firstOrNull()?.line?.let { PanelLook(it.context).size("control_center_universal_corner_radius", 24f) } ?: 0f

    /** Where the tiles come from: the controller of the cards and the one of the other tiles. */
    fun source(cards: Any?, tiles: Any?) {
        controllers = cards to tiles
    }

    private fun record(spec: String): Any? {
        val (cards, tiles) = controllers
        ReflectHelper.invokeMethod(cards, "getTile", spec)?.let { return it }
        (ReflectHelper.invokeMethod(tiles, "getAddedTiles") as? List<*>)?.firstOrNull { ReflectHelper.invokeMethod(it, "getSpec") == spec }?.let { return it }
        own?.takeIf { ReflectHelper.invokeMethod(it, "getSpec") == spec }?.let { return it }
        val controller = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(cards, "qsController"), "get")
        val tile = ReflectHelper.invokeMethod(controller, "createTile", spec) ?: return null
        return ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(cards, "recordFactory"), "create", tile, true)
            ?.also { ReflectHelper.invokeMethod(it, "addCallback"); own = it }
    }

    override fun create(parent: ViewGroup): View = LinearLayout(parent.context).apply {
        val look = PanelLook(context)
        orientation = LinearLayout.VERTICAL
        look.place(this)
        (layoutParams as ViewGroup.MarginLayoutParams).height = look.size("control_center_universal_2_rows_size", 157f).toInt()
        look.ground(this)
    }

    override fun bind(view: View, holder: Any) {
        if (this.holder === holder && rows.isNotEmpty() && (view as ViewGroup).childCount == rows.size) return rows.forEach(::show)
        release()
        this.holder = holder
        val box = view as LinearLayout
        val look = PanelLook(box.context)
        box.setPadding(0, look.dp(8f).toInt(), 0, look.dp(8f).toInt())
        rows = SPECS.mapNotNull { spec ->
            val record = record(spec) ?: return@mapNotNull null
            Row(spec, record, ReflectHelper.invokeMethod(record, "getTile") ?: return@mapNotNull null)
        }
        for (row in rows) {
            box.addView(line(row, look), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            ReflectHelper.invokeMethod(row.record, "setHolder", holder)
            row.callback = watch(row).also { ReflectHelper.invokeMethod(row.tile, "addCallback", it) }
            show(row)
        }
        if (listening) for (row in rows) ReflectHelper.invokeMethod(row.record, "setListening", true)
    }

    private fun watch(row: Row): Any = Proxy.newProxyInstance(loader, arrayOf(callbackType)) { proxy, method, args ->
        when (method.name) {
            "onStateChanged" -> { main.post { if (row in rows) show(row) }; null }
            "getCallbackType" -> type()
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "NetworkCard"
            else -> null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun line(row: Row, look: PanelLook): View {
        val context = look.context
        val full = TileIcon.side(look)
        val icon = TileIcon.make(loader, controllers.first, context)
        row.icon = icon
        val circle = look.dp(37f)
        return LinearLayout(context).apply {
            row.line = this
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(look.dp(12.5f).toInt(), 0, look.dp(10f).toInt(), 0)
            clipChildren = false
            addView(FrameLayout(context).apply {
                clipChildren = false
                // The tile as it is, only smaller, so that its colours and its glass stay right.
                addView(icon, FrameLayout.LayoutParams(full.toInt(), full.toInt(), Gravity.CENTER).apply {
                    val out = ((circle - full) / 2).toInt()
                    setMargins(out, out, out, out)
                })
                icon.scaleX = circle / full
                icon.scaleY = circle / full
            }, LinearLayout.LayoutParams(circle.toInt(), circle.toInt()))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                row.title = label(look, "TextAppearance.QS.CardTitle", 15f).also(::addView)
                row.status = label(look, "TextAppearance.QS.CardSubTitle", 12f).also(::addView)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = look.dp(6f).toInt() })
            setOnClickListener { press(row, false) }
            setOnLongClickListener { press(row, true); true }
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> v.animate().scaleX(.96f).scaleY(.96f).setDuration(120).start()
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
                }
                false
            }
        }
    }

    private fun label(look: PanelLook, style: String, size: Float) = TextView(look.context).apply {
        look.style(style).takeIf { it != 0 }?.let(::setTextAppearance)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size)
        includeFontPadding = false
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = 1
    }

    private fun press(row: Row, long: Boolean) {
        opened = row
        (row.icon ?: return).performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
        val state = ReflectHelper.invokeMethod(row.tile, "getState")
        val controller = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controllers.first, "qsController"), "get")
        val details = long && ReflectHelper.getFieldValue<Boolean>(state, "dualTarget") == true &&
            ReflectHelper.invokeMethod(controller, "getLongClickToDetail") == true
        ReflectHelper.invokeMethod(row.tile, if (details) "secondaryClick" else if (long) "longClick" else "click")
    }

    private fun show(row: Row) {
        val state = ReflectHelper.invokeMethod(row.tile, "getState") ?: return
        val icon = row.icon
        val look = PanelLook(icon?.context ?: return)
        TileIcon.show(icon, state)
        val on = ReflectHelper.getFieldValue<Int>(state, "state") ?: 0
        val passing = ReflectHelper.getFieldValue<Boolean>(state, "isTransient") == true
        val connected = ReflectHelper.invokeMethod(row.tile, "isConnected") == true
        val second = ReflectHelper.getFieldValue<CharSequence>(state, "secondaryLabel")
        // The words of the big tiles of HyperOS
        val text = if (row.spec == "cell" && !second.isNullOrBlank()) second else look.text("qs_control_big_tile_state_" + when {
            passing && on == 2 -> "opening"
            passing && on == 1 -> "closing"
            connected && on == 2 -> "connected"
            on == 2 -> if (row.spec == "cell") "opened" else "disconnected"
            on == 1 -> "closed"
            else -> "unavailable"
        })
        val kind = if (on == 0) "unavailable" else "disabled"
        put(row.title, ReflectHelper.getFieldValue<CharSequence>(state, "label"), look.color("qs_card_primary_text_${kind}_color", 0xFFFFFFFF.toInt()))
        put(row.status, text, look.color("qs_card_secondary_text_${kind}_color", 0x99FFFFFF.toInt()))
        row.line?.contentDescription = ReflectHelper.getFieldValue<CharSequence>(state, "contentDescription") ?: "${row.title?.text}, $text"
    }

    private fun put(view: TextView?, text: CharSequence?, color: Int) {
        view ?: return
        view.setTextColor(color)
        if (view.text?.toString() != text?.toString()) view.text = text
        view.isSelected = true
    }

    override fun refresh(view: View) {
        PanelLook(view.context).ground(view)
        for (row in rows) {
            row.icon?.let(TileIcon::refresh)
            show(row)
        }
    }

    override fun listen(on: Boolean) {
        listening = on
        for (row in rows) ReflectHelper.invokeMethod(row.record, "setListening", on)
    }

    /** Gives the tiles back, as they may have to show themselves again. */
    fun release() {
        for (row in rows) {
            row.callback?.let { ReflectHelper.invokeMethod(row.tile, "removeCallback", it) }
            if (ReflectHelper.invokeMethod(row.record, "getHolder") === holder) runCatching {
                row.record.javaClass.methods.first { it.name == "setHolder" }.invoke(row.record, null)
            }
            (row.line?.parent as? ViewGroup)?.removeView(row.line)
        }
        rows = emptyList()
        holder = null
        opened = null
    }

    companion object {
        val SPECS = listOf("wifi", "cell", "bt")
    }
}
