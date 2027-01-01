package com.eggfine.hypergo.ui

import android.app.Application
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.RootRestartHelper
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Debugging over Wi-Fi: the fixed port, and the static address of the current Wi-Fi so that the port stays reachable. */
internal class WirelessDebugging(
    private val app: Application,
    private val scope: CoroutineScope,
    private val localState: MutableStateFlow<HyperGoUiState>,
    private val prefs: HyperGoPreferences,
    private val askAboutRisk: (RiskySetting, () -> Unit) -> Unit,
    private val showMessage: (String) -> Unit
) {
    private val _wifiStaticIpState = MutableStateFlow(WifiStaticIpState())
    val wifiStaticIpState: StateFlow<WifiStaticIpState> = _wifiStaticIpState.asStateFlow()

    private val _wirelessAdbBusy = MutableStateFlow(false)
    val wirelessAdbBusy: StateFlow<Boolean> = _wirelessAdbBusy.asStateFlow()

    fun refreshWirelessAdbState() {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                WirelessAdbManager.queryState(app)
            }
            _wifiStaticIpState.value = snapshot
            val liveFixedPort = snapshot.persistTcpPort.takeIf { it in 1024..65535 }
                ?: snapshot.serviceTcpPort.takeIf { it in 1024..65535 }
            if (liveFixedPort != null) {
                val curFw = localState.value.system.framework
                if (!curFw.adbFixedTcpPortEnabled || curFw.adbFixedTcpPort != liveFixedPort) {
                    val updated = localState.value.system.copy(
                        framework = curFw.copy(
                            adbFixedTcpPortEnabled = true,
                            adbFixedTcpPort = liveFixedPort
                        )
                    )
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                }
            }
        }
    }

    fun setFixedTcpPortEnabled(enabled: Boolean, port: Int) {
        if (_wirelessAdbBusy.value) return
        if (enabled && !prefs.isRiskAccepted(RiskySetting.FIXED_DEBUG_PORT.name)) {
            askAboutRisk(RiskySetting.FIXED_DEBUG_PORT) { setFixedTcpPortEnabled(enabled = true, port = port) }
            return
        }
        val clampedPort = port.coerceIn(1024, 65535)
        _wirelessAdbBusy.value = true
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    if (enabled) {
                        WirelessAdbManager.enableFixedTcpPort(clampedPort)
                    } else {
                        WirelessAdbManager.disableFixedTcpPort()
                    }
                }
                if (res.success) {
                    val updated = localState.value.system.let { cur ->
                        cur.copy(
                            framework = cur.framework.copy(
                                adbFixedTcpPortEnabled = enabled,
                                adbFixedTcpPort = clampedPort
                            )
                        )
                    }
                    prefs.saveSystemConfig(updated)
                    localState.value = localState.value.copy(system = updated)
                    val latest = withContext(Dispatchers.IO) {
                        WirelessAdbManager.queryState(app)
                    }
                    _wifiStaticIpState.value = latest
                } else if (res.message.contains("Root")) {
                    localState.value = localState.value.copy(
                        installedRootManager = RootRestartHelper.detectInstalledRootManager(app),
                        needsRootAuthPrompt = true,
                        canRebootInstead = false
                    )
                }
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun updateFixedTcpPortNumber(port: Int) {
        if (port !in 1024..65535) {
            showMessage(HyperGoApp.str(R.string.port_range_error))
            return
        }
        val curFw = localState.value.system.framework
        val updated = localState.value.system.copy(
            framework = curFw.copy(adbFixedTcpPort = port)
        )
        prefs.saveSystemConfig(updated)
        localState.value = localState.value.copy(system = updated)
        if (curFw.adbFixedTcpPortEnabled) {
            setFixedTcpPortEnabled(enabled = true, port = port)
        } else {
            showMessage(HyperGoApp.str(R.string.fixed_port_set_it_takes_effect, port))
        }
    }

    fun applyCurrentWifiStaticIp(targetIp: String, disableRandomMac: Boolean) {
        if (_wirelessAdbBusy.value) return
        _wirelessAdbBusy.value = true
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.applyStaticIp(app, targetIp, disableRandomMac)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(app)
                }
                _wifiStaticIpState.value = latest
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    fun restoreCurrentWifiDhcp() {
        if (_wirelessAdbBusy.value) return
        _wirelessAdbBusy.value = true
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    WirelessAdbManager.restoreDhcp(app)
                }
                val latest = withContext(Dispatchers.IO) {
                    WirelessAdbManager.queryState(app)
                }
                _wifiStaticIpState.value = latest
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    /** Opens, moves or closes the fixed debugging port after an import or a reset, or an undo of one, changed it. */
    fun syncFixedPort(before: FrameworkCoreConfig) {
        val after = localState.value.system.framework
        fun openPort(config: FrameworkCoreConfig) = config.adbFixedTcpPort.takeIf { config.adbFixedTcpPortEnabled }
        if (openPort(before) == openPort(after)) return
        // refreshWirelessAdbState() turns the switch on when a computer opened a port. A new number alone must not make
        // that one permanent: the user never agreed to it.
        val onlyMoves = before.adbFixedTcpPortEnabled && after.adbFixedTcpPortEnabled
        if (onlyMoves && !prefs.isRiskAccepted(RiskySetting.FIXED_DEBUG_PORT.name)) return
        scope.launch {
            _wifiStaticIpState.value = withContext(Dispatchers.IO) {
                if (after.adbFixedTcpPortEnabled) {
                    WirelessAdbManager.enableFixedTcpPort(after.adbFixedTcpPort)
                } else {
                    WirelessAdbManager.disableFixedTcpPort()
                }
                WirelessAdbManager.queryState(app)
            }
        }
    }
}
