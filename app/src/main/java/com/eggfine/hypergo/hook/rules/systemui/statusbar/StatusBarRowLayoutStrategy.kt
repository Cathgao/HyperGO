package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Whole-row size and vertical offset for the collapsed status bar (`MiuiPhoneStatusBarView`).
 *
 * Verified against HyperOS 4 SystemUI `res/layout/status_bar.xml`:
 * `status_bar` > `status_bar_icons` > `status_bar_contents` holds the left block
 * (`phone_status_bar_left_container`: clock, notification icons, chips), `cutout_space_view` and the
 * right block (`system_icon_area`: system icons, signal, Wi-Fi, battery, network speed).
 *
 * Both blocks get one extra transform through [View.setAnimationMatrix]: scaled around their outer
 * edge (left block around its start, right block around its end, vertically around the center) and
 * shifted vertically. The animation matrix sits on top of the view's own translation / scale
 * properties, so MIUI's icon animations keep working, and per-icon sizes (battery, signal, clock...)
 * stay layout-based inside the blocks: they apply on top of the row, never recomputed separately.
 *
 * Only the collapsed status bar is touched; Control Center headers and the keyguard status bar are
 * separate view trees.
 */
class StatusBarRowLayoutStrategy : HookStrategy {
    override val id: String = "statusbar_row_layout"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusBarViews = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()

    /** Kept enabled with the module so the row can be changed live from settings. */
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val phoneSbCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView",
            module
        ) ?: return handles

        for (name in listOf("onFinishInflate", "onAttachedToWindow")) {
            if (phoneSbCls.declaredMethods.none { it.name == name && it.parameterCount == 0 }) continue
            ReflectHelper.findMethodExactOrR8(phoneSbCls, name)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_$name", m) { chain, _ ->
                    val sbView = chain.thisObject as? ViewGroup ?: return@hookAfter
                    statusBarViews[System.identityHashCode(sbView)] = WeakReference(sbView)
                    mainHandler.post { applyRow(sbView, rowConfig(config)) }
                }?.let { handles.add(it) }
            }
        }

        config.addOnChangeListener {
            mainHandler.post { applyAll(rowConfig(config)) }
        }
        return handles
    }

    private fun rowConfig(config: HookConfigStore): StatusBarConfig =
        if (config.moduleEnabled) config.statusBar else StatusBarConfig()

    private fun applyAll(sb: StatusBarConfig) {
        for ((key, ref) in statusBarViews.entries) {
            val v = ref.get()
            if (v == null) {
                statusBarViews.remove(key)
                continue
            }
            applyRow(v, sb)
        }
    }

    private fun applyRow(sbView: ViewGroup, sb: StatusBarConfig) {
        val scale = sb.rowScale.coerceIn(MIN_SCALE, MAX_SCALE).let { if (abs(it - 1f) < 0.005f) 1f else it }
        val dyPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            sb.rowOffsetYDp.coerceIn(-MAX_OFFSET_DP, MAX_OFFSET_DP),
            sbView.resources.displayMetrics
        ).let { if (abs(it) < 0.5f) 0f else it }

        val left = findChild(sbView, "phone_status_bar_left_container")
        val right = findChild(sbView, "system_icon_area")
        left?.let { attachBlock(it, anchorStart = true, scale, dyPx) }
        right?.let { attachBlock(it, anchorStart = false, scale, dyPx) }
    }

    private fun findChild(root: ViewGroup, idName: String): View? {
        val id = root.resources.getIdentifier(idName, "id", root.context.packageName)
        return if (id != 0) root.findViewById(id) else null
    }

    private fun attachBlock(block: View, anchorStart: Boolean, scale: Float, dyPx: Float) {
        block.setTag(TAG_ROW_TRANSFORM, RowTransform(anchorStart, scale, dyPx))
        if (block.getTag(TAG_ROW_LISTENER) == null) {
            // Size or direction changes move the pivot, so recompute the matrix after every layout.
            val listener = View.OnLayoutChangeListener { v, l, t, r, b, ol, ot, or_, ob ->
                if (r - l != or_ - ol || b - t != ob - ot) {
                    updateMatrix(v)
                }
            }
            block.addOnLayoutChangeListener(listener)
            block.setTag(TAG_ROW_LISTENER, listener)
        }
        updateMatrix(block)
    }

    private fun updateMatrix(block: View) {
        val t = block.getTag(TAG_ROW_TRANSFORM) as? RowTransform ?: return
        if (t.scale == 1f && t.dyPx == 0f) {
            if (block.getTag(TAG_ROW_APPLIED) == true) {
                block.setAnimationMatrix(null)
                block.setTag(TAG_ROW_APPLIED, false)
                block.invalidate()
            }
            return
        }
        val w = block.width
        val h = block.height
        if (w <= 0 || h <= 0) return // laid out later: the layout listener applies it then
        val rtl = block.layoutDirection == View.LAYOUT_DIRECTION_RTL
        // The block's outer edge is its start (left block) or its end (right block).
        val pivotAtLeft = t.anchorStart != rtl
        val m = Matrix().apply {
            setScale(t.scale, t.scale, if (pivotAtLeft) 0f else w.toFloat(), h / 2f)
            postTranslate(0f, t.dyPx)
        }
        block.setAnimationMatrix(m)
        block.setTag(TAG_ROW_APPLIED, true)
        block.invalidate()
        (block.parent as? View)?.invalidate()
    }

    private data class RowTransform(val anchorStart: Boolean, val scale: Float, val dyPx: Float)

    companion object {
        const val MIN_SCALE = 0.6f
        const val MAX_SCALE = 1.4f
        const val MAX_OFFSET_DP = 8f
        private const val TAG_ROW_TRANSFORM = 0x7A060001
        private const val TAG_ROW_LISTENER = 0x7A060002
        private const val TAG_ROW_APPLIED = 0x7A060003
    }
}
