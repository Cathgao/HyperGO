package com.eggfine.hypergo.hook.core

import android.os.Binder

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
