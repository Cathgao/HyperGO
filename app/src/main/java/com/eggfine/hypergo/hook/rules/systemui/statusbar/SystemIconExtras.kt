package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Room for HyperGO's own views in `system_icons` (`MiuiStatusBatteryContainer`).
 *
 * That container only measures and lays out the battery, the privacy view and `statusIcons`; any
 * other child keeps a size of 0. For the time of a layout pass, the space HyperGO needs is therefore
 * added to the padding of the container (next to the battery) and of `statusIcons` (between icons and
 * battery), and the views are laid out there afterwards.
 *
 * Verified against HyperOS 4.0.6.0: `MiuiStatusBatteryContainer` and `MiuiStatusIconContainer`
 * `onMeasure(II)` / `onLayout(ZIIII)`, fields `mBattery`, `mStatusIcon`, `_realIconsWidth`, `layoutStates`, and in
 * 4.0.6 and 4.0.10: `NewStatusIconState` fields `view`, `visibleState`, `layoutTranslationX`, and `StatusIconDisplayable.getSlot()`.
 */
class SystemIconExtras {
    /** From the start to the end of the screen; [BEFORE_ICONS] sits right next to the first icon, [AMONG_ICONS] see [slotsAfter]. */
    enum class Place { BEFORE_ICONS, AMONG_ICONS, BEFORE_BATTERY, AFTER_BATTERY }

    private class Entry(val view: View, val place: Place, val order: Int)

    private val entries = LinkedHashMap<String, Entry>()

    /** The slots that come after [Place.AMONG_ICONS], see [placeAmong]. */
    var slotsAfter: List<String> = emptyList()
        get() = mirrorOf?.slotsAfter ?: field

    /** The battery is drawn in the second row: icons use its space, it keeps its place at the end. */
    var batteryOutOfRow = false

    /** The copy that SystemUI animates into Control Center reserves the space of the real container. */
    var mirrorOf: SystemIconExtras? = null

    fun put(container: ViewGroup, key: String, view: View, place: Place, order: Int = 0) {
        val current = entries[key]
        if (current?.view === view && current.place == place && current.order == order && view.parent === container) return
        entries[key] = Entry(view, place, order)
        if (view.parent !== container) {
            (view.parent as? ViewGroup)?.removeView(view)
            container.addView(view)
        }
        container.requestLayout()
    }

    fun remove(key: String) {
        val view = entries.remove(key)?.view ?: return
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun at(place: Place): List<View> = entries.values
        .filter { it.place == place && it.view.visibility != View.GONE }
        .sortedBy { it.order }
        .map { it.view }

    fun widthOf(place: Place): Int = mirrorOf?.widthOf(place) ?: at(place).sumOf { it.measuredWidth }

    /** What the icons leave free at their end. */
    private fun widthAtIcons() = widthOf(Place.AMONG_ICONS) + widthOf(Place.BEFORE_BATTERY)

    /** What [measure] last left free, and where. */
    private var reserved = 0 to emptyList<String>()

    private fun measure(container: ViewGroup, heightSpec: Int) {
        val height = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightSpec), MeasureSpec.AT_MOST)
        val width = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (entry in entries.values) {
            if (entry.view.visibility != View.GONE) entry.view.measure(width, height)
        }
        // The icons are offered the same space as before, so they would keep their size and places.
        val now = widthAtIcons() to slotsAfter
        if (now != reserved) {
            reserved = now
            ReflectHelper.getFieldValue<View>(container, "mStatusIcon")?.forceLayout()
        }
    }

    private fun layout(container: ViewGroup) {
        val among = widthOf(Place.AMONG_ICONS)
        if (entries.isEmpty() && among == 0) return
        val rtl = container.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val width = container.width
        val height = container.height
        val icons = ReflectHelper.getFieldValue<ViewGroup>(container, "mStatusIcon") ?: return
        val gap = if (among > 0) openGap(icons, among, rtl) else null
        if (entries.isEmpty()) return

        // Positions as if the layout were left to right, mirrored when a view is placed.
        val iconsStart = if (rtl) width - icons.right else icons.left
        val iconsEnd = if (rtl) width - icons.left else icons.right
        fun place(views: List<View>, start: Int) {
            var x = start
            for (view in views) {
                val w = view.measuredWidth
                val h = view.measuredHeight
                val top = (height - h) / 2
                val left = if (rtl) width - x - w else x
                view.layout(left, top, left + w, top + h)
                x += w
            }
        }

        val hasIcons = (0 until icons.childCount).any { icons.getChildAt(it).let { v -> v.width > 0 && isShown(v) } }
        val betweenWidth = widthOf(Place.BEFORE_BATTERY)
        val firstIcon = if (hasIcons) {
            iconsStart + (ReflectHelper.getFieldValue<Int>(icons, "_realIconsWidth") ?: 0)
        } else {
            iconsEnd - betweenWidth - among
        }
        // Whatever does not fit next to the camera is left out, starting with the outermost view.
        val before = at(Place.BEFORE_ICONS)
        val start = if (rtl) container.paddingRight else container.paddingLeft
        val fitting = before.takeLast(before.reversed().runningFold(0) { sum, view -> sum + view.measuredWidth }
            .drop(1).count { firstIcon - it >= start })
        (before - fitting.toSet()).forEach { it.layout(0, 0, 0, 0) }
        place(fitting, firstIcon - fitting.sumOf { it.measuredWidth })
        place(at(Place.AMONG_ICONS), gap?.let { iconsStart + it } ?: (iconsEnd - betweenWidth - among))
        place(at(Place.BEFORE_BATTERY), iconsEnd - betweenWidth)
        val end = if (rtl) container.paddingLeft else container.paddingRight
        place(at(Place.AFTER_BATTERY), width - end - widthOf(Place.AFTER_BATTERY))
    }

    /**
     * Moves the icons after the gap into the space that is free at the end, and returns where the gap starts, counted from
     * the start of [icons]; null when it is not between them. HyperOS places an icon with its translation and animates that,
     * so this moves the view itself, which is laid out at 0 in every pass.
     */
    private fun openGap(icons: ViewGroup, size: Int, rtl: Boolean): Int? {
        val shown = ReflectHelper.getFieldValue<List<*>>(icons, "layoutStates").orEmpty()
            .filter { ReflectHelper.getFieldValue<Int>(it, "visibleState") == 0 }
            .mapNotNull { state -> ReflectHelper.getFieldValue<View>(state, "view")?.let { it to state } }
        val slots = shown.map { (view, _) -> ReflectHelper.invokeMethod(view, "getSlot") as? String }
        val moved = shown.drop(placeAmong(slots, slotsAfter)).mapNotNull { (view, state) ->
            val x = ReflectHelper.getFieldValue<Float>(state, "layoutTranslationX")?.toInt() ?: return@mapNotNull null
            view to if (rtl) icons.width - x - view.width else x
        }
        moved.forEach { (view, _) -> view.offsetLeftAndRight((if (rtl) -size else size) - view.left) }
        return moved.minOfOrNull { it.second }
    }

    private fun isShown(icon: View): Boolean =
        ReflectHelper.invokeMethod(icon, "isIconVisible") == true &&
            ReflectHelper.invokeMethod(icon, "isIconBlocked") != true

    /** Installs the layout hooks; without extras on a container they change nothing. */
    class Strategy : HookStrategy {
        override val id: String = "statusbar_icon_extras"
        override val targetPackage: String = "com.android.systemui"

        override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

        override fun install(
            module: XposedModule,
            classLoader: ClassLoader,
            config: HookConfigStore
        ): List<XposedInterface.HookHandle> {
            val handles = mutableListOf<XposedInterface.HookHandle>()
            val int = Int::class.javaPrimitiveType!!
            val bool = Boolean::class.javaPrimitiveType!!

            ReflectHelper.loadClassOrNull(classLoader, CONTAINER, module)?.let { cls ->
                cls.declaredMethod("onMeasure", int, int)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_measure", m) { chain ->
                        val container = chain.thisObject as? ViewGroup
                        val extras = container?.let(::of) ?: return@hookSafe chain.proceed()
                        extras.measure(container, chain.getArg(1) as Int)
                        extras.duringLayout(container) { chain.proceed() }.also {
                            extras.measureBattery(container, chain.getArg(0) as Int, chain.getArg(1) as Int)
                        }
                    }?.let { handles.add(it) }
                }
                cls.declaredMethod("onLayout", bool, int, int, int, int)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_layout", m) { chain ->
                        val container = chain.thisObject as? ViewGroup
                        val extras = container?.let(::of) ?: return@hookSafe chain.proceed()
                        extras.duringLayout(container) { chain.proceed() }.also {
                            extras.layoutBattery(container)
                            extras.layout(container)
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.loadClassOrNull(classLoader, ICONS, module)?.let { cls ->
                listOfNotNull(
                    cls.declaredMethod("onMeasure", int, int),
                    cls.declaredMethod("onLayout", bool, int, int, int, int)
                ).forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_icons_${m.name}", m) { chain ->
                        val icons = chain.thisObject as? ViewGroup
                        val extra = (icons?.parent as? ViewGroup)?.let(::of)?.widthAtIcons() ?: 0
                        if (icons == null || extra == 0) {
                            chain.proceed()
                        } else {
                            withEndPadding(icons, extra) { chain.proceed() }
                        }
                    }?.let { handles.add(it) }
                }
            }
            return handles
        }

        private fun Class<*>.declaredMethod(name: String, vararg types: Class<*>) =
            runCatching { getDeclaredMethod(name, *types).apply { isAccessible = true } }.getOrNull()
    }

    private fun <T> duringLayout(container: ViewGroup, block: () -> T): T {
        val battery = if (batteryOutOfRow) ReflectHelper.getFieldValue<View>(container, "mBattery") else null
        if (battery != null) ReflectHelper.setFieldValue(container, "mBattery", null)
        try {
            return withEndPadding(container, widthOf(Place.AFTER_BATTERY), block)
        } finally {
            if (battery != null) ReflectHelper.setFieldValue(container, "mBattery", battery)
        }
    }

    private fun measureBattery(container: ViewGroup, widthSpec: Int, heightSpec: Int) {
        if (!batteryOutOfRow) return
        ReflectHelper.getFieldValue<View>(container, "mBattery")?.takeIf { it.visibility != View.GONE }?.measure(
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec), MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightSpec), MeasureSpec.EXACTLY)
        )
    }

    private fun layoutBattery(container: ViewGroup) {
        if (!batteryOutOfRow) return
        val battery = ReflectHelper.getFieldValue<View>(container, "mBattery") ?: return
        if (battery.visibility == View.GONE) return
        val left = if (container.layoutDirection == View.LAYOUT_DIRECTION_RTL) 0 else container.width - battery.measuredWidth
        val top = (container.height - battery.measuredHeight) / 2
        battery.layout(left, top, left + battery.measuredWidth, top + battery.measuredHeight)
    }

    companion object {
        private const val CONTAINER = "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer"
        private const val ICONS = "com.android.systemui.statusbar.views.MiuiStatusIconContainer"
        private const val TAG_EXTRAS = 0x7A070001

        /**
         * How many of the icons in [shown] are before the text. It goes before the first of [slotsAfter] that is there, which
         * is the next one in their order while the chosen icon is not, and after all icons if there is none.
         */
        fun placeAmong(shown: List<String?>, slotsAfter: List<String>): Int =
            slotsAfter.firstNotNullOfOrNull { slot -> shown.indexOf(slot).takeIf { it >= 0 } } ?: shown.size

        fun of(container: ViewGroup): SystemIconExtras? = container.getTag(TAG_EXTRAS) as? SystemIconExtras

        fun obtain(container: ViewGroup): SystemIconExtras =
            of(container) ?: SystemIconExtras().also { container.setTag(TAG_EXTRAS, it) }

        /** Sets the padding fields directly: `setPadding` would request another layout. */
        private fun <T> withEndPadding(view: View, extra: Int, block: () -> T): T {
            if (extra == 0) return block()
            val field = if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) "mPaddingLeft" else "mPaddingRight"
            val original = ReflectHelper.getFieldValue<Int>(view, field) ?: return block()
            ReflectHelper.setFieldValue(view, field, original + extra)
            try {
                return block()
            } finally {
                ReflectHelper.setFieldValue(view, field, original)
            }
        }
    }
}
