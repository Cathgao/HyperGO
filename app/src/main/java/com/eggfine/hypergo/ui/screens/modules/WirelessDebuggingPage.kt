package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoMiuixIcons
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.ActionResult
import com.eggfine.hypergo.ui.screens.ResultText
import com.eggfine.hypergo.ui.designsystem.rememberHyperGoHaptics
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbManager
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun WirelessDebuggingPage(
    config: SystemModulesConfig,
    wifiStaticIpState: WifiStaticIpState = WifiStaticIpState(),
    wirelessAdbBusy: Boolean = false,
    staticIpResult: ActionResult? = null,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem,
    onRefreshWirelessAdb: () -> Unit = {},
    onToggleFixedTcpPort: (Boolean, Int) -> Unit = { _, _ -> },
    onUpdateFixedTcpPortNumber: (Int) -> Unit = {},
    onApplyWifiStaticIp: (String, Boolean) -> Unit = { _, _ -> },
    onRestoreWifiDhcp: () -> Unit = {},
    onForgetStaticIpResult: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onRefreshWirelessAdb()
    }

    var showPortDialog by rememberSaveable { mutableStateOf(false) }
    var showStaticIpSheet by rememberSaveable { mutableStateOf(false) }

    val configuredPort = config.framework.adbFixedTcpPort.coerceIn(1024, 65535)
    val effectiveFixedPort = wifiStaticIpState.serviceTcpPort.takeIf { it in 1024..65535 }
        ?: wifiStaticIpState.persistTcpPort.takeIf { it in 1024..65535 }
        ?: configuredPort
    val fixedPortActive = config.framework.adbFixedTcpPortEnabled ||
        wifiStaticIpState.persistTcpPort in 1024..65535 ||
        wifiStaticIpState.serviceTcpPort in 1024..65535
    val hostIpForSummary = wifiStaticIpState.ip.ifBlank { stringResource(R.string.phone_ip_placeholder) }
    val fixedPortSummary = if (fixedPortActive) {
        stringResource(R.string.fixed_port_listening_summary, hostIpForSummary, effectiveFixedPort)
    } else {
        stringResource(R.string.fixed_port_off_summary)
    }

    val isWifiOnline = wifiStaticIpState.connected || wifiStaticIpState.ip.isNotBlank()
    val staticIpSummary = if (isWifiOnline) {
        val ssidPart = stringResource(R.string.wifi, wifiStaticIpState.ssid.ifBlank { stringResource(R.string.wifi_connected) })
        val ipPart = stringResource(R.string.ip_now, wifiStaticIpState.ip.ifBlank { stringResource(R.string.ip_fetching) })
        val thirdPart = when {
            fixedPortActive -> stringResource(R.string.fixed_port, effectiveFixedPort)
            wifiStaticIpState.tlsPort > 0 -> stringResource(R.string.tls_port, wifiStaticIpState.tlsPort)
            else -> stringResource(R.string.subnet, wifiStaticIpState.prefixLength)
        }
        "$ssidPart | $ipPart | $thirdPart"
    } else {
        stringResource(R.string.static_ip_not_connected_summary)
    }
    val staticIpTrailing = when {
        !isWifiOnline -> stringResource(R.string.not_connected)
        wifiStaticIpState.isStaticIp -> stringResource(R.string.static_ip)
        else -> "DHCP"
    }

    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.always_on_wireless_debugging))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_wireless_debugging_alive),
                    summary = stringResource(R.string.keep_wireless_debugging_alive_summary),
                    checked = config.framework.adbWifiKeepAlive,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(adbWifiKeepAlive = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.start_wireless_debugging_on_boot),
                    summary = stringResource(R.string.start_wireless_debugging_on_boot_summary),
                    checked = config.framework.adbWifiAutoStartOnBoot,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(adbWifiAutoStartOnBoot = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fixed_wireless_debugging_port_root),
                    summary = fixedPortSummary,
                    checked = config.framework.adbFixedTcpPortEnabled,
                    enabled = !wirelessAdbBusy,
                    onCheckedChange = { v -> onToggleFixedTcpPort(v, configuredPort) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.custom_fixed_port),
                    summary = stringResource(R.string.custom_fixed_port_summary),
                    trailingText = configuredPort.toString(),
                    onClick = { if (!wirelessAdbBusy) showPortDialog = true }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.static_ip_current_wifi_no_router),
                    summary = staticIpSummary,
                    trailingText = staticIpTrailing,
                    onClick = {
                        onRefreshWirelessAdb()
                        onForgetStaticIpResult()
                        showStaticIpSheet = true
                    }
                )
            }
        }
    }

    CustomFixedPortDialog(
        show = showPortDialog,
        currentPort = configuredPort,
        busy = wirelessAdbBusy,
        onDismiss = { showPortDialog = false },
        onConfirmPort = { port ->
            onUpdateFixedTcpPortNumber(port)
            showPortDialog = false
        }
    )

    WifiStaticIpSheet(
        show = showStaticIpSheet,
        state = wifiStaticIpState,
        configuredFixedPort = configuredPort,
        fixedPortEnabled = fixedPortActive,
        busy = wirelessAdbBusy,
        result = staticIpResult,
        onDismiss = { showStaticIpSheet = false },
        onRefresh = onRefreshWirelessAdb,
        onApplyStaticIp = onApplyWifiStaticIp,
        onRestoreDhcp = onRestoreWifiDhcp
    )
}

@Composable
private fun CustomFixedPortDialog(
    show: Boolean,
    currentPort: Int,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirmPort: (Int) -> Unit
) {
    val uiStyle = LocalUiStyle.current
    var draft by remember(currentPort) {
        val text = currentPort.toString()
        mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(show) {
        if (show) {
            val text = currentPort.toString()
            draft = TextFieldValue(text, TextRange(0, text.length))
            runCatching { focusRequester.requestFocus() }
        }
    }

    val trimmed = draft.text.trim()
    val parsedPort = trimmed.toIntOrNull()?.takeIf { it in 1024..65535 }
    val showInvalidHint = trimmed.isNotEmpty() && parsedPort == null

    val commit = {
        if (parsedPort != null && !busy) {
            onConfirmPort(parsedPort)
        }
    }

    HyperGoModalDialog(
        show = show,
        title = stringResource(R.string.custom_fixed_port),
        summary = stringResource(R.string.custom_fixed_port_message),
        onDismissRequest = onDismiss,
        content = {
            HyperGoDialogTextField(
                value = draft,
                onValueChange = { next ->
                    val digitsOnly = next.text.filter { it.isDigit() }.take(5)
                    draft = next.copy(
                        text = digitsOnly,
                        selection = TextRange(digitsOnly.length)
                    )
                },
                placeholder = "5555",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                singleLine = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
            if (showInvalidHint) {
                Spacer(Modifier.height(6.dp))
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.port_range_hint),
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.error
                    )
                } else {
                    M3Text(
                        text = stringResource(R.string.port_range_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        actions = {
            HyperGoDialogButton(
                text = stringResource(R.string.restore_5555),
                isPrimary = false,
                enabled = !busy,
                onClick = { onConfirmPort(5555) },
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.cancel),
                isPrimary = false,
                onClick = onDismiss,
                modifier = Modifier.weight(0.9f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                enabled = parsedPort != null && !busy,
                onClick = commit,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

@Composable
private fun WifiStaticIpSheet(
    show: Boolean,
    state: WifiStaticIpState,
    configuredFixedPort: Int,
    fixedPortEnabled: Boolean,
    busy: Boolean,
    result: ActionResult?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onApplyStaticIp: (String, Boolean) -> Unit,
    onRestoreDhcp: () -> Unit
) {
    val uiStyle = LocalUiStyle.current
    val focusManager = LocalFocusManager.current
    var ipDraft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var userEditedIp by rememberSaveable { mutableStateOf(false) }
    var disableRandomMac by rememberSaveable { mutableStateOf(true) }

    // True while the sheet is open, and still true when the screen was built anew below it.
    var isPrepared by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (!show) {
            isPrepared = false
        } else if (!isPrepared) {
            isPrepared = true
            userEditedIp = false
            disableRandomMac = true
            val initial = state.ip
            ipDraft = TextFieldValue(initial, TextRange(initial.length))
        }
    }

    LaunchedEffect(state.ip, show) {
        if (show && !userEditedIp && ipDraft.text.isBlank() && state.ip.isNotBlank()) {
            ipDraft = TextFieldValue(state.ip, TextRange(state.ip.length))
        }
    }

    val trimmedIp = ipDraft.text.trim()
    val isIpValid = WirelessAdbManager.isValidIpv4(trimmedIp)
    val showIpError = trimmedIp.isNotEmpty() && !isIpValid
    val hasWifiConnection = state.connected || state.ip.isNotBlank()
    val canLockStaticIp = !busy && state.bridgeReady && hasWifiConnection && isIpValid
    val canRestoreDhcp = !busy && state.bridgeReady && (state.connected || state.ssid.isNotBlank())

    val ssidDisplay = when {
        state.ssid.isNotBlank() -> state.ssid
        hasWifiConnection -> stringResource(R.string.wifi_connected_unknown_ssid)
        else -> stringResource(R.string.wifi_not_connected)
    }
    val ipWithPrefixDisplay = if (state.ip.isNotBlank()) {
        val modeTag = if (state.isStaticIp) stringResource(R.string.static_ip) else "DHCP"
        stringResource(R.string.ip_with_mode, state.ip, state.prefixLength, modeTag)
    } else {
        stringResource(R.string.not_assigned)
    }
    val gatewayDisplay = state.gateway.ifBlank { stringResource(R.string.unknown) }
    val dnsDisplay = state.dns.ifBlank { stringResource(R.string.same_as_gateway) }
    val macModeDisplay = when {
        !state.bridgeReady -> stringResource(R.string.available_after_soft_reboot)
        state.isDeviceMac -> stringResource(R.string.fixed_device_mac)
        else -> stringResource(R.string.randomized_mac)
    }
    val tlsPortDisplay = if (state.tlsPort > 0) state.tlsPort.toString() else stringResource(R.string.not_running)
    val activeFixedPort = state.serviceTcpPort.takeIf { it in 1024..65535 }
        ?: state.persistTcpPort.takeIf { it in 1024..65535 }
        ?: configuredFixedPort.takeIf { fixedPortEnabled }
    val fixedPortDisplay = if (activeFixedPort != null) stringResource(R.string.value_enabled, activeFixedPort) else stringResource(R.string.state_disabled)
    val suggestedLabel = if (state.suggestedHighIp.isNotBlank()) {
        stringResource(R.string.suggested_high_ip_value, state.suggestedHighIp)
    } else {
        stringResource(R.string.suggested_high_ip)
    }

    val fillIp: (String) -> Unit = { candidate ->
        if (candidate.isNotBlank()) {
            userEditedIp = true
            ipDraft = TextFieldValue(candidate, TextRange(candidate.length))
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            OverlayBottomSheet(
                show = show,
                title = stringResource(R.string.static_ip_current_wifi),
                endAction = {
                    MiuixIconButton(
                        onClick = onDismiss,
                        backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 16.dp,
                        minHeight = 32.dp,
                        minWidth = 32.dp
                    ) {
                        MiuixIcon(
                            imageVector = HyperGoMiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                backgroundColor = MiuixTheme.colorScheme.surface,
                onDismissRequest = onDismiss,
                insideMargin = DpSize(12.dp, 0.dp),
                defaultWindowInsetsPadding = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 20.dp)
                ) {
                    if (!state.bridgeReady) {
                        MiuixCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = CardDefaults.defaultColors(
                                color = MiuixTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            MiuixText(
                                text = stringResource(R.string.static_ip_bridge_not_loaded),
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = stringResource(R.string.static_ip_bridge_not_loaded_summary),
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        colors = CardDefaults.defaultColors()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiuixText(
                                text = stringResource(R.string.current_network),
                                fontSize = MiuixTheme.textStyles.body1.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            MiuixIconButton(
                                onClick = { if (!busy) onRefresh() },
                                enabled = !busy,
                                backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                                cornerRadius = 14.dp,
                                minHeight = 28.dp,
                                minWidth = 28.dp
                            ) {
                                MiuixIcon(
                                    imageVector = HyperGoMiuixIcons.Refresh,
                                    contentDescription = stringResource(R.string.refresh_network_status),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        MiuixKvRow("Wi-Fi (SSID)", ssidDisplay)
                        MiuixKvRow(stringResource(R.string.current_ip_mask), ipWithPrefixDisplay)
                        MiuixKvRow(stringResource(R.string.default_gateway), gatewayDisplay)
                        MiuixKvRow(stringResource(R.string.dns_servers), dnsDisplay)
                        MiuixKvRow(stringResource(R.string.mac_mode), macModeDisplay)
                        MiuixKvRow(stringResource(R.string.native_tls_port), tlsPortDisplay)
                        MiuixKvRow(stringResource(R.string.fixed_tcp_port), fixedPortDisplay)
                    }

                    Spacer(Modifier.height(10.dp))

                    HyperGoDialogTextField(
                        value = ipDraft,
                        onValueChange = { next ->
                            userEditedIp = true
                            ipDraft = next
                        },
                        placeholder = stringResource(R.string.static_ip_current_wifi_hint),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true
                    )

                    if (showIpError) {
                        Spacer(Modifier.height(4.dp))
                        MiuixText(
                            text = stringResource(R.string.enter_valid_lan_ipv4_address),
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiuixQuickFillChip(
                            text = stringResource(R.string.use_current_ip),
                            enabled = state.ip.isNotBlank(),
                            onClick = { fillIp(state.ip) }
                        )
                        MiuixQuickFillChip(
                            text = suggestedLabel,
                            enabled = state.suggestedHighIp.isNotBlank(),
                            onClick = { fillIp(state.suggestedHighIp) }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.defaultColors()
                    ) {
                        SwitchPreference(
                            checked = disableRandomMac,
                            onCheckedChange = { disableRandomMac = it },
                            title = stringResource(R.string.also_turn_off_randomized_mac),
                            summary = stringResource(R.string.also_turn_off_randomized_mac_summary)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    if (result != null) ResultText(result, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiuixTextButton(
                            text = stringResource(R.string.restore_dhcp),
                            enabled = canRestoreDhcp,
                            onClick = {
                                focusManager.clearFocus()
                                onRestoreDhcp()
                            },
                            colors = ButtonDefaults.textButtonColors(),
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        MiuixTextButton(
                            text = stringResource(R.string.lock_static_ip),
                            enabled = canLockStaticIp,
                            onClick = {
                                focusManager.clearFocus()
                                onApplyStaticIp(trimmedIp, disableRandomMac)
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.weight(1.25f)
                        )
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            if (!show) return
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { M3Text(text = stringResource(R.string.static_ip_current_wifi)) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (!state.bridgeReady) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    M3Text(
                                        text = stringResource(R.string.static_ip_bridge_not_loaded),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    M3Text(
                                        text = stringResource(R.string.static_ip_bridge_not_loaded_summary),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    M3Text(
                                        text = stringResource(R.string.current_network),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    M3IconButton(
                                        onClick = { if (!busy) onRefresh() },
                                        enabled = !busy,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        M3Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.refresh_network_status),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                M3KvRow("Wi-Fi (SSID)", ssidDisplay)
                                M3KvRow(stringResource(R.string.current_ip_mask), ipWithPrefixDisplay)
                                M3KvRow(stringResource(R.string.default_gateway), gatewayDisplay)
                                M3KvRow(stringResource(R.string.dns_servers), dnsDisplay)
                                M3KvRow(stringResource(R.string.mac_mode), macModeDisplay)
                                M3KvRow(stringResource(R.string.native_tls_port), tlsPortDisplay)
                                M3KvRow(stringResource(R.string.fixed_tcp_port), fixedPortDisplay)
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        HyperGoDialogTextField(
                            value = ipDraft,
                            onValueChange = { next ->
                                userEditedIp = true
                                ipDraft = next
                            },
                            placeholder = stringResource(R.string.static_ip_current_wifi_hint),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            singleLine = true
                        )

                        if (showIpError) {
                            Spacer(Modifier.height(4.dp))
                            M3Text(
                                text = stringResource(R.string.enter_valid_lan_ipv4_address),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = { fillIp(state.ip) },
                                enabled = state.ip.isNotBlank(),
                                label = { M3Text(text = stringResource(R.string.use_current_ip), style = MaterialTheme.typography.labelMedium) }
                            )
                            AssistChip(
                                onClick = { fillIp(state.suggestedHighIp) },
                                enabled = state.suggestedHighIp.isNotBlank(),
                                label = { M3Text(text = suggestedLabel, style = MaterialTheme.typography.labelMedium) }
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { disableRandomMac = !disableRandomMac }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                M3Text(
                                    text = stringResource(R.string.also_turn_off_randomized_mac),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                M3Text(
                                    text = stringResource(R.string.disable_random_mac_summary_short),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            val haptics = rememberHyperGoHaptics()
                            M3Switch(
                                checked = disableRandomMac,
                                onCheckedChange = {
                                    haptics.switch(it)
                                    disableRandomMac = it
                                }
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        if (result != null) ResultText(result, Modifier.padding(bottom = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            M3FilledTonalButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onRestoreDhcp()
                                },
                                enabled = canRestoreDhcp,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                M3Text(text = stringResource(R.string.restore_dhcp))
                            }
                            M3Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onApplyStaticIp(trimmedIp, disableRandomMac)
                                },
                                enabled = canLockStaticIp,
                                modifier = Modifier.weight(1.25f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                M3Text(text = stringResource(R.string.lock_static_ip))
                            }
                        }
                    }
                },
                confirmButton = {
                    M3TextButton(onClick = onDismiss) {
                        M3Text(text = stringResource(R.string.close))
                    }
                }
            )
        }
    }
}

@Composable
private fun MiuixKvRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiuixText(
            text = label,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Spacer(Modifier.width(12.dp))
        MiuixText(
            text = value,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun M3KvRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        M3Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MiuixQuickFillChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    MiuixCard(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
        cornerRadius = 10.dp,
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.secondaryContainer
        )
    ) {
        MiuixText(
            text = text,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            fontWeight = FontWeight.Medium,
            color = if (enabled) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.disabledOnSurface
            }
        )
    }
}
