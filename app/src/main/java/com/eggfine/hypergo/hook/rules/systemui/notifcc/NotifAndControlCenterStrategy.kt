package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.UserHandle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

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
    private val foldControllers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val notifContainerViewModels: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val ccCarrierLayouts: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val ccHeaderControllers: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())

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

        config.addOnSystemChangeListener {
            mainHandler.post {
                applyLiveSystemUiConfigChanges(classLoader, config)
                SharedPluginControlCenterInstaller.applyLivePluginConfigChanges(config)
            }
        }

        return handles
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
                    val ctrl = chain.thisObject
                    if (ctrl != null) {
                        synchronized(foldControllers) { foldControllers.add(ctrl) }
                    }
                    if (config.moduleEnabled && config.system.notifCc.disableHistoryNotifFold) {
                        if (ctrl != null && ReflectHelper.getFieldValue<Boolean>(ctrl, "entranceShowing") == true) {
                            ReflectHelper.invokeMethod(ctrl, "cancelFoldNotification")
                        }
                        return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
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
                            view.visibility = View.GONE
                            view.alpha = 0f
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
                        val carrier = ReflectHelper.getFieldValue<View>(ctrl, "carrierLayout")
                        carrier?.visibility = View.GONE
                        carrier?.alpha = 0f
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(cls, "updateControlViewAlpha")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_cc_hdr_alpha", m) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    synchronized(ccHeaderControllers) { ccHeaderControllers.add(ctrl) }
                    if (config.moduleEnabled && config.system.notifCc.ccHideCarrierLabels) {
                        val carrier = ReflectHelper.getFieldValue<View>(ctrl, "carrierLayout")
                        carrier?.visibility = View.GONE
                        carrier?.alpha = 0f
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

        if (config.moduleEnabled && notifCfg.disableHistoryNotifFold) {
            val ctrls = synchronized(foldControllers) { foldControllers.toList() }
            for (ctrl in ctrls) {
                if (ReflectHelper.getFieldValue<Boolean>(ctrl, "entranceShowing") == true) {
                    ReflectHelper.invokeMethod(ctrl, "cancelFoldNotification")
                }
            }
        }
        val coords = synchronized(foldCoordinators) { foldCoordinators.toList() }
        for (coord in coords) {
            ReflectHelper.invokeMethod(coord, "invalidateListWithFold", "HyperGO")
        }

        if (config.moduleEnabled && notifCfg.autoExpandNotifications) {
            val rows = synchronized(notifRows) { notifRows.toList() }
            for (row in rows) {
                if (shouldAutoExpandRow(row)) {
                    ReflectHelper.invokeMethod(row, "setSystemExpanded", true)
                }
            }
        }

        val hideCarrier = config.moduleEnabled && notifCfg.ccHideCarrierLabels
        val hdrCtrls = synchronized(ccHeaderControllers) { ccHeaderControllers.toList() }
        for (ctrl in hdrCtrls) {
            val miuiPrompt = ReflectHelper.getFieldValue<Any>(ctrl, "miuiPromptInfo")
            val androidPrompt = ReflectHelper.getFieldValue<Any>(ctrl, "androidPromptInfo")
            ReflectHelper.invokeMethod(ctrl, "updateCarrierAndPrivacyVisible", miuiPrompt, androidPrompt)
            ReflectHelper.invokeMethod(ctrl, "updateControlViewAlpha")
        }
        val carriers = synchronized(ccCarrierLayouts) { ccCarrierLayouts.toList() }
        for (view in carriers) {
            if (hideCarrier) {
                view.visibility = View.GONE
                view.alpha = 0f
            } else {
                view.visibility = View.VISIBLE
                view.alpha = 1f
            }
            view.requestLayout()
        }
    }
}

/**
 * Direct plugin-side entry for `miui.systemui.plugin` (Control Center + MIUI Volume Dialog).
 * Shares idempotent per-ClassLoader hook state with `SystemUiNotifAndCcStrategy`.
 */
class PluginControlCenterStrategy : HookStrategy {
    override val id: String = "plugin_control_center"
    override val targetPackage: String = "miui.systemui.plugin"
    override val matchAllSubProcesses: Boolean = true

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = SharedPluginControlCenterInstaller.installIfNeeded(module, classLoader, config)
        config.addOnSystemChangeListener {
            mainHandler.post {
                SharedPluginControlCenterInstaller.applyLivePluginConfigChanges(config)
            }
        }
        return handles
    }
}

private object SharedPluginControlCenterInstaller {
    private const val TAG_CC_SLIDER_PCT = "hypergo_cc_slider_pct"
    private const val TAG_VOL_COL_PCT = "hypergo_vol_col_pct"
    private const val ITEM_TYPE_QS_TILE = 8453

    private val installedLoaders: MutableSet<ClassLoader> = Collections.newSetFromMap(WeakHashMap())
    private val mainPanelAdapters: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val toggleSliderHolders: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val volumeColumns: MutableSet<Any> = Collections.newSetFromMap(WeakHashMap())
    private val qsTileViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    fun installIfNeeded(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val shouldInstall = synchronized(installedLoaders) {
            installedLoaders.add(pluginCl)
        }
        if (!shouldInstall) return emptyList()

        val handles = mutableListOf<XposedInterface.HookHandle>()
        TileWidthEditor.install(module, pluginCl, config, handles) { refreshTileSpans() }
        installHideEditButtonHooks(module, pluginCl, config, handles)
        installCustomTileColumnsHooks(module, pluginCl, config, handles)
        installCcSliderPercentageHooks(module, pluginCl, config, handles)
        installVolumeDialogPercentageHooks(module, pluginCl, config, handles)

        HookLogger.info(
            module,
            "HyperGO-NotifCC: installed ${handles.size} plugin hooks on cl=${pluginCl.javaClass.simpleName}"
        )
        return handles
    }

    private fun resolveCustomCols(config: HookConfigStore): Int {
        if (!config.moduleEnabled) return 0
        val cols = config.system.notifCc.ccCustomTileColumns
        return if (cols in 3..6) cols else 0
    }

    private fun lcmWithFour(cols: Int): Int = when (cols) {
        3 -> 12
        4 -> 4
        5 -> 20
        6 -> 12
        else -> 4
    }

    private fun isStandardFourColPanel(adapter: Any): Boolean {
        val mainCtrlLazy = ReflectHelper.getFieldValue<Any>(adapter, "mainPanelController")
        val mainCtrl = ReflectHelper.invokeMethod(mainCtrlLazy, "get")
        val styleObj = ReflectHelper.invokeMethod(mainCtrl, "getStyle")
            ?: ReflectHelper.getFieldValue<Any>(adapter, "style")
        val styleName = (styleObj as? Enum<*>)?.name ?: styleObj?.toString()
        if (styleName == "COMPACT") return false
        if (styleName == "WIDE_FOLD_COMPACT") {
            val isRight = ReflectHelper.getFieldValue<Boolean>(adapter, "isRightPanel") ?: false
            if (isRight) return false
        }
        return true
    }

    private fun installHideEditButtonHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val editBtnCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.qs.EditButtonController"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(
            editBtnCls,
            "available",
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "plugin_cc_hide_edit_avail", m) { chain ->
                if (config.moduleEnabled && config.system.notifCc.ccHideEditButton && !config.system.notifCc.ccEditTileWidths) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(editBtnCls, "getListItems")?.let { m ->
            ReflectHelper.hookSafe(module, "plugin_cc_hide_edit_items", m) { chain ->
                if (config.moduleEnabled && config.system.notifCc.ccHideEditButton && !config.system.notifCc.ccEditTileWidths) {
                    ArrayList<Any>(0)
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installCustomTileColumnsHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val adapterCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelAdapter"
        )
        if (adapterCls != null) {
            for ((idx, ctor) in adapterCls.declaredConstructors.withIndex()) {
                if (ctor.parameterCount >= 10) {
                    ReflectHelper.hookAfter(module, "plugin_cc_adapter_init_$idx", ctor) { chain, _ ->
                        val adapter = chain.thisObject ?: return@hookAfter
                        synchronized(mainPanelAdapters) { mainPanelAdapters.add(adapter) }
                        val cols = resolveCustomCols(config)
                        if (cols != 0 && cols != 4 && isStandardFourColPanel(adapter)) {
                            ReflectHelper.invokeMethod(adapter, "setSpan", lcmWithFour(cols))
                        }
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(
                adapterCls,
                "setSpan",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "plugin_cc_adapter_set_span", m) { chain ->
                    val adapter = chain.thisObject
                    val requested = chain.getArg(0) as? Int ?: 4
                    val cols = resolveCustomCols(config)
                    val effective = if (adapter != null &&
                        requested == 4 &&
                        cols != 0 &&
                        cols != 4 &&
                        isStandardFourColPanel(adapter)
                    ) {
                        lcmWithFour(cols)
                    } else {
                        requested
                    }
                    chain.proceed(arrayOf(effective))
                }?.let { handles.add(it) }
            }

            val holderBaseCls = ReflectHelper.loadClassOrNull(
                pluginCl,
                "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder"
            )
            if (holderBaseCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    adapterCls,
                    "handleChangeSpreadRow",
                    holderBaseCls
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "plugin_cc_spread_row", m) { chain ->
                        val adapter = chain.thisObject ?: return@hookSafe chain.proceed()
                        val holder = chain.getArg(0) ?: return@hookSafe chain.proceed()
                        val currentSpan = ReflectHelper.getFieldValue<Int>(adapter, "span") ?: 4
                        if (currentSpan == 4) {
                            return@hookSafe chain.proceed()
                        }
                        val lm = ReflectHelper.getFieldValue<Any>(adapter, "layoutManager")
                            ?: return@hookSafe chain.proceed()
                        val lookup = ReflectHelper.invokeMethod(lm, "getSpanSizeLookup")
                            ?: return@hookSafe chain.proceed()
                        val pos = ReflectHelper.invokeMethod(holder, "getAbsoluteAdapterPosition") as? Int
                            ?: return@hookSafe null
                        if (pos < 0) return@hookSafe null
                        val groupIdx = (ReflectHelper.invokeMethod(
                            lookup,
                            "getSpanGroupIndex",
                            pos,
                            currentSpan
                        ) as? Int ?: 0).coerceIn(0, 9)
                        val oldRow = ReflectHelper.invokeMethod(
                            holder,
                            "getSpreadRow\$miui_controlcenter_release"
                        ) as? Int ?: return@hookSafe chain.proceed()
                        if (groupIdx != oldRow) {
                            val attachedArr = ReflectHelper.getFieldValue<Array<*>>(adapter, "attachedHolders")
                            @Suppress("UNCHECKED_CAST")
                            val oldList = attachedArr?.getOrNull(oldRow) as? MutableCollection<Any>
                            @Suppress("UNCHECKED_CAST")
                            val newList = attachedArr?.getOrNull(groupIdx) as? MutableCollection<Any>
                            if (oldList != null && newList != null && oldList.remove(holder)) {
                                newList.add(holder)
                            }
                            ReflectHelper.invokeMethod(
                                holder,
                                "setSpreadRow\$miui_controlcenter_release",
                                groupIdx
                            )
                            ReflectHelper.invokeMethod(adapter, "updateSpread", holder)
                        }
                        null
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.MainPanelAdapter\$layoutManager\$1\$1"
        )?.let { lookupCls ->
            ReflectHelper.findMethodExactOrR8(
                lookupCls,
                "getSpanSize",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "plugin_cc_span_lookup", m) { chain ->
                    val cols = resolveCustomCols(config)
                    val editable = config.moduleEnabled && config.system.notifCc.ccEditTileWidths
                    if (!editable && (cols == 0 || cols == 4)) {
                        return@hookSafe chain.proceed()
                    }
                    val lookup = chain.thisObject ?: return@hookSafe chain.proceed()
                    val adapter = ReflectHelper.getFieldValue<Any>(lookup, "this\$0")
                        ?: return@hookSafe chain.proceed()
                    val gridSpan = ReflectHelper.getFieldValue<Int>(adapter, "span") ?: 4
                    val expectedGridSpan = lcmWithFour(cols)
                    if (gridSpan != expectedGridSpan) {
                        return@hookSafe chain.proceed()
                    }
                    val pos = chain.getArg(0) as? Int ?: return@hookSafe gridSpan
                    val contentMap = ReflectHelper.getFieldValue<Map<*, *>>(adapter, "contentMap")
                        ?: return@hookSafe gridSpan
                    val item = findAdapterItemAt(contentMap, pos) ?: return@hookSafe gridSpan
                    val itemType = ReflectHelper.invokeMethod(item, "getType") as? Int ?: 0
                    if (itemType == ITEM_TYPE_QS_TILE) {
                        val columns = if (cols == 0) 4 else cols
                        val width = if (editable) TileWidthEditor.width(item, columns) else 1
                        return@hookSafe TileWidths.span(gridSpan, columns, width)
                    }
                    if (cols == 0 || cols == 4) return@hookSafe chain.proceed()
                    val rawSpan = (ReflectHelper.invokeMethod(item, "getSpanSize") as? Int ?: 4)
                        .coerceIn(1, 4)
                    val scaleUnit = gridSpan / 4
                    (rawSpan * scaleUnit).coerceIn(1, gridSpan)
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.qs.tileview.QSTileItemView",
            module
        )?.let { tileViewCls ->
            ReflectHelper.findMethodExactOrR8(tileViewCls, "onFinishInflate")?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_tile_inflate", m) { chain, _ ->
                    val tileView = chain.thisObject as? View ?: return@hookAfter
                    synchronized(qsTileViews) { qsTileViews.add(tileView) }
                    tileView.addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
                        applyTileIconColumnScale(v, right - left, config)
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun applyTileIconColumnScale(tileView: View, cellWidthPx: Int, config: HookConfigStore) {
        val iconView = ReflectHelper.invokeMethod(tileView, "getIcon") as? View ?: return
        val cols = resolveCustomCols(config)
        if (cols < 5 || cellWidthPx <= 0 || iconView.width <= 0) {
            if (iconView.scaleX != 1f || iconView.scaleY != 1f) {
                iconView.scaleX = 1f
                iconView.scaleY = 1f
            }
            return
        }
        val padPx = dpToPx(tileView.context, 6f)
        val availablePx = (cellWidthPx - padPx).coerceAtLeast(1)
        val scale = (availablePx.toFloat() / iconView.width.toFloat()).coerceIn(0.68f, 1f)
        if (kotlin.math.abs(iconView.scaleX - scale) > 0.005f) {
            iconView.pivotX = iconView.width * 0.5f
            iconView.pivotY = iconView.height * 0.5f
            iconView.scaleX = scale
            iconView.scaleY = scale
        }
    }

    private fun findAdapterItemAt(contentMap: Map<*, *>, index: Int): Any? {
        var remaining = index
        for (entry in contentMap.entries) {
            if (remaining < 0) return null
            val list = entry.value as? List<*> ?: continue
            if (list.size > remaining) {
                return list[remaining]
            }
            remaining -= list.size
        }
        return null
    }

    private fun installCcSliderPercentageHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val holderCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.ToggleSliderViewHolder"
        )
        if (holderCls != null) {
            for ((idx, ctor) in holderCls.declaredConstructors.withIndex()) {
                ReflectHelper.hookAfter(module, "plugin_cc_slider_holder_init_$idx", ctor) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    synchronized(toggleSliderHolders) { toggleSliderHolders.add(holder) }
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                holderCls,
                "setTopTextVisible",
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_top_text", m) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                holderCls,
                "setDisableState",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_disable_state", m) { chain, _ ->
                    val holder = chain.thisObject ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            pluginCl,
            "miui.systemui.controlcenter.panel.main.recyclerview.ToggleSliderViewHolder\$1\$1"
        )?.let { cbCls ->
            ReflectHelper.findMethodExactOrR8(
                cbCls,
                "onProgressChanged",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookAfter(module, "plugin_cc_slider_progress", m) { chain, _ ->
                    val holder = ReflectHelper.getFieldValue<Any>(chain.thisObject, "this\$0")
                        ?: return@hookAfter
                    updateCcSliderPercentage(holder, config)
                }?.let { handles.add(it) }
            }
        }

        for (ctrlName in listOf(
            "miui.systemui.controlcenter.panel.main.brightness.BrightnessSliderController",
            "miui.systemui.controlcenter.panel.main.volume.VolumeSliderController"
        )) {
            ReflectHelper.loadClassOrNull(pluginCl, ctrlName)?.let { ctrlCls ->
                ReflectHelper.findMethodExactOrR8(ctrlCls, "onBindViewHolder")?.let { m ->
                    ReflectHelper.hookAfter(
                        module,
                        "plugin_cc_slider_bind_${ctrlCls.simpleName}",
                        m
                    ) { chain, _ ->
                        val holder = ReflectHelper.invokeMethod(chain.thisObject, "getSliderHolder")
                            ?: return@hookAfter
                        synchronized(toggleSliderHolders) { toggleSliderHolders.add(holder) }
                        updateCcSliderPercentage(holder, config)
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    private fun ensureOverlayBadge(container: ViewGroup, tag: String, topMarginDp: Float): TextView {
        (container.findViewWithTag<View>(tag) as? TextView)?.let { return it }
        val ctx = container.context
        val tv = TextView(ctx).apply {
            this.tag = tag
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            includeFontPadding = false
            isSingleLine = true
            gravity = Gravity.CENTER
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply {
            topMargin = dpToPx(ctx, topMarginDp)
        }
        container.addView(tv, lp)
        return tv
    }

    private fun resolveSliderBadgeColor(ctx: Context, visualFillRatio: Float, muted: Boolean): Int {
        if (!muted && visualFillRatio >= 0.84f) {
            return Color.argb(215, 22, 24, 28)
        }
        val isNight = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (isNight) {
            Color.argb(235, 255, 255, 255)
        } else {
            Color.argb(225, 255, 255, 255)
        }
    }

    private fun updateCcSliderPercentage(holder: Any, config: HookConfigStore) {
        val binding = ReflectHelper.invokeMethod(holder, "getBinding")
            ?: ReflectHelper.getFieldValue<Any>(holder, "binding")
            ?: return
        val inner = ReflectHelper.getFieldValue<ViewGroup>(binding, "toggleSliderInner")
            ?: (ReflectHelper.invokeMethod(holder, "getContent") as? ViewGroup)
            ?: return

        val show = config.moduleEnabled && config.system.notifCc.ccShowBrightnessAndVolumePct
        if (!show) {
            inner.findViewWithTag<View>(TAG_CC_SLIDER_PCT)?.visibility = View.GONE
            return
        }

        val topText = ReflectHelper.getFieldValue<View>(binding, "topText")
        if (topText?.visibility == View.VISIBLE) {
            inner.findViewWithTag<View>(TAG_CC_SLIDER_PCT)?.visibility = View.GONE
            return
        }

        val slider = ReflectHelper.invokeMethod(holder, "getSlider") as? SeekBar ?: return
        val min = slider.min
        val max = slider.max
        if (max <= min) return
        val cur = slider.progress
        val visualRatio = ((cur - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)

        var effectiveMax = max
        val owner = ReflectHelper.invokeMethod(holder, "getOwner")
        if (owner != null && owner.javaClass.simpleName == "VolumeSliderController") {
            val streamMax = ReflectHelper.getFieldValue<Int>(owner, "streamMaxVolume") ?: 0
            val superThreshold = ReflectHelper.getFieldValue<Int>(owner, "superVolumeToastThreshold") ?: 0
            if (superThreshold in 1 until streamMax) {
                effectiveMax = superThreshold * 1000
            }
        }

        val pct = (((cur - min) * 100f) / (effectiveMax - min).coerceAtLeast(1))
            .roundToInt()
            .coerceIn(0, 100)
        val disabled = ReflectHelper.getFieldValue<Boolean>(holder, "disableState") ?: false

        val badge = ensureOverlayBadge(inner, TAG_CC_SLIDER_PCT, 13f)
        val label = "$pct%"
        if (badge.text.toString() != label) {
            badge.text = label
        }
        badge.setTextColor(resolveSliderBadgeColor(inner.context, visualRatio, disabled))
        badge.visibility = View.VISIBLE
    }

    private fun installVolumeDialogPercentageHooks(
        module: XposedModule,
        pluginCl: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val volColCls = ReflectHelper.loadClassOrNull(
            pluginCl,
            "com.android.systemui.miui.volume.VolumeColumn"
        ) ?: return

        ReflectHelper.findMethodByNameOrR8(volColCls, "initColumn", 6)?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_init", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                synchronized(volumeColumns) { volumeColumns.add(col) }
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            volColCls,
            "setSliderRatio",
            Float::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_ratio", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodByNameOrR8(volColCls, "setSs", 1)?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_ss", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            volColCls,
            "setSize",
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookAfter(module, "plugin_vol_col_size", m) { chain, _ ->
                val col = chain.thisObject ?: return@hookAfter
                updateVolumeColumnPercentage(col, config)
            }?.let { handles.add(it) }
        }
    }

    private fun updateVolumeColumnPercentage(col: Any, config: HookConfigStore) {
        val superVolTv = ReflectHelper.invokeMethod(col, "getSuperVolume") as? TextView ?: return
        val container = superVolTv.parent as? ViewGroup ?: return

        val show = config.moduleEnabled && config.system.notifCc.ccShowBrightnessAndVolumePct
        if (!show || superVolTv.visibility == View.VISIBLE) {
            container.findViewWithTag<View>(TAG_VOL_COL_PCT)?.visibility = View.GONE
            return
        }

        val slider = ReflectHelper.invokeMethod(col, "getSlider") as? SeekBar ?: return
        val min = slider.min
        val max = slider.max
        if (max <= min) return
        val cur = slider.progress
        val visualRatio = ((cur - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)

        val ss = ReflectHelper.invokeMethod(col, "getSs")
        val muted = ReflectHelper.getFieldValue<Boolean>(ss, "muted") ?: false
        val pct = if (muted) {
            0
        } else {
            val superAdd = ReflectHelper.invokeMethod(col, "getSuperAddIndex") as? Int ?: 0
            val levelMax = ReflectHelper.getFieldValue<Int>(ss, "levelMax") ?: 0
            val effectiveMax = if (superAdd > 0 && levelMax > superAdd) {
                (max.toLong() * (levelMax - superAdd) / levelMax).toInt().coerceAtLeast(min + 1)
            } else {
                max
            }
            (((cur - min) * 100f) / (effectiveMax - min).coerceAtLeast(1))
                .roundToInt()
                .coerceIn(0, 100)
        }

        val topMarginPx = (superVolTv.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin
            ?: dpToPx(container.context, 12f)
        val badge = ensureOverlayBadge(container, TAG_VOL_COL_PCT, 12f)
        (badge.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            if (lp.topMargin != topMarginPx) {
                lp.topMargin = topMarginPx
                badge.layoutParams = lp
            }
        }
        val label = "$pct%"
        if (badge.text.toString() != label) {
            badge.text = label
        }
        badge.setTextColor(resolveSliderBadgeColor(container.context, visualRatio, muted))
        badge.visibility = View.VISIBLE
    }

    private fun refreshTileSpans(configChanged: Boolean = false) {
        val adapters = synchronized(mainPanelAdapters) { mainPanelAdapters.toList() }
        for (adapter in adapters) {
            if (configChanged) ReflectHelper.invokeMethod(adapter, "updateSpanCount")
            val lm = ReflectHelper.getFieldValue<Any>(adapter, "layoutManager")
            val lookup = ReflectHelper.invokeMethod(lm, "getSpanSizeLookup")
            ReflectHelper.invokeMethod(lookup, "invalidateSpanIndexCache")
            ReflectHelper.invokeMethod(lookup, "invalidateSpanGroupIndexCache")
            if (configChanged) ReflectHelper.invokeMethod(adapter, "notifyChanged", false, false)
            ReflectHelper.invokeMethod(adapter, "notifyDataSetChanged")
        }
    }

    fun applyLivePluginConfigChanges(config: HookConfigStore) {
        refreshTileSpans(configChanged = true)
        val tileViews = synchronized(qsTileViews) { qsTileViews.toList() }
        for (tv in tileViews) {
            applyTileIconColumnScale(tv, tv.width, config)
        }

        val holders = synchronized(toggleSliderHolders) { toggleSliderHolders.toList() }
        for (holder in holders) {
            updateCcSliderPercentage(holder, config)
        }

        val cols = synchronized(volumeColumns) { volumeColumns.toList() }
        for (col in cols) {
            updateVolumeColumnPercentage(col, config)
        }
    }

    private fun dpToPx(ctx: Context, dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            ctx.resources.displayMetrics
        ).roundToInt()
    }
}
