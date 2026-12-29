package com.eggfine.hypergo.hook.rules.ecosystem

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.eggfine.hypergo.hook.compat.VoiceTriggerTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

private const val PKG_VOICETRIGGER = "com.miui.voicetrigger"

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

        // 1. The network check in UdkDefineActivity & WakeWordExternalService
        VoiceTriggerTargets.isOnline.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_net_check_true", m) { chain ->
                if (config.moduleEnabled && config.system.hyperAi.voiceTriggerOfflineEnroll) {
                    true
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. The check of the word in the cloud
        VoiceTriggerTargets.checkWord.find(classLoader)?.let { m ->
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
