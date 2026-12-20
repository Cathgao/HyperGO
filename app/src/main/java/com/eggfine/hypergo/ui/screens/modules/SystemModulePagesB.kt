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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
            HyperGoSectionTitle("核心破解（CorePatch）")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁用 APK 签名摘要验证",
                    summary = "允许安装修改包或未重新签名安装包（首次开启建议重启系统）",
                    checked = config.corePatchDisableDigestVerify,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchDisableDigestVerify = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许降级覆盖安装",
                    summary = "直接覆盖安装旧版本应用并完整保留本地数据",
                    checked = config.corePatchAllowDowngrade,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchAllowDowngrade = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许不同签名覆盖安装",
                    summary = "跳过新旧安装包签名一致性校验直接覆盖升级",
                    checked = config.corePatchAllowMismatchedSign,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchAllowMismatchedSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "绕过权限与共享签名校验",
                    summary = "放行自定义权限与 sharedUserId 签名核验",
                    checked = config.corePatchBypassPermissionSign,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchBypassPermissionSign = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除低 Target SDK 安装限制",
                    summary = "允许在 Android 17 系统上正常安装旧版历史应用",
                    checked = config.corePatchBypassMinSdk,
                    onCheckedChange = { v -> onUpdate { it.copy(corePatchBypassMinSdk = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("应用安装与默认链接放行")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "替换为 Android 原生安装器",
                    summary = "优先调用系统原生包安装程序（修改后重启系统生效）",
                    checked = config.useNativePackageInstaller,
                    onCheckedChange = { v -> onUpdate { it.copy(useNativePackageInstaller = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许卸载或清除受保护系统应用",
                    summary = "放开预装受保护应用的卸载与清除数据按钮限制",
                    checked = config.allowUninstallProtectedApps,
                    onCheckedChange = { v -> onUpdate { it.copy(allowUninstallProtectedApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "绕过 ADB 与 Shell 安装校验",
                    summary = "命令行 adb install 免确认直接极速装包",
                    checked = config.bypassShellInstallCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassShellInstallCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用应用链接域名强制验证",
                    summary = "解除链接强绑官方客户端限制，自由选择浏览器或三方客户端",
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
            HyperGoSectionTitle("窗口安全与跳转限制解除")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "允许受保护页面截屏与录屏",
                    summary = "全局忽略窗口 FLAG_SECURE 防截屏标记，投屏录屏不再黑屏",
                    checked = config.disableFlagSecure,
                    onCheckedChange = { v -> onUpdate { it.copy(disableFlagSecure = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用每 72 小时验证锁屏密码",
                    summary = "长期保持指纹与面容直接解锁，不再定期强制输入密码",
                    checked = config.disableStrongAuthTimeout,
                    onCheckedChange = { v -> onUpdate { it.copy(disableStrongAuthTimeout = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏「正在其他应用上层显示」通知",
                    summary = "清除悬浮窗应用常驻的系统安全提醒通知",
                    checked = config.hideOverlayAlertNotification,
                    onCheckedChange = { v -> onUpdate { it.copy(hideOverlayAlertNotification = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "阻止强跳小米商店与下载管理",
                    summary = "打开 market 链接或文件下载时弹出应用选择器而非强制拉起官方组件",
                    checked = config.stopForceMiStoreAndDownload,
                    onCheckedChange = { v -> onUpdate { it.copy(stopForceMiStoreAndDownload = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("显示、旋转与深色模式")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "允许 360° 全方向屏幕旋转",
                    summary = "解锁手机倒置 180° 方向旋转支持",
                    checked = config.allowAllRotations,
                    onCheckedChange = { v -> onUpdate { it.copy(allowAllRotations = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "屏幕角落旋转建议按钮",
                    options = listOf("系统默认", "强制启用", "强制禁用"),
                    selectedIndex = config.rotationSuggestionMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(rotationSuggestionMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "强制开启全局高级材质",
                    summary = "开启系统级实时窗口高斯模糊渲染（首次修改建议重启系统）",
                    checked = config.forceAdvancedTextureBlur,
                    onCheckedChange = { v -> onUpdate { it.copy(forceAdvancedTextureBlur = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除强制深色模式应用白名单",
                    summary = "允许在更多深色模式设置中为全部三方应用开启强制暗色适配",
                    checked = config.unlockForceDarkWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockForceDarkWhitelist = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("媒体音量精细控制")
            HyperGoCard {
                HyperGoSliderItem(
                    title = "自定义媒体音量调节阶数",
                    value = config.customMediaVolumeSteps.toFloat(),
                    valueRange = 0f..60f,
                    defaultValue = 0f,
                    unitSuffix = "级",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val steps = raw.roundToInt()
                        if (steps < 15) "系统默认" else "$steps 级"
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
                    title = "禁用高音量听力安全警告弹窗",
                    summary = "佩戴耳机调高媒体音量时不再卡住或弹出高音量确认框",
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
    val hostIpForSummary = wifiStaticIpState.ip.ifBlank { "<手机IP>" }
    val fixedPortSummary = if (fixedPortActive) {
        "当前监听 $hostIpForSummary:$effectiveFixedPort（重启自动保持，接入息屏保活）"
    } else {
        "通过 persist.adb.tcp.port 固定监听端口（默认 5555），开关会瞬时重启 adbd"
    }

    val isWifiOnline = wifiStaticIpState.connected || wifiStaticIpState.ip.isNotBlank()
    val staticIpSummary = if (isWifiOnline) {
        val ssidPart = "Wi-Fi：${wifiStaticIpState.ssid.ifBlank { "已连接" }}"
        val ipPart = "当前 ${wifiStaticIpState.ip.ifBlank { "获取中" }}"
        val thirdPart = when {
            fixedPortActive -> "固定端口 $effectiveFixedPort"
            wifiStaticIpState.tlsPort > 0 -> "TLS 端口 ${wifiStaticIpState.tlsPort}"
            else -> "子网 /${wifiStaticIpState.prefixLength}"
        }
        "$ssidPart | $ipPart | $thirdPart"
    } else {
        "当前未连接 Wi-Fi，连接后可免进路由器一键锁定局域网静态 IP"
    }
    val staticIpTrailing = when {
        !isWifiOnline -> "未连接"
        wifiStaticIpState.isStaticIp -> "静态 IP"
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
            HyperGoSectionTitle("无线调试常驻")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "无线调试常驻保活",
                    summary = "息屏、锁屏、关 Wi-Fi 或切网时保持无线调试开启，重连自动恢复并免 7 天授权过期（可随时手动关闭）",
                    checked = config.adbWifiKeepAlive,
                    onCheckedChange = { v -> onUpdate { it.copy(adbWifiKeepAlive = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "开机自动开启无线调试",
                    summary = "整机重启或软重启后自动启用无线调试，连上 Wi-Fi 即刻可连 ADB",
                    checked = config.adbWifiAutoStartOnBoot,
                    onCheckedChange = { v -> onUpdate { it.copy(adbWifiAutoStartOnBoot = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "固定无线调试端口（需 Root）",
                    summary = fixedPortSummary,
                    checked = config.adbFixedTcpPortEnabled,
                    enabled = !wirelessAdbBusy,
                    onCheckedChange = { v -> onToggleFixedTcpPort(v, configuredPort) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "自定义固定端口",
                    summary = "有效范围 1024 ~ 65535，已信任电脑可直接 adb connect <IP>:端口 免配对直连",
                    trailingText = configuredPort.toString(),
                    onClick = { if (!wirelessAdbBusy) showPortDialog = true }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "当前 Wi-Fi 固定静态 IP（免路由器）",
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
            HyperGoSectionTitle("温控、亮度与充电保护")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除温控杀进程与帧率限制",
                    summary = "停用电量与性能温控后台查杀及游戏锁帧降频策略",
                    checked = config.disableThermalKillAndLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(disableThermalKillAndLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁止系统后台自动查杀",
                    summary = "拦截 ProcessManagerService 内存与空闲自动杀后台任务",
                    checked = config.disableBackgroundAutoKill,
                    onCheckedChange = { v -> onUpdate { it.copy(disableBackgroundAutoKill = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁止非温控屏幕自动降亮度",
                    summary = "防止高负载或特定应用下屏幕无故压低峰值激发亮度",
                    checked = config.disableNonThermalDimming,
                    onCheckedChange = { v -> onUpdate { it.copy(disableNonThermalDimming = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除导航场景充电限流保护",
                    summary = "使用地图导航边充边用时保持正常快充功率不断充",
                    checked = config.unlockNavChargingCutoff,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNavChargingCutoff = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("剪贴板与唤醒优化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "隐藏剪贴板粘贴系统提示",
                    summary = "应用读取剪贴板时不再弹出顶部轻提示气泡",
                    checked = config.disableClipboardToast,
                    onCheckedChange = { v -> onUpdate { it.copy(disableClipboardToast = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "后台读取剪贴板白名单包名",
                    value = config.bgClipboardReadWhitelist,
                    placeholder = "逗号分隔，例如词典、分词或输入法辅助工具包名",
                    onValueConfirm = { v -> onUpdate { it.copy(bgClipboardReadWhitelist = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用后台链式唤醒追踪",
                    summary = "减少系统唤醒路径监控统计开销",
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
        title = "自定义固定端口",
        summary = "请输入 1024 ~ 65535 之间的 TCP 端口号（默认 5555）。若已开启固定端口，保存后会自动重启 adbd 切换至新端口。",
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
                        text = "端口号需在 1024 ~ 65535 之间",
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.error
                    )
                } else {
                    M3Text(
                        text = "端口号需在 1024 ~ 65535 之间",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        actions = {
            HyperGoDialogButton(
                text = "恢复 5555",
                isPrimary = false,
                enabled = !busy,
                onClick = { onConfirmPort(5555) },
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = "取消",
                isPrimary = false,
                onClick = onDismiss,
                modifier = Modifier.weight(0.9f)
            )
            HyperGoDialogButton(
                text = "确定",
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
        hasWifiConnection -> "已连接（隐藏或未知 SSID）"
        else -> "未连接 Wi-Fi"
    }
    val ipWithPrefixDisplay = if (state.ip.isNotBlank()) {
        val modeTag = if (state.isStaticIp) "静态 IP" else "DHCP"
        "${state.ip}/${state.prefixLength}（$modeTag）"
    } else {
        "未分配"
    }
    val gatewayDisplay = state.gateway.ifBlank { "未知" }
    val dnsDisplay = state.dns.ifBlank { "跟随网关" }
    val macModeDisplay = when {
        !state.bridgeReady -> "软重启后可读取"
        state.isDeviceMac -> "设备固定 MAC"
        else -> "随机 MAC"
    }
    val tlsPortDisplay = if (state.tlsPort > 0) state.tlsPort.toString() else "未启动"
    val activeFixedPort = state.serviceTcpPort.takeIf { it in 1024..65535 }
        ?: state.persistTcpPort.takeIf { it in 1024..65535 }
        ?: configuredFixedPort.takeIf { fixedPortEnabled }
    val fixedPortDisplay = if (activeFixedPort != null) "$activeFixedPort（已启用）" else "未启用"
    val suggestedLabel = if (state.suggestedHighIp.isNotBlank()) {
        "推荐高位 IP（${state.suggestedHighIp}）"
    } else {
        "推荐高位 IP"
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
                title = "当前 Wi-Fi 固定静态 IP",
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
                            contentDescription = "关闭",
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
                                text = "系统静态 IP 桥接尚未加载，请先软重启一次手机",
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = "软重启后即可通过系统服务免进路由器原子锁定当前 Wi-Fi 静态 IP",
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
                                text = "当前网络信息",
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
                                    contentDescription = "刷新网络状态",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        MiuixKvRow("Wi-Fi (SSID)", ssidDisplay)
                        MiuixKvRow("当前 IP / 掩码", ipWithPrefixDisplay)
                        MiuixKvRow("默认网关", gatewayDisplay)
                        MiuixKvRow("DNS 服务器", dnsDisplay)
                        MiuixKvRow("MAC 模式", macModeDisplay)
                        MiuixKvRow("原生 TLS 端口", tlsPortDisplay)
                        MiuixKvRow("固定 TCP 端口", fixedPortDisplay)
                    }

                    Spacer(Modifier.height(10.dp))

                    HyperGoDialogTextField(
                        value = ipDraft,
                        onValueChange = { next ->
                            userEditedIp = true
                            ipDraft = next
                        },
                        placeholder = "目标静态 IPv4（例如 10.0.0.250）",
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
                            text = "请输入合法的局域网 IPv4 地址（需与当前网关处于同一子网）",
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
                            text = "填入当前 IP",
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
                            title = "同时关闭该 Wi-Fi 随机 MAC（推荐）",
                            summary = "切换为设备固定 MAC，防止重连后路由器识别为新设备引发租期冲突"
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiuixTextButton(
                            text = "恢复 DHCP",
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
                            text = "锁定静态 IP",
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
                title = { M3Text(text = "当前 Wi-Fi 固定静态 IP") },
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
                                        text = "系统静态 IP 桥接尚未加载，请先软重启一次手机",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    M3Text(
                                        text = "软重启后即可通过系统服务免进路由器原子锁定当前 Wi-Fi 静态 IP",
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
                                        text = "当前网络信息",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    M3IconButton(
                                        onClick = { if (!busy) onRefresh() },
                                        enabled = !busy,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        M3Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "刷新网络状态",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                M3KvRow("Wi-Fi (SSID)", ssidDisplay)
                                M3KvRow("当前 IP / 掩码", ipWithPrefixDisplay)
                                M3KvRow("默认网关", gatewayDisplay)
                                M3KvRow("DNS 服务器", dnsDisplay)
                                M3KvRow("MAC 模式", macModeDisplay)
                                M3KvRow("原生 TLS 端口", tlsPortDisplay)
                                M3KvRow("固定 TCP 端口", fixedPortDisplay)
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        HyperGoDialogTextField(
                            value = ipDraft,
                            onValueChange = { next ->
                                userEditedIp = true
                                ipDraft = next
                            },
                            placeholder = "目标静态 IPv4（例如 10.0.0.250）",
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
                                text = "请输入合法的局域网 IPv4 地址（需与当前网关处于同一子网）",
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
                                label = { M3Text(text = "填入当前 IP", style = MaterialTheme.typography.labelMedium) }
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
                                    text = "同时关闭该 Wi-Fi 随机 MAC（推荐）",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                M3Text(
                                    text = "切换为设备固定 MAC，降低 DHCP 租期冲突风险",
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
                                M3Text(text = "恢复 DHCP")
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
                                M3Text(text = "锁定静态 IP")
                            }
                        }
                    }
                },
                confirmButton = {
                    M3TextButton(onClick = onDismiss) {
                        M3Text(text = "关闭")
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
            HyperGoSectionTitle("全面屏与小窗手势提示线")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "隐藏底部手势提示线",
                    summary = "隐藏屏幕底部导航小白条且不影响上滑与横滑切换手势",
                    checked = config.hideGestureBar,
                    onCheckedChange = { v -> onUpdate { it.copy(hideGestureBar = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏小窗底部手势提示线",
                    summary = "隐藏自由小窗底部操作横条，释放小窗可视空间",
                    checked = config.hideFreeformGestureBar,
                    onCheckedChange = { v -> onUpdate { it.copy(hideFreeformGestureBar = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "自定义底部导航栏容器高度",
                    value = config.customNavBarHeightDp.toFloat(),
                    valueRange = 0f..48f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val dpVal = raw.roundToInt()
                        if (dpVal < 8) "系统默认" else "$dpVal dp"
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
                        title = "自定义提示线尺寸与透明度",
                        checked = config.customGestureBarSize,
                        onCheckedChange = { v -> onUpdate { it.copy(customGestureBarSize = v) } }
                    )
                    if (config.customGestureBarSize) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = "提示线宽度比例",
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
                            title = "提示线厚度比例",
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
                            title = "提示线不透明度",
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
                        title = "自定义提示线深浅色颜色",
                        summary = "按状态栏深浅背景分别指定提示线十六进制颜色",
                        checked = config.customGestureBarColorEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(customGestureBarColorEnabled = v) } }
                    )
                    if (config.customGestureBarColorEnabled) {
                        HyperGoDivider()
                        HyperGoTextInputItem(
                            title = "深色背景下的提示线颜色",
                            value = config.gestureBarLightColorHex,
                            placeholder = "#FFFFFF",
                            onValueConfirm = { v ->
                                onUpdate { it.copy(gestureBarLightColorHex = v.trim().ifBlank { "#FFFFFF" }) }
                            }
                        )
                        HyperGoDivider()
                        HyperGoTextInputItem(
                            title = "浅色背景下的提示线颜色",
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
            HyperGoSectionTitle("侧滑返回热区与震动手感")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "横屏全屏时禁用边缘返回",
                    summary = "全屏游戏或观影时避免手指贴边误触返回",
                    checked = config.disableEdgeBackInLandscape,
                    onCheckedChange = { v -> onUpdate { it.copy(disableEdgeBackInLandscape = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "修复预测性返回触发行程过短",
                    summary = "优化侧滑返回触发阈值，降低滑动列表时的误返概率",
                    checked = config.fixPredictiveBackTravel,
                    onCheckedChange = { v -> onUpdate { it.copy(fixPredictiveBackTravel = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "侧滑返回震动反馈模式",
                    options = listOf("系统默认", "清脆增强反馈", "关闭返回震动"),
                    selectedIndex = config.backGestureHapticMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(backGestureHapticMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "自定义侧滑返回触发区域",
                    summary = "自由调节左右边缘触发宽度及顶部防误触留空比例",
                    checked = config.customBackGestureZone,
                    onCheckedChange = { v -> onUpdate { it.copy(customBackGestureZone = v) } }
                )
                if (config.customBackGestureZone) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "边缘返回触发宽度比例",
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
                        title = "屏幕顶部不响应返回比例",
                        value = config.backGestureTopLimitRatio * 100f,
                        valueRange = 0f..60f,
                        defaultValue = 0f,
                        unitSuffix = "%",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = {
                            val p = it.roundToInt()
                            if (p == 0) "不留空（0%）" else "顶部 $p%"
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
            HyperGoSectionTitle("最近任务与零 DEX 桌面实验引擎")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除最近任务卡片安全遮罩",
                    summary = "多任务预览不再将金融与隐私应用强制白屏模糊（首次开启需重启系统）",
                    checked = config.disableTaskSnapshotMask,
                    onCheckedChange = { v -> onUpdate { it.copy(disableTaskSnapshotMask = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "隐藏指定应用最近任务卡片",
                    value = config.hiddenRecentsPackages,
                    placeholder = "逗号分隔包名，在多任务列表中隐藏对应卡片",
                    onValueConfirm = { v -> onUpdate { it.copy(hiddenRecentsPackages = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏最近任务底部一键清理按钮",
                    summary = "日常开关约 2 秒热生效；HyperOS 4 零 DEX 桌面由 hyos_spawner 预加载原生库，首次安装或更新模块 APK 后需软重启生效",
                    checked = config.hideRecentsClearButton,
                    onCheckedChange = { v -> onUpdate { it.copy(hideRecentsClearButton = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "启用零 DEX 桌面 Native Hook 原型",
                    summary = "默认开启以联动支持澎湃 4 纯原生桌面隐藏清理圆钮（更新模块 APK 后需软重启一次，内置 30 秒双崩溃自动熔断）",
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
            val msg = "无法打开对应系统设置页"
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
            HyperGoSectionTitle("系统设置入口注入")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "在系统设置首页显示 HyperGO",
                    summary = "隐藏桌面图标后依然可以从系统设置直达模块",
                    checked = config.injectSettingsEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(injectSettingsEntry = v) } }
                )
                if (config.injectSettingsEntry) {
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "入口显示标题",
                        value = config.settingsEntryTitle,
                        placeholder = "HyperGO",
                        onValueConfirm = { v ->
                            onUpdate { it.copy(settingsEntryTitle = v.trim().ifBlank { "HyperGO" }) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = "入口插入位置",
                        options = listOf("列表顶部（我的设备下方）", "中部（更多设置附近）", "列表底部"),
                        selectedIndex = config.settingsEntryPosition,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(settingsEntryPosition = idx) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("设置隐藏项与极客增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除「受限设置」锁定",
                    summary = "直接放行侧载应用的无障碍、通知读取与悬浮窗授权开关",
                    checked = config.quickGrantHighRiskPerms,
                    onCheckedChange = { v -> onUpdate { it.copy(quickGrantHighRiskPerms = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "高危权限授权页一步直达",
                    summary = "跳转悬浮窗、未知来源安装与无障碍授权时直接定位目标应用",
                    checked = config.directJumpHighRiskPerms,
                    onCheckedChange = { v -> onUpdate { it.copy(directJumpHighRiskPerms = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁息屏时长「永不」选项",
                    summary = "在锁屏与自动息屏时间列表中恢复永不自动锁屏档位",
                    checked = config.unlockNeverSleepOption,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNeverSleepOption = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "已保存 WLAN 直接显示明文密码",
                    summary = "在无线网络详情与二维码分享页直接展示已连接 Wi-Fi 密码",
                    checked = config.showWifiPlaintextPassword,
                    onCheckedChange = { v -> onUpdate { it.copy(showWifiPlaintextPassword = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "USB 连接按默认模式免弹窗",
                    summary = "插入数据线连接电脑时直接按默认用途生效，不再反复弹出选择面板",
                    checked = config.usbDefaultModeNoDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(usbDefaultModeNoDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "恢复 Google 服务与蜂窝调试入口",
                    summary = "在系统设置列表重新显示被隐藏的 Google 设置及网络诊断入口",
                    checked = config.restoreGoogleAndCellularDebugEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreGoogleAndCellularDebugEntry = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("特殊权限快捷直达")
            HyperGoCard {
                HyperGoActionItem(
                    title = "直达「显示在其他应用上层」权限",
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "直达「安装未知应用」权限",
                    onClick = { launchSettingsAction(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "直达「无障碍服务」列表",
                    onClick = { launchSettingsAction(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "直达「所有文件访问」权限",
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
            HyperGoSectionTitle("存储目录与选择器增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除 Android/data 与 obb 访问限制",
                    summary = "放行文件管理器通过 SAF 框架授权读写应用私有目录",
                    checked = config.unlockAndroidDataStorage,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAndroidDataStorage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "文件管理单行优化与长按复制",
                    summary = "单行居中省略长文件名保留扩展名，长按名称直接复制完整文件名",
                    checked = config.fileExplorerSingleLineFolder,
                    onCheckedChange = { v -> onUpdate { it.copy(fileExplorerSingleLineFolder = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "绕过系统照片选择器",
                    summary = "将选图请求直接交回系统完整文件选择器以支持任意目录浏览",
                    checked = config.bypassPhotoPicker,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassPhotoPicker = v) } }
                )
            }
        }
    }
}
