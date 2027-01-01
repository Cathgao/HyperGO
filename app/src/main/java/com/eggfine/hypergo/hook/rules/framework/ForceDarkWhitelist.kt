package com.eggfine.hypergo.hook.rules.framework

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * `unlockForceDarkWhitelist`: every app that the user installed can be made dark in the settings.
 * - `com.android.server.ForceDarkAppListManager`: `getDarkModeAppList(JI)`, `getAppDarkModeEnable(Ljava/lang/String;I)Z`
 * - `com.android.server.ForceDarkAppListProvider.fillDarkModeAppSettingsInfo(DarkModeAppSettingsInfo, JSONObject)V`
 */
internal fun HookStrategy.installForceDarkWhitelistHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val darkModeSettingsCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.DarkModeAppSettingsInfo"
    )
    val darkModeDetailCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.darkmode.DarkModeAppDetailInfo"
    )

    // Ensure hidden entries in ForceDarkAppSettings.json are visible and not force-overridden
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.ForceDarkAppListProvider")?.let { cls ->
        ReflectHelper.findAllMethodsByNameOrR8(cls, "fillDarkModeAppSettingsInfo")
            .filter { it.parameterCount == 2 && it.returnType == Void.TYPE }
            .forEach { m ->
                ReflectHelper.hookAfter(module, "${id}_forcedark_fill_info", m) { chain, _ ->
                    if (config.moduleEnabled && config.system.framework.unlockForceDarkWhitelist) {
                        val info = chain.getArg(0) ?: return@hookAfter
                        ReflectHelper.invokeMethod(info, "setShowInSettings", true)
                        ReflectHelper.invokeMethod(info, "setOverrideEnableValue", 0)
                    }
                }?.let { handles.add(it) }
            }
    }

    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.ForceDarkAppListManager", module)?.let { cls ->
        // 10a. getAppDarkModeEnable(String, int): honor user toggle without hidden overrideEnableValue lock
        ReflectHelper.findMethodExactOrR8(
            cls,
            "getAppDarkModeEnable",
            String::class.java,
            Int::class.javaPrimitiveType!!
        )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_forcedark_get_enable", m) { chain ->
                if (config.moduleEnabled && config.system.framework.unlockForceDarkWhitelist) {
                    val pkg = chain.getArg(0) as? String
                    val userId = chain.getArg(1) as? Int
                    val self = chain.thisObject
                    if (!pkg.isNullOrEmpty() && userId != null && self != null) {
                        val smi = ReflectHelper.getFieldValue<Any>(self, "mSecurityManagerService")
                        if (smi != null) {
                            val userChoice = ReflectHelper.invokeMethod(
                                smi,
                                "getAppDarkModeForUser",
                                pkg,
                                userId
                            ) as? Boolean
                            if (userChoice != null) {
                                return@hookSafe userChoice
                            }
                        }
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 10b. getDarkModeAppList(long, int): append all installed 3rd-party user apps on CN builds
        ReflectHelper.findMethodExactOrR8(
            cls,
            "getDarkModeAppList",
            Long::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!
        )?.let { m ->
            val getAppInfoMethod = if (darkModeSettingsCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "getAppInfo",
                    darkModeSettingsCls,
                    ApplicationInfo::class.java,
                    Int::class.javaPrimitiveType!!
                )
            } else {
                null
            }
            val getInstalledMethod = ReflectHelper.findMethodExactOrR8(cls, "getInstalledPkgList")

            ReflectHelper.hookAfter(module, "${id}_forcedark_app_list", m) { chain, result ->
                if (!config.moduleEnabled || !config.system.framework.unlockForceDarkWhitelist) {
                    return@hookAfter
                }
                val self = chain.thisObject ?: return@hookAfter
                val appData = result ?: return@hookAfter
                val userId = chain.getArg(1) as? Int ?: 0
                @Suppress("UNCHECKED_CAST")
                val currentList = ReflectHelper.invokeMethod(
                    appData,
                    "getDarkModeAppDetailInfoList"
                ) as? MutableList<Any> ?: return@hookAfter

                val existingPkgs = HashSet<String>(currentList.size * 2)
                for (item in currentList) {
                    val pkgName = ReflectHelper.invokeMethod(item, "getPkgName") as? String
                    if (!pkgName.isNullOrEmpty()) {
                        existingPkgs.add(pkgName)
                    }
                }

                val pm = ReflectHelper.getFieldValue<PackageManager>(self, "mPackageManager")
                val smi = ReflectHelper.getFieldValue<Any>(self, "mSecurityManagerService")
                @Suppress("UNCHECKED_CAST")
                val installed = runCatching {
                    (getInstalledMethod?.invoke(self) as? List<PackageInfo>)
                        ?: pm?.getInstalledPackages(PackageManager.GET_META_DATA)
                }.getOrNull() ?: return@hookAfter

                var addedAny = false
                for (pkgInfo in installed) {
                    val appInfo = pkgInfo.applicationInfo ?: continue
                    val pkg = appInfo.packageName ?: continue
                    if (existingPkgs.contains(pkg)) continue
                    val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    if (isSystemApp || appInfo.uid <= 10000) continue

                    val detailObj = runCatching {
                        if (getAppInfoMethod != null && darkModeSettingsCls != null) {
                            val emptySettings = darkModeSettingsCls.getDeclaredConstructor()
                                .apply { isAccessible = true }
                                .newInstance()
                            getAppInfoMethod.invoke(self, emptySettings, appInfo, userId)
                        } else if (darkModeDetailCls != null && pm != null) {
                            val detail = darkModeDetailCls.getDeclaredConstructor()
                                .apply { isAccessible = true }
                                .newInstance()
                            val label = appInfo.loadLabel(pm).toString().ifBlank { pkg }
                            val enabled = (smi?.let {
                                ReflectHelper.invokeMethod(it, "getAppDarkModeForUser", pkg, userId)
                            } as? Boolean) ?: false
                            ReflectHelper.invokeMethod(detail, "setLabel", label)
                            ReflectHelper.invokeMethod(detail, "setPkgName", pkg)
                            ReflectHelper.invokeMethod(detail, "setEnabled", enabled)
                            ReflectHelper.invokeMethod(detail, "setAdaptStatus", 0)
                            detail
                        } else {
                            null
                        }
                    }.getOrNull()

                    if (detailObj != null) {
                        currentList.add(detailObj)
                        existingPkgs.add(pkg)
                        addedAny = true
                    }
                }
                if (addedAny) {
                    ReflectHelper.invokeMethod(appData, "setDarkModeAppDetailInfoList", currentList)
                }
            }?.let { handles.add(it) }
        }
    }
}
