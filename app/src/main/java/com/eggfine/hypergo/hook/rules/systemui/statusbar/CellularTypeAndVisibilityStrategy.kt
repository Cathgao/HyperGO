package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

// Only Flow<Boolean> getters belong here. On international HyperOS the VoLTE flow emits
// Pair<Boolean, Boolean>. Leave it alone and hide mobile_volte in setChildVisible instead.
// The same goes for the labels that the stacked signal replaces: HyperOS reads a flow only when an icon is made, so
// a label taken away here would stay away after the stacked signal is off. shouldSuppressAffiliateChildView hides them.
private fun smallTypeHidden(sb: StatusBarConfig) =
    sb.mobileHideType || (!sb.stackedSignalEnabled && sb.mobileStandaloneType == 1)

internal val mobileBooleanVisibility: Map<String, (StatusBarConfig) -> Boolean> = mapOf(
    "getMobileTypeVisible" to ::smallTypeHidden,
    "getMobileTypeImageVisible" to ::smallTypeHidden,
    "getShowSpecial5GIcon" to ::smallTypeHidden,
    "getMobileTypeSingleVisible" to { sb ->
        sb.mobileHideType || (!sb.stackedSignalEnabled && sb.mobileStandaloneType == 2)
    },
    "getInOutVisible" to { it.mobileHideActivity },
    "getMobileRoamVisible" to { it.mobileHideRoam || it.mobileDisableGlobalRoam },
    "getSmallRoamVisible" to { it.mobileHideSmallRoam || it.mobileDisableGlobalRoam },
    "getVolteNoService" to { it.mobileHideVolteNoService },
    "getVowifiVisible" to { it.mobileHideVowifi },
    "getSpeechHd" to { it.mobileHideHd }
)

/**
 * Module 1.2a: Custom 5G/Mobile network type names (15 slots), standalone big type icon,
 * typeface/weight/size/offset/swap, SIM 1/2/data-only visibility, hide-type-on-Wi-Fi, and affiliate icon hiding.
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `MiuiMobileIconInteractorImpl.getMobileTypeName(I)Ljava/lang/String;`
 * - `MiuiOperatorCustomizedPolicy.getMiuiOperatorConfig(I)` & `updateMiuiOperatorConfig(I)`
 *   (Note: `IOperatorCustomizedPolicy$OperatorConfig` has 0 constructors in DEX due to R8 inlining!)
 * - `MobileTypeDrawable` (`mMobileTypeTextPaint`, `mMobileTypePlusPaint`, `mMobileTypeSize`, `setMiuiStatusBarTypeface`)
 * - `MiuiMobileIconBinder.bind(...)` & `updateMobileTypeSize(Context, MobileTypeDrawable)` & `access$bind$updateMobileLayoutParams(...)`
 * - `MobileSignalAnimatorContainer.setChildVisible(View, Boolean)`
 * - `MiuiCellularIconVM` & `MiuiMobileIconVMImpl` (`getMobileTypeVisible`, `getInOutVisible`, `getMobileRoamVisible`, etc.)
 * - `ModernStatusBarView.isIconVisible()`, which `MiuiStatusIconContainer` asks when it measures and places icons
 * - `ModernStatusBarMobileView.getSubId()`
 * - `StatusBarIconObserver.roamSettingBlock`
 */
class CellularTypeAndVisibilityStrategy : HookStrategy {
    override val id: String = "statusbar_mobile_type_and_visibility"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val watchesDataSim = AtomicBoolean(false)
    private val boundRoots = ConcurrentHashMap<Int, WeakReference<ViewGroup>>()
    private var mobileBinder: Class<*>? = null

    @Volatile
    private var operatorPolicyRef: WeakReference<Any>? = null

    @Volatile
    private var iconObserverRef: WeakReference<Any>? = null

    @Volatile
    private var origRoamFlow: Any? = null

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private fun hasAnyMobileTweak(sb: StatusBarConfig): Boolean {
        return sb.stackedSignalEnabled ||
            sb.fiveGa.enabled ||
            sb.mobileCustomTypeEnabled ||
            sb.mobileStandaloneType != 0 ||
            sb.mobileTypeSizeSp >= 1f ||
            sb.mobileTypeOffsetYDp != 0f ||
            sb.mobileSwapTypeSignal ||
            sb.mobileHideSim1 ||
            sb.mobileHideSim2 ||
            sb.mobileHideOnWifi ||
            sb.mobileOnlyDataSim ||
            sb.mobileHideType ||
            sb.mobileHideTypeOnWifi ||
            sb.stackedSignalHideOnWifi ||
            sb.mobileHideActivity ||
            sb.mobileHideRoam ||
            sb.mobileHideSmallRoam ||
            sb.mobileDisableGlobalRoam ||
            sb.mobileHideVolte ||
            sb.mobileHideVolteNoService ||
            sb.mobileHideVowifi ||
            sb.mobileHideHd ||
            StatusBarFontHelper.hasCustomMobileTypeTypography(sb)
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val trueFlow = ReflectHelper.createTargetStateFlow(classLoader, true)

        StatusBarWifiStateTracker.addListener {
            val effectiveSb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
            refreshAllBoundMobileViews(module, effectiveSb, refreshPolicy = false, trueFlow = null)
        }
        config.observeStatusBar(RefreshOn::mobile) { sb ->
            StatusBarFontHelper.update(sb)
            val effectiveSb = if (config.moduleEnabled) sb else StatusBarConfig()
            refreshAllBoundMobileViews(module, effectiveSb, refreshPolicy = true, trueFlow = trueFlow)
        }

        // 1. Custom 15-item 5G/Mobile type text via MiuiMobileIconInteractorImpl.getMobileTypeName(Int)
        val interactorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MiuiMobileIconInteractorImpl",
            module
        )
        if (interactorCls != null) {
            ReflectHelper.findMethodExactOrR8(interactorCls, "getMobileTypeName", Int::class.javaPrimitiveType!!)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_type_name", m) { chain ->
                    val sb = config.statusBar
                    if (sb.mobileCustomTypeEnabled) {
                        val idx = (chain.getArg(0) as? Int) ?: -1
                        if (idx in sb.mobileCustomTypeNames.indices) {
                            return@hookSafe sb.mobileCustomTypeNames[idx]
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. Patch OperatorConfig via MiuiOperatorCustomizedPolicy.getMiuiOperatorConfig(int)
        //    (OperatorConfig itself has 0 <init> constructors in HyperOS 4.0.6.0 DEX!)
        val opPolicyCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.MiuiOperatorCustomizedPolicy",
            module
        )
        if (opPolicyCls != null) {
            ReflectHelper.findConstructors(opPolicyCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_op_policy_init_$idx", ctor) { chain, _ ->
                    val policy = chain.thisObject ?: return@hookAfter
                    operatorPolicyRef = WeakReference(policy)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                opPolicyCls,
                "getMiuiOperatorConfig",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_op_cfg", m) { chain, result ->
                    val policy = chain.thisObject
                    if (policy != null) {
                        operatorPolicyRef = WeakReference(policy)
                    }
                    if (!config.moduleEnabled) return@hookAfter
                    val cfgObj = result ?: return@hookAfter
                    mutateOperatorConfig(cfgObj, config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        // 3. MobileTypeDrawable typeface, font weight, and size (NOTE: setMiuiStatusBarTypeface(Paint...) is STATIC!)
        val typeDrawableCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.statusbar.views.MobileTypeDrawable"
        )
        if (typeDrawableCls != null) {
            installFiveGaDrawable(module, config, typeDrawableCls, handles)
            ReflectHelper.findMethodByNameOrR8(typeDrawableCls, "setMiuiStatusBarTypeface", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_type_font", m) { chain, _ ->
                    val sb = config.statusBar
                    if (!StatusBarFontHelper.hasCustomMobileTypeTypography(sb)) return@hookAfter
                    val paints = chain.getArg(0) as? Array<*> ?: return@hookAfter
                    for (item in paints) {
                        val paint = item as? Paint ?: continue
                        StatusBarFontHelper.applyMobileTypeToPaint(module, sb, paint)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. MiuiMobileIconBinder size, font/weight, vertical offset, and type <-> signal swap
        val binderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder"
        )
        if (binderCls != null) {
            mobileBinder = binderCls
            ReflectHelper.findMethodByNameOrR8(binderCls, "updateMobileTypeSize", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_type_size", m) { chain, _ ->
                    val sb = config.statusBar
                    val ctx = chain.getArg(0) as? Context ?: return@hookAfter
                    val drawable = chain.getArg(1) ?: return@hookAfter
                    applyToMobileTypeDrawable(module, ctx, drawable, sb)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(binderCls, "access\$bind\$updateMobileLayoutParams", 6)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_single_type_style", m) { chain, _ ->
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    val singleTv = chain.getArg(0) as? TextView
                    val typeDrawable = chain.getArg(1)
                    val root = chain.getArg(2) as? ViewGroup
                    if (typeDrawable != null && root != null) {
                        root.setTag(TAG_TYPE_DRAWABLE, WeakReference(typeDrawable))
                        applyToMobileTypeDrawable(module, root.context, typeDrawable, sb)
                    }
                    if (singleTv != null) {
                        singleTv.setTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX, singleTv.textSize)
                        applySingleTypeViewStyle(module, singleTv, sb)
                    }
                    if (root != null) {
                        syncMobileViewsVisibility(root, sb)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(binderCls, "bind", 4)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_binder_layout", m) { chain, _ ->
                    val root = chain.getArg(0) as? ViewGroup ?: return@hookAfter
                    val sb = if (config.moduleEnabled) config.statusBar else StatusBarConfig()
                    val ctx = root.context
                    StatusBarWifiStateTracker.ensureRegistered(ctx)
                    watchDataSim(ctx, module, config)
                    boundRoots[System.identityHashCode(root)] = WeakReference(root)
                    tagManagedMobileViews(root)
                    if (!hasAnyMobileTweak(sb) && root.getTag(TAG_MOBILE_MODIFIED) != true) return@hookAfter
                    root.setTag(TAG_MOBILE_MODIFIED, hasAnyMobileTweak(sb))

                    val singleId = HostIds.id(ctx.resources, ctx.packageName, "mobile_type_single")
                    val singleTv = if (singleId != 0) root.findViewById<TextView>(singleId) else null
                    if (singleTv != null) {
                        applySingleTypeViewStyle(module, singleTv, sb)
                    }
                    applyMobileTypeLayoutAdjustments(root, ctx, sb)
                    syncMobileViewsVisibility(root, sb)
                }?.let { handles.add(it) }
            }
        }

        // 4b. Suppress suppressed/mutually-exclusive mobile views in MobileSignalAnimatorContainer.setChildVisible
        val animContainerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MobileSignalAnimatorContainer"
        )
        if (animContainerCls != null) {
            ReflectHelper.findMethodExactOrR8(
                animContainerCls,
                "setChildVisible",
                View::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_hide_type_on_wifi", m) { chain ->
                    val child = chain.getArg(0) as? View
                    val visible = (chain.getArg(1) as? Boolean) ?: false
                    if (child != null) {
                        if (child.getTag(TAG_INTERNAL_VIS_GUARD) != true) {
                            child.setTag(TAG_SYSTEM_WANTED_VISIBLE, visible)
                        }
                        if (visible && config.moduleEnabled) {
                            val sb = config.statusBar
                            if (shouldSuppressAffiliateChildView(child, sb)) {
                                return@hookSafe suppressContainerChild(chain, child)
                            }
                            if (resolveEntryName(child) == "mobile_type_single") {
                                val ownerRoot = (child.getTag(TAG_VIEW_OWNER_ROOT) as? WeakReference<*>)?.get() as? ViewGroup
                                if (ownerRoot != null) {
                                    hideSmallNativeTypeViews(ownerRoot)
                                }
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4c. Intercept R8-merged direct setVisibility FlowCollector in MiuiMobileIconBinder$bind$1$1$13$1.emit
        //     (mobile_type, mobile_special_5G, mobile_small_roam, and mobile_left_mobile_inout bypass setChildVisible!)
        val targetUnit = ReflectHelper.loadClassOrNull(classLoader, "kotlin.Unit")
            ?.let { ReflectHelper.getStaticFieldValue<Any>(it, "INSTANCE") }
        val directVisCollectorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$13\$1"
        )
        if (directVisCollectorCls != null) {
            ReflectHelper.findMethodByNameOrR8(directVisCollectorCls, "emit", 2)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_direct_vis_emit", m) { chain ->
                    val collector = chain.thisObject ?: return@hookSafe chain.proceed()
                    val targetView = resolveCollectorTargetView(collector) ?: return@hookSafe chain.proceed()
                    val emitted = chain.getArg(0)
                    val (shouldUpdate, wantedVisible) = parseEmittedVisibility(emitted)
                    if (shouldUpdate) {
                        targetView.setTag(TAG_SYSTEM_WANTED_VISIBLE, wantedVisible)
                        if (wantedVisible && config.moduleEnabled &&
                            shouldSuppressAffiliateChildView(targetView, config.statusBar)
                        ) {
                            setViewVisibilityInternal(targetView, View.GONE)
                            return@hookSafe targetUnit ?: chain.proceed()
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4d. O(1) tag-guarded ImageView.setVisibility(Int) safety net on native small type views
        //     (mobile_type, mobile_type_image, mobile_special_5G) so they can never appear alongside mobile_type_single
        //     or StackedSignalDrawable from any coroutine, animator, or theme refresh.
        ReflectHelper.findMethodExactOrR8(
            ImageView::class.java,
            "setVisibility",
            Int::class.javaPrimitiveType!!
        )?.let { m ->
            // Every image of the process passes through this hook.
            config.whenNeeded(::hasAnyMobileTweak) {
                ReflectHelper.hookSafe(module, "${id}_small_type_vis_guard", m) { chain ->
                    val vis = (chain.getArg(0) as? Int) ?: return@hookSafe chain.proceed()
                    if (vis != View.VISIBLE || !config.moduleEnabled) return@hookSafe chain.proceed()
                    val iv = chain.thisObject as? ImageView ?: return@hookSafe chain.proceed()
                    if (iv.getTag(TAG_NATIVE_SMALL_TYPE_VIEW) != true) return@hookSafe chain.proceed()
                    if (iv.getTag(TAG_INTERNAL_VIS_GUARD) != true) {
                        iv.setTag(TAG_SYSTEM_WANTED_VISIBLE, true)
                    }
                    val ownerRoot = (iv.getTag(TAG_VIEW_OWNER_ROOT) as? WeakReference<*>)?.get() as? ViewGroup
                    if (shouldSuppressSmallNativeType(iv.context, config.statusBar, ownerRoot)) {
                        return@hookSafe chain.proceed(arrayOf<Any?>(View.GONE))
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
                // What it would have noted before.
                for (ref in boundRoots.values) ref.get()?.let(::noteShownSmallTypes)
            }
        }

        // 4e. Re-sync mobile_type_single visibility when showName updates in forced standalone mode
        val showNameCoroCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.binder.MiuiMobileIconBinder\$bind\$1\$1\$22\$1"
        )
        if (showNameCoroCls != null) {
            ReflectHelper.findMethodExactOrR8(showNameCoroCls, "invokeSuspend", Any::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_standalone_showname_sync", m) { chain, _ ->
                    if (!config.moduleEnabled) return@hookAfter
                    val sb = config.statusBar
                    if (sb.stackedSignalEnabled || sb.mobileStandaloneType != 1) return@hookAfter
                    val singleTv = ReflectHelper.getFieldValue<View>(chain.thisObject, "\$mobileTypeSingle") ?: return@hookAfter
                    val ownerRoot = (singleTv.getTag(TAG_VIEW_OWNER_ROOT) as? WeakReference<*>)?.get() as? ViewGroup
                        ?: return@hookAfter
                    syncMobileViewsVisibility(ownerRoot, sb)
                }?.let { handles.add(it) }
            }
        }

        // 5. Hide affiliate mobile icons via MiuiCellularIconVM / MiuiMobileIconVMImpl Flows
        val falseFlow = ReflectHelper.createTargetStateFlow(classLoader, false)
        if (falseFlow != null) {
            listOf(
                "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiCellularIconVM",
                "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiMobileIconVMImpl"
            ).forEach { vmName ->
                val vmCls = ReflectHelper.loadClassOrNull(classLoader, vmName) ?: return@forEach
                for ((methodName, shouldHide) in mobileBooleanVisibility) {
                    ReflectHelper.findMethodExactOrR8(vmCls, methodName)?.let { method ->
                        ReflectHelper.hookSafe(module, "${id}_${vmCls.simpleName}_$methodName", method) { chain ->
                            if (config.moduleEnabled && shouldHide(config.statusBar)) falseFlow else chain.proceed()
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 6. Hide the signal of a SIM, or all of them while Wi-Fi is connected. HyperOS reads its own flow only when an
        //    icon is made, so this answers where the icon container asks: it takes the icon out of the row and brings it
        //    back by itself, without a restart.
        val iconViewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.view.ModernStatusBarView"
        )
        val mobileViewCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView"
        )
        if (iconViewCls != null && mobileViewCls != null) {
            ReflectHelper.findMethodExactOrR8(iconViewCls, "isIconVisible")?.let { m ->
                // From the start: a method this small is soon compiled into its callers, where a later hook has no effect.
                ReflectHelper.hookSafe(module, "${id}_hide_on_wifi", m) { chain ->
                    val view = chain.thisObject
                    if (mobileViewCls.isInstance(view) && config.moduleEnabled && hidesSignal(view as View, config.statusBar)) false
                    else chain.proceed()
                }?.let { handles.add(it) }
            }
            // The container only leaves such an icon out when it places the others. The icon itself may stay where it was,
            // over the one that has its place now: after Wi-Fi came back, and in each of the two rows for what is in the other.
            val container = ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.MiuiStatusIconContainer", module)
            container?.let { ReflectHelper.findMethodByNameOrR8(it, "onLayout", 5) }?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_left_out", m) { chain, _ ->
                    (chain.thisObject as? ViewGroup)?.let { hideLeftOut(it, mobileViewCls) }
                }?.let { handles.add(it) }
            }
        }

        // 7. Global roam setting block via StatusBarIconObserver constructor
        if (trueFlow != null) {
            val observerCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.policy.StatusBarIconObserver"
            )
            if (observerCls != null) {
                ReflectHelper.findConstructors(observerCls).forEachIndexed { idx, ctor ->
                    ReflectHelper.hookAfter(module, "${id}_roam_block_$idx", ctor) { chain, _ ->
                        val obs = chain.thisObject ?: return@hookAfter
                        iconObserverRef = WeakReference(obs)
                        if (origRoamFlow == null) {
                            origRoamFlow = ReflectHelper.getFieldValue<Any>(obs, "roamSettingBlock")
                        }
                        if (config.statusBar.mobileDisableGlobalRoam) {
                            ReflectHelper.setFieldValue(obs, "roamSettingBlock", trueFlow)
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    /** Another card for data changes which signal is hidden, and HyperOS need not lay out the icons for that. */
    private fun watchDataSim(context: Context, module: XposedModule, config: HookConfigStore) {
        if (!watchesDataSim.compareAndSet(false, true)) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (config.moduleEnabled && config.statusBar.mobileOnlyDataSim) {
                    refreshAllBoundMobileViews(module, config.statusBar, refreshPolicy = false, trueFlow = null)
                }
                onDataSimChanged.forEach { it() }
            }
        }
        // Only the system can send this one.
        runCatching {
            (context.applicationContext ?: context)
                .registerReceiver(receiver, IntentFilter(DATA_SIM_CHANGED), Context.RECEIVER_EXPORTED)
        }.onFailure { watchesDataSim.set(false) }
    }

    private fun hidesSignal(view: View, sb: StatusBarConfig): Boolean {
        if (sb.mobileHideOnWifi && StatusBarWifiStateTracker.isWifiConnected(view.context)) return true
        if (!MobileSignalRule.byCard(sb)) return false
        val subId = ReflectHelper.invokeMethod(view, "getSubId") as? Int ?: return false
        return MobileSignalRule.hides(
            sb,
            slot = MobileSignalRule.slotOf(subId),
            subId = subId,
            dataSubId = MobileSignalRule.dataSubId()
        )
    }

    /** HyperOS moves the alpha of these views itself, so this uses the one that it leaves alone. */
    private fun hideLeftOut(container: ViewGroup, mobileViewCls: Class<*>) {
        val ignored = ReflectHelper.getFieldValue<List<*>>(container, "ignoredSlots").orEmpty()
        for (i in 0 until container.childCount) {
            val icon = container.getChildAt(i)
            if (!mobileViewCls.isInstance(icon)) continue
            val isLeftOut = ReflectHelper.invokeMethod(icon, "isIconVisible") == false ||
                ReflectHelper.invokeMethod(icon, "isIconBlocked") == true || ReflectHelper.invokeMethod(icon, "getSlot") in ignored
            val alpha = if (isLeftOut) 0f else 1f
            if (icon.transitionAlpha != alpha) icon.transitionAlpha = alpha
        }
    }

    /** So that they come back once nothing keeps them hidden any more. */
    private fun noteShownSmallTypes(root: ViewGroup) {
        for (name in SMALL_NATIVE_TYPE_IDS) {
            val id = HostIds.id(root.context.resources, root.context.packageName, name)
            val view = (if (id != 0) root.findViewById<View>(id) else null) as? ImageView ?: continue
            if (view.visibility == View.VISIBLE) view.setTag(TAG_SYSTEM_WANTED_VISIBLE, true)
        }
    }

    private fun mutateOperatorConfig(cfgObj: Any, sb: StatusBarConfig) {
        if (sb.mobileCustomTypeEnabled) {
            val field = ReflectHelper.findFieldOrNull(cfgObj.javaClass, "mobileTypeName")
            if (field != null) {
                runCatching {
                    val value: Any = if (field.type.isArray) {
                        sb.mobileCustomTypeNames.toTypedArray()
                    } else {
                        ArrayList(sb.mobileCustomTypeNames)
                    }
                    field.set(cfgObj, value)
                }
            }
        }
        when {
            sb.stackedSignalEnabled && sb.stackedSignalShowLargeType ->
                ReflectHelper.setFieldValue(cfgObj, "showMobileDataTypeSingle", true)
            sb.stackedSignalEnabled && !sb.stackedSignalShowLargeType ->
                ReflectHelper.setFieldValue(cfgObj, "showMobileDataTypeSingle", false)
            sb.mobileStandaloneType == 1 ->
                ReflectHelper.setFieldValue(cfgObj, "showMobileDataTypeSingle", true)
            sb.mobileStandaloneType == 2 ->
                ReflectHelper.setFieldValue(cfgObj, "showMobileDataTypeSingle", false)
        }
        if (sb.mobileHideVowifi) {
            ReflectHelper.setFieldValue(cfgObj, "hideVowifi", true)
        }
        if (sb.mobileHideRoam || sb.mobileDisableGlobalRoam) {
            ReflectHelper.setFieldValue(cfgObj, "hideNationalRoaming", true)
        }
    }

    private fun triggerOperatorPolicyRefresh() {
        val policy = operatorPolicyRef?.get() ?: return
        runCatching {
            val slots = LinkedHashSet<Int>()
            val configs = ReflectHelper.getFieldValue<SparseArray<*>>(policy, "mOperatorConfigs")
            if (configs != null) {
                for (i in 0 until configs.size()) {
                    slots.add(configs.keyAt(i))
                }
            }
            val operators = ReflectHelper.getFieldValue<SparseArray<*>>(policy, "mOperators")
            if (operators != null) {
                for (i in 0 until operators.size()) {
                    slots.add(operators.keyAt(i))
                }
            }
            if (slots.isEmpty()) {
                slots.add(0)
                slots.add(1)
            }
            for (slotId in slots) {
                ReflectHelper.invokeMethod(policy, "updateMiuiOperatorConfig", slotId)
            }
        }
    }

    // The compact icon draws into a fixed-width ImageView. Only resize when both the
    // measurement and drawing paths are available on this SystemUI build.
    private fun installFiveGaDrawable(
        module: XposedModule, config: HookConfigStore, cls: Class<*>, handles: MutableList<XposedInterface.HookHandle>
    ) {
        val measure = ReflectHelper.findMethodExactOrR8(cls, "measure") ?: return
        val draw = ReflectHelper.findMethodExactOrR8(cls, "draw", Canvas::class.java)
            ?.takeIf { it.declaringClass == cls } ?: return
        val textField = ReflectHelper.findFieldOrNull(cls, "mMobileType") ?: return
        val paintField = ReflectHelper.findFieldOrNull(cls, "mMobileTypeTextPaint") ?: return
        val heightField = ReflectHelper.findFieldOrNull(cls, "mHeight") ?: return
        val widthField = ReflectHelper.findFieldOrNull(cls, "mWidth") ?: return
        if (heightField.type != Int::class.javaPrimitiveType || widthField.type != Int::class.javaPrimitiveType) return
        val drawHandle = ReflectHelper.hookSafe(module, "${id}_5ga_draw", draw) { chain ->
            val style = config.statusBar.fiveGa
            if (!style.enabled || !config.moduleEnabled) return@hookSafe chain.proceed()
            val drawable = chain.thisObject
            val label = textField.get(drawable) as? String ?: return@hookSafe chain.proceed()
            if (!style.matches(label)) return@hookSafe chain.proceed()
            val paint = paintField.get(drawable) as? Paint ?: return@hookSafe chain.proceed()
            val height = heightField.getInt(drawable)
            style.draw(chain.getArg(0) as Canvas, label, 0f, height.toFloat(), paint)
            null
        } ?: return
        val measureHandle = ReflectHelper.hookAfter(module, "${id}_5ga_measure", measure) { chain, _ ->
            val style = config.statusBar.fiveGa
            if (!style.enabled || !config.moduleEnabled) return@hookAfter
            val drawable = chain.thisObject
            val label = textField.get(drawable) as? String ?: return@hookAfter
            if (!style.matches(label)) return@hookAfter
            val paint = paintField.get(drawable) as? Paint ?: return@hookAfter
            widthField.setInt(drawable, kotlin.math.ceil(style.measure(label, paint)).toInt())
        }
        if (measureHandle == null) {
            runCatching { drawHandle.unhook() }
        } else {
            handles.add(drawHandle)
            handles.add(measureHandle)
        }
    }

    private fun applyToMobileTypeDrawable(
        module: XposedModule,
        ctx: Context,
        drawable: Any,
        sb: StatusBarConfig
    ) {
        var needsMeasure = false
        val textPaint = ReflectHelper.getFieldValue<Paint>(drawable, "mMobileTypeTextPaint")
        val plusPaint = ReflectHelper.getFieldValue<Paint>(drawable, "mMobileTypePlusPaint")
        if (sb.mobileTypeSizeSp >= 1f) {
            val px = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                sb.mobileTypeSizeSp,
                ctx.resources.displayMetrics
            )
            textPaint?.textSize = px
            plusPaint?.textSize = px * 0.85f
            ReflectHelper.setFieldValue(drawable, "mMobileTypeSize", px.toInt())
            needsMeasure = true
        }
        if (StatusBarFontHelper.hasCustomMobileTypeTypography(sb)) {
            StatusBarFontHelper.applyMobileTypeToPaint(module, sb, textPaint)
            StatusBarFontHelper.applyMobileTypeToPaint(module, sb, plusPaint)
            needsMeasure = true
        }
        if (needsMeasure) {
            ReflectHelper.invokeMethod(drawable, "measure")
        }
    }

    private fun applyMobileTypeLayoutAdjustments(
        root: ViewGroup,
        ctx: Context,
        sb: StatusBarConfig
    ) {
        val res = ctx.resources
        val pkg = ctx.packageName

        val smallOffsetPx = if (sb.mobileTypeOffsetYDp != 0f) {
            ReflectHelper.dpToPx(ctx, sb.mobileTypeOffsetYDp).toFloat()
        } else {
            0f
        }
        for (name in SMALL_NATIVE_TYPE_IDS) {
            val vid = HostIds.id(res, pkg, name)
            if (vid != 0) {
                root.findViewById<View>(vid)?.translationY = smallOffsetPx
            }
        }

        val singleOffsetDp = effectiveSingleTypeOffsetYDp(sb)
        val singleOffsetPx = if (singleOffsetDp != 0f) {
            ReflectHelper.dpToPx(ctx, singleOffsetDp).toFloat()
        } else {
            0f
        }
        val singleId = HostIds.id(res, pkg, "mobile_type_single")
        if (singleId != 0) {
            root.findViewById<View>(singleId)?.translationY = singleOffsetPx
        }

        // 1. Reorder mobile_type_single vs mobile_signal_container inside mobile_group (LinearLayout)
        syncMobileTypeSingleOrder(root, ctx, sb.mobileSwapTypeSignal)

        // 2. Reposition native mobile_type inside mobile_signal_container (ConstraintLayout) only when small native type is active
        val effectiveConstraintSwap = sb.mobileSwapTypeSignal && !sb.stackedSignalEnabled && sb.mobileStandaloneType != 1
        if (effectiveConstraintSwap || root.getTag(TAG_CONSTRAINT_SWAPPED) == true) {
            val mobileTypeId = HostIds.id(res, pkg, "mobile_type")
            val mobileSignalId = HostIds.id(res, pkg, "mobile_signal")
            val mobileTypeView = if (mobileTypeId != 0) root.findViewById<View>(mobileTypeId) else null
            val mobileSignalView = if (mobileSignalId != 0) root.findViewById<View>(mobileSignalId) else null
            if (mobileTypeView != null && mobileSignalView != null &&
                mobileTypeView.parent === mobileSignalView.parent
            ) {
                val typeLp = mobileTypeView.layoutParams
                val sigLp = mobileSignalView.layoutParams
                if (typeLp != null && sigLp != null && typeLp.javaClass.simpleName == "LayoutParams" &&
                    typeLp.javaClass.name.contains("ConstraintLayout")
                ) {
                    val unset = -1
                    val parentId = 0
                    if (effectiveConstraintSwap) {
                        ReflectHelper.setFieldValue(sigLp, "endToEnd", unset)
                        ReflectHelper.setFieldValue(sigLp, "endToStart", mobileTypeView.id)
                        ReflectHelper.setFieldValue(sigLp, "startToStart", parentId)
                        ReflectHelper.setFieldValue(typeLp, "endToStart", unset)
                        ReflectHelper.setFieldValue(typeLp, "startToEnd", mobileSignalView.id)
                        ReflectHelper.setFieldValue(typeLp, "endToEnd", parentId)
                        root.setTag(TAG_CONSTRAINT_SWAPPED, true)
                    } else {
                        ReflectHelper.setFieldValue(sigLp, "endToStart", unset)
                        ReflectHelper.setFieldValue(sigLp, "startToStart", unset)
                        ReflectHelper.setFieldValue(sigLp, "endToEnd", parentId)
                        ReflectHelper.setFieldValue(typeLp, "startToEnd", unset)
                        ReflectHelper.setFieldValue(typeLp, "endToEnd", unset)
                        ReflectHelper.setFieldValue(typeLp, "endToStart", mobileSignalView.id)
                        root.setTag(TAG_CONSTRAINT_SWAPPED, false)
                    }
                    mobileSignalView.layoutParams = sigLp
                    mobileTypeView.layoutParams = typeLp
                }
            }
        }
    }

    private fun refreshAllBoundMobileViews(
        module: XposedModule,
        sb: StatusBarConfig,
        refreshPolicy: Boolean,
        trueFlow: Any?
    ) {
        if (refreshPolicy) {
            mainHandler.post {
                val obs = iconObserverRef?.get()
                if (obs != null) {
                    if (sb.mobileDisableGlobalRoam && trueFlow != null) {
                        ReflectHelper.setFieldValue(obs, "roamSettingBlock", trueFlow)
                    } else if (!sb.mobileDisableGlobalRoam && origRoamFlow != null) {
                        ReflectHelper.setFieldValue(obs, "roamSettingBlock", origRoamFlow)
                    }
                }
                triggerOperatorPolicyRefresh()
            }
        }

        for ((key, ref) in boundRoots.entries) {
            val root = ref.get()
            if (root == null) {
                boundRoots.remove(key)
                continue
            }
            root.post {
                val ctx = root.context
                // Makes the icon container ask for every icon again.
                val hides = sb.mobileHideOnWifi || MobileSignalRule.byCard(sb)
                if (root.getTag(TAG_HIDES_SIGNAL) == true || hides) {
                    root.setTag(TAG_HIDES_SIGNAL, hides)
                    root.requestLayout()
                    (root.parent as? View)?.requestLayout()
                }
                val image = tagManagedMobileViews(root)
                val singleId = HostIds.id(ctx.resources, ctx.packageName, "mobile_type_single")
                val singleTv = if (singleId != 0) root.findViewById<TextView>(singleId) else null
                if (singleTv != null) {
                    applySingleTypeViewStyle(module, singleTv, sb)
                }
                val drawable = (root.getTag(TAG_TYPE_DRAWABLE) as? WeakReference<*>)?.get()
                    ?: image?.drawable?.takeIf { it.javaClass.simpleName == "MobileTypeDrawable" }
                if (drawable != null) {
                    applyToMobileTypeDrawable(module, ctx, drawable, sb)
                    if (refreshPolicy && image != null) {
                        val label = ReflectHelper.getFieldValue<String>(drawable, "mMobileType").orEmpty()
                        if (FiveGaStyle.isAdvanced(label)) {
                            // Also restore the stock measured width when the switch is turned off.
                            ReflectHelper.invokeMethod(drawable, "measure")
                            mobileBinder?.let {
                                ReflectHelper.invokeStaticMethod(it, "updateMobileTypeLayoutParams", drawable, label, image)
                            }
                        }
                    }
                }
                applyMobileTypeLayoutAdjustments(root, ctx, sb)
                syncMobileViewsVisibility(root, sb)
            }
        }
    }

    companion object {
        /** For icons that show several cards at once: another card for data may change which of them are left. */
        internal val onDataSimChanged = CopyOnWriteArrayList<() -> Unit>()

        internal const val TAG_SYSTEM_WANTED_VISIBLE = 0x7A020101
        private const val TAG_TYPE_DRAWABLE = 0x7A020102
        private const val TAG_MOBILE_MODIFIED = 0x7A020103
        internal const val TAG_NATIVE_SMALL_TYPE_VIEW = 0x7A020104
        internal const val TAG_VIEW_OWNER_ROOT = 0x7A020105
        internal const val TAG_IS_SECONDARY_SIM_ROOT = 0x7A020106
        internal const val TAG_STACKED_DISCONNECTED_HIDE = 0x7A020107
        internal const val TAG_INTERNAL_VIS_GUARD = 0x7A020108
        private const val TAG_ORIG_SINGLE_TEXT_SIZE_PX = 0x7A020109
        private const val TAG_CONSTRAINT_SWAPPED = 0x7A02010A
        private const val TAG_HIDES_SIGNAL = 0x7A02010B
        private const val TAG_ORIG_SINGLE_FONT = 0x7A02010C
        private const val DATA_SIM_CHANGED = "android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED"

        private class NativeFont(val typeface: Typeface?, val variation: String?)

        internal val SMALL_NATIVE_TYPE_IDS = listOf(
            "mobile_type",
            "mobile_type_image",
            "mobile_special_5G"
        )

        private val AFFILIATE_CHILD_IDS = listOf(
            "mobile_left_mobile_inout",
            "mobile_roaming",
            "mobile_small_roam",
            "mobile_volte",
            "mobile_volte_no_service",
            "mobile_vowifi",
            "mobile_speech_hd"
        )

        internal fun resolveEntryName(view: View): String {
            val id = view.id
            if (id == View.NO_ID || id == 0) return ""
            return runCatching { view.resources.getResourceEntryName(id) }.getOrDefault("")
        }

        private fun resolveCollectorTargetView(collector: Any): View? {
            ReflectHelper.getFieldValue<View>(collector, "\$satellite")?.let { return it }
            for (f in collector.javaClass.declaredFields) {
                if (View::class.java.isAssignableFrom(f.type)) {
                    f.isAccessible = true
                    (runCatching { f.get(collector) }.getOrNull() as? View)?.let { return it }
                }
            }
            return null
        }

        private fun parseEmittedVisibility(emitted: Any?): Pair<Boolean, Boolean> {
            if (emitted is Boolean) {
                return true to emitted
            }
            if (emitted != null && emitted.javaClass.name == "kotlin.Pair") {
                val gate = (ReflectHelper.invokeMethod(emitted, "getFirst") as? Boolean) ?: false
                val vis = (ReflectHelper.invokeMethod(emitted, "getSecond") as? Boolean) ?: false
                return gate to vis
            }
            return false to false
        }

        internal fun tagManagedMobileViews(root: ViewGroup): ImageView? {
            val res = root.context.resources
            val pkg = root.context.packageName
            val ownerRef = WeakReference(root)
            var typeImage: ImageView? = null
            for (name in SMALL_NATIVE_TYPE_IDS) {
                val vid = HostIds.id(res, pkg, name)
                if (vid != 0) {
                    root.findViewById<View>(vid)?.let { v ->
                        v.setTag(TAG_NATIVE_SMALL_TYPE_VIEW, true)
                        v.setTag(TAG_VIEW_OWNER_ROOT, ownerRef)
                        if (name == "mobile_type") typeImage = v as? ImageView
                    }
                }
            }
            val singleId = HostIds.id(res, pkg, "mobile_type_single")
            if (singleId != 0) {
                root.findViewById<TextView>(singleId)?.let { tv ->
                    tv.setTag(TAG_VIEW_OWNER_ROOT, ownerRef)
                    if (tv.getTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX) == null && tv.textSize > 0f) {
                        tv.setTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX, tv.textSize)
                    }
                }
            }
            for (name in AFFILIATE_CHILD_IDS) {
                val vid = HostIds.id(res, pkg, name)
                if (vid != 0) {
                    root.findViewById<View>(vid)?.setTag(TAG_VIEW_OWNER_ROOT, ownerRef)
                }
            }
            return typeImage
        }

        internal fun shouldHideAllMobileTypeNow(ctx: Context, sb: StatusBarConfig): Boolean {
            if (sb.mobileHideType) return true
            val hideOnWifi = sb.mobileHideTypeOnWifi || (sb.stackedSignalEnabled && sb.stackedSignalHideOnWifi)
            return hideOnWifi && StatusBarWifiStateTracker.isWifiConnected(ctx)
        }

        internal fun shouldSuppressSmallNativeType(
            ctx: Context,
            sb: StatusBarConfig,
            ownerRoot: ViewGroup? = null
        ): Boolean {
            if (shouldHideAllMobileTypeNow(ctx, sb)) return true
            if (sb.stackedSignalEnabled) return true
            if (sb.mobileStandaloneType == 1) return true
            if (ownerRoot != null && sb.mobileStandaloneType == 0) {
                val singleId = HostIds.id(ctx.resources, ctx.packageName, "mobile_type_single")
                val singleView = if (singleId != 0) ownerRoot.findViewById<View>(singleId) else null
                if (singleView != null &&
                    (singleView.visibility == View.VISIBLE || singleView.getTag(TAG_SYSTEM_WANTED_VISIBLE) == true)
                ) {
                    return true
                }
            }
            return false
        }

        internal fun shouldSuppressSingleNativeType(
            ctx: Context,
            sb: StatusBarConfig,
            ownerRoot: ViewGroup? = null
        ): Boolean {
            if (shouldHideAllMobileTypeNow(ctx, sb)) return true
            if (sb.stackedSignalEnabled && !sb.stackedSignalShowLargeType) return true
            if (!sb.stackedSignalEnabled && sb.mobileStandaloneType == 2) return true
            if (sb.stackedSignalEnabled && ownerRoot?.getTag(TAG_IS_SECONDARY_SIM_ROOT) == true) return true
            if (sb.stackedSignalEnabled && sb.stackedSignalShowLargeType &&
                ownerRoot?.getTag(TAG_STACKED_DISCONNECTED_HIDE) == true
            ) {
                return true
            }
            return false
        }

        internal fun shouldSuppressAffiliateChildView(view: View, sb: StatusBarConfig): Boolean {
            val ownerRoot = (view.getTag(TAG_VIEW_OWNER_ROOT) as? WeakReference<*>)?.get() as? ViewGroup
            return when (resolveEntryName(view)) {
                "mobile_type", "mobile_type_image", "mobile_special_5G" ->
                    shouldSuppressSmallNativeType(view.context, sb, ownerRoot)
                "mobile_type_single" ->
                    shouldSuppressSingleNativeType(view.context, sb, ownerRoot)
                "mobile_left_mobile_inout" -> sb.mobileHideActivity
                "mobile_roaming" -> sb.mobileHideRoam || sb.mobileDisableGlobalRoam
                "mobile_small_roam" -> sb.mobileHideSmallRoam || sb.mobileDisableGlobalRoam
                "mobile_volte" -> sb.mobileHideVolte
                "mobile_volte_no_service" -> sb.mobileHideVolteNoService
                "mobile_vowifi" -> sb.mobileHideVowifi
                "mobile_speech_hd" -> sb.mobileHideHd
                else -> false
            }
        }

        /**
         * Keeps a child hidden that MIUI's MobileSignalAnimatorContainer wants to show.
         *
         * The container keeps no visibility state of its own: `setChildVisible(child, false)` on a child
         * that is already GONE only cancels its animator and logs "disappearAnimator ... gone". So once
         * the child is hidden, the call is dropped instead of being repeated on every signal update.
         */
        internal fun suppressContainerChild(chain: XposedInterface.Chain, child: View): Any? {
            if (child.visibility == View.GONE) return null
            setViewVisibilityInternal(child, View.GONE)
            return chain.proceed(arrayOf<Any?>(child, false))
        }

        internal fun setViewVisibilityInternal(view: View, visibility: Int) {
            view.setTag(TAG_INTERNAL_VIS_GUARD, true)
            try {
                if (view.visibility != visibility) {
                    view.visibility = visibility
                }
            } finally {
                view.setTag(TAG_INTERNAL_VIS_GUARD, false)
            }
        }

        internal fun setMobileGroupChildVisibleInternal(child: View, visible: Boolean) {
            child.setTag(TAG_INTERNAL_VIS_GUARD, true)
            try {
                val parent = child.parent as? ViewGroup
                val isAnimContainer = parent != null &&
                    parent.javaClass.simpleName.contains("MobileSignalAnimatorContainer")
                if (!visible) {
                    // As in suppressContainerChild.
                    if (child.visibility == View.GONE) return
                    child.visibility = View.GONE
                    if (isAnimContainer) {
                        ReflectHelper.invokeMethod(parent, "setChildVisible", child, false)
                    }
                } else {
                    if (isAnimContainer) {
                        ReflectHelper.invokeMethod(parent, "setChildVisible", child, true)
                    } else {
                        child.alpha = 1f
                        child.scaleX = 1f
                        child.scaleY = 1f
                        if (child.visibility != View.VISIBLE) {
                            child.visibility = View.VISIBLE
                        }
                    }
                }
            } finally {
                child.setTag(TAG_INTERNAL_VIS_GUARD, false)
            }
        }

        internal fun hideSmallNativeTypeViews(root: ViewGroup) {
            val res = root.context.resources
            val pkg = root.context.packageName
            for (name in SMALL_NATIVE_TYPE_IDS) {
                val vid = HostIds.id(res, pkg, name)
                if (vid != 0) {
                    root.findViewById<View>(vid)?.let { v ->
                        setViewVisibilityInternal(v, View.GONE)
                    }
                }
            }
        }

        internal fun effectiveSingleTypeOffsetYDp(sb: StatusBarConfig): Float {
            return if (sb.stackedSignalEnabled && sb.stackedSignalShowLargeType) {
                sb.mobileTypeOffsetYDp + sb.stackedSignalLargeTypeOffsetY
            } else {
                sb.mobileTypeOffsetYDp
            }
        }

        internal fun applySingleTypeViewStyle(
            module: XposedModule,
            tv: TextView,
            sb: StatusBarConfig
        ) {
            if (tv.getTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX) == null && tv.textSize > 0f) {
                tv.setTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX, tv.textSize)
            }
            if (sb.mobileTypeSizeSp >= 1f) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sb.mobileTypeSizeSp)
            } else {
                val origPx = (tv.getTag(TAG_ORIG_SINGLE_TEXT_SIZE_PX) as? Float) ?: 0f
                if (origPx > 0f) {
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, origPx)
                }
            }

            val effectiveFontCfg = if (sb.stackedSignalEnabled &&
                sb.stackedSignalShowLargeType &&
                sb.mobileTypeFontMode == MobileTypeFontStyle.DEFAULT.code
            ) {
                val condensedCode = if (sb.stackedSignalCondensedFont == 1) {
                    MobileTypeFontStyle.ROBOTO_FLEX.code
                } else {
                    MobileTypeFontStyle.MI_SANS_CONDENSED.code
                }
                sb.copy(mobileTypeFontMode = condensedCode)
            } else {
                sb
            }
            if (StatusBarFontHelper.hasCustomMobileTypeTypography(effectiveFontCfg)) {
                if (tv.getTag(TAG_ORIG_SINGLE_FONT) == null) {
                    tv.setTag(TAG_ORIG_SINGLE_FONT, NativeFont(tv.typeface, tv.fontVariationSettings))
                }
                StatusBarFontHelper.applyMobileTypeToTextView(module, effectiveFontCfg, tv)
            } else {
                (tv.getTag(TAG_ORIG_SINGLE_FONT) as? NativeFont)?.let { font ->
                    tv.setTag(TAG_ORIG_SINGLE_FONT, null)
                    // In this order, as the variation makes a typeface of its own.
                    tv.fontVariationSettings = font.variation
                    tv.typeface = font.typeface
                }
                tv.textScaleX = 1.0f
            }

            val offsetDp = effectiveSingleTypeOffsetYDp(sb)
            tv.applyFiveGa(sb.fiveGa)
            tv.translationY = if (offsetDp != 0f) {
                ReflectHelper.dpToPx(tv.context, offsetDp).toFloat()
            } else {
                0f
            }
        }

        internal fun syncMobileTypeSingleOrder(
            root: ViewGroup,
            ctx: Context,
            swapTypeSignal: Boolean
        ) {
            val res = ctx.resources
            val pkg = ctx.packageName
            val mobileGroupId = HostIds.id(res, pkg, "mobile_group")
            val group = (if (mobileGroupId != 0) root.findViewById<ViewGroup>(mobileGroupId) else null) ?: root
            val singleId = HostIds.id(res, pkg, "mobile_type_single")
            val sigContainerId = HostIds.id(res, pkg, "mobile_signal_container")
            val singleView = if (singleId != 0) group.findViewById<View>(singleId) else null
            val sigContainer = if (sigContainerId != 0) group.findViewById<View>(sigContainerId) else null
            if (singleView != null && sigContainer != null &&
                singleView.parent === group && sigContainer.parent === group
            ) {
                val idxType = group.indexOfChild(singleView)
                val idxSig = group.indexOfChild(sigContainer)
                if (swapTypeSignal && idxType >= 0 && idxSig >= 0 && idxType < idxSig) {
                    group.removeView(singleView)
                    val newSigIdx = group.indexOfChild(sigContainer)
                    group.addView(singleView, (newSigIdx + 1).coerceAtMost(group.childCount))
                } else if (!swapTypeSignal && idxType >= 0 && idxSig >= 0 && idxType > idxSig) {
                    group.removeView(singleView)
                    val newSigIdx = group.indexOfChild(sigContainer)
                    group.addView(singleView, newSigIdx.coerceAtLeast(0))
                }
                (singleView.layoutParams as? ViewGroup.MarginLayoutParams)?.let { mlp ->
                    val gapPx = ReflectHelper.dpToPx(ctx, 2f)
                    val targetStart = if (swapTypeSignal) gapPx else 0
                    val targetEnd = if (swapTypeSignal) 0 else gapPx
                    if (mlp.marginStart != targetStart || mlp.marginEnd != targetEnd) {
                        mlp.marginStart = targetStart
                        mlp.marginEnd = targetEnd
                        singleView.layoutParams = mlp
                    }
                }
            }
        }

        internal fun syncMobileViewsVisibility(root: ViewGroup, sb: StatusBarConfig) {
            val ctx = root.context
            val res = ctx.resources
            val pkg = ctx.packageName

            val singleId = HostIds.id(res, pkg, "mobile_type_single")
            val singleView = if (singleId != 0) root.findViewById<View>(singleId) else null
            val singleHasText = (singleView as? TextView)?.text?.isNotBlank() == true

            // 1. Standalone / large type view (mobile_type_single)
            var singleNowActive = false
            if (singleView != null) {
                if (shouldSuppressSingleNativeType(ctx, sb, root)) {
                    setMobileGroupChildVisibleInternal(singleView, false)
                } else if ((sb.stackedSignalEnabled && sb.stackedSignalShowLargeType) ||
                    (!sb.stackedSignalEnabled && sb.mobileStandaloneType == 1)
                ) {
                    if (singleHasText) {
                        singleNowActive = true
                        hideSmallNativeTypeViews(root)
                        setMobileGroupChildVisibleInternal(singleView, true)
                    } else {
                        setMobileGroupChildVisibleInternal(singleView, false)
                    }
                } else {
                    // System default (!stackedSignalEnabled && mobileStandaloneType == 0)
                    if (singleView.getTag(TAG_SYSTEM_WANTED_VISIBLE) == true && singleHasText) {
                        singleNowActive = true
                        hideSmallNativeTypeViews(root)
                        setMobileGroupChildVisibleInternal(singleView, true)
                    } else if (singleView.visibility == View.VISIBLE && singleHasText) {
                        singleNowActive = true
                    }
                }
            }

            // 2. Small / overlay type views (mobile_type, mobile_type_image, mobile_special_5G)
            val suppressSmall = singleNowActive || shouldSuppressSmallNativeType(ctx, sb, root)
            for (name in SMALL_NATIVE_TYPE_IDS) {
                val vid = HostIds.id(res, pkg, name)
                if (vid == 0) continue
                val view = root.findViewById<View>(vid) ?: continue
                if (suppressSmall) {
                    setViewVisibilityInternal(view, View.GONE)
                } else if (view.getTag(TAG_SYSTEM_WANTED_VISIBLE) == true) {
                    setViewVisibilityInternal(view, View.VISIBLE)
                }
            }

            // 3. Affiliate views (activity arrows, roam, VoLTE, VoWiFi, HD)
            for (name in AFFILIATE_CHILD_IDS) {
                val vid = HostIds.id(res, pkg, name)
                if (vid == 0) continue
                val view = root.findViewById<View>(vid) ?: continue
                if (shouldSuppressAffiliateChildView(view, sb)) {
                    if (view.getTag(TAG_SYSTEM_WANTED_VISIBLE) == null) {
                        view.setTag(TAG_SYSTEM_WANTED_VISIBLE, view.isVisible)
                    }
                    setMobileGroupChildVisibleInternal(view, false)
                } else if (view.getTag(TAG_SYSTEM_WANTED_VISIBLE) == true) {
                    setMobileGroupChildVisibleInternal(view, true)
                }
            }
        }
    }
}
