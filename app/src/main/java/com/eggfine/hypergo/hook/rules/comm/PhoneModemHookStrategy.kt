package com.eggfine.hypergo.hook.rules.comm

import android.content.Context
import android.os.PersistableBundle
import android.provider.Settings
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37) Telephony & Modem unlock strategy
 * (`com.android.phone` -> `CommAndModemConfig`):
 *
 * 1. `phoneUnlockNetworkMenus`:
 *    - `com.android.phone.NetworkModeManager`:
 *      - `isRemoveNetworkModeSettings(int)` & `isRemoveNetworkModeSettings(Phone)` -> `false`
 *      - `isRemoveNetworkModeForceNr(Phone)` -> `false`
 *    - `miui.telephony.TelephonyManagerEx` & `miui.telephony.TelephonyManager`:
 *      - `isDualNrSupported()`, `isDualSaSupported()`, `isN1Supported()`,
 *        `isN5Supported()`, `isN8Supported()`, `isN28Supported()`, `isBWPSupported()` -> `true`
 *    - `com.android.phone.MiuiPhoneUtils`:
 *      - `isSupportModemFeature()` -> `true`
 *      - `isModemFeatureSupported(int)` -> `true` for band feature IDs (`-1` N5/N8, `1` N28, `2` BWP, `3` N1)
 *    - `com.android.phone.FiveGCloudController` & `com.android.phone.UtilityDelegateImpl`:
 *      - `isModemFeatureDisabledByCloud(int, int)` -> `false` so `FiveGManagerBase.getModemFeatureMode(int, int)`
 *        reads each band's independent `Settings.Global` state without cloud forced-disable.
 *
 * 2. `phoneUnlockSmartDualSimAndWlan`:
 *    - Smart Dual-SIM: `MiuiPhoneUtils.shouldHideSmartDualSimButton() -> false`,
 *      `MiuiPhoneUtils.isSmartDualSimSwitchSupported() -> true`.
 *    - VoiceLink / Cross-SIM call assist: `MiuiPhoneUtils.isSupportVoiceLinkFeature() -> true`,
 *      `UtilityDelegateImpl.isSupportVoiceLinkByCloud() -> true`,
 *      `WifiCallSwitchView.shouldHideVoiceLinkButton(int) -> false`,
 *      and `TelephonyCloudController.CLOUD_VOICE_LINK_FEATURE_DISABLED = false` (restored when off).
 *    - WLAN Calling / VoWiFi switch visibility:
 *      `MiuiImsPhoneUtils.supportSecretCodeForVolteAndWfc` (all overloads) -> `true`,
 *      `MiuiImsPhoneUtils.showWifiCallSwitchView(Phone)` -> `true`,
 *      `CarrierConfigLoaderInjector.isVoWifiForceEnabled(Context)` -> `true`,
 *      `ImsAdapter.hideWfc(Context, int)` -> `false`,
 *      `ImsAdapter.isWfcEnabledByPlatform(Context, int)` -> `true`,
 *      `ImsAdapter.isWfcModeEditable(Context, int)` -> `true`,
 *      `WifiCallSwitchView.shouldShowWfcModeOption()` -> `true`.
 *
 * 3. `phoneDualSimVolteDataSwitch`:
 *    - `MiuiPhoneUtils.shouldHideViceSlotVolteDataButton() -> false`.
 *    - `MiuiPhoneUtils.isSmartSwitchDualSimSupported() -> false` when either Dual-SIM option is unlocked
 *      so `MobileNetworkSettings` and `MiuiConfigureMobileSettings` expose standalone
 *      `mButtonViceSlotVolteData` and `mButtonSmartDualSim` checkboxes independently.
 *    - Guards `MiuiPhoneUtils.smartSwitchDualSimDbInit(Context)` & `intelligentDualSimDbInit(Context)`
 *      from wiping `vice_slot_volte_data_enabled` to `0` when `smart_dual_sim == 0`, and seeds
 *      `vice_slot_volte_data_enabled = 1` once per enable transition.
 *
 * 4. `phoneDisableNonDataSimFiveG`:
 *    - Keeps 5G disabled on non-data SIM slots regardless of the Control Center 5G toggle.
 *    - Enforces `enabled = false` in `FiveGManagerBase.setFivegEnabled(boolean, int)`,
 *      `onSetUserFiveGEnabled(boolean, int)`, `onSetUserFiveGEnabled(SwitchStatus)`,
 *      and `enableFiveGUser(boolean, int)` for any valid non-data slot.
 *    - Re-checks on `PhoneGlobals.onCreate()`, `onInitFiveGData()`, `onDataSlotReady(boolean)`,
 *      and `onSimStateChanged(int, int)`, and keeps 5G tied to the data SIM role in
 *      `changeFivegNetwork()`.
 *    - Immediately turns off 5G on non-data slots when enabled live, and restores them to match
 *      the current data SIM when turned off live.
 */
class PhoneModemHookStrategy : HookStrategy {
    override val id: String = "phone_modem_unlock"
    override val targetPackage: String = "com.android.phone"
    override val matchAllSubProcesses: Boolean = true

    @Volatile
    private var savedVoiceLinkCloudDisabled: Boolean? = null

    @Volatile
    private var viceVolteDataSeeded: Boolean = false

    @Volatile
    private var phoneReady: Boolean = false

    @Volatile
    private var lastDisableNonDataSimFiveG: Boolean = false

    // Always on with the module, so that phoneDisableNonDataSimFiveG takes effect without a reboot. What is hooked in the
    // phone app depends on the switches, see install().
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private fun isNetworkMenusActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneUnlockNetworkMenus

    private fun isSmartDualSimAndWlanActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneUnlockSmartDualSimAndWlan

    private fun isViceVolteDataActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneDualSimVolteDataSwitch

    private fun isDisableNonDataSimFiveGActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneDisableNonDataSimFiveG

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val hookedMethods = HashSet<Method>()

        installPhoneGlobalsReadyHook(module, classLoader, config, handles, hookedMethods)
        if (config.system.commModem.needsPhoneRestart()) {
            installNetworkAndModemHooks(module, classLoader, config, handles, hookedMethods)
            installSmartDualSimAndWlanHooks(module, classLoader, config, handles, hookedMethods)
            installViceSlotVolteDataHooks(module, classLoader, config, handles, hookedMethods)
        }
        config.whenSystemNeeds({ it.commModem.phoneDisableNonDataSimFiveG }) {
            installNonDataSimFiveGHooks(module, classLoader, config, handles, hookedMethods)
        }

        lastDisableNonDataSimFiveG = isDisableNonDataSimFiveGActive(config)
        syncDynamicRuntimeState(module, classLoader, config)
        config.observe({ it.commModem }) {
            syncDynamicRuntimeState(module, classLoader, config)
        }

        return handles
    }

    private fun installPhoneGlobalsReadyHook(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>
    ) {
        // Seed vice_slot_volte_data_enabled and enforce non-data SIM 5G after PhoneGlobals.onCreate
        // (calling FiveGManagerBase.<clinit> during onPackageReady poisons TelephonyManager$Holder).
        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.PhoneGlobals")?.let { phoneGlobalsCls ->
            ReflectHelper.findMethodExactOrR8(phoneGlobalsCls, "onCreate")?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookAfter(module, "phone_globals_on_create_seed", m) { chain, _ ->
                        phoneReady = true
                        if (isViceVolteDataActive(config)) {
                            val ctx = chain.thisObject as? Context
                            if (ctx != null) {
                                ensureViceVolteDataEnabledOnce(module, classLoader, ctx)
                            }
                        }
                        if (isDisableNonDataSimFiveGActive(config)) {
                            enforceNonDataSimFiveGOff(module, classLoader)
                        }
                    }?.let(handles::add)
                }
            }
        }
    }

    private fun installNetworkAndModemHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>
    ) {
        val phoneCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.internal.telephony.Phone")

        // 1. NetworkModeManager
        val netModeMgrCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.NetworkModeManager")
        if (netModeMgrCls != null) {
            ReflectHelper.findMethodExactOrR8(
                netModeMgrCls,
                "isRemoveNetworkModeSettings",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_netmode_remove_int", m) {
                    if (isNetworkMenusActive(config)) false else null
                }
            }
            if (phoneCls != null) {
                ReflectHelper.findMethodExactOrR8(
                    netModeMgrCls,
                    "isRemoveNetworkModeSettings",
                    phoneCls
                )?.let { m ->
                    hookBooleanOnce(module, handles, hookedMethods, "phone_netmode_remove_phone", m) {
                        if (isNetworkMenusActive(config)) false else null
                    }
                }
                ReflectHelper.findMethodExactOrR8(
                    netModeMgrCls,
                    "isRemoveNetworkModeForceNr",
                    phoneCls
                )?.let { m ->
                    hookBooleanOnce(module, handles, hookedMethods, "phone_netmode_force_nr", m) {
                        if (isNetworkMenusActive(config)) false else null
                    }
                }
            }
        }

        // 2. TelephonyManagerEx & TelephonyManager Dual NR / Dual SA / N1 / N5 / N8 / N28 / BWP capabilities
        val tmClasses = listOfNotNull(
            ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.TelephonyManagerEx"),
            ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.TelephonyManager")
        )
        val bandSupportMethods = listOf(
            "isDualNrSupported",
            "isDualSaSupported",
            "isN1Supported",
            "isN5Supported",
            "isN8Supported",
            "isN28Supported",
            "isBWPSupported"
        )
        for (tmCls in tmClasses) {
            for (methodName in bandSupportMethods) {
                val m = ReflectHelper.findMethodExactOrR8(tmCls, methodName) ?: continue
                hookBooleanOnce(
                    module,
                    handles,
                    hookedMethods,
                    "phone_${tmCls.simpleName}_$methodName",
                    m
                ) {
                    if (isNetworkMenusActive(config)) true else null
                }
            }
        }

        // 3. MiuiPhoneUtils Modem Feature Helper gates
        val miuiPhoneUtilsCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.MiuiPhoneUtils")
        if (miuiPhoneUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "isSupportModemFeature")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_support_modem_feature", m) {
                    if (isNetworkMenusActive(config)) true else null
                }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiPhoneUtilsCls,
                "isModemFeatureSupported",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType && hookedMethods.add(m)) {
                    ReflectHelper.hookSafe(module, "phone_is_modem_feature_supported", m) { chain ->
                        if (isNetworkMenusActive(config)) {
                            val featureType = chain.args.getOrNull(0) as? Int
                            if (featureType in UNLOCKED_MODEM_FEATURE_TYPES) {
                                return@hookSafe true
                            }
                        }
                        chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        // 4. Prevent cloud control from force-disabling unlocked modem features
        val cloudClasses = listOf(
            "com.android.phone.FiveGCloudController",
            "com.android.phone.UtilityDelegateImpl"
        )
        for (clsName in cloudClasses) {
            val cls = ReflectHelper.loadClassOrNull(classLoader, clsName) ?: continue
            ReflectHelper.findMethodExactOrR8(
                cls,
                "isModemFeatureDisabledByCloud",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(
                    module,
                    handles,
                    hookedMethods,
                    "phone_${cls.simpleName}_modem_cloud_disabled",
                    m
                ) {
                    if (isNetworkMenusActive(config)) false else null
                }
            }
        }
    }

    private fun installSmartDualSimAndWlanHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>
    ) {
        val phoneCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.internal.telephony.Phone")
        val miuiPhoneUtilsCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.MiuiPhoneUtils")

        if (miuiPhoneUtilsCls != null) {
            // Smart Dual-SIM switch
            ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "shouldHideSmartDualSimButton")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_hide_smart_dual_sim", m) {
                    if (isSmartDualSimAndWlanActive(config)) false else null
                }
            }
            ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "isSmartDualSimSwitchSupported")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_smart_dual_sim_supported", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }

            // VoiceLink feature gate
            ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "isSupportVoiceLinkFeature")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_support_voice_link", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.UtilityDelegateImpl")?.let { utilCls ->
            ReflectHelper.findMethodExactOrR8(utilCls, "isSupportVoiceLinkByCloud")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_voice_link_cloud", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
        }

        // TelephonyCloudController.CLOUD_VOICE_LINK_FEATURE_DISABLED guard on cloud refresh
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.phone.CloudController.TelephonyCloudController"
        )?.let { cloudCtrlCls ->
            ReflectHelper.findMethodExactOrR8(cloudCtrlCls, "updateCloudControlInfo")?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookAfter(module, "phone_cloud_ctrl_voice_link", m) { _, _ ->
                        if (isSmartDualSimAndWlanActive(config)) {
                            ReflectHelper.setStaticFieldValue(
                                cloudCtrlCls,
                                "CLOUD_VOICE_LINK_FEATURE_DISABLED",
                                false
                            )
                        }
                    }?.let(handles::add)
                }
            }
        }

        // WLAN Calling / VoWiFi gates
        val miuiImsUtilsCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.MiuiImsPhoneUtils")
        if (miuiImsUtilsCls != null) {
            ReflectHelper.findMethodExactOrR8(miuiImsUtilsCls, "supportSecretCodeForVolteAndWfc")?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_wfc_secret_code_0", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiImsUtilsCls,
                "supportSecretCodeForVolteAndWfc",
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_wfc_secret_code_int", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
            ReflectHelper.findMethodExactOrR8(
                miuiImsUtilsCls,
                "supportSecretCodeForVolteAndWfc",
                PersistableBundle::class.java
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_wfc_secret_code_bundle", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
            if (phoneCls != null) {
                ReflectHelper.findMethodExactOrR8(miuiImsUtilsCls, "showWifiCallSwitchView", phoneCls)?.let { m ->
                    if (m.returnType == Boolean::class.javaPrimitiveType && hookedMethods.add(m)) {
                        ReflectHelper.hookSafe(module, "phone_show_wifi_call_switch", m) { chain ->
                            if (isSmartDualSimAndWlanActive(config) && chain.args.getOrNull(0) != null) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let(handles::add)
                    }
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.CarrierConfigLoaderInjector")
            ?.let { injectorCls ->
                ReflectHelper.findMethodExactOrR8(
                    injectorCls,
                    "isVoWifiForceEnabled",
                    Context::class.java
                )?.let { m ->
                    hookBooleanOnce(module, handles, hookedMethods, "phone_vowifi_force_enabled", m) {
                        if (isSmartDualSimAndWlanActive(config)) true else null
                    }
                }
            }

        val imsAdapterClasses = listOfNotNull(
            ReflectHelper.loadClassOrNull(classLoader, "com.android.services.telephony.ims.ImsAdapter"),
            ReflectHelper.loadClassOrNull(classLoader, "com.android.services.telephony.ims.ImsAdapterBase")
        )
        for (imsCls in imsAdapterClasses) {
            ReflectHelper.findMethodExactOrR8(
                imsCls,
                "hideWfc",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_${imsCls.simpleName}_hide_wfc", m) {
                    if (isSmartDualSimAndWlanActive(config)) false else null
                }
            }
            ReflectHelper.findMethodExactOrR8(
                imsCls,
                "isWfcEnabledByPlatform",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_${imsCls.simpleName}_wfc_platform", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
            ReflectHelper.findMethodExactOrR8(
                imsCls,
                "isWfcModeEditable",
                Context::class.java,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                hookBooleanOnce(module, handles, hookedMethods, "phone_${imsCls.simpleName}_wfc_editable", m) {
                    if (isSmartDualSimAndWlanActive(config)) true else null
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.settings.WifiCallSwitchView")
            ?.let { wfcViewCls ->
                ReflectHelper.findMethodExactOrR8(
                    wfcViewCls,
                    "shouldHideVoiceLinkButton",
                    Int::class.javaPrimitiveType!!
                )?.let { m ->
                    hookBooleanOnce(module, handles, hookedMethods, "phone_wfc_view_hide_voicelink", m) {
                        if (isSmartDualSimAndWlanActive(config)) false else null
                    }
                }
                ReflectHelper.findMethodExactOrR8(wfcViewCls, "shouldShowWfcModeOption")?.let { m ->
                    hookBooleanOnce(module, handles, hookedMethods, "phone_wfc_view_show_mode", m) {
                        if (isSmartDualSimAndWlanActive(config)) true else null
                    }
                }
            }
    }

    private fun installViceSlotVolteDataHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>
    ) {
        val miuiPhoneUtilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.phone.MiuiPhoneUtils"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "shouldHideViceSlotVolteDataButton")?.let { m ->
            hookBooleanOnce(module, handles, hookedMethods, "phone_hide_vice_volte_data", m) {
                if (isViceVolteDataActive(config)) false else null
            }
        }

        // Expose standalone mButtonViceSlotVolteData & mButtonSmartDualSim preferences in
        // MobileNetworkSettings and MiuiConfigureMobileSettings instead of hiding one when the other is off.
        ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, "isSmartSwitchDualSimSupported")?.let { m ->
            hookBooleanOnce(module, handles, hookedMethods, "phone_combined_smart_switch_supported", m) {
                if (isViceVolteDataActive(config) || isSmartDualSimAndWlanActive(config)) false else null
            }
        }

        // Prevent boot DB init from resetting vice_slot_volte_data_enabled to 0 when smart_dual_sim == 0
        for (initName in listOf("smartSwitchDualSimDbInit", "intelligentDualSimDbInit")) {
            ReflectHelper.findMethodExactOrR8(miuiPhoneUtilsCls, initName, Context::class.java)?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookSafe(module, "phone_$initName", m) { chain ->
                        if (isViceVolteDataActive(config)) {
                            val ctx = chain.args.getOrNull(0) as? Context
                            if (ctx != null) {
                                ensureViceVolteDataEnabledOnce(module, classLoader, ctx)
                            }
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }
    }

    private fun installNonDataSimFiveGHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>
    ) {
        val fiveGMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.phone.FiveGManagerBase"
        ) ?: return

        val boolType = Boolean::class.javaPrimitiveType!!
        val intType = Int::class.javaPrimitiveType!!
        for (methodName in listOf("setFivegEnabled", "onSetUserFiveGEnabled", "enableFiveGUser")) {
            ReflectHelper.findMethodExactOrR8(fiveGMgrCls, methodName, boolType, intType)?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookSafe(module, "phone_nondata_5g_$methodName", m) { chain ->
                        if (isDisableNonDataSimFiveGActive(config)) {
                            val enabled = chain.args.getOrNull(0) as? Boolean ?: false
                            val slotId = chain.args.getOrNull(1) as? Int ?: -1
                            if (enabled && isNonDataSlot(classLoader, slotId)) {
                                return@hookSafe chain.proceed(arrayOf<Any?>(false, slotId))
                            }
                        }
                        chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        val switchStatusCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.phone.FiveGManagerBase\$SwitchStatus"
        )
        if (switchStatusCls != null) {
            ReflectHelper.findMethodExactOrR8(fiveGMgrCls, "onSetUserFiveGEnabled", switchStatusCls)?.let { m ->
                val enabledField = ReflectHelper.findFieldOrNull(switchStatusCls, "enabled")
                    ?.takeIf { it.type == boolType }
                val slotIdField = ReflectHelper.findFieldOrNull(switchStatusCls, "slotId")
                    ?.takeIf { it.type == intType }
                if (m.returnType == Void.TYPE && enabledField != null && slotIdField != null && hookedMethods.add(m)) {
                    ReflectHelper.hookSafe(module, "phone_nondata_5g_onSetUserFiveGEnabled_status", m) { chain ->
                        if (isDisableNonDataSimFiveGActive(config)) {
                            val status = chain.args.getOrNull(0)
                            if (status != null) {
                                val enabled = enabledField.getBoolean(status)
                                val slotId = slotIdField.getInt(status)
                                if (enabled && isNonDataSlot(classLoader, slotId)) {
                                    enabledField.setBoolean(status, false)
                                }
                            }
                        }
                        chain.proceed()
                    }?.let(handles::add)
                }
            }
        }

        // Re-check non-data SIM 5G after boot initialization events, because SIM cards and
        // default data slot are often not ready yet when PhoneGlobals.onCreate() finishes.
        for ((name, params) in listOf(
            "onInitFiveGData" to emptyArray<Class<*>>(),
            "onDataSlotReady" to arrayOf<Class<*>>(boolType),
            "onSimStateChanged" to arrayOf<Class<*>>(intType, intType)
        )) {
            ReflectHelper.findMethodExactOrR8(fiveGMgrCls, name, *params)?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookAfter(module, "phone_nondata_5g_$name", m) { _, _ ->
                        phoneReady = true
                        if (isDisableNonDataSimFiveGActive(config)) {
                            enforceNonDataSimFiveGOff(module, classLoader)
                        }
                    }?.let(handles::add)
                }
            }
        }

        // When non-data SIM 5G is forced off, keep 5G tied to the "data SIM" role on data-SIM
        // switch instead of swapping fiveg_user_enable and dual_nr_enabled (which would leave both on 4G).
        ReflectHelper.findMethodExactOrR8(fiveGMgrCls, "changeFivegNetwork")?.let { m ->
            if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                ReflectHelper.hookSafe(module, "phone_nondata_5g_changeFivegNetwork", m) { chain ->
                    if (!isDisableNonDataSimFiveGActive(config)) {
                        return@hookSafe chain.proceed()
                    }
                    val manager = chain.thisObject ?: return@hookSafe chain.proceed()
                    val count = resolvePhoneCount(classLoader) ?: return@hookSafe chain.proceed()
                    val dataSlot = resolveDefaultDataSlotId(classLoader) ?: return@hookSafe chain.proceed()
                    if (count <= 1 || dataSlot !in 0 until count) return@hookSafe chain.proceed()
                    val dataEnabled = ReflectHelper.invokeMethod(manager, "isUserFiveGEnabled") as? Boolean
                        ?: return@hookSafe chain.proceed()
                    val setEnabled = ReflectHelper.findMethodExactOrR8(
                        fiveGMgrCls,
                        "setUserFiveGEnabled",
                        boolType,
                        intType
                    ) ?: return@hookSafe chain.proceed()
                    var wroteAny = false
                    try {
                        setEnabled.invoke(manager, dataEnabled, dataSlot)
                        wroteAny = true
                        for (slot in 0 until count) {
                            if (slot == dataSlot) continue
                            if (hasIccCard(classLoader, slot) == false) continue
                            setEnabled.invoke(manager, false, slot)
                        }
                        null
                    } catch (t: Throwable) {
                        HookLogger.warn(module, "${id}_nondata_5g_change_failed", "reason=${t.javaClass.simpleName}", t)
                        if (wroteAny) null else chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    private fun isNonDataSlot(classLoader: ClassLoader, slotId: Int): Boolean {
        val count = resolvePhoneCount(classLoader) ?: return false
        if (count <= 1 || slotId !in 0 until count) return false
        val dataSlot = resolveDefaultDataSlotId(classLoader) ?: return false
        if (dataSlot !in 0 until count || slotId == dataSlot) return false
        return hasIccCard(classLoader, slotId) != false
    }

    private fun hasIccCard(classLoader: ClassLoader, slotId: Int): Boolean? {
        val tmExCls = ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.TelephonyManagerEx") ?: return null
        val tmEx = ReflectHelper.invokeStaticMethod(tmExCls, "getDefault") ?: return null
        return ReflectHelper.invokeMethod(tmEx, "hasIccCard", slotId) as? Boolean
    }

    private fun resolvePhoneCount(classLoader: ClassLoader): Int? {
        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.MiuiPhoneUtils")?.let { cls ->
            (ReflectHelper.getStaticFieldValue<Int>(cls, "PHONE_COUNT"))?.let { return it }
        }
        val tmCls = ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.TelephonyManager") ?: return null
        val tm = ReflectHelper.invokeStaticMethod(tmCls, "getDefault") ?: return null
        return ReflectHelper.invokeMethod(tm, "getPhoneCount") as? Int
    }

    private fun resolveDefaultDataSlotId(classLoader: ClassLoader): Int? {
        val cls = ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.DefaultSimManager") ?: return null
        return ReflectHelper.invokeStaticMethod(cls, "getDefaultDataSlotId") as? Int
    }

    /** False where only the data SIM can have 5G. `enableFiveGUser` does not ask, and would allow it on the other one as well. */
    private fun isDualNrSupported(classLoader: ClassLoader): Boolean {
        val tmCls = ReflectHelper.loadClassOrNull(classLoader, "miui.telephony.TelephonyManager") ?: return false
        val tm = ReflectHelper.invokeStaticMethod(tmCls, "getDefault") ?: return false
        return ReflectHelper.invokeMethod(tm, "isDualNrSupported") == true
    }

    private fun slotAllowsNr(classLoader: ClassLoader, slotId: Int): Boolean {
        val factoryCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.internal.telephony.PhoneFactory"
        ) ?: return false
        val phone = ReflectHelper.invokeStaticMethod(factoryCls, "getPhone", slotId) ?: return false
        val allowed = ReflectHelper.invokeMethod(
            phone,
            "getAllowedNetworkTypes",
            ALLOWED_NETWORK_TYPES_REASON_USER
        ) as? Long ?: return false
        return (allowed and NETWORK_TYPE_BITMASK_NR) != 0L
    }

    private fun enforceNonDataSimFiveGOff(module: XposedModule, classLoader: ClassLoader) {
        updateActiveNonDataSlotsFiveG(module, classLoader) { _, _, _ -> false }
    }

    private fun syncNonDataSimFiveGToDataSlot(module: XposedModule, classLoader: ClassLoader) {
        updateActiveNonDataSlotsFiveG(module, classLoader) { manager, isEnabled, dataSlot ->
            isEnabled.invoke(manager, dataSlot) as? Boolean
        }
    }

    private fun updateActiveNonDataSlotsFiveG(
        module: XposedModule,
        classLoader: ClassLoader,
        targetProvider: (manager: Any, isEnabled: Method, dataSlot: Int) -> Boolean?
    ) {
        runCatching {
            val fiveGMgrCls = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.phone.FiveGManagerBase"
            ) ?: return
            if (ReflectHelper.invokeStaticMethod(fiveGMgrCls, "isFiveGCapable") != true) return
            val count = resolvePhoneCount(classLoader) ?: return
            if (count <= 1) return
            val dataSlot = resolveDefaultDataSlotId(classLoader) ?: return
            if (dataSlot !in 0 until count) return
            val manager = ReflectHelper.invokeStaticMethod(fiveGMgrCls, "getInstance") ?: return
            val isEnabled = ReflectHelper.findMethodExactOrR8(
                fiveGMgrCls,
                "isUserFiveGEnabled",
                Int::class.javaPrimitiveType!!
            ) ?: return
            val setEnabled = ReflectHelper.findMethodExactOrR8(
                fiveGMgrCls,
                "setUserFiveGEnabled",
                Boolean::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            ) ?: return
            val target = targetProvider(manager, isEnabled, dataSlot) ?: return
            if (target && !isDualNrSupported(classLoader)) return
            for (slot in 0 until count) {
                if (slot == dataSlot) continue
                if (hasIccCard(classLoader, slot) == false) continue
                val currentlyEnabled = isEnabled.invoke(manager, slot) as? Boolean ?: continue
                // dual_nr_enabled can already be 0 while the slot's allowed network bitmask still
                // retains NR after a rapid data-SIM switch; check the real bitmask too.
                val staleNr = !target && slotAllowsNr(classLoader, slot)
                if (currentlyEnabled != target || staleNr) {
                    setEnabled.invoke(manager, target, slot)
                }
            }
        }.onFailure { t ->
            HookLogger.warn(module, "${id}_nondata_5g_enforce_failed", "reason=${t.javaClass.simpleName}", t)
        }
    }

    private fun syncDynamicRuntimeState(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        // 1. Sync TelephonyCloudController.CLOUD_VOICE_LINK_FEATURE_DISABLED with restoration
        val smartDualSimActive = isSmartDualSimAndWlanActive(config)
        if (smartDualSimActive || savedVoiceLinkCloudDisabled != null) {
            ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.phone.CloudController.TelephonyCloudController"
            )?.let { cloudCtrlCls ->
                if (smartDualSimActive) {
                    if (savedVoiceLinkCloudDisabled == null) {
                        savedVoiceLinkCloudDisabled = ReflectHelper.getStaticFieldValue<Boolean>(
                            cloudCtrlCls,
                            "CLOUD_VOICE_LINK_FEATURE_DISABLED"
                        )
                    }
                    ReflectHelper.setStaticFieldValue(
                        cloudCtrlCls,
                        "CLOUD_VOICE_LINK_FEATURE_DISABLED",
                        false
                    )
                } else {
                    savedVoiceLinkCloudDisabled?.let { orig ->
                        ReflectHelper.setStaticFieldValue(
                            cloudCtrlCls,
                            "CLOUD_VOICE_LINK_FEATURE_DISABLED",
                            orig
                        )
                        savedVoiceLinkCloudDisabled = null
                    }
                }
            }
        }

        // 2. Seed vice_slot_volte_data_enabled once per false -> true transition
        if (isViceVolteDataActive(config)) {
            val appCtx = resolvePhoneContext(classLoader)
            if (appCtx != null) {
                ensureViceVolteDataEnabledOnce(module, classLoader, appCtx)
            }
        } else {
            viceVolteDataSeeded = false
        }

        // 3. Enforce non-data SIM 5G off when enabled, and restore it to match the data SIM when
        // turned off live (only after PhoneGlobals.onCreate completes; calling FiveGManagerBase.<clinit>
        // during onPackageReady poisons TelephonyManager$Holder).
        val disableNonDataNow = isDisableNonDataSimFiveGActive(config)
        val wasDisableNonData = lastDisableNonDataSimFiveG
        lastDisableNonDataSimFiveG = disableNonDataNow
        if (phoneReady && disableNonDataNow != wasDisableNonData) {
            if (disableNonDataNow) {
                enforceNonDataSimFiveGOff(module, classLoader)
            } else if (config.moduleEnabled) {
                syncNonDataSimFiveGToDataSlot(module, classLoader)
            }
        }
    }

    private fun ensureViceVolteDataEnabledOnce(
        module: XposedModule,
        classLoader: ClassLoader,
        context: Context
    ) {
        if (viceVolteDataSeeded) return
        runCatching {
            val key = ReflectHelper.loadClassOrNull(
                classLoader,
                "com.android.phone.settings.MobileNetworkSettings"
            )?.let { ReflectHelper.getStaticFieldValue<String>(it, "VICE_SLOT_VOLTE_DATA_ENABLED") }
                ?.takeIf { it.isNotBlank() }
                ?: "vice_slot_volte_data_enabled"

            Settings.Global.putInt(context.contentResolver, key, 1)
            viceVolteDataSeeded = true
        }.onFailure { t ->
            HookLogger.codedWarn(
                module = module,
                code = "LSM-PHONE-001",
                event = "seed_vice_volte_data_failed",
                target = "Settings.Global",
                reason = t.javaClass.simpleName,
                recover = "ignore"
            )
        }
    }

    private fun resolvePhoneContext(classLoader: ClassLoader): Context? {
        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.PhoneGlobals")?.let { cls ->
            (ReflectHelper.invokeStaticMethod(cls, "getInstance") as? Context)?.let { return it }
        }
        return ReflectHelper.currentApplication()
    }

    private inline fun hookBooleanOnce(
        module: XposedModule,
        handles: MutableList<XposedInterface.HookHandle>,
        hookedMethods: MutableSet<Method>,
        hookId: String,
        method: Method,
        crossinline overrideProvider: () -> Boolean?
    ) {
        if (method.returnType != Boolean::class.javaPrimitiveType) return
        if (!hookedMethods.add(method)) return
        ReflectHelper.hookSafe(module, hookId, method) { chain ->
            overrideProvider() ?: chain.proceed()
        }?.let(handles::add)
    }

    companion object {
        // -1 = N5/N8, 1 = N28, 2 = BWP, 3 = N1 in MiuiPhoneUtils.isModemFeatureSupported(int)
        private val UNLOCKED_MODEM_FEATURE_TYPES = setOf(-1, 1, 2, 3)
        private const val ALLOWED_NETWORK_TYPES_REASON_USER = 0
        private const val NETWORK_TYPE_BITMASK_NR = 1L shl 19
    }
}
