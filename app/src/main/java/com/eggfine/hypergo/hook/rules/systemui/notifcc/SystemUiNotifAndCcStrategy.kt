package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.UserHandle
import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap

/**
 * Notification Shade & HyperOS 4 New Control Center enhancements for SystemUI (`com.android.systemui`).
 *
 * Verified against HyperOS 4.0.6.0.XBLCNXM (`com.android.systemui.apk` + `miui.systemui.plugin.apk`, SDK 37):
 * - `ExpandableNotificationRow`: `setSystemExpanded(boolean)`, `onNotificationUpdated()` (skips `mIsFocusNotification`)
 * - `MiuiBaseNotifUtil.shouldSuppressFold()`, `NotificationUtil.setFold(...)`,
 *   `FoldCoordinator$foldFilter$1.shouldFilterOut(...)`, `FoldNotifControllerImpl.checkFoldEntrance(...)`
 * - `AppMiniWindowManagerImpl.canNotificationSlide(String, PendingIntent)`
 * - `CountLimitCoordinator$$ExternalSyntheticLambda0.onViewBound$1(NotificationEntry)`,
 *   `NotificationContainerViewModel` (`_maxKeyguardNotificationCount`)
 * - `MiuiAlertManager.buzzBeepBlink(NotificationEntry)`
 * - `MiuiCarrierTextLayout` (only when `!getKeyguardHeaderLayout()`) + `ControlCenterHeaderController`
 * - Bridges into `miui.systemui.plugin` ClassLoader via `SharedPluginControlCenterInstaller`.
 */
class SystemUiNotifAndCcStrategy : HookStrategy {
    override val id: String = "systemui_notif_and_cc"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val notifRows: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val foldCoordinators: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val notifContainerViewModels: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val ccCarrierLayouts: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val ccHeaderControllers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val hiddenCarriers = HiddenLooks<View>(HIDDEN)

    /** Whether the entrance to the folded notifications was taken away, and has to be looked after once folding is back. */
    @Volatile
    private var isFoldEntranceRemoved = false

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        installPluginBridgeHooks(module, classLoader, config, handles)
        installAutoExpandHooks(module, classLoader, config, handles)
        installDisableHistoryFoldHooks(module, classLoader, config, handles)
        installPullDownFreeformHooks(module, classLoader, config, handles)
        installUnlockMaxCountHooks(module, classLoader, config, handles)
        installMuteWhenScreenOnHooks(module, classLoader, config, handles)
        installHideCcCarrierHooks(module, classLoader, config, handles)
        installHideAfterTapHooks(module, classLoader, config, handles)

        config.observe({ it.notifCc }) {
            mainHandler.post {
                applyLiveSystemUiConfigChanges(classLoader, config)
                SharedPluginControlCenterInstaller.applyLivePluginConfigChanges(config)
            }
        }

        return handles
    }

    /** Every tile, and every card of the module, ends in this method. `MiuiCellularTile` has its own, which calls the other one. */
    private fun installHideAfterTapHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val cls = ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.qs.tileimpl.QSTileImpl", module) ?: return
        val click = ReflectHelper.findMethodByNameOrR8(cls, "click", 1) ?: return
        ReflectHelper.hookAfter(module, "${id}_hide_after_tap", click) { chain, _ ->
            if (!config.moduleEnabled || !config.system.notifCc.ccHideAfterTap) return@hookAfter
            val tile = chain.thisObject
            val state = ReflectHelper.getFieldValue<Any>(tile, "mState")
            // 0: the tile cannot be used now, so the tap did nothing.
            if (ReflectHelper.getFieldValue<Int>(state, "state") == 0) return@hookAfter
            val context = ReflectHelper.getFieldValue<Context>(tile, "mContext") ?: return@hookAfter
            mainHandler.post { collapsePanels(context) }
        }?.let { handles.add(it) }
    }

    private fun installPluginBridgeHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val tryBridgePluginLoader: (ClassLoader?, String?) -> Unit = { pluginCl, pkg ->
            if (pluginCl != null && pkg == "miui.systemui.plugin") {
                SharedPluginControlCenterInstaller.installIfNeeded(module, pluginCl, config)
            }
        }

        val tryBridgeFromPluginInstance: (Any?) -> Unit = { pluginInstance ->
            if (pluginInstance != null) {
                val factory = ReflectHelper.getFieldValue<Any>(pluginInstance, "pluginFactory")
                val pkg = ReflectHelper.getFieldValue<String>(pluginInstance, "packageName")
                    ?: ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")?.packageName
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")?.packageName
                if (pkg == "miui.systemui.plugin" && factory != null) {
                    val pluginCl = ReflectHelper.invokeMethod(factory, "createClassLoader") as? ClassLoader
                    tryBridgePluginLoader(pluginCl, pkg)
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginActionManager"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "access\$onPluginConnected", 2)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_pam_connected", m) { chain ->
                    tryBridgeFromPluginInstance(chain.getArg(1))
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "loadPlugin")?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_pi_load", m) { chain ->
                    tryBridgeFromPluginInstance(chain.thisObject)
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
        )?.let { cls ->
            val resolvePkg: (Any?, Context?) -> String? = { factory, ctx ->
                val appInfo = ReflectHelper.getFieldValue<ApplicationInfo>(factory, "pluginAppInfo")
                val comp = ReflectHelper.getFieldValue<ComponentName>(factory, "componentName")
                    ?: ReflectHelper.getFieldValue<ComponentName>(factory, "mComponentName")
                appInfo?.packageName ?: comp?.packageName ?: ctx?.packageName
            }

            ReflectHelper.findMethodExactOrR8(cls, "createClassLoader")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pf_cl", m) { chain, result ->
                    val pluginCl = result as? ClassLoader ?: return@hookAfter
                    tryBridgePluginLoader(pluginCl, resolvePkg(chain.thisObject, null))
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(cls, "createPluginContext")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pf_ctx", m) { chain, result ->
                    val ctx = result as? Context ?: return@hookAfter
                    tryBridgePluginLoader(ctx.classLoader, resolvePkg(chain.thisObject, ctx))
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodByNameOrR8(cls, "createPlugin", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_pf_plugin", m) { chain, result ->
                    val pkg = resolvePkg(chain.thisObject, null)
                    val raw = ReflectHelper.getFieldValue<Any>(result, "mInstance") ?: result
                    tryBridgePluginLoader(raw?.javaClass?.classLoader, pkg)
                }?.let { handles.add(it) }
            }
        }
    }

    private fun shouldAutoExpandRow(row: Any): Boolean {
        val entry = ReflectHelper.invokeMethod(row, "getEntry")
            ?: ReflectHelper.getFieldValue<Any>(row, "mEntry")
        val sbn = ReflectHelper.getFieldValue<Any>(entry, "mSbn")
        if (ReflectHelper.getFieldValue<Boolean>(sbn, "mIsFocusNotification") == true) {
            return false
        }
        val notif = ReflectHelper.invokeMethod(sbn, "getNotification") as? Notification
        if (notif?.extras?.containsKey("miui.focus.param") == true) {
            return false
        }
        if (ReflectHelper.invokeMethod(row, "isPromotedOngoing") == true) {
            return false
        }
        if (ReflectHelper.getFieldValue<Boolean>(row, "mIsSummaryWithChildren") == true) {
            return false
        }
        if (ReflectHelper.invokeMethod(row, "isChildInGroup") == true) {
            return false
        }
        if (ReflectHelper.invokeMethod(row, "isHeadsUpState") == true ||
            ReflectHelper.getFieldValue<Boolean>(row, "mIsHeadsUp") == true
        ) {
            return false
        }
        val pinnedStatus = ReflectHelper.getFieldValue<Any>(row, "mPinnedStatus")
        if (ReflectHelper.invokeMethod(pinnedStatus, "isPinned") == true) {
            return false
        }
        if (ReflectHelper.getFieldValue<Boolean>(row, "mHasUserChangedExpansion") == true) {
            return false
        }
        return ReflectHelper.getFieldValue<Boolean>(row, "mExpandable") == true
    }

    private fun installAutoExpandHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val rowCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow",
            module
        ) ?: return

        ReflectHelper.findMethodExactOrR8(
            rowCls,
            "setSystemExpanded",
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_row_sys_expand", m) { chain ->
                val row = chain.thisObject
                if (row is View) {
                    synchronized(notifRows) { notifRows.add(row) }
                }
                if (row != null &&
                    config.moduleEnabled &&
                    config.system.notifCc.autoExpandNotifications &&
                    (chain.getArg(0) as? Boolean) == false &&
                    shouldAutoExpandRow(row)
                ) {
                    return@hookSafe chain.proceed(arrayOf(true))
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(rowCls, "onNotificationUpdated")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_row_notif_updated", m) { chain, _ ->
                val row = chain.thisObject ?: return@hookAfter
                if (row is View) {
                    synchronized(notifRows) { notifRows.add(row) }
                }
                if (config.moduleEnabled &&
                    config.system.notifCc.autoExpandNotifications &&
                    shouldAutoExpandRow(row)
                ) {
                    ReflectHelper.invokeMethod(row, "setSystemExpanded", true)
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installDisableHistoryFoldHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.notification.MiuiBaseNotifUtil"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "shouldSuppressFold")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_suppress_fold", m) { chain ->
                    if (config.moduleEnabled && config.system.notifCc.disableHistoryNotifFold) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        val entryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.NotificationEntry"
        )

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.utils.NotificationUtil"
        )?.let { cls ->
            if (entryCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "setFold",
                    entryCls,
                    Boolean::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_set_fold", m) { chain ->
                        if (config.moduleEnabled &&
                            config.system.notifCc.disableHistoryNotifFold &&
                            (chain.getArg(1) as? Boolean) == true
                        ) {
                            chain.proceed(arrayOf(chain.getArg(0), false))
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.coordinator.FoldCoordinator"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "attach", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_fold_coord_attach", m) { chain, _ ->
                    val coord = chain.thisObject ?: return@hookAfter
                    synchronized(foldCoordinators) { foldCoordinators.add(coord) }
                    // The entrance outlives a restart of SystemUI, and nothing asks for it while folding is suppressed.
                    if (config.moduleEnabled && config.system.notifCc.disableHistoryNotifFold) {
                        removeFoldEntrance(FoldEntrance.of(coord))
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.coordinator.FoldCoordinator\$foldFilter\$1"
        )?.let { cls ->
            if (entryCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "shouldFilterOut",
                    entryCls,
                    Long::class.javaPrimitiveType!!
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_fold_filter", m) { chain ->
                        if (config.moduleEnabled && config.system.notifCc.disableHistoryNotifFold) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.history.FoldNotifControllerImpl"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "checkFoldEntrance",
                Boolean::class.javaPrimitiveType!!,
                UserHandle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_fold_entrance", m) { chain ->
                    if (config.moduleEnabled && config.system.notifCc.disableHistoryNotifFold) {
                        removeFoldEntrance(chain.thisObject, chain.getArg(1))
                        return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
    }

    private fun removeFoldEntrance(controller: Any?, user: Any? = null) {
        if (controller == null) return
        isFoldEntranceRemoved = true
        FoldEntrance.remove(controller, user)
    }

    private fun installPullDownFreeformHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val miniMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.policy.AppMiniWindowManagerImpl"
        ) ?: return

        val miuiConfigsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.utils.configs.MiuiConfigs"
        )

        ReflectHelper.findMethodExactOrR8(
            miniMgrCls,
            "canNotificationSlide",
            String::class.java,
            PendingIntent::class.java
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_notif_pull_freeform", m) { chain ->
                val stock = chain.proceed() as? Boolean ?: false
                if (stock || !config.moduleEnabled || !config.system.notifCc.allowNotifPullDownFreeform) {
                    return@hookSafe stock
                }
                val mgr = chain.thisObject ?: return@hookSafe false
                val pkg = chain.getArg(0) as? String ?: return@hookSafe false
                val pi = chain.getArg(1) as? PendingIntent ?: return@hookSafe false
                val isActivity = ReflectHelper.invokeMethod(pi, "isActivity") as? Boolean ?: true
                if (!isActivity) return@hookSafe false

                val hasFeature = ReflectHelper.getFieldValue<Boolean>(mgr, "mHasMiniWindowFeature") ?: true
                if (!hasFeature) return@hookSafe false

                val topWindowPkg = ReflectHelper.getFieldValue<String>(mgr, "mTopWindowPackage")
                if (!topWindowPkg.isNullOrEmpty() && topWindowPkg == pkg) {
                    return@hookSafe false
                }

                val settingsMgr = ReflectHelper.getFieldValue<Any>(mgr, "notificationSettingsManager")
                if (ReflectHelper.getFieldValue<Boolean>(settingsMgr, "isDeskModeOn") == true) {
                    return@hookSafe false
                }

                val ctx = ReflectHelper.getFieldValue<Context>(mgr, "context")
                if (ctx != null && miuiConfigsCls != null) {
                    val isTiny = ReflectHelper.invokeStaticMethod(
                        miuiConfigsCls,
                        "isTinyScreen",
                        ctx,
                        true
                    ) as? Boolean ?: false
                    if (isTiny) return@hookSafe false
                }

                true
            }?.let { handles.add(it) }
        }
    }

    private fun installUnlockMaxCountHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val hookedListenerClasses: MutableSet<Class<*>> = Collections.newSetFromMap(WeakHashMap())

        val hookCountLimitLambda: (Class<*>) -> Unit = { lambdaCls ->
            val shouldHook = synchronized(hookedListenerClasses) {
                hookedListenerClasses.add(lambdaCls)
            }
            if (shouldHook) {
                lambdaCls.declaredMethods.firstOrNull { m ->
                    m.parameterCount == 1 && m.returnType == Void.TYPE
                }?.let { targetMethod ->
                    ReflectHelper.hookSafe(
                        module,
                        "${id}_count_limit_bound_${lambdaCls.simpleName}",
                        targetMethod
                    ) { chain ->
                        if (config.moduleEnabled && config.system.notifCc.unlockNotifMaxCount) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.coordinator.CountLimitCoordinator\$\$ExternalSyntheticLambda0"
        )?.let(hookCountLimitLambda)

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.coordinator.CountLimitCoordinator"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "attach", 1)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_count_limit_attach", m) { chain, _ ->
                    val bindMgr = ReflectHelper.getFieldValue<Any>(chain.thisObject, "mBindEventManager")
                    val listenerSet = ReflectHelper.getFieldValue<Any>(bindMgr, "listeners")
                    val rawList = ReflectHelper.getFieldValue<Iterable<*>>(listenerSet, "listeners")
                    rawList?.forEach { item ->
                        if (item != null && item.javaClass.name.contains("CountLimitCoordinator")) {
                            hookCountLimitLambda(item.javaClass)
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.notification.view.viewmodel.NotificationContainerViewModel"
        )?.let { vmCls ->
            for ((idx, ctor) in vmCls.declaredConstructors.withIndex()) {
                ReflectHelper.hookAfter(module, "${id}_notif_vm_init_$idx", ctor) { chain, _ ->
                    val vm = chain.thisObject ?: return@hookAfter
                    synchronized(notifContainerViewModels) { notifContainerViewModels.add(vm) }
                    syncKeyguardMaxNotifCount(vm, vmCls, config)
                }?.let { handles.add(it) }
            }
        }
    }

    private fun syncKeyguardMaxNotifCount(vm: Any, vmCls: Class<*>, config: HookConfigStore) {
        val stateFlow = ReflectHelper.getFieldValue<Any>(vm, "_maxKeyguardNotificationCount") ?: return
        val unlocked = config.moduleEnabled && config.system.notifCc.unlockNotifMaxCount
        val targetCount = if (unlocked) {
            999
        } else {
            ReflectHelper.getStaticFieldValue<Int>(vmCls, "MAX_KEYGUARD_NOTIFICATION_COUNT") ?: 30
        }
        ReflectHelper.invokeMethod(stateFlow, "setValue", Integer.valueOf(targetCount))
    }

    private fun installMuteWhenScreenOnHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val alertMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.policy.MiuiAlertManager"
        ) ?: return
        val entryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.collection.NotificationEntry"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(alertMgrCls, "buzzBeepBlink", entryCls)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_mute_screen_on", m) { chain ->
                if (!config.moduleEnabled || !config.system.notifCc.muteNotifWhenScreenOn) {
                    return@hookSafe chain.proceed()
                }
                val mgr = chain.thisObject ?: return@hookSafe chain.proceed()
                val entry = chain.getArg(0) ?: return@hookSafe chain.proceed()
                val ctx = ReflectHelper.getFieldValue<Context>(mgr, "mContext") ?: return@hookSafe chain.proceed()

                val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (pm?.isInteractive != true) {
                    return@hookSafe chain.proceed()
                }

                val kgCtrl = ReflectHelper.getFieldValue<Any>(mgr, "mKeyguardStateController")
                if (ReflectHelper.getFieldValue<Boolean>(kgCtrl, "mShowing") == true) {
                    return@hookSafe chain.proceed()
                }
                val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isKeyguardLocked == true) {
                    return@hookSafe chain.proceed()
                }

                val sbn = ReflectHelper.getFieldValue<Any>(entry, "mSbn") ?: return@hookSafe chain.proceed()
                val notif = ReflectHelper.invokeMethod(sbn, "getNotification") as? Notification
                if (notif != null) {
                    val cat = notif.category
                    if (cat == Notification.CATEGORY_CALL ||
                        cat == Notification.CATEGORY_ALARM ||
                        notif.fullScreenIntent != null
                    ) {
                        return@hookSafe chain.proceed()
                    }
                }

                val canLights = ReflectHelper.getFieldValue<Boolean>(sbn, "mCanLights") ?: false
                if (!canLights) {
                    return@hookSafe null
                }

                val origVibrate = ReflectHelper.getFieldValue<Boolean>(sbn, "mCanVibrate") ?: false
                val origSound = ReflectHelper.getFieldValue<Boolean>(sbn, "mCanSound") ?: false
                ReflectHelper.setFieldValue(sbn, "mCanVibrate", false)
                ReflectHelper.setFieldValue(sbn, "mCanSound", false)
                try {
                    chain.proceed()
                } finally {
                    ReflectHelper.setFieldValue(sbn, "mCanVibrate", origVibrate)
                    ReflectHelper.setFieldValue(sbn, "mCanSound", origSound)
                }
            }?.let { handles.add(it) }
        }
    }

    private fun isControlCenterCarrierLayout(view: View): Boolean {
        val isKeyguard = ReflectHelper.invokeMethod(view, "getKeyguardHeaderLayout") as? Boolean
            ?: ReflectHelper.getFieldValue<Boolean>(view, "isKeyguardHeaderLayout")
            ?: false
        return !isKeyguard
    }

    /** The two flags tell what the system has just set, see [HiddenLooks.keep]. */
    private fun hideCarrier(view: View, isVisibilitySet: Boolean = false, isAlphaSet: Boolean = false) {
        hiddenCarriers.keep(view, Look(view.visibility, view.alpha), isVisibilitySet, isAlphaSet)
        view.visibility = HIDDEN.visibility
        view.alpha = HIDDEN.alpha
    }

    private fun installHideCcCarrierHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.MiuiCarrierTextLayout",
            module
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "onAttachedToWindow")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_cc_carrier_attach", m) { chain, _ ->
                    val view = chain.thisObject as? View ?: return@hookAfter
                    if (isControlCenterCarrierLayout(view)) {
                        synchronized(ccCarrierLayouts) { ccCarrierLayouts.add(view) }
                        if (config.moduleEnabled && config.system.notifCc.ccHideCarrierLabels) {
                            hideCarrier(view)
                        }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(cls, "getCarrierTextShouldShow")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cc_carrier_should_show", m) { chain ->
                    val view = chain.thisObject as? View
                    if (view != null &&
                        config.moduleEnabled &&
                        config.system.notifCc.ccHideCarrierLabels &&
                        isControlCenterCarrierLayout(view)
                    ) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                cls,
                "onMeasure",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cc_carrier_measure", m) { chain ->
                    val view = chain.thisObject as? View
                    if (view != null &&
                        config.moduleEnabled &&
                        config.system.notifCc.ccHideCarrierLabels &&
                        isControlCenterCarrierLayout(view)
                    ) {
                        ReflectHelper.invokeMethod(view, "setMeasuredDimension", 0, 0)
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.shade.ControlCenterHeaderController"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "updateCarrierAndPrivacyVisible", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_cc_hdr_carrier_vis", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    synchronized(ccHeaderControllers) { ccHeaderControllers.add(ctrl) }
                    if (config.moduleEnabled && config.system.notifCc.ccHideCarrierLabels) {
                        ReflectHelper.getFieldValue<View>(ctrl, "carrierLayout")?.let { hideCarrier(it, isVisibilitySet = true) }
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(cls, "updateControlViewAlpha")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_cc_hdr_alpha", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    synchronized(ccHeaderControllers) { ccHeaderControllers.add(ctrl) }
                    if (config.moduleEnabled && config.system.notifCc.ccHideCarrierLabels) {
                        ReflectHelper.getFieldValue<View>(ctrl, "carrierLayout")?.let { hideCarrier(it, isAlphaSet = true) }
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun applyLiveSystemUiConfigChanges(classLoader: ClassLoader, config: HookConfigStore) {
        val notifCfg = config.system.notifCc
        val vmCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.notification.view.viewmodel.NotificationContainerViewModel"
        )
        if (vmCls != null) {
            val vms = synchronized(notifContainerViewModels) { notifContainerViewModels.toList() }
            for (vm in vms) {
                syncKeyguardMaxNotifCount(vm, vmCls, config)
            }
        }

        val isFoldDisabled = config.moduleEnabled && notifCfg.disableHistoryNotifFold
        val isFoldBack = !isFoldDisabled && isFoldEntranceRemoved
        if (isFoldBack) isFoldEntranceRemoved = false
        val coords = synchronized(foldCoordinators) { foldCoordinators.toList() }
        for (coord in coords) {
            if (isFoldDisabled) removeFoldEntrance(FoldEntrance.of(coord))
            ReflectHelper.invokeMethod(coord, "invalidateListWithFold", "HyperGO")
            if (isFoldBack) FoldEntrance.check(coord)
        }

        if (config.moduleEnabled && notifCfg.autoExpandNotifications) {
            val rows = synchronized(notifRows) { notifRows.toList() }
            for (row in rows) {
                if (shouldAutoExpandRow(row)) {
                    ReflectHelper.invokeMethod(row, "setSystemExpanded", true)
                }
            }
        }

        val isCarrierHidden = config.moduleEnabled && notifCfg.ccHideCarrierLabels
        val restored = HashSet<View>()
        val carriers = synchronized(ccCarrierLayouts) { ccCarrierLayouts.toList() }
        for (view in carriers) {
            if (isCarrierHidden) {
                hideCarrier(view)
            } else {
                val look = hiddenCarriers.release(view, Look(view.visibility, view.alpha)) ?: continue
                view.visibility = look.visibility
                view.alpha = look.alpha
                restored.add(view)
            }
            view.requestLayout()
        }
        val hdrCtrls = synchronized(ccHeaderControllers) { ccHeaderControllers.toList() }
        for (ctrl in hdrCtrls) {
            if (ReflectHelper.getFieldValue<View>(ctrl, "carrierLayout") !in restored) continue
            // The header knows best what fits now, as while a privacy prompt is there.
            val miuiPrompt = ReflectHelper.getFieldValue<Any>(ctrl, "miuiPromptInfo")
            val androidPrompt = ReflectHelper.getFieldValue<Any>(ctrl, "androidPromptInfo")
            ReflectHelper.invokeMethod(ctrl, "updateCarrierAndPrivacyVisible", miuiPrompt, androidPrompt)
            ReflectHelper.invokeMethod(ctrl, "updateControlViewAlpha")
        }
    }

    private companion object {
        val HIDDEN = Look(View.GONE, 0f)
    }
}
