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
import androidx.compose.ui.unit.dp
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
            HyperGoSectionTitle("外观")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "界面风格",
                    options = UiStyle.entries.map { it.label },
                    selectedIndex = UiStyle.entries.indexOf(state.uiStyle),
                    onSelectedIndexChange = { idx ->
                        UiStyle.entries.getOrNull(idx)?.let(onUiStyleSelected)
                    }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "颜色模式",
                    options = ThemeMode.entries.map { it.label },
                    selectedIndex = ThemeMode.entries.indexOf(state.themeMode),
                    onSelectedIndexChange = { idx ->
                        ThemeMode.entries.getOrNull(idx)?.let(onThemeModeSelected)
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "预测性返回手势",
                    summary = "侧滑返回子页面时显示跟手缩放预览，默认关闭",
                    checked = state.predictiveBackEnabled,
                    onCheckedChange = onPredictiveBackChange
                )
            }
        }

        item(key = "settings_module") {
            HyperGoSectionTitle("模块与入口")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "启用 HyperGO",
                    checked = state.moduleEnabled,
                    onCheckedChange = onModuleEnabledChange
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "调试日志",
                    checked = state.debugLogEnabled,
                    onCheckedChange = onDebugLogEnabledChange
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏桌面图标",
                    summary = "隐藏后可从系统设置或 LSPosed 管理器打开",
                    checked = state.system.engineering.hideLauncherIcon,
                    onCheckedChange = onHideLauncherIconChange
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "系统设置入口配置",
                    trailingText = if (state.system.settingsStorage.injectSettingsEntry) "已启用" else "未启用",
                    onClick = { onOpenSubPage(HyperGoSubPage.SETTINGS_ENHANCE) }
                )
            }
        }

        item(key = "settings_engineering") {
            HyperGoSectionTitle("工程与诊断")
            HyperGoCard {
                HyperGoActionItem(
                    title = "作用域同步与进程热重载",
                    summary = "查看激活状态、单包重启及 API 102 热重载",
                    trailingText = if (fw.isBound) "${fw.scopes.size}/${SystemModuleCatalog.declaredScopes.size}" else "未绑定",
                    onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "安全模式与日志诊断工具",
                    summary = "崩溃熔断、反射缓存、日志查看、键值检查与 Root 终端",
                    trailingText = if (state.system.engineering.safeModeFuseEnabled) "已保护" else "关闭",
                    onClick = { onOpenSubPage(HyperGoSubPage.DIAGNOSTICS_LOGS) }
                )
            }
        }

        item(key = "settings_backup") {
            HyperGoSectionTitle("配置备份与重置")
            HyperGoCard {
                HyperGoActionItem(
                    title = "导出配置备份（JSON）",
                    onClick = onExportBackup
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "导入配置恢复（JSON）",
                    onClick = onImportBackup
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "重置状态栏配置",
                    onClick = { showResetSbConfirm = true }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "一键重置全部配置",
                    onClick = { showResetAllConfirm = true }
                )
            }
        }
    }

    HyperGoConfirmDialog(
        show = showResetSbConfirm,
        title = "重置状态栏配置",
        message = "恢复所有状态栏开关与参数为默认值？重置后将立即同步生效。",
        confirmText = "重置",
        dismissText = "取消",
        isDestructive = true,
        onConfirm = {
            showResetSbConfirm = false
            onResetStatusBarConfig()
        },
        onDismiss = { showResetSbConfirm = false }
    )

    HyperGoConfirmDialog(
        show = showResetAllConfirm,
        title = "一键重置全部配置",
        message = "将状态栏、应用、隐私反诈、系统框架与工程设置全部恢复默认值？",
        confirmText = "全部重置",
        dismissText = "取消",
        isDestructive = true,
        onConfirm = {
            showResetAllConfirm = false
            onResetAllConfig()
        },
        onDismiss = { showResetAllConfirm = false }
    )
}
