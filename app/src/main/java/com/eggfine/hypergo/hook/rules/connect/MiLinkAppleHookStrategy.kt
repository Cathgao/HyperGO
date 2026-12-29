package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.os.Environment
import android.service.notification.StatusBarNotification
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.File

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
                    val ctx = ReflectHelper.currentApplication()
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
