package com.eggfine.hypergo.hook.rules.connect

import com.eggfine.hypergo.hook.compat.MisTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * What connects devices with each other (`com.xiaomi.mis`). The check of who calls it, by SHA-256, stays as it is.
 * - `TrustedDeviceManager`: devices of other regions count as Chinese, so that they are found.
 * - `TeamUpgradeUtils`: an app that is too old does not block everything until it is updated.
 * - `DeviceUtils`: is a phone unless it is a car, which `HealthSubSystemUtils` and `MirrorUtils` need for the handshake.
 * - `OsUtil`: the region is China.
 *
 * What goes by another name in every version stands in [MisTargets].
 */
class XiaomiMisConnectStrategy : HookStrategy {
    override val id: String = "xiaomi_mis_connect_unlock"
    override val targetPackage: String = "com.xiaomi.mis"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. TrustedDeviceManager -> normalize PropBuildRegion to "cn"
        MisTargets.devices.find(classLoader)?.let { tdmCls ->
            val propBuildRegionOrdinal = resolvePropBuildRegionOrdinal(classLoader)
            val getPropMethod = tdmCls.declaredMethods.firstOrNull { m ->
                m.returnType == String::class.java &&
                    m.parameterCount == 3 &&
                    m.parameterTypes[0] == String::class.java &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType
            }?.apply { isAccessible = true }

            getPropMethod?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_tdm_build_region", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe orig
                    }
                    val propId = (chain.args.getOrNull(1) as? Number)?.toInt() ?: -1
                    if (propId == propBuildRegionOrdinal) {
                        return@hookSafe "cn"
                    }
                    orig
                }?.let { handles.add(it) }
            }
        }

        // 2. TeamUpgradeUtils -> prevent forced upgrade blocking
        MisTargets.hasSmallConnect.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_team_upgrade_min_lyra", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                true
            }?.let { handles.add(it) }
        }
        MisTargets.isOlderThan.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_team_upgrade_ver_low", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                false
            }?.let { handles.add(it) }
        }
        MisTargets.hasOldApps.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_team_upgrade_check", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                false
            }?.let { handles.add(it) }
        }

        // 3. DeviceUtils -> a phone on non-car devices for relay init
        MisTargets.isPhone.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_device_is_phone_relay", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                val isCar = runCatching {
                    ReflectHelper.invokeStaticMethod(m.declaringClass, "h") as? Boolean
                }.getOrNull() == true
                if (!isCar) true else chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. OsUtil -> CN region / non-international
        for (m in listOfNotNull(MisTargets.isGlobal.find(classLoader), MisTargets.isGlobalToo.find(classLoader))) {
            ReflectHelper.hookSafe(module, "${id}_osutil_intl_${m.name}", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                false
            }?.let { handles.add(it) }
        }
        for (m in listOfNotNull(MisTargets.region.find(classLoader)) + MisTargets.regionsFrom.find(classLoader).orEmpty()) {
            ReflectHelper.hookSafe(module, "${id}_osutil_region_${m.name}", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                    return@hookSafe chain.proceed()
                }
                "CN"
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun resolvePropBuildRegionOrdinal(classLoader: ClassLoader): Int {
        MisTargets.properties.find(classLoader)?.let { enumCls ->
            val prop = enumCls.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == "PropBuildRegion" } as? Enum<*>
            if (prop != null) return prop.ordinal
        }
        return 11
    }

}
