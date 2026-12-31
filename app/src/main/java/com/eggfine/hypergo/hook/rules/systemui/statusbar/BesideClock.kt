package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.HostIds

/**
 * The hardware info on the left side of the status bar, right after the clock.
 *
 * `phone_status_bar_left_container` is a plain [LinearLayout] with `clock`, `pad_clock`, the activity chips and
 * `notification_icon_area`, which gets what is left. In line after the clock, the view is measured before that area, so
 * the notification icons count their room without it.
 *
 * Whatever hides the clock (`HomeStatusBarViewBinderInjector.hideClock`, `MiuiClock.updateClockVisibility`) only knows the
 * clock, and HyperIsland keeps no more free than "00:00" needs (`clockSpaceProvider`). Both are followed before every frame.
 *
 * With two rows, the clock can also be a text in another zone; [DualRowStatusBarStrategy] then puts the view after that.
 *
 * Verified against SystemUI 17.03.260226.r of HyperOS 4: `res/layout/status_bar.xml`, `MiuiPhoneStatusBarView`, `MiuiClock`,
 * `HomeStatusBarViewBinderInjector`, `IslandMonitor`, `NotificationIconContainer`. The battery of the lock screen
 * (`MiuiKeyguardStatusBarView`, `mLayoutFromTag` 1 instead of 0) shows no info, whatever its place.
 */
internal class BesideClock private constructor(
    private val root: ViewGroup,
    private val block: LinearLayout,
    private val clock: TextView,
    private val battery: View,
    val view: HardwareInfoView
) : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    private val icons get() = battery.parent as? ViewGroup
    private val island = IslandPlace()
    private var observer: ViewTreeObserver? = null

    /** Gone together with the clock, or under the island. */
    val isFadedOut: Boolean get() = view.alpha == 0f

    /** After the clock of the system. On tablets the date is a part of that. */
    fun putAfterSystemClock() {
        leaveIcons()
        val after = find(root, "pad_clock")?.takeIf { it.parent === block } ?: clock
        if (view.parent !== block || block.indexOfChild(view) != block.indexOfChild(after) + 1) {
            (view.parent as? ViewGroup)?.removeView(view)
            block.addView(view, block.indexOfChild(after) + 1, LinearLayout.LayoutParams(WRAP, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        view.isWholeOrNothing = true
        // The clock has a margin of its own.
        view.setPaddingRelative(dp(START_DP), 0, dp(END_DP), 0)
    }

    /** Among the views of `system_icons`, like the text that shows the time there. */
    fun putAmongIcons(place: SystemIconExtras.Place, order: Int, paddingStart: Int, paddingEnd: Int) {
        val icons = icons ?: return
        view.isWholeOrNothing = false
        view.setPaddingRelative(paddingStart, 0, paddingEnd, 0)
        SystemIconExtras.obtain(icons).put(icons, BatteryHookStrategy.DETAIL_VIEW_TAG, view, place, order)
    }

    /** Before a [RowZoneView] takes the view, which keeps the distances there itself. */
    fun prepareForSecondRow() {
        leaveIcons()
        view.isWholeOrNothing = false
        view.setPaddingRelative(0, 0, 0, 0)
    }

    /** The place among the icons is kept for as long as it is not given back. */
    private fun leaveIcons() {
        icons?.let { SystemIconExtras.of(it) }?.remove(BatteryHookStrategy.DETAIL_VIEW_TAG)
    }

    private fun release() {
        onViewDetachedFromWindow(view)
        view.removeOnAttachStateChangeListener(this)
        leaveIcons()
        (view.parent as? ViewGroup)?.removeView(view)
        view.isWholeOrNothing = false
        view.alpha = 1f
        view.translationX = 0f
        view.setTag(TAG, null)
        root.setTag(TAG, null)
    }

    override fun onViewAttachedToWindow(v: View) {
        onViewDetachedFromWindow(v)
        observer = v.viewTreeObserver.also { it.addOnPreDrawListener(this) }
    }

    override fun onViewDetachedFromWindow(v: View) {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        observer = null
    }

    /**
     * On tablets HyperIsland takes the place of the date, and `IslandStretchAnimation` moves the notification icons to its end.
     * On phones the icons get a small push of their own, which is not for what is before them.
     */
    private val iconAreas by lazy {
        val configs = ReflectHelper.loadClassOrNull(root.javaClass.classLoader ?: return@lazy emptyList(), "com.miui.utils.configs.MiuiConfigs")
        if (configs == null || ReflectHelper.getStaticFieldValue<Boolean>(configs, "IS_PAD") != true) return@lazy emptyList()
        listOf("notification_icon_area", "fullscreen_notification_icon_area").mapNotNull { find(root, it) }
    }

    /** In the same frame as the clock, also while the system fades it. */
    override fun onPreDraw(): Boolean {
        runCatching { follow() }
        return true
    }

    private fun follow() {
        val row = view.parent as? RowZoneView
        val shift = if (view.parent === block) iconAreas.firstOrNull { it.visibility == View.VISIBLE }?.translationX ?: 0f else 0f
        if (view.translationX != shift) view.translationX = shift
        val alpha = when {
            // The second row keeps clear of the island and hides with the clock as a whole.
            row != null -> 1f
            isCovered() -> 0f
            view.parent === block -> clock.shownAlpha
            else -> 1f
        }
        if (view.alpha != alpha) view.alpha = alpha
        val isAtStart = view.parent === block || row?.isAtStart == true
        val color = if (isAtStart) clock.currentTextColor else BatteryHookStrategy.tintOf(battery)
        if (view.currentTextColor != color) view.setTextColor(color)
    }

    private val location = IntArray(2)

    private fun isCovered(): Boolean {
        if (view.visibility != View.VISIBLE || view.width == 0) return false
        val statusIcons = ReflectHelper.getFieldValue<View>(icons, "mStatusIcon") ?: return false
        val rect = island.rect(statusIcons, root.height) ?: return false
        view.getLocationInWindow(location)
        return IslandPlace.covers(rect.left, rect.right, location[0], location[0] + view.width)
    }

    private fun dp(value: Float) = ReflectHelper.dpToPx(view.context, value)

    companion object {
        private const val TAG = 0x7A070002
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        private const val START_DP = 1f

        /** `status_bar_clock_margin_new`, the distance that the clock keeps to what is after it. */
        private const val END_DP = 3f

        /** Has the two-row layout of a status bar put the view in its place, and returns false when that is off. */
        var placeInRows: ((ViewGroup) -> Boolean)? = null

        /** What stands beside the clock of the status bar [root], or what [view] is there as. */
        fun of(rootOrView: View): BesideClock? = rootOrView.getTag(TAG) as? BesideClock

        /** Shows [view] beside the clock of the status bar that [battery] is in, or returns false when that has none. */
        fun show(battery: View, view: HardwareInfoView): Boolean {
            val root = generateSequence(battery.parent) { it.parent }
                .firstOrNull { it.javaClass.simpleName == "MiuiPhoneStatusBarView" } as? ViewGroup ?: return false
            val block = find(root, "phone_status_bar_left_container") as? LinearLayout ?: return false
            val clock = find(root, "clock") as? TextView ?: return false
            if (clock.parent !== block) return false
            val shown = of(root)?.takeIf { it.view === view && it.battery === battery } ?: run {
                of(root)?.release()
                of(view)?.release()
                BesideClock(root, block, clock, battery, view).also {
                    root.setTag(TAG, it)
                    view.setTag(TAG, it)
                    view.addOnAttachStateChangeListener(it)
                    if (view.isAttachedToWindow) it.onViewAttachedToWindow(view)
                }
            }
            if (placeInRows?.invoke(root) != true) shown.putAfterSystemClock()
            return true
        }

        /** Takes [view] away from the clock, for another place or none. */
        fun leave(view: View) {
            of(view)?.release()
        }

        private fun find(root: View, name: String): View? {
            val id = HostIds.id(root.resources, "com.android.systemui", name)
            return if (id != 0) root.findViewById(id) else null
        }
    }
}

/** The text with temperature, current and power. */
@SuppressLint("AppCompatCustomView")
internal class HardwareInfoView(context: Context) : TextView(context) {
    /** Too long for the room before the camera, it is left out instead of losing its end. */
    var isWholeOrNothing = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (!isWholeOrNothing || MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightMeasureSpec)
        if (measuredWidth > MeasureSpec.getSize(widthMeasureSpec)) setMeasuredDimension(0, measuredHeight)
    }

    /** The views around it do not clip, and without a width the text would reach out. */
    override fun onDraw(canvas: Canvas) {
        if (width > 0) super.onDraw(canvas)
    }
}

/** Where HyperIsland is. */
internal class IslandPlace {
    private var handler: Any? = null

    /** In the coordinates of the status bar window, or null when there is none in the upper [height] pixels. */
    fun rect(statusIcons: View, height: Int): Rect? {
        val state = handler ?: run {
            val monitor = ReflectHelper.getFieldValue<Any>(statusIcons, "_islandMonitor") ?: return null
            val controller = ReflectHelper.invokeMethod(monitor, "getIslandController") ?: return null
            ReflectHelper.getFieldValue<Any>(controller, "islandStateHandler")?.also { handler = it }
        } ?: return null
        if (ReflectHelper.getFieldValue<Boolean>(state, "islandShowing") != true) return null
        return ReflectHelper.getFieldValue<Rect>(state, "islandRect")?.takeIf { !it.isEmpty && it.top < height }
    }

    companion object {
        /** Whether an island from [islandLeft] to [islandRight] reaches into what is from [left] to [right]. */
        fun covers(islandLeft: Int, islandRight: Int, left: Int, right: Int): Boolean = left < islandRight && right > islandLeft
    }
}
