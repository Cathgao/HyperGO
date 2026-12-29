package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.Locale
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Method
import java.lang.reflect.Modifier

private const val APPS_HOLD_MS = 3000L

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) CarWith 4.0 full-app projection,
 * car model blacklist / cloud control bypass, and custom resolution + 60 FPS unlock
 * for `com.miui.carlink`.
 *
 * Bytecode-verified against `_refs/com.miui.carlink.apk`:
 * 1. `connectAudio.carWithUnlockAllApps`:
 *    - `com.carwith.common.utils.d0` (`CarThirdAppsMgr`, DexKit fallback):
 *      `q(String) -> true`, `s(String, String) -> true`, `i0(String, long) -> false`,
 *      `n(String, long) -> true`, `k0(String) -> true`, `e0(String, boolean) -> true`, and
 *      `P()` / `Q(int)` dynamically append launchable installed apps as `AppWhiteItem`.
 *    - `com.carwith.common.bean.CloudControlBean.getAppBlackList() -> emptyList()`.
 *    - `com.carwith.common.utils.a2` (`MiuiCarServiceReflector`, DexKit fallback):
 *      `c0(Bundle)` augments window-cast whitelist bundles with launchable packages.
 * 2. `connectAudio.carWithBypassModelAndCloud`:
 *    - `com.carwith.common.bean.CloudControlBean.getCarModelBlackList() -> emptyList()` &
 *      `getAppBlackList() -> emptyList()`.
 *    - `com.carwith.common.utils.d0`: skips `f(List, String)` (car model blacklist filter),
 *      `l()` (MiCar model removal filter), and `u0(List)` (`com.xtc.watch` removal).
 * 3. `connectAudio.carWithUnlockResAndFps`:
 *    - `com.carwith.launcher.settings.phone.preference.CustomResolutionFormPreference.z(String, TextView)`:
 *      widens accepted even resolution range from `480..2560` to `320..4096`.
 *    - `com.carwith.common.utils.f0` (`CastFrameRateLimiter`, DexKit fallback): lifts `d() >= 60L`,
 *      `e() >= 60`, `f() -> false`, `h(int) >= 60`, and `x(int, VirtualDisplay)` >= 60.
 *    - `com.miui.carlink.castfwk.CastController`: `getUserLimitedFPSForCodec() >= 60L`,
 *      `isUsingCodecLimitedFPS() -> false`, `isUsingLimitedFPSMonitor() -> false`, and
 *      `relayUserSetLimitedFPS(int)` lifts `< 60` caps to `60`.
 *    - `net.easyconn.carman.utils.EcFps.value() >= 60`.
 */
class CarWithHookStrategy : HookStrategy {
    override val id: String = "carwith_4_unlock"
    override val targetPackage: String = "com.miui.carlink"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.connectAudio.isCarWithActive()

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ca = config.system.connectAudio

        val thirdAppsMgrCls = if (ca.carWithUnlockAllApps || ca.carWithBypassModelAndCloud) {
            resolveCarThirdAppsMgrClass(classLoader)
        } else {
            null
        }
        val cloudBeanCls = if (ca.carWithUnlockAllApps || ca.carWithBypassModelAndCloud) {
            ReflectHelper.loadClassOrNull(classLoader, "com.carwith.common.bean.CloudControlBean")
        } else {
            null
        }

        if (ca.carWithUnlockAllApps) {
            installAllAppsUnlockHooks(module, classLoader, config, thirdAppsMgrCls, cloudBeanCls, handles)
        }
        if (ca.carWithBypassModelAndCloud) {
            installModelAndCloudBypassHooks(module, config, thirdAppsMgrCls, cloudBeanCls, handles)
        }
        if (ca.carWithUnlockResAndFps) {
            installResAndFpsUnlockHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installAllAppsUnlockHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        thirdAppsMgrCls: Class<*>?,
        cloudBeanCls: Class<*>?,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        if (thirdAppsMgrCls != null) {
            // Whitelist checks: q(String) & s(String, String) -> true
            ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, "q", String::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_third_apps_q", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(0) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                thirdAppsMgrCls,
                "s",
                String::class.java,
                String::class.java
            )?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_third_apps_s", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(0) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }

            // Blacklist check: i0(String, long) -> false
            resolveCarThirdAppsMethod(
                classLoader,
                thirdAppsMgrCls,
                tier1Name = "i0",
                cacheKey = "carwith_is_on_blacklist_m",
                paramTypes = arrayOf(String::class.java, Long::class.javaPrimitiveType!!),
                paramNames = listOf("java.lang.String", "long"),
                anchorString = "isOnTheBlacklist: Parameters of the abnormal"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_blacklist", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }

            // Version check: n(String, long) -> true
            resolveCarThirdAppsMethod(
                classLoader,
                thirdAppsMgrCls,
                tier1Name = "n",
                cacheKey = "carwith_check_version_m",
                paramTypes = arrayOf(String::class.java, Long::class.javaPrimitiveType!!),
                paramNames = listOf("java.lang.String", "long"),
                anchorString = " is an unsupported app"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_version", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            // Support & availability checks: k0(String) & e0(String, boolean)
            ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, "k0", String::class.java)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_third_apps_support", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(0) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
            resolveCarThirdAppsMethod(
                classLoader,
                thirdAppsMgrCls,
                tier1Name = "e0",
                cacheKey = "carwith_is_available_app_m",
                paramTypes = arrayOf(String::class.java, Boolean::class.javaPrimitiveType!!),
                paramNames = listOf("java.lang.String", "boolean"),
                anchorString = "isAvailableTheApp: context or pkgName is empty"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_available", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (pkg.isNullOrBlank()) return@hookSafe chain.proceed()
                    val ctx = findContextFromObject(chain.thisObject, thirdAppsMgrCls)
                    if (ctx != null) {
                        isPackageInstalled(ctx.packageManager, pkg)
                    } else {
                        true
                    }
                }?.let { handles.add(it) }
            }

            // Augment P() & Q(int) returned List<AppWhiteItem> with all installed launchable apps
            val appWhiteItemCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.carwith.common.bean.AppWhiteItem"
            )
            if (appWhiteItemCls != null) {
                ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, "P")?.let { m ->
                    if (List::class.java.isAssignableFrom(m.returnType)) {
                        ReflectHelper.hookSafe(module, "${id}_third_apps_all_white_p", m) { chain ->
                            val orig = chain.proceed()
                            if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                                return@hookSafe orig
                            }
                            augmentWhiteItemList(orig, chain.thisObject, thirdAppsMgrCls, appWhiteItemCls)
                        }?.let { handles.add(it) }
                    }
                }
                ReflectHelper.findMethodExactOrR8(
                    thirdAppsMgrCls,
                    "Q",
                    Int::class.javaPrimitiveType!!
                )?.let { m ->
                    if (List::class.java.isAssignableFrom(m.returnType)) {
                        ReflectHelper.hookSafe(module, "${id}_third_apps_all_white_q", m) { chain ->
                            val orig = chain.proceed()
                            if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                                return@hookSafe orig
                            }
                            augmentWhiteItemList(orig, chain.thisObject, thirdAppsMgrCls, appWhiteItemCls)
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // CloudControlBean.getAppBlackList() -> emptyList()
        if (cloudBeanCls != null) {
            ReflectHelper.findMethodExactOrR8(cloudBeanCls, "getAppBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cloud_app_blacklist", m) { chain ->
                    if (!config.moduleEnabled ||
                        (!config.system.connectAudio.carWithUnlockAllApps &&
                            !config.system.connectAudio.carWithBypassModelAndCloud)
                    ) {
                        return@hookSafe chain.proceed()
                    }
                    emptyList<Any>()
                }?.let { handles.add(it) }
            }
        }

        // MiuiCarServiceReflector (Tier-1: com.carwith.common.utils.a2, DexKit fallback)
        resolveCarServiceReflectorClass(classLoader)?.let { reflectorCls ->
            ReflectHelper.findMethodExactOrR8(reflectorCls, "c0", Bundle::class.java)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_window_cast_whitelist", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookBefore
                    }
                    val bundle = chain.args.getOrNull(0) as? Bundle ?: return@hookBefore
                    val ctx = findContextFromObject(chain.thisObject, reflectorCls) ?: return@hookBefore
                    val launchablePkgs = queryLaunchablePackages(ctx.packageManager)
                    if (launchablePkgs.isEmpty()) return@hookBefore
                    for (key in bundle.keySet().toList()) {
                        @Suppress("DEPRECATION")
                        val value = bundle.get(key)
                        if (value is ArrayList<*> && value.all { it is String }) {
                            val merged = LinkedHashSet<String>()
                            value.forEach { item -> (item as? String)?.let { merged.add(it) } }
                            merged.addAll(launchablePkgs)
                            bundle.putStringArrayList(key, ArrayList(merged))
                        }
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installModelAndCloudBypassHooks(
        module: XposedModule,
        config: HookConfigStore,
        thirdAppsMgrCls: Class<*>?,
        cloudBeanCls: Class<*>?,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        if (cloudBeanCls != null) {
            ReflectHelper.findMethodExactOrR8(cloudBeanCls, "getCarModelBlackList")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cloud_model_blacklist", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                        return@hookSafe chain.proceed()
                    }
                    emptyList<Any>()
                }?.let { handles.add(it) }
            }
            if (!config.system.connectAudio.carWithUnlockAllApps) {
                ReflectHelper.findMethodExactOrR8(cloudBeanCls, "getAppBlackList")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_cloud_model_app_blacklist", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                            return@hookSafe chain.proceed()
                        }
                        emptyList<Any>()
                    }?.let { handles.add(it) }
                }
            }
        }

        if (thirdAppsMgrCls != null) {
            // Skip car model blacklist app filter f(List, String)
            ReflectHelper.findMethodExactOrR8(
                thirdAppsMgrCls,
                "f",
                List::class.java,
                String::class.java
            )?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_skip_model_filter_f", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                            return@hookSafe chain.proceed()
                        }
                        null
                    }?.let { handles.add(it) }
                }
            }

            // Skip MiCar model removal filter l()
            ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, "l")?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_skip_micar_filter_l", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                            return@hookSafe chain.proceed()
                        }
                        null
                    }?.let { handles.add(it) }
                }
            }

            // Skip hardcoded package removal u0(List)
            ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, "u0", List::class.java)?.let { m ->
                if (m.returnType == Void.TYPE) {
                    ReflectHelper.hookSafe(module, "${id}_skip_hardcoded_filter_u0", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                            return@hookSafe chain.proceed()
                        }
                        null
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    private fun installResAndFpsUnlockHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. CustomResolutionFormPreference.z(String, TextView) -> widen range 320..4096 (even)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.carwith.launcher.settings.phone.preference.CustomResolutionFormPreference"
        )?.let { prefCls ->
            val validateMethod = ReflectHelper.findMethodExactOrR8(
                prefCls,
                "z",
                String::class.java,
                TextView::class.java
            ) ?: prefCls.declaredMethods.firstOrNull { m ->
                m.returnType == Int::class.javaPrimitiveType &&
                    m.parameterTypes.contentEquals(arrayOf(String::class.java, TextView::class.java))
            }?.apply { isAccessible = true }

            validateMethod?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_custom_res_range", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                        return@hookSafe chain.proceed()
                    }
                    val input = chain.args.getOrNull(0) as? String ?: ""
                    val errorView = chain.args.getOrNull(1) as? TextView
                    if (input.isEmpty()) {
                        errorView?.visibility = View.GONE
                        return@hookSafe 0
                    }
                    val parsed = input.toIntOrNull()
                    if (parsed != null && parsed in 320..4096 && parsed % 2 == 0) {
                        errorView?.visibility = View.GONE
                        return@hookSafe parsed
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. CastFrameRateLimiter (Tier-1: com.carwith.common.utils.f0, DexKit fallback)
        resolveFrameRateLimiterClass(classLoader)?.let { fpsCls ->
            ReflectHelper.findMethodExactOrR8(fpsCls, "d")?.let { m ->
                if (m.returnType == Long::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_fps_limiter_d", m) { chain ->
                        val orig = chain.proceed()
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                            return@hookSafe orig
                        }
                        val v = (orig as? Number)?.toLong() ?: 0L
                        if (v < 60L) 60L else orig
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(fpsCls, "e")?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_fps_limiter_e", m) { chain ->
                        val orig = chain.proceed()
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                            return@hookSafe orig
                        }
                        val v = (orig as? Number)?.toInt() ?: 0
                        if (v < 60) 60 else orig
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(fpsCls, "f")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_fps_limiter_f", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                            return@hookSafe chain.proceed()
                        }
                        false
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                fpsCls,
                "h",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_fps_limiter_sf", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                            return@hookSafe chain.proceed()
                        }
                        val req = (chain.args.getOrNull(0) as? Number)?.toInt() ?: 0
                        if (req in 1..59) {
                            chain.proceed(arrayOf(60))
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                fpsCls,
                "x",
                Int::class.javaPrimitiveType!!,
                VirtualDisplay::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_fps_limiter_vd", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                        return@hookSafe chain.proceed()
                    }
                    val req = (chain.args.getOrNull(0) as? Number)?.toInt() ?: 0
                    if (req in 1..59) {
                        chain.proceed(arrayOf(60, chain.args.getOrNull(1)))
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. CastController FPS cap hooks
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.carlink.castfwk.CastController"
        )?.let { castCls ->
            ReflectHelper.findMethodExactOrR8(castCls, "getUserLimitedFPSForCodec")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cast_user_fps", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                        return@hookSafe orig
                    }
                    val v = (orig as? Number)?.toLong() ?: 0L
                    if (v < 60L) 60L else orig
                }?.let { handles.add(it) }
            }
            for (flagMethod in listOf("isUsingCodecLimitedFPS", "isUsingLimitedFPSMonitor")) {
                ReflectHelper.findMethodExactOrR8(castCls, flagMethod)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_cast_$flagMethod", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                            return@hookSafe chain.proceed()
                        }
                        false
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(
                castCls,
                "relayUserSetLimitedFPS",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cast_relay_fps", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                        return@hookSafe chain.proceed()
                    }
                    val req = (chain.args.getOrNull(0) as? Number)?.toInt() ?: 0
                    if (req in 1..59) {
                        chain.proceed(arrayOf(60))
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 4. EcFps.value() -> >= 60
        ReflectHelper.loadClassOrNull(classLoader, "net.easyconn.carman.utils.EcFps")?.let { ecFpsCls ->
            ReflectHelper.findMethodExactOrR8(ecFpsCls, "value")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ec_fps_value", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                        return@hookSafe orig
                    }
                    val v = (orig as? Number)?.toInt() ?: 0
                    if (v < 60) 60 else orig
                }?.let { handles.add(it) }
            }
        }
    }

    private fun resolveCarThirdAppsMgrClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "com.carwith.common.utils.d0")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(
                    cls,
                    "i0",
                    String::class.java,
                    Long::class.javaPrimitiveType!!
                ) != null && ReflectHelper.findMethodExactOrR8(cls, "P") != null
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("carwith_third_apps_mgr_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "CarThirdAppsMgr",
                            "isAvailableTheApp: context or pkgName is empty",
                            "isOnTheBlacklist: Parameters of the abnormal"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveCarThirdAppsMethod(
        classLoader: ClassLoader,
        thirdAppsMgrCls: Class<*>,
        tier1Name: String,
        cacheKey: String,
        paramTypes: Array<Class<*>>,
        paramNames: List<String>,
        anchorString: String
    ): Method? {
        if (thirdAppsMgrCls.name == "com.carwith.common.utils.d0") {
            ReflectHelper.findMethodExactOrR8(thirdAppsMgrCls, tier1Name, *paramTypes)?.let { return it }
        }
        return DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(thirdAppsMgrCls.name)
                            .paramTypes(paramNames)
                            .returnType("boolean")
                            .usingStrings(anchorString)
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    private fun resolveCarServiceReflectorClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "com.carwith.common.utils.a2")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "c0", Bundle::class.java) != null) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("carwith_service_reflector_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "===mGetAppWindowCastWhiteList=",
                            "===mSetAppWindowCastWhiteList="
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveFrameRateLimiterClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "com.carwith.common.utils.f0")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "d")?.returnType == Long::class.javaPrimitiveType &&
                ReflectHelper.findMethodExactOrR8(cls, "f")?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("carwith_fps_limiter_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "CastFrameRateLimiter",
                            "Get the frame rate limit value set by the encoder. enter"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private class Apps(val list: List<Pair<String, String>>, val locale: Locale, val readAt: Long)

    @Volatile
    private var knownApps: Apps? = null

    /** The apps of the phone and their names. CarWith looks its list up many times in a row, so it holds for a moment. */
    private fun launchableApps(pm: PackageManager): List<Pair<String, String>>? {
        val now = SystemClock.elapsedRealtime()
        val locale = Locale.getDefault()
        knownApps?.let { if (now - it.readAt < APPS_HOLD_MS && it.locale == locale) return it.list }
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(launchIntent, 0) }.getOrNull() ?: return null
        val names = LinkedHashMap<String, String>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg.isBlank() || pkg in names) continue
            names[pkg] = runCatching { ri.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
        }
        return names.toList().also { knownApps = Apps(it, locale, now) }
    }

    private fun augmentWhiteItemList(
        orig: Any?,
        instance: Any?,
        thirdAppsMgrCls: Class<*>,
        appWhiteItemCls: Class<*>
    ): Any? {
        val rawList = orig as? List<*> ?: return orig
        val ctx = findContextFromObject(instance, thirdAppsMgrCls) ?: return orig
        val pm = ctx.packageManager ?: return orig
        val merged = ArrayList<Any>(rawList.size + 64)
        val existingPkgs = HashSet<String>(rawList.size + 64)
        var maxAppId = 0

        for (item in rawList) {
            if (item == null) continue
            merged.add(item)
            val pkg = ReflectHelper.invokeMethod(item, "getPackageName") as? String
            if (!pkg.isNullOrBlank()) existingPkgs.add(pkg)
            val appId = (ReflectHelper.invokeMethod(item, "getAppId") as? Number)?.toInt() ?: 0
            if (appId > maxAppId) maxAppId = appId
        }

        val ctor = runCatching {
            appWhiteItemCls.getDeclaredConstructor().apply { isAccessible = true }
        }.getOrNull() ?: return orig

        for ((pkg, label) in launchableApps(pm) ?: return orig) {
            if (pkg == targetPackage || !existingPkgs.add(pkg)) continue
            val item = runCatching { ctor.newInstance() }.getOrNull() ?: continue
            ReflectHelper.invokeMethod(item, "setPackageName", pkg)
            ReflectHelper.invokeMethod(item, "setAppName", label)
            ReflectHelper.invokeMethod(item, "setApplicationType", "other")
            ReflectHelper.invokeMethod(item, "setAppCategory", 6)
            ReflectHelper.invokeMethod(item, "setAppMode", 2)
            ReflectHelper.invokeMethod(item, "setCastType", 0)
            ReflectHelper.invokeMethod(item, "setVersionCode", 0L)
            maxAppId += 1
            ReflectHelper.invokeMethod(item, "setAppId", maxAppId)
            merged.add(item)
        }
        return merged
    }

    private fun findContextFromObject(instance: Any?, clazz: Class<*>): Context? {
        for (f in clazz.declaredFields) {
            if (!Context::class.java.isAssignableFrom(f.type)) continue
            f.isAccessible = true
            val v = runCatching {
                if (Modifier.isStatic(f.modifiers)) f.get(null) else instance?.let { f.get(it) }
            }.getOrNull() as? Context
            if (v != null) return v
        }
        return ReflectHelper.currentApplication()
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching { pm.getPackageInfo(pkg, 0) != null }.getOrDefault(false)
    }

    private fun queryLaunchablePackages(pm: PackageManager): List<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull() ?: return emptyList()
        return list.mapNotNull { it.activityInfo?.packageName }.filter { it.isNotBlank() && it != targetPackage }
    }
}
