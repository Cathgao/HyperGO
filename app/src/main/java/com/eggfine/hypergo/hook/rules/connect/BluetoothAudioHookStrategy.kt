package com.eggfine.hypergo.hook.rules.connect

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.json.JSONObject
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicReference

private val BT_AUDIO_DEXKIT_EXCLUDE_PACKAGES = listOf(
    "android",
    "androidx",
    "com.google",
    "kotlin",
    "kotlinx",
    "miuix",
    "okhttp3",
    "okio",
    "org.apache"
)

/**
 * Pure HyperOS 4 (OS4.0.6.0.XBLCNXM, Android 17 / SDK 37) Bluetooth Super Island popup,
 * AirPods / third-party headset enhancement, and Auracast LE Audio unlock for `com.xiaomi.bluetooth`.
 *
 * Bytecode-verified against `_refs/com.xiaomi.bluetooth.apk` (BluetoothExtension):
 * 1. `connectAudio.btUnlockIslandPopupWhitelist`:
 *    - `com.android.bluetooth.ble.app.MiuiNearbyService.parseBtHalfOnJsonData(JSONArray, JSONObject)`:
 *      overrides cloud `fc_bthalfonwhitelistapp.json` restriction flags (`enableRestrict=false`,
 *      `enableBle=true`, `enableAlwaysShowSwitch=true`).
 *    - `com.android.bluetooth.ble.app.MiuiAppCertUtil.isWhiteListApp(String)`: unlocks nearby / popup
 *      app whitelist without touching privileged Wi-Fi password permission checks.
 *    - `com.android.bluetooth.ble.app.easytether.EasyTetherCoreManager.isSupportEasyTether()`: unlocks
 *      EasyTether / `ParamIsland` Super Island capability outside secure space.
 *    - `o1.f` (`ProvisionUtil`, DexKit fallback): `h()` (`isRootBuild`) returns `false` and
 *      `f(Context)` (`isEnableFastConnect`) returns `true`.
 *    - `com.android.bluetooth.ble.app.MiuiBluetoothNotification.getFocusProtocolVersion()`: guarantees
 *      protocol version >= 3 for Super Island headset popups.
 * 2. `connectAudio.btEnhanceAirPodsAndHeadset`:
 *    - `com.android.bluetooth.ble.MiuiApplication`: keeps `mThirdPartyHeadsetEnable = 1` and the
 *      AirPods adapter static flag (`f4190t`, with DexKit fallback) enabled after `initAdapterSettings()`
 *      and `updateThirdPartyHeadsetEnable()`.
 *    - `com.xiaomi.bluetooth.modules.airlibrary.db.AirLocalStorage.isFeatureSupport(Context, BluetoothDevice, String)`
 *      and `com.xiaomi.bluetooth.modules.airlibrary.utils.Config` (`isSupportBasicNoise`,
 *      `isSupportConnectL2cap`, `isSupportEarDetection`): unlocks ANC, ear detection, and L2CAP features.
 *    - `com.android.bluetooth.ble.app.headset.notificationtalk.MiHeadsetNotificationListener`:
 *      unlocks screen-on headset notification read-aloud (`m() -> false`) and removes per-app whitelist
 *      filtering in `j(String, String, String)` / `h(String, String)` while respecting the user's
 *      `notificationTalkSwitch` toggle.
 * 3. `connectAudio.btUnlockAuracast`:
 *    - `com.android.bluetooth.ble.app.headset.MiuiLeAudioManager.isLeAudioSupported(Context)`: returns `true`
 *      and caches `mLeAudioSupport = 10`.
 *    - `com.android.bluetooth.ble.app.headset.MiuiLeAudioStateManager.checkDeviceSupportLEAudio(BluetoothDevice)`:
 *      returns `true` for non-null devices.
 *    - `com.android.settingslib.bluetooth.LocalBluetoothProfileManager.isTbsProfileEnabled()`: returns `true`.
 */
class BluetoothExtensionHookStrategy : HookStrategy {
    override val id: String = "bt_extension_island_airpods_auracast"
    override val targetPackage: String = "com.xiaomi.bluetooth"
    override val matchAllSubProcesses: Boolean = true

    private val notifTalkCurrentPkg = ThreadLocal<String?>()

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ca = config.system.connectAudio
        return ca.btUnlockIslandPopupWhitelist ||
            ca.btEnhanceAirPodsAndHeadset ||
            ca.btUnlockAuracast
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ca = config.system.connectAudio

        if (ca.btUnlockIslandPopupWhitelist) {
            installIslandPopupWhitelistHooks(module, classLoader, config, handles)
        }
        if (ca.btEnhanceAirPodsAndHeadset) {
            installAirPodsAndHeadsetHooks(module, classLoader, config, handles)
        }
        if (ca.btUnlockAuracast) {
            installAuracastHooks(module, classLoader, config, handles)
        }

        return handles
    }

    private fun installIslandPopupWhitelistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. MiuiNearbyService.parseBtHalfOnJsonData(JSONArray, JSONObject)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.MiuiNearbyService"
        )?.let { nearbyCls ->
            ReflectHelper.findMethodExactOrR8(
                nearbyCls,
                "parseBtHalfOnJsonData",
                JSONArray::class.java,
                JSONObject::class.java
            )?.let { m ->
                ReflectHelper.hookBefore(module, "${id}_nearby_parse_halfon", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookBefore
                    }
                    val jsonObj = chain.args.getOrNull(1) as? JSONObject ?: return@hookBefore
                    runCatching {
                        jsonObj.put("enableRestrict", false)
                        jsonObj.put("enableBle", true)
                        jsonObj.put("enableAlwaysShowSwitch", true)
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. MiuiAppCertUtil.isWhiteListApp(String) (never touches getWifiPassword checkPermission)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.MiuiAppCertUtil"
        )?.let { certCls ->
            ReflectHelper.findMethodExactOrR8(
                certCls,
                "isWhiteListApp",
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_cert_whitelist_app", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    if (!pkg.isNullOrBlank()) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. EasyTetherCoreManager.isSupportEasyTether()
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.easytether.EasyTetherCoreManager"
        )?.let { tetherCls ->
            ReflectHelper.findMethodExactOrR8(tetherCls, "isSupportEasyTether")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_easytether_support", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookSafe chain.proceed()
                    }
                    val self = chain.thisObject
                    val inSecureSpace = runCatching {
                        ReflectHelper.invokeMethod(self, "isSecureSpace") as? Boolean
                    }.getOrNull() == true
                    if (inSecureSpace) {
                        return@hookSafe chain.proceed()
                    }
                    ReflectHelper.setFieldValue(self, "mEasyTetherCloudControlEnable", true)
                    ReflectHelper.setFieldValue(self, "mIsSupported", true)
                    true
                }?.let { handles.add(it) }
            }
        }

        // 4. ProvisionUtil (Tier-1: o1.f, Tier-2: DexKit fallback)
        val provisionCls = resolveProvisionUtilClass(classLoader)
        if (provisionCls != null) {
            resolveProvisionIsRootMethod(classLoader, provisionCls)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_provision_is_root", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }
            resolveProvisionFastConnectMethod(classLoader, provisionCls)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_provision_fast_connect", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 5. MiuiBluetoothNotification.getFocusProtocolVersion() -> >= 3 for Super Island v3
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.MiuiBluetoothNotification"
        )?.let { notifCls ->
            ReflectHelper.findMethodExactOrR8(notifCls, "getFocusProtocolVersion")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_focus_protocol_v3", m) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockIslandPopupWhitelist) {
                        return@hookSafe orig
                    }
                    val version = (orig as? Number)?.toInt() ?: 0
                    if (version < 3) 3 else orig
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installAirPodsAndHeadsetHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. MiuiApplication adapter & third-party headset enable flags
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.MiuiApplication"
        )?.let { appCls ->
            val airpodsEnableFieldName = resolveAirPodsAdapterFlagFieldName(appCls)
            val forceEnableFlags: () -> Unit = {
                ReflectHelper.setStaticFieldValue(appCls, "mThirdPartyHeadsetEnable", 1)
                if (airpodsEnableFieldName != null) {
                    ReflectHelper.setStaticFieldValue(appCls, airpodsEnableFieldName, 1)
                }
            }
            ReflectHelper.findMethodExactOrR8(appCls, "initAdapterSettings")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_app_init_adapter_settings", m) { _, _ ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookAfter
                    }
                    forceEnableFlags()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(appCls, "updateThirdPartyHeadsetEnable")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_app_update_third_party_headset", m) { _, _ ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookAfter
                    }
                    forceEnableFlags()
                }?.let { handles.add(it) }
            }
        }

        // 2. AirLocalStorage.isFeatureSupport(Context, BluetoothDevice, String)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.bluetooth.modules.airlibrary.db.AirLocalStorage"
        )?.let { storageCls ->
            ReflectHelper.findMethodExactOrR8(
                storageCls,
                "isFeatureSupport",
                Context::class.java,
                BluetoothDevice::class.java,
                String::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_air_local_feature_support", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookSafe chain.proceed()
                    }
                    val device = chain.args.getOrNull(1)
                    val feature = chain.args.getOrNull(2) as? String
                    if (device != null && feature in AIRPODS_SUPPORTED_FEATURES) {
                        true
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 3. AirLibrary Config.isSupportBasicNoise / isSupportConnectL2cap / isSupportEarDetection
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.bluetooth.modules.airlibrary.utils.Config"
        )?.let { cfgCls ->
            for (methodName in listOf(
                "isSupportBasicNoise",
                "isSupportConnectL2cap",
                "isSupportEarDetection"
            )) {
                ReflectHelper.findMethodExactOrR8(cfgCls, methodName, String::class.java)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_air_cfg_$methodName", m) { chain ->
                        if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                            return@hookSafe chain.proceed()
                        }
                        val model = chain.args.getOrNull(0) as? String
                        if (!model.isNullOrBlank()) true else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 4. MiHeadsetNotificationListener: screen-on read-aloud + all-app notification talk list
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.headset.notificationtalk.MiHeadsetNotificationListener"
        )?.let { listenerCls ->
            resolveNotifTalkScreenOnMethod(classLoader, listenerCls)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_notif_talk_screen_on", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookSafe chain.proceed()
                    }
                    false
                }?.let { handles.add(it) }
            }

            val dispatchMethod = resolveNotifTalkDispatchMethod(classLoader, listenerCls)
            val readPrefMethod = resolveNotifTalkReadPrefMethod(classLoader, listenerCls)
            if (dispatchMethod != null && readPrefMethod != null) {
                ReflectHelper.hookSafe(module, "${id}_notif_talk_dispatch", dispatchMethod) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookSafe chain.proceed()
                    }
                    val pkg = chain.args.getOrNull(0) as? String
                    notifTalkCurrentPkg.set(pkg)
                    try {
                        chain.proceed()
                    } finally {
                        notifTalkCurrentPkg.remove()
                    }
                }?.let { handles.add(it) }

                ReflectHelper.hookSafe(module, "${id}_notif_talk_applist", readPrefMethod) { chain ->
                    val orig = chain.proceed()
                    if (!config.moduleEnabled || !config.system.connectAudio.btEnhanceAirPodsAndHeadset) {
                        return@hookSafe orig
                    }
                    val key = chain.args.getOrNull(0) as? String
                    val currentPkg = notifTalkCurrentPkg.get()
                    if (key == "notificationTalkAppList" && !currentPkg.isNullOrBlank()) {
                        val existing = orig as? String ?: ""
                        if (!existing.contains(currentPkg)) {
                            return@hookSafe if (existing.isEmpty()) currentPkg else "$existing,$currentPkg"
                        }
                    }
                    orig
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installAuracastHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 1. MiuiLeAudioManager.isLeAudioSupported(Context)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.headset.MiuiLeAudioManager"
        )?.let { leMgrCls ->
            ReflectHelper.findMethodExactOrR8(
                leMgrCls,
                "isLeAudioSupported",
                Context::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_le_audio_supported", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockAuracast) {
                        return@hookSafe chain.proceed()
                    }
                    ReflectHelper.setStaticFieldValue(leMgrCls, "mLeAudioSupport", 10)
                    true
                }?.let { handles.add(it) }
            }
        }

        // 2. MiuiLeAudioStateManager.checkDeviceSupportLEAudio(BluetoothDevice)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.bluetooth.ble.app.headset.MiuiLeAudioStateManager"
        )?.let { leStateCls ->
            ReflectHelper.findMethodExactOrR8(
                leStateCls,
                "checkDeviceSupportLEAudio",
                BluetoothDevice::class.java
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_le_audio_device_support", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockAuracast) {
                        return@hookSafe chain.proceed()
                    }
                    if (chain.args.getOrNull(0) != null) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 3. LocalBluetoothProfileManager.isTbsProfileEnabled()
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settingslib.bluetooth.LocalBluetoothProfileManager"
        )?.let { profileMgrCls ->
            ReflectHelper.findMethodExactOrR8(profileMgrCls, "isTbsProfileEnabled")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_tbs_profile_enabled", m) { chain ->
                    if (!config.moduleEnabled || !config.system.connectAudio.btUnlockAuracast) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }
    }

    private fun resolveProvisionUtilClass(classLoader: ClassLoader): Class<*>? {
        // Tier-1: verified OS4.0.6.0.XBLCNXM class o1.f
        ReflectHelper.loadClassOrNull(classLoader, "o1.f")?.let { candidate ->
            val hasRoot = ReflectHelper.findMethodExactOrR8(candidate, "h")
                ?.let { Modifier.isStatic(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType } == true
            val hasFast = ReflectHelper.findMethodExactOrR8(candidate, "f", Context::class.java)
                ?.let { Modifier.isStatic(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType } == true
            if (hasRoot && hasFast) return candidate
        }
        // Tier-2: DexKit cached lookup
        val clsName = DexKitCacheManager.getOrFindClass("bt_provision_util_cls") { bridge ->
            bridge.findClass(
                FindClass.create()
                    .excludePackages(BT_AUDIO_DEXKIT_EXCLUDE_PACKAGES)
                    .matcher(
                        ClassMatcher.create().usingStrings(
                            "ProvisionUtil",
                            "isRootBuild true",
                            "isEnableFastConnect disable by bt off: "
                        )
                    )
            ).firstOrNull()?.name
        } ?: return null
        return ReflectHelper.loadClassOrNull(classLoader, clsName)
    }

    private fun resolveProvisionIsRootMethod(classLoader: ClassLoader, provisionCls: Class<*>): Method? {
        if (provisionCls.name == "o1.f") {
            ReflectHelper.findMethodExactOrR8(provisionCls, "h")?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    return m
                }
            }
        }
        return DexKitCacheManager.getOrFindMethod("bt_provision_is_root_m") { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .searchPackages(listOf(provisionCls.name.substringBeforeLast('.', "")))
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(provisionCls.name)
                            .paramCount(0)
                            .returnType("boolean")
                            .usingStrings("isRootBuild true")
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    private fun resolveProvisionFastConnectMethod(classLoader: ClassLoader, provisionCls: Class<*>): Method? {
        if (provisionCls.name == "o1.f") {
            ReflectHelper.findMethodExactOrR8(provisionCls, "f", Context::class.java)?.let { m ->
                if (Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                    return m
                }
            }
        }
        return DexKitCacheManager.getOrFindMethod("bt_provision_fast_connect_m") { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .searchPackages(listOf(provisionCls.name.substringBeforeLast('.', "")))
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(provisionCls.name)
                            .paramTypes("android.content.Context")
                            .returnType("boolean")
                            .usingStrings("persist.bluetooth.disablemifastconnect")
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    private fun resolveAirPodsAdapterFlagFieldName(appCls: Class<*>): String? {
        // Tier-1: verified OS4.0.6.0.XBLCNXM static int field f4190t
        ReflectHelper.findFieldOrNull(appCls, "f4190t")?.let { f ->
            if (Modifier.isStatic(f.modifiers) && f.type == Int::class.javaPrimitiveType) {
                return f.name
            }
        }
        // Fallback: non-final static int field other than mThirdPartyHeadsetEnable
        return appCls.declaredFields.firstOrNull { f ->
            Modifier.isStatic(f.modifiers) &&
                !Modifier.isFinal(f.modifiers) &&
                f.type == Int::class.javaPrimitiveType &&
                f.name != "mThirdPartyHeadsetEnable"
        }?.name
    }

    private fun resolveNotifTalkScreenOnMethod(classLoader: ClassLoader, listenerCls: Class<*>): Method? {
        ReflectHelper.findMethodExactOrR8(listenerCls, "m")?.let { m ->
            if (!Modifier.isStatic(m.modifiers) && m.returnType == Boolean::class.javaPrimitiveType) {
                return m
            }
        }
        return DexKitCacheManager.getOrFindMethod("bt_notif_talk_screen_on_m") { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(listenerCls.name)
                            .paramCount(0)
                            .returnType("boolean")
                            .usingStrings("power")
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    private fun resolveNotifTalkDispatchMethod(classLoader: ClassLoader, listenerCls: Class<*>): Method? {
        ReflectHelper.findMethodExactOrR8(
            listenerCls,
            "j",
            String::class.java,
            String::class.java,
            String::class.java
        )?.let { m ->
            if (!Modifier.isStatic(m.modifiers) && m.returnType == Void.TYPE) return m
        }
        return DexKitCacheManager.getOrFindMethod("bt_notif_talk_dispatch_m") { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(listenerCls.name)
                            .paramTypes("java.lang.String", "java.lang.String", "java.lang.String")
                            .returnType("void")
                            .usingStrings("notificationTalkAppList", "notificationTalkSwitch")
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    private fun resolveNotifTalkReadPrefMethod(classLoader: ClassLoader, listenerCls: Class<*>): Method? {
        ReflectHelper.findMethodExactOrR8(
            listenerCls,
            "h",
            String::class.java,
            String::class.java
        )?.let { m ->
            if (!Modifier.isStatic(m.modifiers) && m.returnType == String::class.java) return m
        }
        return DexKitCacheManager.getOrFindMethod("bt_notif_talk_read_pref_m") { bridge ->
            val md = bridge.findMethod(
                FindMethod.create()
                    .matcher(
                        MethodMatcher.create()
                            .declaredClass(listenerCls.name)
                            .paramTypes("java.lang.String", "java.lang.String")
                            .returnType("java.lang.String")
                    )
            ).firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(md.className, md.methodName, md.paramTypeNames)
        }?.resolve(classLoader)
    }

    companion object {
        private val AIRPODS_SUPPORTED_FEATURES = setOf(
            "NoiseControl",
            "EarDetection",
            "ConnectL2cap"
        )
    }
}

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
