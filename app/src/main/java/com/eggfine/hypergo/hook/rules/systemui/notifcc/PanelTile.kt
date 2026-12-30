package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

/** A tile of HyperOS behind a card. It says what the card shows, and gets the taps. */
internal open class PanelTile(
    private val loader: ClassLoader, private val controllers: () -> Pair<Any?, Any?>, val spec: String, private val type: Int, private val changed: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var record: Any? = null
    private var tile: Any? = null
    private var watch: Any? = null
    private var holder: Any? = null

    /** Made by the card because no list has it. */
    private var own: Any? = null

    /** False where the phone does not know this tile. */
    val isThere: Boolean get() = tile != null

    val state: Any? get() = ReflectHelper.invokeMethod(tile, "getState")

    /** 0 not there, 1 off, 2 on */
    val level: Int get() = ReflectHelper.getFieldValue<Int>(state, "state") ?: 0
    val name: String? get() = ReflectHelper.invokeMethod(tile, "getTileLabel")?.toString()
    val isConnected: Boolean get() = ReflectHelper.invokeMethod(tile, "isConnected") == true

    fun flag(field: String) = ReflectHelper.getFieldValue<Boolean>(state, field) == true
    fun text(field: String) = ReflectHelper.getFieldValue<CharSequence>(state, field)?.takeIf { it.isNotBlank() }

    private fun find(): Any? {
        val (cards, tiles) = controllers()
        ReflectHelper.invokeMethod(cards, "getTile", spec)?.let { return it }
        (ReflectHelper.invokeMethod(tiles, "getAddedTiles") as? List<*>)?.firstOrNull { ReflectHelper.invokeMethod(it, "getSpec") == spec }?.let { return it }
        own?.let { return it }
        val made = ReflectHelper.invokeMethod(controller(), "createTile", spec) ?: return null
        if (ReflectHelper.invokeMethod(made, "isAvailable") == false) {
            ReflectHelper.invokeMethod(made, "destroy")
            return null
        }
        return ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(cards, "recordFactory"), "create", made, true)
            ?.also { ReflectHelper.invokeMethod(it, "addCallback"); own = it }
    }

    private fun controller() = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controllers().first, "qsController"), "get")

    fun attach(holder: Any, listening: Boolean) {
        release()
        val found = find() ?: return
        record = found
        tile = ReflectHelper.invokeMethod(found, "getTile")
        this.holder = holder
        ReflectHelper.invokeMethod(found, "setHolder", holder)
        watch = watcher().also { ReflectHelper.invokeMethod(tile, "addCallback", it) }
        if (listening) listen(true)
    }

    private fun watcher(): Any = Proxy.newProxyInstance(loader, arrayOf(loader.loadClass("com.android.systemui.plugins.qs.QSTile\$Callback"))) { proxy, method, args ->
        when (method.name) {
            "onStateChanged" -> { main.post { if (watch === proxy) changed() }; null }
            "getCallbackType" -> type
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "PanelTile"
            else -> null
        }
    }

    fun listen(on: Boolean) {
        ReflectHelper.invokeMethod(record, "setListening", on)
    }

    /** Somebody touched it just now. */
    protected open fun clicked() = Unit

    fun toggle(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        clicked()
        ReflectHelper.invokeMethod(tile, "click")
    }

    /** The panel with the details, or the page of the settings where the tile has none. */
    fun details(view: View, long: Boolean) {
        view.performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
        val here = flag("dualTarget") && (!long || ReflectHelper.invokeMethod(controller(), "getLongClickToDetail") == true)
        ReflectHelper.invokeMethod(tile, if (here) "secondaryClick" else "longClick")
    }

    /** Gives the tile back, as it may have to show itself again. */
    fun release() {
        watch?.let { ReflectHelper.invokeMethod(tile, "removeCallback", it) }
        val old = record
        if (old != null && ReflectHelper.invokeMethod(old, "getHolder") === holder) runCatching {
            old.javaClass.methods.first { it.name == "setHolder" }.invoke(old, null)
        }
        watch = null
        record = null
        tile = null
        holder = null
    }
}

/** The round picture of a tile as HyperOS draws it, with its colours and its glass, for the cards of the module. */
internal object TileIcon {
    private val made: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    /** Whether [icon] belongs to one of our cards. There it stays round, whatever shape the tiles have. */
    fun isOurs(icon: Any?) = icon in made

    fun side(look: PanelLook) = look.size("qs_tile_item_icon_size", 68f).coerceAtLeast(1f)

    /** [cards] is the controller of the cards of HyperOS, which knows the context of System UI. */
    fun make(loader: ClassLoader, cards: Any?, context: Context): View = runCatching {
        val bool = Boolean::class.javaPrimitiveType
        val system = ReflectHelper.getFieldValue<Context>(cards, "sysUIContext") ?: context
        loader.loadClass("miui.systemui.controlcenter.qs.tileview.QSTileItemIconView")
            .getConstructor(Context::class.java, Context::class.java, bool, bool).newInstance(context, system, false, false) as View
    }.onFailure { android.util.Log.w("HyperGO-CcGrid", "tile icon", it) }.getOrElse { Disc(context) }.also { made += it }

    fun show(icon: View, state: Any) {
        if (icon is Disc) icon.show(state) else ReflectHelper.invokeMethod(icon, "updateIcon", state, icon.isShown, true, false, false)
    }

    /** Colours, sizes or the material have changed. */
    fun refresh(icon: View) {
        if (icon !is Disc) ReflectHelper.invokeMethod(icon, "updateResources")
    }
}

/** A plain round switch with the picture of the tile. */
internal class Disc(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var picture: Drawable? = null
    private var on = false

    fun show(state: Any) {
        on = ReflectHelper.getFieldValue<Int>(state, "state") == 2
        val icon = ReflectHelper.getFieldValue<Any>(state, "icon")
        picture = (ReflectHelper.invokeMethod(icon, "getDrawable", context) as? Drawable)?.mutate()?.apply { setTint(if (on) 0xFF3482FF.toInt() else 0xFFFFFFFF.toInt()) }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = if (on) 0xEBFFFFFF.toInt() else 0x33FFFFFF
        canvas.drawCircle(width / 2f, height / 2f, width / 2f, paint)
        val r = width / 4
        picture?.setBounds(width / 2 - r, height / 2 - r, width / 2 + r, height / 2 + r)
        picture?.draw(canvas)
    }
}
