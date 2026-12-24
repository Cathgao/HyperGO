package com.eggfine.hypergo.ui.screens.engineering

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.EngineeringConfig
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.PullToRefreshDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

    val scopes = remember(fw.scopes) { ModuleScopes.available(fw.scopes) }
    val missingScopes = remember(fw.scopes) { ModuleScopes.missing(fw.scopes) }
    val totalScopes = scopes.size
    val activeScopeCount = totalScopes - missingScopes.size

    val listContent: @Composable () -> Unit = {
        HyperGoPageList(contentPadding, modifier) {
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
                        summary = stringResource(R.string.runs_asynchronously_through_libxposed_api_102),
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

                    scopes.forEach { (pkg, labelRes) ->
                        val isActive = ModuleScopes.isSelected(pkg, fw.scopes)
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
