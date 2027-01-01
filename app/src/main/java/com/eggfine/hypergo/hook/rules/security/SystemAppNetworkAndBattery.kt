package com.eggfine.hypergo.hook.rules.security

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/** `unlockSystemAppNetworkAndBattery`: system apps get the network and battery settings that other apps have. */
internal fun HookStrategy.installSystemAppNetAndPowerHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 1. Network Assistant ShowAppDetailFragment: allow Wi-Fi & background network toggles on system apps
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.networkassistant.ui.fragment.ShowAppDetailFragment"
    )?.let { fragCls ->
        val appInfoField = ReflectHelper.findFieldOrNull(fragCls, "mAppInfo")
        ReflectHelper.findMethodExactOrR8(fragCls, "initFirewallData")?.let { initMethod ->
            ReflectHelper.hookSafe(module, "${id}_net_sysapp_firewall_ui", initMethod) { chain ->
                if (!config.moduleEnabled || !config.system.security.unlockSystemAppNetworkAndBattery) {
                    return@hookSafe chain.proceed()
                }
                val frag = chain.thisObject
                val appInfo = runCatching { appInfoField?.get(frag) }.getOrNull()
                val origSys = ReflectHelper.getFieldValue<Boolean>(appInfo, "isSystemApp")
                if (appInfo != null && origSys == true) {
                    ReflectHelper.setFieldValue(appInfo, "isSystemApp", false)
                    try {
                        return@hookSafe chain.proceed()
                    } finally {
                        ReflectHelper.setFieldValue(appInfo, "isSystemApp", true)
                    }
                }
                chain.proceed()
            }?.let(handles::add)
        }
    }

    // 2. FirewallService: preserve user-configured Wi-Fi rules for system apps across reloads
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.networkassistant.service.FirewallService"
    )?.let { fwCls ->
        for (m in ReflectHelper.findAllMethodsByNameOrR8(fwCls, "setSystemAppWifiRuleAllow")) {
            if (m.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_net_keep_sysapp_wifi_rule", m) { chain ->
                    if (config.moduleEnabled && config.system.security.unlockSystemAppNetworkAndBattery) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    // 3. ApplicationsDetailsFragment: expose per-app Battery Saver strategy row for system apps
    SecurityCenterTargets.showBatteryRow.find(classLoader)?.let { rowMethod ->
        ReflectHelper.hookSafe(module, "${id}_sysapp_battery_pref_row", rowMethod) { chain ->
            if (config.moduleEnabled && config.system.security.unlockSystemAppNetworkAndBattery) {
                chain.proceed(arrayOf(true))
            } else {
                chain.proceed()
            }
        }?.let(handles::add)
    }

    // 4. AppManageUtils: provide non-system ApplicationInfo copy only to battery-saver management UI
    ReflectHelper.loadClassOrNull(classLoader, "com.miui.appmanager.AppManageUtils")?.let { utilsCls ->
        utilsCls.declaredMethods.firstOrNull { m ->
            Modifier.isStatic(m.modifiers) &&
                m.returnType == ApplicationInfo::class.java &&
                m.parameterCount == 5 &&
                m.parameterTypes[1] == PackageManager::class.java &&
                m.parameterTypes[2] == String::class.java &&
                m.parameterTypes[3] == Int::class.javaPrimitiveType &&
                m.parameterTypes[4] == Int::class.javaPrimitiveType
        }?.apply { isAccessible = true }?.let { getAppInfoMethod ->
            ReflectHelper.hookSafe(module, "${id}_sysapp_power_mgmt_info", getAppInfoMethod) { chain ->
                val orig = chain.proceed() as? ApplicationInfo ?: return@hookSafe null
                if (!config.moduleEnabled || !config.system.security.unlockSystemAppNetworkAndBattery) {
                    return@hookSafe orig
                }
                if ((orig.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                    return@hookSafe orig
                }
                val calledFromPowerMgmt = Thread.currentThread().stackTrace.any { frame ->
                    val cn = frame.className
                    cn.startsWith("com.miui.applicationmanagement.") ||
                        cn.startsWith("com.miui.powercenter.")
                }
                if (calledFromPowerMgmt) {
                    ApplicationInfo(orig).apply {
                        flags = flags and ApplicationInfo.FLAG_SYSTEM.inv()
                    }
                } else {
                    orig
                }
            }?.let(handles::add)
        }
    }
}
