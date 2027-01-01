package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.app.StatusBarManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.shortcut
import com.eggfine.hypergo.hook.rules.gesture.KeyActions
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * Module 1.4d: Status bar blank area single-tap & double-tap gestures (aligned with Hyper Helper).
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `com.miui.systemui.statusbar.StatusBarClickTool.invokeInputManager(Z)V`
 *   (`false` = single tap, `true` = double tap; checks `disableState` all-3-bits mask `0x920000`,
 *   `statusBarIsland.get().registerFlow`, and `clickHappen` debounce).
 * - `com.android.systemui.accessibility.SystemActions` (`start()`, `mContext`, `mReceiver`,
 *   `mScreenshotHelper`, `mShadeExpansionInteractor`, `mRecentsOptional`, `sendDownAndUpKeyEvents(I)`).
 * - `com.android.systemui.controlcenter.policy.ControlCenterControllerImpl` (`controlCenter`,
 *   `controlCenterSettingsRepository.getUseControlCenter()`).
 */
class StatusBarGestureStrategy : HookStrategy {
    override val id: String = "statusbar_tap_gesture"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var systemActionsRef: WeakReference<Any>? = null

    @Volatile
    private var controlCenterControllerRef: WeakReference<Any>? = null

    @Volatile
    private var contextRef: WeakReference<Context>? = null

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Capture SystemActions & SystemUI Context cleanly on construction and start()
        val sysActionsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.accessibility.SystemActions",
            module
        )
        if (sysActionsCls != null) {
            ReflectHelper.findConstructors(sysActionsCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_capture_sys_actions_init_$idx", ctor) { chain, _ ->
                    val inst = chain.thisObject ?: return@hookAfter
                    systemActionsRef = WeakReference(inst)
                    ReflectHelper.getFieldValue<Context>(inst, "mContext")?.let { ctx ->
                        contextRef = WeakReference(ctx)
                    }
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(sysActionsCls, "start")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_capture_sys_actions", m) { chain, _ ->
                    val inst = chain.thisObject ?: return@hookAfter
                    systemActionsRef = WeakReference(inst)
                    ReflectHelper.getFieldValue<Context>(inst, "mContext")?.let { ctx ->
                        contextRef = WeakReference(ctx)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 1b. Capture ControlCenterControllerImpl for HyperOS Control Center expansion
        val ccCtrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.controlcenter.policy.ControlCenterControllerImpl"
        )
        if (ccCtrlCls != null) {
            ReflectHelper.findConstructors(ccCtrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_capture_cc_ctrl_$idx", ctor) { chain, _ ->
                    val inst = chain.thisObject ?: return@hookAfter
                    controlCenterControllerRef = WeakReference(inst)
                }?.let { handles.add(it) }
            }
        }

        // 2. Intercept HyperOS 4 StatusBarClickTool.invokeInputManager(boolean isDoubleTap)
        val clickToolCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.systemui.statusbar.StatusBarClickTool",
            module
        )
        if (clickToolCls != null) {
            ReflectHelper.findMethodExactOrR8(
                clickToolCls,
                "invokeInputManager",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_click_tool", m) { chain ->
                    if (!config.moduleEnabled) return@hookSafe chain.proceed()
                    val isDouble = (chain.getArg(0) as? Boolean) ?: false
                    val trigger = if (isDouble) KeyTrigger.STATUS_DOUBLE_TAP else KeyTrigger.STATUS_TAP
                    val shortcut = config.shortcut(trigger)
                    if (!shortcut.isSet) return@hookSafe chain.proceed()

                    when (shortcut.action) {
                        KeyAction.SCROLL_TO_TOP -> {
                            // Native scroll-to-top expects isDouble = false; pass false so double-tap also scrolls to top!
                            if (isDouble) {
                                chain.proceed(arrayOf<Any?>(false))
                            } else {
                                chain.proceed()
                            }
                        }

                        KeyAction.NONE -> null

                        else -> {
                            val clickTool = chain.thisObject
                            if (isStatusBarAllDisabled(clickTool) || isIslandShowing(clickTool) || isClickedTooFast(clickTool)) {
                                return@hookSafe null
                            }
                            ReflectHelper.invokeMethod(clickTool, "clicked", "HyperGO_${shortcut.action.name}")
                            mainHandler.post { perform(module, contextRef?.get(), trigger, shortcut) }
                            null
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    /**
     * Matches `StatusBarClickTool.invokeInputManager` bytecode:
     * ignores click only when ALL three disable1 flags (`0x800000 | 0x100000 | 0x20000 == 0x920000`) are set.
     */
    private fun isStatusBarAllDisabled(clickTool: Any?): Boolean {
        if (clickTool == null) return false
        return runCatching {
            val cmdQueue = ReflectHelper.getFieldValue<Any>(clickTool, "commandQueue") ?: return false
            val flow = ReflectHelper.getFieldValue<Any>(cmdQueue, "disableState") ?: return false
            val pair = ReflectHelper.readStateFlowValue(flow) ?: return false
            val disable1 = (ReflectHelper.invokeMethod(pair, "getFirst") as? Number)?.toInt() ?: return false
            val disableAllMask = 0x800000 or 0x100000 or 0x20000
            (disable1 and disableAllMask) == disableAllMask
        }.getOrDefault(false)
    }

    private fun isIslandShowing(clickTool: Any?): Boolean {
        if (clickTool == null) return false
        return runCatching {
            val lazyIsland = ReflectHelper.getFieldValue<Any>(clickTool, "statusBarIsland") ?: return false
            val islandCtrl = ReflectHelper.invokeMethod(lazyIsland, "get") ?: return false
            val flow = ReflectHelper.getFieldValue<Any>(islandCtrl, "registerFlow") ?: return false
            (ReflectHelper.readStateFlowValue(flow) as? Boolean) == true
        }.getOrDefault(false)
    }

    private fun isClickedTooFast(clickTool: Any?): Boolean {
        if (clickTool == null) return false
        val lastClick = ReflectHelper.getFieldValue<Long>(clickTool, "clickHappen") ?: 0L
        if (lastClick <= 0L) return false
        val delta = SystemClock.elapsedRealtime() - lastClick
        return delta in 0L until 350L
    }

    /**
     * Dispatches an internal SystemActions action directly through `SystemActions.mReceiver.onReceive(...)`
     * inside the privileged SystemUI process (verified in `SystemActionsBroadcastReceiver.onReceive`).
     */
    private fun dispatchSystemAction(sysActions: Any?, ctx: Context?, actionName: String): Boolean {
        if (sysActions == null || ctx == null) return false
        val receiver = ReflectHelper.getFieldValue<BroadcastReceiver>(sysActions, "mReceiver") ?: return false
        return runCatching {
            receiver.onReceive(ctx, Intent(actionName))
            true
        }.getOrDefault(false)
    }

    /**
     * Use SystemUI's own actions where it has them, including its back key path when an IME is open. The rest is up to
     * `system_server`, which looks up what is stored for [trigger].
     */
    internal fun perform(module: XposedModule, ctx: Context?, trigger: KeyTrigger, shortcut: KeyShortcut) {
        val action = shortcut.action
        val sysActions = systemActionsRef?.get()

        runCatching {
            when (action) {
                KeyAction.BACK, KeyAction.HOME -> {
                    val name = if (action == KeyAction.BACK) "SYSTEM_ACTION_BACK" else "SYSTEM_ACTION_HOME"
                    if (!dispatchSystemAction(sysActions, ctx, name)) {
                        // On a late attach the SystemActions instance may already have started.
                        ctx?.sendBroadcast(Intent(name).setPackage("com.android.systemui"))
                    }
                }

                KeyAction.ASSISTANT -> ctx?.startActivity(
                    Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )

                KeyAction.LOCK -> {
                    // SystemActions#SYSTEM_ACTION_LOCK_SCREEN calls PowerManager.goToSleep(uptime, 7, 0) + IWindowManager.lockNow(null)
                    if (!dispatchSystemAction(sysActions, ctx, "SYSTEM_ACTION_LOCK_SCREEN")) {
                        val pm = ctx?.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        val sleptViaPm = if (pm != null) {
                            runCatching {
                                val goToSleep = ReflectHelper.findMethodExactOrR8(
                                    pm.javaClass,
                                    "goToSleep",
                                    Long::class.javaPrimitiveType!!
                                )
                                if (goToSleep != null) {
                                    goToSleep.invoke(pm, SystemClock.uptimeMillis())
                                    true
                                } else {
                                    false
                                }
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                        if (!sleptViaPm && sysActions != null) {
                            ReflectHelper.invokeMethod(sysActions, "sendDownAndUpKeyEvents", KeyEvent.KEYCODE_SLEEP)
                        }
                    }
                }

                KeyAction.SCREENSHOT -> {
                    val helper = if (sysActions != null) {
                        ReflectHelper.getFieldValue<Any>(sysActions, "mScreenshotHelper")
                    } else {
                        null
                    }
                    val tookViaHelper = if (helper != null) {
                        runCatching {
                            val m = ReflectHelper.findMethodExactOrR8(helper.javaClass, "takeScreenshot")
                            if (m != null) {
                                m.invoke(helper)
                                true
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    if (!tookViaHelper && !dispatchSystemAction(sysActions, ctx, "SYSTEM_ACTION_TAKE_SCREENSHOT")) {
                        if (sysActions != null) {
                            ReflectHelper.invokeMethod(sysActions, "sendDownAndUpKeyEvents", KeyEvent.KEYCODE_SYSRQ)
                        }
                    }
                }

                KeyAction.NOTIFICATIONS -> {
                    if (!dispatchSystemAction(sysActions, ctx, "SYSTEM_ACTION_NOTIFICATIONS")) {
                        val sbm = ctx?.getSystemService(Context.STATUS_BAR_SERVICE) as? StatusBarManager
                        if (sbm != null) {
                            ReflectHelper.invokeMethod(sbm, "expandNotificationsPanel")
                        }
                    }
                }

                KeyAction.CONTROL_CENTER -> {
                    val openedCc = tryOpenHyperOsControlCenter()
                    if (!openedCc && !dispatchSystemAction(sysActions, ctx, "SYSTEM_ACTION_QUICK_SETTINGS")) {
                        val sbm = ctx?.getSystemService(Context.STATUS_BAR_SERVICE) as? StatusBarManager
                        if (sbm != null) {
                            ReflectHelper.invokeMethod(sbm, "expandSettingsPanel")
                        }
                    }
                }

                KeyAction.RECENTS -> {
                    if (!dispatchSystemAction(sysActions, ctx, "SYSTEM_ACTION_RECENTS") && sysActions != null) {
                        ReflectHelper.invokeMethod(sysActions, "sendDownAndUpKeyEvents", KeyEvent.KEYCODE_APP_SWITCH)
                    }
                }

                KeyAction.FREEFORM -> {
                    if (!KeyActions.request(trigger) && ctx != null) {
                        runCatching {
                            ctx.sendBroadcast(
                                Intent("miui.intent.action.FREEFORM_WINDOW").apply {
                                    setPackage("com.miui.freeform")
                                }
                            )
                        }
                        runCatching {
                            ctx.sendBroadcast(Intent("com.miui.freeform.action.OPEN_FREEFORM"))
                        }
                    }
                }

                KeyAction.XIAOAI -> {
                    // The answer comes before the action, so it does not say whether there is a XiaoAi to start.
                    val isAsked = (ctx == null || isEnabled(ctx, "com.miui.voiceassist")) && KeyActions.request(trigger)
                    if (!isAsked && ctx != null) {
                        val launchedXiaoAi = runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_ASSIST).apply {
                                    setPackage("com.miui.voiceassist")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                            true
                        }.getOrElse {
                            runCatching {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VOICE_COMMAND).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                                true
                            }.getOrDefault(false)
                        }
                        if (!launchedXiaoAi) {
                            runCatching {
                                ctx.startActivity(
                                    Intent().apply {
                                        component = ComponentName(
                                            "com.miui.voiceassist",
                                            "com.xiaomi.voiceassistant.LauncherActivity"
                                        )
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        }
                    }
                }

                in KeyAction.ONLY_SYSTEM ->
                    if (!KeyActions.request(trigger)) HookLogger.warn(module, "key_action_refused", "trigger=$trigger")

                else -> Unit
            }
        }.onFailure { t ->
            HookLogger.codedWarn(
                module = module,
                code = "LSM-HOOK-004",
                event = "gesture_action",
                target = action.name,
                reason = t.javaClass.simpleName,
                recover = "skip"
            )
        }
    }

    private fun isEnabled(ctx: Context, packageName: String): Boolean =
        runCatching { ctx.packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)

    private fun tryOpenHyperOsControlCenter(): Boolean {
        val ccCtrl = controlCenterControllerRef?.get() ?: return false
        return runCatching {
            val panelEnabled = (ReflectHelper.invokeMethod(ccCtrl, "isPanelEnabled") as? Boolean) ?: true
            if (!panelEnabled) return false
            val repo = ReflectHelper.getFieldValue<Any>(ccCtrl, "controlCenterSettingsRepository")
            val useCcFlow = if (repo != null) ReflectHelper.invokeMethod(repo, "getUseControlCenter") else null
            val useCc = (ReflectHelper.readStateFlowValue(useCcFlow) as? Boolean) ?: false
            if (!useCc) return false
            val ccImpl = ReflectHelper.getFieldValue<Any>(ccCtrl, "controlCenter") ?: return false
            val openPanel = ReflectHelper.findMethodExactOrR8(ccImpl.javaClass, "openPanel")
            if (openPanel != null) {
                openPanel.invoke(ccImpl)
                return true
            }
            val expand = ReflectHelper.findMethodExactOrR8(
                ccImpl.javaClass,
                "expand",
                Boolean::class.javaPrimitiveType!!
            )
            if (expand != null) {
                expand.invoke(ccImpl, true)
                return true
            }
            false
        }.getOrDefault(false)
    }
}
