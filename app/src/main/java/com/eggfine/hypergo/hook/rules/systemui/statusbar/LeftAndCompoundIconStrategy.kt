package com.eggfine.hypergo.hook.rules.systemui.statusbar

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
import com.eggfine.hypergo.hook.core.RowItem
import com.eggfine.hypergo.hook.core.RowZone
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.HostIds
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

    @Volatile
    private var tintedFactoryRef: WeakReference<Any>? = null

    @Volatile
    private var iconCtrlRef: WeakReference<Any>? = null

    @Volatile
    private var statusBarViewRef: WeakReference<ViewGroup>? = null

    /** A group of status icons besides the one of the system, which stays at the top right. */
    private class IconGroup(val zone: RowZone) {
        @Volatile
        var host: WeakReference<ViewGroup>? = null

        @Volatile
        var manager: WeakReference<Any>? = null
    }

    /** Top left is also where the left container is when there is only one row. */
    private val iconGroups = listOf(RowZone.TOP_LEFT, RowZone.BOTTOM_LEFT, RowZone.BOTTOM_RIGHT).map { IconGroup(it) }

    /** Which slots a group shows. */
    private class SlotFilter(
        private val slots: Set<String>,
        private val others: Boolean = false,
        private val placedElsewhere: Set<String> = emptySet()
    ) {
        val isEmpty: Boolean get() = slots.isEmpty() && !others

        fun allows(slot: String): Boolean = slot in slots || (others && slot !in placedElsewhere)
    }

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
            // - our own groups only show the slots that belong to them
            // - the system group at the top right hides the slots that another group shows
            ReflectHelper.findMethodByNameOrR8(iconCtrlCls, "refreshIconGroup", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_refresh_group_filter", m) { chain, _ ->
                    val mgr = chain.getArg(0) ?: return@hookAfter
                    val active = iconGroups.filter { it.manager?.get() != null }
                    val views = ReflectHelper.getFieldValue<ViewGroup>(mgr, "mGroup") ?: return@hookAfter
                    val own = active.firstOrNull { it.manager?.get() === mgr }
                    if (own == null && locationOf(mgr) != "HOME") return@hookAfter

                    val sb = config.statusBar
                    fun hides(slot: String): Boolean =
                        if (own != null) !shows(own, slot, sb) else active.any { shows(it, slot, sb) }

                    val slots = MODERN_SLOTS.toMutableSet()
                    for (i in 0 until views.childCount) {
                        val child = views.getChildAt(i) ?: continue
                        val slot = ReflectHelper.invokeMethod(child, "getSlot") as? String ?: continue
                        slots += slot
                        val hidden = hides(slot)
                        if (own != null || hidden) ReflectHelper.invokeMethod(child, "setBlocked", hidden)
                    }
                    ignoreSlots(views, slots.filter(::hides))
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
                    if (isChoosing) {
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
                    val winner = compoundWinner(sb)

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
                    val own = iconGroups.firstOrNull { it.manager?.get() === chain.thisObject }
                    if (own != null) {
                        val slot = chain.getArg(1) as? String
                        if (slot != null) {
                            val allowed = shows(own, slot, config.statusBar)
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
                    val active = iconGroups.filter { it.manager?.get() != null }
                    if (active.isNotEmpty() && locationOf(chain.thisObject) == "HOME") {
                        val slot = chain.getArg(1) as? String
                        if (slot != null && active.any { shows(it, slot, config.statusBar) }) {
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
                    iconGroups.forEach(::detachIconManager)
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

        // The two-row layout creates the containers of its zones itself.
        DualRowHosts.onChanged = { mainHandler.post { syncLeftContainerState(classLoader, config.statusBar) } }

        SystemHiddenIcons.onChanged = { mainHandler.post { reconcileCompoundIcons(config.statusBar) } }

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

    private fun filterOf(group: IconGroup, sb: StatusBarConfig): SlotFilter {
        if (sb.dualRowEnabled) {
            val slots = sb.dualRowLayout.iconSlots(group.zone)
            return SlotFilter(
                slots = slots.toSet() - RowItem.Icon.OTHERS,
                others = RowItem.Icon.OTHERS in slots,
                placedElsewhere = RowItem.ICON_SLOTS.toSet() - RowItem.Icon.OTHERS
            )
        }
        return SlotFilter(if (group.zone == RowZone.TOP_LEFT) getEffectiveLeftSlots(sb) else emptySet())
    }

    private fun shows(group: IconGroup, slot: String, sb: StatusBarConfig): Boolean {
        if (!filterOf(group, sb).allows(slot)) return false
        // "All other icons" must not bring back what the system or the user hides in the status bar.
        return !sb.dualRowEnabled || (slot !in sb.hiddenStatusBarSlots && slot !in systemHiddenSlots())
    }

    /** Wi-Fi and mobile signal do nothing in `setBlocked`; only their container can leave them out. */
    private fun ignoreSlots(container: ViewGroup, slots: List<String>) {
        val current = ReflectHelper.getFieldValue<Collection<*>>(container, "ignoredSlots") ?: return
        if (current.toSet() != slots.toSet()) ReflectHelper.invokeMethod(container, "setIgnoredSlots", slots)
    }

    private fun locationOf(manager: Any?): String =
        ReflectHelper.getFieldValue<Any>(manager, "mLocation")?.toString().orEmpty()

    @Volatile
    private var hiddenBySystem: Set<String>? = null

    /** Slots that the system never shows on the right side of the status bar. */
    private fun systemHiddenSlots(): Set<String> = hiddenBySystem ?: run {
        val loader = iconCtrlRef?.get()?.javaClass?.classLoader ?: return emptySet()
        val utils = ReflectHelper.loadClassOrNull(loader, "com.android.systemui.statusbar.phone.MiuiIconManagerUtils")
        val slots = utils?.let { ReflectHelper.getStaticFieldValue<Iterable<*>>(it, "RIGHT_BLOCK_LIST") }
        slots?.filterIsInstance<String>()?.toSet().orEmpty().also { hiddenBySystem = it }
    }

    private fun syncLeftContainerState(classLoader: ClassLoader, sb: StatusBarConfig) {
        val ctrl = iconCtrlRef?.get()
        var changed = false
        for (group in iconGroups) {
            if (syncIconGroup(classLoader, group, ctrl, sb)) changed = true
        }
        if (changed) refreshHomeAndLeftGroups(ctrl)
    }

    /** @return whether the groups have to be refreshed */
    private fun syncIconGroup(classLoader: ClassLoader, group: IconGroup, ctrl: Any?, sb: StatusBarConfig): Boolean {
        val wanted = sb.dualRowEnabled || (group.zone == RowZone.TOP_LEFT && sb.leftContainerEnabled)
        val host = when {
            !wanted -> null
            sb.dualRowEnabled -> DualRowHosts.iconHost(group.zone)
            else -> statusBarViewRef?.get()?.let { ensureLeftIconHost(classLoader, it) }
        }
        val current = group.host?.get()
        if (current != null && current !== host) {
            val wasActive = group.manager?.get() != null || current.visibility == View.VISIBLE
            current.visibility = View.GONE
            detachIconManager(group)
            group.host = null
            if (host == null) return wasActive
        }
        if (host == null) return false
        group.host = WeakReference(host)

        val filter = filterOf(group, sb)
        if (filter.isEmpty && sb.dualRowEnabled) {
            host.visibility = View.GONE
            val wasActive = group.manager?.get() != null
            detachIconManager(group)
            return wasActive
        }
        var manager = group.manager?.get()
        if (manager == null) {
            val factory = tintedFactoryRef?.get()
            val homeLocation = resolveHomeStatusBarLocation(classLoader)
            if (factory != null && ctrl != null && homeLocation != null) {
                manager = ReflectHelper.invokeMethod(
                    factory,
                    "createMiuiIconManager",
                    host,
                    homeLocation,
                    true,
                    Color.WHITE
                )
                if (manager != null) {
                    populateBlockList(ctrl, manager, group, sb)
                    group.manager = WeakReference(manager)
                    ReflectHelper.invokeMethod(ctrl, "addIconGroup", manager)
                    homeClockRef?.get()?.let { syncLeftManagerTintFromClock(it) }
                }
            }
        } else if (ctrl != null) {
            populateBlockList(ctrl, manager, group, sb)
        }

        host.visibility = if (filter.isEmpty) View.GONE else View.VISIBLE
        return true
    }

    @Suppress("UNCHECKED_CAST")
    private fun populateBlockList(ctrl: Any, manager: Any, group: IconGroup, sb: StatusBarConfig) {
        val mBlockList = ReflectHelper.getFieldValue<MutableList<String>>(manager, "mBlockList") ?: return
        val allKnown = LinkedHashSet<String>()
        StatusBarCatalog.allIconSlots.forEach { allKnown.add(it.slot) }
        val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList")
        val slots = ReflectHelper.getFieldValue<Iterable<*>>(iconListObj, "mSlots")
        slots?.forEach { s ->
            ReflectHelper.getFieldValue<String>(s, "mName")?.let { allKnown.add(it) }
        }
        mBlockList.clear()
        allKnown.filterNotTo(mBlockList) { shows(group, it, sb) }
    }

    private fun refreshHomeAndLeftGroups(ctrl: Any?) {
        if (ctrl == null) return
        val managers = ReflectHelper.getFieldValue<Iterable<*>>(ctrl, "mIconGroups")?.toList() ?: return
        for (mgr in managers) {
            if (mgr == null) continue
            if (locationOf(mgr) == "HOME" || iconGroups.any { it.manager?.get() === mgr }) {
                ReflectHelper.invokeMethod(ctrl, "refreshIconGroup", mgr)
            }
        }
    }

    private fun detachIconManager(group: IconGroup) {
        val manager = group.manager?.get()
        group.manager = null
        if (manager != null) {
            val ctrl = iconCtrlRef?.get()
            if (ctrl != null) {
                runCatching { ReflectHelper.invokeMethod(ctrl, "removeIconGroup", manager) }
            }
        }
        group.host?.get()?.removeAllViews()
    }

    private fun ensureLeftIconHost(classLoader: ClassLoader, statusBarView: ViewGroup): ViewGroup? {
        val existing = statusBarView.findViewWithTag<ViewGroup>(LEFT_HOST_TAG)
        if (existing != null) return existing

        val leftContainer = ReflectHelper.getFieldValue<View>(statusBarView, "mStatusBarLeftContainer") as? ViewGroup
            ?: return null
        val notifArea = ReflectHelper.getFieldValue<View>(statusBarView, "mNotificationIconArea")
            ?: ReflectHelper.getFieldValue<View>(statusBarView, "mFullscreenStatusBarNotificationIconArea")
            ?: ReflectHelper.getFieldValue<View>(statusBarView, "mDripStatusBarNotificationIconArea")

        val ctx = statusBarView.context
        val host: ViewGroup = DualRowHosts.createIconContainer(classLoader, ctx).apply {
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
            // On the right side these icons would be a part of it.
            statusBarView.findViewById<View>(HostIds.id(ctx.resources, "com.android.systemui", "system_icons"))?.let { AlphaFollower(host, it) }
            host
        }.getOrNull()
    }

    private fun resolveHomeStatusBarLocation(classLoader: ClassLoader): Any? {
        val locCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.StatusBarLocation"
        ) ?: return null
        return locCls.enumConstants?.firstOrNull { it.toString() == "HOME" }
    }

    private fun syncLeftManagerTintFromClock(clockView: View) {
        val managers = iconGroups.mapNotNull { it.manager?.get() }.ifEmpty { return }
        val color = ReflectHelper.getFieldValue<Int>(clockView, "mNonAdaptedColor")
            ?.takeIf { Color.alpha(it) >= 0x40 }
            ?: (clockView as? android.widget.TextView)?.currentTextColor
            ?: Color.WHITE
        val useTint = ReflectHelper.getFieldValue<Boolean>(clockView, "mUseTint") ?: false
        val lum = Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114
        val isLight = lum > 128_000
        managers.forEach { ReflectHelper.invokeMethod(it, "setLight", color, isLight, useTint) }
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

    /** If the status bar hides all that are active, Control Center can still show the first of them. */
    private fun compoundWinner(sb: StatusBarConfig): String? {
        val isActive = { slot: String -> compoundStates[slot] == true }
        return CompoundIcon.pick(sb, SystemHiddenIcons.current, isActive) ?: sb.compoundIconPriority.firstOrNull(isActive)
    }

    private fun reconcileCompoundIcons(sb: StatusBarConfig) {
        val ctrl = iconCtrlRef?.get() ?: return
        val priority = sb.compoundIconPriority.ifEmpty { StatusBarCatalog.defaultCompoundPriority }
        seedMissingCompoundStatesFromController(ctrl, priority)

        inCompoundSync.set(true)
        try {
            if (sb.compoundIconEnabled) {
                val winner = compoundWinner(sb)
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
        private val MODERN_SLOTS = listOf("wifi", "mobile")
        private val inCompoundSync = ThreadLocal.withInitial { false }

        /** Whether the visibility that is being set comes from the choice of the combined icon, not from the system. */
        val isChoosing: Boolean get() = inCompoundSync.get() == true
    }
}
