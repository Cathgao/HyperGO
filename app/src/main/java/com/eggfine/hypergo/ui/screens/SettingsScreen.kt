package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle

@Composable
fun SettingsScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onUiStyleSelected: (UiStyle) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onPredictiveBackChange: (Boolean) -> Unit = {},
    onModuleEnabledChange: (Boolean) -> Unit,
    onDebugLogEnabledChange: (Boolean) -> Unit,
    onHideLauncherIconChange: (Boolean) -> Unit,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onResetStatusBarConfig: () -> Unit,
    onResetAllConfig: () -> Unit
) {
    var showResetSbConfirm by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    val fw = state.framework

    val isNative = LocalUiStyle.current == UiStyle.NATIVE

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        if (isNative && !state.feedbackMessage.isNullOrBlank()) {
            item(key = "settings_feedback") {
                HyperGoCard {
                    HyperGoActionItem(
                        title = state.feedbackMessage
                    )
                }
            }
        }

        item(key = "settings_appearance") {
            val context = LocalContext.current
            var language by remember { mutableStateOf(AppLanguage.current(context)) }
            HyperGoSectionTitle(stringResource(R.string.appearance))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.interface_style),
                    options = UiStyle.entries.map { stringResource(it.labelRes) },
                    selectedIndex = UiStyle.entries.indexOf(state.uiStyle),
                    onSelectedIndexChange = { idx ->
                        UiStyle.entries.getOrNull(idx)?.let(onUiStyleSelected)
                    }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.color_mode),
                    options = ThemeMode.entries.map { stringResource(it.labelRes) },
                    selectedIndex = ThemeMode.entries.indexOf(state.themeMode),
                    onSelectedIndexChange = { idx ->
                        ThemeMode.entries.getOrNull(idx)?.let(onThemeModeSelected)
                    }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.language),
                    summary = stringResource(R.string.language_summary),
                    options = AppLanguage.entries.map { it.autonym ?: stringResource(R.string.follow_system) },
                    selectedIndex = language.ordinal,
                    onSelectedIndexChange = { idx ->
                        AppLanguage.entries.getOrNull(idx)?.let {
                            language = it
                            it.applyTo(context)
                        }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.predictive_back_gesture),
                    summary = stringResource(R.string.predictive_back_gesture_summary),
                    checked = state.predictiveBackEnabled,
                    onCheckedChange = onPredictiveBackChange
                )
            }
        }

        item(key = "settings_module") {
            HyperGoSectionTitle(stringResource(R.string.module_and_entry_points))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_hypergo),
                    checked = state.moduleEnabled,
                    onCheckedChange = onModuleEnabledChange
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.debug_log),
                    checked = state.debugLogEnabled,
                    onCheckedChange = onDebugLogEnabledChange
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_launcher_icon),
                    summary = stringResource(R.string.hide_launcher_icon_summary),
                    checked = state.system.engineering.hideLauncherIcon,
                    onCheckedChange = onHideLauncherIconChange
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.settings_entry),
                    trailingText = if (state.system.settingsStorage.injectSettingsEntry) stringResource(R.string.state_enabled) else stringResource(R.string.state_disabled),
                    onClick = { onOpenSubPage(HyperGoSubPage.SETTINGS_ENHANCE) }
                )
            }
        }

        item(key = "settings_engineering") {
            HyperGoSectionTitle(stringResource(R.string.engineering_and_diagnostics))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.scope_sync_and_process_hot_reload),
                    summary = stringResource(R.string.scope_sync_and_process_hot_reload_summary),
                    trailingText = if (fw.isBound) "${fw.scopes.size}/${SystemModuleCatalog.declaredScopes.size}" else stringResource(R.string.framework_unbound),
                    onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.safe_mode_and_diagnostic_tools),
                    summary = stringResource(R.string.safe_mode_and_diagnostic_tools_summary),
                    trailingText = if (state.system.engineering.safeModeFuseEnabled) stringResource(R.string.state_protected) else stringResource(R.string.state_off_closed),
                    onClick = { onOpenSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS) }
                )
            }
        }

        item(key = "settings_backup") {
            HyperGoSectionTitle(stringResource(R.string.backup_and_reset))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.export_settings_json),
                    onClick = onExportBackup
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.import_settings_json),
                    onClick = onImportBackup
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.reset_status_bar_settings),
                    onClick = { showResetSbConfirm = true }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.reset_all_settings),
                    onClick = { showResetAllConfirm = true }
                )
            }
        }
    }

    HyperGoConfirmDialog(
        show = showResetSbConfirm,
        title = stringResource(R.string.reset_status_bar_settings),
        message = stringResource(R.string.reset_status_bar_message),
        confirmText = stringResource(R.string.reset),
        dismissText = stringResource(R.string.cancel),
        isDestructive = true,
        onConfirm = {
            showResetSbConfirm = false
            onResetStatusBarConfig()
        },
        onDismiss = { showResetSbConfirm = false }
    )

    HyperGoConfirmDialog(
        show = showResetAllConfirm,
        title = stringResource(R.string.reset_all_settings),
        message = stringResource(R.string.reset_all_message),
        confirmText = stringResource(R.string.reset_all),
        dismissText = stringResource(R.string.cancel),
        isDestructive = true,
        onConfirm = {
            showResetAllConfirm = false
            onResetAllConfig()
        },
        onDismiss = { showResetAllConfirm = false }
    )
}
