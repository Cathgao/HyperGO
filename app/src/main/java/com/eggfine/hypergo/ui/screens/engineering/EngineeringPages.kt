package com.eggfine.hypergo.ui.screens.engineering

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.EngineeringConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoInfoRow
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.TabularNumStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.PullToRefreshDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private val ENGINEERING_REFRESH_TEXTS = listOf(
    "下拉刷新",
    "松手立即刷新",
    "正在刷新...",
    "刷新成功"
)

@Composable
fun ScopeAndHotReloadPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdateEngineering: ((EngineeringConfig) -> EngineeringConfig) -> Unit,
    onRefreshFramework: () -> Unit,
    onRequestMissingScopes: (List<String>) -> Unit,
    onTriggerHotReload: () -> Unit,
    onRestartSingleScope: (String) -> Unit
) {
    val fw = state.framework
    val eng = state.system.engineering
    val uiStyle = LocalUiStyle.current

    val activeSet = remember(fw.scopes) { fw.scopes.toSet() }
    val missingScopes = remember(activeSet) {
        SystemModuleCatalog.declaredScopes.map { it.first }.filter { pkg ->
            if (pkg == "system") {
                !activeSet.contains("system") && !activeSet.contains("android")
            } else {
                !activeSet.contains(pkg)
            }
        }
    }
    val totalScopes = SystemModuleCatalog.declaredScopes.size
    val activeScopeCount = totalScopes - missingScopes.size

    val listContent: @Composable () -> Unit = {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 6.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            if (uiStyle != UiStyle.MIUIX && !state.feedbackMessage.isNullOrBlank()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        BasicComponent(
                            title = "操作结果",
                            summary = state.feedbackMessage
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            item {
                HyperGoSectionTitle("API 102 进程热重载")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperGoSwitchItem(
                        title = "允许普通 App 作用域热重载",
                        summary = "系统界面与系统框架保持冷重启以确保稳定",
                        checked = eng.enableHotReload,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(enableHotReload = v) } }
                    )
                    BasicComponent(
                        title = "当前运行中宿主进程",
                        endActions = {
                            Text(
                                text = if (fw.isBound) "${fw.runningTargetCount} 个" else "框架未绑定",
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    ArrowPreference(
                        title = "立即热重载全部运行中目标",
                        summary = if (fw.supportsHotReload) "通过 libxposed API 102 服务异步触发" else "需 LSPosed API 102+ 服务支持",
                        onClick = onTriggerHotReload
                    )
                    ArrowPreference(
                        title = "刷新框架连接状态",
                        onClick = onRefreshFramework
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle("作用域同步（已激活 $activeScopeCount / $totalScopes）")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    ArrowPreference(
                        title = if (missingScopes.isEmpty()) "全部声明作用域已就绪" else "请求添加缺失的 ${missingScopes.size} 项作用域",
                        summary = if (missingScopes.isEmpty()) "点击刷新框架状态" else "通过 LSPosed 服务向框架发起作用域申请",
                        endActions = {
                            Text(
                                text = if (missingScopes.isEmpty()) "已就绪" else "待补齐",
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        },
                        onClick = {
                            if (missingScopes.isEmpty()) onRefreshFramework() else onRequestMissingScopes(missingScopes)
                        }
                    )

                    SystemModuleCatalog.declaredScopes.forEach { (pkg, desc) ->
                        val isActive = if (pkg == "system") {
                            activeSet.contains("system") || activeSet.contains("android")
                        } else {
                            activeSet.contains(pkg)
                        }
                        ArrowPreference(
                            title = desc,
                            summary = pkg,
                            endActions = {
                                Text(
                                    text = if (isActive) "已激活" else "未勾选",
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions
                                )
                            },
                            onClick = { onRestartSingleScope(pkg) }
                        )
                    }
                }
            }
        }
    }

    if (uiStyle == UiStyle.MIUIX) {
        val pullToRefreshState = rememberPullToRefreshState()
        var isRefreshing by remember { mutableStateOf(false) }
        val coroutineScope = rememberCoroutineScope()
        val indicatorColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (!isRefreshing) {
                    isRefreshing = true
                    onRefreshFramework()
                    coroutineScope.launch {
                        delay(450L)
                        isRefreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullToRefreshState,
            contentPadding = contentPadding,
            color = indicatorColor,
            refreshTexts = ENGINEERING_REFRESH_TEXTS,
            refreshTextStyle = PullToRefreshDefaults.refreshTextStyle.copy(color = indicatorColor),
            content = listContent
        )
    } else {
        listContent()
    }
}

@Composable
fun DiagnosticsAndLogsPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdateEngineering: ((EngineeringConfig) -> EngineeringConfig) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onClearCachesAndFuse: () -> Unit,
    onRebuildDexKitCache: () -> Unit = {},
    onClearNativeHomeFuse: () -> Unit = {},
    onRunTerminalCommand: (String) -> Unit,
    onBuildReport: () -> String
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val showFeedback = LocalHyperGoFeedback.current
    val eng = state.system.engineering
    val cacheStats = remember(state.diagnosticLogs) { ReflectHelper.cacheStats() }
    val fuseCount = remember(state.diagnosticLogs) { SafeModeFuse.trippedSnapshot().size }
    var inspectTab by remember { mutableIntStateOf(0) } // 0=模块日志, 1=熔断记录, 2=配置键值, 3=Root终端
    var shellInput by remember { mutableStateOf("getprop ro.mi.os.version.incremental") }
    var prefFilter by remember { mutableStateOf("") }

    val copyText: (String, String) -> Unit = { label, text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        val msg = "已复制$label"
        if (uiStyle == UiStyle.MIUIX) {
            showFeedback(msg)
        } else {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val listContent: @Composable () -> Unit = {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 6.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item {
                HyperGoSectionTitle("主动安全模式（崩溃熔断）")
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = "启用宿主异常熔断保护",
                        summary = "策略连续异常超过阈值时自动停用并回退原逻辑",
                        checked = eng.safeModeFuseEnabled,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(safeModeFuseEnabled = v) } }
                    )
                    if (eng.safeModeFuseEnabled) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = "熔断触发阈值",
                            value = eng.safeModeFuseThreshold.toFloat(),
                            valueRange = 1f..10f,
                            defaultValue = 3f,
                            unitSuffix = "次",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()} 次" },
                            onLiveValueChange = { v ->
                                onUpdateEngineering { it.copy(safeModeFuseThreshold = v.roundToInt().coerceIn(1, 10)) }
                            },
                            onValueChangeFinished = { v ->
                                onUpdateEngineering { it.copy(safeModeFuseThreshold = v.roundToInt().coerceIn(1, 10)) }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = "当前熔断状态",
                        value = if (fuseCount == 0) "正常" else "已熔断 $fuseCount 项"
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = "反射缓存条目（类 / 字段 / 方法）",
                        value = "${cacheStats.classes} / ${cacheStats.fields} / ${cacheStats.methods}"
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "清理反射缓存并重置熔断计数",
                        onClick = onClearCachesAndFuse
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "复制完整诊断报告",
                        summary = "包含设备版本、作用域、缓存状态与最近日志",
                        onClick = { copyText("诊断报告", onBuildReport()) }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle("DexKit 持久化混淆缓存")
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = "启用 DexKit 跨进程磁盘缓存",
                        summary = "冷启动直接命中宿主私有缓存，免除重复加载 Native 检索库",
                        checked = eng.dexKitCacheEnabled,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(dexKitCacheEnabled = v) } }
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = "当前缓存代次",
                        value = "Epoch #${eng.dexKitCacheEpoch}"
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "清理并重建 DexKit 缓存",
                        summary = "递增缓存代次，通知全部混淆宿主下次冷启动重新扫描字节码",
                        onClick = onRebuildDexKitCache
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                val nativeEnabled = state.system.gestureNav.enableZeroDexNativeHomePatch
                val nativeFuseText = when {
                    state.nativeHomeFuseTripped -> "已触发熔断（已自动退回原厂行为）"
                    else -> "正常（未熔断）"
                }
                HyperGoSectionTitle("零 DEX 桌面 Native Hook 探针与熔断状态")
                HyperGoCard {
                    HyperGoInfoRow(
                        title = "实验引擎启用状态",
                        value = if (nativeEnabled) "已开启" else "默认关闭"
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = "30 秒双崩溃熔断哨兵",
                        value = nativeFuseText
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = "最近探针摘要",
                        value = state.nativeHomeProbeStatus
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "查看桌面 Native 完整探针日志",
                        summary = "读取 /data/user_de/0/com.miui.home/cache/hypergo_native_probe.log",
                        trailingText = "读取",
                        onClick = {
                            inspectTab = 3
                            val cmd = "cat /data/user_de/0/com.miui.home/cache/hypergo_native_probe.log 2>/dev/null || echo '尚未生成探针日志（请启用并重启桌面）'"
                            shellInput = cmd
                            onRunTerminalCommand(cmd)
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "清理桌面 Native 熔断哨兵",
                        summary = "删除 hypergo_native_fuse 标记文件以重新允许实验补丁挂载",
                        onClick = onClearNativeHomeFuse
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle("调试与检查工具")
                HyperGoCard {
                    HyperGoDropdownItem(
                        title = "当前视图",
                        options = listOf("模块运行日志", "熔断与异常记录", "配置键值检查器", "Root 诊断终端"),
                        selectedIndex = inspectTab,
                        onSelectedIndexChange = { inspectTab = it }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            when (inspectTab) {
                0 -> {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TextButton(
                                    text = "刷新日志",
                                    onClick = onRefreshDiagnostics,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = "复制",
                                    onClick = {
                                        copyText("模块日志", state.diagnosticLogs?.moduleLogs.orEmpty())
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = "清空",
                                    onClick = onClearLogs,
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            MiuixMonospaceCard(
                                text = state.diagnosticLogs?.moduleLogs ?: "正在读取日志..."
                            )
                        }
                    }
                }

                1 -> {
                    item {
                        val events = state.diagnosticLogs?.fuseEvents.orEmpty()
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TextButton(
                                    text = "刷新记录",
                                    onClick = onRefreshDiagnostics,
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = "重置熔断",
                                    onClick = onClearCachesAndFuse,
                                    colors = if (fuseCount > 0) {
                                        ButtonDefaults.textButtonColorsPrimary()
                                    } else {
                                        ButtonDefaults.textButtonColors()
                                    },
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            MiuixMonospaceCard(
                                text = if (events.isEmpty()) {
                                    "近期未记录到任何 Hook 回退或熔断事件。"
                                } else {
                                    events.joinToString("\n")
                                }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        val filtered = remember(state.prefsSnapshot, prefFilter) {
                            val q = prefFilter.trim().lowercase()
                            state.prefsSnapshot.entries.filter { (k, v) ->
                                q.isEmpty() || k.lowercase().contains(q) || v.toString().lowercase().contains(q)
                            }
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            TextField(
                                value = prefFilter,
                                onValueChange = { prefFilter = it },
                                label = "筛选键名或数值（匹配 ${filtered.size} / ${state.prefsSnapshot.size} 项）",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            val dumpText = filtered.take(120).joinToString("\n") { (k, v) -> "$k = $v" }
                            MiuixMonospaceCard(
                                text = dumpText.ifBlank { "无匹配键值" }
                            )
                        }
                    }
                }

                3 -> {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            TextField(
                                value = shellInput,
                                onValueChange = { shellInput = it },
                                label = "输入 Root Shell 诊断命令",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val cmd = shellInput.trim()
                                        if (cmd.isNotEmpty()) onRunTerminalCommand(cmd)
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    text = "执行",
                                    enabled = shellInput.isNotBlank(),
                                    onClick = { onRunTerminalCommand(shellInput.trim()) },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                )
                                TextButton(
                                    text = "系统版本",
                                    onClick = {
                                        shellInput = "getprop ro.mi.os.version.incremental"
                                        onRunTerminalCommand(shellInput)
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                )
                                TextButton(
                                    text = "SystemUI PID",
                                    onClick = {
                                        shellInput = "pidof com.android.systemui"
                                        onRunTerminalCommand(shellInput)
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                )
                                TextButton(
                                    text = "安全组件包",
                                    onClick = {
                                        shellInput = "pm list packages | grep -E 'securitycenter|guardprovider|joyose|trustservice'"
                                        onRunTerminalCommand(shellInput)
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                            if (state.terminalOutput.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                MiuixMonospaceCard(text = state.terminalOutput)
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiStyle == UiStyle.MIUIX) {
        val pullToRefreshState = rememberPullToRefreshState()
        var isRefreshing by remember { mutableStateOf(false) }
        val coroutineScope = rememberCoroutineScope()
        val indicatorColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (!isRefreshing) {
                    isRefreshing = true
                    onRefreshDiagnostics()
                    coroutineScope.launch {
                        delay(450L)
                        isRefreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullToRefreshState,
            contentPadding = contentPadding,
            color = indicatorColor,
            refreshTexts = ENGINEERING_REFRESH_TEXTS,
            refreshTextStyle = PullToRefreshDefaults.refreshTextStyle.copy(color = indicatorColor),
            content = listContent
        )
    } else {
        listContent()
    }
}

@Composable
private fun MiuixMonospaceCard(
    text: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = MiuixTheme.colorScheme.onSurface,
                style = TabularNumStyle
            )
        }
    }
}
