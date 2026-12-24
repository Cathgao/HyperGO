package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * Module 1.3a: WLAN icon customization, Wi-Fi 5/6/7 standard mode/map, activity arrow hide/right,
 * hide when unavailable (no internet), custom padding, and custom WLAN SVG/vector icons.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `WifiViewModel` & `LocationBasedWifiViewModel` (`getActivityInOutRes`, `getInoutLeft`, `getWifiStandard`)
 * - `WifiIcon$Companion.fromModel(WifiNetworkModel, Context, Z, Z, Z, I)` (`isValidated` = arg 4)
 * - `MiuiWifiViewBinder.bind(ViewGroup, LocationBasedWifiViewModel)` & `access$bind$updateWifiStandardLayoutParams(TextView, ViewGroup)`
 * - `MiuiWifiViewBinder$bind$1$1$4$1.invokeSuspend`, `$bind$1$1$5$1.invokeSuspend`, `$bind$1$1$6$1.invokeSuspend`,
 *   `$bind$1$1$2$1.emit`, and `$bind$1$1$8$2.emit`
 * - `MiuiWifiViewBinder$bind$2.onDarkChanged(I, Z, Z)` & `onIconTintChanged(I, I)`
 * - `MiuiStatusBarIconViewHelper.transformResId(I, Z, Z)`
 */
class WifiIconHookStrategy : HookStrategy {
    override val id: String = "statusbar_wifi_icon"
    override val targetPackage: String = "com.android.systemui"

    private val boundWifiRoots = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()

    @Volatile
    private var cachedWifiSvg: SignalAndWifiDrawableRenderer.ParsedSvg? = null
    private var loadedRevision: Int? = null

    @Volatile
    private var iconHelperCls: Class<*>? = null

    @Volatile
    private var wifiBinderCls: Class<*>? = null

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private fun replacesImage(sb: StatusBarConfig): Boolean =
        sb.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code || kotlin.math.abs(sb.wifiCustomIconScale - 1.0f) >= 0.01f

    private fun hasAnyWifiTweak(sb: StatusBarConfig): Boolean {
        return sb.wifiStandardMode != 0 ||
            sb.wifiHideActivity ||
            sb.wifiActivityRight ||
            sb.wifiHideUnavailable ||
            sb.wifiPaddingStartDp >= 0 ||
            sb.wifiPaddingEndDp >= 0 ||
            replacesImage(sb)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        iconHelperCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.MiuiStatusBarIconViewHelper"
        )

        loadCustomWifiSvg(config)
        config.addOnChangeListener {
            loadCustomWifiSvg(config)
            refreshAllWifiRoots(config.statusBar)
        }
        StatusBarWifiStateTracker.addListener {
            refreshAllWifiRoots(config.statusBar)
        }

        // 1. WifiViewModel & LocationBasedWifiViewModel Flow overrides
        val zeroIntFlow = ReflectHelper.createTargetStateFlow(classLoader, 0)
        val falseBoolFlow = ReflectHelper.createTargetStateFlow(classLoader, false)
        listOf(
            "com.android.systemui.statusbar.pipeline.wifi.ui.viewmodel.WifiViewModel",
            "com.android.systemui.statusbar.pipeline.wifi.ui.viewmodel.LocationBasedWifiViewModel"
        ).forEach { vmName ->
            val vmCls = ReflectHelper.loadClassOrNull(classLoader, vmName) ?: return@forEach
            val tag = vmCls.simpleName
            if (zeroIntFlow != null) {
                ReflectHelper.findMethodExactOrR8(vmCls, "getActivityInOutRes")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_${tag}_hide_activity", m) { chain ->
                        if (config.statusBar.wifiHideActivity) zeroIntFlow else chain.proceed()
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(vmCls, "getWifiStandard")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_${tag}_hide_standard", m) { chain ->
                        if (config.statusBar.wifiStandardMode == 2) zeroIntFlow else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            if (falseBoolFlow != null) {
                ReflectHelper.findMethodExactOrR8(vmCls, "getInoutLeft")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_${tag}_activity_right", m) { chain ->
                        if (config.statusBar.wifiActivityRight) falseBoolFlow else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Hide Wi-Fi when unavailable & notify StatusBarWifiStateTracker via WifiIcon$Companion.fromModel
        val wifiIconCompCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.model.WifiIcon\$Companion"
        )
        val wifiHiddenCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.model.WifiIcon\$Hidden"
        )
        val hiddenInstance = wifiHiddenCls?.let { ReflectHelper.getStaticFieldValue<Any>(it, "INSTANCE") }
        if (wifiIconCompCls != null && hiddenInstance != null) {
            ReflectHelper.findMethodByNameOrR8(wifiIconCompCls, "fromModel", 6)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_hide_unavail", m) { chain ->
                    val ctx = chain.getArg(1) as? Context
                    if (ctx != null) {
                        StatusBarWifiStateTracker.ensureRegistered(ctx)
                    }
                    if (config.statusBar.wifiHideUnavailable) {
                        val isValidated = (chain.getArg(4) as? Boolean) ?: true
                        if (!isValidated) {
                            return@hookSafe hiddenInstance
                        }
                    }
                    val res = chain.proceed()
                    StatusBarWifiStateTracker.notifyWifiHint(res !== hiddenInstance)
                    res
                }?.let { handles.add(it) }
            }
        }

        // 3. MiuiWifiViewBinder.bind, access$bind$updateWifiStandardLayoutParams & setImageViewResId
        val binderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder",
            module
        )
        wifiBinderCls = binderCls
        if (binderCls != null) {
            ReflectHelper.findMethodByNameOrR8(binderCls, "bind", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_binder_bind", m) { chain, result ->
                    val root = chain.getArg(0) as? ViewGroup ?: return@hookAfter
                    StatusBarWifiStateTracker.ensureRegistered(root.context)
                    boundWifiRoots[System.identityHashCode(root)] = WeakReference(root)

                    if (result != null) {
                        root.setTag(TAG_BINDING_REF, WeakReference(result))
                        root.setTag(TAG_TINT_COLOR, readColorFromBinding(result))
                    }
                    val sigIv = findWifiSignalView(root)
                    if (sigIv != null) {
                        sigIv.setTag(TAG_IS_WIFI_SIGNAL, true)
                        sigIv.setTag(TAG_OWNER_ROOT, root)
                    }
                    findWifiStandardView(root)?.let { stdTv ->
                        captureOrigStdWidth(stdTv)
                    }
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    if (hasAnyWifiTweak(sb) || root.getTag(TAG_WIFI_MODIFIED) == true) {
                        root.setTag(TAG_WIFI_MODIFIED, hasAnyWifiTweak(sb))
                        applyWifiContainerTweaks(root, sb)
                        root.post { renderWifiSignalIfNeeded(root, sb) }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(binderCls, "access\$bind\$updateWifiStandardLayoutParams", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_std_lp_sync", m) { chain, _ ->
                    val stdTv = chain.getArg(0) as? TextView ?: return@hookAfter
                    val lp = stdTv.layoutParams
                    if (lp != null && lp.width > 0) {
                        stdTv.setTag(TAG_ORIG_STD_WIDTH, lp.width)
                    }
                    applyWifiStandardView(stdTv, config.statusBar)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(binderCls, "setImageViewResId", 3)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_custom_icon", m) { chain ->
                    val sb = config.statusBar
                    val iv = chain.getArg(0) as? ImageView ?: return@hookSafe chain.proceed()
                    val resId = (chain.getArg(1) as? Int) ?: return@hookSafe chain.proceed()
                    val tintTriple = chain.getArg(2)

                    if (sb.wifiHideActivity && isActivityImageView(iv)) {
                        hideWifiActivityView(iv)
                        return@hookSafe null
                    }

                    if (sb.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code && isWifiSignalImageView(iv, resId)) {
                        iv.tag = resId
                        val root = iv.getTag(TAG_OWNER_ROOT) as? ViewGroup
                        val tintColor = extractHyperOsTintColor(tintTriple)
                        root?.setTag(TAG_TINT_COLOR, tintColor)
                        applyCustomWifiDrawable(iv, root, resId, tintColor, sb)
                        return@hookSafe null
                    }

                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3b. Guard MiuiWifiViewBinder$bind$1$1$4$1 (activity), $5$1 (wifiStandard), $6$1 (inoutLeft), $2$1 & $8$2
        val wifiActCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$1\$1\$4\$1"
        )
        if (wifiActCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(wifiActCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_act_coro_hide", m) { chain, _ ->
                    if (!config.statusBar.wifiHideActivity) return@hookAfter
                    val actIv = ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$wifiActivity")
                    if (actIv != null) {
                        hideWifiActivityView(actIv)
                    }
                }?.let { handles.add(it) }
            }
        }

        val wifiStdCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$1\$1\$5\$1"
        )
        if (wifiStdCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(wifiStdCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_std_coro_sync", m) { chain, _ ->
                    val stdTv = ReflectHelper.getFieldValue<TextView>(chain.thisObject, "\$wifiStandard") ?: return@hookAfter
                    val rawStd = ReflectHelper.getFieldValue<Int>(chain.thisObject, "I\$0") ?: 0
                    stdTv.setTag(TAG_RAW_WIFI_STD, rawStd)
                    applyWifiStandardView(stdTv, config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        val wifiInOutLeftCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$1\$1\$6\$1"
        )
        if (wifiInOutLeftCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(wifiInOutLeftCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_act_gravity_sync", m) { chain, _ ->
                    val actIv = ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$wifiActivity") ?: return@hookAfter
                    val lp = actIv.layoutParams
                    if (lp is FrameLayout.LayoutParams) {
                        if (actIv.getTag(TAG_ORIG_ACT_GRAVITY) == null) {
                            actIv.setTag(TAG_ORIG_ACT_GRAVITY, lp.gravity)
                        }
                        if (config.statusBar.wifiActivityRight) {
                            lp.gravity = Gravity.END or Gravity.BOTTOM
                            actIv.layoutParams = lp
                        }
                    }
                    if (config.statusBar.wifiHideActivity) {
                        hideWifiActivityView(actIv)
                    }
                }?.let { handles.add(it) }
            }
        }

        val wifiTintEmitCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$1\$1\$2\$1"
        )
        if (wifiTintEmitCls != null) {
            ReflectHelper.findMethodByNameOrR8(wifiTintEmitCls, "emit", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_tint_emit_guard", m) { chain, _ ->
                    val sb = config.statusBar
                    val emitted = chain.getArg(0)
                    val emittedName = emitted?.javaClass?.name.orEmpty()
                    if (emittedName.endsWith("WifiIcon\$Visible")) {
                        StatusBarWifiStateTracker.notifyWifiHint(true)
                    } else if (emittedName.endsWith("WifiIcon\$Hidden")) {
                        StatusBarWifiStateTracker.notifyWifiHint(false)
                    }
                    if (sb.wifiHideActivity) {
                        val actObj = ReflectHelper.getFieldValue<Any>(chain.thisObject, "\$wifiActivity")
                        if (actObj is ImageView) {
                            hideWifiActivityView(actObj)
                        }
                    }
                    val stdObj = ReflectHelper.getFieldValue<Any>(chain.thisObject, "\$wifiStandard")
                    if (stdObj is TextView && sb.wifiStandardMode != 0) {
                        applyWifiStandardView(stdObj, sb)
                    }
                    val iconIv = ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$iconView")
                    if (iconIv != null && iconIv.getTag(TAG_IS_WIFI_SIGNAL) == true) {
                        val root = iconIv.getTag(TAG_OWNER_ROOT) as? ViewGroup
                        if (emittedName == "kotlin.Triple") {
                            val resolved = extractHyperOsTintColor(emitted)
                            root?.setTag(TAG_TINT_COLOR, resolved)
                            if (sb.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code) {
                                iconIv.imageTintList = null
                                val d = iconIv.drawable
                                if (d is SignalAndWifiDrawableRenderer.CustomWifiDrawable) {
                                    d.setTint(resolved)
                                    iconIv.invalidate()
                                } else {
                                    val rawResId = (iconIv.tag as? Int) ?: 0
                                    applyCustomWifiDrawable(iconIv, root, rawResId, resolved, sb)
                                }
                            }
                        } else if (sb.wifiCustomIconStyle == WifiIconStyle.DEFAULT.code) {
                            applyNativeWifiScale(iconIv, sb)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        val wifiThemeEmitCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$1\$1\$8\$2"
        )
        if (wifiThemeEmitCls != null) {
            ReflectHelper.findMethodByNameOrR8(wifiThemeEmitCls, "emit", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_theme_emit_guard", m) { chain, _ ->
                    val sb = config.statusBar
                    if (sb.wifiHideActivity) {
                        ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$wifiActivity")?.let {
                            hideWifiActivityView(it)
                        }
                    }
                    ReflectHelper.getFieldValue<TextView>(chain.thisObject, "\$wifiStandard")?.let { stdTv ->
                        if (sb.wifiStandardMode != 0) {
                            applyWifiStandardView(stdTv, sb)
                        }
                    }
                    val iconIv = ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$iconView")
                    if (iconIv != null && iconIv.getTag(TAG_IS_WIFI_SIGNAL) == true) {
                        val root = iconIv.getTag(TAG_OWNER_ROOT) as? ViewGroup
                        if (sb.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code) {
                            val rawResId = (iconIv.tag as? Int) ?: 0
                            applyCustomWifiDrawable(iconIv, root, rawResId, resolveRootTintColor(root), sb)
                        } else {
                            applyNativeWifiScale(iconIv, sb)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3c. INTERCEPT ImageView.setImageResource on tagged `wifi_signal` (catches R8-inlined calls in $bind$1$1$2$1 & $8$2!)
        val setImgRes = ReflectHelper.findMethodExactOrR8(
            ImageView::class.java,
            "setImageResource",
            Int::class.javaPrimitiveType!!
        )
        if (setImgRes != null) {
            // Every image of the process passes through this hook.
            config.whenNeeded(::replacesImage) {
                ReflectHelper.hookSafe(module, "${id}_wifi_img_res_intercept", setImgRes) { chain ->
                    val sb = config.statusBar
                    val iv = chain.thisObject as? ImageView
                    if (iv == null || iv.getTag(TAG_IS_WIFI_SIGNAL) != true) {
                        return@hookSafe chain.proceed()
                    }
                    if (sb.wifiCustomIconStyle == WifiIconStyle.DEFAULT.code) {
                        val res = chain.proceed()
                        applyNativeWifiScale(iv, sb)
                        return@hookSafe res
                    }

                    val transformedResId = (chain.getArg(0) as? Int) ?: 0
                    val rawResId = (iv.tag as? Int)?.takeIf { it != 0 } ?: transformedResId
                    val root = iv.getTag(TAG_OWNER_ROOT) as? ViewGroup
                    val tintColor = resolveRootTintColor(root)
                    applyCustomWifiDrawable(iv, root, rawResId, tintColor, sb)
                    null
                }?.let { handles.add(it) }
            }
        }

        // 4. Live dark/light & tint sync on MiuiWifiViewBinder$bind$2
        val wifiBind2Cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder\$bind\$2"
        )
        if (wifiBind2Cls != null) {
            ReflectHelper.findMethodExactOrR8(
                wifiBind2Cls,
                "onDarkChanged",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_dark_changed", m) { chain, _ ->
                    if (config.statusBar.wifiCustomIconStyle == WifiIconStyle.DEFAULT.code) return@hookAfter
                    val tintColor = (chain.getArg(0) as? Int) ?: -1
                    val useTint = (chain.getArg(1) as? Boolean) ?: false
                    val isLight = (chain.getArg(2) as? Boolean) ?: true
                    val resolved = SignalAndWifiDrawableRenderer.resolveHyperOsTintColor(useTint, isLight, tintColor)
                    val iconView = ReflectHelper.getFieldValue<ImageView>(chain.thisObject, "\$iconView")
                    val root = iconView?.getTag(TAG_OWNER_ROOT) as? ViewGroup
                    root?.setTag(TAG_TINT_COLOR, resolved)
                    val drawable = iconView?.drawable
                    if (drawable is SignalAndWifiDrawableRenderer.CustomWifiDrawable) {
                        iconView.imageTintList = null
                        drawable.setTint(resolved)
                        iconView.invalidate()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                wifiBind2Cls,
                "onIconTintChanged",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_icon_tint_changed", m) { chain, _ ->
                    if (config.statusBar.wifiCustomIconStyle == WifiIconStyle.DEFAULT.code) return@hookAfter
                    val binding = chain.thisObject ?: return@hookAfter
                    val resolved = readColorFromBinding(binding)
                    val iconView = ReflectHelper.getFieldValue<ImageView>(binding, "\$iconView")
                    val root = iconView?.getTag(TAG_OWNER_ROOT) as? ViewGroup
                    root?.setTag(TAG_TINT_COLOR, resolved)
                    val drawable = iconView?.drawable
                    if (drawable is SignalAndWifiDrawableRenderer.CustomWifiDrawable) {
                        iconView.imageTintList = null
                        drawable.setTint(resolved)
                        iconView.invalidate()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun captureOrigStdWidth(stdTv: TextView) {
        if (stdTv.getTag(TAG_ORIG_STD_WIDTH) == null) {
            val w = stdTv.layoutParams?.width ?: 0
            if (w > 0) {
                stdTv.setTag(TAG_ORIG_STD_WIDTH, w)
            }
        }
    }

    private fun applyWifiContainerTweaks(root: ViewGroup, sb: StatusBarConfig) {
        val ctx = root.context
        if (root.getTag(TAG_ORIG_PAD_START) == null) {
            root.setTag(TAG_ORIG_PAD_START, root.paddingStart)
            root.setTag(TAG_ORIG_PAD_END, root.paddingEnd)
        }
        val origPs = (root.getTag(TAG_ORIG_PAD_START) as? Int) ?: root.paddingStart
        val origPe = (root.getTag(TAG_ORIG_PAD_END) as? Int) ?: root.paddingEnd
        val targetPs = if (sb.wifiPaddingStartDp >= 0) ReflectHelper.dpToPx(ctx, sb.wifiPaddingStartDp.toFloat()) else origPs
        val targetPe = if (sb.wifiPaddingEndDp >= 0) ReflectHelper.dpToPx(ctx, sb.wifiPaddingEndDp.toFloat()) else origPe
        if (root.paddingStart != targetPs || root.paddingEnd != targetPe) {
            root.setPaddingRelative(targetPs, root.paddingTop, targetPe, root.paddingBottom)
        }

        val res = ctx.resources
        val pkg = ctx.packageName

        val actId = res.getIdentifier("wifi_activity", "id", pkg).takeIf { it != 0 }
            ?: res.getIdentifier("wifi_inout", "id", pkg)
        val actView = if (actId != 0) root.findViewById<View>(actId) else null
        if (actView != null) {
            val lp = actView.layoutParams
            if (lp is FrameLayout.LayoutParams) {
                if (actView.getTag(TAG_ORIG_ACT_GRAVITY) == null) {
                    actView.setTag(TAG_ORIG_ACT_GRAVITY, lp.gravity)
                }
                val targetGravity = if (sb.wifiActivityRight) {
                    Gravity.END or Gravity.BOTTOM
                } else {
                    (actView.getTag(TAG_ORIG_ACT_GRAVITY) as? Int) ?: (Gravity.START or Gravity.BOTTOM)
                }
                if (lp.gravity != targetGravity) {
                    lp.gravity = targetGravity
                    actView.layoutParams = lp
                }
            }
            if (sb.wifiHideActivity) {
                if (actView is ImageView) {
                    hideWifiActivityView(actView)
                } else {
                    actView.setTag(TAG_HIDDEN_WIFI_ACT, true)
                    actView.visibility = View.GONE
                }
            } else if (actView.getTag(TAG_HIDDEN_WIFI_ACT) == true) {
                actView.setTag(TAG_HIDDEN_WIFI_ACT, false)
                if (actView is ImageView) {
                    restoreWifiActivityView(root, actView)
                } else {
                    actView.visibility = View.INVISIBLE
                }
            }
        }

        findWifiStandardView(root)?.let { stdTv ->
            applyWifiStandardView(stdTv, sb)
        }
    }

    private fun applyWifiStandardView(stdTv: TextView, sb: StatusBarConfig) {
        captureOrigStdWidth(stdTv)
        val rawStd = (stdTv.getTag(TAG_RAW_WIFI_STD) as? Int) ?: 0
        val origWidth = (stdTv.getTag(TAG_ORIG_STD_WIDTH) as? Int) ?: ViewGroup.LayoutParams.WRAP_CONTENT

        fun restoreStdWidth(multiChar: Boolean) {
            val lp = stdTv.layoutParams ?: return
            val desiredW = if (multiChar) ViewGroup.LayoutParams.WRAP_CONTENT else origWidth
            if (lp.width != desiredW) {
                lp.width = desiredW
                stdTv.layoutParams = lp
            }
        }

        when (sb.wifiStandardMode) {
            0 -> {
                restoreStdWidth(false)
                if (rawStd > 0) {
                    stdTv.text = rawStd.toString()
                    stdTv.visibility = View.VISIBLE
                } else if (stdTv.getTag(TAG_RAW_WIFI_STD) != null) {
                    stdTv.visibility = View.GONE
                }
            }

            1 -> {
                val gen = resolveConnectedWifiGeneration(stdTv.context, rawStd)
                restoreStdWidth(false)
                if (gen >= 4 && (rawStd > 0 || StatusBarWifiStateTracker.isWifiConnected(stdTv.context))) {
                    stdTv.text = gen.toString()
                    stdTv.visibility = View.VISIBLE
                } else {
                    stdTv.visibility = View.GONE
                }
            }

            2 -> {
                stdTv.visibility = View.GONE
            }

            3 -> {
                val gen = resolveConnectedWifiGeneration(stdTv.context, rawStd)
                if (gen <= 0 || (rawStd <= 0 && !StatusBarWifiStateTracker.isWifiConnected(stdTv.context))) {
                    stdTv.visibility = View.GONE
                    return
                }
                val map = parseStandardMap(sb.wifiStandardCustomMap)
                val key = gen.toString()
                val mapped = if (map.containsKey(key)) {
                    map[key].orEmpty()
                } else if (rawStd > 0) {
                    key
                } else {
                    ""
                }
                if (mapped.isEmpty()) {
                    stdTv.visibility = View.GONE
                } else {
                    restoreStdWidth(mapped.length > 1)
                    stdTv.text = mapped
                    stdTv.visibility = View.VISIBLE
                }
            }
        }
    }

    /**
     * Resolves connected Wi-Fi generation (`4`, `5`, `6`, `7`) when HyperOS `getWifiStandard` emits `0`
     * (e.g. Wi-Fi 4 / Wi-Fi 5 or suppressed stock badge).
     * Maps Android `ScanResult.WIFI_STANDARD_11BE` (`8`) -> `7`!
     */
    @Suppress("DEPRECATION")
    private fun resolveConnectedWifiGeneration(ctx: Context, rawStd: Int): Int {
        if (rawStd > 0) return rawStd
        return runCatching {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return 0
            val info = wm.connectionInfo ?: return 0
            if (info.networkId == -1) return 0
            when (info.wifiStandard) {
                ScanResult.WIFI_STANDARD_11BE -> 7 // 8 -> Wi-Fi 7
                ScanResult.WIFI_STANDARD_11AX -> 6 // 6 -> Wi-Fi 6 / 6E
                ScanResult.WIFI_STANDARD_11AC -> 5 // 5 -> Wi-Fi 5
                ScanResult.WIFI_STANDARD_11N -> 4  // 4 -> Wi-Fi 4
                else -> 0
            }
        }.getOrDefault(0)
    }

    private fun findWifiSignalView(root: ViewGroup): ImageView? {
        val id = root.context.resources.getIdentifier("wifi_signal", "id", root.context.packageName)
        return if (id != 0) root.findViewById(id) else null
    }

    private fun findWifiStandardView(root: ViewGroup): TextView? {
        val id = root.context.resources.getIdentifier("wifi_standard", "id", root.context.packageName)
        return if (id != 0) root.findViewById(id) else null
    }

    private fun applyCustomWifiDrawable(
        iv: ImageView,
        root: ViewGroup?,
        rawResId: Int,
        tintColor: Int,
        sb: StatusBarConfig
    ) {
        val level = parseWifiLevel(iv.context, rawResId)
        val baseH = ReflectHelper.dpToPx(iv.context, 20f)
        val drawable = SignalAndWifiDrawableRenderer.CustomWifiDrawable(
            iconHeightPx = baseH,
            style = WifiIconStyle.fromCode(sb.wifiCustomIconStyle),
            level = level,
            scale = sb.wifiCustomIconScale,
            customSvg = cachedWifiSvg,
            tintColor = tintColor
        )
        iv.imageTintList = null
        iv.scaleX = 1f
        iv.scaleY = 1f
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.adjustViewBounds = false
        iv.setImageDrawable(drawable)

        val lp = iv.layoutParams
        if (lp != null) {
            val targetW = drawable.intrinsicWidth
            val targetH = drawable.intrinsicHeight
            var changed = false
            if (lp.width != targetW) {
                lp.width = targetW
                changed = true
            }
            if (lp.height != targetH) {
                lp.height = targetH
                changed = true
            }
            if (lp is FrameLayout.LayoutParams && lp.gravity != Gravity.CENTER_VERTICAL) {
                lp.gravity = Gravity.CENTER_VERTICAL
                changed = true
            }
            if (changed) {
                iv.layoutParams = lp
            }
        }
        (iv.parent as? ViewGroup)?.clipChildren = false
        root?.clipChildren = false
    }

    private fun applyNativeWifiScale(iv: ImageView, sb: StatusBarConfig) {
        val scale = sb.wifiCustomIconScale.coerceIn(0.6f, 1.5f)
        // Restore MATCH_PARENT height if switching back from CustomWifiDrawable to DEFAULT
        val lp = iv.layoutParams
        if (lp != null && lp.height > 0) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT
            iv.layoutParams = lp
            iv.adjustViewBounds = true
        }
        iv.scaleX = scale
        iv.scaleY = scale
        (iv.parent as? ViewGroup)?.clipChildren = false
    }

    private fun renderWifiSignalIfNeeded(root: ViewGroup, sb: StatusBarConfig) {
        val iv = findWifiSignalView(root) ?: return
        if (sb.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code) {
            val rawResId = (iv.tag as? Int) ?: 0
            applyCustomWifiDrawable(iv, root, rawResId, resolveRootTintColor(root), sb)
        } else {
            // If previously showing CustomWifiDrawable, restore transformed native resource + TintList!
            if (iv.drawable is SignalAndWifiDrawableRenderer.CustomWifiDrawable) {
                val rawResId = (iv.tag as? Int) ?: 0
                val (useTint, isLight, tintColor) = readTintTripleFromRoot(root)
                if (rawResId != 0) {
                    val transformed = transformIconResId(rawResId, useTint, isLight)
                    iv.setImageResource(transformed)
                }
                iv.imageTintList = if (useTint) ColorStateList.valueOf(tintColor) else null
            }
            applyNativeWifiScale(iv, sb)
        }
    }

    private fun restoreWifiActivityView(root: ViewGroup, actIv: ImageView) {
        val lastRes = wifiBinderCls?.let { ReflectHelper.getStaticFieldValue<Int>(it, "lastActivityInOutRes") } ?: 0
        if (lastRes == 0) {
            actIv.visibility = View.INVISIBLE
            return
        }
        val (useTint, isLight, tintColor) = readTintTripleFromRoot(root)
        actIv.tag = lastRes
        val transformed = transformIconResId(lastRes, useTint, isLight)
        actIv.setImageResource(transformed)
        actIv.imageTintList = if (useTint) ColorStateList.valueOf(tintColor) else null
        actIv.visibility = View.VISIBLE
    }

    private fun transformIconResId(rawResId: Int, useTint: Boolean, isLight: Boolean): Int {
        if (rawResId == 0) return 0
        val helper = iconHelperCls ?: return rawResId
        return (ReflectHelper.invokeStaticMethod(helper, "transformResId", rawResId, useTint, isLight) as? Int)
            ?.takeIf { it != 0 }
            ?: rawResId
    }

    private fun readTintTripleFromRoot(root: ViewGroup?): Triple<Boolean, Boolean, Int> {
        if (root != null) {
            @Suppress("UNCHECKED_CAST")
            val binding = (root.getTag(TAG_BINDING_REF) as? WeakReference<Any>)?.get()
            if (binding != null) {
                val flow = ReflectHelper.getFieldValue<Any>(binding, "\$tintLightColorFlow")
                val triple = ReflectHelper.readStateFlowValue(flow)
                if (triple != null) {
                    val useTint = (ReflectHelper.invokeMethod(triple, "getFirst") as? Boolean) ?: false
                    val isLight = (ReflectHelper.invokeMethod(triple, "getSecond") as? Boolean) ?: true
                    val color = (ReflectHelper.invokeMethod(triple, "getThird") as? Int) ?: -1
                    return Triple(useTint, isLight, color)
                }
            }
        }
        return Triple(false, true, Color.WHITE)
    }

    private fun readColorFromBinding(binding: Any): Int {
        val flow = ReflectHelper.getFieldValue<Any>(binding, "\$tintLightColorFlow") ?: return Color.WHITE
        val triple = ReflectHelper.readStateFlowValue(flow) ?: return Color.WHITE
        return extractHyperOsTintColor(triple)
    }

    private fun resolveRootTintColor(root: ViewGroup?): Int {
        if (root == null) return Color.WHITE
        @Suppress("UNCHECKED_CAST")
        val binding = (root.getTag(TAG_BINDING_REF) as? WeakReference<Any>)?.get()
        if (binding != null) {
            val color = readColorFromBinding(binding)
            root.setTag(TAG_TINT_COLOR, color)
            return color
        }
        return (root.getTag(TAG_TINT_COLOR) as? Int) ?: Color.WHITE
    }

    private fun hideWifiActivityView(iv: ImageView) {
        iv.setTag(TAG_HIDDEN_WIFI_ACT, true)
        iv.tag = null
        iv.setImageDrawable(null)
        if (iv.visibility != View.GONE) {
            iv.visibility = View.GONE
        }
    }

    private fun refreshAllWifiRoots(sb: StatusBarConfig) {
        val hasTweak = hasAnyWifiTweak(sb)
        for ((key, ref) in boundWifiRoots.entries) {
            val root = ref.get()
            if (root == null) {
                boundWifiRoots.remove(key)
                continue
            }
            if (!hasTweak && root.getTag(TAG_WIFI_MODIFIED) != true) continue
            root.setTag(TAG_WIFI_MODIFIED, hasTweak)
            root.post {
                applyWifiContainerTweaks(root, sb)
                renderWifiSignalIfNeeded(root, sb)
            }
        }
    }

    private fun parseStandardMap(raw: String): Map<String, String> {
        val out = HashMap<String, String>()
        raw.split(",").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                out[parts[0].trim()] = parts[1].trim()
            }
        }
        return out
    }

    private fun isActivityImageView(iv: ImageView): Boolean {
        val idName = runCatching { iv.resources.getResourceEntryName(iv.id) }.getOrDefault("")
        return idName.contains("inout", ignoreCase = true) || idName.contains("activity", ignoreCase = true)
    }

    private fun isWifiSignalImageView(iv: ImageView, resId: Int): Boolean {
        if (isActivityImageView(iv)) return false
        val idName = runCatching { iv.resources.getResourceEntryName(iv.id) }.getOrDefault("")
        if (idName.contains("wifi_signal", ignoreCase = true)) return true
        val resName = runCatching { iv.resources.getResourceEntryName(resId) }.getOrDefault("")
        return resName.contains("wifi", ignoreCase = true) && !resName.contains("inout", ignoreCase = true)
    }

    private fun parseWifiLevel(ctx: Context, resId: Int): Int {
        if (resId == 0) return 4
        val name = runCatching { ctx.resources.getResourceEntryName(resId) }.getOrDefault("")
        val digits = Regex("""([0-4])(?:_|$)""").findAll(name).lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()
        return (digits ?: 4).coerceIn(0, 4)
    }

    private fun extractHyperOsTintColor(tintTriple: Any?): Int {
        if (tintTriple == null) return Color.WHITE
        val useTint = (ReflectHelper.invokeMethod(tintTriple, "getFirst") as? Boolean) ?: false
        val isLight = (ReflectHelper.invokeMethod(tintTriple, "getSecond") as? Boolean) ?: true
        val third = (ReflectHelper.invokeMethod(tintTriple, "getThird") as? Int) ?: -1
        return SignalAndWifiDrawableRenderer.resolveHyperOsTintColor(useTint, isLight, third)
    }

    private fun loadCustomWifiSvg(config: HookConfigStore) {
        val sb = config.statusBar
        if (sb.wifiCustomIconStyle == WifiIconStyle.CUSTOM_SVG.code && loadedRevision != sb.fileRevision) {
            loadedRevision = sb.fileRevision
            cachedWifiSvg = SignalAndWifiDrawableRenderer.parseSvg(
                StatusBarFontHelper.loadCustomSvgText(config, PrefKeys.REMOTE_FILE_WIFI_SVG)
            )
        }
    }

    companion object {
        private const val TAG_IS_WIFI_SIGNAL = 0x7A030001
        private const val TAG_OWNER_ROOT = 0x7A030002
        private const val TAG_BINDING_REF = 0x7A030003
        private const val TAG_TINT_COLOR = 0x7A030004
        private const val TAG_RAW_WIFI_STD = 0x7A030005
        private const val TAG_ORIG_STD_WIDTH = 0x7A030006
        private const val TAG_ORIG_PAD_START = 0x7A030007
        private const val TAG_ORIG_PAD_END = 0x7A030008
        private const val TAG_ORIG_ACT_GRAVITY = 0x7A030009
        private const val TAG_HIDDEN_WIFI_ACT = 0x7A03000A
        private const val TAG_WIFI_MODIFIED = 0x7A03000B
    }
}
