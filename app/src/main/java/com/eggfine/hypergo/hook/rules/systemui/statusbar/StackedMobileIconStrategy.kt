package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListSet

/**
 * Module 1.2b: Dual-row stacked / custom single-row cellular signal icon aligned with Hyper Helper.
 *
 * Verified & hardened against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * 1. Deterministic subId ordering (`ConcurrentSkipListSet`) — never suffers from `getSlotIndex == -1`.
 * 2. Zero ghost SIM 2 & zero blank gap:
 *    - Hooks `MiuiMobileIconBinder$bind$2.getShouldIconBeVisible()` -> returns `false` for secondary SIM
 *      so `ModernStatusBarMobileView` takes 0px inside `MiuiStatusIconContainer`.
 *    - Hooks `MiuiMobileIconBinder$bind$1$1$1$1.emit` -> keeps secondary SIM `$view` & `$mobileContainer`
 *      permanently `View.GONE` even during Dynamic Island / shade animations.
 * 3. Zero intermittent vanish / placeholder bug:
 *    - Intercepts `ImageView.setImageResource` on `mobile_signal` WITHOUT calling `chain.proceed()`
 *      so native `setImageResource(0)` or dark/light resource swaps can never clear `StackedSignalDrawable`.
 *    - Hooks `MiuiMobileIconBinder$bind$1$1$5$1.invokeSuspend` (`hookAfter`) to re-sync tint and keep
 *      `imageTintList = null` right after HyperOS's tint coroutine finishes.
 *    - Enforces `Color.alpha(tintColor) >= 0x40` so transparent colors can never make bars invisible.
 */
class StackedMobileIconStrategy : HookStrategy {
    override val id: String = "statusbar_stacked_mobile_icon"
    override val targetPackage: String = "com.android.systemui"

    override fun switchedOff(config: StatusBarConfig) = config.copy(stackedSignalEnabled = false)

    private data class SimSnapshot(
        val subId: Int,
        val level: Int,
        val error: Boolean,
        val typeName: String,
        val wifiConnected: Boolean
    )

    private val activeSubIds = ConcurrentSkipListSet<Int>()
    private val simStates = ConcurrentHashMap<Int, SimSnapshot>() // subId -> snapshot
    private val boundRoots = ConcurrentHashMap<Int, WeakReference<ViewGroup>>() // rootIdHash -> root
    private val bindingToRoot = ConcurrentHashMap<Int, WeakReference<ViewGroup>>() // bind$2 hash -> root

    @Volatile
    private var cachedSingleSvg: SignalAndWifiDrawableRenderer.ParsedSvg? = null

    @Volatile
    private var cachedStackedSvg: SignalAndWifiDrawableRenderer.ParsedSvg? = null
    private var loadedRevision: Int? = null

    @Volatile
    private var iconHelperCls: Class<*>? = null

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private lateinit var store: HookConfigStore

    /** The cards in the icon. The view of the first one draws it, so that must not be a card whose signal is hidden. */
    private fun drawnSubIds(): List<Int> {
        val all = activeSubIds.toList()
        if (all.size < 2 || !store.moduleEnabled) return all
        // Without any card left the container takes out every view by itself.
        return MobileSignalRule.shownNow(store.statusBar, all).ifEmpty { all }
    }

    /** Whether the view of this card stays empty: it is drawn by another one, or not at all. */
    private fun isSecondarySubId(subId: Int): Boolean {
        if (activeSubIds.size < 2) return false
        return subId != drawnSubIds().firstOrNull()
    }

    private fun getPrimaryAndSecondarySnapshots(): Pair<SimSnapshot?, SimSnapshot?> {
        val ordered = drawnSubIds()
        if (ordered.isEmpty()) {
            val fallback = simStates.values.firstOrNull()
            return fallback to null
        }
        val first = simStates[ordered[0]]
        val second = if (ordered.size >= 2) simStates[ordered[1]] else null
        return first to second
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        store = config
        val handles = mutableListOf<XposedInterface.HookHandle>()

        iconHelperCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.MiuiStatusBarIconViewHelper"
        )

        loadCustomSvgs(config)
        config.observeStatusBar(RefreshOn::mobile) { sb ->
            StatusBarFontHelper.update(sb)
            loadCustomSvgs(config)
            if (sb.stackedSignalEnabled) readMissedSignals()
            refreshAllBoundViews(module, sb)
        }
        StatusBarWifiStateTracker.addListener {
            val effectiveSb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
            refreshAllBoundViews(module, effectiveSb)
        }

        CellularTypeAndVisibilityStrategy.onDataSimChanged += {
            if (config.moduleEnabled && config.statusBar.stackedSignalEnabled) refreshAllBoundViews(module, config.statusBar)
        }

        // 0. Sync activeSubIds & simStates when SIMs are disabled, enabled, or hot-swapped
        val iconCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl"
        )
        if (iconCtrlCls != null) {
            ReflectHelper.findMethodExactOrR8(
                iconCtrlCls,
                "setNewMobileIconSubIds",
                List::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_sync_mobile_sub_ids", m) { chain, _ ->
                    val rawList = chain.getArg(0) as? Iterable<*> ?: return@hookAfter
                    val newIds = rawList.mapNotNull { (it as? Number)?.toInt() }.filter { it >= 0 }.toSet()
                    activeSubIds.retainAll(newIds)
                    activeSubIds.addAll(newIds)
                    simStates.keys.retainAll(newIds)
                    refreshAllBoundViews(module, config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        // 1. Hook MiuiMobileIconBinder.bind(...) -> capture root, signalIv, subId, and bind$2
        val binderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder",
            module
        )
        if (binderCls != null) {
            ReflectHelper.findMethodByNameOrR8(binderCls, "bind", 4)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_mobile_bind", m) { chain, result ->
                    val sb = config.statusBar
                    val root = chain.getArg(0) as? ViewGroup ?: return@hookAfter
                    val locVm = chain.getArg(1) ?: return@hookAfter
                    val miuiVm = chain.getArg(2) ?: return@hookAfter

                    val subId = (ReflectHelper.invokeMethod(root, "getSubId") as? Int)?.takeIf { it >= 0 }
                        ?: (ReflectHelper.invokeMethod(locVm, "getSubscriptionId") as? Int)?.takeIf { it >= 0 }
                        ?: 0
                    activeSubIds.add(subId)

                    boundRoots[System.identityHashCode(root)] = WeakReference(root)
                    root.setTag(TAG_SUB_ID, subId)
                    root.setTag(TAG_MIUI_VM, WeakReference(miuiVm))

                    if (result != null) {
                        bindingToRoot[System.identityHashCode(result)] = WeakReference(root)
                        root.setTag(TAG_BINDING_REF, WeakReference(result))
                        root.setTag(TAG_TINT_COLOR, IconTint.colorOfBinding(result))
                    }

                    setupMobileSignalView(module, root, subId, miuiVm, config)

                    // If this bind just discovered SIM 2 while enabled, collapse secondary views and redraw primary views as dual-row!
                    if (sb.stackedSignalEnabled && activeSubIds.size >= 2) {
                        refreshAllBoundViews(module, sb)
                    }
                }?.let { handles.add(it) }
            }

            // 2. Keep exact non-square layoutParams after access$bind$updateMobileLayoutParams
            ReflectHelper.findMethodByNameOrR8(binderCls, "access\$bind\$updateMobileLayoutParams", 6)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_keep_signal_size", m) { chain, _ ->
                    if (!config.statusBar.stackedSignalEnabled) return@hookAfter
                    val signalIv = chain.getArg(5) as? ImageView ?: return@hookAfter
                    if (signalIv.getTag(TAG_IS_MOBILE_SIGNAL) != true) return@hookAfter
                    val nativeH = signalIv.layoutParams?.height ?: 0
                    if (nativeH > 0) {
                        signalIv.setTag(TAG_NATIVE_HEIGHT, nativeH)
                    }
                    val drawable = signalIv.drawable
                    if (drawable is SignalAndWifiDrawableRenderer.StackedSignalDrawable) {
                        applyExactImageViewSize(signalIv, drawable)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Hook MiuiMobileIconBinder$bind$2:
        //    - getShouldIconBeVisible(): return false for secondary SIM (0px gap!)
        //    - onDarkChanged / onIconTintChanged: live tint sync!
        val bind2Cls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$2",
            module
        )
        if (bind2Cls != null) {
            ReflectHelper.findMethodExactOrR8(bind2Cls, "getShouldIconBeVisible")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_should_visible", m) { chain ->
                    if (config.statusBar.stackedSignalEnabled) {
                        val root = bindingToRoot[System.identityHashCode(chain.thisObject)]?.get()
                        val subId = root?.getTag(TAG_SUB_ID) as? Int
                        if (subId != null && isSecondarySubId(subId)) {
                            return@hookSafe false
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                bind2Cls,
                "onDarkChanged",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_dark_changed", m) { chain, _ ->
                    if (!config.statusBar.stackedSignalEnabled) return@hookAfter
                    val binding = chain.thisObject ?: return@hookAfter
                    val tintColor = (chain.getArg(0) as? Int) ?: -1
                    val useTint = (chain.getArg(1) as? Boolean) ?: false
                    val isLight = (chain.getArg(2) as? Boolean) ?: true
                    val resolved = SignalAndWifiDrawableRenderer.resolveHyperOsTintColor(useTint, isLight, tintColor)
                    applyTintToBinding(binding, resolved)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                bind2Cls,
                "onIconTintChanged",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_icon_tint_changed", m) { chain, _ ->
                    if (!config.statusBar.stackedSignalEnabled) return@hookAfter
                    val binding = chain.thisObject ?: return@hookAfter
                    applyTintToBinding(binding, IconTint.colorOfBinding(binding))
                }?.let { handles.add(it) }
            }
        }

        // 3b. Hook ModernStatusBarView.isIconVisible() & ModernStatusBarMobileView.setVisibleState(IZ):
        //     Guarantee secondary SIM reserves 0px in MiuiStatusIconContainer even during Dynamic Island animations
        //     where animHelper.removeFlag could otherwise keep isIconVisible() == true.
        val modernViewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.view.ModernStatusBarView"
        )
        if (modernViewCls != null) {
            ReflectHelper.findMethodExactOrR8(modernViewCls, "isIconVisible")?.let { m ->
                // From the start: a method this small is soon compiled into its callers, where a later hook has no effect.
                ReflectHelper.hookSafe(module, "${id}_modern_icon_visible", m) { chain ->
                    if (config.statusBar.stackedSignalEnabled) {
                        val view = chain.thisObject as? View
                        val subId = view?.getTag(TAG_SUB_ID) as? Int
                        if (subId != null && isSecondarySubId(subId)) {
                            return@hookSafe false
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
        val modernMobileCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView"
        )
        if (modernMobileCls != null) {
            ReflectHelper.findMethodExactOrR8(
                modernMobileCls,
                "setVisibleState",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_modern_visible_state", m) { chain, _ ->
                    if (!config.statusBar.stackedSignalEnabled) return@hookAfter
                    val view = chain.thisObject as? ViewGroup ?: return@hookAfter
                    val subId = view.getTag(TAG_SUB_ID) as? Int ?: return@hookAfter
                    if (isSecondarySubId(subId)) {
                        collapseSecondaryView(view)
                        view.alpha = 0f
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. Hook MiuiMobileIconBinder$bind$1$1$1$1.emit -> permanently keep secondary SIM collapsed!
        val targetUnit = ReflectHelper.loadClassOrNull(classLoader, "kotlin.Unit")
            ?.let { ReflectHelper.getStaticFieldValue<Any>(it, "INSTANCE") }
        val visEmitCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$1\$1"
        )
        if (visEmitCls != null) {
            ReflectHelper.findMethodByNameOrR8(visEmitCls, "emit", 2)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_vis_emit_guard", m) { chain ->
                    if (config.statusBar.stackedSignalEnabled) {
                        val root = ReflectHelper.getFieldValue<ViewGroup>(chain.thisObject, "\$view")
                        val subId = root?.getTag(TAG_SUB_ID) as? Int
                        if (root != null && subId != null && isSecondarySubId(subId)) {
                            collapseSecondaryView(root)
                            val container = ReflectHelper.getFieldValue<View>(chain.thisObject, "\$mobileContainer")
                            // Kept from the container, which needs it once its card draws the icon.
                            container?.let { root.setTag(TAG_HELD_BACK, HeldBack(WeakReference(it), chain.getArg(0) as? Boolean ?: true)) }
                            if (container != null && container.visibility != View.GONE) {
                                container.visibility = View.GONE
                            }
                            return@hookSafe targetUnit ?: chain.proceed()
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 5. Hook MiuiMobileIconBinder$bind$1$1$5$1.invokeSuspend (tint coroutine!)
        //    Right after HyperOS's tint loop finishes, ensure our StackedSignalDrawable keeps exact tint & no TintList conflict!
        val tintCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$5\$1"
        )
        if (tintCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(tintCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_tint_coro_sync", m) { chain, _ ->
                    if (!config.statusBar.stackedSignalEnabled) return@hookAfter
                    val triple = ReflectHelper.getFieldValue<Any>(chain.thisObject, "L\$0") ?: return@hookAfter
                    val viewList = ReflectHelper.getFieldValue<Iterable<*>>(chain.thisObject, "\$tintViewList")
                        ?: return@hookAfter
                    val resolved = IconTint.colorOf(triple)

                    for (item in viewList) {
                        val iv = item as? ImageView ?: continue
                        if (iv.getTag(TAG_IS_MOBILE_SIGNAL) == true) {
                            val root = iv.getTag(TAG_OWNER_ROOT) as? ViewGroup
                            root?.setTag(TAG_TINT_COLOR, resolved)
                            iv.imageTintList = null
                            val d = iv.drawable
                            if (d is SignalAndWifiDrawableRenderer.StackedSignalDrawable) {
                                d.setTint(resolved)
                                iv.visibility = View.VISIBLE
                                if (iv.alpha == 0f) iv.alpha = 1f
                                iv.invalidate()
                            } else if (root != null) {
                                val subId = (root.getTag(TAG_SUB_ID) as? Int) ?: continue
                                if (!isSecondarySubId(subId)) {
                                    renderStackedDrawable(module, root, iv, config.statusBar)
                                }
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 6. Hook MiuiMobileIconBinder$bind$1$1$22$1.invokeSuspend (showName text updates!)
        //     Ensures stacked signal immediately refreshes 5G/4G/5GA text when mobile data reconnects after Wi-Fi disconnect!
        val showNameCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$22\$1"
        )
        if (showNameCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(showNameCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_show_name_sync", m) { chain, _ ->
                    val sb = config.statusBar
                    if (!sb.stackedSignalEnabled) return@hookAfter
                    val newName = (ReflectHelper.getFieldValue<String>(chain.thisObject, "L\$0")).orEmpty()
                    val singleTv = ReflectHelper.getFieldValue<View>(chain.thisObject, "\$mobileTypeSingle")
                    val root = singleTv?.getTag(TAG_OWNER_ROOT) as? ViewGroup ?: return@hookAfter
                    val subId = root.getTag(TAG_SUB_ID) as? Int ?: return@hookAfter
                    val prev = simStates[subId]
                    if (prev == null || prev.typeName != newName) {
                        simStates[subId] = (prev ?: SimSnapshot(subId, 4, false, newName, false)).copy(typeName = newName)
                        refreshPrimarySlotViews(module, sb)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 7. INTERCEPT ImageView.setImageResource on tagged mobile_signal views (NO chain.proceed()!)
        //    Prevents native setImageResource(0) or dark/light resource swap from EVER wiping StackedSignalDrawable!
        val setImgRes = ReflectHelper.findMethodExactOrR8(
            ImageView::class.java,
            "setImageResource",
            Int::class.javaPrimitiveType!!
        )
        if (setImgRes != null) {
            // Every image of the process passes through this hook.
            config.whenNeeded({ it.stackedSignalEnabled }) {
                ReflectHelper.hookSafe(module, "${id}_img_res_intercept", setImgRes) { chain ->
                    val sb = config.statusBar
                    val iv = chain.thisObject as? ImageView
                    if (!sb.stackedSignalEnabled || iv == null || iv.getTag(TAG_IS_MOBILE_SIGNAL) != true) {
                        return@hookSafe chain.proceed()
                    }

                    val transformedResId = (chain.getArg(0) as? Int) ?: 0
                    val root = iv.getTag(TAG_OWNER_ROOT) as? ViewGroup ?: return@hookSafe chain.proceed()
                    val subId = (root.getTag(TAG_SUB_ID) as? Int) ?: return@hookSafe chain.proceed()

                    // Ignore transient 0 resource clears so icon NEVER disappears while holding space!
                    val rawResId = (iv.tag as? Int)?.takeIf { it != 0 } ?: transformedResId
                    if (rawResId != 0) {
                        val isError = isNoServiceResId(iv.context, rawResId)
                        val level = if (isError) 0 else parseSignalLevelFromResId(iv.context, rawResId)
                        updateSnapshotAndRender(module, root, iv, subId, level, isError, sb)
                    } else if (iv.drawable !is SignalAndWifiDrawableRenderer.StackedSignalDrawable && !isSecondarySubId(subId)) {
                        renderStackedDrawable(module, root, iv, sb)
                    }
                    // Consume setImageResource so Android never overwrites our StackedSignalDrawable
                    null
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun setupMobileSignalView(
        module: XposedModule,
        root: ViewGroup,
        subId: Int,
        miuiVm: Any,
        config: HookConfigStore
    ) {
        val ctx = root.context
        StatusBarWifiStateTracker.ensureRegistered(ctx)
        CellularTypeAndVisibilityStrategy.tagManagedMobileViews(root)
        val res = ctx.resources
        val pkg = ctx.packageName
        val sigId = HostIds.id(res, pkg, "mobile_signal")
        val signalIv = (if (sigId != 0) root.findViewById<ImageView>(sigId) else null) ?: return

        signalIv.setTag(TAG_IS_MOBILE_SIGNAL, true)
        signalIv.setTag(TAG_OWNER_ROOT, root)
        val singleId = HostIds.id(res, pkg, "mobile_type_single")
        if (singleId != 0) {
            root.findViewById<View>(singleId)?.setTag(TAG_OWNER_ROOT, root)
        }
        val initialH = signalIv.layoutParams?.height?.takeIf { it > 0 }
            ?: ReflectHelper.dpToPx(ctx, 20f)
        signalIv.setTag(TAG_NATIVE_HEIGHT, initialH)

        val initialType = readShowName(miuiVm)
        val wifiAvail = readWifiAvailable(root)
        simStates.putIfAbsent(
            subId,
            SimSnapshot(
                subId = subId,
                level = 4,
                error = false,
                typeName = initialType,
                wifiConnected = wifiAvail
            )
        )

        if (config.moduleEnabled && config.statusBar.stackedSignalEnabled && isSecondarySubId(subId)) {
            collapseSecondaryView(root)
        }

        root.post {
            val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
            if (sb.stackedSignalEnabled) {
                if (isSecondarySubId(subId)) {
                    collapseSecondaryView(root)
                } else {
                    val snap = simStates[subId]
                    updateSnapshotAndRender(
                        module = module,
                        root = root,
                        signalIv = signalIv,
                        subId = subId,
                        level = snap?.level ?: 4,
                        isError = snap?.error ?: false,
                        sb = sb
                    )
                }
            }
        }
    }

    private fun collapseSecondaryView(root: ViewGroup) {
        root.setTag(TAG_STACKED_APPLIED, true)
        root.setTag(CellularTypeAndVisibilityStrategy.TAG_IS_SECONDARY_SIM_ROOT, true)
        CellularTypeAndVisibilityStrategy.hideSmallNativeTypeViews(root)
        val singleId = HostIds.id(root.context.resources, root.context.packageName, "mobile_type_single")
        if (singleId != 0) {
            root.findViewById<View>(singleId)?.let { singleView ->
                CellularTypeAndVisibilityStrategy.setMobileGroupChildVisibleInternal(singleView, false)
            }
        }
        if (root.visibility != View.GONE) {
            root.visibility = View.GONE
            root.requestLayout()
        }
        val parent = root.parent as? View
        if (parent != null && parent.javaClass.simpleName.contains("ModernStatusBarMobileView")) {
            if (parent.visibility != View.GONE) {
                parent.visibility = View.GONE
                parent.requestLayout()
            }
        }
    }

    private fun ensurePrimaryViewVisible(root: ViewGroup) {
        root.setTag(CellularTypeAndVisibilityStrategy.TAG_IS_SECONDARY_SIM_ROOT, false)
        (root.getTag(TAG_HELD_BACK) as? HeldBack)?.let { held ->
            root.setTag(TAG_HELD_BACK, null)
            if (held.isVisible) held.container.get()?.visibility = View.VISIBLE
        }
        if (root.visibility != View.VISIBLE) {
            root.visibility = View.VISIBLE
        }
        val parent = root.parent as? View
        if (parent != null && parent.javaClass.simpleName.contains("ModernStatusBarMobileView")) {
            if (parent.visibility != View.VISIBLE) {
                parent.visibility = View.VISIBLE
            }
        }
    }

    private fun updateSnapshotAndRender(
        module: XposedModule,
        root: ViewGroup,
        signalIv: ImageView,
        subId: Int,
        level: Int,
        isError: Boolean,
        sb: StatusBarConfig
    ) {
        @Suppress("UNCHECKED_CAST")
        val miuiVm = (root.getTag(TAG_MIUI_VM) as? WeakReference<Any>)?.get()
        val typeName = if (miuiVm != null) readShowName(miuiVm) else simStates[subId]?.typeName.orEmpty()
        val wifiAvail = readWifiAvailable(root)

        val snapshot = SimSnapshot(
            subId = subId,
            level = level.coerceIn(0, 4),
            error = isError,
            typeName = typeName,
            wifiConnected = wifiAvail
        )
        val hasChanged = simStates.put(subId, snapshot) != snapshot

        if (isSecondarySubId(subId)) {
            collapseSecondaryView(root)
            // The system sets the picture of this SIM for every step of a colour change, too.
            if (hasChanged) refreshPrimarySlotViews(module, sb)
            return
        }

        ensurePrimaryViewVisible(root)
        renderStackedDrawable(module, root, signalIv, sb)
    }

    private fun renderStackedDrawable(
        module: XposedModule,
        root: ViewGroup,
        signalIv: ImageView,
        sb: StatusBarConfig
    ) {
        val ctx = root.context
        val isDualSim = drawnSubIds().size >= 2
        val (snap1, snap2) = getPrimaryAndSecondarySnapshots()
        if (snap1 == null) return

        @Suppress("UNCHECKED_CAST")
        val miuiVm = (root.getTag(TAG_MIUI_VM) as? WeakReference<Any>)?.get()
        val isWifiNow = readWifiAvailable(root)
        val hideOnWifi = sb.mobileHideTypeOnWifi || sb.stackedSignalHideOnWifi
        val liveType = if (miuiVm != null) readShowName(miuiVm) else ""
        val disconnectedHide = sb.stackedSignalHideDisconnected && snap1.error && (snap2 == null || snap2.error)
        root.setTag(CellularTypeAndVisibilityStrategy.TAG_STACKED_DISCONNECTED_HIDE, disconnectedHide)

        val rawType = when {
            sb.mobileHideType -> ""
            hideOnWifi && isWifiNow -> ""
            disconnectedHide -> ""
            liveType.isNotBlank() -> liveType
            snap1.typeName.isNotBlank() -> snap1.typeName
            snap2 != null && snap2.typeName.isNotBlank() -> snap2.typeName
            else -> ""
        }

        val showSmallType = sb.stackedSignalShowSmallType && !sb.stackedSignalShowLargeType && rawType.isNotBlank()
        val tintColor = resolveRootTintColor(root)
        val nativeH = (signalIv.getTag(TAG_NATIVE_HEIGHT) as? Int)?.takeIf { it > 0 }
            ?: ReflectHelper.dpToPx(ctx, 20f)
        val customSvg = if (isDualSim) cachedStackedSvg else cachedSingleSvg
        val smallType = if (showSmallType) rawType else null
        val look = listOf(snap1, snap2, smallType, isDualSim, nativeH, ctx.resources.displayMetrics.density, ctx.resources.configuration.fontScale)
        val current = signalIv.drawable as? SignalAndWifiDrawableRenderer.StackedSignalDrawable
        val last = root.getTag(TAG_LOOK) as? Look
        val drawable = if (current != null && last != null && last.config === sb && last.svg === customSvg && last.parts == look) {
            // Nothing but the colour has changed, as it does in many small steps.
            current.apply { setTint(tintColor) }
        } else {
            root.setTag(TAG_LOOK, Look(sb, customSvg, look))
            createDrawable(module, ctx, sb, snap1, snap2, isDualSim, smallType, nativeH, customSvg, tintColor)
        }

        signalIv.imageTintList = null
        signalIv.scaleType = ImageView.ScaleType.FIT_CENTER
        signalIv.adjustViewBounds = false
        signalIv.visibility = View.VISIBLE
        if (signalIv.alpha == 0f) signalIv.alpha = 1f
        if (drawable !== current) signalIv.setImageDrawable(drawable) else signalIv.invalidate()
        root.setTag(TAG_STACKED_APPLIED, true)
        applyExactImageViewSize(signalIv, drawable)

        // Synchronize native mobile_type*, mobile_type_single order, and optional activity arrow views
        val res = ctx.resources
        val pkg = ctx.packageName
        CellularTypeAndVisibilityStrategy.tagManagedMobileViews(root)
        // Small/overlay native type views inside mobile_signal_container MUST NEVER be visible in stacked mode!
        CellularTypeAndVisibilityStrategy.hideSmallNativeTypeViews(root)
        CellularTypeAndVisibilityStrategy.syncMobileTypeSingleOrder(root, ctx, sb.mobileSwapTypeSignal)

        if (sb.mobileHideActivity) {
            val leftInOutId = HostIds.id(res, pkg, "mobile_left_mobile_inout")
            if (leftInOutId != 0) {
                root.findViewById<View>(leftInOutId)?.let { v ->
                    CellularTypeAndVisibilityStrategy.setViewVisibilityInternal(v, View.GONE)
                }
            }
        }

        val singleId = HostIds.id(res, pkg, "mobile_type_single")
        val singleView = if (singleId != 0) root.findViewById<View>(singleId) else null
        if (singleView != null) {
            if (!sb.stackedSignalShowLargeType || rawType.isBlank()) {
                CellularTypeAndVisibilityStrategy.setMobileGroupChildVisibleInternal(singleView, false)
            } else {
                if (singleView is TextView) {
                    singleView.text = rawType
                    CellularTypeAndVisibilityStrategy.applySingleTypeViewStyle(module, singleView, sb)
                } else {
                    val totalOffsetDp = CellularTypeAndVisibilityStrategy.effectiveSingleTypeOffsetYDp(sb)
                    singleView.translationY = ReflectHelper.dpToPx(ctx, totalOffsetDp).toFloat()
                }
                CellularTypeAndVisibilityStrategy.setMobileGroupChildVisibleInternal(singleView, true)
            }
        }
    }

    /** What the system last wanted of a container while the view of its card had to stay empty. */
    private class HeldBack(val container: WeakReference<View>, val isVisible: Boolean)

    /** Everything but the colour that decides about a picture. */
    private class Look(val config: StatusBarConfig, val svg: SignalAndWifiDrawableRenderer.ParsedSvg?, val parts: List<Any?>)

    private fun createDrawable(
        module: XposedModule,
        ctx: Context,
        sb: StatusBarConfig,
        snap1: SimSnapshot,
        snap2: SimSnapshot?,
        isDualSim: Boolean,
        smallType: String?,
        nativeH: Int,
        customSvg: SignalAndWifiDrawableRenderer.ParsedSvg?,
        tintColor: Int
    ): SignalAndWifiDrawableRenderer.StackedSignalDrawable {
        val style = SignalIconStyle.fromCode(sb.stackedSignalStyle)
        val effectiveTypeCfg = if (sb.mobileTypeFontMode == MobileTypeFontStyle.DEFAULT.code) {
            val condensedCode = if (sb.stackedSignalCondensedFont == 1) {
                MobileTypeFontStyle.ROBOTO_FLEX.code
            } else {
                MobileTypeFontStyle.MI_SANS_CONDENSED.code
            }
            sb.copy(mobileTypeFontMode = condensedCode)
        } else {
            sb
        }
        val typeTypography = StatusBarFontHelper.resolveMobileTypeStyle(module, effectiveTypeCfg)
        val typeSizePx = if (sb.mobileTypeSizeSp >= 1f) {
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                sb.mobileTypeSizeSp,
                ctx.resources.displayMetrics
            )
        } else {
            0f
        }
        val typeOffsetYPx = if (sb.mobileTypeOffsetYDp != 0f) {
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                sb.mobileTypeOffsetYDp,
                ctx.resources.displayMetrics
            )
        } else {
            0f
        }

        return SignalAndWifiDrawableRenderer.StackedSignalDrawable(
            iconHeightPx = nativeH,
            style = style,
            isDualSim = isDualSim,
            sim1Level = snap1.level,
            sim1Error = snap1.error,
            sim2Level = snap2?.level ?: 0,
            sim2Error = snap2?.error ?: false,
            scale = sb.stackedSignalScale,
            fgAlpha = sb.stackedSignalFgAlpha,
            bgAlpha = sb.stackedSignalBgAlpha,
            errAlpha = sb.stackedSignalErrAlpha,
            smallTypeText = smallType,
            fiveGa = sb.fiveGa,
            typeSizePx = typeSizePx,
            typeOffsetYPx = typeOffsetYPx,
            typeScaleX = typeTypography.textScaleX,
            swapTypeSignal = sb.mobileSwapTypeSignal,
            customTypeface = typeTypography.typeface,
            customSvg = customSvg,
            tintColor = tintColor
        )
    }

    private fun applyExactImageViewSize(
        signalIv: ImageView,
        drawable: SignalAndWifiDrawableRenderer.StackedSignalDrawable
    ) {
        val lp = signalIv.layoutParams ?: return
        val targetW = drawable.intrinsicWidth
        val targetH = drawable.intrinsicHeight
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            signalIv.layoutParams = lp
        }
    }

    private fun applyTintToBinding(binding: Any, resolvedColor: Int) {
        val root = bindingToRoot[System.identityHashCode(binding)]?.get() ?: return
        root.setTag(TAG_TINT_COLOR, resolvedColor)
        val sigId = HostIds.id(root.context.resources, root.context.packageName, "mobile_signal")
        val signalIv = if (sigId != 0) root.findViewById<ImageView>(sigId) else null
        val drawable = signalIv?.drawable
        if (drawable is SignalAndWifiDrawableRenderer.StackedSignalDrawable) {
            signalIv.imageTintList = null
            drawable.setTint(resolvedColor)
            signalIv.visibility = View.VISIBLE
            signalIv.invalidate()
        }
    }

    private fun bindingOf(root: ViewGroup): Any? = (root.getTag(TAG_BINDING_REF) as? WeakReference<*>)?.get()

    private fun resolveRootTintColor(root: ViewGroup): Int {
        val binding = bindingOf(root)
        if (binding != null) {
            val fromFlow = IconTint.colorOfBinding(binding)
            root.setTag(TAG_TINT_COLOR, fromFlow)
            return fromFlow
        }
        return (root.getTag(TAG_TINT_COLOR) as? Int) ?: Color.WHITE
    }

    private fun refreshPrimarySlotViews(module: XposedModule, sb: StatusBarConfig) {
        for ((key, ref) in boundRoots.entries) {
            val root = ref.get()
            if (root == null) {
                boundRoots.remove(key)
                continue
            }
            val subId = (root.getTag(TAG_SUB_ID) as? Int) ?: continue
            if (!isSecondarySubId(subId)) {
                val sigId = HostIds.id(root.context.resources, root.context.packageName, "mobile_signal")
                val iv = if (sigId != 0) root.findViewById<ImageView>(sigId) else null
                if (iv == null) continue
                val isWaiting = root.getTag(TAG_REFRESH) != null
                root.setTag(TAG_REFRESH, sb)
                if (!isWaiting) root.post {
                    val latest = root.getTag(TAG_REFRESH) as? StatusBarConfig ?: sb
                    root.setTag(TAG_REFRESH, null)
                    ensurePrimaryViewVisible(root)
                    renderStackedDrawable(module, root, iv, latest)
                }
            }
        }
    }

    /** While the icon is off, nothing notes the signal. The views have the latest pictures of the system in their tags. */
    private fun readMissedSignals() {
        for (ref in boundRoots.values) {
            val root = ref.get()?.takeIf { it.isAttachedToWindow } ?: continue
            val subId = root.getTag(TAG_SUB_ID) as? Int ?: continue
            val known = simStates[subId] ?: continue
            val sigId = HostIds.id(root.context.resources, root.context.packageName, "mobile_signal")
            val resId = (if (sigId != 0) root.findViewById<ImageView>(sigId) else null)?.tag as? Int ?: continue
            if (resId == 0) continue
            val isError = isNoServiceResId(root.context, resId)
            val miuiVm = (root.getTag(TAG_MIUI_VM) as? WeakReference<*>)?.get()
            simStates[subId] = known.copy(
                level = if (isError) 0 else parseSignalLevelFromResId(root.context, resId),
                error = isError,
                typeName = if (miuiVm != null) readShowName(miuiVm) else known.typeName
            )
        }
    }

    private fun refreshAllBoundViews(module: XposedModule, sb: StatusBarConfig) {
        for ((key, ref) in boundRoots.entries) {
            val root = ref.get()
            if (root == null) {
                boundRoots.remove(key)
                continue
            }
            val subId = (root.getTag(TAG_SUB_ID) as? Int) ?: continue
            val sigId = HostIds.id(root.context.resources, root.context.packageName, "mobile_signal")
            val iv = if (sigId != 0) root.findViewById<ImageView>(sigId) else null
            if (iv != null) {
                root.post {
                    if (sb.stackedSignalEnabled) {
                        if (isSecondarySubId(subId)) {
                            collapseSecondaryView(root)
                        } else {
                            ensurePrimaryViewVisible(root)
                            root.alpha = 1f
                            (root.parent as? View)?.let { p -> if (p.alpha == 0f) p.alpha = 1f }
                            renderStackedDrawable(module, root, iv, sb)
                        }
                    } else if (root.getTag(TAG_STACKED_APPLIED) == true) {
                        root.setTag(TAG_STACKED_APPLIED, false)
                        restoreNativeMobileView(module, root, iv, sb)
                    }
                }
            }
        }
    }

    private fun restoreNativeMobileView(
        module: XposedModule,
        root: ViewGroup,
        signalIv: ImageView,
        sb: StatusBarConfig
    ) {
        ensurePrimaryViewVisible(root)
        root.setTag(CellularTypeAndVisibilityStrategy.TAG_STACKED_DISCONNECTED_HIDE, false)
        root.alpha = 1f
        val parent = root.parent as? View
        if (parent != null && parent.javaClass.simpleName.contains("ModernStatusBarMobileView")) {
            parent.alpha = 1f
            parent.requestLayout()
        }

        val lp = signalIv.layoutParams
        if (lp != null) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.height = (signalIv.getTag(TAG_NATIVE_HEIGHT) as? Int)?.takeIf { it > 0 }
                ?: ViewGroup.LayoutParams.MATCH_PARENT
            signalIv.layoutParams = lp
        }
        signalIv.adjustViewBounds = true

        val tint = IconTint.ofBinding(bindingOf(root)) ?: IconTint.UNKNOWN
        val rawResId = (signalIv.tag as? Int) ?: 0
        if (rawResId != 0) signalIv.setImageResource(tint.picture(iconHelperCls, rawResId))
        tint.tint(signalIv)

        val ctx = root.context
        val res = ctx.resources
        val pkg = ctx.packageName
        @Suppress("UNCHECKED_CAST")
        val miuiVm = (root.getTag(TAG_MIUI_VM) as? WeakReference<Any>)?.get()
        val liveType = if (miuiVm != null) readShowName(miuiVm) else ""
        val singleId = HostIds.id(res, pkg, "mobile_type_single")
        val singleView = if (singleId != 0) root.findViewById<View>(singleId) else null
        if (singleView is TextView) {
            if (liveType.isNotBlank()) {
                singleView.text = liveType
            }
            CellularTypeAndVisibilityStrategy.applySingleTypeViewStyle(module, singleView, sb)
        } else if (singleView != null) {
            singleView.translationY = ReflectHelper.dpToPx(ctx, sb.mobileTypeOffsetYDp).toFloat()
        }
        CellularTypeAndVisibilityStrategy.syncMobileTypeSingleOrder(root, ctx, sb.mobileSwapTypeSignal)
        // The large label was shown whether or not the system wanted it.
        if (singleView?.getTag(CellularTypeAndVisibilityStrategy.TAG_SYSTEM_WANTED_VISIBLE) == false) {
            CellularTypeAndVisibilityStrategy.setMobileGroupChildVisibleInternal(singleView, false)
        }
        CellularTypeAndVisibilityStrategy.syncMobileViewsVisibility(root, sb)
        root.requestLayout()
    }

    private fun loadCustomSvgs(config: HookConfigStore) {
        val sb = config.statusBar
        if (sb.stackedSignalStyle == SignalIconStyle.CUSTOM_SVG.code && loadedRevision != sb.fileRevision) {
            loadedRevision = sb.fileRevision
            cachedSingleSvg = SignalAndWifiDrawableRenderer.parseSvg(
                StatusBarFontHelper.loadCustomSvgText(config, PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG)
            )
            cachedStackedSvg = SignalAndWifiDrawableRenderer.parseSvg(
                StatusBarFontHelper.loadCustomSvgText(config, PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG)
            )
        }
    }

    private fun readShowName(miuiVm: Any): String {
        val flow = ReflectHelper.invokeMethod(miuiVm, "getShowName") ?: return ""
        return (ReflectHelper.readStateFlowValue(flow) as? String).orEmpty()
    }

    private fun readWifiAvailable(root: ViewGroup): Boolean {
        return StatusBarWifiStateTracker.isWifiConnected(root.context)
    }

    private fun parseSignalLevelFromResId(ctx: Context, resId: Int): Int {
        if (resId == 0) return 0
        val name = runCatching { ctx.resources.getResourceEntryName(resId) }.getOrDefault("")
        val digits = LEVEL.findAll(name).lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()
        return (digits ?: 4).coerceIn(0, 4)
    }

    private fun isNoServiceResId(ctx: Context, resId: Int): Boolean {
        if (resId == 0) return true
        val name = runCatching { ctx.resources.getResourceEntryName(resId) }.getOrDefault("").lowercase()
        return name.contains("null") || name.contains("no_sim") || name.contains("error") || name.contains("empty")
    }

    companion object {
        private const val TAG_SUB_ID = 0x7A010001
        private const val TAG_MIUI_VM = 0x7A010003
        private const val TAG_IS_MOBILE_SIGNAL = 0x7A010004
        private const val TAG_OWNER_ROOT = 0x7A010005
        private const val TAG_BINDING_REF = 0x7A010006
        private const val TAG_TINT_COLOR = 0x7A010007
        private const val TAG_NATIVE_HEIGHT = 0x7A010008
        private const val TAG_STACKED_APPLIED = 0x7A010009
        private const val TAG_REFRESH = 0x7A01000A
        private const val TAG_LOOK = 0x7A01000B
        private const val TAG_HELD_BACK = 0x7A01000C
        private val LEVEL = Regex("""([0-5])(?:_|$)""")
    }
}
