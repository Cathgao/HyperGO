package com.eggfine.hypergo.hook.rules.connect

import android.bluetooth.BluetoothDevice
import android.content.Context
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
