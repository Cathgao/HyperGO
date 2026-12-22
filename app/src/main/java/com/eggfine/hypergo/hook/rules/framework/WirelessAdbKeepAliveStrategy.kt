package com.eggfine.hypergo.hook.rules.framework

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.StaticIpConfiguration
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcel
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Shared preference keys for Wireless ADB Keep-Alive and fixed TCP port settings
 * (pure HyperOS 4 / Android 17).
 * Mirrors the exact keys declared in `SystemPrefKeys` / `FrameworkCoreConfig`.
 */
object WirelessAdbPrefKeys {
    const val FW_ADB_WIFI_KEEP_ALIVE = "fw_adb_wifi_keep_alive"
    const val FW_ADB_WIFI_AUTO_START_ON_BOOT = "fw_adb_wifi_auto_start_on_boot"
    const val FW_ADB_FIXED_TCP_PORT_ENABLED = "fw_adb_fixed_tcp_port_enabled"
    const val FW_ADB_FIXED_TCP_PORT = "fw_adb_fixed_tcp_port"
    const val DEFAULT_FIXED_TCP_PORT = 5555
}

/**
 * Shared Binder IPC wire contract between `system_server` (`WirelessAdbKeepAliveStrategy`)
 * and HyperGO app (`WirelessAdbManager`) for zero-root atomic Wi-Fi static IP management.
 */
object WirelessAdbBridgeContract {
    const val HOST_SERVICE_NAME = "window"
    const val TX_CODE_WIFI_STATIC_IP = 0x00484757 // "HGW" (4736855), strictly within 0x00000001..0x00FFFFFF
    const val INTERFACE_TOKEN = "com.eggfine.hypergo.wifi.staticip.v1"
    const val PROTOCOL_VERSION = 1

    const val OP_QUERY_CURRENT_WIFI = 1
    const val OP_APPLY_STATIC_IP = 2
    const val OP_RESTORE_DHCP = 3

    const val PROP_PERSIST_ADB_TCP_PORT = "persist.adb.tcp.port"
    const val PROP_SERVICE_ADB_TCP_PORT = "service.adb.tcp.port"
    const val PROP_SERVICE_ADB_TLS_PORT = "service.adb.tls.port"

    const val VALID_TCP_PORT_MIN = 1024
    const val VALID_TCP_PORT_MAX = 65535
    const val SELF_PACKAGE = "com.eggfine.hypergo"
}

/**
 * Outcome of an action, sent as [code] so the app can show it in its own language.
 * Codes are part of the wire format: never renumber or reuse one.
 */
enum class WirelessAdbBridgeResult(val code: Int, val success: Boolean = false) {
    UNKNOWN_OP(1),
    INTERNAL_ERROR(2),
    WIFI_SERVICE_UNAVAILABLE(3),
    WIFI_NOT_CONNECTED(4),
    NO_GATEWAY(5),
    NO_SAVED_CONFIG(6),
    STATIC_APPLIED_DEVICE_MAC(7, success = true),
    STATIC_APPLIED(8, success = true),
    DHCP_RESTORED(9, success = true),
    SAVE_TIMEOUT(10),
    SAVE_IN_PROGRESS(11),
    SAVE_BUSY(12),
    SAVE_INVALID_ARGS(13),
    SAVE_NOT_AUTHORIZED(14),
    SAVE_FAILED(15),
    IP_INVALID(16),
    IP_RESERVED(17),
    GATEWAY_INVALID(18),
    IP_IS_GATEWAY(19),
    PREFIX_INVALID(20),
    SUBNET_MISMATCH(21),
    IP_NOT_HOST(22)
}

private object WirelessAdbConfigReader {
    fun isKeepAliveEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val prefs = ReflectHelper.getFieldValue<SharedPreferences>(config, "prefs")
        if (prefs != null) {
            return runCatching {
                prefs.getBoolean(WirelessAdbPrefKeys.FW_ADB_WIFI_KEEP_ALIVE, false)
            }.getOrDefault(false)
        }
        return ReflectHelper.getFieldValue<Boolean>(config.system.framework, "adbWifiKeepAlive") == true
    }

    fun isAutoStartOnBootEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val prefs = ReflectHelper.getFieldValue<SharedPreferences>(config, "prefs")
        if (prefs != null) {
            return runCatching {
                prefs.getBoolean(WirelessAdbPrefKeys.FW_ADB_WIFI_AUTO_START_ON_BOOT, false)
            }.getOrDefault(false)
        }
        return ReflectHelper.getFieldValue<Boolean>(config.system.framework, "adbWifiAutoStartOnBoot") == true
    }
}

/**
 * Pure HyperOS 4 / Android 17 (`OS4.0.6.0.XBLCNXM`, SDK 37) Wireless Debugging Keep-Alive strategy
 * in `system_server` (`services.jar` + `/apex/com.android.wifi/javalib/service-wifi.jar`) — ZERO DexKit.
 *
 * Bytecode-verified against real device `/system/framework/services.jar` and
 * `/apex/com.android.wifi/javalib/service-wifi.jar`:
 * - Android 17 enables `com.android.server.adb.Flags.allowAdbWifiReconnect() == true` and
 *   `com.android.adbdauth.flags.Flags.useTlsLifecycle() == true`.
 * - `com.android.server.adb.AdbWifiNetworkMonitor`:
 *   - `register()`: relaxes `NetworkRequest` from `TRANSPORT_WIFI + NET_CAPABILITY_INTERNET` to
 *     `TRANSPORT_WIFI` only so LAN-only Wi-Fi / captive portal / screen-off Doze validation drops
 *     do not trigger `onLost` -> `MSG_STOP_TLS_SERVICE (33)`.
 *   - `onCapabilitiesChanged(Network, NetworkCapabilities)`: avoids stopping TLS when transient
 *     `TransportInfo` is null while `TRANSPORT_WIFI` remains active.
 *   - `onLost(Network)`: avoids stopping TLS when another active Wi-Fi network remains (roaming /
 *     band handoff), while clearing `mLastSSID` so reconnect always re-arms TLS.
 *   - `processWifiConnection(WifiInfo)`: prevents transient `networkId == -1` / `<unknown ssid>`
 *     from killing TLS and clears stale `mLastSSID` whenever `mAdbWifiEnabled && port <= 0` so
 *     reconnect never stalls silently on "Received the same Wi-Fi SSID. Ignoring."
 * - `com.android.server.adb.AdbBroadcastReceiver.disableWifi(String)`: blocks legacy broadcast
 *   auto-disable (`Settings.Global.adb_wifi_enabled = 0`) when keep-alive is active.
 * - `com.android.server.adb.AdbDebuggingManager$AdbDebuggingHandler`:
 *   - `handleMessage(Message)`: ensures `adbd` daemon is started (`AdbService.startAdbd()`) before
 *     `MSG_ADBDWIFI_ENABLE (11)` and `MSG_START_TLS_SERVICE (32)`, holds a low-latency `WifiLock`
 *     only while a PC session is connected (idle Wireless Debugging keeps stock Wi-Fi power save),
 *     schedules bounded reconnect retries
 *     if `WifiInfo` lags, holds an on-demand `PowerManager.PARTIAL_WAKE_LOCK` ONLY while an active
 *     PC wireless session exists (`mWifiConnectedKeys` non-empty via `case 22`/`case 23`, zero idle
 *     drain when no PC is connected; release is debounced by `SESSION_IDLE_GRACE_MS` so a brief adb
 *     reconnect does not flap the locks), and releases all locks cleanly on manual disable (`case 12`).
 *   - `verifyWifiNetwork(String, String)`: auto-trusts Wi-Fi networks when keep-alive is active so
 *     roaming / switching APs while screen is locked never stalls on an unclickable auth dialog
 *     (computer RSA/TLS pairing authentication in `adbd` remains strictly enforced).
 *   - `getCurrentWifiApInfo()`: falls back to a synthetic `AdbConnectionInfo` if `WifiManager`
 *     lags while `ConnectivityManager` already reports an active Wi-Fi / Ethernet network.
 * - `com.android.server.adb.AdbKeyStore.getAllowedConnectionTime()`: returns `0L` (Android native
 *   never-expire sentinel) to disable 7-day authorization eviction.
 * - `com.android.server.adb.AdbService`:
 *   - `systemReady()`: when `fw_adb_wifi_auto_start_on_boot` is enabled, pre-arms
 *     `mIsAdbWifiEnabled`, `persist.adb.tls_server.enable = "1"`, and `adb_wifi_enabled = 1`.
 *   - `bootCompleted()`: calls `startAdbd()` when `mIsAdbWifiEnabled` is true (fixing stock boot
 *     gap where `bootCompleted` never starts `adbd` when USB debugging is off), lazily attaches
 *     APEX `service-wifi.jar` `WifiNative` hooks, and schedules post-boot TLS readiness checks.
 * - `com.android.server.wifi.WifiNative` (loaded lazily via `ServiceManager.getService("wifi")`
 *   APEX ClassLoader):
 *   - `setSuspendOptimizations(String, boolean)`: suppresses screen-off HAL packet filter and
 *     supplicant suspend mode (`true -> false`) only while keep-alive is on and a PC session is
 *     connected, restoring stock behavior when the session ends or keep-alive is turned off.
 *   - `setDtimMultiplier(String, int)`: clamps screen-off DTIM multiplier (e.g. `9 -> 1`) while
 *     keep-alive is on and a PC session is connected, restoring the stock DTIM multiplier afterwards.
 *
 * Manual OFF guarantee: `AdbService.setAdbEnabledDoNotCallDirectly(false, 1)` and
 * `MSG_ADBDWIFI_DISABLE (12)` are never blocked, so turning Wireless Debugging off from Settings
 * or Quick Settings always disables it cleanly, releases both `WifiLock` and session `WakeLock`,
 * and restores stock Wi-Fi suspend / DTIM power saving.
 */
class WirelessAdbKeepAliveStrategy : HookStrategy {
    override val id: String = "fw_wireless_adb_keep_alive"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    @Volatile
    private var adbServiceRef: WeakReference<Any>? = null

    @Volatile
    private var debuggingMgrRef: WeakReference<Any>? = null

    @Volatile
    private var handlerRef: WeakReference<Handler>? = null

    @Volatile
    private var networkMonitorRef: WeakReference<Any>? = null

    @Volatile
    private var systemContextRef: WeakReference<Context>? = null

    private val wifiLockGuard = Any()

    @Volatile
    private var wifiLock: WifiManager.WifiLock? = null

    private val sessionWakeLockGuard = Any()

    @Volatile
    private var sessionWakeLock: PowerManager.WakeLock? = null

    private val wifiNativeHooked = AtomicBoolean(false)

    @Volatile
    private var lastWifiNativeRef: WeakReference<Any>? = null

    @Volatile
    private var lastWifiIfaceName: String? = null

    @Volatile
    private var lastStockSuspendOpt: Boolean = false

    @Volatile
    private var lastStockDtimMultiplier: Int = 1

    private val suppressedSuspendOpt = AtomicBoolean(false)
    private val clampedDtim = AtomicBoolean(false)
    private val internalWifiNativeCall = ThreadLocal<Boolean>()

    private val retryGeneration = AtomicInteger(0)
    private val lastKeepAliveState = AtomicBoolean(false)

    /** Bumped on every session start / idle request so a stale delayed idle release is dropped. */
    private val sessionIdleGeneration = AtomicInteger(0)

    override fun isEnabled(config: HookConfigStore): Boolean = true

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        lastKeepAliveState.set(WirelessAdbConfigReader.isKeepAliveEnabled(config))

        installAdbServiceHooks(module, classLoader, config, handles)
        installDebuggingHandlerHooks(module, classLoader, config, handles)
        installNetworkMonitorHooks(module, classLoader, config, handles)
        installBroadcastReceiverHooks(module, classLoader, config, handles)
        installKeyStoreHooks(module, classLoader, config, handles)
        installWifiStaticIpBridgeHook(module, classLoader, handles)

        config.addOnSystemChangeListener {
            onConfigChanged(module, config)
        }

        return handles
    }

    private fun installAdbServiceHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val adbServiceCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbService",
            module
        ) ?: return

        ReflectHelper.findConstructors(adbServiceCls).forEachIndexed { idx, ctor ->
            ReflectHelper.hookAfter(module, "${id}_adb_service_ctor_$idx", ctor) { chain, _ ->
                val self = chain.thisObject ?: return@hookAfter
                adbServiceRef = WeakReference(self)
                ReflectHelper.getFieldValue<Context>(self, "mContext")?.let {
                    systemContextRef = WeakReference(it)
                }
                ReflectHelper.getFieldValue<Any>(self, "mDebuggingManager")?.let { dm ->
                    debuggingMgrRef = WeakReference(dm)
                    ReflectHelper.getFieldValue<Handler>(dm, "mHandler")?.let { h ->
                        handlerRef = WeakReference(h)
                        ReflectHelper.getFieldValue<Any>(h, "mAdbNetworkMonitor")?.let { nm ->
                            networkMonitorRef = WeakReference(nm)
                        }
                    }
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(adbServiceCls, "systemReady")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_adb_service_system_ready", m) { chain, _ ->
                val self = chain.thisObject ?: return@hookAfter
                adbServiceRef = WeakReference(self)
                ensureWifiNativeHooksInstalled(module, config)

                val keepAlive = WirelessAdbConfigReader.isKeepAliveEnabled(config)
                val autoBoot = WirelessAdbConfigReader.isAutoStartOnBootEnabled(config)
                val fixedTcpPort = getActiveFixedTcpPort()

                if (autoBoot) {
                    val alreadyEnabled = ReflectHelper.getFieldValue<Boolean>(self, "mIsAdbWifiEnabled") == true
                    if (!alreadyEnabled) {
                        ReflectHelper.setFieldValue(self, "mIsAdbWifiEnabled", true)
                        ReflectHelper.invokeStaticMethod(adbServiceCls, "enableADBdWifi")
                        val cr = ReflectHelper.getFieldValue<ContentResolver>(self, "mContentResolver")
                        if (cr != null) {
                            runCatching { Settings.Global.putInt(cr, SETTING_ADB_WIFI_ENABLED, 1) }
                        }
                        HookLogger.info(module, "adb_wifi_keep_alive", "event=boot_auto_arm_system_ready")
                    }
                }

                if (keepAlive && fixedTcpPort > 0) {
                    ensureAdbdRunning(self)
                    if (hasActiveWirelessSession()) {
                        onWirelessSessionActive(module, config, reason = "system_ready")
                    }
                    HookLogger.info(
                        module,
                        "adb_wifi_keep_alive",
                        "event=system_ready_fixed_tcp_armed port=$fixedTcpPort"
                    )
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(adbServiceCls, "bootCompleted")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_adb_service_boot_completed", m) { chain, _ ->
                val self = chain.thisObject ?: return@hookAfter
                adbServiceRef = WeakReference(self)
                ensureWifiNativeHooksInstalled(module, config)
                val keepAlive = WirelessAdbConfigReader.isKeepAliveEnabled(config)
                val autoBoot = WirelessAdbConfigReader.isAutoStartOnBootEnabled(config)
                if (!keepAlive && !autoBoot) {
                    return@hookAfter
                }
                val wifiEnabled = ReflectHelper.getFieldValue<Boolean>(self, "mIsAdbWifiEnabled") == true
                val fixedTcpPort = getActiveFixedTcpPort()
                if (wifiEnabled) {
                    // Stock bootCompleted() sends MSG_ADBDWIFI_ENABLE without starting adbd when USB ADB is off
                    ensureAdbdRunning(self)
                    scheduleTlsStartRetries(module, config, reason = "boot_completed")
                    HookLogger.info(
                        module,
                        "adb_wifi_keep_alive",
                        "event=boot_completed_rearm fixedTcpPort=$fixedTcpPort"
                    )
                } else if (keepAlive && fixedTcpPort > 0) {
                    ensureAdbdRunning(self)
                    HookLogger.info(
                        module,
                        "adb_wifi_keep_alive",
                        "event=boot_completed_fixed_tcp_rearm port=$fixedTcpPort"
                    )
                }
                if (keepAlive && hasActiveWirelessSession()) {
                    onWirelessSessionActive(module, config, reason = "boot_active_session")
                }
            }?.let { handles.add(it) }
        }
    }

    private fun installDebuggingHandlerHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val handlerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbDebuggingManager\$AdbDebuggingHandler",
            module
        ) ?: return
        val connInfoCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbConnectionInfo"
        )

        // 1. AdbDebuggingHandler.handleMessage(Message)
        ReflectHelper.findMethodExactOrR8(handlerCls, "handleMessage", Message::class.java)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_handler_handle_msg", m) { chain ->
                val handlerObj = chain.thisObject as? Handler
                val msg = chain.args.getOrNull(0) as? Message
                if (handlerObj != null) {
                    handlerRef = WeakReference(handlerObj)
                    ReflectHelper.getFieldValue<Any>(handlerObj, "this\$0")?.let { dm ->
                        debuggingMgrRef = WeakReference(dm)
                    }
                    ReflectHelper.getFieldValue<Any>(handlerObj, "mAdbNetworkMonitor")?.let { nm ->
                        networkMonitorRef = WeakReference(nm)
                    }
                }

                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config) || msg == null) {
                    return@hookSafe chain.proceed()
                }

                when (msg.what) {
                    MSG_ADB_ALLOW, MSG_ADB_CONNECTED_KEY -> {
                        ensureWifiNativeHooksInstalled(module, config)
                        val res = chain.proceed()
                        if (isFixedTcpPortConfigured() && hasActiveClassicConnectedClient()) {
                            onWirelessSessionActive(module, config, reason = "classic_tcp_connected")
                        }
                        res
                    }
                    MSG_ADB_DISCONNECT, MSG_ADB_CLEAR -> {
                        val res = chain.proceed()
                        if (!hasActiveWirelessSession()) {
                            scheduleWirelessSessionIdle(module, reason = "msg_${msg.what}")
                        }
                        res
                    }
                    MSG_ADBDWIFI_ENABLE, MSG_START_TLS_SERVICE -> {
                        ensureWifiNativeHooksInstalled(module, config)
                        ensureAdbdRunning(adbServiceRef?.get())
                        val res = chain.proceed()
                        if (isAnyWirelessAdbActive()) {
                            if (hasActiveWirelessSession()) {
                                onWirelessSessionActive(module, config, reason = "msg_${msg.what}")
                            }
                            if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0 && hasAnyWifiTransport(systemContextRef?.get())) {
                                scheduleTlsStartRetries(module, config, reason = "msg_${msg.what}")
                            }
                        }
                        res
                    }
                    MSG_ADBDWIFI_DISABLE -> {
                        // Never block manual disable; cleanly cancel retries, release unused locks & restore Wi-Fi power save
                        retryGeneration.incrementAndGet()
                        val res = chain.proceed()
                        if (!hasActiveWirelessSession() || !isAnyWirelessAdbActive()) {
                            // Manual disable releases at once, without the idle grace period.
                            releaseWirelessSessionResources(module, reason = "manual_disable")
                        }
                        HookLogger.info(
                            module,
                            "adb_wifi_keep_alive",
                            "event=manual_disable_passthrough fixedTcpPort=${getActiveFixedTcpPort()}"
                        )
                        res
                    }
                    MSG_WIFI_DEVICE_CONNECTED -> {
                        ensureWifiNativeHooksInstalled(module, config)
                        val res = chain.proceed()
                        if (isManagerAdbWifiEnabled() && hasActiveWifiConnectedClient()) {
                            onWirelessSessionActive(module, config, reason = "client_connected")
                        }
                        res
                    }
                    MSG_WIFI_DEVICE_DISCONNECTED,
                    MSG_SERVER_DISCONNECTED,
                    MSG_ADBD_SOCKET_DISCONNECTED,
                    MSG_STOP_TLS_SERVICE -> {
                        val res = chain.proceed()
                        if (!hasActiveWirelessSession()) {
                            scheduleWirelessSessionIdle(module, reason = "msg_${msg.what}")
                        }
                        res
                    }
                    MSG_ADBD_SOCKET_CONNECTED -> {
                        ensureWifiNativeHooksInstalled(module, config)
                        val res = chain.proceed()
                        if (isAnyWirelessAdbActive() && hasActiveWirelessSession()) {
                            onWirelessSessionActive(module, config, reason = "adbd_socket_connected")
                        }
                        res
                    }
                    MSG_SERVER_CONNECTED -> {
                        retryGeneration.incrementAndGet()
                        val res = chain.proceed()
                        if (isAnyWirelessAdbActive() && hasActiveWirelessSession()) {
                            onWirelessSessionActive(module, config, reason = "server_connected")
                        }
                        res
                    }
                    else -> chain.proceed()
                }
            }?.let { handles.add(it) }
        }

        // 2. AdbDebuggingHandler.verifyWifiNetwork(String bssid, String ssid)
        ReflectHelper.findMethodExactOrR8(
            handlerCls,
            "verifyWifiNetwork",
            String::class.java,
            String::class.java
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_handler_verify_wifi", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                val bssid = chain.args.getOrNull(0) as? String
                val ssid = chain.args.getOrNull(1) as? String
                if (bssid.isNullOrBlank() || ssid.isNullOrBlank()) {
                    return@hookSafe chain.proceed()
                }
                val handlerObj = chain.thisObject
                val keyStore = ReflectHelper.getFieldValue<Any>(handlerObj, "mAdbKeyStore")
                val alreadyTrusted = runCatching {
                    ReflectHelper.invokeMethod(keyStore, "isTrustedNetwork", bssid, ssid) as? Boolean
                }.getOrNull() == true
                if (!alreadyTrusted && bssid != FALLBACK_BSSID && keyStore != null) {
                    runCatching {
                        ReflectHelper.invokeMethod(keyStore, "addTrustedNetwork", bssid, ssid)
                    }
                }
                true
            }?.let { handles.add(it) }
        }

        // 3. AdbDebuggingHandler.getCurrentWifiApInfo() -> ConnectivityManager fallback when WifiManager lags
        if (connInfoCls != null) {
            val connInfoCtor = runCatching {
                connInfoCls.getDeclaredConstructor(String::class.java, String::class.java).apply {
                    isAccessible = true
                }
            }.getOrNull()

            ReflectHelper.findMethodExactOrR8(handlerCls, "getCurrentWifiApInfo")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_handler_get_wifi_ap_info", m) { chain ->
                    val orig = chain.proceed()
                    if (orig != null || !WirelessAdbConfigReader.isKeepAliveEnabled(config) || connInfoCtor == null) {
                        return@hookSafe orig
                    }
                    val ctx = systemContextRef?.get() ?: return@hookSafe null
                    if (hasAnyWifiOrEthernetTransport(ctx)) {
                        runCatching {
                            connInfoCtor.newInstance(FALLBACK_BSSID, FALLBACK_SSID)
                        }.getOrNull()
                    } else {
                        null
                    }
                }?.let { handles.add(it) }
            }
        }
    }

    private fun installNetworkMonitorHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val monitorCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbWifiNetworkMonitor",
            module
        ) ?: return

        // 1. register() -> drop NET_CAPABILITY_INTERNET requirement when keep-alive is enabled
        ReflectHelper.findMethodExactOrR8(monitorCls, "register")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_monitor_register", m) { chain ->
                val self = chain.thisObject
                if (self != null) {
                    networkMonitorRef = WeakReference(self)
                    ReflectHelper.getFieldValue<Context>(self, "mContext")?.let {
                        systemContextRef = WeakReference(it)
                    }
                }
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                val callback = self as? ConnectivityManager.NetworkCallback
                    ?: return@hookSafe chain.proceed()
                val alreadyStarted = ReflectHelper.getFieldValue<Boolean>(self, "mStarted") == true
                if (alreadyStarted) {
                    return@hookSafe null
                }
                val ctx = ReflectHelper.getFieldValue<Context>(self, "mContext")
                    ?: return@hookSafe chain.proceed()
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                    ?: return@hookSafe chain.proceed()
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()
                cm.registerNetworkCallback(request, callback)
                ReflectHelper.setFieldValue(self, "mStarted", true)
                null
            }?.let { handles.add(it) }
        }

        // 2. onCapabilitiesChanged(Network, NetworkCapabilities) -> ignore transient null TransportInfo on Wi-Fi
        ReflectHelper.findMethodExactOrR8(
            monitorCls,
            "onCapabilitiesChanged",
            Network::class.java,
            NetworkCapabilities::class.java
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_monitor_caps_changed", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                val caps = chain.args.getOrNull(1) as? NetworkCapabilities
                    ?: return@hookSafe chain.proceed()
                val transportInfo = caps.transportInfo
                if (transportInfo !is WifiInfo && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    // Transient capability update without WifiInfo: never stop TLS; attempt re-arm if port is 0
                    val self = chain.thisObject
                    ReflectHelper.setFieldValue(self, "mLastSSID", null)
                    if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0) {
                        handlerRef?.get()?.sendEmptyMessage(MSG_START_TLS_SERVICE)
                    }
                    return@hookSafe null
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 3. onLost(Network) -> skip stop during roaming/dual-Wi-Fi handoff when another Wi-Fi network exists
        ReflectHelper.findMethodExactOrR8(
            monitorCls,
            "onLost",
            Network::class.java
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_monitor_on_lost", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                val self = chain.thisObject ?: return@hookSafe chain.proceed()
                val lostNet = chain.args.getOrNull(0) as? Network
                val ctx = ReflectHelper.getFieldValue<Context>(self, "mContext") ?: systemContextRef?.get()
                ReflectHelper.setFieldValue(self, "mLastSSID", null)
                if (ctx != null && hasAnotherActiveWifiNetwork(ctx, lostNet)) {
                    // Another Wi-Fi link is already up (band/AP roam): keep TLS alive and re-check
                    if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0) {
                        handlerRef?.get()?.sendEmptyMessage(MSG_START_TLS_SERVICE)
                    }
                    return@hookSafe null
                }
                // Genuine Wi-Fi disconnect: allow TLS listener to pause cleanly while adb_wifi_enabled stays 1
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. processWifiConnection(WifiInfo) -> fix stale mLastSSID stall & transient invalid WifiInfo stop
        ReflectHelper.findMethodExactOrR8(
            monitorCls,
            "processWifiConnection",
            WifiInfo::class.java
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_monitor_process_conn", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                val self = chain.thisObject ?: return@hookSafe chain.proceed()
                val wifiInfo = chain.args.getOrNull(0) as? WifiInfo ?: return@hookSafe chain.proceed()

                @Suppress("DEPRECATION")
                val networkId = wifiInfo.networkId
                val bssid = wifiInfo.bssid
                val ssid = wifiInfo.ssid
                val infoIncomplete = networkId == -1 ||
                    bssid.isNullOrEmpty() ||
                    ssid.isNullOrEmpty() ||
                    ssid == UNKNOWN_SSID

                if (infoIncomplete) {
                    // Do not kill TLS on transient incomplete WifiInfo; schedule a delayed start instead
                    ReflectHelper.setFieldValue(self, "mLastSSID", null)
                    if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0) {
                        scheduleTlsStartRetries(module, config, reason = "incomplete_wifi_info")
                    }
                    return@hookSafe null
                }

                // If Wireless Debugging is armed but TLS port is currently 0, clear mLastSSID so stock does not ignore it
                if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0) {
                    ReflectHelper.setFieldValue(self, "mLastSSID", null)
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }
    }

    private fun installBroadcastReceiverHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val receiverCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbBroadcastReceiver"
        ) ?: return

        ReflectHelper.findMethodExactOrR8(receiverCls, "disableWifi", String::class.java)?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_broadcast_block_disable_wifi", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                null
            }?.let { handles.add(it) }
        }
    }

    private fun installKeyStoreHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val keyStoreCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.adb.AdbKeyStore",
            module
        ) ?: return

        // Returning 0L disables the 7-day ADB key expiration across filterOutOldKeys/getNextExpirationTime/isKeyAuthorized
        ReflectHelper.findMethodExactOrR8(keyStoreCls, "getAllowedConnectionTime")?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_keystore_no_expire", m) { chain ->
                if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
                    return@hookSafe chain.proceed()
                }
                0L
            }?.let { handles.add(it) }
        }
    }

    /**
     * Lazily attaches to `com.android.server.wifi.WifiNative` inside the Wi-Fi APEX ClassLoader
     * (`/apex/com.android.wifi/javalib/service-wifi.jar`) once the in-process `"wifi"` binder service
     * is published in `system_server`.
     */
    private fun ensureWifiNativeHooksInstalled(module: XposedModule, config: HookConfigStore) {
        if (wifiNativeHooked.get()) return
        val wifiClassLoader = resolveWifiApexClassLoader() ?: return
        val wifiNativeCls = ReflectHelper.loadClassOrNull(
            wifiClassLoader,
            "com.android.server.wifi.WifiNative"
        ) ?: return

        if (!wifiNativeHooked.compareAndSet(false, true)) return

        var installedCount = 0

        // 1. WifiNative.setSuspendOptimizations(String ifaceName, boolean enabled)
        ReflectHelper.findMethodExactOrR8(
            wifiNativeCls,
            "setSuspendOptimizations",
            String::class.java,
            Boolean::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_native_suspend_opt", m) { chain ->
                if (internalWifiNativeCall.get() == true) {
                    return@hookSafe chain.proceed()
                }
                val self = chain.thisObject
                val iface = chain.args.getOrNull(0) as? String
                val requestedEnable = chain.args.getOrNull(1) as? Boolean ?: false
                if (self != null && !iface.isNullOrBlank()) {
                    lastWifiNativeRef = WeakReference(self)
                    lastWifiIfaceName = iface
                    lastStockSuspendOpt = requestedEnable
                }
                if (requestedEnable && shouldSuppressWifiPowerSave(config)) {
                    suppressedSuspendOpt.set(true)
                    return@hookSafe chain.proceed(arrayOf<Any?>(iface, false))
                }
                if (!requestedEnable) {
                    suppressedSuspendOpt.set(false)
                }
                chain.proceed()
            }?.let { installedCount++ }
        }

        // 2. WifiNative.setDtimMultiplier(String ifaceName, int multiplier)
        ReflectHelper.findMethodExactOrR8(
            wifiNativeCls,
            "setDtimMultiplier",
            String::class.java,
            Int::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_wifi_native_dtim_mult", m) { chain ->
                if (internalWifiNativeCall.get() == true) {
                    return@hookSafe chain.proceed()
                }
                val self = chain.thisObject
                val iface = chain.args.getOrNull(0) as? String
                val requestedMult = (chain.args.getOrNull(1) as? Number)?.toInt() ?: 1
                if (self != null && !iface.isNullOrBlank()) {
                    lastWifiNativeRef = WeakReference(self)
                    lastWifiIfaceName = iface
                    lastStockDtimMultiplier = requestedMult
                }
                if (requestedMult > 1 && shouldSuppressWifiPowerSave(config)) {
                    clampedDtim.set(true)
                    return@hookSafe chain.proceed(arrayOf<Any?>(iface, 1))
                }
                if (requestedMult <= 1) {
                    clampedDtim.set(false)
                }
                chain.proceed()
            }?.let { installedCount++ }
        }

        if (installedCount == 0) {
            wifiNativeHooked.set(false)
        } else {
            HookLogger.info(
                module,
                "adb_wifi_keep_alive",
                "event=wifi_native_hooks_installed count=$installedCount"
            )
        }
    }

    private fun resolveWifiApexClassLoader(): ClassLoader? {
        return runCatching {
            val smCls = Class.forName("android.os.ServiceManager")
            val getService = smCls.getDeclaredMethod("getService", String::class.java).apply {
                isAccessible = true
            }
            val wifiBinder = getService.invoke(null, "wifi") ?: return null
            wifiBinder.javaClass.classLoader
        }.getOrNull()
    }

    private fun shouldSuppressWifiPowerSave(config: HookConfigStore): Boolean {
        return WirelessAdbConfigReader.isKeepAliveEnabled(config) &&
            isAnyWirelessAdbActive() &&
            hasActiveWirelessSession()
    }

    /** A PC session is connected: cancel any pending idle release and hold the Wi-Fi / CPU resources. */
    private fun onWirelessSessionActive(module: XposedModule, config: HookConfigStore, reason: String) {
        sessionIdleGeneration.incrementAndGet()
        ensureWifiNativeHooksInstalled(module, config)
        syncWifiLock(true)
        syncSessionWakeLock(module, acquire = true, reason = reason)
        applyActiveWifiPowerOverrides(module, config)
    }

    /**
     * No PC session is left: release the Wi-Fi lock, the session wakelock and the Wi-Fi power-save
     * overrides after [SESSION_IDLE_GRACE_MS], unless a session comes back first.
     */
    private fun scheduleWirelessSessionIdle(module: XposedModule, reason: String) {
        val gen = sessionIdleGeneration.incrementAndGet()
        val handler = handlerRef?.get()
        if (handler == null) {
            releaseWirelessSessionResources(module, reason)
            return
        }
        handler.postDelayed({
            if (sessionIdleGeneration.get() == gen && !hasActiveWirelessSession()) {
                releaseWirelessSessionResources(module, reason)
            }
        }, SESSION_IDLE_GRACE_MS)
    }

    private fun releaseWirelessSessionResources(module: XposedModule, reason: String) {
        sessionIdleGeneration.incrementAndGet()
        syncSessionWakeLock(module, acquire = false, reason = reason)
        syncWifiLock(false)
        restoreStockWifiPowerSave(module, reason = reason)
    }

    private fun applyActiveWifiPowerOverrides(module: XposedModule, config: HookConfigStore) {
        if (!shouldSuppressWifiPowerSave(config)) return
        val wifiNative = lastWifiNativeRef?.get() ?: return
        val iface = lastWifiIfaceName?.takeIf { it.isNotBlank() } ?: return
        var applied = false
        if (lastStockSuspendOpt && suppressedSuspendOpt.compareAndSet(false, true)) {
            runInternalWifiNativeCall {
                ReflectHelper.invokeMethod(wifiNative, "setSuspendOptimizations", iface, false)
                applied = true
            }
        }
        if (lastStockDtimMultiplier > 1 && clampedDtim.compareAndSet(false, true)) {
            runInternalWifiNativeCall {
                ReflectHelper.invokeMethod(wifiNative, "setDtimMultiplier", iface, 1)
                applied = true
            }
        }
        if (applied) {
            HookLogger.info(
                module,
                "adb_wifi_keep_alive",
                "event=wifi_power_save_suppressed iface=$iface"
            )
        }
    }

    private fun restoreStockWifiPowerSave(module: XposedModule, reason: String) {
        val wifiNative = lastWifiNativeRef?.get() ?: run {
            suppressedSuspendOpt.set(false)
            clampedDtim.set(false)
            return
        }
        val iface = lastWifiIfaceName?.takeIf { it.isNotBlank() } ?: run {
            suppressedSuspendOpt.set(false)
            clampedDtim.set(false)
            return
        }
        var restored = false
        if (suppressedSuspendOpt.getAndSet(false) && lastStockSuspendOpt) {
            runInternalWifiNativeCall {
                ReflectHelper.invokeMethod(wifiNative, "setSuspendOptimizations", iface, true)
                restored = true
            }
        }
        if (clampedDtim.getAndSet(false) && lastStockDtimMultiplier > 1) {
            runInternalWifiNativeCall {
                ReflectHelper.invokeMethod(wifiNative, "setDtimMultiplier", iface, lastStockDtimMultiplier)
                restored = true
            }
        }
        if (restored) {
            HookLogger.info(
                module,
                "adb_wifi_keep_alive",
                "event=wifi_power_save_restored reason=$reason iface=$iface dtim=$lastStockDtimMultiplier"
            )
        }
    }

    private inline fun runInternalWifiNativeCall(block: () -> Unit) {
        internalWifiNativeCall.set(true)
        try {
            runCatching(block)
        } finally {
            internalWifiNativeCall.remove()
        }
    }

    private fun onConfigChanged(module: XposedModule, config: HookConfigStore) {
        val nowKeepAlive = WirelessAdbConfigReader.isKeepAliveEnabled(config)
        val prev = lastKeepAliveState.getAndSet(nowKeepAlive)
        if (prev == nowKeepAlive) return

        val handler = handlerRef?.get()
        if (!nowKeepAlive) {
            retryGeneration.incrementAndGet()
            releaseWirelessSessionResources(module, reason = "config_disabled")
            reRegisterNetworkMonitorAsync(handler)
            HookLogger.info(module, "adb_wifi_keep_alive", "event=config_disabled")
            return
        }

        ensureWifiNativeHooksInstalled(module, config)
        // Re-register AdbWifiNetworkMonitor on its handler thread to adopt relaxed NetworkRequest live
        reRegisterNetworkMonitorAsync(handler)
        if (isAnyWirelessAdbActive()) {
            ensureAdbdRunning(adbServiceRef?.get())
            if (hasActiveWirelessSession()) {
                onWirelessSessionActive(module, config, reason = "config_enabled")
            }
            if (isManagerAdbWifiEnabled() && getCurrentWirelessPort() <= 0 && hasAnyWifiOrEthernetTransport(systemContextRef?.get())) {
                scheduleTlsStartRetries(module, config, reason = "config_enabled")
            }
        }
        HookLogger.info(
            module,
            "adb_wifi_keep_alive",
            "event=config_enabled adbWifiEnabled=${isManagerAdbWifiEnabled()} tlsPort=${getCurrentWirelessPort()} fixedTcpPort=${getActiveFixedTcpPort()}"
        )
    }

    private fun reRegisterNetworkMonitorAsync(handler: Handler?) {
        val monitor = networkMonitorRef?.get() ?: return
        val runnable = Runnable {
            runCatching {
                val started = ReflectHelper.getFieldValue<Boolean>(monitor, "mStarted") == true
                if (started) {
                    ReflectHelper.invokeMethod(monitor, "unregister")
                    ReflectHelper.invokeMethod(monitor, "register")
                }
            }
        }
        if (handler != null) {
            handler.post(runnable)
        } else {
            runnable.run()
        }
    }

    private fun scheduleTlsStartRetries(
        module: XposedModule,
        config: HookConfigStore,
        reason: String
    ) {
        val handler = handlerRef?.get() ?: return
        val gen = retryGeneration.incrementAndGet()
        for (delayMs in RETRY_DELAYS_MS) {
            handler.postDelayed(
                {
                    if (retryGeneration.get() != gen) return@postDelayed
                    if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) return@postDelayed
                    if (!isManagerAdbWifiEnabled()) return@postDelayed
                    if (getCurrentWirelessPort() > 0) return@postDelayed
                    val ctx = systemContextRef?.get()
                    if (ctx != null && !hasAnyWifiOrEthernetTransport(ctx)) return@postDelayed
                    ensureAdbdRunning(adbServiceRef?.get())
                    networkMonitorRef?.get()?.let { nm ->
                        ReflectHelper.setFieldValue(nm, "mLastSSID", null)
                    }
                    handler.sendEmptyMessage(MSG_START_TLS_SERVICE)
                    HookLogger.info(
                        module,
                        "adb_wifi_keep_alive",
                        "event=retry_start_tls reason=$reason delayMs=$delayMs"
                    )
                },
                delayMs
            )
        }
    }

    private fun ensureAdbdRunning(adbService: Any?) {
        if (adbService == null) return
        runCatching {
            ReflectHelper.invokeMethod(adbService, "startAdbd")
        }
    }

    private fun isManagerAdbWifiEnabled(): Boolean {
        val dm = debuggingMgrRef?.get() ?: return false
        return ReflectHelper.getFieldValue<Boolean>(dm, "mAdbWifiEnabled") == true
    }

    private fun getActiveFixedTcpPort(): Int {
        val servicePort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT, 0)
        if (servicePort in WirelessAdbBridgeContract.VALID_TCP_PORT_MIN..WirelessAdbBridgeContract.VALID_TCP_PORT_MAX) {
            return servicePort
        }
        if (servicePort < 0) {
            return 0
        }
        val persistPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT, 0)
        return if (persistPort in WirelessAdbBridgeContract.VALID_TCP_PORT_MIN..WirelessAdbBridgeContract.VALID_TCP_PORT_MAX) {
            persistPort
        } else {
            0
        }
    }

    private fun isFixedTcpPortConfigured(): Boolean = getActiveFixedTcpPort() > 0

    private fun isAnyWirelessAdbActive(): Boolean = isManagerAdbWifiEnabled() || isFixedTcpPortConfigured()

    private fun hasActiveWifiConnectedClient(): Boolean {
        val dm = debuggingMgrRef?.get() ?: return false
        val keys = ReflectHelper.getFieldValue<Set<*>>(dm, "mWifiConnectedKeys") ?: return false
        return keys.isNotEmpty()
    }

    private fun hasActiveClassicConnectedClient(): Boolean {
        val dm = debuggingMgrRef?.get() ?: return false
        val keys = ReflectHelper.getFieldValue<Map<*, *>>(dm, "mConnectedKeys") ?: return false
        return keys.isNotEmpty()
    }

    private fun hasActiveWirelessSession(): Boolean {
        if (hasActiveWifiConnectedClient()) return true
        return isFixedTcpPortConfigured() && hasActiveClassicConnectedClient()
    }

    private fun getCurrentWirelessPort(): Int {
        val dm = debuggingMgrRef?.get()
        val mgrPort = if (dm != null) {
            (ReflectHelper.invokeMethod(dm, "getAdbWirelessPort") as? Number)?.toInt() ?: 0
        } else {
            0
        }
        if (mgrPort > 0) return mgrPort
        val propPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_SERVICE_ADB_TLS_PORT, 0)
        return if (propPort > 0) propPort else 0
    }

    private fun readIntSystemProperty(key: String, defaultValue: Int = 0): Int {
        val raw = runCatching {
            val spCls = Class.forName("android.os.SystemProperties")
            val getMethod = spCls.getDeclaredMethod("get", String::class.java, String::class.java).apply {
                isAccessible = true
            }
            (getMethod.invoke(null, key, "") as? String)?.trim().orEmpty()
        }.getOrDefault("")
        return raw.toIntOrNull() ?: defaultValue
    }

    /**
     * Installs a zero-root Binder IPC bridge on `WindowManagerService.onTransact` (`0x00484757`, `"HGW"`)
     * so HyperGO can query live Wi-Fi IP/port state and atomically apply/restore static IP configurations
     * via `system_server`'s privileged `WifiManager.save()` without touching XML or requiring Root.
     *
     * All non-matching transactions short-circuit on a single integer inequality check.
     */
    private fun installWifiStaticIpBridgeHook(
        module: XposedModule,
        classLoader: ClassLoader,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val wmsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.wm.WindowManagerService",
            module
        ) ?: return

        val onTransact = ReflectHelper.findMethodExactOrR8(
            wmsCls,
            "onTransact",
            Int::class.javaPrimitiveType!!,
            Parcel::class.java,
            Parcel::class.java,
            Int::class.javaPrimitiveType!!
        ) ?: return

        if (onTransact.returnType != Boolean::class.javaPrimitiveType) return

        ReflectHelper.hookSafe(module, "${id}_wms_wifi_static_ip_bridge", onTransact) { chain ->
            val code = chain.args.getOrNull(0) as? Int ?: return@hookSafe chain.proceed()
            if (code != WirelessAdbBridgeContract.TX_CODE_WIFI_STATIC_IP) {
                return@hookSafe chain.proceed()
            }

            val data = chain.args.getOrNull(1) as? Parcel ?: return@hookSafe chain.proceed()
            val reply = chain.args.getOrNull(2) as? Parcel ?: return@hookSafe chain.proceed()

            val callingUid = Binder.getCallingUid()
            val wmsContext = ReflectHelper.getFieldValue<Context>(chain.thisObject, "mContext")
                ?: systemContextRef?.get()
            if (wmsContext == null || !isAuthorizedBridgeCaller(wmsContext, callingUid)) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-WIFI-IP-403",
                    event = "wifi_static_ip_denied",
                    target = "uid=$callingUid",
                    reason = "unauthorized_caller",
                    recover = "proceed"
                )
                return@hookSafe chain.proceed()
            }

            val startPos = data.dataPosition()
            val tokenMatched = runCatching {
                data.enforceInterface(WirelessAdbBridgeContract.INTERFACE_TOKEN)
                true
            }.getOrDefault(false)
            if (!tokenMatched) {
                data.setDataPosition(startPos)
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-WIFI-IP-400",
                    event = "wifi_static_ip_bad_token",
                    target = "uid=$callingUid",
                    reason = "interface_token_mismatch",
                    recover = "proceed"
                )
                return@hookSafe chain.proceed()
            }

            val reqVersion = if (data.dataAvail() >= 4) data.readInt() else WirelessAdbBridgeContract.PROTOCOL_VERSION
            val op = if (data.dataAvail() >= 4) data.readInt() else 0

            val idToken = Binder.clearCallingIdentity()
            try {
                when (op) {
                    WirelessAdbBridgeContract.OP_QUERY_CURRENT_WIFI -> {
                        handleQueryCurrentWifi(wmsContext, reply)
                    }
                    WirelessAdbBridgeContract.OP_APPLY_STATIC_IP -> {
                        val targetIp = runCatching { data.readString() }.getOrNull().orEmpty().trim()
                        val disableRandomMac = if (data.dataAvail() >= 4) data.readInt() != 0 else true
                        handleApplyStaticIp(module, wmsContext, targetIp, disableRandomMac, reply)
                    }
                    WirelessAdbBridgeContract.OP_RESTORE_DHCP -> {
                        handleRestoreDhcp(module, wmsContext, reply)
                    }
                    else -> {
                        writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.UNKNOWN_OP, "op=$op (v=$reqVersion)"))
                    }
                }
            } catch (t: Throwable) {
                HookLogger.warn(
                    module,
                    "wifi_static_ip_bridge_error",
                    "op=$op err=${t.javaClass.simpleName}:${t.message.orEmpty()}"
                )
                writeActionReply(
                    reply,
                    BridgeReply(WirelessAdbBridgeResult.INTERNAL_ERROR, t.message ?: t.javaClass.simpleName)
                )
            } finally {
                Binder.restoreCallingIdentity(idToken)
            }
            true
        }?.let {
            handles.add(it)
            HookLogger.info(
                module,
                "wifi_static_ip_bridge_armed",
                "target=WindowManagerService.onTransact tx=0x00484757"
            )
        }
    }

    private fun isAuthorizedBridgeCaller(context: Context, callingUid: Int): Boolean {
        if (callingUid == Process.ROOT_UID || callingUid == Process.SYSTEM_UID) {
            return true
        }
        val idToken = Binder.clearCallingIdentity()
        return try {
            val pm = context.packageManager ?: return false
            val selfUid = runCatching {
                @Suppress("DEPRECATION")
                pm.getPackageUid(WirelessAdbBridgeContract.SELF_PACKAGE, 0)
            }.getOrDefault(-1)
            if (selfUid > 0 && callingUid == selfUid) {
                return true
            }
            val pkgs = runCatching { pm.getPackagesForUid(callingUid) }.getOrNull()
            pkgs?.any { it == WirelessAdbBridgeContract.SELF_PACKAGE } == true
        } finally {
            Binder.restoreCallingIdentity(idToken)
        }
    }

    private data class CurrentWifiSnapshot(
        val connected: Boolean = false,
        val ssid: String = "",
        val rawSsid: String = "",
        val bssid: String = "",
        val netId: Int = -1,
        val ip: String = "",
        val prefixLength: Int = 24,
        val gateway: String = "",
        val dnsList: List<InetAddress> = emptyList(),
        val domains: String? = null,
        @Suppress("DEPRECATION")
        val wifiConfig: WifiConfiguration? = null,
        val isStaticIp: Boolean = false,
        val macRandomization: Int = -1
    )

    private fun readCurrentWifiSnapshot(context: Context): CurrentWifiSnapshot {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val wm = context.getSystemService(WifiManager::class.java)
        if (cm == null || wm == null) {
            return CurrentWifiSnapshot()
        }

        val wifiNet = findActiveWifiNetwork(cm)
        val linkProps: LinkProperties? = wifiNet?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
        val caps = wifiNet?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val wifiInfo: WifiInfo? = (caps?.transportInfo as? WifiInfo) ?: runCatching {
            @Suppress("DEPRECATION")
            wm.connectionInfo
        }.getOrNull()

        val ipv4LinkAddr = linkProps?.linkAddresses?.firstOrNull { la ->
            val addr = la.address
            addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress
        }
        val ipStr = ipv4LinkAddr?.address?.hostAddress.orEmpty()
        val prefixLen = ipv4LinkAddr?.prefixLength?.takeIf { it in 1..30 } ?: 24

        val gatewayAddr = linkProps?.routes?.firstOrNull { route ->
            route.isDefaultRoute && route.gateway is Inet4Address && route.gateway?.isAnyLocalAddress == false
        }?.gateway ?: linkProps?.routes?.firstOrNull { route ->
            route.gateway is Inet4Address && route.gateway?.isAnyLocalAddress == false
        }?.gateway
        val gatewayStr = gatewayAddr?.hostAddress.orEmpty()

        val dnsServers = linkProps?.dnsServers
            ?.filterIsInstance<Inet4Address>()
            ?.filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            ?: emptyList()

        val netId = wifiInfo?.networkId ?: -1
        val rawSsid = wifiInfo?.ssid?.takeIf { it.isNotBlank() && it != UNKNOWN_SSID }.orEmpty()
        val bssid = wifiInfo?.bssid?.takeIf { it.isNotBlank() && it != FALLBACK_BSSID }.orEmpty()

        val matchedConfig = findMatchingWifiConfiguration(wm, netId, rawSsid)
        @Suppress("DEPRECATION")
        val configSsid = matchedConfig?.SSID.orEmpty()
        val effectiveRawSsid = rawSsid.ifBlank { configSsid }
        val cleanSsid = unquoteSsid(effectiveRawSsid)

        val ipConfig = matchedConfig?.let { runCatching { ReflectHelper.invokeMethod(it, "getIpConfiguration") }.getOrNull() }
        val ipAssignName = ipConfig?.let { runCatching { ReflectHelper.invokeMethod(it, "getIpAssignment")?.toString() }.getOrNull() }
        val isStatic = ipAssignName == "STATIC"
        val macRand = matchedConfig?.let {
            ReflectHelper.getFieldValue<Int>(it, "macRandomizationSetting")
        } ?: -1

        val connected = wifiNet != null && ipStr.isNotBlank()
        return CurrentWifiSnapshot(
            connected = connected,
            ssid = cleanSsid,
            rawSsid = effectiveRawSsid,
            bssid = bssid,
            netId = netId,
            ip = ipStr,
            prefixLength = prefixLen,
            gateway = gatewayStr,
            dnsList = dnsServers,
            domains = linkProps?.domains,
            wifiConfig = matchedConfig,
            isStaticIp = isStatic,
            macRandomization = macRand
        )
    }

    private fun findActiveWifiNetwork(cm: ConnectivityManager): Network? {
        val active = runCatching { cm.activeNetwork }.getOrNull()
        if (active != null && cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            return active
        }
        return runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                    cm.getLinkProperties(net)?.linkAddresses?.any { it.address is Inet4Address } == true
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun findMatchingWifiConfiguration(
        wm: WifiManager,
        netId: Int,
        rawSsid: String
    ): WifiConfiguration? {
        val cleanTarget = unquoteSsid(rawSsid)
        val privilegedList = runCatching {
            ReflectHelper.invokeMethod(wm, "getPrivilegedConfiguredNetworks") as? List<*>
        }.getOrNull().orEmpty().filterIsInstance<WifiConfiguration>()

        if (netId >= 0) {
            privilegedList.firstOrNull { it.networkId == netId }?.let { return it }
        }
        if (cleanTarget.isNotBlank()) {
            privilegedList.firstOrNull { unquoteSsid(it.SSID.orEmpty()) == cleanTarget }?.let { return it }
        }

        // Secondary fallback on Android 17 WifiManager.getPrivilegedConnectedNetwork()
        val connectedCfg = runCatching {
            ReflectHelper.invokeMethod(wm, "getPrivilegedConnectedNetwork") as? WifiConfiguration
        }.getOrNull()
        if (connectedCfg != null) {
            if (netId < 0 || connectedCfg.networkId == netId ||
                (cleanTarget.isNotBlank() && unquoteSsid(connectedCfg.SSID.orEmpty()) == cleanTarget)
            ) {
                return connectedCfg
            }
        }
        return null
    }

    private fun handleQueryCurrentWifi(context: Context, reply: Parcel) {
        val snap = readCurrentWifiSnapshot(context)
        val dns1 = snap.dnsList.getOrNull(0)?.hostAddress.orEmpty()
        val dns2 = snap.dnsList.getOrNull(1)?.hostAddress.orEmpty()
        val tlsPort = getCurrentWirelessPort()
        val persistTcpPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT, 0).coerceAtLeast(0)
        val serviceTcpPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT, 0).coerceAtLeast(0)

        reply.writeNoException()
        reply.writeInt(WirelessAdbBridgeContract.PROTOCOL_VERSION)
        reply.writeInt(1) // ok
        reply.writeString("")
        reply.writeInt(if (snap.connected) 1 else 0)
        reply.writeString(snap.ssid)
        reply.writeString(snap.bssid)
        reply.writeInt(snap.netId)
        reply.writeString(snap.ip)
        reply.writeInt(snap.prefixLength)
        reply.writeString(snap.gateway)
        reply.writeString(dns1)
        reply.writeString(dns2)
        reply.writeInt(if (snap.isStaticIp) 1 else 0)
        reply.writeInt(snap.macRandomization)
        reply.writeInt(tlsPort)
        reply.writeInt(persistTcpPort)
        reply.writeInt(serviceTcpPort)
    }

    private fun handleApplyStaticIp(
        module: XposedModule,
        context: Context,
        targetIp: String,
        disableRandomMac: Boolean,
        reply: Parcel
    ) {
        val wm = context.getSystemService(WifiManager::class.java)
        if (wm == null) {
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.WIFI_SERVICE_UNAVAILABLE))
            return
        }

        val snap = readCurrentWifiSnapshot(context)
        if (!snap.connected || snap.ip.isBlank()) {
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.WIFI_NOT_CONNECTED))
            return
        }
        if (snap.gateway.isBlank()) {
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.NO_GATEWAY))
            return
        }
        val wifiConfig = snap.wifiConfig
        if (wifiConfig == null) {
            writeActionReply(
                reply,
                BridgeReply(WirelessAdbBridgeResult.NO_SAVED_CONFIG, snap.ssid.ifBlank { "netId=${snap.netId}" })
            )
            return
        }

        val validationError = validateTargetStaticIpv4(targetIp, snap.gateway, snap.prefixLength)
        if (validationError != null) {
            writeActionReply(reply, validationError)
            return
        }

        val targetInet = InetAddress.getByName(targetIp)
        val gatewayInet = InetAddress.getByName(snap.gateway)
        val effectiveDns = snap.dnsList.ifEmpty { listOf(gatewayInet) }

        val linkAddress = createLinkAddress(targetInet, targetIp, snap.prefixLength)
        val staticIpConfig = buildStaticIpConfiguration(linkAddress, gatewayInet, effectiveDns, snap.domains)
        applyIpAssignmentToConfig(wifiConfig, isStatic = true, staticIpConfig = staticIpConfig)
        if (disableRandomMac) {
            ReflectHelper.setFieldValue(wifiConfig, "macRandomizationSetting", RANDOMIZATION_NONE)
        }

        val saveError = saveWifiConfigurationBlocking(wm, wifiConfig)
        if (saveError == null) {
            HookLogger.info(
                module,
                "wifi_static_ip_applied",
                "ssid=${snap.ssid} ip=$targetIp/${snap.prefixLength} gw=${snap.gateway} disableRandMac=$disableRandomMac"
            )
            val result = if (disableRandomMac) {
                WirelessAdbBridgeResult.STATIC_APPLIED_DEVICE_MAC
            } else {
                WirelessAdbBridgeResult.STATIC_APPLIED
            }
            writeActionReply(reply, BridgeReply(result, snap.ssid, "$targetIp/${snap.prefixLength}"))
        } else {
            HookLogger.warn(
                module,
                "wifi_static_ip_save_failed",
                "ssid=${snap.ssid} ip=$targetIp reason=${saveError.debugText}"
            )
            writeActionReply(reply, saveError)
        }
    }

    private fun handleRestoreDhcp(
        module: XposedModule,
        context: Context,
        reply: Parcel
    ) {
        val wm = context.getSystemService(WifiManager::class.java)
        if (wm == null) {
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.WIFI_SERVICE_UNAVAILABLE))
            return
        }

        val snap = readCurrentWifiSnapshot(context)
        if (!snap.connected) {
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.WIFI_NOT_CONNECTED))
            return
        }
        val wifiConfig = snap.wifiConfig
        if (wifiConfig == null) {
            writeActionReply(
                reply,
                BridgeReply(WirelessAdbBridgeResult.NO_SAVED_CONFIG, snap.ssid.ifBlank { "netId=${snap.netId}" })
            )
            return
        }

        applyIpAssignmentToConfig(wifiConfig, isStatic = false, staticIpConfig = null)
        val saveError = saveWifiConfigurationBlocking(wm, wifiConfig)
        if (saveError == null) {
            HookLogger.info(module, "wifi_dhcp_restored", "ssid=${snap.ssid}")
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.DHCP_RESTORED, snap.ssid))
        } else {
            HookLogger.warn(module, "wifi_dhcp_restore_failed", "ssid=${snap.ssid} reason=${saveError.debugText}")
            writeActionReply(reply, saveError)
        }
    }

    private fun createLinkAddress(addr: InetAddress, ipText: String, prefixLength: Int): LinkAddress {
        runCatching {
            val ctor = LinkAddress::class.java.getConstructor(InetAddress::class.java, Int::class.javaPrimitiveType)
            return ctor.newInstance(addr, prefixLength)
        }
        val strCtor = LinkAddress::class.java.getConstructor(String::class.java)
        return strCtor.newInstance("$ipText/$prefixLength")
    }

    private fun buildStaticIpConfiguration(
        linkAddress: LinkAddress,
        gateway: InetAddress,
        dnsServers: List<InetAddress>,
        domains: String?
    ): StaticIpConfiguration {
        val builderCls = Class.forName("android.net.StaticIpConfiguration\$Builder")
        val builder = builderCls.getConstructor().newInstance()
        builderCls.getMethod("setIpAddress", LinkAddress::class.java).invoke(builder, linkAddress)
        builderCls.getMethod("setGateway", InetAddress::class.java).invoke(builder, gateway)
        builderCls.getMethod("setDnsServers", Iterable::class.java).invoke(builder, dnsServers)
        if (!domains.isNullOrBlank()) {
            runCatching {
                builderCls.getMethod("setDomains", String::class.java).invoke(builder, domains)
            }
        }
        return builderCls.getMethod("build").invoke(builder) as StaticIpConfiguration
    }

    @Suppress("DEPRECATION")
    private fun applyIpAssignmentToConfig(
        wifiConfig: WifiConfiguration,
        isStatic: Boolean,
        staticIpConfig: StaticIpConfiguration?
    ) {
        val ipConfigCls = Class.forName("android.net.IpConfiguration")
        val ipAssignCls = Class.forName("android.net.IpConfiguration\$IpAssignment")
        val existingIpConfig = runCatching {
            ReflectHelper.invokeMethod(wifiConfig, "getIpConfiguration")
        }.getOrNull() ?: ipConfigCls.getConstructor().newInstance()

        val targetEnumName = if (isStatic) "STATIC" else "DHCP"
        val enumVal = ipAssignCls.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == targetEnumName }
            ?: error("IpAssignment.$targetEnumName not found")

        ipConfigCls.getMethod("setIpAssignment", ipAssignCls).invoke(existingIpConfig, enumVal)
        ipConfigCls.getMethod("setStaticIpConfiguration", StaticIpConfiguration::class.java)
            .invoke(existingIpConfig, staticIpConfig)
        WifiConfiguration::class.java.getMethod("setIpConfiguration", ipConfigCls)
            .invoke(wifiConfig, existingIpConfig)
    }

    /** Returns `null` once the configuration is saved, otherwise the failure to report. */
    @Suppress("DEPRECATION")
    private fun saveWifiConfigurationBlocking(
        wm: WifiManager,
        wifiConfig: WifiConfiguration
    ): BridgeReply? {
        val listenerCls = Class.forName("android.net.wifi.WifiManager\$ActionListener")
        val saveMethod = WifiManager::class.java.getMethod("save", WifiConfiguration::class.java, listenerCls)

        val latch = CountDownLatch(1)
        val succeeded = AtomicBoolean(false)
        val failureCode = AtomicInteger(-1)

        val listenerProxy = Proxy.newProxyInstance(
            listenerCls.classLoader,
            arrayOf(listenerCls)
        ) { proxy, method, args ->
            when (method.name) {
                "onSuccess" -> {
                    succeeded.set(true)
                    latch.countDown()
                    null
                }
                "onFailure" -> {
                    val code = (args?.getOrNull(0) as? Number)?.toInt() ?: 0
                    failureCode.set(code)
                    latch.countDown()
                    null
                }
                "toString" -> "HyperGO-WifiSaveListener"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                else -> null
            }
        }

        saveMethod.invoke(wm, wifiConfig, listenerProxy)

        // Avoid deadlocking if ever called directly on system_server main looper
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return null
        }

        val completed = latch.await(SAVE_CALLBACK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        if (!completed) {
            return BridgeReply(WirelessAdbBridgeResult.SAVE_TIMEOUT)
        }
        if (succeeded.get()) {
            return null
        }
        return when (failureCode.get()) {
            1 -> BridgeReply(WirelessAdbBridgeResult.SAVE_IN_PROGRESS)
            2 -> BridgeReply(WirelessAdbBridgeResult.SAVE_BUSY)
            3 -> BridgeReply(WirelessAdbBridgeResult.SAVE_INVALID_ARGS)
            4 -> BridgeReply(WirelessAdbBridgeResult.SAVE_NOT_AUTHORIZED)
            else -> BridgeReply(WirelessAdbBridgeResult.SAVE_FAILED, failureCode.get().toString())
        }
    }

    private fun validateTargetStaticIpv4(targetIp: String, gatewayIp: String, prefixLength: Int): BridgeReply? {
        val targetInt = parseStrictIpv4ToInt(targetIp)
            ?: return BridgeReply(WirelessAdbBridgeResult.IP_INVALID)
        val firstOctet = (targetInt ushr 24) and 0xFF
        if (firstOctet == 0 || firstOctet == 127 || firstOctet >= 224) {
            return BridgeReply(WirelessAdbBridgeResult.IP_RESERVED, targetIp)
        }
        val gatewayInt = parseStrictIpv4ToInt(gatewayIp)
            ?: return BridgeReply(WirelessAdbBridgeResult.GATEWAY_INVALID, gatewayIp)
        if (targetInt == gatewayInt) {
            return BridgeReply(WirelessAdbBridgeResult.IP_IS_GATEWAY, gatewayIp)
        }
        if (prefixLength !in 1..30) {
            return BridgeReply(WirelessAdbBridgeResult.PREFIX_INVALID, prefixLength.toString())
        }
        val mask = -1 shl (32 - prefixLength)
        if ((targetInt and mask) != (gatewayInt and mask)) {
            return BridgeReply(WirelessAdbBridgeResult.SUBNET_MISMATCH, targetIp, "$gatewayIp/$prefixLength")
        }
        val hostPart = targetInt and mask.inv()
        if (hostPart == 0 || hostPart == mask.inv()) {
            return BridgeReply(WirelessAdbBridgeResult.IP_NOT_HOST, targetIp)
        }
        return null
    }

    private fun parseStrictIpv4ToInt(ip: String): Int? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        var result = 0
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
            if (part.length > 1 && part[0] == '0') return null
            val v = part.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            result = (result shl 8) or v
        }
        return result
    }

    private fun unquoteSsid(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed == UNKNOWN_SSID) return ""
        return if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    private class BridgeReply(val result: WirelessAdbBridgeResult, vararg val args: String) {
        val debugText: String
            get() = if (args.isEmpty()) result.name else "${result.name}: ${args.joinToString()}"
    }

    /**
     * The code and arguments follow the plain message, so an app and a `system_server` running
     * different module versions still understand each other until the next soft reboot.
     */
    private fun writeActionReply(reply: Parcel, outcome: BridgeReply) {
        reply.writeNoException()
        reply.writeInt(WirelessAdbBridgeContract.PROTOCOL_VERSION)
        reply.writeInt(if (outcome.result.success) 1 else 0)
        reply.writeString(outcome.debugText)
        reply.writeInt(outcome.result.code)
        reply.writeStringArray(outcome.args)
    }

    private fun syncWifiLock(acquire: Boolean) {
        synchronized(wifiLockGuard) {
            if (!acquire) {
                runCatching {
                    wifiLock?.let { lock ->
                        if (lock.isHeld) {
                            lock.release()
                        }
                    }
                }
                return
            }
            val ctx = systemContextRef?.get() ?: return
            val wm = ctx.getSystemService(WifiManager::class.java) ?: return
            val lock = wifiLock ?: wm.createWifiLock(
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY,
                WIFI_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
                wifiLock = this
            }
            runCatching {
                if (!lock.isHeld) {
                    lock.acquire()
                }
            }
        }
    }

    /**
     * Holds a `PowerManager.PARTIAL_WAKE_LOCK` strictly while an active PC Wireless ADB session
     * is connected (native TLS `mWifiConnectedKeys` or fixed-TCP-port `mConnectedKeys`).
     * Released [SESSION_IDLE_GRACE_MS] after the last client disconnects, or at once when Wireless
     * Debugging or keep-alive is turned off — zero idle drain.
     */
    private fun syncSessionWakeLock(module: XposedModule, acquire: Boolean, reason: String) {
        synchronized(sessionWakeLockGuard) {
            if (!acquire) {
                runCatching {
                    sessionWakeLock?.let { lock ->
                        if (lock.isHeld) {
                            lock.release()
                            HookLogger.info(
                                module,
                                "adb_wifi_keep_alive",
                                "event=session_wakelock_released reason=$reason"
                            )
                        }
                    }
                }
                return
            }
            val ctx = systemContextRef?.get() ?: return
            val pm = ctx.getSystemService(PowerManager::class.java) ?: return
            val lock = sessionWakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                SESSION_WAKE_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
                sessionWakeLock = this
            }
            runCatching {
                if (!lock.isHeld) {
                    lock.acquire()
                    HookLogger.info(
                        module,
                        "adb_wifi_keep_alive",
                        "event=session_wakelock_acquired reason=$reason"
                    )
                }
            }
        }
    }

    private fun hasAnyWifiTransport(context: Context?): Boolean {
        if (context == null) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }
        }.getOrDefault(false)
    }

    private fun hasAnyWifiOrEthernetTransport(context: Context?): Boolean {
        if (context == null) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    )
            }
        }.getOrDefault(false)
    }

    private fun hasAnotherActiveWifiNetwork(context: Context, lostNetwork: Network?): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                net != lostNetwork &&
                    cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val SETTING_ADB_WIFI_ENABLED = "adb_wifi_enabled"
        private const val UNKNOWN_SSID = "<unknown ssid>"
        private const val FALLBACK_BSSID = "02:00:00:00:00:00"
        private const val FALLBACK_SSID = "\"HyperGO-WiFi\""
        private const val WIFI_LOCK_TAG = "HyperGO-AdbWifiKeepAlive"
        private const val SESSION_WAKE_LOCK_TAG = "HyperGO-AdbWifiSession"
        private const val RANDOMIZATION_NONE = 0
        private const val SAVE_CALLBACK_TIMEOUT_MS = 3000L

        private const val MSG_ADB_ALLOW = 3
        private const val MSG_ADB_CLEAR = 6
        private const val MSG_ADB_DISCONNECT = 7
        private const val MSG_ADB_CONNECTED_KEY = 10
        private const val MSG_ADBDWIFI_ENABLE = 11
        private const val MSG_ADBDWIFI_DISABLE = 12
        private const val MSG_WIFI_DEVICE_CONNECTED = 22
        private const val MSG_WIFI_DEVICE_DISCONNECTED = 23
        private const val MSG_SERVER_CONNECTED = 24
        private const val MSG_SERVER_DISCONNECTED = 25
        private const val MSG_ADBD_SOCKET_CONNECTED = 26
        private const val MSG_ADBD_SOCKET_DISCONNECTED = 27
        private const val MSG_START_TLS_SERVICE = 32
        private const val MSG_STOP_TLS_SERVICE = 33

        private val RETRY_DELAYS_MS = longArrayOf(1500L, 4500L, 10000L)

        /** How long locks stay after the last PC session ends, so a quick adb reconnect keeps them. */
        private const val SESSION_IDLE_GRACE_MS = 30_000L
    }
}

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
                    if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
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
                    if (!WirelessAdbConfigReader.isKeepAliveEnabled(config)) {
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
