package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.eggfine.hypergo.hook.compat.CarWithTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.Locale

private const val APPS_HOLD_MS = 3000L

/**
 * CarWith (`com.miui.carlink`):
 * 1. `connectAudio.carWithUnlockAllApps`: `CarThirdAppsMgr` accepts every app that can be started and lists it, the cloud
 *    blocks none, and `Reflector` lets all of them cast a window.
 * 2. `connectAudio.carWithBypassModelAndCloud`: no apps are taken out for the model of the car, for cars of Xiaomi, or always.
 * 3. `connectAudio.carWithUnlockResAndFps`: even resolutions from 320 to 4096 instead of 480 to 2560, and at least 60 FPS from
 *    `CastFrameRateLimiter`, `CastController` and `EcFps`.
 *
 * What goes by another name in every version stands in [CarWithTargets].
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
            CarWithTargets.apps.find(classLoader)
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
            installModelAndCloudBypassHooks(module, classLoader, config, thirdAppsMgrCls, cloudBeanCls, handles)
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
            // Whitelist checks
            CarWithTargets.isAppListed.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_q", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            CarWithTargets.isAppListedAs.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_s", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            // Blacklist check
            CarWithTargets.isAppBlocked.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_blacklist", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }

            // Version check
            CarWithTargets.isAppNewEnough.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_version", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            // Support & availability checks
            CarWithTargets.isAppSupported.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_third_apps_support", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
            CarWithTargets.isAppAvailable.find(classLoader)?.let { m ->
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

            // Add all installed launchable apps to the lists
            val appWhiteItemCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.carwith.common.bean.AppWhiteItem"
            )
            if (appWhiteItemCls != null) {
                CarWithTargets.allowedApps.find(classLoader)?.let { m ->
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
                CarWithTargets.allowedAppsFor.find(classLoader)?.let { m ->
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

        // MiuiCarServiceReflector
        CarWithTargets.setCastApps.find(classLoader)?.let { m ->
            ReflectHelper.hookBefore(module, "${id}_window_cast_whitelist", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockAllApps) {
                    return@hookBefore
                }
                val bundle = chain.args.getOrNull(0) as? Bundle ?: return@hookBefore
                val ctx = findContextFromObject(chain.thisObject, m.declaringClass) ?: return@hookBefore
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

    private fun installModelAndCloudBypassHooks(
        module: XposedModule,
        classLoader: ClassLoader,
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
            // Skip car model blacklist app filter
            CarWithTargets.dropForModel.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_skip_model_filter_f", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                        return@hookSafe chain.proceed()
                    }
                    null
                }?.let { handles.add(it) }
            }

            // Skip MiCar model removal filter
            CarWithTargets.dropForOwnCars.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_skip_micar_filter_l", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                        return@hookSafe chain.proceed()
                    }
                    null
                }?.let { handles.add(it) }
            }

            // Skip hardcoded package removal
            CarWithTargets.dropAlways.find(classLoader)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_skip_hardcoded_filter_u0", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.carWithBypassModelAndCloud) {
                        return@hookSafe chain.proceed()
                    }
                    null
                }?.let { handles.add(it) }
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

        // 2. CastFrameRateLimiter
        CarWithTargets.encoderFps.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_fps_limiter_d", m) { chain ->
                val orig = chain.proceed()
                if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                    return@hookSafe orig
                }
                val v = (orig as? Number)?.toLong() ?: 0L
                if (v < 60L) 60L else orig
            }?.let { handles.add(it) }
        }
        CarWithTargets.chosenFps.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_fps_limiter_e", m) { chain ->
                val orig = chain.proceed()
                if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                    return@hookSafe orig
                }
                val v = (orig as? Number)?.toInt() ?: 0
                if (v < 60) 60 else orig
            }?.let { handles.add(it) }
        }
        CarWithTargets.isEncoderLimited.find(classLoader)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_fps_limiter_f", m) { chain ->
                if (!config.moduleEnabled || !config.system.connectAudio.carWithUnlockResAndFps) {
                    return@hookSafe chain.proceed()
                }
                false
            }?.let { handles.add(it) }
        }
        CarWithTargets.limitLayer.find(classLoader)?.let { m ->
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
        CarWithTargets.limitDisplay.find(classLoader)?.let { m ->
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
