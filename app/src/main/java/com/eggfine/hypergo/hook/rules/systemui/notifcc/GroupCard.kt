package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.CcSlots
import com.eggfine.hypergo.hook.core.ReflectHelper
import kotlin.math.roundToInt

/**
 * Several tiles as round switches in one card, see [CcSlots]. Each one is the tile of HyperOS: it says how it looks, and gets
 * the taps and long presses, so the details open as they do from a tile.
 */
internal class GroupCard(private val loader: ClassLoader, private val key: String, private val controllers: () -> Pair<Any?, Any?>) : CcCard {
    private class Switch(val tile: PanelTile, val icon: View)

    /** What belongs into the card, from the layout. */
    var specs = emptyList<String>()
    private var bound = emptyList<String>()
    private var switches = emptyList<Switch>()

    /** Kept, as a tile that no list has is made only once. */
    private val tiles = HashMap<String, PanelTile>()
    private var holder: Any? = null
    private var opened: Switch? = null
    private var context: Context? = null
    private var listening = false

    override fun type() = TYPE + CcLayout.GROUPS.indexOf(key)
    override fun icon(): Any? = (opened ?: switches.firstOrNull())?.icon.takeIf { it !is Disc }
    override fun corner() = context?.let { PanelLook(it).size("control_center_universal_corner_radius", 24f) } ?: 0f

    override fun create(parent: ViewGroup): View = GroupView(parent.context).apply {
        val look = PanelLook(context)
        look.place(this)
        look.ground(this)
    }

    override fun bind(view: View, holder: Any) {
        val box = view as GroupView
        if (this.holder === holder && bound == specs && box.childCount == switches.size) return switches.forEach(::show)
        release()
        this.holder = holder
        context = box.context
        bound = specs
        box.removeAllViews()
        // A tile that this phone does not have leaves no gap.
        switches = specs.mapNotNull { spec ->
            val tile = tiles.getOrPut(spec) { PanelTile(loader, controllers, spec, type()) { switches.firstOrNull { it.tile.spec == spec }?.let(::show) } }
            tile.attach(holder, listening)
            if (tile.isThere) Switch(tile, TileIcon.make(loader, controllers().first, box.context)) else null
        }
        for (switch in switches) {
            box.addView(frame(switch, box.context))
            show(switch)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun frame(switch: Switch, context: Context) = FrameLayout(context).apply {
        val full = TileIcon.side(PanelLook(context)).toInt()
        clipChildren = false
        // The tile as it is, only smaller, so that its colours and its glass stay right.
        addView(switch.icon, FrameLayout.LayoutParams(full, full, Gravity.CENTER))
        setOnClickListener {
            opened = switch
            switch.tile.toggle(it)
        }
        setOnLongClickListener {
            opened = switch
            switch.tile.details(it, true)
            true
        }
        setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(.9f).scaleY(.9f).setDuration(120).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
            }
            false
        }
    }

    private fun show(switch: Switch) {
        TileIcon.show(switch.icon, switch.tile.state ?: return)
        (switch.icon.parent as? View)?.contentDescription = switch.tile.text("contentDescription") ?: switch.tile.name
    }

    override fun refresh(view: View) {
        PanelLook(view.context).ground(view)
        for (switch in switches) {
            TileIcon.refresh(switch.icon)
            show(switch)
        }
        view.requestLayout()
    }

    override fun listen(on: Boolean) {
        listening = on
        for (switch in switches) switch.tile.listen(on)
    }

    /** Gives the tiles back, as they may have to show themselves again. */
    fun release() {
        for (switch in switches) {
            switch.tile.release()
            (switch.icon.parent?.parent as? ViewGroup)?.removeView(switch.icon.parent as View)
        }
        switches = emptyList()
        bound = emptyList()
        holder = null
        opened = null
    }

    private companion object {
        const val TYPE = 7340111
    }
}

/** Puts its children where [CcSlots] says, and makes their pictures as large. */
@SuppressLint("ViewConstructor")
internal open class GroupView(context: Context) : ViewGroup(context) {
    init {
        clipChildren = false
    }

    /** The size in cells follows from the one in pixels, which comes from the layout. */
    private fun cells(width: Int, height: Int): CcSize {
        val look = PanelLook(context)
        val gap = 2 * look.size("control_center_universal_margin", 7f)
        val cell = look.size("control_center_universal_1_row_size", 71.5f) + gap
        fun count(length: Int) = ((length + gap) / cell).roundToInt().coerceIn(1, CcLayout.COLUMNS)
        return CcSize(count(width), count(height))
    }

    override fun onMeasure(across: Int, down: Int) {
        val width = MeasureSpec.getSize(across)
        val height = MeasureSpec.getSize(down)
        setMeasuredDimension(width, height)
        val size = cells(width, height)
        val unit = width / CcSlots.width(size)
        val full = TileIcon.side(PanelLook(context))
        val slots = CcSlots.place(size, childCount)
        for (i in 0 until childCount) {
            val slot = slots.getOrNull(i)
            val picture = (getChildAt(i) as? ViewGroup)?.getChildAt(0)
            // The small ones are easier to hit with some room around them. A child without a picture in it draws itself.
            val side = if (slot == null) 0 else ((slot.size + if (picture != null) ROOM else 0f) * unit).toInt()
            val exact = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
            getChildAt(i).measure(exact, exact)
            val scale = (slot?.size ?: 0f) * unit / full
            picture?.let {
                it.scaleX = scale
                it.scaleY = scale
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val size = cells(width, height)
        val unit = width / CcSlots.width(size)
        // A row may be higher than it has to be, and then the switches stay in the middle.
        val above = (height - CcSlots.height(size) * unit) / 2
        for ((i, slot) in CcSlots.place(size, childCount).withIndex()) {
            val child = getChildAt(i)
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - slot.x * unit else slot.x * unit
            val start = (x - child.measuredWidth / 2f).roundToInt()
            val upper = (above + slot.y * unit - child.measuredHeight / 2f).roundToInt()
            child.layout(start, upper, start + child.measuredWidth, upper + child.measuredHeight)
        }
    }

    private companion object {
        const val ROOM = 8f
    }
}
