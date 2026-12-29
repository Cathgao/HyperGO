package com.eggfine.hypergo.hook.rules.framework

import android.content.ContentResolver
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Message
import android.os.PowerManager
import android.provider.Settings
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.WirelessAdbBridgeContract
import com.eggfine.hypergo.utils.UNKNOWN_SSID
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
        lastKeepAliveState.set(config.keepsWirelessAdb)

        installAdbServiceHooks(module, classLoader, config, handles)
        installDebuggingHandlerHooks(module, classLoader, config, handles)
        installNetworkMonitorHooks(module, classLoader, config, handles)
        installBroadcastReceiverHooks(module, classLoader, config, handles)
        installKeyStoreHooks(module, classLoader, config, handles)
        WifiStaticIpBridge(module, { systemContextRef?.get() }, ::getCurrentWirelessPort).register()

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

                val keepAlive = config.keepsWirelessAdb
                val autoBoot = config.startsWirelessAdb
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
                val keepAlive = config.keepsWirelessAdb
                val autoBoot = config.startsWirelessAdb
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

                if (!config.keepsWirelessAdb || msg == null) {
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
                if (!config.keepsWirelessAdb) {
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
                    if (orig != null || !config.keepsWirelessAdb || connInfoCtor == null) {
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
                if (!config.keepsWirelessAdb) {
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
                if (!config.keepsWirelessAdb) {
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
                if (!config.keepsWirelessAdb) {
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
                if (!config.keepsWirelessAdb) {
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
                if (!config.keepsWirelessAdb) {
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
                if (!config.keepsWirelessAdb) {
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
        return config.keepsWirelessAdb &&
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
        val nowKeepAlive = config.keepsWirelessAdb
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
                    if (!config.keepsWirelessAdb) return@postDelayed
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
        internal const val FALLBACK_BSSID = "02:00:00:00:00:00"
        private const val FALLBACK_SSID = "\"HyperGO-WiFi\""
        private const val WIFI_LOCK_TAG = "HyperGO-AdbWifiKeepAlive"
        private const val SESSION_WAKE_LOCK_TAG = "HyperGO-AdbWifiSession"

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

internal val HookConfigStore.keepsWirelessAdb: Boolean get() = moduleEnabled && system.framework.adbWifiKeepAlive
private val HookConfigStore.startsWirelessAdb: Boolean get() = moduleEnabled && system.framework.adbWifiAutoStartOnBoot
