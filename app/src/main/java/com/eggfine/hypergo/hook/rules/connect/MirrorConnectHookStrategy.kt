package com.eggfine.hypergo.hook.rules.connect

import android.os.Bundle
import com.eggfine.hypergo.hook.compat.MirrorTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Other screens (`com.xiaomi.mirror`):
 * - `SynergySdkHelper`, `CarCloudConfig` and `MiCloudUtils` accept every app.
 * - `RelayAppMessageGenerator`: every app can have its own screen and be pinned, and none hides its icon.
 * - `LyraServiceManager`: devices of another region count as the same, so `sku_isolation_confirmed` stays `false`.
 * - `CallProvider`: a Mac can be a second screen.
 *
 * What goes by another name in every version stands in [MirrorTargets].
 */
class MirrorConnectHookStrategy : HookStrategy {
    override val id: String = "mirror_connect_os4_unlock"
    override val targetPackage: String = "com.xiaomi.mirror"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.connectAudio.hcUnlockMirrorCastAndClipboard

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. SynergySdkHelper
        MirrorTargets.canSend.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_synergy_send_app", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                val pkg = chain.args.getOrNull(0) as? String
                if (!pkg.isNullOrBlank()) true else chain.proceed()
            }?.let { handles.add(it) }
        }
        MirrorTargets.canSendToPhone.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_synergy_send_app_phone", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                val pkg = chain.args.getOrNull(0) as? String
                if (!pkg.isNullOrBlank()) true else chain.proceed()
            }?.let { handles.add(it) }
        }

        // 2. CarCloudConfig
        for ((name, target) in listOf("c" to MirrorTargets.hasCarScreen, "d" to MirrorTargets.hasCarPin, "e" to MirrorTargets.needsCarIcon)) {
            target.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_car_cloud_$name", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. MiCloudUtils
        MirrorTargets.hasScreen.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_micloud_subscreen", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                val pkg = chain.args.getOrNull(0) as? String
                if (!pkg.isNullOrBlank()) true else chain.proceed()
            }?.let { handles.add(it) }
        }

        MirrorTargets.hasOldScreen.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_micloud_subscreen_old", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                val pkg = chain.args.getOrNull(0) as? String
                if (!pkg.isNullOrBlank()) true else chain.proceed()
            }?.let { handles.add(it) }
        }

        MirrorTargets.hasScreenVersion.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_micloud_subscreen_ver", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                val pkg = chain.args.getOrNull(0) as? String
                if (!pkg.isNullOrBlank()) true else chain.proceed()
            }?.let { handles.add(it) }
        }

        MirrorTargets.isBlocked.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_micloud_blacklist", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                false
            }?.let { handles.add(it) }
        }

        // 4. RelayAppMessageGenerator -> supportSubScreen = true, supportPin = true, isHideIcon = false
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.mirror.message.RelayAppMessageGenerator"
        )?.let { genCls ->
            for (methodName in listOf("generateCustomRelayAppMsg", "generateNormalRelayAppMsg")) {
                ReflectHelper.findAllMethodsByNameOrR8(genCls, methodName).forEachIndexed { idx, m ->
                    ReflectHelper.hookAfter(module, "${id}_${methodName}_$idx", m) { _, result ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookAfter
                        }
                        if (result != null) {
                            ReflectHelper.setFieldValue(result, "supportSubScreen", true)
                            ReflectHelper.setFieldValue(result, "supportPin", true)
                            ReflectHelper.setFieldValue(result, "isHideIcon", false)
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 5. LyraServiceManager -> bypass region/SKU isolation
        // What the others pass on, so that sku_isolation_confirmed passes, too
        MirrorTargets.compareRegion.find(classLoader)?.let { vMethod ->
            val resultHolderCtor = runCatching {
                vMethod.returnType.getDeclaredConstructor(
                    Boolean::class.javaPrimitiveType!!,
                    Boolean::class.javaPrimitiveType!!
                ).apply { isAccessible = true }
            }.getOrNull()
            if (resultHolderCtor != null) {
                ReflectHelper.hookSafe(module, "${id}_lyra_same_region_v", vMethod) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    resultHolderCtor.newInstance(true, false)
                }?.let { handles.add(it) }
            }
        }

        // Belt-and-suspenders on the others
        MirrorTargets.isServiceInRegion.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_lyra_same_region_g", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }
        for (m in MirrorTargets.areInRegion.find(classLoader).orEmpty() + listOfNotNull(MirrorTargets.isSameRegion.find(classLoader))) {
            ReflectHelper.hookSafe(module, "${id}_lyra_same_region_${m.name}", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }

        // 6. CallProvider.call(String, String, Bundle) -> isSupportMacSidecar returns enable = true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.mirror.provider.CallProvider"
        )?.let { providerCls ->
            ReflectHelper.findMethodExactOrR8(
                providerCls,
                "call",
                String::class.java,
                String::class.java,
                Bundle::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_call_provider_sidecar", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe orig
                    }
                    val method = chain.args.getOrNull(0) as? String
                    if (method == "isSupportMacSidecar") {
                        val bundle = (orig as? Bundle) ?: Bundle()
                        bundle.putBoolean("enable", true)
                        return@hookSafe bundle
                    }
                    orig
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

}
