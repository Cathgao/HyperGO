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
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.listPadding
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun SettingsScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onThemeModeSelected: (ThemeMode) -> Unit,
    onPredictiveBackChange: (Boolean) -> Unit = {},
    onModuleEnabledChange: (Boolean) -> Unit,
    onUpdateCheckChange: (Boolean) -> Unit,
    onAnnouncementsChange: (Boolean) -> Unit,
    onHideLauncherIconChange: (Boolean) -> Unit,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onExportBackup: () -> Unit,
    onShareSettings: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenBigChange: () -> Unit,
    onResetStatusBarConfig: () -> Unit,
    onResetAllConfig: () -> Unit
) {
    var showResetSbConfirm by rememberSaveable { mutableStateOf(false) }
    var showResetAllConfirm by rememberSaveable { mutableStateOf(false) }
    val fw = state.framework

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = listPadding(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item(key = "settings_appearance") {
            val context = LocalContext.current
            var language by remember { mutableStateOf(AppLanguage.current(context)) }
            HyperGoSectionTitle(stringResource(R.string.appearance))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.interface_style),
                    trailingText = stringResource(state.appearance.theme.labelRes),
                    onClick = { onOpenSubPage(HyperGoSubPage.APPEARANCE) }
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
                    title = stringResource(R.string.update_check),
                    summary = stringResource(R.string.update_check_summary),
                    checked = state.updateCheckEnabled,
                    onCheckedChange = onUpdateCheckChange
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.announcements_setting),
                    summary = stringResource(R.string.announcements_setting_summary),
                    checked = state.announcementsEnabled,
                    onCheckedChange = onAnnouncementsChange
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
                    onClick = { onOpenSubPage(HyperGoSubPage.SYSTEM_SETTINGS) }
                )
            }
        }

        item(key = "settings_engineering") {
            HyperGoSectionTitle(stringResource(R.string.engineering_and_diagnostics))
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.scope_sync_and_process_hot_reload),
                    summary = stringResource(R.string.scope_sync_and_process_hot_reload_summary),
                    trailingText = if (fw.isBound) ModuleScopes.ratio(fw.scopes).let { (selected, all) -> "$selected/$all" } else stringResource(R.string.framework_unbound),
                    onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.page_run_record),
                    summary = stringResource(R.string.page_run_record_summary),
                    trailingText = if (state.notWorkingCount > 0) notWorkingTitle(state) else null,
                    onClick = { onOpenSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS) }
                )
            }
        }

        item(key = "settings_backup") {
            HyperGoSectionTitle(stringResource(R.string.backup_and_reset))
            HyperGoCard {
                state.bigChange?.let { change ->
                    HyperGoActionItem(
                        title = stringResource(R.string.before_big_change),
                        summary = change.describe(LocalContext.current),
                        onClick = onOpenBigChange
                    )
                    HyperGoDivider()
                }
                HyperGoActionItem(
                    title = stringResource(R.string.page_share_settings),
                    summary = stringResource(R.string.page_share_settings_summary),
                    onClick = onShareSettings
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.page_import_settings),
                    summary = stringResource(R.string.page_import_settings_summary),
                    onClick = onImportBackup
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.full_backup),
                    summary = stringResource(R.string.full_backup_summary),
                    onClick = onExportBackup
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
        message = stringResource(R.string.reset_status_bar_message) + "\n\n" + stringResource(R.string.reset_can_be_restored),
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
        message = stringResource(R.string.reset_all_message) + "\n\n" + stringResource(R.string.reset_can_be_restored),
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
