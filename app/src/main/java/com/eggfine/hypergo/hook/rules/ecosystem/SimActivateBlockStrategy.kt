package com.eggfine.hypergo.hook.rules.ecosystem

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.eggfine.hypergo.hook.compat.SimActivateTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_SIMACTIVATE = "com.xiaomi.simactivate.service"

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

        // 1. ActivateServiceBinder
        SimActivateTargets.start.find(classLoader)?.let { m ->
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

        // 2. SimActivateExecutor
        SimActivateTargets.submit.find(classLoader)?.let { m ->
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

        // 3. MiuiSysImpl: hard firewall blocking outgoing activation SMS on SIM 2 roaming
        SimActivateTargets.sendSms.find(classLoader)?.let { m ->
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

        // 5. ActivateNotification: suppress SIM 2 roaming notifications
        SimActivateTargets.showForCard.find(classLoader)?.let { m ->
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

        SimActivateTargets.showForAll.find(classLoader)?.let { m ->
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
