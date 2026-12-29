package com.eggfine.hypergo.hook.rules.framework

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * Pure HyperOS 4 / Android 17 (`OS4.0.6.0.XBLCNXM`, SDK 37) companion Settings UI strategy
 * for `com.android.settings` — ZERO DexKit.
 *
 * Bytecode-verified against `_refs/com.android.settings.apk`:
 * - `com.android.settings.development.AdbWirelessDebuggingFragment.isWifiConnected(Context)`:
 *   returns `true` when `fw_adb_wifi_keep_alive` is active so:
 *   1) opening Wireless Debugging while Wi-Fi is off still shows the real `adb_wifi_enabled` ON state
 *      instead of forcing the switch unchecked (`isWirelessDebugEnabled()`);
 *   2) toggling ON while Wi-Fi is off writes `adb_wifi_enabled = 1` instead of returning `false`,
 *      while toggling OFF always writes `0` cleanly.
 * - `com.android.settings.development.AdbWirelessDebuggingPreferenceController.isWifiConnected(Context)`:
 *   relaxes `TRANSPORT_WIFI + NET_CAPABILITY_INTERNET` to `TRANSPORT_WIFI || TRANSPORT_ETHERNET`
 *   so LAN-only Wi-Fi displays the active `IP:Port` cleanly in `AdbIpAddressPreferenceController`.
 */
class SettingsWirelessAdbHookStrategy : HookStrategy {
    override val id: String = "settings_wireless_adb_keep_alive"
    override val targetPackage: String = "com.android.settings"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. AdbWirelessDebuggingFragment.isWifiConnected(Context) -> allow ON state & toggle while Wi-Fi is off
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.development.AdbWirelessDebuggingFragment"
        )?.let { fragCls ->
            ReflectHelper.findMethodExactOrR8(fragCls, "isWifiConnected", Context::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_frag_is_wifi_connected", m) { chain ->
                    if (!config.keepsWirelessAdb) {
                        return@hookSafe chain.proceed()
                    }
                    true
                }?.let { handles.add(it) }
            }
        }

        // 2. AdbWirelessDebuggingPreferenceController.isWifiConnected(Context) -> allow LAN-only Wi-Fi
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.settings.development.AdbWirelessDebuggingPreferenceController"
        )?.let { ctrlCls ->
            ReflectHelper.findMethodExactOrR8(ctrlCls, "isWifiConnected", Context::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ctrl_is_wifi_connected", m) { chain ->
                    if (!config.keepsWirelessAdb) {
                        return@hookSafe chain.proceed()
                    }
                    val ctx = chain.args.getOrNull(0) as? Context ?: return@hookSafe chain.proceed()
                    val cm = ctx.getSystemService(ConnectivityManager::class.java)
                        ?: return@hookSafe chain.proceed()
                    @Suppress("DEPRECATION")
                    cm.allNetworks.any { net ->
                        val caps = cm.getNetworkCapabilities(net)
                        caps != null && (
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                            )
                    }
                }?.let { handles.add(it) }
            }
        }

        return handles
    }
}
