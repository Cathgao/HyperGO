package com.eggfine.hypergo.hook.rules.ecosystem

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Modifier
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val PKG_NFC = "com.android.nfc"
private const val PKG_TSMCLIENT = "com.miui.tsmclient"
private const val PKG_SIMACTIVATE = "com.xiaomi.simactivate.service"
private const val PKG_VOICETRIGGER = "com.miui.voicetrigger"
private const val PKG_CONTENTEXTENSION = "com.miui.contentextension"
private const val PKG_MI_BROWSER = "com.android.browser"

private val ECOSYSTEM_THIRD_PARTY_EXCLUDES = listOf(
    "androidx",
    "android.support",
    "kotlin",
    "kotlinx",
    "com.google",
    "com.squareup",
    "okhttp3",
    "okio",
    "retrofit2",
    "io.reactivex",
    "com.bumptech"
)

/**
 * NFC Service (`com.android.nfc`) strategy for pure HyperOS 4 (`XMNfcNci.apk`, Android 17):
 * 1. Screen-off / lockscreen NFC tag detection (`shareSearchNfc.nfcScreenOffDetect`):
 *    - `com.android.nfc.ScreenStateHelper.checkScreenState(Z)I` -> `8` (`SCREEN_STATE_ON_UNLOCKED`)
 *    - `com.android.nfc.ScreenStateHelper.checkScreenStateProvisionMode()I` -> `8`
 *    - `com.android.nfc.NfcService.applyScreenState(I)V` -> coerce to `8`
 *    - `com.android.nfc.NfcService.isScreenUnLocked()Z` -> `true`
 *    - `com.android.nfc.NfcInjector.isDeviceLocked()Z` -> `false`
 * 2. Mute NFC tap sounds (`shareSearchNfc.nfcDisableTapSound`):
 *    - `com.android.nfc.NfcService.playSound(I)V` -> early return
 */
class NfcHookStrategy : HookStrategy {
    override val id: String = "ecosystem_nfc"
    override val targetPackage: String = PKG_NFC
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ssn = config.system.shareSearchNfc
        return ssn.nfcScreenOffDetect || ssn.nfcDisableTapSound
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ssn = config.system.shareSearchNfc

        if (ssn.nfcScreenOffDetect) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.ScreenStateHelper", module)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "checkScreenState",
                    Boolean::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Int::class.javaPrimitiveType }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_check_screen_state", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                            SCREEN_STATE_ON_UNLOCKED
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

                ReflectHelper.findMethodExactOrR8(cls, "checkScreenStateProvisionMode")
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_check_screen_state_prov", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                SCREEN_STATE_ON_UNLOCKED
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcService", module)?.let { svcCls ->
                ReflectHelper.findMethodExactOrR8(
                    svcCls,
                    "applyScreenState",
                    Int::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_apply_screen_state", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                            chain.proceed(arrayOf(SCREEN_STATE_ON_UNLOCKED))
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

                // Exact HyperOS 4 XMNfcNci spelling: `isScreenUnLocked` (capital L)
                ReflectHelper.findMethodExactOrR8(svcCls, "isScreenUnLocked")
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_is_screen_unlocked", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcInjector")?.let { injCls ->
                ReflectHelper.findMethodExactOrR8(injCls, "isDeviceLocked")
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_injector_device_locked", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        if (ssn.nfcDisableTapSound) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcService", module)?.let { svcCls ->
                ReflectHelper.findMethodExactOrR8(
                    svcCls,
                    "playSound",
                    Int::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_disable_tap_sound", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcDisableTapSound) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    private companion object {
        const val SCREEN_STATE_ON_UNLOCKED = 8
    }
}

/**
 * Xiaomi Smart Card (`com.miui.tsmclient`) auto NFC toggle strategy (`shareSearchNfc.tsmAutoToggleNfc`):
 * - Verified against real HyperOS 4 `MITSMClient.apk`:
 *   - `com.miui.tsmclient.ui.quick.DoubleClickActivity` (Xiaomi Smart Card swipe page,
 *     power double-click / `https://tsmclient.mi.com/swiping`)
 *   - Uses privileged `NfcAdapter.enable()` / `NfcAdapter.disable(boolean)` (same hidden API used by
 *     `AutoRepairModel.java` inside `com.miui.tsmclient`).
 * - Enables NFC on entering swipe page if NFC was originally OFF, and restores NFC OFF after a 1.5s
 *   grace delay upon exiting (cancelled immediately if re-entered). If NFC was already ON, leaves it ON.
 */
class TsmClientHookStrategy : HookStrategy {
    override val id: String = "ecosystem_tsmclient"
    override val targetPackage: String = PKG_TSMCLIENT
    override val matchAllSubProcesses: Boolean = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeSwipeCount = AtomicInteger(0)
    private val autoEnabledByModule = AtomicBoolean(false)

    @Volatile
    private var pendingDisableRunnable: Runnable? = null

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.shareSearchNfc.tsmAutoToggleNfc

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.shareSearchNfc.tsmAutoToggleNfc) {
            return handles
        }

        val swipeCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.tsmclient.ui.quick.DoubleClickActivity",
            module
        ) ?: return handles

        ReflectHelper.findMethodExactOrR8(swipeCls, "onResume")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_resume", m) { chain, _ ->
                if (!config.moduleEnabled || !config.system.shareSearchNfc.tsmAutoToggleNfc) {
                    return@hookAfter
                }
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                cancelPendingDisable()
                activeSwipeCount.incrementAndGet()
                ensureNfcEnabledForSwipe(activity.applicationContext)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onStop")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_stop", m) { chain, _ ->
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                val remaining = activeSwipeCount.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
                if (remaining == 0 && autoEnabledByModule.get()) {
                    scheduleRestoreNfcOff(activity.applicationContext)
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onDestroy")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_destroy", m) { chain, _ ->
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                if (activeSwipeCount.get() == 0 && autoEnabledByModule.get() && activity.isFinishing) {
                    scheduleRestoreNfcOff(activity.applicationContext)
                }
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun ensureNfcEnabledForSwipe(appContext: Context) {
        runCatching {
            val adapter = NfcAdapter.getDefaultAdapter(appContext) ?: return
            if (!adapter.isEnabled) {
                val enabled = invokeNfcEnable(adapter)
                if (enabled) {
                    autoEnabledByModule.set(true)
                }
            }
        }
    }

    private fun scheduleRestoreNfcOff(appContext: Context) {
        cancelPendingDisable()
        val task = Runnable {
            if (activeSwipeCount.get() == 0 && autoEnabledByModule.compareAndSet(true, false)) {
                runCatching {
                    val adapter = NfcAdapter.getDefaultAdapter(appContext)
                    if (adapter != null && adapter.isEnabled) {
                        invokeNfcDisable(adapter)
                    }
                }
            }
        }
        pendingDisableRunnable = task
        mainHandler.postDelayed(task, EXIT_RESTORE_DELAY_MS)
    }

    private fun cancelPendingDisable() {
        pendingDisableRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingDisableRunnable = null
    }

    private fun invokeNfcEnable(adapter: NfcAdapter): Boolean {
        val m = ReflectHelper.findMethodExactOrR8(adapter.javaClass, "enable") ?: return false
        return (runCatching { m.invoke(adapter) }.getOrNull() as? Boolean) ?: true
    }

    private fun invokeNfcDisable(adapter: NfcAdapter) {
        val disableWithPersist = ReflectHelper.findMethodExactOrR8(
            adapter.javaClass,
            "disable",
            Boolean::class.javaPrimitiveType!!
        )
        if (disableWithPersist != null) {
            runCatching { disableWithPersist.invoke(adapter, true) }
            return
        }
        ReflectHelper.findMethodExactOrR8(adapter.javaClass, "disable")?.let { m ->
            runCatching { m.invoke(adapter) }
        }
    }

    private companion object {
        const val EXIT_RESTORE_DELAY_MS = 1500L
    }
}

/**
 * Xiaomi SIM Activate Service (`com.xiaomi.simactivate.service`) strategy
 * (`shareSearchNfc.blockSim2RoamActivate`):
 * Blocks background activation tasks, outgoing activation SMS, popups and notifications for SIM 2
 * (slot index `1`) whenever SIM 2 is in roaming state, preventing unexpected international SMS fees.
 *
 * Bytecode-verified against real HyperOS 4 `XiaomiSimActivateServiceCn.apk` (`com.xiaomi.activate.*`):
 * - `com.xiaomi.activate.f.startActivateSim(IILjava/lang/String;Ljava/lang/String;Lcom/xiaomi/accountsdk/activate/IActivateServiceResponse;IZ)V`
 * - `com.xiaomi.activate.simactivate.r.d(...)V` (`SimActivateExecutor`)
 * - `i1.b.L(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/app/PendingIntent;Landroid/app/PendingIntent;)Z` (`MiuiSysImpl` SMS sender)
 * - `com.xiaomi.activate.ui.ActivatePopupActivity.onCreate(Landroid/os/Bundle;)V`
 * - `com.xiaomi.activate.ui.e` (`ActivateNotification`: `k`, `l`)
 */
class SimActivateBlockStrategy : HookStrategy {
    override val id: String = "ecosystem_simactivate"
    override val targetPackage: String = PKG_SIMACTIVATE
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.shareSearchNfc.blockSim2RoamActivate) {
            return handles
        }

        // 1. ActivateServiceBinder (`com.xiaomi.activate.f`).startActivateSim(...)
        val startActivateMethod = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.activate.f"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "startActivateSim", 7)
        } ?: DexKitCacheManager.getOrFindMethod("simact_start_activate_sim") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                    matcher(
                        MethodMatcher.create()
                            .name("startActivateSim")
                            .returnType("void")
                            .paramCount(7)
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        startActivateMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_start_activate_sim", m) { chain ->
                if (config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate) {
                    val simIndex = chain.getArg(0) as? Int ?: -1
                    val ctx = resolveActivateAppContext(classLoader)
                    if (simIndex == SIM2_SLOT_INDEX && ctx != null && isSim2Roaming(ctx)) {
                        val resp = chain.getArg(4)
                        if (resp != null) {
                            ReflectHelper.invokeMethod(
                                resp,
                                "onError",
                                ERROR_NETWORK_ROAMING,
                                "Blocked SIM 2 roaming activation by HyperGO"
                            )
                        }
                        return@hookSafe null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 2. SimActivateExecutor (`com.xiaomi.activate.simactivate.r`).d(...)
        val execStartMethod = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.activate.simactivate.r"
        )?.declaredMethods?.firstOrNull { m ->
            Modifier.isStatic(m.modifiers) &&
                m.returnType == Void.TYPE &&
                m.parameterCount == 8 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType
        } ?: DexKitCacheManager.getOrFindMethod("simact_executor_submit") { bridge ->
            val clsData = bridge.findClass(
                FindClass.create().apply {
                    excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                    matcher(ClassMatcher.create().usingStrings("SimActivateExecutorThread", "SimActivateExecutor"))
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            val md = clsData.methods.firstOrNull {
                Modifier.isStatic(it.modifiers) &&
                    it.returnTypeName == "void" &&
                    it.paramTypeNames.size == 8 &&
                    it.paramTypeNames[0] == "int"
            } ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)

        execStartMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_executor_submit", m) { chain ->
                if (config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate) {
                    val simIndex = chain.getArg(0) as? Int ?: -1
                    val ctx = resolveActivateAppContext(classLoader)
                    if (simIndex == SIM2_SLOT_INDEX && ctx != null && isSim2Roaming(ctx)) {
                        val callback = chain.getArg(5)
                        if (callback != null) {
                            ReflectHelper.invokeMethod(
                                callback,
                                "a",
                                ERROR_NETWORK_ROAMING,
                                "Blocked SIM 2 roaming activation"
                            )
                        }
                        return@hookSafe null
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. MiuiSysImpl (`i1.b`).L(int subId, ...): hard firewall blocking outgoing activation SMS on SIM 2 roaming
        val sendSmsMethod = ReflectHelper.loadClassOrNull(classLoader, "i1.b")?.let { cls ->
            cls.declaredMethods.firstOrNull { m ->
                !Modifier.isStatic(m.modifiers) &&
                    m.name == "L" &&
                    m.returnType == Boolean::class.javaPrimitiveType &&
                    m.parameterCount == 6 &&
                    m.parameterTypes[0] == Int::class.javaPrimitiveType
            }
        } ?: DexKitCacheManager.getOrFindMethod("simact_sys_send_sms") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramCount(6)
                            .usingStrings("MiuiSysImpl", "SMS sent via SmsManager for subId: ")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        sendSmsMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_block_roam_sms", m) { chain ->
                if (config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate) {
                    val subId = chain.getArg(0) as? Int ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    val ctx = resolveActivateAppContext(classLoader)
                    if (ctx != null && isSubIdSim2AndRoaming(ctx, subId)) {
                        return@hookSafe false
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. ActivatePopupActivity.onCreate(Bundle): dismiss SIM 2 roaming activation popups
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.activate.ui.ActivatePopupActivity",
            module
        )?.let { popupCls ->
            ReflectHelper.findMethodExactOrR8(popupCls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_block_roam_popup", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.shareSearchNfc.blockSim2RoamActivate) {
                        return@hookAfter
                    }
                    val activity = chain.thisObject as? Activity ?: return@hookAfter
                    val simIndex = activity.intent?.getIntExtra("extra_sim_index", -1) ?: -1
                    if ((simIndex == SIM2_SLOT_INDEX || simIndex == -1) && isSim2Roaming(activity)) {
                        activity.finish()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 5. ActivateNotification (`com.xiaomi.activate.ui.e`): suppress SIM 2 roaming notifications
        val notifCls = ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.activate.ui.e")
            ?: DexKitCacheManager.getOrFindClass("simact_activate_notification") { bridge ->
                bridge.findClass(
                    FindClass.create().apply {
                        excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                        matcher(
                            ClassMatcher.create().usingStrings(
                                "ActivateNotification",
                                "com.xiaomi.simactivate.service.NOTIFY_CHANNEL_ID"
                            )
                        )
                    }
                ).firstOrNull()?.name
            }?.let { ReflectHelper.loadClassOrNull(classLoader, it) }

        if (notifCls != null) {
            // k(Context, int subId, PendingIntent, String, String, String)
            notifCls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE &&
                    m.parameterCount == 6 &&
                    m.parameterTypes[0] == Context::class.java &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType
            }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_block_roam_notif_sub", m) { chain ->
                    if (config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate) {
                        val ctx = chain.getArg(0) as? Context
                        val subId = chain.getArg(1) as? Int ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                        if (ctx != null && isSubIdSim2AndRoaming(ctx, subId)) {
                            return@hookSafe null
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

            // l(Context, int features) (general unactivated notification)
            notifCls.declaredMethods.firstOrNull { m ->
                m.returnType == Void.TYPE &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == Context::class.java &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    m.name == "l"
            }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_block_roam_notif_general", m) { chain ->
                    if (config.moduleEnabled && config.system.shareSearchNfc.blockSim2RoamActivate) {
                        val ctx = chain.getArg(0) as? Context
                        if (ctx != null && isSim2Roaming(ctx)) {
                            return@hookSafe null
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun resolveActivateAppContext(classLoader: ClassLoader): Context? {
        val appCls = ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.activate.ActivateApp")
            ?: return null
        return ReflectHelper.invokeStaticMethod(appCls, "getApp") as? Context
    }

    private fun getSim2SubId(context: Context): Int {
        return runCatching {
            val directSubId = SubscriptionManager.getSubscriptionId(SIM2_SLOT_INDEX)
            if (SubscriptionManager.isValidSubscriptionId(directSubId)) {
                return directSubId
            }
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                ?: return SubscriptionManager.INVALID_SUBSCRIPTION_ID
            @Suppress("DEPRECATION")
            val info = sm.getActiveSubscriptionInfoForSimSlotIndex(SIM2_SLOT_INDEX)
            info?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    }

    private fun isSim2Roaming(context: Context): Boolean {
        val subId = getSim2SubId(context)
        if (!SubscriptionManager.isValidSubscriptionId(subId)) return false
        return isSubIdRoaming(context, subId)
    }

    private fun isSubIdSim2AndRoaming(context: Context, subId: Int): Boolean {
        if (!SubscriptionManager.isValidSubscriptionId(subId)) return false
        val slotIndex = runCatching { SubscriptionManager.getSlotIndex(subId) }.getOrDefault(-1)
        val isSim2 = slotIndex == SIM2_SLOT_INDEX || subId == getSim2SubId(context)
        return isSim2 && isSubIdRoaming(context, subId)
    }

    private fun isSubIdRoaming(context: Context, subId: Int): Boolean {
        return runCatching {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            if (sm != null && sm.isNetworkRoaming(subId)) {
                return true
            }
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.createForSubscriptionId(subId)?.isNetworkRoaming == true
        }.getOrDefault(false)
    }

    private companion object {
        const val SIM2_SLOT_INDEX = 1
        const val ERROR_NETWORK_ROAMING = 29
    }
}

/**
 * Voice Trigger (`com.miui.voicetrigger`) offline wake-word enrollment strategy
 * (`hyperAi.voiceTriggerOfflineEnroll`):
 * Bytecode-verified against real HyperOS 4 `VoiceTrigger.apk`:
 * 1. `v0.z.c(Context)Z` (connectivity check called by `UdkDefineActivity.onClick` and
 *    `WakeWordExternalService.checkWakeWord`) -> returns `true` so offline users are never blocked
 *    with `network_bad_hint`.
 * 2. `v0.X.b(String, Context): v0.X$b` (`WakeWordChecker` cloud legality check):
 *    - When device is offline, immediately returns `v0.X$b.b("")` (`v0.X$a.OK`) with zero timeout wait.
 *    - When online check fails with `NETWORK_ERROR` or `NETWORK_TIMEOUT`, recovers with `v0.X$b.b("")`.
 */
class VoiceTriggerHookStrategy : HookStrategy {
    override val id: String = "ecosystem_voicetrigger"
    override val targetPackage: String = PKG_VOICETRIGGER
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.hyperAi.voiceTriggerOfflineEnroll

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.hyperAi.voiceTriggerOfflineEnroll) {
            return handles
        }

        // 1. v0.z.c(Context): boolean (network check in UdkDefineActivity & WakeWordExternalService)
        val netCheckMethod = ReflectHelper.loadClassOrNull(classLoader, "v0.z")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "c", Context::class.java)
                ?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType }
        } ?: DexKitCacheManager.getOrFindMethod("vt_offline_net_check") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                    matcher(
                        MethodMatcher.create()
                            .returnType("boolean")
                            .paramTypes("android.content.Context")
                            .usingStrings("connectivity")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        netCheckMethod?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_net_check_true", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.voiceTriggerOfflineEnroll) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. v0.X.b(String, Context): v0.X$b (WakeWordChecker cloud check)
        val wordCheckMethod = ReflectHelper.loadClassOrNull(classLoader, "v0.X")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "b", String::class.java, Context::class.java)
                ?.takeIf { Modifier.isStatic(it.modifiers) }
        } ?: DexKitCacheManager.getOrFindMethod("vt_offline_word_checker") { bridge ->
            val found = bridge.findMethod(
                FindMethod.create().apply {
                    findFirst = true
                    excludePackages(ECOSYSTEM_THIRD_PARTY_EXCLUDES)
                    matcher(
                        MethodMatcher.create()
                            .paramTypes("java.lang.String", "android.content.Context")
                            .usingStrings("WakeWordChecker", "check, word=", "accuracy")
                    )
                }
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(found.className, found.methodName, found.paramTypeNames)
        }?.resolve(classLoader)

        wordCheckMethod?.let { m ->
            val resultCls = m.returnType
            val okFactoryMethod = ReflectHelper.findMethodExactOrR8(resultCls, "b", String::class.java)
                ?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == resultCls }
            val statusField = resultCls.declaredFields.firstOrNull { it.type.isEnum }
                ?.apply { isAccessible = true }

            ReflectHelper.hookSafe(module, "${id}_wake_word_offline_ok", m) { chain ->
                if (!config.moduleEnabled || !config.system.hyperAi.voiceTriggerOfflineEnroll || okFactoryMethod == null) {
                    return@hookSafe chain.proceed()
                }
                val ctx = chain.getArg(1) as? Context
                if (ctx != null && !isNetworkActuallyConnected(ctx)) {
                    return@hookSafe okFactoryMethod.invoke(null, "")
                }
                val res = chain.proceed()
                if (res != null && statusField != null) {
                    val statusName = (runCatching { statusField.get(res) }.getOrNull() as? Enum<*>)?.name
                    if (statusName == "NETWORK_ERROR" || statusName == "NETWORK_TIMEOUT") {
                        return@hookSafe okFactoryMethod.invoke(null, "")
                    }
                }
                res
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun isNetworkActuallyConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }
}

/**
 * Xiaomi Portal / Content Extension (`com.miui.contentextension`) any-browser strategy
 * (`hyperAi.portalOpenInAnyBrowser`):
 * Bytecode-verified against real HyperOS 4 `MIUIContentExtension.apk` (unobfuscated):
 * 1. `com.miui.contentextension.utils.AppsUtils.getIntentWithBrowser(String)Intent`:
 *    replaces hardcoded `mibrowser://home?origin=contentextension&web_url=...` with a standard
 *    `ACTION_VIEW` + `CATEGORY_BROWSABLE` intent for any installed browser.
 * 2. `com.miui.contentextension.utils.AppsUtils.openGlobalSearch(Context, String, String)V`:
 *    redirects Portal text search away from Xiaomi QuickSearchBox (`qsb://query?...`) to a clean
 *    browser search URL (honoring custom search engine URL if configured, defaulting to Bing).
 * 3. `com.miui.contentextension.utils.AppsUtils.startActivity(Context, Intent)V`:
 *    unwraps any residual `mibrowser://` wrapper or `com.android.browser` package lock.
 */
class ContentExtensionHookStrategy : HookStrategy {
    override val id: String = "ecosystem_contentextension"
    override val targetPackage: String = PKG_CONTENTEXTENSION
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.hyperAi.portalOpenInAnyBrowser) {
            return handles
        }

        val appsUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.contentextension.utils.AppsUtils",
            module
        ) ?: return handles

        // 1. AppsUtils.getIntentWithBrowser(String): Intent
        ReflectHelper.findMethodExactOrR8(appsUtilsCls, "getIntentWithBrowser", String::class.java)
            ?.takeIf { it.returnType == Intent::class.java }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_get_intent_with_browser", m) { chain ->
                    if (config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser) {
                        val rawUrl = chain.getArg(0) as? String
                        val normalized = normalizeHttpUrl(rawUrl)
                        if (normalized != null) {
                            return@hookSafe buildStandardBrowserIntent(normalized)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

        // 2. AppsUtils.openGlobalSearch(Context, String words, String injectorPkg): void
        ReflectHelper.findMethodExactOrR8(
            appsUtilsCls,
            "openGlobalSearch",
            Context::class.java,
            String::class.java,
            String::class.java
        )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_open_global_search", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.portalOpenInAnyBrowser) {
                    val ctx = chain.getArg(0) as? Context
                    val words = (chain.getArg(1) as? String)?.trim()
                    if (ctx != null && !words.isNullOrEmpty()) {
                        val template = config.system.hyperAi.xiaoaiCustomSearchEngineUrl.trim()
                            .ifEmpty { config.system.shareSearchNfc.searchCustomEngineUrl.trim() }
                            .ifEmpty { DEFAULT_PORTAL_SEARCH_TEMPLATE }
                        val searchUrl = formatSearchUrl(template, words)
                        val openIntent = buildStandardBrowserIntent(searchUrl)
                        val launched = runCatching {
                            ctx.startActivity(openIntent)
                            true
                        }.getOrDefault(false)
                        if (launched) {
                            return@hookSafe null
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. AppsUtils.startActivity(Context, Intent): unwrap any mibrowser:// or com.android.browser lock
        ReflectHelper.findMethodExactOrR8(
            appsUtilsCls,
            "startActivity",
            Context::class.java,
            Intent::class.java
        )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookBefore(module, "${id}_start_activity_unwrap", m) { chain ->
                if (!config.moduleEnabled || !config.system.hyperAi.portalOpenInAnyBrowser) {
                    return@hookBefore
                }
                val intent = chain.getArg(1) as? Intent ?: return@hookBefore
                unwrapMiBrowserIntent(intent)
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun unwrapMiBrowserIntent(intent: Intent) {
        val dataStr = intent.dataString
        if (!dataStr.isNullOrEmpty() && dataStr.startsWith("mibrowser://", ignoreCase = true)) {
            val webUrl = runCatching { Uri.parse(dataStr).getQueryParameter("web_url") }.getOrNull()
            val normalized = normalizeHttpUrl(webUrl)
            if (normalized != null) {
                intent.action = Intent.ACTION_VIEW
                intent.data = Uri.parse(normalized)
                intent.setPackage(null)
                intent.component = null
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return
            }
        }
        val scheme = intent.scheme?.lowercase()
        if ((scheme == "http" || scheme == "https") &&
            (intent.getPackage() == PKG_MI_BROWSER || intent.component?.packageName == PKG_MI_BROWSER)
        ) {
            intent.setPackage(null)
            intent.component = null
            intent.addCategory(Intent.CATEGORY_BROWSABLE)
        }
    }

    private fun normalizeHttpUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("mibrowser://", ignoreCase = true)) {
            val inner = runCatching { Uri.parse(trimmed).getQueryParameter("web_url") }.getOrNull()
            return normalizeHttpUrl(inner)
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        if (!trimmed.contains("://") && trimmed.contains('.')) {
            return "https://$trimmed"
        }
        return null
    }

    private fun buildStandardBrowserIntent(url: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("activity_resizeable", true)
        }
    }

    private fun formatSearchUrl(template: String, query: String): String {
        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrDefault(Uri.encode(query))
        return if (template.contains("%s")) {
            template.replace("%s", encoded)
        } else {
            "$template$encoded"
        }
    }

    private companion object {
        const val DEFAULT_PORTAL_SEARCH_TEMPLATE = "https://www.bing.com/search?q=%s"
    }
}
