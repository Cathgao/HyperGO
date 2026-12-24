package com.eggfine.hypergo.hook.rules.packageinstaller

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher

/**
 * Package Installer purification & restriction unlock for HyperOS 4 (`com.miui.packageinstaller`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.miui.packageinstaller.apk`:
 * - `com.miui.packageInstaller.model.RiskControlRules.getCurrentLevel()I`
 * - `B0.c`: `o()Z` (ads_enable), `p()Z` (app_store_recommend), `l()Z` (user_close_security_mode_flag),
 *   `a()Z` (installerCloseSafetyModel), `i()Z`, `q()Z` (secure_verify_enable), `r()Z` (installerOpenSafetyModel)
 * - `com.miui.packageInstaller.model.CloudParams`: ad/risk fields & boolean restriction getters
 * - `h2.b` (FullSafeHelper): boolean gate methods `i/j/k/l/m/n/o/p/q/r/s`, and
 *   `g(CloudParams, Virus)` -> strategy (`WHITELIST`, ..., `NO_NETWORK`); `NO_NETWORK` asks for a
 *   confirmation (`offline_unregistered_install_popup`) before every install
 * - `com.miui.guardprovider.sdk.CoroutineVirusScanManager.checkSupported()Z`
 * - `com.miui.packageInstaller.c0`: `c(...)`, `d(List)`, `e(String, ApkInfo, Continuation)`, `f(String, ApkInfo, Context, Continuation)`
 * - `com.miui.packageInstaller.model.ApkInfo`: `getSystemApp()Z`, `getCloudParams()`, `setCloudParams(CloudParams)`
 * - `com.miui.packageInstaller.ui.listcomponets.AppInfoViewObject.D(ViewHolder)` (field `l: ApkInfo`)
 * - `com.miui.packageInstaller.ui.listcomponets.{RecommendAppViewObject,SafeModeTipViewObject,FullSafeInstallHintViewObject}`
 * - `com.miui.packageInstaller.InstallStart.onCreate(Bundle)` + `Activity.getCallingPackage/getLaunchedFromPackage/getLaunchedFromUid`
 */
class PackageInstallerHookStrategy : HookStrategy {
    override val id: String = "package_installer_purify"
    override val targetPackage: String = "com.miui.packageinstaller"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Disable frequent-install risk escalation counter
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.packageInstaller.model.RiskControlRules", module)
            ?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "getCurrentLevel")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_risk_level", m) { chain ->
                        val c = config.system.packageInstaller
                        if (config.moduleEnabled && (c.disableInstallCountLimit || c.disableRiskAndSafeMode)) {
                            0
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

        // 2. Disable ads / recommendations & safe mode flags in B0.c
        ReflectHelper.loadClassOrNull(classLoader, "B0.c")?.let { cls ->
            for (adMethod in listOf("o", "p")) {
                ReflectHelper.findMethodExactOrR8(cls, adMethod)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_b0_ads_$adMethod", m) { chain ->
                            if (config.moduleEnabled && config.system.packageInstaller.disableAdsAndRecommend) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            for (closeSafeMethod in listOf("l", "a")) {
                ReflectHelper.findMethodExactOrR8(cls, closeSafeMethod)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_b0_close_safe_$closeSafeMethod", m) { chain ->
                            if (config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
            for (openSafeMethod in listOf("i", "q", "r")) {
                ReflectHelper.findMethodExactOrR8(cls, openSafeMethod)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType) {
                        ReflectHelper.hookSafe(module, "${id}_b0_open_safe_$openSafeMethod", m) { chain ->
                            if (config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }
        }

        // Sanitize CloudParams ad & risk fields / getters
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.packageInstaller.model.CloudParams")?.let { cls ->
            for (falseGetter in listOf(
                "isProhibitInstalling",
                "isMarketApp64NotInstallAllow",
                "isAreaForbidden",
                "isNewUnregistered",
                "isUnrecorded",
                "isBundleDetected"
            )) {
                ReflectHelper.findMethodExactOrR8(cls, falseGetter)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_cloud_$falseGetter", m) { chain ->
                        if (config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(cls, "isMarketApp")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cloud_isMarketApp", m) { chain ->
                    if (config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // Hide RecommendApp / SafeModeTip / FullSafeInstallHint view cards on bind
        hideListComponentCard(
            module,
            classLoader,
            "com.miui.packageInstaller.ui.listcomponets.RecommendAppViewObject",
            "${id}_hide_recommend",
            { config.moduleEnabled && config.system.packageInstaller.disableAdsAndRecommend },
            handles
        )
        hideListComponentCard(
            module,
            classLoader,
            "com.miui.packageInstaller.ui.listcomponets.SafeModeTipViewObject",
            "${id}_hide_safemode_tip",
            { config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode },
            handles
        )
        hideListComponentCard(
            module,
            classLoader,
            "com.miui.packageInstaller.ui.listcomponets.FullSafeInstallHintViewObject",
            "${id}_hide_fullsafe_hint",
            { config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode },
            handles
        )

        // 3. Disable FullSafeHelper (h2.b) pure mode / risk gates
        ReflectHelper.loadClassOrNull(classLoader, "h2.b")?.let { cls ->
            val gateNames = setOf("i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s")
            for (m in cls.declaredMethods) {
                if (m.name in gateNames &&
                    (m.returnType == Boolean::class.javaPrimitiveType || m.returnType == Boolean::class.javaObjectType)
                ) {
                    ReflectHelper.hookSafe(module, "${id}_fullsafe_${m.name}_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.packageInstaller.disableRiskAndSafeMode) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3b. No cloud result, for example because of "pretend offline": install like a trusted app
        // instead of warning about the network every time. An app that the scan on the phone forbids stays
        // blocked; for any other finding the page has its own card, and the warning is only about the network.
        findStrategyMethod(classLoader)
            ?.let { m ->
                val trusted = m.returnType.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == "WHITELIST" }
                    ?: return@let
                ReflectHelper.hookSafe(module, "${id}_no_network_strategy", m) { chain ->
                    val stock = chain.proceed()
                    val c = config.system.packageInstaller
                    val skipWarning = c.disableRiskAndSafeMode ||
                        (c.pretendOfflineInstall && !isForbidden(chain.getArg(1)))
                    if (config.moduleEnabled && skipWarning && (stock as? Enum<*>)?.name == "NO_NETWORK") {
                        trusted
                    } else {
                        stock
                    }
                }?.let { handles.add(it) }
            }
        hideListComponentCard(
            module,
            classLoader,
            "com.miui.packageInstaller.ui.listcomponets.NetworkErrorObject",
            "${id}_hide_network_error",
            { config.moduleEnabled && config.system.packageInstaller.pretendOfflineInstall },
            handles
        )

        // 4. Skip cloud / GuardProvider IPC virus & risk scan without coroutine stall
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.guardprovider.sdk.CoroutineVirusScanManager"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "checkSupported")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_scan_coro_supported", m) { chain ->
                    if (config.moduleEnabled && config.system.packageInstaller.disableCloudVirusScan) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.packageInstaller.c0")?.let { cls ->
            for (m in cls.declaredMethods) {
                val match = (m.name == "c" && m.parameterCount == 5) ||
                    (m.name == "d" && m.parameterCount == 1) ||
                    (m.name == "e" && m.parameterCount == 3) ||
                    (m.name == "f" && m.parameterCount == 4)
                if (match) {
                    ReflectHelper.hookSafe(module, "${id}_skip_scan_${m.name}_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.packageInstaller.disableCloudVirusScan) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 5. Pretend offline inside PackageInstaller for instant local install without cloud ads/checks
        val connMgrCls = ConnectivityManager::class.java
        ReflectHelper.findMethodExactOrR8(connMgrCls, "getActiveNetwork")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_offline_active_net", m) { chain ->
                if (config.moduleEnabled && config.system.packageInstaller.pretendOfflineInstall) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
        @Suppress("DEPRECATION")
        ReflectHelper.findMethodExactOrR8(connMgrCls, "getActiveNetworkInfo")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_offline_active_netinfo", m) { chain ->
                if (config.moduleEnabled && config.system.packageInstaller.pretendOfflineInstall) {
                    null
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
        @Suppress("DEPRECATION")
        val netInfoCls = NetworkInfo::class.java
        ReflectHelper.findMethodExactOrR8(netInfoCls, "isConnected")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_offline_connected", m) { chain ->
                if (config.moduleEnabled && config.system.packageInstaller.pretendOfflineInstall) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }
        ReflectHelper.findMethodExactOrR8(netInfoCls, "isConnectedOrConnecting")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_offline_connecting", m) { chain ->
                if (config.moduleEnabled && config.system.packageInstaller.pretendOfflineInstall) {
                    false
                } else {
                    chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 6. ApkInfo: treat all APKs as system app & sanitize CloudParams
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.packageInstaller.model.ApkInfo", module)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "getSystemApp")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_system_app", m) { chain ->
                    if (config.moduleEnabled && config.system.packageInstaller.treatAllAsSystemApp) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(cls, "setCloudParams", 1)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_apk_set_cloud", m) { chain ->
                    if (!config.moduleEnabled) return@hookBefore
                    sanitizeCloudParams(chain.getArg(0), config)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(cls, "getCloudParams", 0)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_apk_get_cloud", m) { _, result ->
                    if (!config.moduleEnabled) return@hookAfter
                    sanitizeCloudParams(result, config)
                }?.let { handles.add(it) }
            }
        }

        // 7. Show extended APK metadata (packageName, versionName/Code, targetSdk, fileSize, installed version)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.packageInstaller.ui.listcomponets.AppInfoViewObject",
            module
        )?.let { cls ->
            val bindMethod = cls.declaredMethods.firstOrNull {
                it.name == "D" && it.parameterCount == 1 && !it.isBridge
            } ?: cls.declaredMethods.firstOrNull {
                it.parameterCount == 1 && it.parameterTypes[0].simpleName.contains("ViewHolder") && Modifier.isPublic(it.modifiers)
            }
            if (bindMethod != null) {
                ReflectHelper.hookAfter(module, "${id}_extended_info", bindMethod) { chain, _ ->
                    val holder = chain.getArg(0) ?: return@hookAfter
                    if (!config.moduleEnabled || !config.system.packageInstaller.showExtendedApkInfo) {
                        val itemView = ReflectHelper.getFieldValue<View>(holder, "itemView") as? ViewGroup
                        itemView?.findViewWithTag<View>(EXTENDED_META_TAG)?.visibility = View.GONE
                        return@hookAfter
                    }
                    val obj = chain.thisObject ?: return@hookAfter
                    injectExtendedApkMeta(module, obj, holder)
                }?.let { handles.add(it) }
            }
        }

        // 8. Custom install source spoofing (Android 17 InstallStart uses getLaunchedFromPackage & getLaunchedFromUid)
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.packageInstaller.InstallStart", module)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "onCreate", Bundle::class.java)?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_spoof_intent", m) { chain ->
                    if (!config.moduleEnabled) return@hookBefore
                    val spoof = config.system.packageInstaller.spoofInstallerSource.trim()
                    if (spoof.isBlank()) return@hookBefore
                    val activity = chain.thisObject as? Activity ?: return@hookBefore
                    val intent = activity.intent ?: return@hookBefore
                    intent.putExtra(Intent.EXTRA_ORIGINATING_URI, Uri.parse("package:$spoof"))
                    intent.putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, spoof)
                    intent.putExtra("installer_package_name", spoof)
                    intent.putExtra("caller_package", spoof)
                }?.let { handles.add(it) }
            }
            for (pkgGetter in listOf("getCallingPackage", "getLaunchedFromPackage")) {
                ReflectHelper.findMethodExactOrR8(Activity::class.java, pkgGetter)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_spoof_$pkgGetter", m) { chain ->
                        val spoof = config.system.packageInstaller.spoofInstallerSource.trim()
                        if (config.moduleEnabled && spoof.isNotBlank() && isInstallStartActivity(chain.thisObject)) {
                            spoof
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(Activity::class.java, "getLaunchedFromUid")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_spoof_launched_uid", m) { chain ->
                    val spoof = config.system.packageInstaller.spoofInstallerSource.trim()
                    val act = chain.thisObject as? Activity
                    if (config.moduleEnabled && spoof.isNotBlank() && act != null && isInstallStartActivity(act)) {
                        val spoofUid = runCatching { act.packageManager.getPackageUid(spoof, 0) }.getOrNull()
                        spoofUid ?: chain.proceed()
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }

    /** `(CloudParams, Virus) -> strategy`. The models keep their names in every version, the helper does not. */
    private fun findStrategyMethod(classLoader: ClassLoader): Method? {
        fun isStrategy(m: Method) = m.parameterTypes.map { it.name } == listOf(CLOUD_PARAMS, VIRUS) && m.returnType.isEnum
        ReflectHelper.loadClassOrNull(classLoader, "h2.b")?.declaredMethods?.firstOrNull(::isStrategy)?.let {
            it.isAccessible = true
            return it
        }
        return DexKitCacheManager.getOrFindMethod("pi_install_strategy") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(MethodMatcher.create().paramTypes(CLOUD_PARAMS, VIRUS))
            ).firstOrNull { it.returnTypeName != "boolean" && it.returnTypeName != "void" }
                ?.let { DexMethodDescriptor(it.className, it.methodName, it.paramTypeNames) }
        }?.resolve(classLoader)?.takeIf(::isStrategy)
    }

    private fun isForbidden(virus: Any?): Boolean =
        virus != null && ReflectHelper.invokeMethod(virus, "isProhibitInstalling") != false

    private fun isInstallStartActivity(target: Any?): Boolean {
        return target?.javaClass?.name?.contains("InstallStart") == true
    }

    private fun sanitizeCloudParams(cloudParams: Any?, config: HookConfigStore) {
        if (cloudParams == null) return
        val pkgCfg = config.system.packageInstaller
        if (pkgCfg.disableAdsAndRecommend) {
            ReflectHelper.setFieldValue(cloudParams, "showAdsBefore", java.lang.Boolean.FALSE)
            ReflectHelper.setFieldValue(cloudParams, "showAdsAfter", java.lang.Boolean.FALSE)
        }
        if (pkgCfg.disableRiskAndSafeMode) {
            ReflectHelper.setFieldValue(cloudParams, "showSafeModeTip", java.lang.Boolean.FALSE)
            ReflectHelper.setFieldValue(cloudParams, "installNotAllow", java.lang.Boolean.FALSE)
            ReflectHelper.setFieldValue(cloudParams, "guideOpenSafeModeFlag", java.lang.Boolean.FALSE)
            ReflectHelper.setFieldValue(cloudParams, "guideOpenEnhanceModeFlag", java.lang.Boolean.FALSE)
            ReflectHelper.setFieldValue(cloudParams, "useSystemAppRules", java.lang.Boolean.TRUE)
            ReflectHelper.setFieldValue(cloudParams, "storeListed", true)
        }
    }

    private fun hideListComponentCard(
        module: XposedModule,
        classLoader: ClassLoader,
        className: String,
        hookId: String,
        predicate: () -> Boolean,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val cls = ReflectHelper.loadClassOrNull(classLoader, className) ?: return
        val targets = buildList {
            cls.declaredMethods.firstOrNull {
                it.name == "D" && it.parameterCount == 1 && Modifier.isPublic(it.modifiers) && !it.isBridge
            }?.let { add(it) }
            cls.declaredMethods.firstOrNull {
                it.name == "r" && it.parameterCount == 1 && it.isBridge
            }?.let { add(it) }
            if (isEmpty()) {
                cls.declaredMethods.firstOrNull {
                    it.parameterCount == 1 &&
                        Modifier.isPublic(it.modifiers) &&
                        it.parameterTypes[0].simpleName.contains("ViewHolder")
                }?.let { add(it) }
            }
        }

        targets.forEachIndexed { idx, bindMethod ->
            ReflectHelper.hookAfter(module, "${hookId}_$idx", bindMethod) { chain, _ ->
                if (!predicate()) return@hookAfter
                val holder = chain.getArg(0) ?: return@hookAfter
                collapseHolderItemView(holder)
            }?.let { handles.add(it) }
        }
    }

    private fun collapseHolderItemView(holder: Any) {
        val itemView = ReflectHelper.getFieldValue<View>(holder, "itemView")
            ?: ReflectHelper.getFieldValue<View>(holder, "a")
            ?: return
        itemView.visibility = View.GONE
        itemView.layoutParams = itemView.layoutParams?.apply {
            height = 0
            width = 0
            if (this is ViewGroup.MarginLayoutParams) {
                topMargin = 0
                bottomMargin = 0
                leftMargin = 0
                rightMargin = 0
            }
        }
    }

    private fun injectExtendedApkMeta(module: XposedModule, appInfoObj: Any, holder: Any) {
        val apkInfo = ReflectHelper.getFieldValue<Any>(appInfoObj, "l")
            ?: appInfoObj.javaClass.declaredFields
                .firstOrNull { it.type.simpleName == "ApkInfo" }
                ?.apply { isAccessible = true }
                ?.get(appInfoObj)
            ?: return

        val pkgName = ReflectHelper.invokeMethod(apkInfo, "getPackageName") as? String ?: ""
        val verName = ReflectHelper.invokeMethod(apkInfo, "getVersionName") as? String ?: ""
        val verCode = ReflectHelper.invokeMethod(apkInfo, "getVersionCode")
        val targetSdk = ReflectHelper.invokeMethod(apkInfo, "getTargetSdkVersion")
        val fileSize = ReflectHelper.invokeMethod(apkInfo, "getFileSizeString") as? String ?: ""
        val installedVer = ReflectHelper.invokeMethod(apkInfo, "getInstalledVersionName") as? String ?: ""

        val itemView = ReflectHelper.getFieldValue<View>(holder, "itemView") as? ViewGroup ?: return
        val ctx = itemView.context ?: return
        val lines = buildList {
            if (pkgName.isNotBlank()) add(HookStrings.get(module, ctx, R.string.hook_apk_package, pkgName))
            if (verName.isNotBlank() || verCode != null) {
                add(
                    if (installedVer.isNotBlank()) {
                        HookStrings.get(
                            module,
                            ctx,
                            R.string.hook_apk_version_installed,
                            verName,
                            verCode.toString(),
                            installedVer
                        )
                    } else {
                        HookStrings.get(module, ctx, R.string.hook_apk_version, verName, verCode.toString())
                    }
                )
            }
            val extraParts = buildList {
                if (targetSdk != null) add("Target SDK $targetSdk")
                if (fileSize.isNotBlank()) add(HookStrings.get(module, ctx, R.string.hook_apk_size, fileSize))
            }
            if (extraParts.isNotEmpty()) add(extraParts.joinToString("  |  "))
        }
        if (lines.isEmpty()) return

        val metaText = lines.joinToString("\n")
        val existing = itemView.findViewWithTag<TextView>(EXTENDED_META_TAG)
        if (existing != null) {
            existing.visibility = View.VISIBLE
            existing.text = metaText
            return
        }

        val tv = TextView(ctx).apply {
            tag = EXTENDED_META_TAG
            text = metaText
            textSize = 11.5f
            setTextColor(Color.parseColor("#8A8F99"))
            setLineSpacing(ReflectHelper.dpToPx(ctx, 2f).toFloat(), 1f)
            val padH = ReflectHelper.dpToPx(ctx, 16f)
            val padV = ReflectHelper.dpToPx(ctx, 6f)
            setPadding(padH, padV, padH, padV)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        if (itemView is LinearLayout) {
            itemView.addView(tv)
        } else {
            val childLinear = (0 until itemView.childCount)
                .map { itemView.getChildAt(it) }
                .firstOrNull { it is LinearLayout } as? LinearLayout
            childLinear?.addView(tv)
        }
    }

    companion object {
        private const val EXTENDED_META_TAG = "hypergo_apk_meta"
        private const val CLOUD_PARAMS = "com.miui.packageInstaller.model.CloudParams"
        private const val VIRUS = "com.miui.packageInstaller.model.Virus"
    }
}
