package com.eggfine.hypergo.hook.rules.connect

import android.os.Bundle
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
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) MirrorOS4 full-app cross-screen relay,
 * Mac Sidecar enablement, and PC Manager / clipboard region isolation bypass for `com.xiaomi.mirror`.
 *
 * Bytecode-verified against `_refs/com.xiaomi.mirror.apk`:
 * - `com.xiaomi.mirror.k0` (`SynergySdkHelper`, DexKit fallback):
 *   `D(String, String) -> true` (`isSupportSendApp`) & `E(String) -> true` (`isSupportSendAppToPhone`).
 * - `B2.a` (`CarCloudConfig`, DexKit fallback): `c(String)`, `d(String)`, `e(String) -> true`.
 * - `p013b4.d` (`MiCloudUtils`, DexKit fallback): `i(String) -> true` (`isSupportSubScreen`),
 *   `j(String) -> true` (`isSupportSubScreenOld`), `g(String) -> true`, `h(String) -> false`.
 * - `com.xiaomi.mirror.message.RelayAppMessageGenerator`: sets `supportSubScreen = true`,
 *   `supportPin = true`, and `isHideIcon = false` on generated `RelayAppMessage`.
 * - `p123p2.L` (`LyraServiceManager`, DexKit fallback): `G(BusinessServiceInfo, String)`, `H(String)`,
 *   `I(String, boolean)`, `J(String) -> true`, and `v(String, boolean) -> L$h(true, false)` so
 *   `sku_isolation_confirmed` stays `false`.
 * - `com.xiaomi.mirror.provider.CallProvider.call(...)`: returns `"enable" = true` for `isSupportMacSidecar`.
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

        // 1. SynergySdkHelper (Tier-1: com.xiaomi.mirror.k0, DexKit fallback)
        resolveSynergySdkHelperClass(classLoader)?.let { helperCls ->
            ReflectHelper.findMethodExactOrR8(
                helperCls,
                "D",
                String::class.java,
                String::class.java
            )?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_synergy_send_app", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(0) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            resolveMirrorMethod(
                classLoader,
                helperCls,
                tier1Name = "E",
                cacheKey = "mirror_send_app_to_phone_m",
                paramTypes = arrayOf(String::class.java),
                paramNames = listOf("java.lang.String"),
                returnType = "boolean",
                anchorString = "isSupportSendAppToPhone false"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_send_app_phone", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. CarCloudConfig (Tier-1: B2.a, DexKit fallback)
        resolveCarCloudConfigClass(classLoader)?.let { carCloudCls ->
            for (methodName in listOf("c", "d", "e")) {
                ReflectHelper.findMethodExactOrR8(carCloudCls, methodName, String::class.java)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_car_cloud_$methodName", m) { chain ->
                            if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                                return@hookSafe chain.proceed()
                            }
                            val pkg = chain.args.getOrNull(0) as? String
                            if (!pkg.isNullOrBlank()) true else chain.proceed()
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // 3. MiCloudUtils (Tier-1: p013b4.d, DexKit fallback)
        resolveMiCloudUtilsClass(classLoader)?.let { miCloudCls ->
            resolveMirrorMethod(
                classLoader,
                miCloudCls,
                tier1Name = "i",
                cacheKey = "mirror_is_support_subscreen_m",
                paramTypes = arrayOf(String::class.java),
                paramNames = listOf("java.lang.String"),
                returnType = "boolean",
                anchorString = "isSupportSubScreen: all app support"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_micloud_subscreen", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            resolveMirrorMethod(
                classLoader,
                miCloudCls,
                tier1Name = "j",
                cacheKey = "mirror_is_support_subscreen_old_m",
                paramTypes = arrayOf(String::class.java),
                paramNames = listOf("java.lang.String"),
                returnType = "boolean",
                anchorString = "isSupportSubScreenOld: all app support"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_micloud_subscreen_old", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(miCloudCls, "g", String::class.java)?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_micloud_subscreen_ver", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(0) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }

            ReflectHelper.findMethodExactOrR8(miCloudCls, "h", String::class.java)?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_micloud_blacklist", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        false
                    }?.let { handles.add(it) }
                }
            }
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

        // 5. LyraServiceManager (Tier-1: p123p2.L, DexKit fallback) -> bypass region/SKU isolation
        resolveLyraServiceManagerClass(classLoader)?.let { lyraCls ->
            // Hook v(String, boolean) -> L$h(true, false) so both G/H/I/J and sku_isolation_confirmed pass
            resolveMirrorMethod(
                classLoader,
                lyraCls,
                tier1Name = "v",
                cacheKey = "mirror_lyra_is_same_region_m",
                paramTypes = arrayOf(String::class.java, Boolean::class.javaPrimitiveType!!),
                paramNames = listOf("java.lang.String", "boolean"),
                returnType = null,
                anchorString = "isSameRegion deviceId:"
            )?.let { vMethod ->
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

            // Belt-and-suspenders on G/H/I/J boolean wrappers
            val businessInfoCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.xiaomi.continuity.networking.BusinessServiceInfo"
            )
            if (businessInfoCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    lyraCls,
                    "G",
                    businessInfoCls,
                    String::class.java
                )?.let { m ->
                    if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_lyra_same_region_g", m) { chain ->
                            if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                                return@hookSafe chain.proceed()
                            }
                            true
                        }?.let { handles.add(it) }
                    }
                }
            }
            for (name in listOf("H", "J")) {
                ReflectHelper.findMethodExactOrR8(lyraCls, name, String::class.java)?.let { m ->
                    if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_lyra_same_region_$name", m) { chain ->
                            if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                                return@hookSafe chain.proceed()
                            }
                            true
                        }?.let { handles.add(it) }
                    }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                lyraCls,
                "I",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_lyra_same_region_I", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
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

    private fun resolveSynergySdkHelperClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "com.xiaomi.mirror.k0")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "E", String::class.java)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mirror_synergy_sdk_helper_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "SynergySdkHelper",
                            "isSupportSendAppToPhone false"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveCarCloudConfigClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "B2.a")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "c", String::class.java)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mirror_car_cloud_config_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "CarCloudConfig",
                            "isSupportCarSubScreen: all app support"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveMiCloudUtilsClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "p013b4.d")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "i", String::class.java)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mirror_micloud_utils_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "MiCloudUtils",
                            "isSupportSubScreen: all app support",
                            "isSupportSubScreenOld: all app support"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveLyraServiceManagerClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "p123p2.L")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(
                    cls,
                    "v",
                    String::class.java,
                    Boolean::class.javaPrimitiveType!!
                ) != null
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("mirror_lyra_service_mgr_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "LyraServiceManager",
                            "isSameRegion deviceId:",
                            "service_device_filter ignored="
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveMirrorMethod(
        classLoader: ClassLoader,
        targetCls: Class<*>,
        tier1Name: String,
        cacheKey: String,
        paramTypes: Array<Class<*>>,
        paramNames: List<String>,
        returnType: String?,
        anchorString: String
    ): Method? {
        ReflectHelper.findMethodExactOrR8(targetCls, tier1Name, *paramTypes)?.let { return it }
        return DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val matcher = MethodMatcher.create()
                .declaredClass(targetCls.name)
                .paramTypes(paramNames)
                .usingStrings(anchorString)
            if (returnType != null) {
                matcher.returnType(returnType)
            }
            val md = bridge.findMethod(FindMethod.create().matcher(matcher)).firstOrNull()
                ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }
}
