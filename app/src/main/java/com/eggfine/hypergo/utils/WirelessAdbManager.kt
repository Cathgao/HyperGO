package com.eggfine.hypergo.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.view.WindowManager
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.hook.rules.framework.WirelessAdbBridgeContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * Snapshot of current Wi-Fi IP / static-IP assignment and Wireless ADB listening ports.
 *
 * When `bridgeReady == true`, values are fetched directly from `system_server` via the
 * zero-root `0x00484757` ("HGW") Binder bridge in `WirelessAdbKeepAliveStrategy`.
 * Before the user performs a soft reboot, `queryState()` automatically degrades to local
 * zero-permission `NetworkInterface` / `ConnectivityManager` / `SystemProperties` fallback
 * and sets `bridgeReady = false`.
 */
data class WifiStaticIpState(
    val bridgeReady: Boolean = false,
    val connected: Boolean = false,
    val ssid: String = "",
    val ip: String = "",
    val prefixLength: Int = 24,
    val gateway: String = "",
    val dns: String = "",
    val isStaticIp: Boolean = false,
    val isDeviceMac: Boolean = false,
    val tlsPort: Int = 0,
    val persistTcpPort: Int = 0,
    val serviceTcpPort: Int = 0,
    val suggestedHighIp: String = "",
    val errorMessage: String = ""
)

data class WirelessAdbActionResult(
    val success: Boolean,
    val message: String
)

/**
 * Thread-safe App-side client for HyperGO Wireless ADB fixed-port (Root) and
 * zero-root static Wi-Fi IP management (`system_server` Binder bridge `0x00484757`).
 */
object WirelessAdbManager {

    private const val UNKNOWN_SSID = "<unknown ssid>"
    private const val BRIDGE_NOT_READY_HINT =
        "系统侧静态 IP 桥接尚未加载，请执行一次软重启后再使用一键固定 IP"

    suspend fun queryState(context: Context): WifiStaticIpState = withContext(Dispatchers.IO) {
        val bridgeState = queryStateViaBridge(context)
        if (bridgeState != null) {
            return@withContext bridgeState
        }
        queryStateLocalFallback(context)
    }

    suspend fun applyStaticIp(
        context: Context,
        targetIp: String,
        disableRandomMac: Boolean = true
    ): WirelessAdbActionResult = withContext(Dispatchers.IO) {
        val trimmed = targetIp.trim()
        if (!isValidIpv4(trimmed)) {
            return@withContext WirelessAdbActionResult(
                success = false,
                message = "请输入合法的 IPv4 地址（例如 10.0.0.250）"
            )
        }
        transactAction(
            context = context,
            op = WirelessAdbBridgeContract.OP_APPLY_STATIC_IP
        ) { data ->
            data.writeString(trimmed)
            data.writeInt(if (disableRandomMac) 1 else 0)
        }
    }

    suspend fun restoreDhcp(context: Context): WirelessAdbActionResult = withContext(Dispatchers.IO) {
        transactAction(
            context = context,
            op = WirelessAdbBridgeContract.OP_RESTORE_DHCP
        )
    }

    suspend fun enableFixedTcpPort(port: Int): WirelessAdbActionResult = withContext(Dispatchers.IO) {
        if (port !in WirelessAdbBridgeContract.VALID_TCP_PORT_MIN..WirelessAdbBridgeContract.VALID_TCP_PORT_MAX) {
            return@withContext WirelessAdbActionResult(
                success = false,
                message = "端口号必须在 ${WirelessAdbBridgeContract.VALID_TCP_PORT_MIN} 至 " +
                    "${WirelessAdbBridgeContract.VALID_TCP_PORT_MAX} 之间"
            )
        }

        val cmd = buildString {
            append("setprop ${WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT} $port && ")
            append("setprop ${WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT} $port && ")
            append("setprop ctl.restart adbd && ")
            append("sleep 0.4 && ")
            append("echo \"PERSIST=\$(getprop ${WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT})\" && ")
            append("echo \"SERVICE=\$(getprop ${WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT})\" && ")
            append("echo \"SVC=\$(getprop init.svc.adbd)\"")
        }

        val res = DiagnosticTools.runRootCommand(cmd)
        if (res.exitCode == DiagnosticTools.EXIT_SU_UNAVAILABLE) {
            return@withContext WirelessAdbActionResult(
                success = false,
                message = res.output.ifBlank { "未获取到 Root 权限，请在 Magisk / KernelSU / APatch 中授予 HyperGO 超级用户权限" }
            )
        }
        if (res.exitCode != 0) {
            val detail = res.output.take(160).takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
            return@withContext WirelessAdbActionResult(
                success = false,
                message = "设置固定端口失败（exit=${res.exitCode}）$detail"
            )
        }

        val persistActual = extractTaggedLine(res.output, "PERSIST=")
        val serviceActual = extractTaggedLine(res.output, "SERVICE=")
        val svcState = extractTaggedLine(res.output, "SVC=")
        val portStr = port.toString()

        if (persistActual == portStr && serviceActual == portStr) {
            val svcNote = if (svcState.isNotBlank()) "，adbd=$svcState" else ""
            WirelessAdbActionResult(
                success = true,
                message = "已固定无线调试端口为 $port（重启后自动保持$svcNote），PC 可直接连接 <IP>:$port"
            )
        } else {
            WirelessAdbActionResult(
                success = false,
                message = "端口复验未匹配（persist=$persistActual, service=$serviceActual），请检查 Root 或 SELinux 状态"
            )
        }
    }

    suspend fun disableFixedTcpPort(): WirelessAdbActionResult = withContext(Dispatchers.IO) {
        val cmd = buildString {
            append("setprop ${WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT} \"\" && ")
            append("setprop ${WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT} -1 && ")
            append("setprop ctl.restart adbd && ")
            append("sleep 0.4 && ")
            append("echo \"PERSIST=\$(getprop ${WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT})\" && ")
            append("echo \"SERVICE=\$(getprop ${WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT})\"")
        }

        val res = DiagnosticTools.runRootCommand(cmd)
        if (res.exitCode == DiagnosticTools.EXIT_SU_UNAVAILABLE) {
            return@withContext WirelessAdbActionResult(
                success = false,
                message = res.output.ifBlank { "未获取到 Root 权限，请在 Magisk / KernelSU / APatch 中授予 HyperGO 超级用户权限" }
            )
        }
        if (res.exitCode != 0) {
            val detail = res.output.take(160).takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
            return@withContext WirelessAdbActionResult(
                success = false,
                message = "关闭固定端口失败（exit=${res.exitCode}）$detail"
            )
        }

        val persistActual = extractTaggedLine(res.output, "PERSIST=")
        val serviceActual = extractTaggedLine(res.output, "SERVICE=")
        val persistCleared = persistActual.isEmpty() || persistActual == "0" || persistActual == "-1"
        val serviceCleared = serviceActual.isEmpty() || serviceActual == "-1" || serviceActual == "0"

        if (persistCleared && serviceCleared) {
            WirelessAdbActionResult(
                success = true,
                message = "已关闭固定 TCP 端口并重启 adbd，已恢复为系统原生无线调试"
            )
        } else {
            WirelessAdbActionResult(
                success = false,
                message = "关闭端口复验未完全清除（persist=$persistActual, service=$serviceActual）"
            )
        }
    }

    fun isValidIpv4(ip: String): Boolean {
        val intVal = parseStrictIpv4ToInt(ip) ?: return false
        val firstOctet = (intVal ushr 24) and 0xFF
        return firstOctet in 1..223 && firstOctet != 127
    }

    fun computeSuggestedHighIp(ip: String, gateway: String, prefixLength: Int): String {
        val baseInt = parseStrictIpv4ToInt(gateway) ?: parseStrictIpv4ToInt(ip) ?: return ""
        val prefix = prefixLength.coerceIn(8, 30)
        val mask = -1 shl (32 - prefix)
        val network = baseInt and mask
        val broadcast = network or mask.inv()
        val gatewayInt = parseStrictIpv4ToInt(gateway)

        // Prefer .250 inside /24 or larger subnets; otherwise pick broadcast - 2 inside the subnet
        val preferred = if (prefix <= 24) {
            (baseInt and 0xFFFFFF00.toInt()) or 250
        } else {
            broadcast - 2
        }

        val candidate = when {
            preferred > network && preferred < broadcast && preferred != gatewayInt -> preferred
            broadcast - 2 > network && broadcast - 2 != gatewayInt -> broadcast - 2
            broadcast - 1 > network && broadcast - 1 != gatewayInt -> broadcast - 1
            network + 2 < broadcast && network + 2 != gatewayInt -> network + 2
            else -> return ""
        }
        return formatIpv4FromInt(candidate)
    }

    private fun queryStateViaBridge(context: Context): WifiStaticIpState? {
        val binder = resolveWindowServiceBinder(context) ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(WirelessAdbBridgeContract.INTERFACE_TOKEN)
            data.writeInt(WirelessAdbBridgeContract.PROTOCOL_VERSION)
            data.writeInt(WirelessAdbBridgeContract.OP_QUERY_CURRENT_WIFI)

            val transacted = runCatching {
                binder.transact(WirelessAdbBridgeContract.TX_CODE_WIFI_STATIC_IP, data, reply, 0)
            }.getOrDefault(false)
            if (!transacted || reply.dataSize() <= 0) {
                return null
            }

            reply.readException()
            val version = reply.readInt()
            if (version != WirelessAdbBridgeContract.PROTOCOL_VERSION) {
                return null
            }
            val ok = reply.readInt() != 0
            val errMsg = reply.readString().orEmpty()
            if (!ok) {
                return WifiStaticIpState(bridgeReady = true, errorMessage = errMsg)
            }

            val connected = reply.readInt() != 0
            val ssid = reply.readString().orEmpty()
            // bssid and netId are carried on the wire for forward-compatible diagnostics
            reply.readString()
            reply.readInt()
            val ip = reply.readString().orEmpty()
            val prefixLength = reply.readInt().takeIf { it in 1..30 } ?: 24
            val gateway = reply.readString().orEmpty()
            val dns1 = reply.readString().orEmpty()
            val dns2 = reply.readString().orEmpty()
            val isStaticIp = reply.readInt() != 0
            val macRand = reply.readInt()
            val tlsPort = reply.readInt().coerceAtLeast(0)
            val persistTcpPort = reply.readInt().coerceAtLeast(0)
            val serviceTcpPort = reply.readInt().coerceAtLeast(0)

            val dnsText = listOf(dns1, dns2).filter { it.isNotBlank() }.joinToString(", ")
            WifiStaticIpState(
                bridgeReady = true,
                connected = connected,
                ssid = ssid,
                ip = ip,
                prefixLength = prefixLength,
                gateway = gateway,
                dns = dnsText,
                isStaticIp = isStaticIp,
                isDeviceMac = macRand == 0,
                tlsPort = tlsPort,
                persistTcpPort = persistTcpPort,
                serviceTcpPort = serviceTcpPort,
                suggestedHighIp = computeSuggestedHighIp(ip, gateway, prefixLength),
                errorMessage = errMsg
            )
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun transactAction(
        context: Context,
        op: Int,
        writeArgs: (Parcel) -> Unit = {}
    ): WirelessAdbActionResult {
        val binder = resolveWindowServiceBinder(context)
            ?: return WirelessAdbActionResult(
                success = false,
                message = "无法连接系统窗口服务，请重启 HyperGO 后重试"
            )

        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(WirelessAdbBridgeContract.INTERFACE_TOKEN)
            data.writeInt(WirelessAdbBridgeContract.PROTOCOL_VERSION)
            data.writeInt(op)
            writeArgs(data)

            val transacted = runCatching {
                binder.transact(WirelessAdbBridgeContract.TX_CODE_WIFI_STATIC_IP, data, reply, 0)
            }.getOrDefault(false)
            if (!transacted || reply.dataSize() <= 0) {
                return WirelessAdbActionResult(
                    success = false,
                    message = BRIDGE_NOT_READY_HINT
                )
            }

            reply.readException()
            val version = reply.readInt()
            if (version != WirelessAdbBridgeContract.PROTOCOL_VERSION) {
                return WirelessAdbActionResult(
                    success = false,
                    message = "系统桥接协议版本不匹配（v=$version），请执行一次软重启"
                )
            }
            val ok = reply.readInt() != 0
            val message = reply.readString().orEmpty().ifBlank {
                if (ok) "操作成功" else "系统侧未返回详情"
            }
            WirelessAdbActionResult(success = ok, message = message)
        } catch (t: Throwable) {
            WirelessAdbActionResult(
                success = false,
                message = "调用系统静态 IP 桥接失败: ${t.message ?: t.javaClass.simpleName}"
            )
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun queryStateLocalFallback(context: Context): WifiStaticIpState {
        var ip = ""
        var prefixLength = 24
        var gateway = ""
        var dns = ""
        var ssid = ""
        var connected = false

        // Best-effort ConnectivityManager / WifiManager read (safe even if app declares zero permissions)
        runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val activeNet = cm?.activeNetwork
            val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                connected = true
                val lp = cm.getLinkProperties(activeNet)
                val la = lp?.linkAddresses?.firstOrNull {
                    it.address is Inet4Address && !it.address.isLoopbackAddress && !it.address.isLinkLocalAddress
                }
                if (la != null) {
                    ip = la.address.hostAddress.orEmpty()
                    prefixLength = la.prefixLength.takeIf { it in 1..30 } ?: 24
                }
                gateway = lp?.routes?.firstOrNull {
                    it.isDefaultRoute && it.gateway is Inet4Address && it.gateway?.isAnyLocalAddress == false
                }?.gateway?.hostAddress.orEmpty()
                dns = lp?.dnsServers
                    ?.filterIsInstance<Inet4Address>()
                    ?.mapNotNull { it.hostAddress }
                    ?.joinToString(", ")
                    .orEmpty()
                val info = caps.transportInfo as? WifiInfo
                ssid = unquoteSsid(info?.ssid.orEmpty())
            }
        }

        if (ssid.isBlank()) {
            runCatching {
                val wm = context.getSystemService(WifiManager::class.java)
                @Suppress("DEPRECATION")
                val info = wm?.connectionInfo
                val candidate = unquoteSsid(info?.ssid.orEmpty())
                if (candidate.isNotBlank()) {
                    ssid = candidate
                }
            }
        }

        // Zero-permission fallback via NetworkInterface for wlan0 IPv4 + prefix length
        if (ip.isBlank()) {
            val ifaceInfo = readLocalWifiInterfaceIpv4()
            if (ifaceInfo != null) {
                ip = ifaceInfo.first
                prefixLength = ifaceInfo.second
                connected = true
            }
        }

        if (gateway.isBlank()) {
            gateway = readStringSystemProperty("dhcp.wlan0.gateway")
        }
        if (dns.isBlank()) {
            val d1 = readStringSystemProperty("net.dns1")
            val d2 = readStringSystemProperty("net.dns2")
            dns = listOf(d1, d2).filter { isValidIpv4(it) }.joinToString(", ")
        }

        val tlsPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_SERVICE_ADB_TLS_PORT)
        val persistTcpPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_PERSIST_ADB_TCP_PORT)
        val serviceTcpPort = readIntSystemProperty(WirelessAdbBridgeContract.PROP_SERVICE_ADB_TCP_PORT)

        return WifiStaticIpState(
            bridgeReady = false,
            connected = connected,
            ssid = ssid,
            ip = ip,
            prefixLength = prefixLength,
            gateway = gateway,
            dns = dns,
            isStaticIp = false,
            isDeviceMac = false,
            tlsPort = tlsPort,
            persistTcpPort = persistTcpPort,
            serviceTcpPort = serviceTcpPort,
            suggestedHighIp = computeSuggestedHighIp(ip, gateway, prefixLength),
            errorMessage = BRIDGE_NOT_READY_HINT
        )
    }

    private fun readLocalWifiInterfaceIpv4(): Pair<String, Int>? {
        return runCatching {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val preferred = interfaces.sortedBy { iface ->
                val name = iface.name.orEmpty().lowercase()
                when {
                    name == "wlan0" -> 0
                    name.startsWith("wlan") -> 1
                    name.startsWith("eth") -> 2
                    else -> 3
                }
            }
            for (iface in preferred) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.orEmpty().lowercase()
                if (!name.startsWith("wlan") && !name.startsWith("eth")) continue
                for (ia in iface.interfaceAddresses) {
                    val addr = ia.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ipStr = addr.hostAddress.orEmpty()
                        val prefix = ia.networkPrefixLength.toInt().takeIf { it in 1..30 } ?: 24
                        if (ipStr.isNotBlank()) {
                            return@runCatching ipStr to prefix
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun resolveWindowServiceBinder(context: Context): IBinder? {
        // Tier 1: android.os.ServiceManager.getService("window") (@UnsupportedAppUsage)
        runCatching {
            val smCls = Class.forName("android.os.ServiceManager")
            val getService = smCls.getDeclaredMethod("getService", String::class.java).apply {
                isAccessible = true
            }
            (getService.invoke(null, WirelessAdbBridgeContract.HOST_SERVICE_NAME) as? IBinder)?.let {
                return it
            }
        }

        // Tier 2: android.view.WindowManagerGlobal.getWindowManagerService().asBinder()
        runCatching {
            val wmgCls = Class.forName("android.view.WindowManagerGlobal")
            val getWms = wmgCls.getDeclaredMethod("getWindowManagerService").apply {
                isAccessible = true
            }
            val iWms = getWms.invoke(null) as? IInterface
            iWms?.asBinder()?.let { return it }
        }

        // Tier 3: traverse WindowManagerImpl -> mGlobal -> sWindowManagerService
        runCatching {
            val wm = context.getSystemService(WindowManager::class.java) ?: return null
            val globalField = wm.javaClass.getDeclaredField("mGlobal").apply { isAccessible = true }
            val globalObj = globalField.get(wm) ?: return null
            val svcField = globalObj.javaClass.getDeclaredField("sWindowManagerService").apply {
                isAccessible = true
            }
            val iWms = svcField.get(null) as? IInterface
            return iWms?.asBinder()
        }
        return null
    }

    private fun readStringSystemProperty(key: String): String {
        return runCatching {
            val spCls = Class.forName("android.os.SystemProperties")
            val getMethod = spCls.getDeclaredMethod("get", String::class.java, String::class.java).apply {
                isAccessible = true
            }
            (getMethod.invoke(null, key, "") as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun readIntSystemProperty(key: String): Int {
        val raw = readStringSystemProperty(key)
        val parsed = raw.toIntOrNull() ?: 0
        return if (parsed > 0) parsed else 0
    }

    private fun extractTaggedLine(output: String, prefix: String): String {
        return output.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.trim()
            .orEmpty()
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

    private fun formatIpv4FromInt(value: Int): String {
        val a = (value ushr 24) and 0xFF
        val b = (value ushr 16) and 0xFF
        val c = (value ushr 8) and 0xFF
        val d = value and 0xFF
        return "$a.$b.$c.$d"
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
}
