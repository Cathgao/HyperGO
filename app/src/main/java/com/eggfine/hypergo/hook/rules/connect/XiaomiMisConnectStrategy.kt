package com.eggfine.hypergo.hook.rules.connect

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import java.lang.reflect.Modifier

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) Xiaomi MIS cross-device interconnection
 * gate unlock (region alignment, forced team-upgrade suppression, and relay enablement)
 * for `com.xiaomi.mis`.
 *
 * Bytecode-verified against `_refs/com.xiaomi.mis.apk` (intentionally preserving cryptographic
 * SHA-256 caller verification in `MisSecurityManager` / `CallProvider`):
 * - `O0.s` (`TrustedDeviceManager`, DexKit fallback): normalizes `PropBuildRegion` (ordinal 11)
 *   to `"cn"` so cross-region paired devices remain discoverable.
 * - `p105r1.G` (`TeamUpgradeUtils`, DexKit fallback): `e() -> true` (`isMinLyraInstalled`),
 *   `f(String, long) -> false` (`isVersionLowerThanMin`), and `g(int) -> false`
 *   (`checkNeedTeamUpgrade`) so forced MiMarket upgrade prompts never block interconnection.
 * - `com.xiaomi.mis.device.c` (`DeviceUtils`): `i() -> true` on non-car devices so
 *   `HealthSubSystemUtils` and `MirrorUtils` always trigger `isRelayEnable` handshake.
 * - `p130v2.w` (`OsUtil`, DexKit fallback): `r() -> false`, `s() -> false`, `t()`/`u()`/`v() -> "CN"`.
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

        // 1. TrustedDeviceManager (Tier-1: O0.s, DexKit fallback) -> normalize PropBuildRegion to "cn"
        resolveTrustedDeviceManagerClass(classLoader)?.let { tdmCls ->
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

        // 2. TeamUpgradeUtils (Tier-1: p105r1.G, DexKit fallback) -> prevent forced upgrade blocking
        resolveTeamUpgradeUtilsClass(classLoader)?.let { upgCls ->
            ReflectHelper.findMethodExactOrR8(upgCls, "e")?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_team_upgrade_min_lyra", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                upgCls,
                "f",
                String::class.java,
                Long::class.javaPrimitiveType!!
            )?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_team_upgrade_ver_low", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        false
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                upgCls,
                "g",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_team_upgrade_check", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        false
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. DeviceUtils (com.xiaomi.mis.device.c): i() -> true on non-car devices for relay init
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.mis.device.c")?.let { devCls ->
            ReflectHelper.findMethodExactOrR8(devCls, "i")?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_device_is_phone_relay", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        val isCar = runCatching {
                            ReflectHelper.invokeStaticMethod(devCls, "h") as? Boolean
                        }.getOrNull() == true
                        if (!isCar) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. OsUtil (Tier-1: p130v2.w, DexKit fallback) -> CN region / non-international
        resolveMisOsUtilClass(classLoader)?.let { osUtilCls ->
            for (boolMethod in listOf("r", "s")) {
                ReflectHelper.findMethodExactOrR8(osUtilCls, boolMethod)?.let { m ->
                    if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_osutil_intl_$boolMethod", m) { chain ->
                            if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                                return@hookSafe chain.proceed()
                            }
                            false
                        }?.let { handles.add(it) }
                    }
                }
            }
            for (strMethod in listOf("t", "u", "v")) {
                ReflectHelper.findMethodExactOrR8(osUtilCls, strMethod)?.let { m ->
                    if (Modifier.isStatic(m.modifiers) && m.returnType == String::class.java) {
                        ReflectHelper.hookSafe(module, "${id}_osutil_region_$strMethod", m) { chain ->
                            if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                                return@hookSafe chain.proceed()
                            }
                            "CN"
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        return handles
    }

    private fun resolveTrustedDeviceManagerClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "O0.s")?.let { cls ->
            if (cls.declaredMethods.any {
                    it.returnType == String::class.java &&
                        it.parameterCount == 3 &&
                        it.parameterTypes[0] == String::class.java &&
                        it.parameterTypes[1] == Int::class.javaPrimitiveType
                }
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mis_trusted_device_mgr_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "TrustedDeviceManager",
                            "setNetworkingType networkingTypes:"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolvePropBuildRegionOrdinal(classLoader: ClassLoader): Int {
        ReflectHelper.loadClassOrNull(classLoader, "O0.t")?.let { enumCls ->
            val prop = enumCls.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == "PropBuildRegion" } as? Enum<*>
            if (prop != null) return prop.ordinal
        }
        return 11
    }

    private fun resolveTeamUpgradeUtilsClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "p105r1.G")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "g", Int::class.javaPrimitiveType!!)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mis_team_upgrade_utils_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "TeamUpgradeUtils",
                            "the mis team upgrade service is disabled",
                            "there are no any packages need team upgrade"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveMisOsUtilClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "p130v2.w")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "v")?.returnType == String::class.java &&
                ReflectHelper.findMethodExactOrR8(cls, "r")?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mis_os_util_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "OsUtil",
                            "getRegion Exception: ",
                            "IS_INTERNATIONAL_BUILD"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }
}
