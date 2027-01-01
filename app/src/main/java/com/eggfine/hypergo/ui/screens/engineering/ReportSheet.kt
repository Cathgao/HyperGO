package com.eggfine.hypergo.ui.screens.engineering

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.data.ReportExporter
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.problemForm
import com.eggfine.hypergo.ui.screens.rememberPageOpener

/** Collects the file that the form for a problem asks for, and then leads to the form. */
@Composable
internal fun ReportSheet(
    show: Boolean,
    state: HyperGoUiState,
    onDismiss: () -> Unit,
    onShareReport: (withModules: Boolean) -> Unit,
    onSaveReport: (target: Uri, withModules: Boolean) -> Unit,
    offersForm: Boolean = false
) {
    val context = LocalContext.current
    val openPage = rememberPageOpener()
    // Which modules someone has is their business, so this starts turned off each time.
    var withModules by rememberSaveable { mutableStateOf(false) }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) onSaveReport(it, withModules)
    }
    HyperGoBottomSheet(show = show, title = stringResource(R.string.run_export), onDismiss = onDismiss) {
        ExportContents(
            isWorking = state.isExporting,
            saved = state.savedReport,
            isShared = state.isReportShared,
            withModules = withModules,
            onModulesChange = { withModules = it },
            onSave = { savePicker.launch(ReportExporter.fileName()) },
            onShare = { onShareReport(withModules) },
            onReport = { openPage(state.problemForm(context)) },
            offersForm = offersForm
        )
    }
}

@Composable
private fun ExportContents(
    isWorking: Boolean,
    saved: String?,
    isShared: Boolean,
    withModules: Boolean,
    onModulesChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    /** Whether the form can also be opened without a new file, by who already has one. */
    offersForm: Boolean
) {
    val context = LocalContext.current
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onModulesChange)
    Column {
        PageText(
            stringResource(R.string.run_export_summary),
            LocalHyperGoColors.current.secondaryText, 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        // Takes the height that is left, so that the buttons stay on the screen with large text.
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            listOf(
                R.string.run_export_device to R.string.run_export_device_summary,
                R.string.run_export_settings to R.string.run_export_settings_summary,
                R.string.run_export_results to null,
                R.string.run_export_log to R.string.run_export_log_summary
            ).forEach { (title, summary) ->
                HyperGoActionItem(title = stringResource(title), summary = summary?.let { stringResource(it) })
                HyperGoDivider()
            }
            HyperGoSwitchItem(
                title = stringResource(R.string.run_export_modules),
                summary = stringResource(R.string.run_export_modules_summary),
                checked = withModules,
                enabled = !isWorking,
                onCheckedChange = {
                    if (it && InstalledApps.needsPermission(context)) permissionRequest.launch(InstalledApps.LIST_PERMISSION) else onModulesChange(it)
                }
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HyperGoDialogButton(
                text = stringResource(R.string.run_share),
                onClick = onShare,
                enabled = !isWorking,
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(if (isWorking) R.string.run_exporting else R.string.run_save),
                onClick = onSave,
                isPrimary = saved == null,
                enabled = !isWorking,
                modifier = Modifier.weight(1f)
            )
        }
        if (saved == null && !isShared) {
            if (offersForm) HyperGoActionItem(title = stringResource(R.string.report_has_file), onClick = onReport)
            return@Column
        }
        PageText(
            if (saved != null) stringResource(R.string.run_saved, saved) else stringResource(R.string.run_save_first),
            LocalHyperGoColors.current.primaryText, 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        HyperGoDialogButton(
            text = stringResource(R.string.run_report_on_github),
            onClick = onReport,
            isPrimary = saved != null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
