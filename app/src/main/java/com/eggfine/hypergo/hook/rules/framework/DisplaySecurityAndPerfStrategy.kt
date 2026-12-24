package com.eggfine.hypergo.hook.rules.framework

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import kotlin.math.roundToInt

/**
 * System Server (`system`) display, screenshot, lockscreen, audio, charging, clipboard,
 * ForceDark, rotation suggestion & background UX optimization strategy.
 *
 * Pure HyperOS 4 / Android 17 (`OS4.0.6.0.XBLCNXM`) — ZERO DexKit in `system_server`.
 * All classes and methods are bytecode-verified against real `services.jar`, `miui-services.jar`,
 * and `miui-framework.jar`:
 * - `com.android.server.wm.WindowState.isSecureLocked()Z`
 * - `com.android.server.wm.WindowManagerServiceImpl.notAllowCaptureDisplay(RootWindowContainer, int)Z`: HyperOS looks
 *   at the flags of the windows itself before a screenshot, so that recording worked and screenshots did not
 * - `com.android.server.wm.AbsAppSnapshotController.getSnapshotMode(WindowContainer)I`
 * - `com.android.server.locksettings.LockSettingsStrongAuth`: `handleScheduleStrongAuthTimeout`,
 *   `rescheduleStrongAuthTimeoutAlarm`
 * - `com.android.server.wm.DisplayRotation`: `getAllowAllRotations()I`, `updateSettings()Z`,
 *   `needSensorRunning()Z`, `isRotationChoiceAllowed(I)Z`,
 *   `sendProposedRotationChangeToStatusBarInternal(IZ)V`
 * - `com.android.server.wm.DisplayContentStubImpl`: `computeBlurConfiguration(Context)V`,
 *   `lambda$computeBlurConfiguration$0(Z)V`
 * - `com.android.server.wm.AlertWindowNotification.post()V`
 * - `com.android.server.am.ProcessManagerService`: `kill`, `killAllBackgroundExceptLocked`
 * - `com.android.server.clipboard.ClipboardServiceStubImpl`: `isNeedToast`, `onShowAccessToast`
 * - `com.android.server.clipboard.ClipboardService.clipboardAccessAllowed(ILjava/lang/String;Ljava/lang/String;IIIZZ)Z`
 * - `com.android.server.clipboard.ClipboardChecker.isAllowedSensitive(ILjava/lang/String;I)Z`
 * - `com.android.server.am.MonitorWakePathCallController`: `shouldTrack`, `shouldTrackSystemCall`
 * - `com.android.server.ForceDarkAppListManager`: `getDarkModeAppList(JI)`, `getAppDarkModeEnable(Ljava/lang/String;I)Z`
 * - `com.android.server.ForceDarkAppListProvider.fillDarkModeAppSettingsInfo(DarkModeAppSettingsInfo, JSONObject)V`
 * - `com.android.server.pm.PackageManagerServiceImpl`: `hookChooseBestActivity`, `getMarketResolveInfo`
 * - `com.android.server.pm.ResolveIntentHelper.chooseBestActivity`
 * - `android.app.DownloadManagerImpl.fitDownloadUiResolveInfo`
 * - `com.android.server.audio.AudioServiceStubImpl.getMusicVolumeStep(ILjava/lang/String;I)I`
 * - `com.android.server.audio.AudioService.MAX_STREAM_VOLUME`
 * - `com.android.server.audio.SoundDoseHelper`: `checkSafeMediaVolume`, `checkSafeMediaVolume_l`,
 *   `willDisplayWarningAfterCheckVolume`, `raiseVolumeDisplaySafeMediaVolume`,
 *   `enforceSafeMediaVolumeIfActive`, `enforceSafeMediaVolume`, `isCsdEnabled`
 * - `com.android.server.display.DisplayPowerControllerImpl`: `adjustBrightnessByBcbc`,
 *   `adjustBrightnessByOpr`, `applyWhitelistBrightnessCapForManual`, `isBatteryLevelLimitEnabled`,
 *   `updateBatteryBrightness`, `updateBrightnessByBatteryLevelAndPlugged`, `isSupportManualDynamicBrightness`
 * - `com.android.server.display.ManualMaxBrightnessController.isSupportManualDynamicRange()Z`
 * - `com.android.server.display.BrightnessRangeControllerImpl.isSupportDynamicRange()Z`
 * - `com.android.server.MiuiBatteryIntelligence.isSupportNavigationCharge()Z`
 * - `com.android.server.MiuiBatteryIntelligence$BatteryNotificationListernerService`:
 *   `isNavigationStatus`, `isTargetEnvironment`, `sendNavigationBroadcast`
 */
class DisplaySecurityAndPerfStrategy : HookStrategy {
    override val id: String = "system_display_security_and_perf"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    @Volatile
    private var cachedClipboardRaw: String = ""

    @Volatile
    private var cachedClipboardPkgs: Set<String> = emptySet()

    override fun isEnabled(config: HookConfigStore): Boolean {
        val fw = config.system.framework
        return config.moduleEnabled && (
            fw.isDisplayOrSecurityActive() ||
                fw.isPerfOrBgActive() ||
                config.system.gestureNav.disableTaskSnapshotMask
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val fw = config.system.framework

        // 1. Remove FLAG_SECURE screenshot/screen-recording restriction
        if (fw.disableFlagSecure) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowState", module)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "isSecureLocked")
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_flag_secure", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableFlagSecure) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.WindowManagerServiceImpl", module)?.let { cls ->
                ReflectHelper.findMethodByNameOrR8(cls, "notAllowCaptureDisplay", 2)
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_screenshot", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableFlagSecure) false else chain.proceed()
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 2. Disable Recents task snapshot secure mask (declared on AbsAppSnapshotController in Android 17)
        if (fw.disableFlagSecure || config.system.gestureNav.disableTaskSnapshotMask) {
            val snapshotCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.AbsAppSnapshotController"
            ) ?: ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.wm.TaskSnapshotController",
                module
            )
            snapshotCls?.let { cls ->
                ReflectHelper.findMethodByNameOrR8(cls, "getSnapshotMode", 1)
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_snapshot_mode", m) { chain ->
                            if (config.moduleEnabled && (
                                    config.system.framework.disableFlagSecure ||
                                        config.system.gestureNav.disableTaskSnapshotMask
                                    )
                            ) {
                                0 // SNAPSHOT_MODE_REAL
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 3. Disable 72h strong-auth periodic PIN/password requirement
        if (fw.disableStrongAuthTimeout) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.locksettings.LockSettingsStrongAuth",
                module
            )?.let { cls ->
                for (name in listOf("handleScheduleStrongAuthTimeout", "rescheduleStrongAuthTimeoutAlarm")) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name)
                        .filter { it.returnType == Void.TYPE }
                        .forEach { m ->
                            ReflectHelper.hookSafe(module, "${id}_strong_auth_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.disableStrongAuthTimeout) {
                                    null
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                }
            }
        }

        // 4. Allow 360-degree rotation (all 4 orientations)
        if (fw.allowAllRotations) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.DisplayRotation", module)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "getAllowAllRotations")
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_all_rotations", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.allowAllRotations) {
                                1
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 5. Force global advanced texture / background blur support
        if (fw.forceAdvancedTextureBlur) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.DisplayContentStubImpl")?.let { cls ->
                ReflectHelper.setStaticFieldValue(cls, "BACKGROUND_BLUR_SUPPORTED", true)
                ReflectHelper.findAllMethodsByNameOrR8(cls, "computeBlurConfiguration")
                    .filter { it.returnType == Void.TYPE }
                    .forEach { m ->
                        ReflectHelper.hookAfter(module, "${id}_compute_blur_cfg", m) { chain, _ ->
                            if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur) {
                                ReflectHelper.setFieldValue(chain.thisObject, "mBlur", 1)
                            }
                        }?.let { handles.add(it) }
                    }
                ReflectHelper.findAllMethodsByNameOrR8(cls, "lambda\$computeBlurConfiguration\$0")
                    .filter {
                        it.parameterCount == 1 &&
                            it.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                            it.returnType == Void.TYPE
                    }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_force_blur", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur &&
                                chain.args.size == 1
                            ) {
                                chain.proceed(arrayOf(true))
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
            ReflectHelper.loadClassOrNull(classLoader, "android.os.SystemProperties")?.let { spCls ->
                ReflectHelper.findMethodExactOrR8(
                    spCls,
                    "getBoolean",
                    String::class.java,
                    Boolean::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_blur_sysprop", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.forceAdvancedTextureBlur) {
                            val key = chain.getArg(0) as? String
                            if (key == "persist.sys.background_blur_supported" ||
                                key == "persist.sys.advanced_visual_release"
                            ) {
                                return@hookSafe true
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 6. Hide "displaying over other apps" system alert notification
        if (fw.hideOverlayAlertNotification) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.wm.AlertWindowNotification")?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "post")
                    ?.takeIf { it.returnType == Void.TYPE }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_hide_overlay_notif", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.hideOverlayAlertNotification) {
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        // 7. Disable aggressive background process auto-kill in ProcessManagerService
        if (fw.disableBackgroundAutoKill) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.server.am.ProcessManagerService", module)
                ?.let { cls ->
                    for (name in listOf("kill", "killAllBackgroundExceptLocked")) {
                        ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                            if (m.returnType == Boolean::class.javaPrimitiveType) {
                                ReflectHelper.hookSafe(module, "${id}_pms_$name", m) { chain ->
                                    if (config.moduleEnabled && config.system.framework.disableBackgroundAutoKill) {
                                        false
                                    } else {
                                        chain.proceed()
                                    }
                                }?.let { handles.add(it) }
                            }
                        }
                    }
                }
        }

        // 8. Hide clipboard access paste toast
        if (fw.disableClipboardToast) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.clipboard.ClipboardServiceStubImpl",
                module
            )?.let { cls ->
                for (name in listOf("isNeedToast", "onShowAccessToast")) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_clip_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.disableClipboardToast) {
                                    false
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }
            }
        }

        // 9. Disable WakePath call tracking overhead
        if (fw.disableWakePathTrack) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.server.am.MonitorWakePathCallController",
                module
            )?.let { cls ->
                for (name in listOf("shouldTrack", "shouldTrackSystemCall")) {
                    ReflectHelper.findAllMethodsByNameOrR8(cls, name).forEach { m ->
                        if (m.returnType == Boolean::class.javaPrimitiveType) {
                            ReflectHelper.hookSafe(module, "${id}_wakepath_$name", m) { chain ->
                                if (config.moduleEnabled && config.system.framework.disableWakePathTrack) {
                                    false
                                } else {
                                    chain.proceed()
                                }
                            }?.let { handles.add(it) }
                        }
                    }
                }
            }
        }

        // 10. Unlock third-party app Force Dark whitelist (ForceDarkAppListManager + Provider)
        if (fw.unlockForceDarkWhitelist) {
            installForceDarkWhitelistHooks(module, classLoader, config, handles)
        }

        // 11. Control corner rotation suggestion button (0=default, 1=force enable, 2=force disable)
        if (fw.rotationSuggestionMode != 0) {
            installRotationSuggestionHooks(module, classLoader, config, handles)
        }

        // 12. Stop forcing Xiaomi GetApps & Xiaomi Downloads on implicit links
        if (fw.stopForceMiStoreAndDownload) {
            installStopForceMiStoreAndDownloadHooks(module, classLoader, config, handles)
        }

        // 13. Custom media volume steps (15..60) on HyperOS 4 stepless & legacy audio streams
        if (fw.customMediaVolumeSteps in 15..60) {
            installCustomMediaVolumeStepsHooks(module, classLoader, config, handles)
        }

        // 14. Disable high-volume safety warning & CSD momentary exposure alerts
        if (fw.disableHighVolumeWarning) {
            installDisableHighVolumeWarningHooks(module, classLoader, config, handles)
        }

        // 15. Disable non-thermal brightness dimming (BCBC, OPR, BCL/cycle-count, dynamic range cap)
        if (fw.disableNonThermalDimming) {
            installDisableNonThermalDimmingHooks(module, classLoader, config, handles)
        }

        // 16. Lift navigation charging cutoff / throttling in MiuiBatteryIntelligence
        if (fw.unlockNavChargingCutoff) {
            installUnlockNavChargingCutoffHooks(module, classLoader, config, handles)
        }

        // 17. Background clipboard read whitelist (ClipboardService + ClipboardChecker)
        if (fw.bgClipboardReadWhitelist.isNotBlank()) {
            installBgClipboardWhitelistHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installForceDarkWhitelistHooks(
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

    private fun installRotationSuggestionHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val drCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.wm.DisplayRotation",
            module
        ) ?: return

        // 11a. updateSettings(): enforce mShowRotationSuggestions (1=force enable, 0=force disable)
        ReflectHelper.findMethodExactOrR8(drCls, "updateSettings")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_rot_sugg_update_settings", m) { chain, _ ->
                    if (!config.moduleEnabled) return@hookAfter
                    val mode = config.system.framework.rotationSuggestionMode
                    val self = chain.thisObject ?: return@hookAfter
                    when (mode) {
                        1 -> ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 1)
                        2 -> ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 0)
                    }
                }?.let { handles.add(it) }
            }

        // 11b. needSensorRunning(): keep orientation sensor active for mode 1 and off for mode 2 when rotation-locked
        ReflectHelper.findMethodExactOrR8(drCls, "needSensorRunning")
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_rot_sugg_need_sensor", m) { chain ->
                    if (config.moduleEnabled) {
                        val mode = config.system.framework.rotationSuggestionMode
                        val self = chain.thisObject
                        if (self != null && (mode == 1 || mode == 2)) {
                            ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", if (mode == 1) 1 else 0)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

        // 11c. isRotationChoiceAllowed(int proposedRotation)
        ReflectHelper.findMethodExactOrR8(drCls, "isRotationChoiceAllowed", Int::class.javaPrimitiveType!!)
            ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
            ?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_rot_sugg_allowed", m) { chain ->
                    if (!config.moduleEnabled) return@hookSafe chain.proceed()
                    val mode = config.system.framework.rotationSuggestionMode
                    if (mode == 2) {
                        return@hookSafe false
                    }
                    if (mode == 1) {
                        val self = chain.thisObject
                        if (self != null) {
                            ReflectHelper.setFieldValue(self, "mShowRotationSuggestions", 1)
                            val orig = chain.proceed() as? Boolean ?: false
                            if (orig) return@hookSafe true
                            val userRotMode = ReflectHelper.getFieldValue<Int>(self, "mUserRotationMode") ?: 0
                            val supportAuto = ReflectHelper.getFieldValue<Boolean>(self, "mSupportAutoRotation") ?: false
                            val isDefault = ReflectHelper.getFieldValue<Boolean>(self, "isDefaultDisplay") ?: true
                            val isFixed = (ReflectHelper.invokeMethod(self, "isFixedToUserRotation") as? Boolean) ?: false
                            if (userRotMode == 1 && supportAuto && isDefault && !isFixed) {
                                return@hookSafe true
                            }
                            return@hookSafe false
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }

        // 11d. sendProposedRotationChangeToStatusBarInternal(int rotation, boolean isValid)
        ReflectHelper.findMethodExactOrR8(
            drCls,
            "sendProposedRotationChangeToStatusBarInternal",
            Int::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!
        )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_rot_sugg_send_bar", m) { chain ->
                if (!config.moduleEnabled) return@hookSafe chain.proceed()
                when (config.system.framework.rotationSuggestionMode) {
                    2 -> null // Suppress rotation suggestion button in StatusBar/NavigationBar
                    1 -> {
                        val rotation = chain.getArg(0) as? Int ?: -1
                        val isValid = chain.getArg(1) as? Boolean ?: false
                        if (rotation >= 0 && !isValid) {
                            chain.proceed(arrayOf<Any?>(rotation, true))
                        } else {
                            chain.proceed()
                        }
                    }
                    else -> chain.proceed()
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installStopForceMiStoreAndDownloadHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 12a. PackageManagerServiceImpl: stop forcing com.xiaomi.market for market:// & mimarket:// links
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.pm.PackageManagerServiceImpl",
            module
        )?.let { pmsImplCls ->
            ReflectHelper.findAllMethodsByNameOrR8(pmsImplCls, "getMarketResolveInfo")
                .filter { it.parameterCount == 1 && it.returnType == ResolveInfo::class.java }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_stop_force_market_ri", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

            ReflectHelper.findAllMethodsByNameOrR8(pmsImplCls, "hookChooseBestActivity")
                .filter { it.parameterCount == 6 && it.returnType == ResolveInfo::class.java }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_stop_force_choose_best", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                            val intent = chain.getArg(0) as? Intent
                            val defaultValue = chain.getArg(5)
                            if (intent != null && isMarketOrDownloadIntent(intent)) {
                                return@hookSafe defaultValue
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
        }

        // 12b. DownloadManagerImpl.fitDownloadUiResolveInfo: stop forcing com.android.providers.downloads.ui
        ReflectHelper.loadClassOrNull(classLoader, "android.app.DownloadManagerImpl")?.let { dmCls ->
            ReflectHelper.findAllMethodsByNameOrR8(dmCls, "fitDownloadUiResolveInfo")
                .filter { it.parameterCount == 2 && it.returnType == ResolveInfo::class.java }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_stop_force_download_ui_ri", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        // 12c. ResolveIntentHelper.chooseBestActivity: neutralize inflated manifest priority of
        // com.xiaomi.market & com.android.providers.downloads.ui on implicit market/download links
        // using shallow copies so PMS state is never mutated and user preferred apps remain respected.
        ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.ResolveIntentHelper")?.let { rihCls ->
            ReflectHelper.findAllMethodsByNameOrR8(rihCls, "chooseBestActivity")
                .filter {
                    it.parameterCount == 8 &&
                        it.parameterTypes[1] == Intent::class.java &&
                        List::class.java.isAssignableFrom(it.parameterTypes[5]) &&
                        it.returnType == ResolveInfo::class.java
                }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_stop_force_rih_choose_best", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                            val intent = chain.getArg(1) as? Intent
                            @Suppress("UNCHECKED_CAST")
                            val query = chain.getArg(5) as? List<ResolveInfo>
                            if (intent != null &&
                                intent.getPackage().isNullOrEmpty() &&
                                intent.component == null &&
                                query != null &&
                                query.size > 1 &&
                                isMarketOrDownloadIntent(intent)
                            ) {
                                val topPkg = query[0].activityInfo?.packageName
                                if ((topPkg == PKG_MI_MARKET || topPkg == PKG_MI_DOWNLOADS_UI) &&
                                    query[0].priority != query[1].priority
                                ) {
                                    val normalized = ArrayList<ResolveInfo>(query.size)
                                    for (ri in query) {
                                        val copy = ResolveInfo(ri)
                                        val pkg = copy.activityInfo?.packageName
                                        if (pkg == PKG_MI_MARKET || pkg == PKG_MI_DOWNLOADS_UI) {
                                            copy.priority = 0
                                        }
                                        normalized.add(copy)
                                    }
                                    val newArgs = chain.args.toTypedArray()
                                    newArgs[5] = normalized
                                    return@hookSafe chain.proceed(newArgs)
                                }
                            }
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
        }
    }

    private fun installCustomMediaVolumeStepsHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 13a. HyperOS 4 stepless volume (MAX_STREAM_VOLUME[3] == 150):
        // AudioServiceStubImpl.getMusicVolumeStep(int stream, String callingPackage, int maxVolume)
        // defaults to `maxVolume / 15`; dividing by configured steps (15..60) takes effect immediately.
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.audio.AudioServiceStubImpl",
            module
        )?.let { stubCls ->
            ReflectHelper.findMethodExactOrR8(
                stubCls,
                "getMusicVolumeStep",
                Int::class.javaPrimitiveType!!,
                String::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == Int::class.javaPrimitiveType }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_media_vol_step", m) { chain ->
                    if (config.moduleEnabled) {
                        val steps = config.system.framework.customMediaVolumeSteps
                        val stream = chain.getArg(0) as? Int ?: -1
                        val maxVol = chain.getArg(2) as? Int ?: 0
                        if (stream == STREAM_MUSIC && steps in 15..60 && maxVol > 0) {
                            return@hookSafe (maxVol.toFloat() / steps.toFloat()).roundToInt().coerceAtLeast(1)
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 13b. Fallback for non-stepless AudioService initialization where MAX_STREAM_VOLUME[3] < steps
        ReflectHelper.loadClassOrNull(classLoader, "com.android.server.audio.AudioService")?.let { audioCls ->
            val maxArr = ReflectHelper.getStaticFieldValue<IntArray>(audioCls, "MAX_STREAM_VOLUME")
            val targetSteps = config.system.framework.customMediaVolumeSteps
            if (maxArr != null && maxArr.size > STREAM_MUSIC &&
                targetSteps in 15..60 && maxArr[STREAM_MUSIC] in 1 until targetSteps
            ) {
                maxArr[STREAM_MUSIC] = targetSteps
            }
        }
    }

    private fun installDisableHighVolumeWarningHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val helperCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.audio.SoundDoseHelper",
            module
        ) ?: return

        val falseMethods = listOf(
            "checkSafeMediaVolume",
            "checkSafeMediaVolume_l",
            "willDisplayWarningAfterCheckVolume",
            "raiseVolumeDisplaySafeMediaVolume",
            "isCsdEnabled"
        )
        for (name in falseMethods) {
            ReflectHelper.findAllMethodsByNameOrR8(helperCls, name)
                .filter { it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_safe_vol_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableHighVolumeWarning) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        val voidMethods = listOf(
            "enforceSafeMediaVolumeIfActive",
            "enforceSafeMediaVolume"
        )
        for (name in voidMethods) {
            ReflectHelper.findAllMethodsByNameOrR8(helperCls, name)
                .filter { it.returnType == Void.TYPE }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_safe_vol_$name", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableHighVolumeWarning) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }

    private fun installDisableNonThermalDimmingHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // Strictly leaves adjustBrightnessByThermal untouched (preserves hardware thermal safety)
        // while disabling non-thermal BCBC, OPR, whitelist cap, cycle-count/low-battery clamp & indoor dynamic cap.
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.display.DisplayPowerControllerImpl",
            module
        )?.let { dpcCls ->
            val passthroughFloatMethods = listOf(
                "adjustBrightnessByBcbc",
                "adjustBrightnessByOpr",
                "applyWhitelistBrightnessCapForManual"
            )
            for (name in passthroughFloatMethods) {
                ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                    .filter {
                        it.returnType == Float::class.javaPrimitiveType &&
                            it.parameterCount >= 1 &&
                            it.parameterTypes[0] == Float::class.javaPrimitiveType
                    }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                                chain.getArg(0) as? Float ?: chain.proceed()
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            val falseBoolMethods = listOf(
                "isBatteryLevelLimitEnabled",
                "isSupportManualDynamicBrightness"
            )
            for (name in falseBoolMethods) {
                ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                    .filter { it.returnType == Boolean::class.javaPrimitiveType && it.parameterCount == 0 }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            for (name in listOf("updateBatteryBrightness", "updateBrightnessByBatteryLevelAndPlugged")) {
                ReflectHelper.findAllMethodsByNameOrR8(dpcCls, name)
                    .filter { it.returnType == Void.TYPE }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_nondim_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                                chain.thisObject?.let { self ->
                                    ReflectHelper.setFieldValue(self, "mLowBatteryLimitBrightness", 1.0f)
                                }
                                null
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.display.ManualMaxBrightnessController"
        )?.let { manualCls ->
            ReflectHelper.findMethodExactOrR8(manualCls, "isSupportManualDynamicRange")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_nondim_manual_dyn", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.display.BrightnessRangeControllerImpl"
        )?.let { rangeCls ->
            ReflectHelper.findMethodExactOrR8(rangeCls, "isSupportDynamicRange")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_nondim_range_dyn", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.disableNonThermalDimming) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }

    private fun installUnlockNavChargingCutoffHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.MiuiBatteryIntelligence",
            module
        )?.let { biCls ->
            ReflectHelper.findMethodExactOrR8(biCls, "isSupportNavigationCharge")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_nav_chg_support", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }

        // Exact real-device HyperOS 4 inner class spelling: `BatteryNotificationListernerService`
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.MiuiBatteryIntelligence\$BatteryNotificationListernerService"
        )?.let { navListenerCls ->
            for (name in listOf("isNavigationStatus", "isTargetEnvironment")) {
                ReflectHelper.findAllMethodsByNameOrR8(navListenerCls, name)
                    .filter { it.returnType == Boolean::class.javaPrimitiveType }
                    .forEach { m ->
                        ReflectHelper.hookSafe(module, "${id}_nav_chg_$name", m) { chain ->
                            if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            ReflectHelper.findMethodExactOrR8(navListenerCls, "sendNavigationBroadcast")
                ?.takeIf { it.returnType == Void.TYPE }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_nav_chg_send_broadcast", m) { chain ->
                        if (config.moduleEnabled && config.system.framework.unlockNavChargingCutoff) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
        }
    }

    private fun installBgClipboardWhitelistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 17a. ClipboardService.clipboardAccessAllowed(op, callingPackage, attributionTag, uid, userId, intendingDeviceId, shouldNoteOp, ignoreDeny)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.clipboard.ClipboardService",
            module
        )?.let { clipSvcCls ->
            ReflectHelper.findAllMethodsByNameOrR8(clipSvcCls, "clipboardAccessAllowed")
                .filter {
                    it.parameterCount == 8 &&
                        it.parameterTypes[0] == Int::class.javaPrimitiveType &&
                        it.parameterTypes[1] == String::class.java &&
                        it.returnType == Boolean::class.javaPrimitiveType &&
                        !Modifier.isStatic(it.modifiers)
                }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_bg_clip_allowed", m) { chain ->
                        val orig = chain.proceed() as? Boolean ?: false
                        if (orig || !config.moduleEnabled) {
                            return@hookSafe orig
                        }
                        val op = chain.getArg(0) as? Int ?: -1
                        val callingPkg = chain.getArg(1) as? String
                        val intendingDeviceId = chain.getArg(5) as? Int ?: -1
                        if (op == OP_READ_CLIPBOARD &&
                            intendingDeviceId != -1 &&
                            !callingPkg.isNullOrEmpty() &&
                            isPackageInBgClipboardWhitelist(callingPkg, config)
                        ) {
                            return@hookSafe true
                        }
                        false
                    }?.let { handles.add(it) }
                }
        }

        // 17b. ClipboardChecker.isAllowedSensitive(type, callingPackage, callingUid): allow whitelisted apps to read sensitive clipboard too
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.clipboard.ClipboardChecker"
        )?.let { checkerCls ->
            ReflectHelper.findMethodExactOrR8(
                checkerCls,
                "isAllowedSensitive",
                Int::class.javaPrimitiveType!!,
                String::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_bg_clip_sensitive", m) { chain ->
                    if (config.moduleEnabled) {
                        val callingPkg = chain.getArg(1) as? String
                        if (!callingPkg.isNullOrEmpty() && isPackageInBgClipboardWhitelist(callingPkg, config)) {
                            return@hookSafe true
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
    }

    private fun isPackageInBgClipboardWhitelist(pkg: String, config: HookConfigStore): Boolean {
        val raw = config.system.framework.bgClipboardReadWhitelist
        if (raw.isBlank()) return false
        if (raw != cachedClipboardRaw) {
            val parsed = raw.split(',', ';', '\n', '\r', ' ', '\t')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            cachedClipboardPkgs = parsed
            cachedClipboardRaw = raw
        }
        return pkg in cachedClipboardPkgs
    }

    private fun isMarketOrDownloadIntent(intent: Intent): Boolean {
        val action = intent.action
        if (action == ACTION_VIEW_DOWNLOADS) {
            return true
        }
        val scheme = intent.scheme?.lowercase()
        if (scheme == "market" || scheme == "mimarket" || scheme == "magnet") {
            return true
        }
        val dataStr = intent.dataString?.lowercase()
        if (dataStr != null && dataStr.startsWith("content://downloads/")) {
            return true
        }
        val mime = intent.type?.lowercase()
        if (action == Intent.ACTION_VIEW && mime != null && mime in DOWNLOAD_MIME_TYPES) {
            return true
        }
        return false
    }

    private companion object {
        const val STREAM_MUSIC = 3
        const val OP_READ_CLIPBOARD = 29
        const val PKG_MI_MARKET = "com.xiaomi.market"
        const val PKG_MI_DOWNLOADS_UI = "com.android.providers.downloads.ui"
        const val ACTION_VIEW_DOWNLOADS = "android.intent.action.VIEW_DOWNLOADS"

        val DOWNLOAD_MIME_TYPES = setOf(
            "application/octet-stream",
            "application/zip",
            "application/x-rar-compressed",
            "application/x-7z-compressed",
            "application/x-bittorrent"
        )
    }
}
