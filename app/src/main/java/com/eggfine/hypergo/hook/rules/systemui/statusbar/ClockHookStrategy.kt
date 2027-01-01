package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.eggfine.hypergo.hook.core.BatteryValues
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SegmentRenderer
import com.eggfine.hypergo.hook.core.SegmentScale
import com.eggfine.hypergo.hook.core.SegmentText
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WeatherValues
import com.eggfine.hypergo.hook.core.shadeDatePattern
import com.eggfine.hypergo.hook.core.shadeTimePattern
import com.eggfine.hypergo.hook.core.statusBarTimePattern
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Module 1.1: Status bar clock formatting (Quick & Geek modes), 1s ticker, fixed width,
 * size/padding/alignment/disable-anim/fix-color, and global variable font & weights.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `MiuiClock`: `updateTime()`, `updateLightDarkTint$2(...)`, fields `mClockMode`, `mUseTint`,
 *   `mTint`, `mLightColor`, `mDarkColor`, `mDarkIntensity`, `mAreas`, `mNonAdaptedColor`
 * - `MiuiStatusBarClockController`: `updateTime$1()`, `onDensityOrFontScaleChanged()`, `onMiuiThemeChanged(Z)`
 * - `HomeStatusBarViewBinderInjector`: `hideClock(Z)` / `showClock(Z)`
 * - `MiuiNotificationHeaderView`: `updateResources$16()`, `onMiuiThemeChanged(Z)` (`mBigTime`, `mDateView`)
 * - `ControlCenterHeaderController`: `onInit()`, `updateDimens()`, `onMiuiThemeChanged(Z)` (`dateView`)
 * - `ControlCenterCarrierText` (`carrierTextView`, `hdText`, `plusText`) & `MiuiCarrierTextLayout` (`carrierSeparatorText`)
 *   & `MiuiKeyguardStatusBarView.onMiuiThemeChanged(Z)`
 */
class ClockHookStrategy : HookStrategy {
    override val id: String = "statusbar_clock_and_font"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tickerRunnable: Runnable? = null

    /** True while the seconds ticker drives `updateTime`, so hidden clocks can be skipped. Main thread only. */
    private var inSecondTick = false

    @Volatile
    private var powerManager: PowerManager? = null

    @Volatile
    private var latestConfig: StatusBarConfig = StatusBarConfig()

    @Volatile
    private var controllerRef: WeakReference<Any>? = null

    private val trackedClocks = ConcurrentHashMap<Int, WeakReference<TextView>>()
    private val trackedNotifHeaders = ConcurrentHashMap<Int, WeakReference<Any>>()
    private val trackedCcHeaders = ConcurrentHashMap<Int, WeakReference<Any>>()
    private val trackedCarrierViews = ConcurrentHashMap<Int, WeakReference<Any>>()
    private val trackedCarrierLayouts = ConcurrentHashMap<Int, WeakReference<Any>>()

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        latestConfig = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
        mainHandler.post { ensureSecondTickerState(latestConfig) }

        val darkExtCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.DarkIconDispatcherExt"
        )

        // 1. Hook MiuiClock.updateTime() & updateLightDarkTint$2(...)
        val miuiClockCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiClock",
            module
        )
        if (miuiClockCls != null) {
            ReflectHelper.findMethodExactOrR8(miuiClockCls, "updateTime")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_update_time", m) { chain ->
                    val clockView = chain.thisObject as? TextView ?: return@hookSafe chain.proceed()
                    // Seconds tick: a clock that isn't on screen is refreshed by the next tick once shown.
                    if (inSecondTick && !clockView.isShown) {
                        return@hookSafe null
                    }
                    trackedClocks[System.identityHashCode(clockView)] = WeakReference(clockView)
                    captureClockInitialMetrics(clockView)
                    val sb = latestConfig
                    val mode = clockRole(clockView)

                    if (sb.clockEnabled && sb.clockHidePadDate && mode == 2) {
                        clockView.visibility = View.GONE
                        return@hookSafe null
                    } else if (mode == 2 && clockView.visibility == View.GONE && !(sb.clockEnabled && sb.clockHidePadDate)) {
                        val policyVis = ReflectHelper.getFieldValue<Int>(clockView, "mPolicyVisibility") ?: View.VISIBLE
                        if (policyVis == View.VISIBLE) {
                            clockView.visibility = View.VISIBLE
                        }
                    }

                    writeClock(module, clockView, mode, sb) { chain.proceed() }
                }?.let { handles.add(it) }
            }

            // Always install updateLightDarkTint$2 hook so clockFixColor can be toggled live at runtime
            ReflectHelper.findMethodByNameOrR8(miuiClockCls, "updateLightDarkTint", 6)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_fix_color", m) { chain, _ ->
                    // The system only draws it again when its own colour changes, which may be just once on the way.
                    (chain.thisObject as? TextView)?.let {
                        if (BackgroundLight.update(it, latestConfig, chain.getArg(0), chain.getArg(1))) it.invalidate()
                    }
                    val sb = config.statusBar
                    if (!sb.clockEnabled || !sb.clockFixColor) return@hookAfter
                    val clockView = chain.thisObject as? TextView ?: return@hookAfter
                    val areas = chain.getArg(0)
                    val rawIntensity = (chain.getArg(1) as? Float) ?: 0f
                    val tint = (chain.getArg(2) as? Int) ?: Color.WHITE
                    val useTint = (chain.getArg(5) as? Boolean) ?: false

                    val fixedColor = if (useTint && Color.alpha(tint) >= 0x40) {
                        ReflectHelper.getFieldValue<Int>(clockView, "mNonAdaptedColor")
                            ?.takeIf { Color.alpha(it) >= 0x40 }
                            ?: tint
                    } else {
                        val effDark = if (darkExtCls != null && areas != null) {
                            (ReflectHelper.invokeStaticMethod(
                                darkExtCls,
                                "getDarkIntensity",
                                areas,
                                clockView,
                                rawIntensity
                            ) as? Float) ?: rawIntensity
                        } else {
                            rawIntensity
                        }
                        if (effDark > 0f) SignalAndWifiDrawableRenderer.DARK_ICON_COLOR else Color.WHITE
                    }
                    ReflectHelper.setFieldValue(clockView, "mNonAdaptedColor", fixedColor)
                    clockView.setTextColor(fixedColor)
                }?.let { handles.add(it) }
            }
        }

        // 2. Hook MiuiStatusBarClockController.updateTime$1, onDensityOrFontScaleChanged & onMiuiThemeChanged
        val clockCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.MiuiStatusBarClockController",
            module
        )
        if (clockCtrlCls != null) {
            ReflectHelper.findConstructors(clockCtrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_init_$idx", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    controllerRef = WeakReference(ctrl)
                    ensureSecondTickerState(config.statusBar)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(clockCtrlCls, "updateTime", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_ticker", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    controllerRef = WeakReference(ctrl)
                    ensureSecondTickerState(config.statusBar)
                }?.let { handles.add(it) }
            }

            // Density & theme reloads reset MiuiClock fontSize and typeface without calling updateTime()!
            ReflectHelper.findMethodExactOrR8(clockCtrlCls, "onDensityOrFontScaleChanged")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_density", m) { chain, _ ->
                    refreshControllerClocks(module, chain.thisObject, config.statusBar)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                clockCtrlCls,
                "onMiuiThemeChanged",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_theme", m) { chain, _ ->
                    refreshControllerClocks(module, chain.thisObject, config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        // 3. Disable clock transition animation on HyperOS 4 HomeStatusBarViewBinderInjector
        val binderInjectorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderInjector"
        )
        if (binderInjectorCls != null) {
            listOf("hideClock", "showClock").forEach { methodName ->
                ReflectHelper.findMethodExactOrR8(binderInjectorCls, methodName, Boolean::class.javaPrimitiveType!!)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_$methodName", m) { chain ->
                        if (config.statusBar.clockEnabled && config.statusBar.clockDisableAnim) {
                            val args = chain.args.toMutableList()
                            if (args.isNotEmpty() && args[0] is Boolean) {
                                args[0] = false // animate = false
                                return@hookSafe chain.proceed(args.toTypedArray())
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. Notification header big clock & date font weight
        val notifHeaderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.qs.MiuiNotificationHeaderView"
        )
        if (notifHeaderCls != null) {
            ReflectHelper.findMethodByNameOrR8(notifHeaderCls, "updateResources", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_notif_header_font", m) { chain, _ ->
                    val host = chain.thisObject ?: return@hookAfter
                    trackedNotifHeaders[System.identityHashCode(host)] = WeakReference(host)
                    applyNotifHeaderFont(module, host, config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        // 5. Control center date font weight
        val ccHeaderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.ControlCenterHeaderController"
        )
        if (ccHeaderCls != null) {
            listOf("onInit", "updateDimens", "onDensityOrFontScaleChanged").forEach { methodName ->
                if (ccHeaderCls.declaredMethods.any { it.name == methodName && it.parameterCount == 0 }) {
                    ReflectHelper.findMethodExactOrR8(ccHeaderCls, methodName)?.let { m ->
                        ReflectHelper.hookAfter(module, "${id}_cc_${methodName}", m) { chain, _ ->
                            val host = chain.thisObject ?: return@hookAfter
                            trackedCcHeaders[System.identityHashCode(host)] = WeakReference(host)
                            applyCcHeaderFont(module, host, config.statusBar)
                        }?.let { handles.add(it) }
                    }
                }
            }
            if (ccHeaderCls.declaredMethods.any { it.name == "onMiuiThemeChanged" && it.parameterCount == 1 }) {
                ReflectHelper.findMethodExactOrR8(
                    ccHeaderCls,
                    "onMiuiThemeChanged",
                    Boolean::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_cc_theme", m) { chain, _ ->
                        val host = chain.thisObject ?: return@hookAfter
                        trackedCcHeaders[System.identityHashCode(host)] = WeakReference(host)
                        applyCcHeaderFont(module, host, config.statusBar)
                    }?.let { handles.add(it) }
                }
            }
        }

        // 6. Lockscreen & Control Center carrier label font weight
        //    Verified on OS4.0.6.0: ControlCenterCarrierText is a LinearLayout holding carrierTextView, hdText, plusText;
        //    MiuiCarrierTextLayout holds leftCarrierTextView, rightCarrierTextView, and carrierSeparatorText (and does NOT declare onFinishInflate!).
        val ccCarrierCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.ControlCenterCarrierText"
        )
        if (ccCarrierCls != null) {
            ReflectHelper.findConstructors(ccCarrierCls, 3).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_cc_carrier_init_$idx", ctor) { chain, _ ->
                    val carrierObj = chain.thisObject ?: return@hookAfter
                    trackedCarrierViews[System.identityHashCode(carrierObj)] = WeakReference(carrierObj)
                    applyControlCenterCarrierFont(module, carrierObj, config.statusBar)
                }?.let { handles.add(it) }
            }

            if (ccCarrierCls.declaredMethods.any { it.name == "setTextSize" && it.parameterCount == 1 }) {
                ReflectHelper.findMethodExactOrR8(
                    ccCarrierCls,
                    "setTextSize",
                    Float::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_cc_carrier_size", m) { chain, _ ->
                        val carrierObj = chain.thisObject ?: return@hookAfter
                        trackedCarrierViews[System.identityHashCode(carrierObj)] = WeakReference(carrierObj)
                        applyControlCenterCarrierFont(module, carrierObj, config.statusBar)
                    }?.let { handles.add(it) }
                }
            }
        }

        val carrierLayoutCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.MiuiCarrierTextLayout"
        )
        if (carrierLayoutCls != null) {
            ReflectHelper.findConstructors(carrierLayoutCls, 2).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_carrier_layout_init_$idx", ctor) { chain, _ ->
                    val layoutObj = chain.thisObject ?: return@hookAfter
                    trackedCarrierLayouts[System.identityHashCode(layoutObj)] = WeakReference(layoutObj)
                    applyCarrierLayoutFont(module, layoutObj, config.statusBar)
                }?.let { handles.add(it) }
            }

            if (carrierLayoutCls.declaredMethods.any { it.name == "onMiuiThemeChanged" && it.parameterCount == 1 }) {
                ReflectHelper.findMethodExactOrR8(
                    carrierLayoutCls,
                    "onMiuiThemeChanged",
                    Boolean::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_carrier_layout_theme", m) { chain, _ ->
                        val layoutObj = chain.thisObject ?: return@hookAfter
                        trackedCarrierLayouts[System.identityHashCode(layoutObj)] = WeakReference(layoutObj)
                        applyCarrierLayoutFont(module, layoutObj, config.statusBar)
                    }?.let { handles.add(it) }
                }
            }
        }

        val kgSbCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView"
        )
        if (kgSbCls != null && kgSbCls.declaredMethods.any { it.name == "onMiuiThemeChanged" && it.parameterCount == 1 }) {
            ReflectHelper.findMethodExactOrR8(
                kgSbCls,
                "onMiuiThemeChanged",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_kg_carrier_theme", m) { chain, _ ->
                    val kgView = chain.thisObject ?: return@hookAfter
                    val layoutObj = ReflectHelper.getFieldValue<Any>(kgView, "mCarrierTextLayout")
                    if (layoutObj != null) {
                        trackedCarrierLayouts[System.identityHashCode(layoutObj)] = WeakReference(layoutObj)
                        applyCarrierLayoutFont(module, layoutObj, config.statusBar)
                    }
                    val legacyLabel = ReflectHelper.getFieldValue<TextView>(kgView, "mCarrierLabel")
                    if (legacyLabel != null && config.statusBar.fontEnabled && config.statusBar.fontWeightCarrier >= 100) {
                        StatusBarFontHelper.applyToTextView(module, config.statusBar, legacyLabel, config.statusBar.fontWeightCarrier)
                    }
                }?.let { handles.add(it) }
            }
        }

        config.observeStatusBar(RefreshOn::clock) { sb ->
            latestConfig = sb
            StatusBarFontHelper.update(sb)
            mainHandler.post {
                ensureSecondTickerState(sb)
                if (!needsWeather(sb)) WeatherSource.release(this)
                refreshAllClockAndFontTargets(module, sb)
            }
        }

        return handles
    }

    private fun captureClockInitialMetrics(clockView: TextView) {
        if (clockView.getTag(TAG_ORIG_TEXT_SIZE_PX) == null && clockView.textSize > 0f) {
            clockView.setTag(TAG_ORIG_TEXT_SIZE_PX, clockView.textSize)
        }
        if (clockView.getTag(TAG_ORIG_PAD_START) == null) {
            clockView.setTag(TAG_ORIG_PAD_START, clockView.paddingStart)
            clockView.setTag(TAG_ORIG_PAD_END, clockView.paddingEnd)
            clockView.setTag(TAG_ORIG_MIN_WIDTH, clockView.minimumWidth)
            clockView.setTag(TAG_ORIG_GRAVITY, clockView.gravity)
        }
    }

    private fun refreshControllerClocks(
        module: XposedModule,
        ctrl: Any?,
        sb: StatusBarConfig
    ) {
        if (ctrl == null) return
        val listeners = ReflectHelper.getFieldValue<Iterable<*>>(ctrl, "mClockListeners") ?: return
        for (item in listeners) {
            val clockView = item as? TextView ?: continue
            trackedClocks[System.identityHashCode(clockView)] = WeakReference(clockView)
            if (clockView.textSize > 0f) {
                clockView.setTag(TAG_ORIG_TEXT_SIZE_PX, clockView.textSize)
            }
            val mode = clockRole(clockView)
            applyClockAndFont(module, clockView, mode, sb)
        }
    }

    // On HyperOS 4, big_time and date_time in miui_ns_notification_header_view use
    // raw modes 0 and 4. The status-bar clock and Control Center use those numbers too.
    // Never write a small segmented span into the clock the shade is trying to enlarge.
    private fun clockRole(view: TextView): Int {
        if (view.javaClass.name == "com.android.systemui.statusbar.views.MiuiNotificationHeaderClock") return SHADE_TIME
        val parent = view.parent
        if (parent?.javaClass?.name == "com.android.systemui.qs.MiuiNotificationHeaderView") {
            if (ReflectHelper.getFieldValue<TextView>(parent, "mBigTime") === view) return SHADE_TIME
            if (ReflectHelper.getFieldValue<TextView>(parent, "mDateView") === view) return SHADE_DATE
        }
        return ReflectHelper.getFieldValue<Int>(view, "mClockMode") ?: 0
    }

    private fun applyClockAndFont(
        module: XposedModule,
        clockView: TextView,
        mode: Int,
        sb: StatusBarConfig
    ) {
        if (sb.clockEnabled || (mode == SHADE_DATE && sb.shadeDatePattern.isNotBlank())) {
            applyClockFormatAndStyle(clockView, mode, sb)
        } else {
            restoreClockDefaultsIfModified(clockView, mode)
        }
        if (sb.fontEnabled) {
            val targetWeight = when (mode) {
                0 -> sb.fontWeightClock
                1, SHADE_TIME -> sb.fontWeightBigClock
                2, SHADE_DATE -> sb.fontWeightDate
                4 -> sb.fontWeightCcDate
                else -> sb.fontWeightClock
            }
            StatusBarFontHelper.applyToTextView(module, sb, clockView, targetWeight)
        }
    }

    private fun applyNotifHeaderFont(module: XposedModule, host: Any, sb: StatusBarConfig) {
        if (!sb.fontEnabled) return
        val bigTime = ReflectHelper.getFieldValue<TextView>(host, "mBigTime")
        val dateView = ReflectHelper.getFieldValue<TextView>(host, "mDateView")
        StatusBarFontHelper.applyToTextView(module, sb, bigTime, sb.fontWeightBigClock)
        StatusBarFontHelper.applyToTextView(module, sb, dateView, sb.fontWeightDate)
        val carrierLayout = ReflectHelper.getFieldValue<Any>(host, "mCarrierTextLayout")
        if (carrierLayout != null) {
            applyCarrierLayoutFont(module, carrierLayout, sb)
        }
    }

    private fun applyCcHeaderFont(module: XposedModule, host: Any, sb: StatusBarConfig) {
        if (!sb.fontEnabled) return
        val dateView = ReflectHelper.getFieldValue<TextView>(host, "dateView")
        StatusBarFontHelper.applyToTextView(module, sb, dateView, sb.fontWeightCcDate)
        val carrierLayout = ReflectHelper.getFieldValue<Any>(host, "carrierLayout")
        if (carrierLayout != null) {
            applyCarrierLayoutFont(module, carrierLayout, sb)
        }
    }

    private fun applyControlCenterCarrierFont(module: XposedModule, carrierObj: Any, sb: StatusBarConfig) {
        if (!sb.fontEnabled || sb.fontWeightCarrier < 100) return
        val carrierTv = ReflectHelper.getFieldValue<TextView>(carrierObj, "carrierTextView")
        val hdTv = ReflectHelper.getFieldValue<TextView>(carrierObj, "hdText")
        val plusTv = ReflectHelper.getFieldValue<TextView>(carrierObj, "plusText")
        StatusBarFontHelper.applyToTextView(module, sb, carrierTv, sb.fontWeightCarrier)
        StatusBarFontHelper.applyToTextView(module, sb, hdTv, sb.fontWeightCarrier)
        StatusBarFontHelper.applyToTextView(module, sb, plusTv, sb.fontWeightCarrier)
    }

    private fun applyCarrierLayoutFont(module: XposedModule, layoutObj: Any, sb: StatusBarConfig) {
        if (!sb.fontEnabled || sb.fontWeightCarrier < 100) return
        val left = ReflectHelper.getFieldValue<Any>(layoutObj, "leftCarrierTextView")
        val right = ReflectHelper.getFieldValue<Any>(layoutObj, "rightCarrierTextView")
        val sepTv = ReflectHelper.getFieldValue<TextView>(layoutObj, "carrierSeparatorText")
        if (left != null) applyControlCenterCarrierFont(module, left, sb)
        if (right != null) applyControlCenterCarrierFont(module, right, sb)
        StatusBarFontHelper.applyToTextView(module, sb, sepTv, sb.fontWeightCarrier)
    }

    /** [writeSystemTime] does it with every minute. In between it would only undo ours, unless ours has just lost all it can show. */
    private fun writeClock(module: XposedModule, clockView: TextView, mode: Int, sb: StatusBarConfig, writeSystemTime: () -> Any?): Any? {
        if (inSecondTick) {
            val hadSegments = clockView.getTag(TAG_SEGMENTS_KEY) != null
            applyClockAndFont(module, clockView, mode, sb)
            if (!hadSegments || clockView.getTag(TAG_SEGMENTS_KEY) != null) return null
        }
        val result = writeSystemTime()
        applyClockAndFont(module, clockView, mode, sb)
        return result
    }

    private fun needsWeather(sb: StatusBarConfig) =
        sb.clockEnabled && sb.clockSegmentsEnabled && SegmentTokens.needsWeather(sb.clockSegmentText)

    /** Has every clock write its time again. */
    private val refreshClocks: () -> Unit = {
        val ctrl = controllerRef?.get()
        if (ctrl != null) {
            ReflectHelper.invokeMethod(ctrl, "updateTime")
        }
        for ((key, ref) in trackedClocks.entries) {
            val tv = ref.get()
            if (tv == null) {
                trackedClocks.remove(key)
                continue
            }
            if (ctrl == null) {
                ReflectHelper.invokeMethod(tv, "updateTime")
            }
        }
    }

    private fun refreshAllClockAndFontTargets(module: XposedModule, sb: StatusBarConfig) {
        refreshClocks()
        for ((key, ref) in trackedNotifHeaders.entries) {
            val h = ref.get()
            if (h == null) {
                trackedNotifHeaders.remove(key)
                continue
            }
            applyNotifHeaderFont(module, h, sb)
        }
        for ((key, ref) in trackedCcHeaders.entries) {
            val h = ref.get()
            if (h == null) {
                trackedCcHeaders.remove(key)
                continue
            }
            applyCcHeaderFont(module, h, sb)
        }
        for ((key, ref) in trackedCarrierViews.entries) {
            val c = ref.get()
            if (c == null) {
                trackedCarrierViews.remove(key)
                continue
            }
            applyControlCenterCarrierFont(module, c, sb)
        }
        for ((key, ref) in trackedCarrierLayouts.entries) {
            val l = ref.get()
            if (l == null) {
                trackedCarrierLayouts.remove(key)
                continue
            }
            applyCarrierLayoutFont(module, l, sb)
        }
    }

    /** Milliseconds between two updates besides the one of the system every minute, or 0. */
    private fun tickInterval(sb: StatusBarConfig): Long {
        if (SegmentTokens.dateHasSeconds(sb.shadeDatePattern)) return 1000L
        if (!sb.clockEnabled) return 0L
        val segmentPace = if (sb.clockSegmentsEnabled) SegmentTokens.paceOf(sb.clockSegmentText) else null
        val geek = sb.clockGeekMode
        val statusBarSeconds = when {
            // Without the weather and the battery there may be nothing left of them, and the usual clock is shown.
            segmentPace != null && SegmentTokens.shown(sb.clockSegmentText, null, null).segments.isNotEmpty() ->
                segmentPace == SegmentTokens.Pace.SECOND
            geek -> SegmentTokens.dateHasSeconds(sb.clockPatternStatusBar)
            else -> sb.clockShowSeconds
        }
        val otherSeconds = if (geek) {
            listOf(sb.clockPatternBig, sb.clockPatternLandscape, sb.clockPatternDate).any(SegmentTokens::dateHasSeconds)
        } else sb.clockShowSeconds
        return when {
            statusBarSeconds || otherSeconds -> 1000L
            segmentPace == SegmentTokens.Pace.SENSOR -> SENSOR_TICK_MS
            else -> 0L
        }
    }

    private fun ensureSecondTickerState(sb: StatusBarConfig) {
        if (tickInterval(sb) > 0L) {
            if (tickerRunnable == null) {
                val r = object : Runnable {
                    override fun run() {
                        var pause = SCREEN_OFF_TICK_MS
                        try {
                            pause = tick()
                        } finally {
                            // One failure must not end the updates, but whoever ended them meant it.
                            if (tickerRunnable === this) mainHandler.postDelayed(this, pause)
                        }
                    }

                    /** Returns when to come back. */
                    private fun tick(): Long {
                        val interval = tickInterval(latestConfig)
                        if (interval == 0L) {
                            tickerRunnable = null
                            return 0L
                        }
                        val ctrl = controllerRef?.get()
                        if (!isScreenInteractive()) {
                            // Screen off: nothing to show. Check again later; MIUI's own tick resumes on wake.
                            return SCREEN_OFF_TICK_MS
                        }
                        if (ctrl != null) {
                            inSecondTick = true
                            try {
                                ReflectHelper.invokeMethod(ctrl, "updateTime")
                            } finally {
                                inSecondTick = false
                            }
                        }
                        val delay = interval - (System.currentTimeMillis() % interval)
                        return delay.coerceIn(150L, interval)
                    }
                }
                tickerRunnable = r
                mainHandler.postDelayed(r, 1000L)
            }
        } else {
            tickerRunnable?.let { mainHandler.removeCallbacks(it) }
            tickerRunnable = null
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = powerManager ?: trackedClocks.values.firstNotNullOfOrNull { it.get()?.context }
            ?.getSystemService(PowerManager::class.java)
            ?.also { powerManager = it }
        return pm?.isInteractive ?: true
    }

    private fun setLineModeIfChanged(clockView: TextView, multiline: Boolean) {
        // setSingleLine / setMaxLines request a layout even when the value is unchanged.
        if (clockView.isSingleLine == multiline) {
            clockView.isSingleLine = !multiline
        }
        val lines = if (multiline) 2 else 1
        if (clockView.maxLines != lines) {
            clockView.maxLines = lines
        }
    }

    private fun restoreClockDefaultsIfModified(clockView: TextView, mode: Int) {
        if (clockView.getTag(TAG_CLOCK_MODIFIED) != true) return
        clockView.isSingleLine = true
        clockView.maxLines = 1
        clockView.setLineSpacing(0f, 1f)
        (clockView.getTag(TAG_ORIG_GRAVITY) as? Int)?.let { clockView.gravity = it }
        if (mode == 0) {
            (clockView.getTag(TAG_ORIG_TEXT_SIZE_PX) as? Float)?.let {
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
            }
            val origPs = (clockView.getTag(TAG_ORIG_PAD_START) as? Int) ?: clockView.paddingStart
            val origPe = (clockView.getTag(TAG_ORIG_PAD_END) as? Int) ?: clockView.paddingEnd
            clockView.setPaddingRelative(origPs, clockView.paddingTop, origPe, clockView.paddingBottom)
            clockView.fontFeatureSettings = null
            val origMinW = (clockView.getTag(TAG_ORIG_MIN_WIDTH) as? Int) ?: 0
            clockView.minimumWidth = origMinW
        }
        clockView.setTag(TAG_CLOCK_MODIFIED, false)
    }

    private fun applyClockFormatAndStyle(clockView: TextView, mode: Int, sb: StatusBarConfig) {
        val ctx = clockView.context
        val is24 = DateFormat.is24HourFormat(ctx)
        val now = Date()
        clockView.setTag(TAG_CLOCK_MODIFIED, true)

        if (mode == 0 && sb.clockSegmentsEnabled && sb.clockSegmentText.segments.isNotEmpty()) {
            val weather = if (needsWeather(sb)) WeatherSource.follow(ctx, this, refreshClocks) else null
            val battery = if (SegmentTokens.needsBattery(sb.clockSegmentText)) BatteryValues.read(ctx, sb.batteryDetailCurrentRatio) else null
            val shown = SegmentTokens.shown(sb.clockSegmentText, battery, weather)
            // With nothing in it that is known, the clock of the system stays.
            if (shown.segments.isNotEmpty()) {
                applySegments(clockView, shown, now, battery, weather)
                applyClockPadding(clockView, sb)
                return
            }
        }
        clockView.setTag(TAG_SEGMENTS_KEY, null)

        val customPattern = if (mode == SHADE_TIME) {
            sb.shadeTimePattern(is24)
        } else if (mode == SHADE_DATE) {
            sb.shadeDatePattern
        } else if (mode == 0) {
            sb.statusBarTimePattern(is24)
        } else if (sb.clockGeekMode) {
            when (mode) {
                1 -> sb.clockPatternBig
                2 -> sb.clockPatternDate
                3 -> sb.clockPatternLandscape
                4 -> sb.clockPatternCcDate
                else -> ""
            }
        } else {
            ""
        }

        if (customPattern.isNotBlank()) {
            val formatted = runCatching {
                if (mode == SHADE_DATE || mode == 2) {
                    SegmentTokens.dateText(customPattern, now, Locale.getDefault())
                } else {
                    SegmentTokens.patternText(customPattern, now, Locale.getDefault())
                }
            }.getOrNull()
            if (formatted != null) {
                val multiline = formatted.contains('\n')
                setLineModeIfChanged(clockView, multiline)
                if (multiline) {
                    clockView.setLineSpacing(0f, sb.clockLineSpacing)
                    clockView.gravity = when (sb.clockAlignMode) {
                        1 -> Gravity.CENTER
                        2 -> Gravity.END or Gravity.CENTER_VERTICAL
                        else -> Gravity.START or Gravity.CENTER_VERTICAL
                    }
                } else {
                    (clockView.getTag(TAG_ORIG_GRAVITY) as? Int)?.let { clockView.gravity = it }
                }
                if (!android.text.TextUtils.equals(clockView.text, formatted)) {
                    clockView.text = formatted
                }
            }
        } else {
            setLineModeIfChanged(clockView, multiline = false)
        }

        if (mode == 0) {
            if (sb.clockCustomSizeSp >= 1f) {
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sb.clockCustomSizeSp)
            } else {
                (clockView.getTag(TAG_ORIG_TEXT_SIZE_PX) as? Float)?.let {
                    if (kotlin.math.abs(clockView.textSize - it) > 0.5f) {
                        clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
                    }
                }
            }

            applyClockPadding(clockView, sb)

            if (sb.clockFixedWidth) {
                clockView.fontFeatureSettings = "tnum"
                val curText = clockView.text?.toString() ?: ""
                if (curText.isNotEmpty() && !curText.contains('\n')) {
                    val sample = curText.replace(DIGIT_REGEX, "8")
                    val measured = clockView.paint.measureText(sample).toInt() + clockView.paddingStart + clockView.paddingEnd + 2
                    if (kotlin.math.abs(measured - clockView.minimumWidth) > 1) {
                        clockView.minimumWidth = measured
                    }
                }
            } else {
                clockView.fontFeatureSettings = null
                val origMinW = (clockView.getTag(TAG_ORIG_MIN_WIDTH) as? Int) ?: 0
                if (clockView.minimumWidth != origMinW) {
                    clockView.minimumWidth = origMinW
                }
            }
        }
    }

    private fun applyClockPadding(clockView: TextView, sb: StatusBarConfig) {
        val ctx = clockView.context
        val origPs = (clockView.getTag(TAG_ORIG_PAD_START) as? Int) ?: clockView.paddingStart
        val origPe = (clockView.getTag(TAG_ORIG_PAD_END) as? Int) ?: clockView.paddingEnd
        val ps = if (sb.clockPaddingStartDp >= 0) ReflectHelper.dpToPx(ctx, sb.clockPaddingStartDp.toFloat()) else origPs
        val pe = if (sb.clockPaddingEndDp >= 0) ReflectHelper.dpToPx(ctx, sb.clockPaddingEndDp.toFloat()) else origPe
        if (clockView.paddingStart != ps || clockView.paddingEnd != pe) {
            clockView.setPaddingRelative(ps, clockView.paddingTop, pe, clockView.paddingBottom)
        }
    }

    private fun applySegments(clockView: TextView, text: SegmentText, now: Date, battery: BatteryValues?, weather: WeatherValues?) {
        val metrics = clockView.resources.displayMetrics
        val scale = SegmentScale(
            dp = metrics.density,
            sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, metrics)
        )
        (clockView.getTag(TAG_ORIG_TEXT_SIZE_PX) as? Float)?.let {
            if (kotlin.math.abs(clockView.textSize - it) > 0.5f) clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
        }
        if (clockView.minimumWidth != 0) clockView.minimumWidth = 0
        if (clockView.isSingleLine) clockView.isSingleLine = false
        if (clockView.maxLines != text.lineCount) clockView.maxLines = text.lineCount
        clockView.setLineSpacing(0f, text.lineSpacing)
        clockView.gravity = when (text.align) {
            1 -> Gravity.CENTER
            2 -> Gravity.END or Gravity.CENTER_VERTICAL
            else -> Gravity.START or Gravity.CENTER_VERTICAL
        }
        val content = SegmentRenderer.build(text, now, Locale.getDefault(), battery, weather, scale) { BackgroundLight.of(clockView) }
        // The system has just written its own time, so compare with what was shown before.
        val key = Triple(text, scale, content.toString())
        if (clockView.getTag(TAG_SEGMENTS_KEY) != key || !android.text.TextUtils.equals(clockView.text, content.toString())) {
            clockView.setTag(TAG_SEGMENTS_KEY, key)
            clockView.text = content
        }
    }

    companion object {
        private val DIGIT_REGEX = Regex("[0-9]")
        private const val SCREEN_OFF_TICK_MS = 2000L
        private const val SENSOR_TICK_MS = 3000L
        private const val SHADE_TIME = -10
        private const val SHADE_DATE = -11
        private const val TAG_SEGMENTS_KEY = 0x7A040007
        private const val TAG_ORIG_TEXT_SIZE_PX = 0x7A040001
        private const val TAG_ORIG_PAD_START = 0x7A040002
        private const val TAG_ORIG_PAD_END = 0x7A040003
        private const val TAG_ORIG_MIN_WIDTH = 0x7A040004
        private const val TAG_ORIG_GRAVITY = 0x7A040005
        private const val TAG_CLOCK_MODIFIED = 0x7A040006
    }
}
