package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.HardwareTempReader
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.TempIoExecutor
import com.eggfine.hypergo.hook.core.TempSourceCoordinator
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Module 1.3b:
 * - Hyper Helper-aligned independent Status Bar & Control Center battery styles (`mLayoutFromTag`),
 *   charging icon hide, icon/percent swap, `%` mark styling & offset, horizontal padding,
 *   and variable font weight on both `MiuiBatteryMeterView` and `MiuiHollowBatteryMeterIconView`.
 * - HyperCeiler-style real-time Battery Detail Indicator (temperature / current / wattage)
 *   safely attached in the status bar with lifecycle-bound timer cleanup.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `MiuiBatteryMeterView`: `mLayoutFromTag`, `mBatteryStyle`, `mStoreRealStyle`,
 *   `mBatteryDigitalView`, `mBatteryDigitalViewFolme`, `mBatteryIconView`,
 *   `mBatteryChargingView`, `mBatteryChargeingViewFolme`, `mBatteryPercentContainer`,
 *   `mBatteryPercentContainerFolme`, `mBatteryPercentView`, `mBatteryPercentMarkView`,
 *   `mHollowBatteryIconView`, `mUseTint`, `mTintColor`, `mDark`, `mDarkColor`, `mLightColor`,
 *   `mDarkIntensity`, `onBatteryStyleChanged(I)`, `updateChargeAndText()`, `updateAll()`,
 *   `updateVisibility$6()`, `onFinishInflate()`, `onAttachedToWindow()`, `onDarkChangedInternal()`,
 *   `hideView(IFolme, View, String)`, `showView(IFolme, View, String)`
 * - `MiuiBatteryMeterIconView`: `mCornerRadiusTranX`, `mCornerRadiusTranY`, `mTempBitmap`,
 *   `mTempCanvas`, `onMeasure(II)`, `updateResources$10()`, `drawableToTempBitmap$1(Drawable, II)`,
 *   `updateProgressBackgroundBitmap()`
 * - `MiuiHollowBatteryMeterIconView`: `batteryWidth`, `cornerRadiusTranX`, `cornerRadiusTranY`,
 *   `batteryLevelTranX`, `textPaint`, `hollowTextPaint`, `tempDrawableBitmap`, `tempDrawableCanvas`,
 *   `onMeasure(II)`, `updateResources()`, `drawableToTempBitmap(Drawable, II)`,
 *   `updateFirstBitmap()`, `updateSecondBitmap()`
 */
class BatteryHookStrategy : HookStrategy {
    override val id: String = "statusbar_battery"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val tempReader = HardwareTempReader(
        keepOpen = true,
        ioExecutor = TempIoExecutor,
        bridgeFallbackReader = SystemBridge::readTempC
    )
    private val tempCoordinator = TempSourceCoordinator(
        ioExecutor = TempIoExecutor,
        readTemp = tempReader::readTempC,
        onNoSubscribers = tempReader::release,
        deliver = mainHandler::post,
        onBackendSample = { srcCode, sample ->
            if (loggedTempSourceCode != srcCode) {
                loggedTempSourceCode = srcCode
                hookModuleRef?.get()?.let { mod ->
                    HookLogger.info(
                        mod,
                        "temp_source_backend",
                        "source=${BatteryTempSource.fromCode(srcCode).name} backend=${tempReader.describeBackend(srcCode)} sample=${sample ?: "null"}"
                    )
                }
            }
        }
    )
    private var hookModuleRef: WeakReference<XposedModule>? = null
    @Volatile
    private var loggedTempSourceCode: Int = -1
    private var cachedStyleRefTv: WeakReference<TextView>? = null
    private val trackedBatteryViews = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()
    private val trackedHollowViews = ConcurrentHashMap<Int, WeakReference<View>>()
    private val trackedIconViews = ConcurrentHashMap<Int, WeakReference<View>>()
    private val setMeasuredDimensionMethod: Method? by lazy {
        ReflectHelper.findMethodExactOrR8(
            View::class.java,
            "setMeasuredDimension",
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!
        )
    }

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private fun effectiveIconScale(sb: StatusBarConfig): Float {
        val clamped = sb.batteryIconScale.coerceIn(0.6f, 1.6f)
        return if (abs(clamped - 1.0f) < 0.005f) 1.0f else clamped
    }

    private fun hasAnyBatteryTweak(sb: StatusBarConfig): Boolean {
        return sb.batteryStyleStatusBar != BatteryVisualStyle.DEFAULT.code ||
            sb.batteryStyleControlCenter != BatteryVisualStyle.DEFAULT.code ||
            sb.batteryHideChargingIcon ||
            sb.batterySwapIconPercent ||
            sb.batteryPercentSizeSp >= 1f ||
            sb.batteryInsideSizeSp >= 1f ||
            effectiveIconScale(sb) != 1.0f ||
            sb.batteryMarkMode != 0 ||
            sb.batteryMarkOffsetYDp != 0f ||
            sb.batteryPaddingStartDp >= 0 ||
            sb.batteryPaddingEndDp >= 0 ||
            sb.batteryDetailEnabled ||
            (sb.fontEnabled && sb.fontWeightBattery >= 100)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val batteryViewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiBatteryMeterView",
            module
        )
        if (batteryViewCls != null) {
            // 1. Intercept onBatteryStyleChanged(int) to enforce separate SB / CC styles
            ReflectHelper.findMethodExactOrR8(
                batteryViewCls,
                "onBatteryStyleChanged",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_style_changed", m) { chain ->
                    val view = chain.thisObject as? ViewGroup ?: return@hookSafe chain.proceed()
                    trackBatteryView(view)
                    val rawStyleArg = (chain.getArg(0) as? Int)
                    if (rawStyleArg != null) {
                        view.setTag(TAG_LAST_RAW_STYLE, rawStyleArg)
                    }
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (!hasAnyBatteryTweak(sb) && view.getTag(TAG_BATTERY_MODIFIED) != true) {
                        return@hookSafe chain.proceed()
                    }
                    val desiredStyle = resolveDesiredStyle(view, sb)
                    val mappedArg = mapToNativeStyleArg(desiredStyle)
                    val res = if (mappedArg != null) {
                        chain.proceed(arrayOf(mappedArg))
                    } else {
                        chain.proceed()
                    }
                    applyBatteryPostStyle(module, batteryViewCls, view, desiredStyle, sb)
                    res
                }?.let { handles.add(it) }
            }

            // 2. Hook updateChargeAndText() — runs on every battery level / plug change and resets Folme subviews
            ReflectHelper.findMethodExactOrR8(batteryViewCls, "updateChargeAndText")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_charge_text", m) { chain, _ ->
                    val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                    trackBatteryView(view)
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (!hasAnyBatteryTweak(sb) && view.getTag(TAG_BATTERY_MODIFIED) != true) return@hookAfter
                    applyBatteryPostStyle(module, batteryViewCls, view, resolveDesiredStyle(view, sb), sb)
                }?.let { handles.add(it) }
            }

            // 3. Hook updateAll() — runs on theme / UI mode / density changes and resets icon height, percent textSize & typeface
            ReflectHelper.findMethodExactOrR8(batteryViewCls, "updateAll")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_update_all", m) { chain, _ ->
                    val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                    trackBatteryView(view)
                    captureFreshIconHeight(view)
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (!hasAnyBatteryTweak(sb) && view.getTag(TAG_BATTERY_MODIFIED) != true) return@hookAfter
                    applyBatteryPostStyle(module, batteryViewCls, view, resolveDesiredStyle(view, sb), sb)
                }?.let { handles.add(it) }
            }

            // 4. Hook updateVisibility (updateVisibility$6 on OS4.0.6.0), onFinishInflate, onAttachedToWindow
            ReflectHelper.findMethodByNameOrR8(batteryViewCls, "updateVisibility", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_update_vis", m) { chain, _ ->
                    val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (!hasAnyBatteryTweak(sb) && view.getTag(TAG_BATTERY_MODIFIED) != true) return@hookAfter
                    applyBatteryPostStyle(module, batteryViewCls, view, resolveDesiredStyle(view, sb), sb)
                }?.let { handles.add(it) }
            }

            if (batteryViewCls.declaredMethods.any { it.name == "onFinishInflate" && it.parameterCount == 0 }) {
                ReflectHelper.findMethodExactOrR8(batteryViewCls, "onFinishInflate")?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_inflate", m) { chain, _ ->
                        val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                        trackBatteryView(view)
                        captureInitialBatteryMetrics(view)
                        val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                        if (!hasAnyBatteryTweak(sb) && view.getTag(TAG_BATTERY_MODIFIED) != true) return@hookAfter
                        applyBatteryPostStyle(module, batteryViewCls, view, resolveDesiredStyle(view, sb), sb)
                    }?.let { handles.add(it) }
                }
            }

            if (batteryViewCls.declaredMethods.any { it.name == "onAttachedToWindow" && it.parameterCount == 0 }) {
                ReflectHelper.findMethodExactOrR8(batteryViewCls, "onAttachedToWindow")?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_attached", m) { chain, _ ->
                        val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                        trackBatteryView(view)
                        captureInitialBatteryMetrics(view)
                        val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                        if (hasAnyBatteryTweak(sb) || view.getTag(TAG_BATTERY_MODIFIED) == true) {
                            applyBatteryPostStyle(module, batteryViewCls, view, resolveDesiredStyle(view, sb), sb)
                        }
                        if (isStatusBarBattery(view)) {
                            if (config.moduleEnabled && sb.batteryDetailEnabled) {
                                attachOrUpdateDetailView(module, view, config)
                            } else {
                                hideDetailViewIfPresent(view)
                            }
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(batteryViewCls, "onDarkChangedInternal")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_dark_sync", m) { chain, _ ->
                    val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                    if (config.moduleEnabled && config.statusBar.batteryDetailEnabled && isStatusBarBattery(view)) {
                        syncDetailViewColor(view)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 5. Hook MiuiHollowBatteryMeterIconView (inside-icon battery capsule scale, bitmap anti-clip & digit size)
        val hollowCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView"
        )
        if (hollowCls != null) {
            ReflectHelper.findMethodExactOrR8(hollowCls, "updateResources")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_hollow_res", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedHollowViews[System.identityHashCode(view)] = WeakReference(view)
                    captureFreshHollowNativeMetrics(view)
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (hasAnyBatteryTweak(sb) || view.getTag(TAG_HOLLOW_MODIFIED) == true) {
                        applyHollowTweaks(module, view, sb, forceRedraw = true)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                hollowCls,
                "drawableToTempBitmap",
                Drawable::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_hollow_tmp_bmp", m) { chain ->
                    val view = chain.thisObject as? View ?: return@hookSafe chain.proceed()
                    val drawable = chain.getArg(0) as? Drawable ?: return@hookSafe null
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (effectiveIconScale(sb) == 1.0f &&
                        view.width <= drawable.intrinsicWidth &&
                        view.height <= drawable.intrinsicHeight
                    ) {
                        return@hookSafe chain.proceed()
                    }
                    val dx = (chain.getArg(1) as? Int) ?: 0
                    val dy = (chain.getArg(2) as? Int) ?: 0
                    renderScaledDrawableToTempBitmap(
                        view = view,
                        drawable = drawable,
                        dx = dx,
                        dy = dy,
                        bitmapField = "tempDrawableBitmap",
                        canvasField = "tempDrawableCanvas"
                    )
                    null
                }?.let { handles.add(it) }
            }
        }

        // 5b. Hook MiuiBatteryMeterIconView (icon-only / outside-percent battery scale, onMeasure & bitmap anti-clip)
        val iconCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView"
        )
        if (iconCls != null) {
            ReflectHelper.findMethodExactOrR8(iconCls, "updateResources")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_icon_res", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedIconViews[System.identityHashCode(view)] = WeakReference(view)
                    captureFreshIconNativeMetrics(view)
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (effectiveIconScale(sb) != 1.0f || view.getTag(TAG_ICON_MODIFIED) == true) {
                        applyBatteryIconTweaks(view, sb, forceRedraw = true)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                iconCls,
                "onMeasure",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_icon_measure", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    trackedIconViews[System.identityHashCode(view)] = WeakReference(view)
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    val scale = effectiveIconScale(sb)
                    if (scale == 1.0f) return@hookAfter
                    val baseW = view.measuredWidth
                    if (baseW > 0) {
                        val scaledW = (baseW * scale).roundToInt().coerceAtLeast(1)
                        if (scaledW != baseW) {
                            runCatching {
                                setMeasuredDimensionMethod?.invoke(view, scaledW, view.measuredHeight)
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                iconCls,
                "drawableToTempBitmap",
                Drawable::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_icon_tmp_bmp", m) { chain ->
                    val view = chain.thisObject as? View ?: return@hookSafe chain.proceed()
                    val drawable = chain.getArg(0) as? Drawable ?: return@hookSafe null
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (effectiveIconScale(sb) == 1.0f &&
                        view.width <= drawable.intrinsicWidth &&
                        view.height <= drawable.intrinsicHeight
                    ) {
                        return@hookSafe chain.proceed()
                    }
                    val dx = (chain.getArg(1) as? Int) ?: 0
                    val dy = (chain.getArg(2) as? Int) ?: 0
                    renderScaledDrawableToTempBitmap(
                        view = view,
                        drawable = drawable,
                        dx = dx,
                        dy = dy,
                        bitmapField = "mTempBitmap",
                        canvasField = "mTempCanvas"
                    )
                    null
                }?.let { handles.add(it) }
            }
        }

        // 6. Live preference updates without restarting SystemUI
        config.observeStatusBar(RefreshOn::battery) {
            StatusBarFontHelper.update(it)
            mainHandler.post {
                refreshAllBatteryViews(module, batteryViewCls, config)
            }
        }

        return handles
    }

    private fun trackBatteryView(view: ViewGroup) {
        trackedBatteryViews[System.identityHashCode(view)] = WeakReference(view)
    }

    /**
     * Re-samples the stock icon height after MIUI's `updateAll()` (theme, UI mode, density changes).
     *
     * `updateAll()` does not always reset the icon views' layout height. When it doesn't, the height
     * read back is the one HyperGO scaled last time; storing that as the "original" made every refresh
     * multiply the height again, so the battery grew taller and taller (width is scaled separately).
     * A height equal to the last one HyperGO applied is therefore never taken as the original.
     */
    private fun captureFreshIconHeight(view: ViewGroup) {
        val hollowView = ReflectHelper.getFieldValue<View>(view, "mHollowBatteryIconView")
        val iconView = ReflectHelper.getFieldValue<View>(view, "mBatteryIconView")
        val applied = view.getTag(TAG_APPLIED_ICON_HEIGHT_PX) as? Int
        val h = hollowView?.layoutParams?.height?.takeIf { it > 0 }
            ?: iconView?.layoutParams?.height?.takeIf { it > 0 }
            ?: resolveDimenPx(view.resources, "status_bar_icon_height", ReflectHelper.dpToPx(view.context, 20f))
        if (h <= 0) return
        val orig = view.getTag(TAG_ORIG_ICON_HEIGHT_PX) as? Int
        if (applied != null && h == applied && orig != null && orig != applied) {
            return // still our scaled height, not a fresh stock value
        }
        view.setTag(TAG_ORIG_ICON_HEIGHT_PX, h)
    }

    private fun captureInitialBatteryMetrics(view: ViewGroup) {
        if (view.getTag(TAG_ORIG_PAD_START) == null) {
            view.setTag(TAG_ORIG_PAD_START, view.paddingStart)
            view.setTag(TAG_ORIG_PAD_END, view.paddingEnd)
        }
        if (view.getTag(TAG_ORIG_ICON_HEIGHT_PX) == null) {
            val h = resolveDimenPx(view.resources, "status_bar_icon_height", ReflectHelper.dpToPx(view.context, 20f))
            if (h > 0) {
                view.setTag(TAG_ORIG_ICON_HEIGHT_PX, h)
            }
        }
        val chargingView = ReflectHelper.getFieldValue<ImageView>(view, "mBatteryChargingView")
        if (chargingView != null && chargingView.getTag(TAG_ORIG_CHARGE_LP_W) == null) {
            val lp = chargingView.layoutParams
            if (lp != null) {
                chargingView.setTag(TAG_ORIG_CHARGE_LP_W, lp.width)
                chargingView.setTag(TAG_ORIG_CHARGE_LP_H, lp.height)
            }
            chargingView.setTag(TAG_ORIG_CHARGE_SCALE_TYPE, chargingView.scaleType)
        }
        val digitalView = ReflectHelper.getFieldValue<View>(view, "mBatteryDigitalView")
        val percentContainer = ReflectHelper.getFieldValue<View>(view, "mBatteryPercentContainer")
        if (view.getTag(TAG_ORIG_DIGITAL_BEFORE_PCT) == null &&
            digitalView != null && percentContainer != null &&
            digitalView.parent === view && percentContainer.parent === view
        ) {
            val idxIcon = view.indexOfChild(digitalView)
            val idxPct = view.indexOfChild(percentContainer)
            if (idxIcon >= 0 && idxPct >= 0) {
                view.setTag(TAG_ORIG_DIGITAL_BEFORE_PCT, idxIcon < idxPct)
            }
        }
    }

    private fun refreshAllBatteryViews(
        module: XposedModule,
        batteryViewCls: Class<*>?,
        config: HookConfigStore
    ) {
        val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
        for ((key, ref) in trackedHollowViews.entries) {
            val hv = ref.get()
            if (hv == null) {
                trackedHollowViews.remove(key)
                continue
            }
            ReflectHelper.invokeMethod(hv, "updateResources")
            hv.requestLayout()
            hv.invalidate()
        }

        for ((key, ref) in trackedIconViews.entries) {
            val iv = ref.get()
            if (iv == null) {
                trackedIconViews.remove(key)
                continue
            }
            ReflectHelper.invokeMethod(iv, "updateResources")
            iv.requestLayout()
            iv.invalidate()
        }

        if (batteryViewCls == null) return
        for ((key, ref) in trackedBatteryViews.entries) {
            val view = ref.get()
            if (view == null) {
                trackedBatteryViews.remove(key)
                continue
            }
            val rawStyle = (view.getTag(TAG_LAST_RAW_STYLE) as? Int)
                ?: ReflectHelper.getFieldValue<Int>(view, "mStoreRealStyle")
                ?: ReflectHelper.getFieldValue<Int>(view, "mBatteryStyle")
                ?: 0
            ReflectHelper.invokeMethod(view, "onBatteryStyleChanged", rawStyle)
            ReflectHelper.invokeMethod(view, "updateAll")
            ReflectHelper.invokeMethod(view, "updateVisibility")
            view.requestLayout()
            if (isStatusBarBattery(view)) {
                if (config.moduleEnabled && sb.batteryDetailEnabled) {
                    attachOrUpdateDetailView(module, view, config)
                } else {
                    hideDetailViewIfPresent(view)
                }
            }
        }
    }

    private fun isStatusBarBattery(view: View): Boolean {
        val tag = ReflectHelper.getFieldValue<Int>(view, "mLayoutFromTag") ?: 0
        return tag == 0
    }

    private fun resolveDesiredStyle(view: View, sb: StatusBarConfig): BatteryVisualStyle {
        // The icon that takes its place has a look of its own, and must not be hidden with the battery.
        if (sb.fusedIconEnabled) return BatteryVisualStyle.DEFAULT
        val code = if (isStatusBarBattery(view)) sb.batteryStyleStatusBar else sb.batteryStyleControlCenter
        return BatteryVisualStyle.fromCode(code)
    }

    /** Maps our BatteryVisualStyle to HyperOS native mBatteryStyle integer (0=icon, 1=inside, 2=topLine, 3=outside). */
    private fun mapToNativeStyleArg(style: BatteryVisualStyle): Int? = when (style) {
        BatteryVisualStyle.DEFAULT -> null
        BatteryVisualStyle.ICON_ONLY -> 0
        BatteryVisualStyle.PERCENT_INSIDE -> 1
        BatteryVisualStyle.TOP_LINE -> 2
        BatteryVisualStyle.PERCENT_OUTSIDE, BatteryVisualStyle.TEXT_ONLY -> 3
        BatteryVisualStyle.HIDDEN -> 0
    }

    private fun forceHideSubView(
        batteryViewCls: Class<*>,
        owner: ViewGroup,
        subView: View?,
        folmeFieldName: String,
        folmeTag: String
    ) {
        if (subView == null) return
        val folme = ReflectHelper.getFieldValue<Any>(owner, folmeFieldName)
        if (folme != null) {
            ReflectHelper.invokeStaticMethod(batteryViewCls, "hideView", folme, subView, folmeTag)
        }
        if (subView.visibility != View.GONE) {
            subView.visibility = View.GONE
        }
    }

    private fun forceShowSubView(
        batteryViewCls: Class<*>,
        owner: ViewGroup,
        subView: View?,
        folmeFieldName: String,
        folmeTag: String
    ) {
        if (subView == null) return
        val folme = ReflectHelper.getFieldValue<Any>(owner, folmeFieldName)
        if (folme != null) {
            ReflectHelper.invokeStaticMethod(batteryViewCls, "showView", folme, subView, folmeTag)
        }
        if (subView.visibility != View.VISIBLE) {
            subView.visibility = View.VISIBLE
        }
        if (subView.alpha == 0f) {
            subView.alpha = 1f
        }
    }

    private fun applyBatteryPostStyle(
        module: XposedModule,
        batteryViewCls: Class<*>,
        view: ViewGroup,
        style: BatteryVisualStyle,
        sb: StatusBarConfig
    ) {
        captureInitialBatteryMetrics(view)
        view.setTag(TAG_BATTERY_MODIFIED, hasAnyBatteryTweak(sb))
        val ctx = view.context
        if (style != BatteryVisualStyle.TEXT_ONLY || sb.batteryHideChargingIcon) {
            removeTextBolt(view)
        }
        if (style == BatteryVisualStyle.HIDDEN) {
            view.setTag(TAG_HIDDEN_BY_HYPERGO, true)
            if (view.visibility != View.GONE) {
                view.visibility = View.GONE
            }
            return
        } else if (view.getTag(TAG_HIDDEN_BY_HYPERGO) == true) {
            view.setTag(TAG_HIDDEN_BY_HYPERGO, false)
            val homeBlock = ReflectHelper.getFieldValue<Boolean>(view, "mHomeBlock") == true
            val minimalism = ReflectHelper.getFieldValue<Boolean>(view, "mMinimalism") == true
            if (!homeBlock && !minimalism && view.visibility == View.GONE) {
                view.visibility = View.VISIBLE
            }
        }

        val digitalView = ReflectHelper.getFieldValue<View>(view, "mBatteryDigitalView")
        val batteryIconView = ReflectHelper.getFieldValue<View>(view, "mBatteryIconView")
        val chargingView = ReflectHelper.getFieldValue<ImageView>(view, "mBatteryChargingView")
        val percentContainer = ReflectHelper.getFieldValue<LinearLayout>(view, "mBatteryPercentContainer")
        val percentView = ReflectHelper.getFieldValue<TextView>(view, "mBatteryPercentView")
        val percentMarkView = ReflectHelper.getFieldValue<TextView>(view, "mBatteryPercentMarkView")
        val hollowView = ReflectHelper.getFieldValue<View>(view, "mHollowBatteryIconView")

        when (style) {
            BatteryVisualStyle.TEXT_ONLY -> {
                forceHideSubView(batteryViewCls, view, digitalView, "mBatteryDigitalViewFolme", "battery_digital_view")
                forceShowSubView(batteryViewCls, view, percentContainer, "mBatteryPercentContainerFolme", "battery_percent_container")
            }

            BatteryVisualStyle.ICON_ONLY -> {
                forceHideSubView(batteryViewCls, view, percentContainer, "mBatteryPercentContainerFolme", "battery_percent_container")
                if (ReflectHelper.getFieldValue<Int>(view, "mBatteryStyle") != 2) {
                    forceShowSubView(batteryViewCls, view, digitalView, "mBatteryDigitalViewFolme", "battery_digital_view")
                }
            }

            else -> Unit
        }

        if (sb.batteryHideChargingIcon) {
            forceHideSubView(batteryViewCls, view, chargingView, "mBatteryChargeingViewFolme", "battery_charging_view")
        }

        if (sb.batteryPercentSizeSp >= 1f && percentView != null) {
            percentView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sb.batteryPercentSizeSp)
        }

        if (percentMarkView != null) {
            when (sb.batteryMarkMode) {
                1 -> { // match digit size & weight
                    if (percentView != null) {
                        percentMarkView.setTextSize(TypedValue.COMPLEX_UNIT_PX, percentView.textSize)
                        percentMarkView.typeface = percentView.typeface
                    }
                    percentMarkView.visibility = View.VISIBLE
                }

                2 -> percentMarkView.visibility = View.GONE
                else -> percentMarkView.visibility = View.VISIBLE
            }
            percentMarkView.translationY = if (sb.batteryMarkOffsetYDp != 0f) {
                ReflectHelper.dpToPx(ctx, sb.batteryMarkOffsetYDp).toFloat()
            } else {
                0f
            }
        }

        if (sb.fontEnabled && sb.fontWeightBattery >= 100) {
            StatusBarFontHelper.applyToTextView(module, sb, percentView, sb.fontWeightBattery)
            if (sb.batteryMarkMode == 1) {
                StatusBarFontHelper.applyToTextView(module, sb, percentMarkView, sb.fontWeightBattery)
            }
        }

        // Apply layout-based battery icon scaling (Status Bar + Control Center, lossless at 1.0f)
        val iconScale = effectiveIconScale(sb)
        val isScaled = iconScale != 1.0f
        var layoutChanged = false

        val origIconHeightPx = (view.getTag(TAG_ORIG_ICON_HEIGHT_PX) as? Int)?.takeIf { it > 0 }
            ?: resolveDimenPx(view.resources, "status_bar_icon_height", ReflectHelper.dpToPx(ctx, 20f))
        val targetIconHeightPx = if (isScaled) {
            (origIconHeightPx * iconScale).roundToInt().coerceAtLeast(1)
        } else {
            origIconHeightPx
        }

        if (style == BatteryVisualStyle.TEXT_ONLY && !sb.batteryHideChargingIcon) {
            if (percentContainer != null && percentView != null &&
                ReflectHelper.getFieldValue<Boolean>(view, "mCharging") == true &&
                ReflectHelper.getFieldValue<Boolean>(view, "mIsAddBatteryIsland") != true
            ) {
                updateTextBolt(view, percentContainer, percentView, chargingView, targetIconHeightPx)
            } else {
                removeTextBolt(view)
            }
        }

        if (isScaled && digitalView is ViewGroup) {
            if (digitalView.clipChildren) digitalView.clipChildren = false
            if (digitalView.clipToPadding) digitalView.clipToPadding = false
        }

        view.setTag(TAG_APPLIED_ICON_HEIGHT_PX, targetIconHeightPx)

        if (hollowView != null) {
            trackedHollowViews[System.identityHashCode(hollowView)] = WeakReference(hollowView)
            val lp = hollowView.layoutParams
            if (lp != null && lp.height != targetIconHeightPx) {
                lp.height = targetIconHeightPx
                hollowView.layoutParams = lp
                layoutChanged = true
            }
            applyHollowTweaks(module, hollowView, sb, forceRedraw = false)
        }

        if (batteryIconView != null) {
            trackedIconViews[System.identityHashCode(batteryIconView)] = WeakReference(batteryIconView)
            val lp = batteryIconView.layoutParams
            if (lp != null && lp.height != targetIconHeightPx) {
                lp.height = targetIconHeightPx
                batteryIconView.layoutParams = lp
                layoutChanged = true
            }
            applyBatteryIconTweaks(batteryIconView, sb, forceRedraw = false)
        }

        if (chargingView != null) {
            val lp = chargingView.layoutParams
            if (isScaled && lp != null) {
                val baseChargeW = resolveDimenPx(
                    view.resources,
                    "hollow_battery_meter_charge_width",
                    chargingView.drawable?.intrinsicWidth?.takeIf { it > 0 } ?: ReflectHelper.dpToPx(ctx, 8f)
                )
                val baseChargeH = resolveDimenPx(
                    view.resources,
                    "battery_meter_height",
                    chargingView.drawable?.intrinsicHeight?.takeIf { it > 0 } ?: origIconHeightPx
                )
                val targetW = (baseChargeW * iconScale).roundToInt().coerceAtLeast(1)
                val targetH = (baseChargeH * iconScale).roundToInt().coerceAtLeast(1)
                if (chargingView.scaleType != ImageView.ScaleType.FIT_XY) {
                    chargingView.scaleType = ImageView.ScaleType.FIT_XY
                }
                if (lp.width != targetW || lp.height != targetH) {
                    lp.width = targetW
                    lp.height = targetH
                    chargingView.layoutParams = lp
                    layoutChanged = true
                }
                chargingView.setTag(TAG_CHARGE_SCALED, true)
            } else if (!isScaled && chargingView.getTag(TAG_CHARGE_SCALED) == true && lp != null) {
                val origW = (chargingView.getTag(TAG_ORIG_CHARGE_LP_W) as? Int) ?: ViewGroup.LayoutParams.WRAP_CONTENT
                val origH = (chargingView.getTag(TAG_ORIG_CHARGE_LP_H) as? Int) ?: ViewGroup.LayoutParams.MATCH_PARENT
                val origScaleType = (chargingView.getTag(TAG_ORIG_CHARGE_SCALE_TYPE) as? ImageView.ScaleType)
                    ?: ImageView.ScaleType.FIT_CENTER
                if (chargingView.scaleType != origScaleType) {
                    chargingView.scaleType = origScaleType
                }
                if (lp.width != origW || lp.height != origH) {
                    lp.width = origW
                    lp.height = origH
                    chargingView.layoutParams = lp
                    layoutChanged = true
                }
                chargingView.setTag(TAG_CHARGE_SCALED, false)
            }
        }

        if (digitalView != null && percentContainer != null &&
            digitalView.parent === view && percentContainer.parent === view
        ) {
            val origDigitalBeforePct = (view.getTag(TAG_ORIG_DIGITAL_BEFORE_PCT) as? Boolean) ?: true
            val wantDigitalBeforePct = if (sb.batterySwapIconPercent) !origDigitalBeforePct else origDigitalBeforePct
            val idxIcon = view.indexOfChild(digitalView)
            val idxPct = view.indexOfChild(percentContainer)
            if (idxIcon >= 0 && idxPct >= 0 && (idxIcon < idxPct) != wantDigitalBeforePct) {
                if (wantDigitalBeforePct) {
                    view.removeView(digitalView)
                    val newPctIdx = view.indexOfChild(percentContainer).coerceAtLeast(0)
                    view.addView(digitalView, newPctIdx)
                } else {
                    view.removeView(percentContainer)
                    val newIconIdx = view.indexOfChild(digitalView).coerceAtLeast(0)
                    view.addView(percentContainer, newIconIdx)
                }
                layoutChanged = true
            }
        }

        if (isStatusBarBattery(view)) {
            val origPs = (view.getTag(TAG_ORIG_PAD_START) as? Int) ?: view.paddingStart
            val origPe = (view.getTag(TAG_ORIG_PAD_END) as? Int) ?: view.paddingEnd
            val ps = if (sb.batteryPaddingStartDp >= 0) ReflectHelper.dpToPx(ctx, sb.batteryPaddingStartDp.toFloat()) else origPs
            val pe = if (sb.batteryPaddingEndDp >= 0) ReflectHelper.dpToPx(ctx, sb.batteryPaddingEndDp.toFloat()) else origPe
            if (view.paddingStart != ps || view.paddingEnd != pe) {
                view.setPaddingRelative(ps, view.paddingTop, pe, view.paddingBottom)
            }
        }

        if (layoutChanged) {
            view.requestLayout()
        }
    }

    // In style 3 SystemUI measures the percentage container but skips the external charging view.
    private fun removeTextBolt(owner: ViewGroup) {
        val bolt = owner.getTag(TAG_TEXT_BOLT) as? ImageView ?: return
        (bolt.parent as? ViewGroup)?.removeView(bolt)
        owner.setTag(TAG_TEXT_BOLT, null)
    }

    private fun updateTextBolt(
        owner: ViewGroup,
        container: LinearLayout,
        number: TextView,
        stock: ImageView?,
        height: Int
    ) {
        val icon = ReflectHelper.invokeMethod(owner, "getHollowChargingIconId") as? Int ?: 0
        val existing = owner.getTag(TAG_TEXT_BOLT) as? ImageView
        val bolt = if (existing?.parent === container) existing else {
            removeTextBolt(owner)
            ImageView(owner.context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.FIT_CENTER
                container.addView(this, LinearLayout.LayoutParams(1, 1).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginStart = ReflectHelper.dpToPx(context, 1f)
                })
                owner.setTag(TAG_TEXT_BOLT, this)
            }
        }
        if (bolt.drawable == null || bolt.tag != icon) {
            val image = if (icon != 0) runCatching { owner.context.getDrawable(icon) }.getOrNull() else null
            bolt.setImageDrawable(image ?: stock?.drawable?.constantState?.newDrawable(owner.resources)?.mutate())
            bolt.tag = icon
        }
        if (bolt.drawable == null) return removeTextBolt(owner)
        if (bolt.imageTintList != number.textColors) bolt.imageTintList = number.textColors
        val params = bolt.layoutParams
        val width = (height * 0.5f).roundToInt().coerceAtLeast(1)
        if (params.width != width || params.height != height) {
            params.width = width
            params.height = height
            bolt.layoutParams = params
        }
    }

    private fun captureFreshHollowNativeMetrics(hollowView: View) {
        val origW = ReflectHelper.getFieldValue<Int>(hollowView, "batteryWidth")
        if (origW != null && origW > 0) {
            hollowView.setTag(TAG_HOLLOW_ORIG_WIDTH, origW)
        }
        val origCornerX = ReflectHelper.getFieldValue<Float>(hollowView, "cornerRadiusTranX")
        if (origCornerX != null) {
            hollowView.setTag(TAG_HOLLOW_ORIG_CORNER_X, origCornerX)
        }
        val origCornerY = ReflectHelper.getFieldValue<Float>(hollowView, "cornerRadiusTranY")
        if (origCornerY != null) {
            hollowView.setTag(TAG_HOLLOW_ORIG_CORNER_Y, origCornerY)
        }
        val origLevelTranX = ReflectHelper.getFieldValue<Int>(hollowView, "batteryLevelTranX")
        if (origLevelTranX != null) {
            hollowView.setTag(TAG_HOLLOW_ORIG_LEVEL_TRAN_X, origLevelTranX)
        }
        val textPaint = ReflectHelper.getFieldValue<Paint>(hollowView, "textPaint")
        val digitPx = textPaint?.textSize
        if (digitPx != null && digitPx > 0f) {
            hollowView.setTag(TAG_HOLLOW_ORIG_DIGIT_SIZE_PX, digitPx)
        }
    }

    private fun applyHollowTweaks(
        module: XposedModule,
        hollowView: View,
        sb: StatusBarConfig,
        forceRedraw: Boolean
    ) {
        val ctx = hollowView.context
        val res = hollowView.resources
        val scale = effectiveIconScale(sb)
        val isScaled = scale != 1.0f

        val origW = (hollowView.getTag(TAG_HOLLOW_ORIG_WIDTH) as? Int)?.takeIf { it > 0 }
            ?: resolveDimenPx(res, "battery_meter_width", ReflectHelper.dpToPx(ctx, 28f)).also {
                hollowView.setTag(TAG_HOLLOW_ORIG_WIDTH, it)
            }
        val origCornerX = (hollowView.getTag(TAG_HOLLOW_ORIG_CORNER_X) as? Float)
            ?: resolveDimenFloat(res, "hollow_battery_meter_corner_radius_tranX", -ReflectHelper.dpToPx(ctx, 23f).toFloat()).also {
                hollowView.setTag(TAG_HOLLOW_ORIG_CORNER_X, it)
            }
        val origCornerY = (hollowView.getTag(TAG_HOLLOW_ORIG_CORNER_Y) as? Float)
            ?: resolveDimenFloat(res, "hollow_battery_meter_corner_radius_tranY", ReflectHelper.dpToPx(ctx, 12.3f).toFloat()).also {
                hollowView.setTag(TAG_HOLLOW_ORIG_CORNER_Y, it)
            }
        val origLevelTranX = (hollowView.getTag(TAG_HOLLOW_ORIG_LEVEL_TRAN_X) as? Int)
            ?: resolveDimenPx(res, "hollow_battery_level_tranX", ReflectHelper.dpToPx(ctx, 1.34f)).also {
                hollowView.setTag(TAG_HOLLOW_ORIG_LEVEL_TRAN_X, it)
            }
        val origDigitPx = (hollowView.getTag(TAG_HOLLOW_ORIG_DIGIT_SIZE_PX) as? Float)?.takeIf { it > 0f }
            ?: resolveDimenFloat(res, "statusbar_battery_digit_size", ReflectHelper.dpToPx(ctx, 9.6f).toFloat()).also {
                hollowView.setTag(TAG_HOLLOW_ORIG_DIGIT_SIZE_PX, it)
            }

        val targetW = if (isScaled) (origW * scale).roundToInt().coerceAtLeast(1) else origW
        val targetCornerX = if (isScaled) origCornerX * scale else origCornerX
        val targetCornerY = if (isScaled) origCornerY * scale else origCornerY
        val targetLevelTranX = if (isScaled) (origLevelTranX * scale).roundToInt() else origLevelTranX

        var geomChanged = false
        val curW = ReflectHelper.getFieldValue<Int>(hollowView, "batteryWidth")
        if (curW != targetW) {
            ReflectHelper.setFieldValue(hollowView, "batteryWidth", targetW)
            geomChanged = true
        }
        val curCornerX = ReflectHelper.getFieldValue<Float>(hollowView, "cornerRadiusTranX")
        if (curCornerX == null || abs(curCornerX - targetCornerX) > 0.05f) {
            ReflectHelper.setFieldValue(hollowView, "cornerRadiusTranX", targetCornerX)
            geomChanged = true
        }
        val curCornerY = ReflectHelper.getFieldValue<Float>(hollowView, "cornerRadiusTranY")
        if (curCornerY == null || abs(curCornerY - targetCornerY) > 0.05f) {
            ReflectHelper.setFieldValue(hollowView, "cornerRadiusTranY", targetCornerY)
            geomChanged = true
        }
        val curLevelTranX = ReflectHelper.getFieldValue<Int>(hollowView, "batteryLevelTranX")
        if (curLevelTranX != targetLevelTranX) {
            ReflectHelper.setFieldValue(hollowView, "batteryLevelTranX", targetLevelTranX)
            geomChanged = true
        }

        val textPaint = ReflectHelper.getFieldValue<Paint>(hollowView, "textPaint")
        val hollowPaint = ReflectHelper.getFieldValue<Paint>(hollowView, "hollowTextPaint")
        val baseTextPx = if (sb.batteryInsideSizeSp >= 1f) {
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                sb.batteryInsideSizeSp,
                res.displayMetrics
            )
        } else {
            origDigitPx
        }
        val effectiveTextPx = if (isScaled && sb.batteryIconScaleWithInsideText) {
            baseTextPx * scale
        } else {
            baseTextPx
        }

        var textChanged = false
        if (textPaint != null && abs(textPaint.textSize - effectiveTextPx) > 0.05f) {
            textPaint.textSize = effectiveTextPx
            textChanged = true
        }
        if (hollowPaint != null && abs(hollowPaint.textSize - effectiveTextPx) > 0.05f) {
            hollowPaint.textSize = effectiveTextPx
            textChanged = true
        }

        if (sb.fontEnabled && sb.fontWeightBattery >= 100) {
            StatusBarFontHelper.applyToPaint(module, sb, textPaint, sb.fontWeightBattery)
            StatusBarFontHelper.applyToPaint(module, sb, hollowPaint, sb.fontWeightBattery)
        }

        val modified = isScaled || sb.batteryInsideSizeSp >= 1f || (sb.fontEnabled && sb.fontWeightBattery >= 100)
        hollowView.setTag(TAG_HOLLOW_MODIFIED, modified)

        if (geomChanged || forceRedraw) {
            if (hollowView.width > 0 && hollowView.height > 0) {
                ReflectHelper.invokeMethod(hollowView, "updateFirstBitmap")
                ReflectHelper.invokeMethod(hollowView, "updateSecondBitmap")
            }
            hollowView.requestLayout()
            hollowView.invalidate()
        } else if (textChanged) {
            hollowView.invalidate()
        }
    }

    private fun captureFreshIconNativeMetrics(iconView: View) {
        val origCornerX = ReflectHelper.getFieldValue<Float>(iconView, "mCornerRadiusTranX")
        if (origCornerX != null) {
            iconView.setTag(TAG_ICON_ORIG_CORNER_X, origCornerX)
        }
        val origCornerY = ReflectHelper.getFieldValue<Float>(iconView, "mCornerRadiusTranY")
        if (origCornerY != null) {
            iconView.setTag(TAG_ICON_ORIG_CORNER_Y, origCornerY)
        }
    }

    private fun applyBatteryIconTweaks(iconView: View, sb: StatusBarConfig, forceRedraw: Boolean) {
        val ctx = iconView.context
        val res = iconView.resources
        val scale = effectiveIconScale(sb)
        val isScaled = scale != 1.0f

        val origCornerX = (iconView.getTag(TAG_ICON_ORIG_CORNER_X) as? Float)
            ?: resolveDimenFloat(res, "battery_meter_corner_radius_tranX", -ReflectHelper.dpToPx(ctx, 16.6f).toFloat()).also {
                iconView.setTag(TAG_ICON_ORIG_CORNER_X, it)
            }
        val origCornerY = (iconView.getTag(TAG_ICON_ORIG_CORNER_Y) as? Float)
            ?: resolveDimenFloat(res, "battery_meter_corner_radius_tranY", ReflectHelper.dpToPx(ctx, 7f).toFloat()).also {
                iconView.setTag(TAG_ICON_ORIG_CORNER_Y, it)
            }

        val targetCornerX = if (isScaled) origCornerX * scale else origCornerX
        val targetCornerY = if (isScaled) origCornerY * scale else origCornerY

        var geomChanged = false
        val curCornerX = ReflectHelper.getFieldValue<Float>(iconView, "mCornerRadiusTranX")
        if (curCornerX == null || abs(curCornerX - targetCornerX) > 0.05f) {
            ReflectHelper.setFieldValue(iconView, "mCornerRadiusTranX", targetCornerX)
            geomChanged = true
        }
        val curCornerY = ReflectHelper.getFieldValue<Float>(iconView, "mCornerRadiusTranY")
        if (curCornerY == null || abs(curCornerY - targetCornerY) > 0.05f) {
            ReflectHelper.setFieldValue(iconView, "mCornerRadiusTranY", targetCornerY)
            geomChanged = true
        }

        val lastScale = iconView.getTag(TAG_ICON_LAST_SCALE) as? Float
        val scaleChanged = lastScale == null || abs(lastScale - scale) > 0.001f
        iconView.setTag(TAG_ICON_LAST_SCALE, scale)
        iconView.setTag(TAG_ICON_MODIFIED, isScaled)

        if (geomChanged || scaleChanged || forceRedraw) {
            if (iconView.width > 0 && iconView.height > 0) {
                ReflectHelper.invokeMethod(iconView, "updateProgressBackgroundBitmap")
            }
            iconView.requestLayout()
            iconView.invalidate()
        }
    }

    /**
     * Replaces stock `drawableToTempBitmap` allocation (`drawable.intrinsicWidth x intrinsicHeight`)
     * with `view.width x view.height` when battery icon scaling is active so enlarging > 100%
     * renders crisp vector paths across the full scaled bounds without clipping right/bottom edges.
     */
    private fun renderScaledDrawableToTempBitmap(
        view: View,
        drawable: Drawable,
        dx: Int,
        dy: Int,
        bitmapField: String,
        canvasField: String
    ) {
        if (drawable.intrinsicWidth == 0 || drawable.intrinsicHeight == 0) return
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) return

        var bmp = ReflectHelper.getFieldValue<Bitmap>(view, bitmapField)
        var cvs = ReflectHelper.getFieldValue<Canvas>(view, canvasField)
        if (bmp == null || bmp.isRecycled || bmp.width != w || bmp.height != h || cvs == null) {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            cvs = Canvas(bmp)
            ReflectHelper.setFieldValue(view, bitmapField, bmp)
            ReflectHelper.setFieldValue(view, canvasField, cvs)
        }
        bmp.eraseColor(0)
        drawable.setBounds(dx, dy, w + dx, h + dy)
        drawable.draw(cvs)
    }

    private fun resolveDimenPx(res: Resources, name: String, fallback: Int): Int {
        val id = HostIds.dimen(res, "com.android.systemui", name)
        if (id == 0) return fallback
        return runCatching { res.getDimensionPixelSize(id) }.getOrDefault(fallback)
    }

    private fun resolveDimenFloat(res: Resources, name: String, fallback: Float): Float {
        val id = HostIds.dimen(res, "com.android.systemui", name)
        if (id == 0) return fallback
        return runCatching { res.getDimension(id) }.getOrDefault(fallback)
    }

    // === Real-Time Battery Detailed Info (Temp / Current / Power) ===

    private fun detachTempSubscription(detailTv: TextView?) {
        if (detailTv == null) return
        val sub = detailTv.getTag(DETAIL_TEMP_SUB_TAG) as? TempSourceCoordinator.Subscription
        if (sub != null) {
            detailTv.setTag(DETAIL_TEMP_SUB_TAG, null)
            tempCoordinator.unsubscribe(sub)
        }
    }

    /** The battery remembers its text, which can stand on the other side of the status bar. */
    private fun detailOf(batteryView: ViewGroup): HardwareInfoView? =
        batteryView.getTag(TAG_DETAIL_VIEW) as? HardwareInfoView
            ?: (batteryView.parent as? ViewGroup)?.findViewWithTag<View>(DETAIL_VIEW_TAG) as? HardwareInfoView

    private fun hideDetailViewIfPresent(batteryView: ViewGroup) {
        val existing = detailOf(batteryView) ?: return
        (existing.getTag(DETAIL_RUNNER_TAG) as? Runnable)?.let { mainHandler.removeCallbacks(it) }
        detachTempSubscription(existing)
        existing.setTag(DETAIL_HW_TEMP_TAG, null)
        existing.setTag(DETAIL_HW_TEMP_SRC_TAG, null)
        existing.visibility = View.GONE
        BesideClock.leave(existing)
    }

    private fun attachOrUpdateDetailView(
        module: XposedModule,
        batteryView: ViewGroup,
        config: HookConfigStore
    ) {
        val parent = batteryView.parent as? ViewGroup ?: return
        val detailTv = detailOf(batteryView) ?: HardwareInfoView(batteryView.context).apply {
            tag = DETAIL_VIEW_TAG
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        batteryView.setTag(TAG_DETAIL_VIEW, detailTv)

        val sb = config.statusBar
        val isBesideClock = sb.batteryDetailPlace == BatteryDetailPlace.AFTER_CLOCK && BesideClock.show(batteryView, detailTv)
        if (!isBesideClock) putBesideBattery(parent, detailTv, sb)

        hookModuleRef = WeakReference(module)
        val existingRunner = detailTv.getTag(DETAIL_RUNNER_TAG) as? Runnable
        if (existingRunner == null) {
            val runner = object : Runnable {
                /** What the battery said at the last tick. */
                private var reading: BatteryReading? = null

                override fun run() {
                    if (!detailTv.isAttachedToWindow) {
                        detachTempSubscription(detailTv)
                        return
                    }
                    val curCfg = config.statusBar
                    if (!config.moduleEnabled || !curCfg.batteryDetailEnabled) {
                        detachTempSubscription(detailTv)
                        detailTv.visibility = View.GONE
                        return
                    }
                    val intervalMs = curCfg.batteryDetailRefreshSec.coerceIn(1, 10) * 1000L
                    var pause = intervalMs
                    try {
                        if (!refresh(curCfg)) pause = maxOf(intervalMs, DETAIL_IDLE_RECHECK_MS)
                    } finally {
                        // One failure must not end the updates. A view that comes back starts them itself.
                        if (detailTv.isAttachedToWindow) mainHandler.postDelayed(this, pause)
                    }
                }

                /** Returns whether anyone can see it. */
                private fun refresh(curCfg: StatusBarConfig): Boolean {
                    // Screen off, or the status bar hidden: skip the Binder/sysfs reads and the relayout.
                    // Ask the container: the battery itself is gone when its icon is hidden.
                    val pm = detailTv.context.getSystemService(PowerManager::class.java)
                    val visibleToUser = (pm?.isInteractive ?: true) &&
                        (detailTv.parent as? View)?.isShown == true &&
                        BesideClock.of(detailTv)?.isFadedOut != true
                    if (!visibleToUser) {
                        detachTempSubscription(detailTv)
                        return false
                    }
                    val battery = readBattery(detailTv.context, batteryView).also { reading = it }
                    val needHwTemp = curCfg.batteryDetailShowTemp &&
                        curCfg.batteryDetailTempSource != BatteryTempSource.BATTERY.code
                    if (needHwTemp) {
                        val srcCode = curCfg.batteryDetailTempSource
                        var sub = detailTv.getTag(DETAIL_TEMP_SUB_TAG) as? TempSourceCoordinator.Subscription
                        if (sub == null || sub.sourceCode != srcCode) {
                            detachTempSubscription(detailTv)
                            detailTv.setTag(DETAIL_HW_TEMP_SRC_TAG, srcCode)
                            detailTv.setTag(DETAIL_HW_TEMP_TAG, null)
                            sub = tempCoordinator.subscribe(srcCode) { hwTemp ->
                                if (!detailTv.isAttachedToWindow) return@subscribe
                                val latestCfg = config.statusBar
                                if (!config.moduleEnabled || !latestCfg.batteryDetailEnabled ||
                                    !latestCfg.batteryDetailShowTemp ||
                                    latestCfg.batteryDetailTempSource != srcCode
                                ) {
                                    return@subscribe
                                }
                                val value = hwTemp ?: Float.NaN
                                // The tick has shown everything else already.
                                if (detailTv.getTag(DETAIL_HW_TEMP_SRC_TAG) == srcCode && detailTv.getTag(DETAIL_HW_TEMP_TAG) == value) {
                                    return@subscribe
                                }
                                detailTv.setTag(DETAIL_HW_TEMP_SRC_TAG, srcCode)
                                detailTv.setTag(DETAIL_HW_TEMP_TAG, value)
                                val battery = reading ?: readBattery(detailTv.context, batteryView)
                                updateBatteryDetailText(module, detailTv, batteryView, latestCfg, battery, hwTemp)
                            }
                            detailTv.setTag(DETAIL_TEMP_SUB_TAG, sub)
                        }
                        // Current & power update immediately using cached hwTemp without waiting for slow reads.
                        val cachedSrc = detailTv.getTag(DETAIL_HW_TEMP_SRC_TAG) as? Int
                        val cachedTemp = if (cachedSrc == srcCode) {
                            (detailTv.getTag(DETAIL_HW_TEMP_TAG) as? Float)?.takeIf { it.isFinite() }
                        } else {
                            null
                        }
                        updateBatteryDetailText(module, detailTv, batteryView, curCfg, battery, cachedTemp)
                        tempCoordinator.requestRead(srcCode)
                    } else {
                        detachTempSubscription(detailTv)
                        detailTv.setTag(DETAIL_HW_TEMP_SRC_TAG, null)
                        detailTv.setTag(DETAIL_HW_TEMP_TAG, null)
                        updateBatteryDetailText(module, detailTv, batteryView, curCfg, battery, hwTempOverride = null)
                    }
                    return true
                }
            }
            detailTv.setTag(DETAIL_RUNNER_TAG, runner)
            detailTv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    mainHandler.removeCallbacks(runner)
                    mainHandler.post(runner)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    mainHandler.removeCallbacks(runner)
                    detachTempSubscription(detailTv)
                }
            })
            mainHandler.post(runner)
        } else {
            // Re-applied (e.g. after a settings change): re-resolve the font on the next refresh.
            detailTv.setTag(DETAIL_FONT_KEY_TAG, null)
            mainHandler.removeCallbacks(existingRunner)
            mainHandler.post(existingRunner)
        }
    }

    /** Without a clock in the status bar, this is also where a text goes that is meant to stand beside it. */
    private fun putBesideBattery(parent: ViewGroup, detailTv: HardwareInfoView, sb: StatusBarConfig) {
        BesideClock.leave(detailTv)
        if (detailTv.parent !== parent) {
            detailTv.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }

        // The container lays out nothing but its own children, so the text needs a reserved place.
        val padOuter = ReflectHelper.dpToPx(parent.context, 3f)
        val padInner = ReflectHelper.dpToPx(parent.context, 0.5f)
        val after = sb.slotsAfterBatteryDetail
        if (sb.batteryDetailLeftSide) {
            detailTv.setPaddingRelative(if (after.isNotEmpty()) padOuter else padInner, 0, padOuter, 0)
        } else {
            detailTv.setPaddingRelative(padOuter, 0, padInner, 0)
        }
        val place = if (sb.batteryDetailLeftSide) {
            SystemIconExtras.Place.AMONG_ICONS
        } else {
            SystemIconExtras.Place.AFTER_BATTERY
        }
        SystemIconExtras.obtain(parent).run {
            if (slotsAfter != after) {
                slotsAfter = after
                parent.requestLayout()
            }
            put(parent, DETAIL_VIEW_TAG, detailTv, place)
        }
    }

    /** Beside the clock, the text follows the colour of that instead. */
    private fun syncDetailViewColor(batteryView: ViewGroup) {
        val detailTv = detailOf(batteryView) ?: return
        if (BesideClock.of(detailTv) == null) detailTv.setTextColor(tintOf(batteryView))
    }

    private class BatteryReading(val isCharging: Boolean, val temperatureC: Float, val voltageV: Float, val currentNow: Int)

    private fun readBattery(ctx: Context, batteryView: ViewGroup): BatteryReading {
        val sticky: Intent? = runCatching {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return BatteryReading(
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                (ReflectHelper.getFieldValue<Boolean>(batteryView, "mCharging") == true),
            temperatureC = (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0f,
            voltageV = if (voltageMv > 100) voltageMv / 1000.0f else voltageMv.toFloat(),
            currentNow = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0 }.getOrDefault(0)
        )
    }

    private fun updateBatteryDetailText(
        module: XposedModule,
        detailTv: TextView,
        batteryView: ViewGroup,
        sb: StatusBarConfig,
        battery: BatteryReading,
        hwTempOverride: Float?
    ) {
        if (sb.batteryDetailChargingOnly && !battery.isCharging) {
            detailTv.visibility = View.GONE
            return
        }

        val useBatteryTemp = sb.batteryDetailTempSource == BatteryTempSource.BATTERY.code
        val tempC: Float? = if (useBatteryTemp) {
            battery.temperatureC
        } else {
            // Never silently fall back to battery temperature when a hardware source is selected.
            hwTempOverride?.takeIf { it.isFinite() }
        }
        val rawNow = battery.currentNow
        val currentMa = when (sb.batteryDetailCurrentRatio) {
            1 -> rawNow.toFloat()
            2 -> rawNow / 1000.0f
            else -> if (abs(rawNow) > 20_000) rawNow / 1000.0f else rawNow.toFloat()
        }
        val displayMa = if (sb.batteryDetailPositiveCurrent) abs(currentMa) else currentMa
        val watts = abs(currentMa) * battery.voltageV / 1000.0f

        val parts = mutableListOf<String>()
        if (sb.batteryDetailShowCurrent) {
            val unit = if (sb.batteryDetailHideUnit) "" else "mA"
            parts.add("${displayMa.toInt()}$unit")
        }
        if (sb.batteryDetailShowPower) {
            val unit = if (sb.batteryDetailHideUnit) "" else "W"
            parts.add("%.1f%s".format(watts, unit))
        }
        if (sb.batteryDetailShowTemp && tempC != null) {
            val unit = if (sb.batteryDetailHideUnit) "" else "℃"
            val tStr = if (sb.batteryDetailDecimalTemp) "%.1f".format(tempC) else "${tempC.toInt()}"
            parts.add("$tStr$unit")
        }

        if (parts.isEmpty()) {
            detailTv.visibility = View.GONE
            return
        }
        if (sb.batteryDetailReverse) parts.reverse()

        val text = if (sb.batteryDetailDualRow && parts.size >= 2) {
            val splitIdx = (parts.size + 1) / 2
            parts.take(splitIdx).joinToString(" ") + "\n" + parts.drop(splitIdx).joinToString(" ")
        } else {
            parts.joinToString(" ")
        }

        detailTv.visibility = View.VISIBLE
        // setMaxLines requests a layout even when unchanged; the other setters already no-op on equal values.
        val lines = if (sb.batteryDetailDualRow) 2 else 1
        if (detailTv.maxLines != lines) {
            detailTv.maxLines = lines
        }
        detailTv.setLineSpacing(0f, 0.88f)
        detailTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sb.batteryDetailTextSizeSp)
        detailTv.fontFeatureSettings = if (sb.batteryDetailFixedWidth) "tnum" else null
        applyDetailTypography(module, detailTv, batteryView, sb)
        if (!android.text.TextUtils.equals(detailTv.text, text)) {
            detailTv.text = text
        }
        syncDetailViewColor(batteryView)
    }

    /**
     * Aligns the hardware detail text's typeface, variable-font weight and letter spacing
     * with HyperOS's native status bar typography (`mipro-bold`, mapped to `wght=630` on HyperOS 4),
     * matching `NetworkSpeedView` and `MiuiClock` instead of dropping to thin regular or over-bold `wght=700`.
     */
    private fun applyDetailTypography(
        module: XposedModule,
        detailTv: TextView,
        batteryView: ViewGroup,
        sb: StatusBarConfig
    ) {
        var refTv = cachedStyleRefTv?.get()?.takeIf { it.isAttachedToWindow }
        if (refTv == null) {
            refTv = findSiblingStyleTextView(batteryView)
            // Cache only when we actually found NetworkSpeedView so we don't lock onto a fallback view forever.
            if (refTv != null && refTv.id != View.NO_ID && refTv.parent?.javaClass?.name == "android.widget.FrameLayout") {
                cachedStyleRefTv = WeakReference(refTv)
            }
        }
        val refId = if (refTv != null) System.identityHashCode(refTv) else 0
        val fontKey = "${sb.fontEnabled}|${sb.fontMode}|${sb.fontWeightBattery}|${sb.fontWeightNetSpeed}|${sb.fontWeightClock}|${sb.batteryDetailBold}|$refId"
        if (detailTv.getTag(DETAIL_FONT_KEY_TAG) == fontKey) return

        val explicitWeight = when {
            sb.fontWeightBattery >= 100 -> sb.fontWeightBattery
            sb.fontWeightNetSpeed >= 100 -> sb.fontWeightNetSpeed
            sb.fontWeightClock >= 100 -> sb.fontWeightClock
            else -> 0
        }
        if (sb.fontEnabled && (explicitWeight >= 100 || sb.fontMode != 0)) {
            val weight = if (explicitWeight >= 100) explicitWeight else if (sb.batteryDetailBold) 700 else 630
            StatusBarFontHelper.applyToTextView(module, sb, detailTv, weight)
        } else {
            val targetFamily = if (sb.batteryDetailBold) "mipro-heavy" else "mipro-bold"
            val matchedTf = runCatching { Typeface.create(targetFamily, Typeface.BOLD) }.getOrNull()
                ?: refTv?.typeface
                ?: Typeface.DEFAULT_BOLD
            detailTv.typeface = matchedTf
            val refFvs = if (!sb.batteryDetailBold) refTv?.fontVariationSettings else null
            if (!refFvs.isNullOrBlank()) {
                detailTv.fontVariationSettings = refFvs
            } else if (detailTv.fontVariationSettings != null) {
                detailTv.fontVariationSettings = null
            }
        }
        if (refTv != null) {
            detailTv.letterSpacing = refTv.letterSpacing
        }
        detailTv.setTag(DETAIL_FONT_KEY_TAG, fontKey)
    }

    private fun findSiblingStyleTextView(batteryView: ViewGroup): TextView? {
        // Walk up at most 2 containers (battery -> system_icons -> status_bar_contents) to find NetworkSpeedView.
        var container: ViewGroup? = batteryView.parent as? ViewGroup
        repeat(2) {
            val cur = container ?: return@repeat
            findNetSpeedNumberText(cur)?.let { return it }
            container = cur.parent as? ViewGroup
        }
        return ReflectHelper.getFieldValue<TextView>(batteryView, "mBatteryPercentView")
    }

    private fun findNetSpeedNumberText(root: ViewGroup): TextView? {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) ?: continue
            if (child.javaClass.name.endsWith("NetworkSpeedView")) {
                ReflectHelper.getFieldValue<TextView>(child, "mNetworkSpeedNumberText")?.let { return it }
            }
            if (child is ViewGroup && child.childCount in 1..24) {
                findNetSpeedNumberText(child)?.let { return it }
            }
        }
        return null
    }

    companion object {
        /** The colour of the battery text, for texts that are shown next to it. */
        fun tintOf(batteryView: View): Int {
            val useTint = ReflectHelper.getFieldValue<Boolean>(batteryView, "mUseTint") ?: false
            val tint = ReflectHelper.getFieldValue<Int>(batteryView, "mTintColor")
            val percentTv = ReflectHelper.getFieldValue<TextView>(batteryView, "mBatteryPercentView")

            return if (useTint) {
                val pctColor = percentTv?.currentTextColor
                when {
                    pctColor != null && Color.alpha(pctColor) >= 0x40 -> pctColor
                    tint != null && Color.alpha(tint) >= 0x40 -> tint
                    else -> Color.WHITE
                }
            } else {
                val mDark = ReflectHelper.getFieldValue<Int>(batteryView, "mDark") ?: 0
                val darkIntensity = ReflectHelper.getFieldValue<Float>(batteryView, "mDarkIntensity") ?: 0f
                val isDarkIcon = mDark == 2 || (mDark == 0 && darkIntensity > 0f)
                if (isDarkIcon) {
                    ReflectHelper.getFieldValue<Int>(batteryView, "mDarkColor")
                        ?.takeIf { Color.alpha(it) >= 0x40 }
                        ?: SignalAndWifiDrawableRenderer.DARK_ICON_COLOR
                } else {
                    ReflectHelper.getFieldValue<Int>(batteryView, "mLightColor")
                        ?.takeIf { Color.alpha(it) >= 0x40 }
                        ?: Color.WHITE
                }
            }
        }

        const val DETAIL_VIEW_TAG = "hypergo_battery_detail_tv"
        private const val DETAIL_RUNNER_TAG = 0x7A020001
        private const val DETAIL_FONT_KEY_TAG = 0x7A020020
        private const val DETAIL_TEMP_SUB_TAG = 0x7A020022
        private const val DETAIL_HW_TEMP_TAG = 0x7A020023
        private const val DETAIL_HW_TEMP_SRC_TAG = 0x7A020024
        private const val DETAIL_IDLE_RECHECK_MS = 5000L
        private const val TAG_ORIG_PAD_START = 0x7A020002
        private const val TAG_ORIG_PAD_END = 0x7A020003
        private const val TAG_ORIG_DIGITAL_BEFORE_PCT = 0x7A020004
        private const val TAG_LAST_RAW_STYLE = 0x7A020005
        private const val TAG_BATTERY_MODIFIED = 0x7A020006
        private const val TAG_HIDDEN_BY_HYPERGO = 0x7A020007
        private const val TAG_ORIG_ICON_HEIGHT_PX = 0x7A020008
        private const val TAG_APPLIED_ICON_HEIGHT_PX = 0x7A020021
        private const val TAG_ORIG_CHARGE_LP_W = 0x7A020009
        private const val TAG_ORIG_CHARGE_LP_H = 0x7A02000A
        private const val TAG_ORIG_CHARGE_SCALE_TYPE = 0x7A02000B
        private const val TAG_CHARGE_SCALED = 0x7A02000C
        private const val TAG_HOLLOW_ORIG_WIDTH = 0x7A02000D
        private const val TAG_HOLLOW_ORIG_CORNER_X = 0x7A02000E
        private const val TAG_HOLLOW_ORIG_CORNER_Y = 0x7A02000F
        private const val TAG_HOLLOW_ORIG_LEVEL_TRAN_X = 0x7A020010
        private const val TAG_HOLLOW_ORIG_DIGIT_SIZE_PX = 0x7A020011
        private const val TAG_HOLLOW_MODIFIED = 0x7A020012
        private const val TAG_ICON_ORIG_CORNER_X = 0x7A020013
        private const val TAG_ICON_ORIG_CORNER_Y = 0x7A020014
        private const val TAG_ICON_LAST_SCALE = 0x7A020015
        private const val TAG_ICON_MODIFIED = 0x7A020016
        private const val TAG_TEXT_BOLT = 0x7A020017
        private const val TAG_DETAIL_VIEW = 0x7A020018
    }
}
