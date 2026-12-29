package com.eggfine.hypergo.hook.rules.connect

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) VoIP all-app seamless recording,
 * Super Island AI recorder capsule, Bluetooth camera mic recording, and distributed audio unlock
 * for `com.miui.audiomonitor`.
 *
 * Bytecode-verified against `_refs/com.miui.audiomonitor.apk` (unobfuscated):
 * 1. `connectAudio.voipUnlockAllAppsRecording`:
 *    - `com.miui.audiomonitor.voiprecord.utils.WhiteListUtil.isMeetingReminderApp(String) -> true`
 *    - `com.miui.audiomonitor.voiprecord.utils.BlockListHelper.checkBlockList(String) -> false`
 *    - `com.miui.audiomonitor.voiprecord.utils.AIActionAppsUtil.isAIActionSupportedApp(String) -> true`
 *    - `com.miui.audiomonitor.utils.Utils.isSupportAIRecorder(Context) -> true` & `isSupportIsLand(Context) -> true`
 *    - `com.miui.audiomonitor.VoipRecordSettingsActivity.isWhiteListRegion() -> true`
 *    - `com.miui.audiomonitor.voiprecord.MiuiVoipRecorderService.isRecordingAllowed(String, int, int)` &
 *      `updateFloatViewState()`: dynamically injects active VoIP package and foreground activity into
 *      `CloudControlUtil.sVoipPkgList` / `CloudControlUtil.sAvtivityList` for all apps.
 *    - `com.miui.audiomonitor.voiprecord.view.IslandViewManager`: `hasFocusPermission(Context) -> true`,
 *      `isNeedReminder(String) -> true`, and `chooseAppropriateUI(boolean)` default-enables unset packages
 *      when global VoIP recording is active.
 * 2. `connectAudio.voipUnlockBtAndDistAudio`:
 *    - `com.miui.audiomonitor.MiuiCameraBTRecordService.onStartCommand(Intent, int, int)` &
 *      `MiuiCameraBTRecordService$1.onRecordingConfigChanged(List)`: unlocks Bluetooth SCO camera
 *      recording service for third-party camera / recorder apps beyond `com.android.camera`.
 *    - `com.miui.audiomonitor.distaudio.resource.ResourceManager.getLocalDeviceRegion() -> "cn"` &
 *      `com.miui.audiomonitor.distaudio.service.IDistAudioManager` constructor `isCNRegion = true`:
 *      prevents non-CN region gating from issuing `dist_record_stop=on`.
 */
class AudioMonitorVoipHookStrategy : HookStrategy {
    override val id: String = "audiomonitor_voip_dist_audio"
    override val targetPackage: String = "com.miui.audiomonitor"
    override val matchAllSubProcesses: Boolean = true

    private val activeThirdPartyBtRecordPkg = AtomicReference<String?>(null)

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ca = config.system.connectAudio
        return ca.voipUnlockAllAppsRecording || ca.voipUnlockBtAndDistAudio
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ca = config.system.connectAudio

        if (ca.voipUnlockAllAppsRecording) {
            installVoipAllAppsRecordingHooks(module, classLoader, config, handles)
        }
        if (ca.voipUnlockBtAndDistAudio) {
            installBtAndDistAudioHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installVoipAllAppsRecordingHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val cloudControlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.utils.CloudControlUtil"
        )

        // 1. WhiteListUtil.isMeetingReminderApp(String) -> true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.utils.WhiteListUtil"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isMeetingReminderApp", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_voip_whitelist_meeting", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 2. BlockListHelper.checkBlockList(String) -> false
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.utils.BlockListHelper"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "checkBlockList", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_voip_blocklist", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }
        }

        // 3. AIActionAppsUtil.isAIActionSupportedApp(String) -> true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.utils.AIActionAppsUtil"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isAIActionSupportedApp", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_voip_ai_action_apps", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 4. Utils.isSupportAIRecorder(Context) & Utils.isSupportIsLand(Context) -> true
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.audiomonitor.utils.Utils")?.let { cls ->
            for (methodName in listOf("isSupportAIRecorder", "isSupportIsLand")) {
                ReflectHelper.findMethodExactOrR8(cls, methodName, Context::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_utils_$methodName", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                            return@hookSafe chain.proceed()
                        }
                        true
                    }?.let { handles.add(it) }
                }
            }
        }

        // 5. VoipRecordSettingsActivity.isWhiteListRegion() -> true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.VoipRecordSettingsActivity"
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isWhiteListRegion")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_voip_settings_region", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 6. MiuiVoipRecorderService: isRecordingAllowed & updateFloatViewState
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.MiuiVoipRecorderService"
        )?.let { serviceCls ->
            ReflectHelper.findMethodExactOrR8(
                serviceCls,
                "isRecordingAllowed",
                String::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_voip_recording_allowed", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    val requestState = (chain.args.getOrNull(2) as? Number)?.toInt() ?: 0
                    // Preserve explicit stop signal (requestState == 1 triggers stopSelf())
                    if (requestState == 1 || pkg.isNullOrBlank()) {
                        return@hookSafe chain.proceed()
                    }
                    ensureEntryInCloudStaticList(cloudControlCls, "sVoipPkgList", pkg)
                    true
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(serviceCls, "updateFloatViewState")?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_voip_update_float_state", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookBefore
                    }
                    val activePkg = ReflectHelper.getStaticFieldValue<String>(
                        serviceCls,
                        "activePlayerPkgName"
                    )
                    if (!activePkg.isNullOrBlank()) {
                        ensureEntryInCloudStaticList(cloudControlCls, "sVoipPkgList", activePkg)
                        val self = chain.thisObject
                        val ctx = runCatching {
                            ReflectHelper.invokeMethod(self, "getApplicationContext") as? Context
                        }.getOrNull()
                        if (ctx != null) {
                            val topActivity = runCatching {
                                ReflectHelper.invokeMethod(self, "getRunningActivityName", ctx) as? String
                            }.getOrNull()
                            if (!topActivity.isNullOrBlank()) {
                                ensureEntryInCloudStaticList(cloudControlCls, "sAvtivityList", topActivity)
                            }
                        }
                    }
                }?.let { handles.add(it) }
            }
        }

        // 7. IslandViewManager: Super Island focus permission, reminder unlock & default per-app enable
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.voiprecord.view.IslandViewManager"
        )?.let { islandCls ->
            ReflectHelper.findMethodExactOrR8(
                islandCls,
                "hasFocusPermission",
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_island_focus_perm", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                islandCls,
                "isNeedReminder",
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_island_need_reminder", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                islandCls,
                "chooseAppropriateUI",
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_island_choose_ui", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockAllAppsRecording) {
                        return@hookBefore
                    }
                    val self = chain.thisObject ?: return@hookBefore
                    val activePkg = ReflectHelper.getFieldValue<String>(self, "mActivePackageName")
                        ?.takeIf { it.isNotBlank() } ?: return@hookBefore
                    val prefs = ReflectHelper.getFieldValue<SharedPreferences>(self, "mSettings")
                        ?: return@hookBefore
                    val voipOpen = prefs.getString("persist.sys.voip_record.open", "")
                    val appStatus = prefs.getString(activePkg, "")
                    // Only default-enable unset packages when global VoIP switch is ON; respect explicit "false"
                    if (voipOpen == "true" && appStatus.isNullOrEmpty()) {
                        prefs.edit().putString(activePkg, "true").apply()
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installBtAndDistAudioHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. MiuiCameraBTRecordService: allow non-camera recording apps to use Bluetooth SCO mic monitor
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.MiuiCameraBTRecordService"
        )?.let { btRecCls ->
            ReflectHelper.findMethodExactOrR8(
                btRecCls,
                "onStartCommand",
                Intent::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_camera_bt_record_start", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockBtAndDistAudio) {
                        return@hookBefore
                    }
                    val intent = chain.args.getOrNull(0) as? Intent ?: return@hookBefore
                    val pkg = intent.getStringExtra("packageName")
                    if (!pkg.isNullOrBlank() && pkg != CAMERA_PKG) {
                        activeThirdPartyBtRecordPkg.set(pkg)
                        intent.putExtra("packageName", CAMERA_PKG)
                    } else if (pkg == CAMERA_PKG) {
                        activeThirdPartyBtRecordPkg.set(null)
                    }
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.MiuiCameraBTRecordService\$1"
        )?.let { callbackCls ->
            ReflectHelper.findMethodExactOrR8(
                callbackCls,
                "onRecordingConfigChanged",
                List::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_camera_bt_record_callback", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockBtAndDistAudio) {
                        return@hookSafe chain.proceed()
                    }
                    val targetPkg = activeThirdPartyBtRecordPkg.get()
                    if (targetPkg.isNullOrBlank()) {
                        return@hookSafe chain.proceed()
                    }
                    val configs = chain.args.getOrNull(0) as? List<*> ?: return@hookSafe chain.proceed()
                    val callbackObj = chain.thisObject ?: return@hookSafe chain.proceed()
                    val serviceObj = ReflectHelper.getFieldValue<Any>(callbackObj, "this\$0")
                        ?: return@hookSafe chain.proceed()
                    val handler = ReflectHelper.getFieldValue<Handler>(serviceObj, "mHandler")
                    var stillRecording = false
                    for (item in configs) {
                        val recCfg = item as? AudioRecordingConfiguration ?: continue
                        val clientPkg = runCatching {
                            ReflectHelper.invokeMethod(recCfg, "getClientPackageName") as? String
                        }.getOrNull()
                        if (clientPkg == targetPkg || clientPkg == CAMERA_PKG) {
                            stillRecording = true
                            val deviceType = recCfg.audioDevice?.type ?: -1
                            if (handler != null) {
                                val msg = handler.obtainMessage()
                                msg.obj = "record_callback"
                                msg.arg1 = deviceType
                                handler.sendMessage(msg)
                            }
                        }
                    }
                    if (!stillRecording) {
                        activeThirdPartyBtRecordPkg.set(null)
                        val audioManager = ReflectHelper.getFieldValue<AudioManager>(serviceObj, "mAudioManager")
                        val cb = ReflectHelper.getFieldValue<AudioManager.AudioRecordingCallback>(
                            serviceObj,
                            "mAudioRecordingCallback"
                        )
                        if (audioManager != null && cb != null) {
                            runCatching { audioManager.unregisterAudioRecordingCallback(cb) }
                        }
                        ReflectHelper.invokeMethod(serviceObj, "stopSelf")
                    }
                    null
                }?.let { handles.add(it) }
            }
        }

        // 2. DistAudio ResourceManager.getLocalDeviceRegion() -> "cn"
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.distaudio.resource.ResourceManager"
        )?.let { resMgrCls ->
            ReflectHelper.findMethodExactOrR8(resMgrCls, "getLocalDeviceRegion")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_dist_audio_region", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockBtAndDistAudio) {
                        return@hookSafe chain.proceed()
                    }
                    "cn"
                }?.let { handles.add(it) }
            }
        }

        // 3. IDistAudioManager constructors -> ensure isCNRegion = true
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.audiomonitor.distaudio.service.IDistAudioManager"
        )?.let { distMgrCls ->
            ReflectHelper.findConstructors(distMgrCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_dist_audio_ctor_$idx", ctor) { chain, _ ->
                    if (!config.moduleEnabled || !config.system.connectAudio.voipUnlockBtAndDistAudio) {
                        return@hookAfter
                    }
                    ReflectHelper.setFieldValue(chain.thisObject, "isCNRegion", true)
                }?.let { handles.add(it) }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun ensureEntryInCloudStaticList(
        cloudControlCls: Class<*>?,
        fieldName: String,
        entry: String
    ) {
        if (cloudControlCls == null || entry.isBlank()) return
        val list = ReflectHelper.getStaticFieldValue<MutableList<String>>(cloudControlCls, fieldName)
            ?: return
        synchronized(list) {
            if (!list.contains(entry)) {
                runCatching { list.add(entry) }
            }
        }
    }

    companion object {
        private const val CAMERA_PKG = "com.android.camera"
    }
}
