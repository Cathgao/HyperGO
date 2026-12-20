package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.MatrixCursor
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.service.notification.StatusBarNotification
import android.view.View
import android.widget.TextView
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
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier

private val CONNECT_DEXKIT_EXCLUDE_PACKAGES = listOf(
    "android",
    "androidx",
    "com.airbnb",
    "com.alibaba",
    "com.bumptech",
    "com.google",
    "com.tencent",
    "io.reactivex",
    "kotlin",
    "kotlinx",
    "miuix",
    "okhttp3",
    "okio",
    "org.apache"
)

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
                returnType = "boolean",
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
                returnType = "boolean",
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
                returnType = "boolean",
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
        returnType: String,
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
                            .returnType(returnType)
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

        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(launchIntent, 0) }.getOrNull()
            ?: return orig

        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg.isBlank() || pkg == targetPackage || !existingPkgs.add(pkg)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: pkg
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
        return currentApplicationContext()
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

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) HyperConnect 4.0 Apple Watch notification
 * & focus filter unlock, MiLink cross-device app/camera/clipboard unlock, and Lebo (`com.hpplay`)
 * junk file blocking for `com.milink.service`.
 *
 * Bytecode-verified against `_refs/com.milink.service.apk`:
 * 1. `connectAudio.hcUnlockAppleWatchNotifFilter`:
 *    - `com.xiaomi.dist.notification.listener.handle.AppNotificationFilter.filter(StatusBarNotification) -> false`
 *    - `com.xiaomi.dist.notification.listener.handle.WatchDynamicIslandFilter`:
 *      `isIslandApp(String) -> true` & `isIslandNotification(StatusBarNotification) -> true`
 *    - `com.xiaomi.dist.notification.setting.watch.AppleWatchTopLevelStatusHelper`:
 *      `isNotificationPackage(Context, String) -> true` & `isDynamicIslandPackage(Context, String) -> true`
 *    - `com.xiaomi.dist.notification.listener.handle.NotificationHandler`:
 *      `isDeviceSupported(StatusBarNotification, DeviceSubInfo)` respects `deviceSwitch == 1` while lifting
 *      screen-on/unlocked and per-app subscription filters; `isNotificationValid(StatusBarNotification)`
 *      allows dual-app (`userId == 999`) notifications through.
 * 2. `connectAudio.hcUnlockMirrorCastAndClipboard`:
 *    - `com.xiaomi.mirror.synergy.MiuiSynergySdk`: `isSupportSendApp(Context, String)`,
 *      `isSupportSendApp(Context, String, String)`, `isSupportSendAppToPhone(Context, String)`,
 *      `isSupportTakePhoto(Context)`, `isSupportTakePhoto(Context, boolean)`, `isSupportMacSidecar(Context)`.
 *    - `com.xiaomi.dist.camera.kit.VirtualCameraClient`: `isSupportVirtualCamera(Context)` &
 *      `isSupportVirtualCameraService(Context) -> true`; `CameraPickerModel.isSupportCompose() -> true`.
 *    - `com.xiaomi.dist.universalclipboardservice.utils.LyraUtil.isSameRegionWithLocal(Context, String) -> true`
 *      and `com.xiaomi.dist.file.service.utils.LyraUtil.isSameRegionWithLocal(Context, String) -> true`.
 * 3. `connectAudio.hcBlockLeboJunkFiles`:
 *    - `com.hpplay.sdk.source.api.LelinkSourceSDK.enableSDCard(boolean)` -> forces `false`.
 *    - `com.hpplay.common.utils.ContextPath`: `initDirs(Context, int, String)` forces
 *      `key_sdcard_dir_enable = false`, while `makeDir(String[], String)` and `mkdirs(String)` block
 *      creating directories on external storage (`/sdcard` / `/storage/emulated/`).
 *    - `com.hpplay.sdk.source.log.LogCache.checkSdFileDir(String)` redirects external paths to app cache.
 */
class MiLinkAppleHookStrategy : HookStrategy {
    override val id: String = "milink_apple_watch_cast_lebo"
    override val targetPackage: String = "com.milink.service"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ca = config.system.connectAudio
        return ca.hcUnlockAppleWatchNotifFilter ||
            ca.hcUnlockMirrorCastAndClipboard ||
            ca.hcBlockLeboJunkFiles
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ca = config.system.connectAudio

        if (ca.hcUnlockAppleWatchNotifFilter) {
            installAppleWatchNotifFilterHooks(module, classLoader, config, handles)
        }
        if (ca.hcUnlockMirrorCastAndClipboard) {
            installMiLinkCastAndClipboardHooks(module, classLoader, config, handles)
        }
        if (ca.hcBlockLeboJunkFiles) {
            installBlockLeboJunkHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installAppleWatchNotifFilterHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. AppNotificationFilter.filter(StatusBarNotification) -> false
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.notification.listener.handle.AppNotificationFilter"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "filter",
                StatusBarNotification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aw_app_notif_filter", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }
        }

        // 2. WatchDynamicIslandFilter: isIslandApp & isIslandNotification
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.notification.listener.handle.WatchDynamicIslandFilter"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isIslandApp", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aw_island_app", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                cls,
                "isIslandNotification",
                StatusBarNotification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aw_island_notif", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                        return@hookSafe chain.proceed()
                    }
                    if (chain.args.getOrNull(0) != null) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. AppleWatchTopLevelStatusHelper: isNotificationPackage & isDynamicIslandPackage
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.notification.setting.watch.AppleWatchTopLevelStatusHelper"
        )?.let { cls ->
            for (methodName in listOf("isNotificationPackage", "isDynamicIslandPackage")) {
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    methodName,
                    Context::class.java,
                    String::class.java
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_aw_$methodName", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                            return@hookSafe chain.proceed()
                        }
                        val pkg = chain.args.getOrNull(1) as? String
                        if (!pkg.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. NotificationHandler: isDeviceSupported & isNotificationValid
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.notification.listener.handle.NotificationHandler"
        )?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "isDeviceSupported", 2)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aw_device_supported", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                        return@hookSafe chain.proceed()
                    }
                    val sbn = chain.args.getOrNull(0) as? StatusBarNotification
                    val deviceSubInfo = chain.args.getOrNull(1)
                    if (sbn == null || deviceSubInfo == null) return@hookSafe chain.proceed()
                    val deviceSwitch = (ReflectHelper.invokeMethod(deviceSubInfo, "getDeviceSwitch") as? Number)?.toInt()
                    if (deviceSwitch == 1) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                cls,
                "isNotificationValid",
                StatusBarNotification::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aw_notif_valid", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockAppleWatchNotifFilter) {
                        return@hookSafe orig
                    }
                    if (orig == true) return@hookSafe true
                    val sbn = chain.args.getOrNull(0) as? StatusBarNotification ?: return@hookSafe orig
                    val notif = sbn.notification ?: return@hookSafe orig
                    // Allow dual-app (user 999) notifications that carry real text and are not group summaries
                    if (sbn.user.hashCode() == 999 && (notif.flags and 512) == 0) {
                        val extras = notif.extras
                        val hasContent = extras != null && (
                            !extras.getCharSequence("android.title").isNullOrBlank() ||
                                !extras.getCharSequence("android.text").isNullOrBlank()
                            )
                        if (hasContent) return@hookSafe true
                    }
                    orig
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installMiLinkCastAndClipboardHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. MiuiSynergySdk: send app, take photo, Mac Sidecar
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.mirror.synergy.MiuiSynergySdk"
        )?.let { sdkCls ->
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportSendApp",
                Context::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_send_app_2", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(1) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportSendApp",
                Context::class.java,
                String::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_send_app_3", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(1) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportSendAppToPhone",
                Context::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_send_app_phone", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(1) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportTakePhoto",
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_take_photo_1", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportTakePhoto",
                Context::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_take_photo_2", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "isSupportMacSidecar",
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_synergy_mac_sidecar", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 2. VirtualCameraClient & CameraPickerModel camera continuity support
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.camera.kit.VirtualCameraClient"
        )?.let { camCls ->
            for (methodName in listOf("isSupportVirtualCamera", "isSupportVirtualCameraService")) {
                ReflectHelper.findMethodExactOrR8(camCls, methodName, Context::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_vcam_$methodName", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
        }
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.dist.camera.view.CameraPickerModel"
        )?.let { modelCls ->
            ReflectHelper.findMethodExactOrR8(modelCls, "isSupportCompose")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_vcam_compose", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 3. Universal Clipboard & DistFile cross-region LyraUtil.isSameRegionWithLocal -> true
        for ((tag, clsName) in listOf(
            "clipboard" to "com.xiaomi.dist.universalclipboardservice.utils.LyraUtil",
            "distfile" to "com.xiaomi.dist.file.service.utils.LyraUtil"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { lyraCls ->
                ReflectHelper.findMethodExactOrR8(
                    lyraCls,
                    "isSameRegionWithLocal",
                    Context::class.java,
                    String::class.java
                )?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_${tag}_same_region", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcUnlockMirrorCastAndClipboard) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
        }
    }

    private fun installBlockLeboJunkHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. LelinkSourceSDK.enableSDCard(boolean) -> force false
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.hpplay.sdk.source.api.LelinkSourceSDK"
        )?.let { sdkCls ->
            ReflectHelper.findMethodExactOrR8(
                sdkCls,
                "enableSDCard",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_lebo_disable_sdcard", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcBlockLeboJunkFiles) {
                        return@hookSafe chain.proceed()
                    }
                    chain.proceed(arrayOf(false))
                }?.let { handles.add(it) }
            }
        }

        // 2. ContextPath: initDirs, makeDir, mkdirs
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.hpplay.common.utils.ContextPath"
        )?.let { pathCls ->
            ReflectHelper.findMethodExactOrR8(
                pathCls,
                "initDirs",
                Context::class.java,
                Int::class.javaPrimitiveType!!,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_lebo_init_dirs", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcBlockLeboJunkFiles) {
                        return@hookBefore
                    }
                    val ctx = chain.args.getOrNull(0) as? Context ?: return@hookBefore
                    disableHpplaySdcardPreference(ctx)
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                pathCls,
                "makeDir",
                Array<String>::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_lebo_make_dir", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcBlockLeboJunkFiles) {
                        return@hookSafe chain.proceed()
                    }
                    val targetPath = chain.args.getOrNull(1) as? String
                    if (isExternalStoragePath(targetPath)) {
                        return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(pathCls, "mkdirs", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_lebo_mkdirs", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcBlockLeboJunkFiles) {
                        return@hookSafe chain.proceed()
                    }
                    val targetPath = chain.args.getOrNull(0) as? String
                    if (isExternalStoragePath(targetPath)) {
                        return@hookSafe null
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. LogCache.checkSdFileDir(String) -> redirect to private cache directory
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.hpplay.sdk.source.log.LogCache"
        )?.let { logCacheCls ->
            ReflectHelper.findMethodExactOrR8(
                logCacheCls,
                "checkSdFileDir",
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_lebo_log_cache_dir", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcBlockLeboJunkFiles) {
                        return@hookSafe chain.proceed()
                    }
                    val ctx = currentApplicationContext()
                    val privateDir = ctx?.cacheDir?.let { File(it, "hpplay_log_muted") }
                    if (privateDir != null) {
                        privateDir.absolutePath
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun disableHpplaySdcardPreference(context: Context) {
        runCatching {
            val prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(KEY_HPPLAY_SDCARD_DIR_ENABLE, true)) {
                prefs.edit().putBoolean(KEY_HPPLAY_SDCARD_DIR_ENABLE, false).apply()
            }
        }
    }

    private fun isExternalStoragePath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val normalized = path.trim()
        if (normalized.startsWith("/sdcard") ||
            normalized.startsWith("/storage/emulated") ||
            normalized.startsWith("/mnt/sdcard")
        ) {
            return true
        }
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrNull()
        return !extRoot.isNullOrBlank() && normalized.startsWith(extRoot)
    }

    companion object {
        private const val KEY_HPPLAY_SDCARD_DIR_ENABLE = "key_sdcard_dir_enable"
    }
}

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

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) HyperPhone AI call summary & prerequisite
 * unlock for `com.xiaomi.phone`.
 *
 * Bytecode-verified against `_refs/com.xiaomi.phone.apk` (HyperPhone):
 * - `com.xiaomi.phone.settings.AiCallStatusProvider.query(...)`: returns `condition_met = "true"`
 *   so AI Call, Quick Reply, and AI Call Summary gates are always satisfied.
 * - `com.xiaomi.phone.settings.AiCallSetting`: `l(AiCallSetting)` (`checkCondition`) and
 *   `m(AiCallSetting, Runnable)` (`checkPrerequisites`, DexKit fallback) return `true`.
 * - `k3.a` (CTA verifier, DexKit fallback): `a(Context) -> true`.
 * - `com.xiaomi.phone.settings.AiCallDetailActivity$AiCallDetailFragment`: `w(View)` (`setupHeader`,
 *   DexKit fallback) keeps the AI Call Summary card visible when summary text is present.
 */
class HyperPhoneRelayHookStrategy : HookStrategy {
    override val id: String = "hyperphone_apple_relay_ai_summary"
    override val targetPackage: String = "com.xiaomi.phone"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. AiCallStatusProvider.query -> condition_met = "true"
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallStatusProvider"
        )?.let { providerCls ->
            ReflectHelper.findMethodExactOrR8(
                providerCls,
                "query",
                Uri::class.java,
                Array<String>::class.java,
                String::class.java,
                Array<String>::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_status_query", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    val uri = chain.args.getOrNull(0) as? Uri
                    if (uri?.authority == "com.xiaomi.phone.ai_call_status" && uri.lastPathSegment == "check") {
                        return@hookSafe MatrixCursor(arrayOf("condition_met")).apply {
                            addRow(arrayOf("true"))
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. AiCallSetting.l(AiCallSetting) & m(AiCallSetting, Runnable) -> true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallSetting"
        )?.let { settingCls ->
            resolvePhoneMethod(
                classLoader,
                settingCls,
                tier1Name = "l",
                cacheKey = "phone_aicall_check_cond_m",
                paramTypes = arrayOf(settingCls),
                paramNames = listOf(settingCls.name),
                returnType = "boolean",
                anchorString = "checkCondition failed"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_check_condition", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }

            resolvePhoneMethod(
                classLoader,
                settingCls,
                tier1Name = "m",
                cacheKey = "phone_aicall_check_prereq_m",
                paramTypes = arrayOf(settingCls, Runnable::class.java),
                paramNames = listOf(settingCls.name, "java.lang.Runnable"),
                returnType = "boolean",
                anchorString = "checkPrerequisites: all conditions met"
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_aicall_check_prereq", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 3. CTA check helper (Tier-1: k3.a, DexKit fallback)
        resolveCtaHelperClass(classLoader)?.let { ctaCls ->
            ReflectHelper.findMethodExactOrR8(ctaCls, "a", Context::class.java)?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_aicall_cta_agreed", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. AiCallDetailActivity$AiCallDetailFragment.w(View) -> keep summary header visible
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.phone.settings.AiCallDetailActivity\$AiCallDetailFragment"
        )?.let { fragCls ->
            resolvePhoneMethod(
                classLoader,
                fragCls,
                tier1Name = "w",
                cacheKey = "phone_aicall_detail_setup_header_m",
                paramTypes = arrayOf(View::class.java),
                paramNames = listOf("android.view.View"),
                returnType = "void",
                anchorString = "setupSummary: mSummary="
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_aicall_detail_header", m) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.connectAudio.hcEnhanceAppleRelayAndAiSummary) {
                        return@hookAfter
                    }
                    val rootView = chain.args.getOrNull(0) as? View ?: return@hookAfter
                    val summaryText = ReflectHelper.getFieldValue<String>(chain.thisObject, "f2098x")
                    if (!summaryText.isNullOrBlank()) {
                        val res = rootView.resources
                        val pkg = rootView.context.packageName
                        val headerId = res.getIdentifier("header_summary", "id", pkg)
                        val tvId = res.getIdentifier("tv_summary", "id", pkg)
                        if (headerId != 0) {
                            rootView.findViewById<View>(headerId)?.visibility = View.VISIBLE
                        }
                        if (tvId != 0) {
                            rootView.findViewById<TextView>(tvId)?.apply {
                                text = summaryText
                                visibility = View.VISIBLE
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    private fun resolveCtaHelperClass(classLoader: ClassLoader): Class<*>? {
        ReflectHelper.loadClassOrNull(classLoader, "k3.a")?.let { cls ->
            if (ReflectHelper.findMethodExactOrR8(cls, "a", Context::class.java)
                    ?.returnType == Boolean::class.javaPrimitiveType
            ) {
                return cls
            }
        }
        val clsName = DexKitCacheManager.getOrFindClass("phone_aicall_cta_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(CONNECT_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "content://com.miui.voiceassist.cta/check",
                            "check_cta"
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolvePhoneMethod(
        classLoader: ClassLoader,
        targetCls: Class<*>,
        tier1Name: String,
        cacheKey: String,
        paramTypes: Array<Class<*>>,
        paramNames: List<String>,
        returnType: String,
        anchorString: String
    ): Method? {
        ReflectHelper.findMethodExactOrR8(targetCls, tier1Name, *paramTypes)?.let { return it }
        return DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(targetCls.name)
                            .paramTypes(paramNames)
                            .returnType(returnType)
                            .usingStrings(anchorString)
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }
}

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

private fun currentApplicationContext(): Context? {
    return runCatching {
        val atCls = Class.forName("android.app.ActivityThread")
        val method = atCls.getDeclaredMethod("currentApplication").apply { isAccessible = true }
        method.invoke(null) as? Context
    }.getOrNull()
}
