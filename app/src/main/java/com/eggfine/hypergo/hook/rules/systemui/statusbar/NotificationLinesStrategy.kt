package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap

/**
 * Notification icons of the status bar in two lines, and as the plain icons that apps draw for it.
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

        // Whether the icon of the app takes the place of the one in the notification.
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.utils.NotifImageUtil"
        )?.let { utils ->
            ReflectHelper.findMethodByNameOrR8(utils, "shouldUseAospSmallIconForCts", 1)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_plain_icon", m) { chain ->
                    if (config.moduleEnabled && config.statusBar.notifPlainIcons) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        val relayout = Runnable { containers.toList().forEach { it.requestLayout() } }
        config.addOnChangeListener { mainHandler.post(relayout) }
        DualRowHosts.addSecondRowListener { mainHandler.post(relayout) }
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
        val end = minOf(ReflectHelper.invokeMethod(container, "getRightBound") as? Float ?: 0f, island?.toFloat() ?: Float.MAX_VALUE)
        if (step <= 0f) return

        val perLine = ((end - start) / step).toInt().coerceAtLeast(0)
        val most = if (sb.notifMaxIcons > 0) sb.notifMaxIcons else Int.MAX_VALUE
        val shown = minOf(icons.size, perLine * 2, most)
        val firstLine = (shown + 1) / 2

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
            val along = start + (index - line * firstLine) * step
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

    private companion object {
        const val TAG_IN_STATUS_BAR = 0x7A060021
        const val STATE_ICON = 0
        const val STATE_HIDDEN = 2
        const val OUTSIDE_ISLAND = 20
    }
}
