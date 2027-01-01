package com.eggfine.hypergo.hook.rules.framework

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.StaticIpConfiguration
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.WirelessAdbBridgeContract
import com.eggfine.hypergo.hook.core.WirelessAdbBridgeResult
import com.eggfine.hypergo.utils.UNKNOWN_SSID
import com.eggfine.hypergo.utils.parseIpv4
import com.eggfine.hypergo.utils.unquoteSsid
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Proxy
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Installs a zero-root Binder IPC bridge on `WindowManagerService.onTransact` (`0x00484757`, `"HGW"`)
 * so HyperGO can query live Wi-Fi IP/port state and atomically apply/restore static IP configurations
 * via `system_server`'s privileged `WifiManager.save()` without touching XML or requiring Root.
 *
 * All non-matching transactions short-circuit on a single integer inequality check.
 */
internal class WifiStaticIpBridge(
    private val module: XposedModule,
    private val systemContext: () -> Context?,
    private val wirelessPort: () -> Int
) {
    fun register() {
        SystemBridge.register(WirelessAdbBridgeContract.TX_CODE_WIFI_STATIC_IP) { service, data, reply ->
            val callingUid = Binder.getCallingUid()
            val wmsContext = ReflectHelper.getFieldValue<Context>(service, "mContext")
                ?: systemContext()
            if (wmsContext == null || !isAuthorizedBridgeCaller(wmsContext, callingUid)) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-WIFI-IP-403",
                    event = "wifi_static_ip_denied",
                    target = "uid=$callingUid",
                    reason = "unauthorized_caller",
                    recover = "proceed"
                )
                return@register false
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
                return@register false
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
                        handleApplyStaticIp(wmsContext, targetIp, disableRandomMac, reply)
                    }
                    WirelessAdbBridgeContract.OP_RESTORE_DHCP -> {
                        handleRestoreDhcp(wmsContext, reply)
                    }
                    else -> {
                        writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.UNKNOWN_OP, "op=$op (v=$reqVersion)"))
                    }
                }
            } catch (t: Throwable) {
                HookLogger.warn(
                    module,
                    "wifi_static_ip_bridge_error",
                    "op=$op err=${t.javaClass.simpleName}:${t.message.orEmpty().replace(ADDRESS, "<ip>")}"
                )
                writeActionReply(
                    reply,
                    BridgeReply(WirelessAdbBridgeResult.INTERNAL_ERROR, t.message ?: t.javaClass.simpleName)
                )
            } finally {
                Binder.restoreCallingIdentity(idToken)
            }
            true
        }
        HookLogger.info(module, "wifi_static_ip_bridge_armed", "tx=0x00484757")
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
        val bssid = wifiInfo?.bssid?.takeIf { it.isNotBlank() && it != WirelessAdbKeepAliveStrategy.FALLBACK_BSSID }.orEmpty()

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
        val tlsPort = wirelessPort()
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
                "prefix=${snap.prefixLength} disableRandMac=$disableRandomMac"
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
                "reason=${saveError.debugText}"
            )
            writeActionReply(reply, saveError)
        }
    }

    private fun handleRestoreDhcp(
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
            HookLogger.info(module, "wifi_dhcp_restored")
            writeActionReply(reply, BridgeReply(WirelessAdbBridgeResult.DHCP_RESTORED, snap.ssid))
        } else {
            HookLogger.warn(module, "wifi_dhcp_restore_failed", "reason=${saveError.debugText}")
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
        val targetInt = parseIpv4(targetIp)
            ?: return BridgeReply(WirelessAdbBridgeResult.IP_INVALID)
        val firstOctet = (targetInt ushr 24) and 0xFF
        if (firstOctet == 0 || firstOctet == 127 || firstOctet >= 224) {
            return BridgeReply(WirelessAdbBridgeResult.IP_RESERVED, targetIp)
        }
        val gatewayInt = parseIpv4(gatewayIp)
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

    private companion object {
        /** Left out of the log, which people attach to public issues. */
        val ADDRESS = Regex("""\d{1,3}(\.\d{1,3}){3}""")
        const val RANDOMIZATION_NONE = 0
        const val SAVE_CALLBACK_TIMEOUT_MS = 3000L
    }
}

internal fun readIntSystemProperty(key: String, defaultValue: Int = 0): Int {
    val raw = runCatching {
        val spCls = Class.forName("android.os.SystemProperties")
        val getMethod = spCls.getDeclaredMethod("get", String::class.java, String::class.java).apply {
            isAccessible = true
        }
        (getMethod.invoke(null, key, "") as? String)?.trim().orEmpty()
    }.getOrDefault("")
    return raw.toIntOrNull() ?: defaultValue
}
