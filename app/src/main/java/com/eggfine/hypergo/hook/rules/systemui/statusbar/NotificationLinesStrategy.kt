package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.ceil

/**
 * Notification icons of the status bar in two lines.
 *
 * `NotificationIconContainer.calculateIconXTranslations` places the icons in one line and decides which
 * are left out; what it decided is replaced for the container of the status bar. SystemUI animates the
 * icons with their view properties, so size and line come from the animation matrix on top of those.
 */
class NotificationLinesStrategy : HookStrategy {
    override val id: String = "statusbar_notification_lines"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val containers: MutableSet<ViewGroup> = Collections.newSetFromMap(WeakHashMap())

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.NotificationIconContainer",
            module
        ) ?: return handles
        ReflectHelper.findMethodExactOrR8(cls, "calculateIconXTranslations")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_place", m) { chain, _ ->
                val container = chain.thisObject as? ViewGroup ?: return@hookAfter
                if (!isInStatusBar(container)) return@hookAfter
                val sb = config.statusBar
                if (config.moduleEnabled && sb.notifTwoLines) {
                    containers += container
                    place(container, sb)
                } else if (containers.remove(container)) {
                    for (i in 0 until container.childCount) container.getChildAt(i).animationMatrix = null
                }
            }?.let { handles.add(it) }
        }

        val relayout = Runnable { containers.toList().forEach { it.requestLayout() } }
        config.observeStatusBar(RefreshOn::notificationLines) { mainHandler.post(relayout) }
        DualRowHosts.addSecondRowListener { mainHandler.post(relayout) }
        DualRowHosts.addNotificationIndentListener { mainHandler.post(relayout) }
        return handles
    }

    /** The same class also draws the icons of the always-on display and below the notifications. */
    private fun isInStatusBar(container: View): Boolean {
        (container.getTag(TAG_IN_STATUS_BAR) as? Boolean)?.let { return it }
        if (!container.isAttachedToWindow) return false
        var view = container.parent as? View
        while (view != null && view.javaClass.simpleName != "MiuiPhoneStatusBarView") view = view.parent as? View
        return (view != null).also {
            container.setTag(TAG_IN_STATUS_BAR, it)
            if (it) showWhatIsOutside(container, view as View)
        }
    }

    /** The second line may reach out of the views around it, though not out of the status bar. */
    private fun showWhatIsOutside(container: View, root: View) {
        var view: View? = container
        while (view is ViewGroup && view !== root) {
            view.clipChildren = false
            view.clipToPadding = false
            view = view.parent as? View
        }
    }

    private fun place(container: ViewGroup, sb: StatusBarConfig) {
        val states = ReflectHelper.getFieldValue<Map<*, *>>(container, "mIconStates") ?: return
        val icons = (0 until container.childCount).map { container.getChildAt(it) }
            .filter { states[it] != null && ReflectHelper.getFieldValue<Boolean>(states[it], "hidden") != true }
        if (icons.isEmpty()) return

        val size = icons[0].width.toFloat()
        val scale = sb.notifIconScale
        val step = size * scale
        val start = ReflectHelper.invokeMethod(container, "getLeftBound") as? Float ?: 0f
        val island = ReflectHelper.getFieldValue<Any>(ReflectHelper.getFieldValue<Any>(container, "mInject"), "_islandMonitor")
            ?.let { ReflectHelper.getFieldValue<Int>(it, "islandWidth") }?.takeIf { it >= 0 }
        val end = ReflectHelper.invokeMethod(container, "getRightBound") as? Float ?: 0f
        val islandStart = island?.toFloat() ?: Float.MAX_VALUE
        if (step <= 0f) return

        // Only the main display has a second row, the rear one has a status bar of its own.
        val isMain = (container.display?.displayId ?: Display.DEFAULT_DISPLAY) == Display.DEFAULT_DISPLAY
        val indent = if (isMain) DualRowHosts.notificationIndent else 0
        val width = minOf(end, islandStart) - start
        val secondWidth = minOf(end + minOf(indent, freeAfter(container)), islandStart) - start - indent
        val most = if (sb.notifMaxIcons > 0) sb.notifMaxIcons else Int.MAX_VALUE
        val (firstLine, secondLine) = NotificationLines.split(minOf(icons.size, most), width, secondWidth, step)
        val shown = firstLine + secondLine

        // In the first of two rows the block has moved up with it, and its icons stay level with the clock.
        val block = generateSequence(container as View?) { it.parent as? View }.firstNotNullOfOrNull { RowTransforms.of(it) }
        val rowScale = block?.scale ?: 1f
        val distance = sb.dualRowDistanceDp * container.resources.displayMetrics.density / rowScale
        val top = if (DualRowHosts.secondRowShown) 0f else -distance / 2f

        icons.forEachIndexed { index, icon ->
            val state = states[icon] ?: return@forEachIndexed
            val own = ReflectHelper.getFieldValue<Any>(state, "mIconState")
            val isShown = index < shown
            ReflectHelper.setFieldValue(state, "visibleState", if (isShown) STATE_ICON else STATE_HIDDEN)
            if (!isShown) return@forEachIndexed
            val line = if (index < firstLine) 0 else 1
            val along = start + line * indent + (index - line * firstLine) * step
            val x = if (container.layoutDirection == View.LAYOUT_DIRECTION_RTL) container.width - along - step else along
            ReflectHelper.invokeMethod(state, "setXTranslation", x)
            if (own != null) {
                ReflectHelper.setFieldValue(own, "layoutTranslationX", x)
                ReflectHelper.setFieldValue(own, "inIslandState", OUTSIDE_ISLAND)
            }
            icon.animationMatrix = Matrix().apply {
                // The system moves the view first, so the edge that stays in place is at x.
                setScale(scale, scale, x, icon.height / 2f)
                postTranslate(0f, top + line * distance)
            }
        }
        ReflectHelper.setFieldValue(container, "mIsShowingOverflowDot", false)
    }

    /** The container is only as wide as its icons; this is what `notification_icon_area` still has after it. */
    private fun freeAfter(container: View): Int {
        val areaId = HostIds.id(container.resources, "com.android.systemui", "notification_icon_area")
        var left = 0
        var view = container
        while (view.id != areaId) {
            left += view.left
            view = view.parent as? View ?: return 0
        }
        val rtl = container.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return (if (rtl) left else view.width - left - container.width).coerceAtLeast(0)
    }

    private companion object {
        const val TAG_IN_STATUS_BAR = 0x7A060021
        const val STATE_ICON = 0
        const val STATE_HIDDEN = 2
        const val OUTSIDE_ISLAND = 20
    }
}

/** How many notification icons go in which line, and where the second one starts. */
internal object NotificationLines {
    private const val MAX_IN_TWO_LINES = 24

    /** The most icons there can be, 0 for what the system is set to. Two lines are meant to show everything, unless the user set a number. */
    fun wanted(sb: StatusBarConfig): Int = if (sb.notifMaxIcons == 0 && sb.notifTwoLines) MAX_IN_TWO_LINES else sb.notifMaxIcons

    /** The same once it is known what the system is set to. Nobody sees icons that are turned off there. */
    fun limit(sb: StatusBarConfig, system: Int): Int = if (system == 0) 0 else wanted(sb).takeIf { it > 0 } ?: system

    /**
     * The second row and the icons start [contentFrom] and [iconsFrom] from the same edge. What is in the second row
     * is measured as it is drawn; [iconsFrom] and the result are not, their row is drawn [iconsScale] as large.
     */
    fun indent(contentFrom: Int, contentWidth: Float, gap: Int, iconsFrom: Int, iconsScale: Float): Int =
        ceil((contentFrom + contentWidth + gap) / iconsScale - iconsFrom).toInt().coerceAtLeast(0)

    /**
     * The icons in the first and in the second line. Both get the same number, unless the second one, which is never
     * the longer one, is too short for that.
     */
    fun split(count: Int, width: Float, secondWidth: Float, step: Float): Pair<Int, Int> {
        val room = fitting(secondWidth, step)
        val shown = minOf(count, fitting(width, step) + room)
        val second = minOf(shown / 2, room)
        return shown - second to second
    }

    private fun fitting(width: Float, step: Float): Int = (width / step).toInt().coerceAtLeast(0)
}
