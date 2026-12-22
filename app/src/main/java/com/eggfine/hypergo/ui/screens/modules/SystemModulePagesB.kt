package com.eggfine.hypergo.ui.screens.modules

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.SettingsAndStorageConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbManager
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun CorePatchAndInstallPage(
    config: FrameworkCoreConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((FrameworkCoreConfig) -> FrameworkCoreConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_corepatch))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_apk_digest_verification),
                    summary = stringResource(R.string.disable_apk_digest_verification_summary),
                    checked = config.corePatchDisableDigestVerify,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchDisableDigestVerify = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_downgrade_installs),
                    summary = stringResource(R.string.allow_downgrade_installs_summary),
                    checked = config.corePatchAllowDowngrade,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchAllowDowngrade = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_installs_with_different_signature),
                    summary = stringResource(R.string.allow_installs_with_different_signature_summary),
                    checked = config.corePatchAllowMismatchedSign,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchAllowMismatchedSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_permission_and_shared_signature_checks),
                    summary = stringResource(R.string.bypass_permission_and_shared_signature_checks_summary),
                    checked = config.corePatchBypassPermissionSign,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchBypassPermissionSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_low_target_sdk_limit),
                    summary = stringResource(R.string.remove_low_target_sdk_limit_summary),
                    checked = config.corePatchBypassMinSdk,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchBypassMinSdk = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_installs_and_default_links))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.use_native_android_installer),
                    summary = stringResource(R.string.use_native_android_installer_summary),
                    checked = config.useNativePackageInstaller,
                    onCheckedChange = { v -> onUpdate { it.copy(useNativePackageInstaller = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_uninstalling_or_clearing_protected_system),
                    summary = stringResource(R.string.allow_uninstalling_or_clearing_protected_system_summary),
                    checked = config.allowUninstallProtectedApps,
                    onCheckedChange = { v -> onUpdate { it.copy(allowUninstallProtectedApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_adb_and_shell_install_checks),
                    summary = stringResource(R.string.bypass_adb_and_shell_install_checks_summary),
                    checked = config.bypassShellInstallCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassShellInstallCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_forced_app_link_domain_verification),
                    summary = stringResource(R.string.disable_forced_app_link_domain_verification_summary),
                    checked = config.disableDomainVerification,
                    onCheckedChange = { v -> onUpdate { it.copy(disableDomainVerification = v) } }
                )
            }
        }
    }
}

@Composable
fun DisplayAndSecurityPage(
    config: FrameworkCoreConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((FrameworkCoreConfig) -> FrameworkCoreConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.window_security_and_redirect_limits))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_screenshots_and_recording_on_protected),
                    summary = stringResource(R.string.allow_screenshots_and_recording_on_protected_summary),
                    checked = config.disableFlagSecure,
                    onCheckedChange = { v -> onUpdate { it.copy(disableFlagSecure = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_72_hour_lock_screen_password),
                    summary = stringResource(R.string.disable_72_hour_lock_screen_password_summary),
                    checked = config.disableStrongAuthTimeout,
                    onCheckedChange = { v -> onUpdate { it.copy(disableStrongAuthTimeout = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_displaying_over_other_apps_notifications),
                    summary = stringResource(R.string.hide_displaying_over_other_apps_notifications_summary),
                    checked = config.hideOverlayAlertNotification,
                    onCheckedChange = { v -> onUpdate { it.copy(hideOverlayAlertNotification = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_forced_jumps_xiaomi_app_store),
                    summary = stringResource(R.string.stop_forced_jumps_xiaomi_app_store_summary),
                    checked = config.stopForceMiStoreAndDownload,
                    onCheckedChange = { v -> onUpdate { it.copy(stopForceMiStoreAndDownload = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.display_rotation_and_dark_mode))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_360_screen_rotation),
                    summary = stringResource(R.string.allow_360_screen_rotation_summary),
                    checked = config.allowAllRotations,
                    onCheckedChange = { v -> onUpdate { it.copy(allowAllRotations = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.rotation_suggestion_button_in_corner),
                    options = listOf(stringResource(R.string.system_default), stringResource(R.string.force_on), stringResource(R.string.force_off)),
                    selectedIndex = config.rotationSuggestionMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(rotationSuggestionMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.force_advanced_materials_everywhere),
                    summary = stringResource(R.string.force_advanced_materials_everywhere_summary),
                    checked = config.forceAdvancedTextureBlur,
                    onCheckedChange = { v -> onUpdate { it.copy(forceAdvancedTextureBlur = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_forced_dark_mode_allowlist),
                    summary = stringResource(R.string.unlock_forced_dark_mode_allowlist_summary),
                    checked = config.unlockForceDarkWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockForceDarkWhitelist = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.fine_media_volume_control))
            HyperGoCard {
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_media_volume_steps),
                    value = config.customMediaVolumeSteps.toFloat(),
                    valueRange = 0f..60f,
                    defaultValue = 0f,
                    unitSuffix = stringResource(R.string.unit_steps),
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val steps = raw.roundToInt()
                        if (steps < 15) stringResource(R.string.system_default) else stringResource(R.string.value_steps, steps)
                    },
                    onLiveValueChange = { raw ->
                        val steps = raw.roundToInt()
                        val normalized = if (steps < 8) 0 else steps.coerceIn(15, 60)
                        onUpdate { it.copy(customMediaVolumeSteps = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val steps = raw.roundToInt()
                        val normalized = if (steps < 8) 0 else steps.coerceIn(15, 60)
                        onUpdate { it.copy(customMediaVolumeSteps = normalized) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_high_volume_warning),
                    summary = stringResource(R.string.disable_high_volume_warning_summary),
                    checked = config.disableHighVolumeWarning,
                    onCheckedChange = { v -> onUpdate { it.copy(disableHighVolumeWarning = v) } }
                )
            }
        }
    }
}

@Composable
fun BackgroundAndThermalPage(
    config: FrameworkCoreConfig,
    wifiStaticIpState: WifiStaticIpState = WifiStaticIpState(),
    wirelessAdbBusy: Boolean = false,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((FrameworkCoreConfig) -> FrameworkCoreConfig) -> Unit,
    onRefreshWirelessAdb: () -> Unit = {},
    onToggleFixedTcpPort: (Boolean, Int) -> Unit = { _, _ -> },
    onUpdateFixedTcpPortNumber: (Int) -> Unit = {},
    onApplyWifiStaticIp: (String, Boolean) -> Unit = { _, _ -> },
    onRestoreWifiDhcp: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onRefreshWirelessAdb()
    }

    var showPortDialog by remember { mutableStateOf(false) }
    var showStaticIpSheet by remember { mutableStateOf(false) }

    val configuredPort = config.adbFixedTcpPort.coerceIn(1024, 65535)
    val effectiveFixedPort = wifiStaticIpState.serviceTcpPort.takeIf { it in 1024..65535 }
        ?: wifiStaticIpState.persistTcpPort.takeIf { it in 1024..65535 }
        ?: configuredPort
    val fixedPortActive = config.adbFixedTcpPortEnabled ||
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

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.always_on_wireless_debugging))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_wireless_debugging_alive),
                    summary = stringResource(R.string.keep_wireless_debugging_alive_summary),
                    checked = config.adbWifiKeepAlive,
                    onCheckedChange = { v -> onUpdate { it.copy(adbWifiKeepAlive = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.start_wireless_debugging_on_boot),
                    summary = stringResource(R.string.start_wireless_debugging_on_boot_summary),
                    checked = config.adbWifiAutoStartOnBoot,
                    onCheckedChange = { v -> onUpdate { it.copy(adbWifiAutoStartOnBoot = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fixed_wireless_debugging_port_root),
                    summary = fixedPortSummary,
                    checked = config.adbFixedTcpPortEnabled,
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
                        showStaticIpSheet = true
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.thermal_brightness_and_charging_protection))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_thermal_process_kills_and_frame),
                    summary = stringResource(R.string.remove_thermal_process_kills_and_frame_summary),
                    checked = config.disableThermalKillAndLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(disableThermalKillAndLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_automatic_background_kills),
                    summary = stringResource(R.string.stop_automatic_background_kills_summary),
                    checked = config.disableBackgroundAutoKill,
                    onCheckedChange = { v -> onUpdate { it.copy(disableBackgroundAutoKill = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.stop_non_thermal_screen_dimming),
                    summary = stringResource(R.string.stop_non_thermal_screen_dimming_summary),
                    checked = config.disableNonThermalDimming,
                    onCheckedChange = { v -> onUpdate { it.copy(disableNonThermalDimming = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_navigation_charging_limit),
                    summary = stringResource(R.string.remove_navigation_charging_limit_summary),
                    checked = config.unlockNavChargingCutoff,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNavChargingCutoff = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.clipboard_and_wake_up_tuning))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_clipboard_paste_notices),
                    summary = stringResource(R.string.hide_clipboard_paste_notices_summary),
                    checked = config.disableClipboardToast,
                    onCheckedChange = { v -> onUpdate { it.copy(disableClipboardToast = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.packages_allowed_read_clipboard_in_background),
                    value = config.bgClipboardReadWhitelist,
                    placeholder = stringResource(R.string.packages_allowed_read_clipboard_in_background_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(bgClipboardReadWhitelist = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_background_wake_up_chain_tracking),
                    summary = stringResource(R.string.disable_background_wake_up_chain_tracking_summary),
                    checked = config.disableWakePathTrack,
                    onCheckedChange = { v -> onUpdate { it.copy(disableWakePathTrack = v) } }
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
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onApplyStaticIp: (String, Boolean) -> Unit,
    onRestoreDhcp: () -> Unit
) {
    val uiStyle = LocalUiStyle.current
    val focusManager = LocalFocusManager.current
    var ipDraft by remember { mutableStateOf(TextFieldValue("")) }
    var userEditedIp by remember { mutableStateOf(false) }
    var disableRandomMac by remember { mutableStateOf(true) }

    LaunchedEffect(show) {
        if (show) {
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
                            imageVector = MiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(16.dp)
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
                                    imageVector = MiuixIcons.Refresh,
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
                            M3Switch(
                                checked = disableRandomMac,
                                onCheckedChange = { disableRandomMac = it }
                            )
                        }

                        Spacer(Modifier.height(10.dp))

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

@Composable
fun GestureAndNavPage(
    config: GestureNavConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((GestureNavConfig) -> GestureNavConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.gesture_bar_full_screen_and_floating))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_bottom_gesture_bar),
                    summary = stringResource(R.string.hide_bottom_gesture_bar_summary),
                    checked = config.hideGestureBar,
                    onCheckedChange = { v -> onUpdate { it.copy(hideGestureBar = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_floating_window_gesture_bar),
                    summary = stringResource(R.string.hide_floating_window_gesture_bar_summary),
                    checked = config.hideFreeformGestureBar,
                    onCheckedChange = { v -> onUpdate { it.copy(hideFreeformGestureBar = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_navigation_bar_height),
                    value = config.customNavBarHeightDp.toFloat(),
                    valueRange = 0f..48f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val dpVal = raw.roundToInt()
                        if (dpVal < 8) stringResource(R.string.system_default) else "$dpVal dp"
                    },
                    onLiveValueChange = { raw ->
                        val dpVal = raw.roundToInt()
                        val normalized = if (dpVal < 4) 0 else dpVal.coerceIn(8, 48)
                        onUpdate { it.copy(customNavBarHeightDp = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val dpVal = raw.roundToInt()
                        val normalized = if (dpVal < 4) 0 else dpVal.coerceIn(8, 48)
                        onUpdate { it.copy(customNavBarHeightDp = normalized) }
                    }
                )
                if (!config.hideGestureBar) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.custom_gesture_bar_size_and_opacity),
                        checked = config.customGestureBarSize,
                        onCheckedChange = { v -> onUpdate { it.copy(customGestureBarSize = v) } }
                    )
                    if (config.customGestureBarSize) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_width),
                            value = config.gestureBarWidthScale * 100f,
                            valueRange = 40f..180f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate {
                                    it.copy(gestureBarWidthScale = (pct.roundToInt() / 100f).coerceIn(0.4f, 1.8f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate {
                                    it.copy(gestureBarWidthScale = (pct.roundToInt() / 100f).coerceIn(0.4f, 1.8f))
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_thickness),
                            value = config.gestureBarHeightScale * 100f,
                            valueRange = 50f..220f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate {
                                    it.copy(gestureBarHeightScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.2f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate {
                                    it.copy(gestureBarHeightScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.2f))
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_opacity),
                            value = config.gestureBarAlpha * 100f,
                            valueRange = 10f..100f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate {
                                    it.copy(gestureBarAlpha = (pct.roundToInt() / 100f).coerceIn(0.1f, 1.0f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate {
                                    it.copy(gestureBarAlpha = (pct.roundToInt() / 100f).coerceIn(0.1f, 1.0f))
                                }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.custom_gesture_bar_colors),
                        summary = stringResource(R.string.custom_gesture_bar_colors_summary),
                        checked = config.customGestureBarColorEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(customGestureBarColorEnabled = v) } }
                    )
                    if (config.customGestureBarColorEnabled) {
                        HyperGoDivider()
                        HyperGoTextInputItem(
                            title = stringResource(R.string.gesture_bar_color_on_dark_backgrounds),
                            value = config.gestureBarLightColorHex,
                            placeholder = "#FFFFFF",
                            onValueConfirm = { v ->
                                onUpdate { it.copy(gestureBarLightColorHex = v.trim().ifBlank { "#FFFFFF" }) }
                            }
                        )
                        HyperGoDivider()
                        HyperGoTextInputItem(
                            title = stringResource(R.string.gesture_bar_color_on_light_backgrounds),
                            value = config.gestureBarDarkColorHex,
                            placeholder = "#000000",
                            onValueConfirm = { v ->
                                onUpdate { it.copy(gestureBarDarkColorHex = v.trim().ifBlank { "#000000" }) }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.back_gesture_area_and_haptics))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_edge_back_in_landscape_full),
                    summary = stringResource(R.string.disable_edge_back_in_landscape_full_summary),
                    checked = config.disableEdgeBackInLandscape,
                    onCheckedChange = { v -> onUpdate { it.copy(disableEdgeBackInLandscape = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fix_predictive_back_triggering_too_early),
                    summary = stringResource(R.string.fix_predictive_back_triggering_too_early_summary),
                    checked = config.fixPredictiveBackTravel,
                    onCheckedChange = { v -> onUpdate { it.copy(fixPredictiveBackTravel = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.back_gesture_haptics),
                    options = listOf(stringResource(R.string.system_default), stringResource(R.string.crisp_enhanced_feedback), stringResource(R.string.no_haptics)),
                    selectedIndex = config.backGestureHapticMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(backGestureHapticMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.custom_back_gesture_area),
                    summary = stringResource(R.string.custom_back_gesture_area_summary),
                    checked = config.customBackGestureZone,
                    onCheckedChange = { v -> onUpdate { it.copy(customBackGestureZone = v) } }
                )
                if (config.customBackGestureZone) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.edge_trigger_width),
                        value = config.backGestureWidthScale * 100f,
                        valueRange = 50f..200f,
                        defaultValue = 100f,
                        unitSuffix = "%",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onLiveValueChange = { pct ->
                            onUpdate {
                                it.copy(backGestureWidthScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.0f))
                            }
                        },
                        onValueChangeFinished = { pct ->
                            onUpdate {
                                it.copy(backGestureWidthScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.0f))
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.inactive_area_at_top),
                        value = config.backGestureTopLimitRatio * 100f,
                        valueRange = 0f..60f,
                        defaultValue = 0f,
                        unitSuffix = "%",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = {
                            val p = it.roundToInt()
                            if (p == 0) stringResource(R.string.value_none_0_percent) else stringResource(R.string.value_top_percent, p)
                        },
                        onLiveValueChange = { pct ->
                            onUpdate {
                                it.copy(backGestureTopLimitRatio = (pct.roundToInt() / 100f).coerceIn(0.0f, 0.6f))
                            }
                        },
                        onValueChangeFinished = { pct ->
                            onUpdate {
                                it.copy(backGestureTopLimitRatio = (pct.roundToInt() / 100f).coerceIn(0.0f, 0.6f))
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.recents_and_zero_dex_launcher_engine))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_privacy_mask_on_recents_cards),
                    summary = stringResource(R.string.remove_privacy_mask_on_recents_cards_summary),
                    checked = config.disableTaskSnapshotMask,
                    onCheckedChange = { v -> onUpdate { it.copy(disableTaskSnapshotMask = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = stringResource(R.string.hide_recents_cards_selected_apps),
                    value = config.hiddenRecentsPackages,
                    placeholder = stringResource(R.string.hide_recents_cards_selected_apps_hint),
                    onValueConfirm = { v -> onUpdate { it.copy(hiddenRecentsPackages = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_clear_all_button_in_recents),
                    summary = stringResource(R.string.hide_clear_all_button_in_recents_summary),
                    checked = config.hideRecentsClearButton,
                    onCheckedChange = { v -> onUpdate { it.copy(hideRecentsClearButton = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_zero_dex_launcher_native_hook),
                    summary = stringResource(R.string.enable_zero_dex_launcher_native_hook_summary),
                    checked = config.enableZeroDexNativeHomePatch,
                    onCheckedChange = { v -> onUpdate { it.copy(enableZeroDexNativeHomePatch = v) } }
                )
            }
        }
    }
}

@Composable
fun SettingsEnhancePage(
    config: SettingsAndStorageConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SettingsAndStorageConfig) -> SettingsAndStorageConfig) -> Unit
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val showFeedback = LocalHyperGoFeedback.current
    val launchSettingsAction: (String) -> Unit = { action ->
        runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            val msg = HyperGoApp.str(R.string.couldnt_open_this_settings_page)
            if (uiStyle == UiStyle.MIUIX) {
                showFeedback(msg)
            } else {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.settings_entry_injection))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_hypergo_on_settings_home_page),
                    summary = stringResource(R.string.show_hypergo_on_settings_home_page_summary),
                    checked = config.injectSettingsEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(injectSettingsEntry = v) } }
                )
                if (config.injectSettingsEntry) {
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = stringResource(R.string.entry_title),
                        value = config.settingsEntryTitle,
                        placeholder = "HyperGO",
                        onValueConfirm = { v ->
                            onUpdate { it.copy(settingsEntryTitle = v.trim().ifBlank { "HyperGO" }) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.entry_position),
                        options = listOf(stringResource(R.string.top_list_below_my_device), stringResource(R.string.middle_near_more_settings), stringResource(R.string.bottom_list)),
                        selectedIndex = config.settingsEntryPosition,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(settingsEntryPosition = idx) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.hidden_settings_and_extras))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_restricted_settings),
                    summary = stringResource(R.string.unlock_restricted_settings_summary),
                    checked = config.quickGrantHighRiskPerms,
                    onCheckedChange = { v -> onUpdate { it.copy(quickGrantHighRiskPerms = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.jump_straight_high_risk_permission_pages),
                    summary = stringResource(R.string.jump_straight_high_risk_permission_pages_summary),
                    checked = config.directJumpHighRiskPerms,
                    onCheckedChange = { v -> onUpdate { it.copy(directJumpHighRiskPerms = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_never_screen_timeout_option),
                    summary = stringResource(R.string.unlock_never_screen_timeout_option_summary),
                    checked = config.unlockNeverSleepOption,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNeverSleepOption = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_saved_wifi_passwords_in_plain),
                    summary = stringResource(R.string.show_saved_wifi_passwords_in_plain_summary),
                    checked = config.showWifiPlaintextPassword,
                    onCheckedChange = { v -> onUpdate { it.copy(showWifiPlaintextPassword = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.usb_default_mode_without_dialog),
                    summary = stringResource(R.string.usb_default_mode_without_dialog_summary),
                    checked = config.usbDefaultModeNoDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(usbDefaultModeNoDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.restore_google_services_and_cellular_debug),
                    summary = stringResource(R.string.restore_google_services_and_cellular_debug_summary),
                    checked = config.restoreGoogleAndCellularDebugEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreGoogleAndCellularDebugEntry = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.special_permission_shortcuts))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.open_display_over_other_apps),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_install_unknown_apps),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_accessibility_service_list),
                    onClick = { launchSettingsAction(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.open_all_files_access),
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION) }
                )
            }
        }
    }
}

@Composable
fun StorageAndFilesPage(
    config: SettingsAndStorageConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SettingsAndStorageConfig) -> SettingsAndStorageConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.storage_folders_and_pickers))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_access_android_data_and_obb),
                    summary = stringResource(R.string.unlock_access_android_data_and_obb_summary),
                    checked = config.unlockAndroidDataStorage,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAndroidDataStorage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.single_line_file_names_and_long),
                    summary = stringResource(R.string.single_line_file_names_and_long_summary),
                    checked = config.fileExplorerSingleLineFolder,
                    onCheckedChange = { v -> onUpdate { it.copy(fileExplorerSingleLineFolder = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.bypass_system_photo_picker),
                    summary = stringResource(R.string.bypass_system_photo_picker_summary),
                    checked = config.bypassPhotoPicker,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassPhotoPicker = v) } }
                )
            }
        }
    }
}
