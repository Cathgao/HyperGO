package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Picture
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.RowZone
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Connects the two-row layout with the strategies that own the status icons and the first row. */
internal object DualRowHosts {
    /** The containers for status icons were created, replaced or removed. */
    @Volatile
    var onChanged: (() -> Unit)? = null

    private val secondRowListeners = CopyOnWriteArrayList<() -> Unit>()

    fun addSecondRowListener(listener: () -> Unit) {
        secondRowListeners += listener
    }

    /** False while the second row is empty; the first one then goes back to the middle. */
    @Volatile
    var secondRowShown = false
        set(value) {
            if (field == value) return
            field = value
            secondRowListeners.forEach { it() }
        }

    private val notificationIndentListeners = CopyOnWriteArrayList<() -> Unit>()

    fun addNotificationIndentListener(listener: () -> Unit) {
        notificationIndentListeners += listener
    }

    /** How far what is below the clock reaches under the notification icons; their second line starts after it. */
    @Volatile
    var notificationIndent = 0
        set(value) {
            if (field == value) return
            field = value
            notificationIndentListeners.forEach { it() }
        }

    private val iconHosts = ConcurrentHashMap<RowZone, WeakReference<ViewGroup>>()

    fun iconHost(zone: RowZone): ViewGroup? = iconHosts[zone]?.get()

    fun setIconHosts(hosts: Map<RowZone, ViewGroup>) {
        val unchanged = RowZone.entries.all { iconHost(it) === hosts[it] }
        iconHosts.keys.retainAll(hosts.keys)
        for ((zone, host) in hosts) iconHosts[zone] = WeakReference(host)
        if (!unchanged || hosts.isNotEmpty()) onChanged?.invoke()
    }

    fun createIconContainer(classLoader: ClassLoader, context: Context): ViewGroup {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiStatusIconContainer"
        )?.let { cls ->
            runCatching {
                val constructor = cls.getDeclaredConstructor(Context::class.java)
                constructor.isAccessible = true
                return constructor.newInstance(context) as ViewGroup
            }
        }
        return LinearLayout(context)
    }
}

/** A custom text of the status bar. Its size, font and colour follow the clock unless its segments say otherwise. */
@SuppressLint("AppCompatCustomView")
internal class StatusBarTextView(context: Context) : TextView(context) {
    var contentKey: Any? = null

    /** See [BackgroundLight]. */
    var backgroundLight = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    init {
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        isSingleLine = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun show(content: CharSequence, lines: Int, align: Int, spacing: Float, key: Any) {
        val newKey = key to content.toString()
        if (contentKey == newKey) return
        contentKey = newKey
        if (maxLines != lines) maxLines = lines
        setLineSpacing(0f, spacing)
        gravity = Gravity.CENTER_VERTICAL or when (align) {
            1 -> Gravity.CENTER_HORIZONTAL
            2 -> Gravity.END
            else -> Gravity.START
        }
        text = content
    }
}

/** Keeps the space in the second row where the system battery is drawn. */
internal class BatterySpace(context: Context) : View(context) {
    var battery: View? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val target = battery?.takeIf { it.visibility != GONE }
        setMeasuredDimension(target?.measuredWidth ?: 0, target?.measuredHeight ?: 0)
    }
}

/**
 * One half of the second row. Views that do not fit are left out, starting with the one closest to
 * the camera; [flexible] gets whatever space is left.
 */
internal class RowZoneView(context: Context, val isAtStart: Boolean) : ViewGroup(context) {
    var maxWidthPx = Int.MAX_VALUE
    var gapPx = 0
    var flexible: View? = null
    private val shown = LinkedHashSet<View>()

    init {
        clipChildren = false
        clipToPadding = false
    }

    val hasContent: Boolean get() = measuredWidth > 0

    /** Replaces the children, keeping those that stay attached. */
    fun setItems(views: List<View>) {
        val current = (0 until childCount).map { getChildAt(it) }
        if (current == views) return
        for (view in current - views.toSet()) removeView(view)
        views.forEachIndexed { index, view ->
            if (view.parent !== this) {
                (view.parent as? ViewGroup)?.removeView(view)
                addView(view, index, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            } else if (getChildAt(index) !== view) {
                view.bringToFront()
            }
        }
        // After bringToFront, the remaining views have to follow in order.
        if ((0 until childCount).map { getChildAt(it) } != views) views.forEach { it.bringToFront() }
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val anyWidth = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val children = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != GONE }
        var used = 0
        var full = false
        shown.clear()
        for (view in if (isAtStart) children else children.reversed()) {
            if (view === flexible) continue
            view.measure(anyWidth, heightSpecOf(view, height))
            val width = view.measuredWidth
            if (width == 0) continue
            val needed = width + if (shown.isEmpty()) 0 else gapPx
            if (full || used + needed > maxWidthPx) {
                full = true
                continue
            }
            used += needed
            shown += view
        }
        flexible?.takeIf { it in children }?.let { view ->
            val left = maxWidthPx - used - if (shown.isEmpty()) 0 else gapPx
            view.measure(
                MeasureSpec.makeMeasureSpec(left.coerceAtLeast(0), MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
            )
            if (!full && view.measuredWidth > 0) {
                used += view.measuredWidth + if (shown.isEmpty()) 0 else gapPx
                shown += view
            }
        }
        setMeasuredDimension(used, height)
    }

    private fun heightSpecOf(view: View, height: Int): Int =
        MeasureSpec.makeMeasureSpec(
            height,
            if (view is TextView || view is BatterySpace) MeasureSpec.AT_MOST else MeasureSpec.EXACTLY
        )

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        var x = 0
        for (i in 0 until childCount) {
            val view = getChildAt(i)
            if (view !in shown) {
                view.layout(0, 0, 0, 0)
                continue
            }
            val left = if (rtl) width - x - view.measuredWidth else x
            val top = (height - view.measuredHeight) / 2
            view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
            x += view.measuredWidth + gapPx
        }
    }
}

/** The second row: covers the whole status bar and puts its halves next to the camera or HyperIsland. */
internal class SecondRowView(context: Context) : ViewGroup(context) {
    data class Bounds(val startFrom: Int, val startTo: Int, val endFrom: Int, val endTo: Int)

    val start = RowZoneView(context, isAtStart = true)
    val end = RowZoneView(context, isAtStart = false)

    /** Physical positions, whatever the layout direction. */
    var bounds = Bounds(0, 0, 0, 0)
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var scale = 1f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    init {
        clipChildren = false
        clipToPadding = false
        addView(start)
        addView(end)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        val anyWidth = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val left = ((bounds.startTo - bounds.startFrom) / scale).toInt().coerceAtLeast(0)
        val right = ((bounds.endTo - bounds.endFrom) / scale).toInt().coerceAtLeast(0)
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        start.maxWidthPx = if (rtl) right else left
        end.maxWidthPx = if (rtl) left else right
        start.forceLayout()
        end.forceLayout()
        start.measure(anyWidth, heightSpec)
        end.measure(anyWidth, heightSpec)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val onLeft = if (rtl) end else start
        val onRight = if (rtl) start else end
        // The bounds are those of the parent, which has a padding
        val from = bounds.startFrom - l
        val to = bounds.endTo - l
        onLeft.layout(from, 0, from + onLeft.measuredWidth, height)
        onRight.layout(to - onRight.measuredWidth, 0, to, height)
    }
}

/** A picture of the parts of the status bar that SystemUI does not animate itself, to fade them out. */
internal class StatusBarSnapshot(context: Context, private val picture: Picture) : View(context) {
    override fun onDraw(canvas: Canvas) {
        canvas.drawPicture(picture)
    }
}

/** Maps [view]'s own coordinates to those of [ancestor], including animation matrices. */
internal fun matrixTo(view: View, ancestor: View): Matrix {
    val result = Matrix()
    var current = view
    while (current !== ancestor) {
        val parent = current.parent as? View ?: break
        result.postConcat(current.matrix)
        current.animationMatrix?.let { result.postConcat(it) }
        result.postTranslate((current.left - parent.scrollX).toFloat(), (current.top - parent.scrollY).toFloat())
        current = parent
    }
    return result
}
