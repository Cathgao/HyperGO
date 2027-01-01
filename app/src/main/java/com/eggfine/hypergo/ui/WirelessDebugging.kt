package com.eggfine.hypergo.ui

import android.app.Application
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.RootRestartHelper
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbActionResult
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
    private val showMessage: (String) -> Unit,
    /** Shows why an import, a reset or an undo could not open, move or close the fixed port. */
    private val showPortFailure: (WirelessAdbActionResult) -> Unit,
    /** Opens this port for good, or closes the fixed port without one. */
    private val switchPort: suspend (Int?) -> WirelessAdbActionResult = { port ->
        if (port != null) WirelessAdbManager.enableFixedTcpPort(port) else WirelessAdbManager.disableFixedTcpPort()
    },
    private val readSystem: suspend () -> WifiStaticIpState = { WirelessAdbManager.queryState(app) },
    /** Keeps this address for the current Wi-Fi, or leaves it to the router again without one. */
    private val changeStaticIp: suspend (String?, Boolean) -> WirelessAdbActionResult = { ip, disableRandomMac ->
        if (ip != null) WirelessAdbManager.applyStaticIp(app, ip, disableRandomMac) else WirelessAdbManager.restoreDhcp(app)
    }
) {
    private val _wifiStaticIpState = MutableStateFlow(WifiStaticIpState())
    val wifiStaticIpState: StateFlow<WifiStaticIpState> = _wifiStaticIpState.asStateFlow()

    private val _wirelessAdbBusy = MutableStateFlow(false)
    val wirelessAdbBusy: StateFlow<Boolean> = _wirelessAdbBusy.asStateFlow()

    private val _staticIpResult = MutableStateFlow<ActionResult?>(null)
    /** How the last change of the address ended; `null` while one runs. */
    val staticIpResult: StateFlow<ActionResult?> = _staticIpResult.asStateFlow()

    private var isSyncingPort = false

    fun refreshWirelessAdbState() {
        scope.launch {
            val wasBusy = _wirelessAdbBusy.value
            val snapshot = withContext(Dispatchers.IO) { readSystem() }
            _wifiStaticIpState.value = snapshot
            // What was read while a command runs may be the port from before it.
            if (wasBusy || _wirelessAdbBusy.value) return@launch
            snapshot.fixedPort?.let { saveFixedPort(enabled = true, port = it) }
        }
    }

    /** The port that the system opens on every start, or else has open now. */
    private val WifiStaticIpState.fixedPort: Int?
        get() = persistTcpPort.takeIf { it in 1024..65535 } ?: serviceTcpPort.takeIf { it in 1024..65535 }

    private val FrameworkCoreConfig.openPort: Int? get() = adbFixedTcpPort.takeIf { adbFixedTcpPortEnabled }

    private fun saveFixedPort(enabled: Boolean, port: Int) {
        val system = localState.value.system
        val framework = system.framework.copy(adbFixedTcpPortEnabled = enabled, adbFixedTcpPort = port)
        if (framework == system.framework) return
        val updated = system.copy(framework = framework)
        prefs.saveSystemConfig(updated)
        localState.value = localState.value.copy(system = updated)
    }

    /** Not for what is only read from the system, as a computer may have opened that port. */
    private fun chooseFixedPort(enabled: Boolean, port: Int) {
        val before = localState.value.system
        saveFixedPort(enabled, port)
        if (localState.value.system == before) return
        prefs.hasChangedSettings = true
        localState.value = localState.value.copy(hasChangedSettings = true)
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
                val res = withContext(Dispatchers.IO) { switchPort(clampedPort.takeIf { enabled }) }
                if (res.success) {
                    chooseFixedPort(enabled, clampedPort)
                    _wifiStaticIpState.value = withContext(Dispatchers.IO) { readSystem() }
                } else if (res.isRootDenied) {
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
        if (localState.value.system.framework.adbFixedTcpPortEnabled) {
            // Saves the number once the system listens on it.
            setFixedTcpPortEnabled(enabled = true, port = port)
        } else {
            chooseFixedPort(enabled = false, port = port)
            showMessage(HyperGoApp.str(R.string.fixed_port_set_it_takes_effect, port))
        }
    }

    fun applyCurrentWifiStaticIp(targetIp: String, disableRandomMac: Boolean) =
        changeAddress { changeStaticIp(targetIp, disableRandomMac) }

    fun restoreCurrentWifiDhcp() = changeAddress { changeStaticIp(null, false) }

    /** The sheet shows the result. The message is for who has closed it in the meantime. */
    private fun changeAddress(change: suspend () -> WirelessAdbActionResult) {
        if (_wirelessAdbBusy.value) return
        _wirelessAdbBusy.value = true
        _staticIpResult.value = null
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) { change() }
                _wifiStaticIpState.value = withContext(Dispatchers.IO) { readSystem() }
                _staticIpResult.value = ActionResult(res.message, res.success)
                showMessage(res.message)
            } finally {
                _wirelessAdbBusy.value = false
            }
        }
    }

    /** For a sheet that opens again. */
    fun forgetStaticIpResult() {
        _staticIpResult.value = null
    }

    /**
     * Opens, moves or closes the fixed debugging port after an import or a reset, or an undo of one, changed it. If that
     * fails, the settings go back to the port that is open.
     */
    fun syncFixedPort(before: FrameworkCoreConfig) {
        val after = localState.value.system.framework
        if (before.openPort == after.openPort) return
        // refreshWirelessAdbState() turns the switch on when a computer opened a port. Neither a new number nor the undo
        // of a reset must make that one permanent: the user never agreed to it. An import has asked before.
        if (after.adbFixedTcpPortEnabled && !prefs.isRiskAccepted(RiskySetting.FIXED_DEBUG_PORT.name)) {
            if (!before.adbFixedTcpPortEnabled) {
                saveFixedPort(enabled = false, port = after.adbFixedTcpPort)
                askAboutRisk(RiskySetting.FIXED_DEBUG_PORT) {
                    val now = localState.value.system.framework
                    saveFixedPort(enabled = true, port = after.adbFixedTcpPort)
                    syncFixedPort(now)
                }
            }
            return
        }
        // The command may wait for the root manager. What is changed or undone in the meantime is its next round.
        if (isSyncingPort) return
        isSyncingPort = true
        _wirelessAdbBusy.value = true
        scope.launch {
            try {
                var open = before.openPort
                while (true) {
                    val wanted = localState.value.system.framework.openPort
                    if (wanted == open) break
                    val res = withContext(Dispatchers.IO) { switchPort(wanted) }
                    val latest = withContext(Dispatchers.IO) { readSystem() }
                    _wifiStaticIpState.value = latest
                    open = when {
                        res.success -> wanted
                        // Only the system can tell for sure that none is open.
                        latest.bridgeReady && latest.errorMessage.isBlank() -> latest.fixedPort
                        else -> latest.fixedPort ?: open
                    }
                    val now = localState.value.system.framework
                    if (!res.success && now.openPort == wanted) {
                        saveFixedPort(enabled = open != null, port = open ?: now.adbFixedTcpPort)
                        // Without root access nothing ran, and nothing had to if the port was like this already.
                        if (open != wanted || !res.isRootDenied) showPortFailure(res)
                        break
                    }
                }
            } finally {
                isSyncingPort = false
                _wirelessAdbBusy.value = false
            }
        }
    }
}
