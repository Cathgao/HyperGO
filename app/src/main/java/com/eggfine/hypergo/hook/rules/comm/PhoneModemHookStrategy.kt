package com.eggfine.hypergo.hook.rules.comm

import android.app.Application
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
 */
class PhoneModemHookStrategy : HookStrategy {
    override val id: String = "phone_modem_unlock"
    override val targetPackage: String = "com.android.phone"
    override val matchAllSubProcesses: Boolean = true

    @Volatile
    private var savedVoiceLinkCloudDisabled: Boolean? = null

    @Volatile
    private var viceVolteDataSeeded: Boolean = false

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.isPhoneActive()

    private fun isNetworkMenusActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneUnlockNetworkMenus

    private fun isSmartDualSimAndWlanActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneUnlockSmartDualSimAndWlan

    private fun isViceVolteDataActive(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.commModem.phoneDualSimVolteDataSwitch

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val hookedMethods = HashSet<Method>()

        installNetworkAndModemHooks(module, classLoader, config, handles, hookedMethods)
        installSmartDualSimAndWlanHooks(module, classLoader, config, handles, hookedMethods)
        installViceSlotVolteDataHooks(module, classLoader, config, handles, hookedMethods)

        syncDynamicRuntimeState(module, classLoader, config)
        config.addOnSystemChangeListener {
            syncDynamicRuntimeState(module, classLoader, config)
        }

        return handles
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

        // Also seed after PhoneGlobals.onCreate if Application was not yet created during early install()
        ReflectHelper.loadClassOrNull(classLoader, "com.android.phone.PhoneGlobals")?.let { phoneGlobalsCls ->
            ReflectHelper.findMethodExactOrR8(phoneGlobalsCls, "onCreate")?.let { m ->
                if (m.returnType == Void.TYPE && hookedMethods.add(m)) {
                    ReflectHelper.hookAfter(module, "phone_globals_on_create_seed", m) { chain, _ ->
                        if (isViceVolteDataActive(config)) {
                            val ctx = chain.thisObject as? Context
                            if (ctx != null) {
                                ensureViceVolteDataEnabledOnce(module, classLoader, ctx)
                            }
                        }
                    }?.let(handles::add)
                }
            }
        }
    }

    private fun syncDynamicRuntimeState(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ) {
        // 1. Sync TelephonyCloudController.CLOUD_VOICE_LINK_FEATURE_DISABLED with restoration
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.phone.CloudController.TelephonyCloudController"
        )?.let { cloudCtrlCls ->
            if (isSmartDualSimAndWlanActive(config)) {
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

        // 2. Seed vice_slot_volte_data_enabled once per false -> true transition
        if (isViceVolteDataActive(config)) {
            val appCtx = resolvePhoneContext(classLoader)
            if (appCtx != null) {
                ensureViceVolteDataEnabledOnce(module, classLoader, appCtx)
            }
        } else {
            viceVolteDataSeeded = false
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
        ReflectHelper.loadClassOrNull(classLoader, "android.app.ActivityThread")?.let { cls ->
            (ReflectHelper.invokeStaticMethod(cls, "currentApplication") as? Application)?.let { return it }
        }
        return null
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
    }
}
