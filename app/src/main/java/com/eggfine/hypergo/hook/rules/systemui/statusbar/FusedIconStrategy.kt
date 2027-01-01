package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.FusedIconPainter
import com.eggfine.hypergo.hook.core.FusedIconState
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.ceil

/**
 * One icon for battery, Wi-Fi and mobile signal, in the place of the system battery.
 *
 * It is drawn by a view inside of `MiuiBatteryMeterView`, whose own content is made invisible, in the status
 * bar, on the lock screen and in Control Center alike. So whatever SystemUI does with the battery, such as
 * moving it into Control Center or hiding it while the island shows it, happens to the icon as well.
 *
 * Verified against HyperOS 4.0.6.0: `MiuiBatteryMeterView.onMeasure`, `onLayout` (both only know the views
 * of the system), `mLayoutFromTag` (0 status bar, 1 lock screen, 5 the copy that moves into Control Center,
 * 6 Control Center) and `ModernStatusBarView.isIconVisible`, on which `MiuiStatusIconContainer` leaves
 * out an icon. `updateLightDarkTint(ArrayList, float, int, int, int, boolean)`, in 4.0.10.0 as well: only its second
 * argument follows the fade into the always-on display (`doAnimateColor`), `mDarkIntensity` does not.
 */
class FusedIconStrategy : HookStrategy {
    override val id: String = "statusbar_fused_icon"
    override val targetPackage: String = "com.android.systemui"
    override val helpers: List<Class<*>> get() = listOf(StatusSignals::class.java, FusedIcons::class.java, FusedIconView::class.java)

    override fun switchedOff(config: StatusBarConfig) = config.copy(fusedIconEnabled = false)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val signalIcons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val batteryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiBatteryMeterView",
            module
        ) ?: return handles
        val int = Int::class.javaPrimitiveType!!
        val bool = Boolean::class.javaPrimitiveType!!
        fun effective() = if (config.moduleEnabled) config.statusBar else StatusBarConfig()

        fun after(name: String, vararg types: Class<*>, action: (ViewGroup, XposedInterface.Chain) -> Unit) {
            val method = batteryCls.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.contentEquals(types) }
                ?: ReflectHelper.findMethodExactOrR8(batteryCls, name, *types)?.takeIf { it.declaringClass == batteryCls }
                ?: return
            ReflectHelper.hookAfter(module, "${id}_$name", method) { chain, _ ->
                (chain.thisObject as? ViewGroup)?.let { action(it, chain) }
            }?.let { handles.add(it) }
        }

        after("onAttachedToWindow") { battery, _ -> FusedIcons.sync(battery, module, effective()) }
        after("onMeasure", int, int) { battery, chain -> FusedIcons.of(battery)?.measureIn(battery, chain.getArg(1) as Int) }
        after("onLayout", bool, int, int, int, int) { battery, _ -> FusedIcons.of(battery)?.layoutIn(battery) }
        after("updateChargeAndText") { battery, _ -> FusedIcons.refresh(battery) }
        val before = handles.size
        // It runs `onDarkChangedInternal` first. While the phone goes to sleep only what is passed on here changes.
        after("updateLightDarkTint", ArrayList::class.java, Float::class.javaPrimitiveType!!, int, int, int, bool) { battery, chain ->
            // Texts in two rows look at it before the next frame.
            if (BackgroundLight.update(battery, effective(), chain.getArg(0), chain.getArg(1))) battery.invalidate()
            FusedIcons.refresh(battery)
        }
        val isTold = handles.size > before
        after("onDarkChangedInternal") { battery, _ ->
            if (!isTold && BackgroundLight.update(battery, effective())) battery.invalidate()
            FusedIcons.refresh(battery)
        }
        after("onPowerSaveChanged", bool) { battery, _ -> FusedIcons.refresh(battery) }
        after("onPerformanceModeChanged", bool) { battery, _ -> FusedIcons.refresh(battery) }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.statusbar.pipeline.shared.ui.view.ModernStatusBarView")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isIconVisible")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_originals", m) { chain ->
                    val view = chain.thisObject as? View
                    val isReplaced = config.moduleEnabled && config.statusBar.fusedIconEnabled &&
                        ReflectHelper.getFieldValue<String>(view, "slot") in config.statusBar.slotsInFusedIcon
                    if (view != null && Looper.myLooper() == Looper.getMainLooper()) {
                        signalIcons += view
                        // The container only leaves it out of the row: it stays VISIBLE at the start of the
                        // container, and every layout sets its alpha back to 1.
                        val seen = if (isReplaced) 0f else 1f
                        if (view.transitionAlpha != seen) view.transitionAlpha = seen
                    }
                    if (isReplaced) false else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        handles += StatusSignals.install(module, classLoader, id, config, signalIcons)
        StatusSignals.onChanged = { FusedIcons.refreshAll() }

        config.observeStatusBar(RefreshOn::fusedIcon) {
            mainHandler.post {
                // Which cards are hidden is one of the settings.
                StatusSignals.update()
                FusedIcons.syncAll(module, effective())
                signalIcons.forEach { it.requestLayout() }
            }
        }
        return handles
    }
}

/** The icons that are in use, one per battery of the system. Main thread only. */
internal object FusedIcons {
    private const val TAG_ICON = 0x7A080001
    private val batteries: MutableSet<ViewGroup> = Collections.newSetFromMap(WeakHashMap())

    /** Scale of the first row while the icon is as high as both; `null` when it is in one row. */
    var twoRowScale: Float? = null
        set(value) {
            if (field == value) return
            field = value
            batteries.forEach { it.requestLayout() }
        }

    fun of(battery: View): FusedIconView? = battery.getTag(TAG_ICON) as? FusedIconView

    fun sync(battery: ViewGroup, module: XposedModule, sb: StatusBarConfig) {
        batteries += battery
        val current = of(battery)
        if (!sb.fusedIconEnabled) {
            if (current == null) return
            battery.setTag(TAG_ICON, null)
            battery.removeView(current)
            for (i in 0 until battery.childCount) battery.getChildAt(i).transitionAlpha = 1f
            battery.requestLayout()
            return
        }
        val icon = current ?: FusedIconView(battery.context).also {
            // Folme animates the alpha of these views, so that is not used here.
            for (i in 0 until battery.childCount) battery.getChildAt(i).transitionAlpha = 0f
            battery.setTag(TAG_ICON, it)
            battery.addView(it)
        }
        icon.apply(module, sb)
        battery.requestLayout()
        refresh(battery)
    }

    fun syncAll(module: XposedModule, sb: StatusBarConfig) = batteries.toList().forEach { sync(it, module, sb) }

    fun refreshAll() = batteries.toList().forEach(::refresh)

    fun refresh(battery: ViewGroup) {
        val icon = of(battery) ?: return
        val signals = StatusSignals.current
        icon.show(
            FusedIconState(
                level = ReflectHelper.getFieldValue<Int>(battery, "mLevel") ?: 0,
                isCharging = ReflectHelper.getFieldValue<Boolean>(battery, "mCharging") == true,
                isSaving = ReflectHelper.getFieldValue<Boolean>(battery, "mPowerSave") == true,
                isPerformanceMode = ReflectHelper.getFieldValue<Boolean>(battery, "mPerformanceMode") == true,
                sim1 = signals.sim1,
                sim2 = signals.sim2,
                dataSignal = signals.data,
                wifi = signals.wifi,
                networkType = signals.networkType,
                fiveGa = icon.fiveGa
            ),
            BatteryHookStrategy.tintOf(battery),
            if (icon.hasColorsOnLight) BackgroundLight.of(battery) else 0f
        )
    }

    /** Whether the size of this battery depends on [twoRowScale]: the status bar and the copy of it. */
    fun followsRows(battery: View): Boolean =
        ReflectHelper.getFieldValue<Int>(battery, "mLayoutFromTag").let { it == 0 || it == 5 }
}

internal class FusedIconView(context: Context) : View(context) {
    private val painter = FusedIconPainter()
    private var style = FusedIconStyle()
    var fiveGa = FiveGaStyle()
        private set
    private var state = FusedIconState()
    private var ink = Color.WHITE
    private var light = 0f
    private var flow = -1f
    private var flowStart = 0L

    val hasColorsOnLight: Boolean get() = style.hasColorsOnLight

    /** In pixels, before anything around it scales it. */
    var iconHeight = 0f
        private set

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun apply(module: XposedModule, sb: StatusBarConfig) {
        style = sb.fusedIconStyle
        fiveGa = sb.fiveGa
        painter.typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        if (sb.fontEnabled && sb.fontWeightBattery >= 100) {
            painter.typeface = StatusBarFontHelper.resolveTypeface(module, sb, sb.fontWeightBattery)
        }
        invalidate()
    }

    /** @param newLight see [BackgroundLight] */
    fun show(newState: FusedIconState, newInk: Int, newLight: Float) {
        if (state == newState && ink == newInk && light == newLight) return
        val startsCharging = newState.isCharging && !state.isCharging
        state = newState
        ink = newInk
        light = newLight
        if (startsCharging) startFlow() else if (!newState.isCharging) stopFlow()
        invalidate()
    }

    fun measureIn(battery: ViewGroup, heightSpec: Int) {
        val density = resources.displayMetrics.density
        val twoRowScale = FusedIcons.twoRowScale?.takeIf { FusedIcons.followsRows(battery) }
        val usual = if (twoRowScale == null) FusedIconStyle.HEIGHT_DP else FusedIconStyle.TWO_ROW_HEIGHT_DP / twoRowScale
        var height = usual * density * style.size / 100f
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) height = height.coerceAtMost(MeasureSpec.getSize(heightSpec).toFloat())
        iconHeight = height
        val width = ceil(height * style.aspect).toInt() + battery.paddingStart + battery.paddingEnd
        setMeasured.invoke(battery, width, ceil(height).toInt())
    }

    fun layoutIn(battery: ViewGroup) = layout(battery.paddingLeft, 0, battery.width - battery.paddingRight, battery.height)

    override fun onDraw(canvas: Canvas) = SafeModeFuse.draw(canvas, "statusbar_fused_icon") {
        painter.draw(canvas, width / 2f, height / 2f, iconHeight, style, state, ink, flow, light)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (state.isCharging) startFlow()
    }

    override fun onDetachedFromWindow() {
        stopFlow()
        super.onDetachedFromWindow()
    }

    // Light runs along the edge for a moment, then rests: drawing all the time would keep the screen busy.
    private fun startFlow() {
        stopFlow()
        if (style.chargingColor == null || !isAttachedToWindow) return
        flowStart = System.nanoTime()
        postOnAnimation(flowStep)
    }

    private fun stopFlow() {
        removeCallbacks(flowStep)
        removeCallbacks(flowAgain)
        flow = -1f
    }

    private val flowAgain = Runnable { startFlow() }

    private val flowStep = object : Runnable {
        override fun run() {
            val seconds = (System.nanoTime() - flowStart) / 1e9f
            val isSeen = isShown && context.getSystemService(PowerManager::class.java)?.isInteractive != false
            if (seconds < FLOW_ROUNDS * FLOW_SECONDS && isSeen) {
                flow = seconds / FLOW_SECONDS % 1f
                postOnAnimationDelayed(this, FLOW_FRAME_MS)
            } else {
                flow = -1f
                postDelayed(flowAgain, FLOW_REST_MS)
            }
            invalidate()
        }
    }

    private companion object {
        const val FLOW_SECONDS = 2.2f
        const val FLOW_ROUNDS = 2
        const val FLOW_FRAME_MS = 24L
        const val FLOW_REST_MS = 20_000L

        val setMeasured: Method by lazy {
            View::class.java.getDeclaredMethod("setMeasuredDimension", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .apply { isAccessible = true }
        }
    }
}
