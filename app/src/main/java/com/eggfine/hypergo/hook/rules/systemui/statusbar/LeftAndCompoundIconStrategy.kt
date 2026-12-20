package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * Module 1.4b:
 * - Left Container (`LeftContainer`): displays selected status icons on the left side of the status bar
 *   (between clock and notification icons) by registering a dedicated HyperOS 4 `MiuiLightDarkIconManager`
 *   backed by a `MiuiStatusIconContainer` via `TintedIconManager$Factory.createMiuiIconManager(...)` and
 *   `StatusBarIconControllerImpl.addIconGroup(...)`.
 *   Never steals child views from the right-side `DarkIconManager.mGroup`, eliminating `getViewIndex` /
 *   `getChildAt` index-shift crashes (`IndexOutOfBoundsException` / `ClassCastException`).
 * - Compound Icon (`CompoundIcon`): merges `zen`, `volume`, `alarm_clock`, `location` into a single
 *   priority-resolved slot via `StatusBarIconControllerImpl.setIconVisibility` with full live restoration.
 */
class LeftAndCompoundIconStrategy : HookStrategy {
    override val id: String = "statusbar_left_and_compound"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val compoundStates = ConcurrentHashMap<String, Boolean>()
    private val inCompoundSync = ThreadLocal.withInitial { false }

    @Volatile
    private var tintedFactoryRef: WeakReference<Any>? = null

    @Volatile
    private var iconCtrlRef: WeakReference<Any>? = null

    @Volatile
    private var statusBarViewRef: WeakReference<ViewGroup>? = null

    @Volatile
    private var leftHostRef: WeakReference<ViewGroup>? = null

    @Volatile
    private var leftIconMgrRef: WeakReference<Any>? = null

    @Volatile
    private var homeClockRef: WeakReference<View>? = null

    @Volatile
    private var keyguardCtrlRef: WeakReference<Any>? = null

    @Volatile
    private var sbStateCtrlRef: WeakReference<Any>? = null

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Capture TintedIconManager$Factory (6-arg <init> verified on HyperOS 4.0.6.0)
        val tintedFactoryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.TintedIconManager\$Factory"
        )
        if (tintedFactoryCls != null) {
            ReflectHelper.findConstructors(tintedFactoryCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_tinted_factory_$idx", ctor) { chain, _ ->
                    val factory = chain.thisObject ?: return@hookAfter
                    tintedFactoryRef = WeakReference(factory)
                    mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                }?.let { handles.add(it) }
            }
        }

        // 2. Capture StatusBarIconControllerImpl, arbitrate CompoundIcon, and filter Left/Right IconGroups cleanly
        val iconCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl",
            module
        )
        if (iconCtrlCls != null) {
            ReflectHelper.findConstructors(iconCtrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_init_$idx", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    iconCtrlRef = WeakReference(ctrl)
                    mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                }?.let { handles.add(it) }
            }

            // Filter blocked state after native refreshIconGroup(IconManager) runs:
            // - On our leftIconMgr: ONLY allow effectiveLeftSlots
            // - On right-side HOME IconManager: block effectiveLeftSlots while leftIconMgr is active
            ReflectHelper.findMethodByNameOrR8(iconCtrlCls, "refreshIconGroup", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_refresh_group_filter", m) { chain, _ ->
                    val mgr = chain.getArg(0) ?: return@hookAfter
                    val leftMgr = leftIconMgrRef?.get() ?: return@hookAfter
                    val allowedLeft = getEffectiveLeftSlots(config.statusBar)
                    val group = ReflectHelper.getFieldValue<ViewGroup>(mgr, "mGroup") ?: return@hookAfter

                    if (mgr === leftMgr) {
                        for (i in 0 until group.childCount) {
                            val child = group.getChildAt(i) ?: continue
                            val slot = ReflectHelper.invokeMethod(child, "getSlot") as? String ?: continue
                            ReflectHelper.invokeMethod(child, "setBlocked", !allowedLeft.contains(slot))
                        }
                    } else {
                        val loc = ReflectHelper.getFieldValue<Any>(mgr, "mLocation")?.toString() ?: ""
                        if (loc == "HOME" && allowedLeft.isNotEmpty()) {
                            for (i in 0 until group.childCount) {
                                val child = group.getChildAt(i) ?: continue
                                val slot = ReflectHelper.invokeMethod(child, "getSlot") as? String ?: continue
                                if (allowedLeft.contains(slot)) {
                                    ReflectHelper.invokeMethod(child, "setBlocked", true)
                                }
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }

            // Part B: Compound Icon Priority Arbitration (PRIORITY_LOWEST so IconTuner runs first)
            ReflectHelper.findMethodExactOrR8(
                iconCtrlCls,
                "setIconVisibility",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(
                    module,
                    "${id}_compound_arbitrate",
                    m,
                    XposedInterface.PRIORITY_LOWEST
                ) { chain ->
                    val ctrl = chain.thisObject
                    if (ctrl != null) {
                        iconCtrlRef = WeakReference(ctrl)
                    }
                    if (inCompoundSync.get() == true) {
                        return@hookSafe chain.proceed()
                    }
                    val slot = chain.getArg(0) as? String ?: return@hookSafe chain.proceed()
                    val requestedVisible = (chain.getArg(1) as? Boolean) ?: return@hookSafe chain.proceed()

                    val sb = config.statusBar
                    val trackedSlots = sb.compoundIconPriority.ifEmpty { StatusBarCatalog.defaultCompoundPriority }
                    if (trackedSlots.contains(slot) || StatusBarCatalog.defaultCompoundPriority.contains(slot)) {
                        compoundStates[slot] = requestedVisible
                    }

                    if (!sb.compoundIconEnabled || !sb.compoundIconPriority.contains(slot)) {
                        return@hookSafe chain.proceed()
                    }

                    val priority = sb.compoundIconPriority
                    seedMissingCompoundStatesFromController(ctrl, priority)
                    val winner = priority.firstOrNull { compoundStates[it] == true }

                    inCompoundSync.set(true)
                    try {
                        for (other in priority) {
                            if (other != slot) {
                                val shouldShowOther = (other == winner)
                                ReflectHelper.invokeMethod(ctrl, "setIconVisibility", other, shouldShowOther)
                            }
                        }
                        val shouldShowCurrent = (slot == winner)
                        return@hookSafe chain.proceed(arrayOf<Any?>(slot, shouldShowCurrent))
                    } finally {
                        inCompoundSync.set(false)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. Guard newly added icons on MiuiLightDarkIconManager (leftMgr) and DarkIconManager (right HOME mgr)
        val lightDarkMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiLightDarkIconManager"
        )
        if (lightDarkMgrCls != null) {
            ReflectHelper.findMethodByNameOrR8(lightDarkMgrCls, "onIconAdded", 4)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_left_mgr_icon_added", m) { chain ->
                    if (chain.thisObject === leftIconMgrRef?.get()) {
                        val slot = chain.getArg(1) as? String
                        if (slot != null) {
                            val allowed = getEffectiveLeftSlots(config.statusBar).contains(slot)
                            val args = chain.args.toTypedArray()
                            args[2] = !allowed
                            return@hookSafe chain.proceed(args)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        val darkMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.DarkIconManager"
        )
        if (darkMgrCls != null) {
            ReflectHelper.findMethodByNameOrR8(darkMgrCls, "onIconAdded", 4)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_right_mgr_icon_added", m) { chain ->
                    if (leftIconMgrRef?.get() != null) {
                        val loc = ReflectHelper.getFieldValue<Any>(chain.thisObject, "mLocation")?.toString() ?: ""
                        val slot = chain.getArg(1) as? String
                        if (loc == "HOME" && slot != null && getEffectiveLeftSlots(config.statusBar).contains(slot)) {
                            val args = chain.args.toTypedArray()
                            args[2] = true
                            return@hookSafe chain.proceed(args)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4. Hook HomeStatusBarViewBinderImpl.bind & HomeStatusBarViewBinderInjector.onUnbind & MiuiPhoneStatusBarView
        val homeBinderCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderImpl"
        )
        if (homeBinderCls != null) {
            ReflectHelper.findMethodByNameOrR8(homeBinderCls, "bind", 4)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_left_home_bind", m) { chain, _ ->
                    val injector = ReflectHelper.getFieldValue<Any>(chain.thisObject, "mInjector")
                    val statusBarView = (chain.getArg(0) as? ViewGroup)
                        ?: ReflectHelper.getFieldValue<ViewGroup>(injector, "mStatusBar")
                        ?: return@hookAfter
                    statusBarViewRef = WeakReference(statusBarView)
                    ReflectHelper.getFieldValue<Any>(injector, "keyguardStateController")?.let {
                        keyguardCtrlRef = WeakReference(it)
                    }
                    ReflectHelper.getFieldValue<View>(injector, "mClockView")?.let {
                        homeClockRef = WeakReference(it)
                    }
                    mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                }?.let { handles.add(it) }
            }
        }

        val homeInjectorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderInjector"
        )
        if (homeInjectorCls != null && homeInjectorCls.declaredMethods.any { it.name == "onUnbind" && it.parameterCount == 0 }) {
            ReflectHelper.findMethodExactOrR8(homeInjectorCls, "onUnbind")?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_left_home_unbind", m) {
                    detachLeftIconManager()
                }?.let { handles.add(it) }
            }
        }

        val phoneSbCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView"
        )
        if (phoneSbCls != null) {
            if (phoneSbCls.declaredMethods.any { it.name == "onFinishInflate" && it.parameterCount == 0 }) {
                ReflectHelper.findMethodExactOrR8(phoneSbCls, "onFinishInflate")?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_left_phone_inflate", m) { chain, _ ->
                        val sbView = chain.thisObject as? ViewGroup ?: return@hookAfter
                        statusBarViewRef = WeakReference(sbView)
                        mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                    }?.let { handles.add(it) }
                }
            }
            if (phoneSbCls.declaredMethods.any { it.name == "setDarkIconManager" && it.parameterCount == 1 }) {
                ReflectHelper.findMethodByNameOrR8(phoneSbCls, "setDarkIconManager", 1)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_left_set_dark_mgr", m) { chain, _ ->
                        val sbView = chain.thisObject as? ViewGroup ?: return@hookAfter
                        statusBarViewRef = WeakReference(sbView)
                        mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 5. Sync left icon tint dynamically with the adjacent home status bar MiuiClock
        val miuiClockCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiClock"
        )
        if (miuiClockCls != null) {
            ReflectHelper.findMethodByNameOrR8(miuiClockCls, "updateLightDarkTint", 6)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_left_tint_sync", m) { chain, _ ->
                    val clockView = chain.thisObject as? View ?: return@hookAfter
                    val mode = ReflectHelper.getFieldValue<Int>(clockView, "mClockMode") ?: -1
                    if (mode != 0) return@hookAfter
                    val trackedClock = homeClockRef?.get()
                    if (trackedClock != null && clockView !== trackedClock) return@hookAfter
                    syncLeftManagerTintFromClock(clockView)
                }?.let { handles.add(it) }
            }
        }

        // 6. Re-evaluate unlocked-only Left Container when keyguard / statusBarState transitions
        val sbStateCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.StatusBarStateControllerImpl"
        )
        if (sbStateCtrlCls != null) {
            ReflectHelper.findConstructors(sbStateCtrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_sb_state_init_$idx", ctor) { chain, _ ->
                    val inst = chain.thisObject ?: return@hookAfter
                    sbStateCtrlRef = WeakReference(inst)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(sbStateCtrlCls, "setState", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_sb_state_sync", m) { chain, _ ->
                    chain.thisObject?.let { sbStateCtrlRef = WeakReference(it) }
                    if (config.statusBar.leftContainerEnabled && config.statusBar.leftContainerUnlockedOnly) {
                        mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 7. Live preference updates for both Left Container and Compound Icon
        config.addOnChangeListener { sb ->
            mainHandler.post {
                syncLeftContainerState(classLoader, sb)
                reconcileCompoundIcons(sb)
            }
        }

        return handles
    }

    private fun getEffectiveLeftSlots(sb: StatusBarConfig): Set<String> {
        if (!sb.leftContainerEnabled) return emptySet()
        if (sb.leftContainerUnlockedOnly && isKeyguardShowing()) return emptySet()
        if (sb.leftContainerSlots.isEmpty()) return emptySet()
        return sb.leftContainerSlots - sb.leftContainerBlockSlots
    }

    private fun syncLeftContainerState(classLoader: ClassLoader, sb: StatusBarConfig) {
        val ctrl = iconCtrlRef?.get()
        if (!sb.leftContainerEnabled) {
            val wasActive = leftIconMgrRef?.get() != null || leftHostRef?.get()?.visibility == View.VISIBLE
            leftHostRef?.get()?.visibility = View.GONE
            detachLeftIconManager()
            if (wasActive) {
                refreshHomeAndLeftGroups(ctrl)
            }
            return
        }

        val sbView = statusBarViewRef?.get() ?: return
        val host = ensureLeftIconHost(classLoader, sbView) ?: return
        val allowedLeft = getEffectiveLeftSlots(sb)

        var leftMgr = leftIconMgrRef?.get()
        if (leftMgr == null) {
            val factory = tintedFactoryRef?.get()
            val homeLocation = resolveHomeStatusBarLocation(classLoader)
            if (factory != null && ctrl != null && homeLocation != null) {
                leftMgr = ReflectHelper.invokeMethod(
                    factory,
                    "createMiuiIconManager",
                    host,
                    homeLocation,
                    true,
                    Color.WHITE
                )
                if (leftMgr != null) {
                    populateLeftManagerBlockList(ctrl, leftMgr, allowedLeft)
                    leftIconMgrRef = WeakReference(leftMgr)
                    ReflectHelper.invokeMethod(ctrl, "addIconGroup", leftMgr)
                    homeClockRef?.get()?.let { syncLeftManagerTintFromClock(it) }
                }
            }
        } else if (ctrl != null) {
            populateLeftManagerBlockList(ctrl, leftMgr, allowedLeft)
        }

        host.visibility = if (allowedLeft.isEmpty()) View.GONE else View.VISIBLE
        refreshHomeAndLeftGroups(ctrl)
    }

    @Suppress("UNCHECKED_CAST")
    private fun populateLeftManagerBlockList(ctrl: Any, leftMgr: Any, allowedLeft: Set<String>) {
        val mBlockList = ReflectHelper.getFieldValue<MutableList<String>>(leftMgr, "mBlockList") ?: return
        val allKnown = LinkedHashSet<String>()
        StatusBarCatalog.allIconSlots.forEach { allKnown.add(it.slot) }
        val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList")
        val slots = ReflectHelper.getFieldValue<Iterable<*>>(iconListObj, "mSlots")
        slots?.forEach { s ->
            ReflectHelper.getFieldValue<String>(s, "mName")?.let { allKnown.add(it) }
        }
        mBlockList.clear()
        for (slot in allKnown) {
            if (!allowedLeft.contains(slot)) {
                mBlockList.add(slot)
            }
        }
    }

    private fun refreshHomeAndLeftGroups(ctrl: Any?) {
        if (ctrl == null) return
        val groups = ReflectHelper.getFieldValue<Iterable<*>>(ctrl, "mIconGroups") ?: return
        for (mgr in groups) {
            if (mgr == null) continue
            val loc = ReflectHelper.getFieldValue<Any>(mgr, "mLocation")?.toString() ?: ""
            if (mgr === leftIconMgrRef?.get() || loc == "HOME") {
                ReflectHelper.invokeMethod(ctrl, "refreshIconGroup", mgr)
            }
        }
    }

    private fun detachLeftIconManager() {
        val leftMgr = leftIconMgrRef?.get()
        leftIconMgrRef = null
        if (leftMgr != null) {
            val ctrl = iconCtrlRef?.get()
            if (ctrl != null) {
                runCatching { ReflectHelper.invokeMethod(ctrl, "removeIconGroup", leftMgr) }
            }
        }
        leftHostRef?.get()?.removeAllViews()
    }

    private fun ensureLeftIconHost(classLoader: ClassLoader, statusBarView: ViewGroup): ViewGroup? {
        val existing = statusBarView.findViewWithTag<ViewGroup>(LEFT_HOST_TAG)
        if (existing != null) {
            leftHostRef = WeakReference(existing)
            return existing
        }

        val leftContainer = ReflectHelper.getFieldValue<View>(statusBarView, "mStatusBarLeftContainer") as? ViewGroup
            ?: return null
        val notifArea = ReflectHelper.getFieldValue<View>(statusBarView, "mNotificationIconArea")
            ?: ReflectHelper.getFieldValue<View>(statusBarView, "mFullscreenStatusBarNotificationIconArea")
            ?: ReflectHelper.getFieldValue<View>(statusBarView, "mDripStatusBarNotificationIconArea")

        val ctx = statusBarView.context
        val host: ViewGroup = createMiuiStatusIconContainerOrFallback(classLoader, ctx).apply {
            tag = LEFT_HOST_TAG
            if (this is LinearLayout) {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val padH = ReflectHelper.dpToPx(ctx, 2f)
            setPaddingRelative(padH, 0, padH, 0)
        }

        val insertIdx = when {
            notifArea != null && notifArea.parent === leftContainer ->
                leftContainer.indexOfChild(notifArea).coerceAtLeast(0)
            leftContainer.childCount >= 1 -> 1
            else -> 0
        }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        return runCatching {
            leftContainer.addView(host, insertIdx, lp)
            leftHostRef = WeakReference(host)
            host
        }.getOrNull()
    }

    private fun createMiuiStatusIconContainerOrFallback(classLoader: ClassLoader, ctx: Context): ViewGroup {
        val sicCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiStatusIconContainer"
        )
        if (sicCls != null) {
            runCatching {
                val ctor = sicCls.getDeclaredConstructor(Context::class.java)
                ctor.isAccessible = true
                return ctor.newInstance(ctx) as ViewGroup
            }
        }
        return LinearLayout(ctx)
    }

    private fun resolveHomeStatusBarLocation(classLoader: ClassLoader): Any? {
        val locCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.StatusBarLocation"
        ) ?: return null
        return locCls.enumConstants?.firstOrNull { it.toString() == "HOME" }
    }

    private fun syncLeftManagerTintFromClock(clockView: View) {
        val leftMgr = leftIconMgrRef?.get() ?: return
        val color = ReflectHelper.getFieldValue<Int>(clockView, "mNonAdaptedColor")
            ?.takeIf { Color.alpha(it) >= 0x40 }
            ?: (clockView as? android.widget.TextView)?.currentTextColor
            ?: Color.WHITE
        val useTint = ReflectHelper.getFieldValue<Boolean>(clockView, "mUseTint") ?: false
        val lum = Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114
        val isLight = lum > 128_000
        ReflectHelper.invokeMethod(leftMgr, "setLight", color, isLight, useTint)
    }

    private fun seedMissingCompoundStatesFromController(ctrl: Any?, slots: List<String>) {
        if (ctrl == null) return
        val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList") ?: return
        val allSlots = ReflectHelper.getFieldValue<Iterable<*>>(iconListObj, "mSlots") ?: return
        for (slotObj in allSlots) {
            val name = ReflectHelper.getFieldValue<String>(slotObj, "mName") ?: continue
            if (slots.contains(name) && !compoundStates.containsKey(name)) {
                val holder = ReflectHelper.getFieldValue<Any>(slotObj, "mHolder")
                val vis = (ReflectHelper.invokeMethod(holder, "isVisible") as? Boolean) ?: false
                compoundStates[name] = vis
            }
        }
    }

    private fun reconcileCompoundIcons(sb: StatusBarConfig) {
        val ctrl = iconCtrlRef?.get() ?: return
        val priority = sb.compoundIconPriority.ifEmpty { StatusBarCatalog.defaultCompoundPriority }
        seedMissingCompoundStatesFromController(ctrl, priority)

        inCompoundSync.set(true)
        try {
            if (sb.compoundIconEnabled) {
                val winner = priority.firstOrNull { compoundStates[it] == true }
                for (slot in priority) {
                    if (compoundStates.containsKey(slot)) {
                        ReflectHelper.invokeMethod(ctrl, "setIconVisibility", slot, slot == winner)
                    }
                }
            } else {
                // Restore true underlying state of every tracked compound slot when disabled!
                for ((slot, trueVis) in compoundStates.entries) {
                    ReflectHelper.invokeMethod(ctrl, "setIconVisibility", slot, trueVis)
                }
            }
        } finally {
            inCompoundSync.set(false)
        }
    }

    private fun isKeyguardShowing(): Boolean {
        val kg = keyguardCtrlRef?.get()
        if (kg != null) {
            val showing = ReflectHelper.invokeMethod(kg, "isShowing") as? Boolean
            if (showing != null) return showing
        }
        val stateCtrl = sbStateCtrlRef?.get() ?: return false
        val state = ReflectHelper.getFieldValue<Int>(stateCtrl, "mState")
            ?: (ReflectHelper.invokeMethod(stateCtrl, "getState") as? Int)
            ?: 0
        return state == 1
    }

    companion object {
        const val LEFT_HOST_TAG = "hypergo_left_status_icon_host"
    }
}
