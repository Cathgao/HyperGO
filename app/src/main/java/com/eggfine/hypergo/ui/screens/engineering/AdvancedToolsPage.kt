package com.eggfine.hypergo.ui.screens.engineering

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.hook.core.EngineeringConfig
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoInfoRow
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable

/** Settings and tools that are only of use when something does not work. */
@Composable
fun AdvancedToolsPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdateEngineering: ((EngineeringConfig) -> EngineeringConfig) -> Unit,
    onRebuildDexKitCache: () -> Unit,
    onClearNativeHomeFuse: () -> Unit,
    onRunTerminalCommand: (String) -> Unit
) {
    val eng = state.system.engineering
    var command by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("getprop ro.mi.os.version.incremental")) }
    val opensTerminal = LocalHighlightedRow.current?.title == stringResource(R.string.root_diagnostic_terminal)
    var showTerminal by rememberSaveable { mutableStateOf(opensTerminal) }
    var showValues by rememberSaveable { mutableStateOf(false) }

    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.safe_mode_crash_fuse))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_host_crash_fuse),
                    summary = stringResource(R.string.enable_host_crash_fuse_summary),
                    checked = eng.safeModeFuseEnabled,
                    onCheckedChange = { v -> onUpdateEngineering { it.copy(safeModeFuseEnabled = v) } }
                )
                HyperGoReveal(eng.safeModeFuseEnabled) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.fuse_threshold),
                        value = eng.safeModeFuseThreshold.toFloat(),
                        valueRange = 1f..10f,
                        defaultValue = 3f,
                        unitSuffix = stringResource(R.string.unit_times),
                        isInteger = true,
                        valueLabel = { stringResource(R.string.value_times, it.roundToInt()) },
                        onValueChangeFinished = { v ->
                            onUpdateEngineering { it.copy(safeModeFuseThreshold = v.roundToInt().coerceIn(1, 10)) }
                        }
                    )
                }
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
                HyperGoActionItem(
                    title = stringResource(R.string.clear_and_rebuild_dexkit_cache),
                    summary = stringResource(R.string.clear_and_rebuild_dexkit_cache_summary),
                    onClick = onRebuildDexKitCache
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.zero_dex_launcher_native_hook_probe))
            HyperGoCard {
                HyperGoInfoRow(
                    title = stringResource(R.string.double_crash_fuse),
                    value = stringResource(
                        if (state.nativeHomeFuseTripped) R.string.fuse_tripped_stock_behavior_restored else R.string.normal_not_tripped
                    )
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.view_full_launcher_native_probe_log),
                    trailingText = stringResource(R.string.needs_root),
                    onClick = {
                        val missing = HyperGoApp.str(R.string.native_probe_log_missing).replace("'", "'\\''")
                        command = TextFieldValue("cat ${DiagnosticTools.LAUNCHER_LOG_FILE} 2>/dev/null || echo '$missing'")
                        showTerminal = true
                        onRunTerminalCommand(command.text)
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
                HyperGoActionItem(title = stringResource(R.string.settings_key_inspector), onClick = { showValues = true })
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.root_diagnostic_terminal),
                    trailingText = stringResource(R.string.needs_root),
                    onClick = { showTerminal = true }
                )
            }
        }
    }

    HyperGoBottomSheet(
        show = showTerminal,
        title = stringResource(R.string.root_diagnostic_terminal),
        onDismiss = { showTerminal = false }
    ) {
        fun run() {
            if (command.text.isNotBlank()) onRunTerminalCommand(command.text.trim())
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperGoDialogTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = stringResource(R.string.enter_root_shell_command),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { run() })
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HyperGoDialogButton(
                    text = stringResource(R.string.run),
                    onClick = ::run,
                    isPrimary = true,
                    enabled = command.text.isNotBlank(),
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.terminalOutput.isNotBlank()) Scrolling { CodeText(state.terminalOutput) }
        }
    }

    HyperGoBottomSheet(
        show = showValues,
        title = stringResource(R.string.settings_key_inspector),
        onDismiss = { showValues = false }
    ) {
        var filter by remember { mutableStateOf(TextFieldValue()) }
        val shown = remember(state.prefsSnapshot, filter.text) {
            state.prefsSnapshot.entries.filter { (key, value) -> filter.text.trim() in "$key = $value" }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HyperGoDialogTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = stringResource(R.string.filter_by_key_or_value_matched, shown.size, state.prefsSnapshot.size)
            )
            val text = shown.take(200).joinToString("\n") { (key, value) -> "$key = $value" }
            Scrolling { CodeText(text.ifEmpty { stringResource(R.string.no_matching_keys) }) }
        }
    }
}

@Composable
private fun Scrolling(content: @Composable () -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .heightIn(max = 420.dp)
        .verticalScroll(rememberScrollState())
) { content() }
