package com.eggfine.hypergo.hook.rules.security

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Privacy toggle for HyperOS 4 MiTrustService (`com.xiaomi.trustservice`).
 *
 * Verified against HyperOS 4.0.6.0 `com.xiaomi.trustservice.apk`:
 * - `X0.b.getDeviceStatus(String, IMiDeviceStatusCallback, int, boolean)`
 */
class MiTrustServiceHookStrategy : HookStrategy {
    override val id: String = "mi_trust_service_privacy"
    override val targetPackage: String = "com.xiaomi.trustservice"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.security.blockMiTrustDeviceStatus
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(classLoader, "X0.b")?.let { cls ->
            ReflectHelper.findAllMethodsByNameOrR8(cls, "getDeviceStatus")
                .filter { it.parameterCount == 4 && it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_device_status", m) { chain ->
                        if (!config.moduleEnabled || !config.system.security.blockMiTrustDeviceStatus) {
                            return@hookSafe chain.proceed()
                        }
                        val deviceId = chain.getArg(0) as? String ?: ""
                        val callback = chain.getArg(1)
                        if (callback != null) {
                            runCatching {
                                val onResult = callback.javaClass.methods.firstOrNull {
                                    it.name == "onResult" && it.parameterCount == 3
                                }
                                onResult?.invoke(callback, deviceId, 4, "disabled by user")
                            }
                        }
                        null
                    }?.let { handles.add(it) }
                }
        }

        return handles
    }
}
