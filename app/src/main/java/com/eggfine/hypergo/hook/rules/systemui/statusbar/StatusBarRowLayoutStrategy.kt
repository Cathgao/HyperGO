package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.res.Configuration
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.changesShadeClock
import com.eggfine.hypergo.hook.rules.systemui.HostIds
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
 * While Control Center opens or closes, SystemUI hides the status bar and moves a copy of its icons
 * (`ControlCenterFakeStatusIcons`) between the status bar and the header, cross-fading it with the
 * header's own icons. That movement ignores animation matrices, so both get the row's transform here,
 * fading out with the expansion (`ControlCenterHeaderExpandController.controlCenterCallback`).
 *
 * The notification shade does the same with the time: its large clock starts at the place of the one in
 * the status bar, but always in the size and at the height that one has by default
 * (`NotificationHeaderExpandController.notificationCallback`). It is matched to what is really there.
 *
 * The lock screen has a status bar of its own (`MiuiKeyguardStatusBarView`). Unlocking hides it and shows
 * the other one in the same frame, without any animation of the size, so it gets the row's transform too.
 */
class StatusBarRowLayoutStrategy : HookStrategy {
    override val id: String = ID
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusBarViews = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()
    private val lockScreenBars = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()

    private var lastShade = WeakReference<Any>(null)
    private var lastExpansion = 0f
    private var centered = WeakReference<CenteredShadeClock>(null)
    private var warnedMissingHeader = false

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

        handles += installLockScreenHooks(module, classLoader, config)
        installControlCenterHook(module, classLoader)?.let { handles.add(it) }
        val shadeHook = installNotificationShadeHook(module, classLoader, config)
        if (shadeHook != null) {
            handles.add(shadeHook)
            // Sliding from Control Center back to notifications rewrites the same translations.
            val combined = ReflectHelper.loadClassOrNull(
                classLoader, "com.android.systemui.controlcenter.shade.CombinedHeaderController"
            )
            combined?.let { ReflectHelper.findMethodExactOrR8(it, "onSwitchProgressChanged", Float::class.javaPrimitiveType!!) }
                ?.let { method ->
                    ReflectHelper.hookAfter(module, "${id}_shade_switch", method) { chain, _ ->
                        val pair = centered.get() ?: return@hookAfter
                        val progress = chain.getArg(0) as? Float ?: return@hookAfter
                        if (progress > .5f && ReflectHelper.getFieldValue<TextView>(chain.thisObject, "notificationBigTime") === pair.clock) {
                            pair.update()
                        }
                    }?.let { handles.add(it) }
                }
        } else {
            HookLogger.warn(module, "shade_clock_unavailable", "id=$id reason=expansion_callback_missing")
        }

        // With two rows, this one moves up to make room for the other.
        DualRowHosts.addSecondRowListener { mainHandler.post { applyAll(rowConfig(config)) } }

        config.observeStatusBar(RefreshOn::rows) {
            mainHandler.post {
                val sb = rowConfig(config)
                applyAll(sb)
                // The shade may already be fully open with no further expansion event.
                if (sb.changesShadeClock || centered.get() != null) {
                    lastShade.get()?.let { controller ->
                        runCatching { syncLargeClock(controller, lastExpansion, sb) }
                            .onFailure { HookLogger.warn(module, "shade_clock_refresh_failed", "id=$id", it) }
                    }
                }
            }
        }
        return handles
    }

    private fun installLockScreenHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView",
            module
        ) ?: return emptyList()
        return listOf("onFinishInflate", "onAttachedToWindow").mapNotNull { name ->
            if (cls.declaredMethods.none { it.name == name && it.parameterCount == 0 }) return@mapNotNull null
            val method = ReflectHelper.findMethodExactOrR8(cls, name) ?: return@mapNotNull null
            ReflectHelper.hookAfter(module, "${id}_lock_$name", method) { chain, _ ->
                val bar = chain.thisObject as? ViewGroup ?: return@hookAfter
                lockScreenBars[System.identityHashCode(bar)] = WeakReference(bar)
                mainHandler.post { followLockScreenBar(bar, config) }
            }
        }
    }

    /** The room beside the camera is only known after a layout, so the row is checked after each one. */
    private fun followLockScreenBar(bar: ViewGroup, config: HookConfigStore) {
        if (bar.getTag(TAG_LOCK_ROW) == null) {
            val content = findChild(bar, "keyguard_status_bar_content") ?: return
            val start = findChild(bar, "keyguard_status_bar_left_side") ?: return
            val end = findChild(bar, "status_icon_area") ?: return
            bar.setTag(TAG_LOCK_ROW, LockScreenRow(start, end, findChild(bar, "cutout_space_view")))
            content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyLockScreenRow(bar, rowConfig(config)) }
        }
        applyLockScreenRow(bar, rowConfig(config))
    }

    private class LockScreenRow(val start: View, val end: View, val camera: View?)

    /** There is only one row on the lock screen, so the settings for two rows do not count here. */
    private fun applyLockScreenRow(bar: ViewGroup, sb: StatusBarConfig) {
        val row = bar.getTag(TAG_LOCK_ROW) as? LockScreenRow ?: return
        val scale = effectiveScale(sb.rowScale)
        val dyPx = offsetPx(bar, sb.rowOffsetYDp)
        // The name of the carrier can fill all the space up to the camera.
        val camera = row.camera?.takeIf { it.visibility == View.VISIBLE && it.width > 0 }
        val room = when {
            camera == null -> null
            row.start.layoutDirection == View.LAYOUT_DIRECTION_RTL -> row.start.right - camera.right
            else -> camera.left - row.start.left
        }
        val startScale = scaleWithin(scale, row.start.width, room)
        for ((view, wanted) in listOf(
            row.start to RowTransform(anchorStart = true, startScale, dyPx),
            row.end to RowTransform(anchorStart = false, scale, dyPx)
        )) {
            if (RowTransforms.of(view) != wanted) RowTransforms.attach(view, wanted)
        }
    }

    private fun installControlCenterHook(
        module: XposedModule,
        classLoader: ClassLoader
    ): XposedInterface.HookHandle? {
        val controllerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.ControlCenterHeaderExpandController",
            module
        ) ?: return null
        val callbackCls = ReflectHelper.findFieldOrNull(controllerCls, "controlCenterCallback")?.type ?: return null
        val onExpansionChanged = ReflectHelper.findMethodExactOrR8(
            callbackCls,
            "onExpansionChanged",
            Float::class.javaPrimitiveType!!
        ) ?: return null
        return ReflectHelper.hookAfter(module, "${id}_control_center", onExpansionChanged) { chain, _ ->
            val expansion = chain.getArg(0) as? Float ?: return@hookAfter
            if (expansion !in 0f..1f) return@hookAfter
            val icons = headerIconsOf(chain.thisObject ?: return@hookAfter, controllerCls) ?: return@hookAfter
            syncHeaderIcons(icons, collapsed = 1f - expansion)
        }
    }

    /** Views of the Control Center header; they live as long as SystemUI. */
    private class HeaderIcons(
        val callback: Any,
        val controller: Any,
        val realIconsHolder: Any,
        val copy: View,
        val own: View
    )

    private var headerIcons: HeaderIcons? = null

    private fun headerIconsOf(callback: Any, controllerCls: Class<*>): HeaderIcons? {
        headerIcons?.takeIf { it.callback === callback }?.let { return it }
        val controller = callback.javaClass.declaredFields
            .firstOrNull { it.type == controllerCls }
            ?.apply { isAccessible = true }
            ?.get(callback) ?: return null
        val header = ReflectHelper.invokeMethod(
            ReflectHelper.getFieldValue<Any>(controller, "headerController"),
            "get"
        ) ?: return null
        val copyDelegate = ReflectHelper.getFieldValue<Any>(
            ReflectHelper.getFieldValue<Any>(header, "controlCenterFakeStatusBar"),
            "delegate"
        )
        return HeaderIcons(
            callback = callback,
            controller = controller,
            realIconsHolder = ReflectHelper.getFieldValue<Any>(controller, "controlCenterFakeViewController")
                ?: return null,
            copy = ReflectHelper.getFieldValue<View>(copyDelegate, "statusBarArea") ?: return null,
            own = ReflectHelper.getFieldValue<View>(header, "controlCenterSystemIcons") ?: return null
        ).also { headerIcons = it }
    }

    /** @param collapsed 1 when the icons sit in the status bar, 0 when Control Center is open */
    private fun syncHeaderIcons(icons: HeaderIcons, collapsed: Float) {
        // On the lock screen these are the icons of the status bar there.
        val real = ReflectHelper.getFieldValue<View>(icons.realIconsHolder, "realSystemIcons")
        var block: View? = real
        var left = 0
        var top = 0
        while (block != null && RowTransforms.of(block) == null) {
            left += block.left
            top += block.top
            block = block.parent as? View
        }
        val row = block?.let(RowTransforms::of)
        if (real == null || block == null || row == null || (row.scale == 1f && row.dyPx == 0f)) {
            for (view in listOf(icons.copy, icons.own)) {
                if (RowTransforms.isApplied(view)) RowTransforms.attach(view, RowTransform(false, 1f, 0f))
            }
            return
        }

        // The copy lines up with the real icons, so it needs the pivot of the real block.
        val rtl = block.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val pivotDx = if (rtl) -left.toFloat() else (block.width - left - real.width).toFloat()
        val pivotDy = block.height / 2f - (top + real.height / 2f)
        val transform = RowTransform(
            anchorStart = false,
            scale = 1f + (row.scale - 1f) * collapsed,
            dyPx = row.dyPx * collapsed,
            pivotDx = pivotDx,
            pivotDy = pivotDy
        )
        RowTransforms.attach(icons.copy, transform)
        // The header's own icons line up without the battery, which can have another width there.
        val batteryWidthDiff = ReflectHelper.getFieldValue<Int>(icons.controller, "batteryWidthDiff") ?: 0
        RowTransforms.attach(icons.own, transform.copy(pivotDx = pivotDx + batteryWidthDiff))
    }

    private fun installNotificationShadeHook(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): XposedInterface.HookHandle? {
        val controllerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.NotificationHeaderExpandController",
            module
        ) ?: return null
        val callbackCls = ReflectHelper.findFieldOrNull(controllerCls, "notificationCallback")?.type ?: return null
        val controllerOf = callbackCls.declaredFields.firstOrNull { it.type == controllerCls }
            ?.apply { isAccessible = true } ?: return null
        val onExpansionChanged = ReflectHelper.findMethodExactOrR8(
            callbackCls,
            "onExpansionChanged",
            Float::class.javaPrimitiveType!!
        ) ?: return null
        return ReflectHelper.hookAfter(module, "${id}_notification_shade", onExpansionChanged) { chain, _ ->
            val expansion = chain.getArg(0) as? Float ?: return@hookAfter
            // SystemUI leaves everything as it is outside of this range.
            if (expansion !in 0f..1f) return@hookAfter
            val controller = controllerOf.get(chain.thisObject) ?: return@hookAfter
            if (lastShade.get() !== controller) lastShade = WeakReference(controller)
            lastExpansion = expansion
            syncLargeClock(controller, expansion, rowConfig(config))
        }
    }

    /** @param expansion 0 when the clock sits in the status bar, 1 when the shade is open */
    private fun syncLargeClock(controller: Any, expansion: Float, sb: StatusBarConfig) {
        val header = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(controller, "headerController"), "get")
        val large = ReflectHelper.getFieldValue<TextView>(header, "notificationBigTime")
            ?: ReflectHelper.getFieldValue<TextView>(
                ReflectHelper.getFieldValue<Any>(header, "notificationHeaderView"), "mBigTime"
            ) ?: return
        val base = rowClockTransform(controller, large, expansion, sb)
        var pair = centered.get()?.takeUnless { it.released }
        if (pair != null && (!sb.changesShadeClock || pair.clock !== large)) {
            pair.release()
            centered.clear()
            pair = null
        }
        if (sb.changesShadeClock && pair == null) {
            val host = large.parent as? ViewGroup
            val date = ReflectHelper.getFieldValue<TextView>(header, "notificationDateTime")
                ?: ReflectHelper.getFieldValue<TextView>(host, "mDateView")
            if (host != null && date != null && date !== large && date.parent === host) {
                pair = CenteredShadeClock(
                    host, large, date,
                    ReflectHelper.getFieldValue(host, "mCarrierContainer"),
                    ReflectHelper.getFieldValue(host, "mStatusBarPrivacyContainer")
                ) { obstacle -> HookReport.remark(id, obstacle?.code) }
                centered = WeakReference(pair)
            } else if (!warnedMissingHeader) {
                warnedMissingHeader = true
                HookLogger.debug { "event=shade_clock_unavailable reason=header_views_missing" }
            }
        }
        pair?.update(expansion, sb.centerShadeClockScale, sb.centerShadeClock)
        if (base != IDENTITY || RowTransforms.isApplied(large)) RowTransforms.attach(large, base)
    }

    private fun rowClockTransform(
        controller: Any, large: TextView, expansion: Float, sb: StatusBarConfig
    ): RowTransform {
        val clock = ReflectHelper.getFieldValue<TextView>(
            ReflectHelper.getFieldValue<Any>(controller, "miuiPhoneStatusBarClockController"),
            "statusBarClock"
        )
        val defaultSize = ReflectHelper.getFieldValue<Int>(controller, "statusBarClockSize")?.toFloat() ?: 0f
        val largeSize = ReflectHelper.getFieldValue<Int>(controller, "bigTimeSize")?.toFloat() ?: 0f
        // In landscape the large clock does not come out of the status bar.
        val isPortrait = large.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        if (clock == null || !isPortrait || clock.width == 0 || defaultSize <= 0f || largeSize <= 0f) {
            return IDENTITY
        }

        var block: View? = clock
        var left = 0
        var top = 0
        while (block != null && RowTransforms.of(block) == null) {
            left += block.left
            top += block.top
            block = block.parent as? View
        }
        val row = block?.let(RowTransforms::of)
        val rowScale = row?.scale ?: 1f

        val collapsed = 1f - expansion
        fun sizeFrom(start: Float) = start + (largeSize - start) * expansion
        // How far the row moves the start edge and the middle of the clock.
        var dx = 0f
        var dy = 0f
        if (block != null && row != null) {
            val rtl = block.layoutDirection == View.LAYOUT_DIRECTION_RTL
            dx = (rowScale - 1f) * if (rtl) (left + clock.width - block.width) else left
            dy = row.dyPx + (rowScale - 1f) * (top + clock.height / 2f - block.height / 2f)
        }
        return RowTransform(
            anchorStart = true,
            scale = sizeFrom(timeSizeOf(clock, sb) * rowScale) / sizeFrom(defaultSize),
            dyPx = dy * collapsed,
            // The system moves the clock with its translation, on which this matrix comes on top.
            pivotDx = large.translationX,
            pivotDy = large.translationY,
            dxPx = dx * collapsed
        )
    }

    /** Text size of the time in the status bar; the parts of a segmented clock can have sizes of their own. */
    private fun timeSizeOf(clock: TextView, sb: StatusBarConfig): Float {
        val part = if (sb.clockEnabled && sb.clockSegmentsEnabled) {
            sb.clockSegmentText.segments.firstOrNull { it.sizeSp > 0f && TIME_TOKEN.containsMatchIn(it.text) }
        } else {
            null
        } ?: return clock.textSize
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, part.sizeSp, clock.resources.displayMetrics)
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
        for ((key, ref) in lockScreenBars.entries) {
            val bar = ref.get()
            if (bar == null) lockScreenBars.remove(key) else applyLockScreenRow(bar, sb)
        }
    }

    private fun applyRow(sbView: ViewGroup, sb: StatusBarConfig) {
        val twoRows = DualRowHosts.secondRowShown
        val scale = effectiveScale(sb.rowScale, if (twoRows) sb.dualRowTopScale else 1f)
        val dyPx = offsetPx(sbView, sb.rowOffsetYDp, if (twoRows) sb.dualRowDistanceDp / 2f else 0f)

        val left = findChild(sbView, "phone_status_bar_left_container")
        val right = findChild(sbView, "system_icon_area")
        left?.let { RowTransforms.attach(it, RowTransform(anchorStart = true, scale, dyPx)) }
        right?.let { RowTransforms.attach(it, RowTransform(anchorStart = false, scale, dyPx)) }
    }

    private fun effectiveScale(rowScale: Float, extra: Float = 1f): Float =
        (rowScale.coerceIn(MIN_SCALE, MAX_SCALE) * extra).let { if (abs(it - 1f) < 0.005f) 1f else it }

    private fun offsetPx(view: View, offsetDp: Float, upDp: Float = 0f): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        offsetDp.coerceIn(-MAX_OFFSET_DP, MAX_OFFSET_DP) - upDp,
        view.resources.displayMetrics
    ).let { if (abs(it) < 0.5f) 0f else it }

    private fun findChild(root: ViewGroup, idName: String): View? {
        val id = HostIds.id(root.resources, root.context.packageName, idName)
        return if (id != 0) root.findViewById(id) else null
    }

    companion object {
        const val ID = "statusbar_row_layout"
        private val IDENTITY = RowTransform(anchorStart = true, scale = 1f, dyPx = 0f)
        const val MIN_SCALE = 0.6f
        const val MAX_SCALE = 1.4f
        const val MAX_OFFSET_DP = 8f
        private const val TAG_LOCK_ROW = 0x7A060004

        /** [scale], or as much of it as fits when something [width] wide has only [room] to grow into. */
        fun scaleWithin(scale: Float, width: Int, room: Int?): Float {
            if (scale <= 1f || room == null || width <= 0) return scale
            return scale.coerceAtMost((room.toFloat() / width).coerceAtLeast(1f))
        }

        /** A token with the hour, such as `{HH:mm}`. */
        private val TIME_TOKEN = Regex("""\{[^}]*[HhKk]{1,2}[^a-zA-Z}]{0,3}(?:m|\})""")
    }
}

/** [pivotDx] and [pivotDy] move the pivot away from the middle of the view's outer edge. */
internal data class RowTransform(
    val anchorStart: Boolean,
    val scale: Float,
    val dyPx: Float,
    val pivotDx: Float = 0f,
    val pivotDy: Float = 0f,
    val dxPx: Float = 0f
)

/** Scales and shifts a block of the status bar with its animation matrix, see [StatusBarRowLayoutStrategy]. */
internal object RowTransforms {
    private const val TAG_ROW_TRANSFORM = 0x7A060001
    private const val TAG_ROW_LISTENER = 0x7A060002
    private const val TAG_ROW_APPLIED = 0x7A060003

    fun of(block: View): RowTransform? = block.getTag(TAG_ROW_TRANSFORM) as? RowTransform

    fun isApplied(block: View): Boolean = block.getTag(TAG_ROW_APPLIED) == true

    fun attach(block: View, transform: RowTransform) {
        block.setTag(TAG_ROW_TRANSFORM, transform)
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
        if (t.scale == 1f && t.dyPx == 0f && t.dxPx == 0f) {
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
            setScale(t.scale, t.scale, (if (pivotAtLeft) 0f else w.toFloat()) + t.pivotDx, h / 2f + t.pivotDy)
            postTranslate(t.dxPx, t.dyPx)
        }
        block.setAnimationMatrix(m)
        block.setTag(TAG_ROW_APPLIED, true)
        block.invalidate()
        (block.parent as? View)?.invalidate()
    }
}
