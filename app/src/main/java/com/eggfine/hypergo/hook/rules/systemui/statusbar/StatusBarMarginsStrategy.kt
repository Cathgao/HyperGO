package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.DisplayCutout
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt

/**
 * How far the status bar stays away from the left and right edge of the screen, on the lock screen too.
 *
 * SystemUI keeps the content clear of the round corners with the padding of one view: `status_bar_icons` in
 * `MiuiPhoneStatusBarView.updateSafeInsets()`, `keyguard_status_bar_content` in
 * `MiuiKeyguardStatusBarView.updatePadding()`. Changing it there moves the real layout, so the room for notification
 * icons, HyperIsland and the way into the shade and Control Center follow without knowing about it.
 *
 * On the lock screen the space for the camera is centered in the whole view. In the other bar it only sits between two
 * blocks that share the rest of the width, so it needs [BlockGaps] to stay where the camera is.
 *
 * The green dot for camera and microphone (`privacy_area`) is drawn beside the battery, within the padding.
 */
class StatusBarMarginsStrategy : HookStrategy {
    override val id = "statusbar_row_margins"
    override val targetPackage = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bars = CopyOnWriteArrayList<WeakReference<ViewGroup>>()

    /** Kept enabled with the module so the margins can be changed live from settings. */
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        /** Lets the system work with its own values, and changes them again afterwards. */
        fun around(className: String, method: String, parameters: Int, kind: Kind, note: Bar.() -> Unit) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, className, module) ?: return
            val target = ReflectHelper.findMethodByNameOrR8(cls, method, parameters)
            if (target == null) {
                HookLogger.warn(module, "method_missing", "id=$id method=$method")
                return
            }
            ReflectHelper.hookSafe(module, "${id}_$method", target) { chain ->
                val view = chain.thisObject as? ViewGroup ?: return@hookSafe chain.proceed()
                val bar = barOf(view, kind)
                bar?.restore()
                val result = chain.proceed()
                bar?.run {
                    note()
                    apply(rowConfig(config))
                }
                result
            }?.let { handles.add(it) }
        }
        around(PHONE_BAR, "updateSafeInsets", 0, Kind.PHONE) { noteInsets() }
        around(PHONE_BAR, "updateCutoutLocation", 0, Kind.PHONE) { noteBlocks() }
        around(LOCK_SCREEN_BAR, "updatePadding", 1, Kind.LOCK_SCREEN) { noteInsets() }

        config.observeStatusBar(RefreshOn::margins) {
            mainHandler.post {
                val sb = rowConfig(config)
                bars.removeIf { it.get() == null }
                for (ref in bars) (ref.get()?.getTag(TAG_BAR) as? Bar)?.apply(sb)
            }
        }
        return handles
    }

    private fun barOf(view: ViewGroup, kind: Kind): Bar? = view.getTag(TAG_BAR) as? Bar ?: Bar.of(view, kind)?.also {
        view.setTag(TAG_BAR, it)
        bars += WeakReference(view)
    }

    private fun rowConfig(config: HookConfigStore) = if (config.moduleEnabled) config.statusBar else StatusBarConfig()

    private enum class Kind(val content: String, val dotArea: String) {
        PHONE("status_bar_icons", "mPrivacyArea"),
        LOCK_SCREEN("keyguard_status_bar_content", "mStatusBarPrivacyArea")
    }

    /** One status bar with the values that the system has set, as long as it has. */
    private class Bar(
        private val root: ViewGroup,
        private val kind: Kind,
        private val content: View,
        private val dotArea: View?,
        private val blocks: Blocks?
    ) {
        private var system: SideInsets? = null
        private var dotAreaWidth = 0
        private var fixedWidth: Int? = null

        fun noteInsets() {
            system = SideInsets(content.paddingLeft, content.paddingRight)
            dotAreaWidth = dotArea?.layoutParams?.width ?: 0
        }

        fun noteBlocks() {
            fixedWidth = blocks?.left()?.layoutParams?.let { it as? LinearLayout.LayoutParams }
                ?.takeIf { it.weight == 0f && it.width > 0 }?.width
        }

        fun restore() {
            system?.let { set(it, it) }
        }

        fun apply(sb: StatusBarConfig) {
            val system = system ?: return
            val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val cutout = ReflectHelper.getFieldValue<DisplayCutout>(root, "mDisplayCutout")
            val outerScreen = outerScreenCamera()
            // The lock screen adds the padding that `status_bar_contents` has in the other bar to the same view.
            val dotSide = (if (rtl) system.left else system.right) - dotAreaWidth.coerceAtLeast(0)
            val end = if (kind == Kind.LOCK_SCREEN) dotSide.coerceAtLeast(0) + px(DOT_ROOM_DP) else px(DOT_ROOM_DP)
            val start = if (kind == Kind.LOCK_SCREEN) dimen("status_bar_padding_start") else 0
            set(
                system,
                SideInsets(
                    left = sideInset(
                        system.left, px(sb.rowLeftMarginDp),
                        maxOf(cutout?.safeInsetLeft ?: 0, outerScreen, if (rtl) end else start)
                    ),
                    right = sideInset(
                        system.right, px(sb.rowRightMarginDp),
                        maxOf(cutout?.safeInsetRight ?: 0, outerScreen, if (rtl) start else end)
                    )
                )
            )
        }

        /** The outer screen of a flip phone has its cameras at a side, and may not report them as a cutout. */
        private fun outerScreenCamera(): Int {
            val width = dimen("cut_out_width")
            if (width <= 0) return 0
            val configs = ReflectHelper.loadClassOrNull(root.javaClass.classLoader ?: return 0, "com.miui.utils.configs.MiuiConfigs")
            return if (configs != null && ReflectHelper.invokeStaticMethod(configs, "isFlipTinyScreen", root.context) == true) width else 0
        }

        private fun dimen(name: String): Int =
            HostIds.dimen(root.resources, root.context.packageName, name).takeIf { it != 0 }?.let(root.resources::getDimensionPixelSize) ?: 0

        private fun set(system: SideInsets, wanted: SideInsets) {
            val rtl = content.layoutDirection == View.LAYOUT_DIRECTION_RTL
            if (content.paddingLeft != wanted.left || content.paddingRight != wanted.right) {
                content.setPadding(wanted.left, content.paddingTop, wanted.right, content.paddingBottom)
            }
            dotArea?.layoutParams?.takeIf { it.width >= 0 }?.let { params ->
                val change = if (rtl) wanted.left - system.left else wanted.right - system.right
                val width = (dotAreaWidth + change).coerceAtLeast(0)
                if (params.width != width) {
                    params.width = width
                    dotArea.layoutParams = params
                }
            }
            blocks?.keepCamera(system.left - wanted.left, system.right - wanted.right, fixedWidth)
        }

        private fun px(dp: Float): Int =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, root.resources.displayMetrics).roundToInt()

        companion object {
            fun of(root: ViewGroup, kind: Kind): Bar? {
                fun find(name: String): View? =
                    HostIds.id(root.resources, root.context.packageName, name).takeIf { it != 0 }?.let(root::findViewById)
                val content = find(kind.content) ?: return null
                val blocks = if (kind == Kind.PHONE) {
                    Blocks(
                        start = find("phone_status_bar_left_container") ?: return null,
                        camera = find("cutout_space_view") ?: return null,
                        end = find("system_icon_area") ?: return null
                    )
                } else {
                    null
                }
                return Bar(root, kind, content, ReflectHelper.getFieldValue<View>(root, kind.dotArea), blocks)
            }
        }
    }

    /** The two halves of the bar and the space for the camera between them. */
    private class Blocks(val start: View, val camera: View, val end: View) {
        // On tablets the system lets the right block begin before its place, with a padding to match.
        private val startMargin = (start.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0
        private val endMargin = (end.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart ?: 0

        private fun isRtl() = start.layoutDirection == View.LAYOUT_DIRECTION_RTL

        fun left() = if (isRtl()) end else start

        fun keepCamera(leftOut: Int, rightOut: Int, fixedWidth: Int?) {
            val rtl = isRtl()
            val startParams = start.layoutParams as? LinearLayout.LayoutParams ?: return
            val endParams = end.layoutParams as? LinearLayout.LayoutParams ?: return
            val shares = camera.visibility != View.GONE && startParams.weight > 0f && endParams.weight > 0f
            val gaps = if (shares) BlockGaps.of(leftOut, rightOut) else BlockGaps.NONE
            // Where the system gives the left block a width of its own, that has to reach the camera again.
            val left = if (rtl) endParams else startParams
            if (fixedWidth != null && left.weight == 0f && left.width > 0) {
                val width = (fixedWidth + leftOut).coerceAtLeast(1)
                if (left.width != width) {
                    left.width = width
                    left().requestLayout()
                }
            }
            val startGap = startMargin + if (rtl) gaps.right else gaps.left
            val endGap = endMargin + if (rtl) gaps.left else gaps.right
            if (startParams.marginEnd != startGap) {
                startParams.marginEnd = startGap
                start.layoutParams = startParams
            }
            if (endParams.marginStart != endGap) {
                endParams.marginStart = endGap
                end.layoutParams = endParams
            }
        }
    }

    private companion object {
        const val PHONE_BAR = "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView"
        const val LOCK_SCREEN_BAR = "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView"

        const val TAG_BAR = 0x7A060005

        /** `privacy_dot_padding_start` and the dot after it, with a little left over at the edge. */
        const val DOT_ROOM_DP = 12f
    }
}

internal data class SideInsets(val left: Int, val right: Int)

/**
 * The padding of one side after a [change], which is negative towards the edge. It goes no further than [least], such as a
 * camera at that side in landscape, unless the system itself does.
 */
internal fun sideInset(system: Int, change: Int, least: Int): Int =
    if (change == 0) system else (system + change).coerceAtLeast(minOf(system, least).coerceAtLeast(0))

/**
 * Inner margins of the left and right block that keep the camera between them. Both blocks get half of the width that is
 * left, so when one side has moved further out than the other, the camera would be off by half of the difference.
 * The side that moved further leaves the difference free next to the camera.
 */
internal data class BlockGaps(val left: Int, val right: Int) {
    companion object {
        val NONE = BlockGaps(0, 0)

        fun of(leftOut: Int, rightOut: Int) =
            BlockGaps(left = (leftOut - rightOut).coerceAtLeast(0), right = (rightOut - leftOut).coerceAtLeast(0))
    }
}
