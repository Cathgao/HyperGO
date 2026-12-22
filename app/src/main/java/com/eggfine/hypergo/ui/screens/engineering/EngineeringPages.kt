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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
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

@Composable
private fun engineeringRefreshTexts(): List<String> = listOf(
    stringResource(R.string.pull_down_refresh),
    stringResource(R.string.release_refresh),
    stringResource(R.string.refreshing),
    stringResource(R.string.refreshed)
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
                            title = stringResource(R.string.result),
                            summary = state.feedbackMessage
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.process_hot_reload_section))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.allow_hot_reload_regular_app_scopes),
                        summary = stringResource(R.string.allow_hot_reload_regular_app_scopes_summary),
                        checked = eng.enableHotReload,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(enableHotReload = v) } }
                    )
                    BasicComponent(
                        title = stringResource(R.string.running_host_processes),
                        endActions = {
                            Text(
                                text = if (fw.isBound) stringResource(R.string.value_count, fw.runningTargetCount) else stringResource(R.string.framework_not_connected),
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    )
                    ArrowPreference(
                        title = stringResource(R.string.hot_reload_all_running_targets),
                        summary = if (fw.supportsHotReload) stringResource(R.string.runs_asynchronously_through_libxposed_api_102) else stringResource(R.string.requires_lsposed_api_102_plus),
                        onClick = onTriggerHotReload
                    )
                    ArrowPreference(
                        title = stringResource(R.string.refresh_framework_connection),
                        onClick = onRefreshFramework
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.scope_sync_active, activeScopeCount, totalScopes))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    ArrowPreference(
                        title = if (missingScopes.isEmpty()) stringResource(R.string.all_declared_scopes_are_ready) else stringResource(R.string.request_missing_scopes, missingScopes.size),
                        summary = if (missingScopes.isEmpty()) stringResource(R.string.tap_refresh_framework_status) else stringResource(R.string.requests_scopes_through_lsposed_service),
                        endActions = {
                            Text(
                                text = if (missingScopes.isEmpty()) stringResource(R.string.ready) else stringResource(R.string.missing),
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        },
                        onClick = {
                            if (missingScopes.isEmpty()) onRefreshFramework() else onRequestMissingScopes(missingScopes)
                        }
                    )

                    SystemModuleCatalog.declaredScopes.forEach { (pkg, labelRes) ->
                        val isActive = if (pkg == "system") {
                            activeSet.contains("system") || activeSet.contains("android")
                        } else {
                            activeSet.contains(pkg)
                        }
                        ArrowPreference(
                            title = stringResource(labelRes),
                            summary = pkg,
                            endActions = {
                                Text(
                                    text = if (isActive) stringResource(R.string.scope_active) else stringResource(R.string.not_selected),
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
            refreshTexts = engineeringRefreshTexts(),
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
        val msg = HyperGoApp.str(R.string.copied_label, label)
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
                HyperGoSectionTitle(stringResource(R.string.safe_mode_crash_fuse))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.enable_host_crash_fuse),
                        summary = stringResource(R.string.enable_host_crash_fuse_summary),
                        checked = eng.safeModeFuseEnabled,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(safeModeFuseEnabled = v) } }
                    )
                    if (eng.safeModeFuseEnabled) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.fuse_threshold),
                            value = eng.safeModeFuseThreshold.toFloat(),
                            valueRange = 1f..10f,
                            defaultValue = 3f,
                            unitSuffix = stringResource(R.string.unit_times),
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { stringResource(R.string.value_times, it.roundToInt()) },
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
                        title = stringResource(R.string.fuse_status),
                        value = if (fuseCount == 0) stringResource(R.string.fuse_normal) else stringResource(R.string.tripped, fuseCount)
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = stringResource(R.string.reflection_cache_entries_classes_fields_methods),
                        value = "${cacheStats.classes} / ${cacheStats.fields} / ${cacheStats.methods}"
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.clear_reflection_cache_and_reset_fuse),
                        onClick = onClearCachesAndFuse
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.copy_full_diagnostic_report),
                        summary = stringResource(R.string.copy_full_diagnostic_report_summary),
                        onClick = { copyText(HyperGoApp.str(R.string.copy_label_diagnostic_report), onBuildReport()) }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.dexkit_persistent_obfuscation_cache))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.enable_cross_process_dexkit_disk_cache),
                        summary = stringResource(R.string.enable_cross_process_dexkit_disk_cache_summary),
                        checked = eng.dexKitCacheEnabled,
                        onCheckedChange = { v -> onUpdateEngineering { it.copy(dexKitCacheEnabled = v) } }
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = stringResource(R.string.current_cache_generation),
                        value = "Epoch #${eng.dexKitCacheEpoch}"
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.clear_and_rebuild_dexkit_cache),
                        summary = stringResource(R.string.clear_and_rebuild_dexkit_cache_summary),
                        onClick = onRebuildDexKitCache
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                val nativeEnabled = state.system.gestureNav.enableZeroDexNativeHomePatch
                val nativeFuseText = when {
                    state.nativeHomeFuseTripped -> stringResource(R.string.fuse_tripped_stock_behavior_restored)
                    else -> stringResource(R.string.normal_not_tripped)
                }
                HyperGoSectionTitle(stringResource(R.string.zero_dex_launcher_native_hook_probe))
                HyperGoCard {
                    HyperGoInfoRow(
                        title = stringResource(R.string.experimental_engine),
                        value = if (nativeEnabled) stringResource(R.string.state_turned_on) else stringResource(R.string.off_by_default)
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = stringResource(R.string.double_crash_fuse),
                        value = nativeFuseText
                    )
                    HyperGoDivider()
                    HyperGoInfoRow(
                        title = stringResource(R.string.latest_probe_summary),
                        value = state.nativeHomeProbeStatus
                            ?: stringResource(R.string.launcher_probe_not_read_yet)
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.view_full_launcher_native_probe_log),
                        summary = stringResource(R.string.view_full_launcher_native_probe_log_summary),
                        trailingText = stringResource(R.string.read),
                        onClick = {
                            inspectTab = 3
                            val cmd = "cat /data/user_de/0/com.miui.home/cache/hypergo_native_probe.log 2>/dev/null || " +
                                "echo '${HyperGoApp.str(R.string.native_probe_log_missing).replace("'", "'\\''")}'"
                            shellInput = cmd
                            onRunTerminalCommand(cmd)
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.clear_launcher_native_fuse),
                        summary = stringResource(R.string.clear_launcher_native_fuse_summary),
                        onClick = onClearNativeHomeFuse
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.debugging_and_inspection_tools))
                HyperGoCard {
                    HyperGoDropdownItem(
                        title = stringResource(R.string.current_view),
                        options = listOf(stringResource(R.string.module_log), stringResource(R.string.fuse_and_error_records), stringResource(R.string.settings_key_inspector), stringResource(R.string.root_diagnostic_terminal)),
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
                                    text = stringResource(R.string.refresh_log),
                                    onClick = onRefreshDiagnostics,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = stringResource(R.string.copy),
                                    onClick = {
                                        copyText(HyperGoApp.str(R.string.copy_label_module_log), state.diagnosticLogs?.moduleLogs.orEmpty())
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = stringResource(R.string.clear),
                                    onClick = onClearLogs,
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            MiuixMonospaceCard(
                                text = state.diagnosticLogs?.moduleLogs ?: stringResource(R.string.reading_log)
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
                                    text = stringResource(R.string.refresh_records),
                                    onClick = onRefreshDiagnostics,
                                    colors = ButtonDefaults.textButtonColors(),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    text = stringResource(R.string.reset_fuse),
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
                                    stringResource(R.string.no_hook_fallbacks_or_fuse_events)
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
                                label = stringResource(R.string.filter_by_key_or_value_matched, filtered.size, state.prefsSnapshot.size),
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            val dumpText = filtered.take(120).joinToString("\n") { (k, v) -> "$k = $v" }
                            MiuixMonospaceCard(
                                text = dumpText.ifBlank { stringResource(R.string.no_matching_keys) }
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
                                label = stringResource(R.string.enter_root_shell_command),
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
                                    text = stringResource(R.string.run),
                                    enabled = shellInput.isNotBlank(),
                                    onClick = { onRunTerminalCommand(shellInput.trim()) },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                )
                                TextButton(
                                    text = stringResource(R.string.system_version),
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
                                    text = stringResource(R.string.security_packages),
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
            refreshTexts = engineeringRefreshTexts(),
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
