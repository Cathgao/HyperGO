package com.eggfine.hypergo.ui.screens.engineering

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.PausedTarget
import com.eggfine.hypergo.data.ReportExporter
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.HookReport.State
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.RunRecord
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HighlightGroup
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.sidePadding
import com.eggfine.hypergo.ui.problemForm
import com.eggfine.hypergo.ui.screens.notWorkingTitle
import com.eggfine.hypergo.ui.screens.rememberPageOpener
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val SYSTEM = "system"

/** What HyperGO does in the hooked apps, and what went wrong, in words that need no log. */
@Composable
fun RunRecordPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onDebugLogEnabledChange: (Boolean) -> Unit,
    onRestartApp: (String) -> Unit,
    onResume: (String) -> Unit,
    onResumeLauncher: () -> Unit,
    onShareReport: (withModules: Boolean) -> Unit,
    onSaveReport: (target: Uri, withModules: Boolean) -> Unit
) {
    val record = state.runRecord
    var problem by remember { mutableStateOf<RunRecord.Problem?>(null) }
    var app by remember { mutableStateOf<RunRecord.AppRecord?>(null) }
    var isExporting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val openPage = rememberPageOpener()
    // Which modules someone has is their business, so this starts turned off each time.
    var withModules by rememberSaveable { mutableStateOf(false) }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) onSaveReport(it, withModules)
    }

    Box(Modifier.fillMaxSize()) {
        HyperGoPageList(PaddingValues(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 72.dp), modifier) {
            item(key = "summary") { Summary(state, record) }
            items(record?.paused.orEmpty()) { PausedCard(it, onResume) }
            if (state.isLauncherStopped) item(key = "launcher") {
                PausedCard(appName(RunRecord.LAUNCHER), stringResource(R.string.run_launcher_details), onResumeLauncher)
            }

            if (record != null && record.problems.isNotEmpty()) item(key = "problems") {
                HyperGoSectionTitle(stringResource(R.string.run_attention))
                HyperGoCard {
                    // A page can be named like an app further down.
                    HighlightGroup(R.string.run_attention) {
                        record.problems.forEachIndexed { index, each ->
                            if (index > 0) HyperGoDivider()
                            HyperGoActionItem(
                                title = stringResource(each.page.titleRes),
                                summary = stringResource(R.string.setting_group_value, appName(each.packageName), each.line()),
                                trailingContent = { StateTag(each.shownState) },
                                onClick = { problem = each }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            if (record != null) item(key = "apps") {
                HyperGoSectionTitle(stringResource(R.string.run_apps))
                HyperGoCard {
                    record.apps.forEach { each ->
                        HyperGoActionItem(
                            title = appName(each.packageName),
                            summary = each.summary(),
                            trailingContent = if (each.isPaused) ({ Tag(stringResource(R.string.run_state_paused), Tone.BAD) }) else null,
                            onClick = { app = each }
                        )
                        HyperGoDivider()
                    }
                    val idle = remember(state.framework.scopes, record) {
                        val running = record.apps.mapTo(HashSet()) { it.packageName }
                        ModuleScopes.available(state.framework.scopes)
                            .count { (name, _) -> ModuleScopes.isSelected(name, state.framework.scopes) && name !in running }
                    }
                    HyperGoActionItem(
                        title = stringResource(R.string.run_apps_idle),
                        summary = stringResource(R.string.run_apps_idle_summary),
                        trailingText = idle.toString()
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item(key = "more") {
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.debug_log),
                        summary = stringResource(R.string.run_debug_summary),
                        checked = state.debugLogEnabled,
                        onCheckedChange = onDebugLogEnabledChange
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.run_export_log),
                        trailingText = stringResource(R.string.needs_root),
                        onClick = { onOpenSubPage(HyperGoSubPage.FULL_LOG) }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.page_advanced_tools),
                        summary = stringResource(R.string.page_advanced_tools_summary),
                        onClick = { onOpenSubPage(HyperGoSubPage.ADVANCED_TOOLS) }
                    )
                }
            }
        }
        val page = LocalHyperGoColors.current.pageBackground
        HyperGoDialogButton(
            text = stringResource(R.string.run_export),
            onClick = { isExporting = true },
            isPrimary = true,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // The list fades out below the button instead of showing through around it.
                .background(Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.35f to page))
                .padding(sidePadding())
                .padding(start = 16.dp, end = 16.dp, top = 24.dp)
                .padding(bottom = contentPadding.calculateBottomPadding() + 12.dp)
        )
    }

    KeptSheet(problem, title = { stringResource(it.page.titleRes) }, onDismiss = { problem = null }) {
        ProblemDetails(
            problem = it,
            onOpenSettings = {
                problem = null
                onOpenSubPage(it.page)
            },
            onReport = { openPage(state.problemForm(context, it)) },
            onRestart = {
                problem = null
                onRestartApp(it.packageName)
            }
        )
    }
    KeptSheet(app, title = { appName(it.packageName) }, onDismiss = { app = null }) {
        AppDetails(
            app = it,
            onSelect = { feature ->
                app = null
                if (feature.problem != null) problem = feature.problem else onOpenSubPage(feature.page)
            },
            onRestart = {
                app = null
                onRestartApp(it.packageName)
            }
        )
    }
    HyperGoBottomSheet(show = isExporting, title = stringResource(R.string.run_export), onDismiss = { isExporting = false }) {
        ExportContents(
            isWorking = state.isExporting,
            saved = state.savedReport,
            isShared = state.isReportShared,
            withModules = withModules,
            onModulesChange = { withModules = it },
            onSave = { savePicker.launch(ReportExporter.fileName()) },
            onShare = { onShareReport(withModules) },
            onReport = { openPage(state.problemForm(context)) }
        )
    }
}

private fun <T> androidx.compose.foundation.lazy.LazyListScope.items(list: List<T>, content: @Composable (T) -> Unit) =
    list.forEach { each -> item { content(each) } }

/** A sheet about [value] that keeps showing it while it slides out. */
@Composable
private fun <T : Any> KeptSheet(value: T?, title: @Composable (T) -> String, onDismiss: () -> Unit, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    val shown = last ?: return
    HyperGoBottomSheet(show = value != null, title = title(shown), onDismiss = onDismiss) { content(shown) }
}

@Composable
private fun Summary(state: HyperGoUiState, record: RunRecord?) {
    val problems = record?.problems?.size ?: 0
    val withErrors = problems - (record?.notWorking?.size ?: 0)
    val (tone, title, details) = when {
        !state.framework.isBound -> Triple(Tone.OFF, stringResource(R.string.status_inactive), stringResource(R.string.run_inactive_details))
        record == null -> Triple(Tone.OFF, stringResource(R.string.run_no_answer), stringResource(R.string.run_no_answer_details))
        // The cards below say it all.
        problems == 0 && state.notWorkingCount > 0 -> return
        state.notWorkingCount > 0 -> Triple(
            Tone.WARNING,
            notWorkingTitle(state),
            if (withErrors > 0) {
                stringResource(R.string.run_others_had_errors, withErrors, record.workingCount)
            } else {
                stringResource(R.string.run_others_fine, record.workingCount)
            }
        )
        problems > 0 -> Triple(
            Tone.WARNING,
            stringResource(R.string.run_attention_count, problems),
            stringResource(R.string.run_others_fine, record.workingCount)
        )
        else -> Triple(Tone.GOOD, stringResource(R.string.run_all_good), stringResource(R.string.run_all_good_details, record.workingCount))
    }
    HyperGoCard { SummaryRow(tone, title, details) }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SummaryRow(tone: Tone, title: String, details: String) {
    val (color, background) = tone.colors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center
        ) { PageText(if (tone == Tone.GOOD) "✓" else "!", color, 20.sp, FontWeight.Bold) }
        Column(Modifier.weight(1f)) {
            PageText(title, LocalHyperGoColors.current.primaryText, 18.sp, FontWeight.Medium)
            PageText(details, LocalHyperGoColors.current.secondaryText, 14.sp)
        }
    }
}

@Composable
private fun PausedCard(target: PausedTarget, onResume: (String) -> Unit) = PausedCard(
    name = appName(target.name),
    details = stringResource(
        if (target.name == SYSTEM) R.string.run_paused_system_details else R.string.run_paused_details, target.count
    ),
    onResume = { onResume(target.name) }
)

@Composable
private fun PausedCard(name: String, details: String, onResume: () -> Unit) {
    HyperGoCard {
        SummaryRow(tone = Tone.BAD, title = stringResource(R.string.run_paused_title, name), details = details)
        HyperGoDialogButton(
            text = stringResource(R.string.run_resume),
            onClick = onResume,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        )
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun RunRecord.Problem.line(): String = when {
    state == State.STOPPED -> stringResource(R.string.run_line_stopped)
    state == State.NOT_FOUND -> stringResource(R.string.run_line_none)
    failedToStart -> stringResource(R.string.run_failed_to_start)
    else -> stringResource(R.string.run_line_failed, failures)
}

/** As it is counted: what failed at the start has no effect either, and what is not in use is not missed. */
private val RunRecord.Problem.shownState: State
    get() = if (!isInUse) State.OFF else if (state == State.FAILED && isNotWorking) State.NOT_FOUND else state

@Composable
private fun RunRecord.AppRecord.summary(): String {
    val counts = listOfNotNull(
        workingCount.takeIf { it > 0 }?.let { stringResource(R.string.run_count_ok, it) },
        problemCount.takeIf { it > 0 }?.let { stringResource(R.string.run_count_problems, it) }
    ).ifEmpty { listOf(stringResource(R.string.run_count_none)) }
        .joinToString(stringResource(R.string.list_separator))
    return if (isOutdated) counts + "\n" + stringResource(R.string.run_outdated) else counts
}

@Composable
private fun ProblemDetails(problem: RunRecord.Problem, onOpenSettings: () -> Unit, onReport: () -> Unit, onRestart: () -> Unit) {
    val context = LocalContext.current
    val feedback = LocalHyperGoFeedback.current
    val copied = stringResource(R.string.copied_label, stringResource(R.string.run_details))
    val name = appName(problem.packageName)
    val colors = LocalHyperGoColors.current
    Column(
        Modifier
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PageText(name, colors.secondaryText, 14.sp)
            PageText(
                when {
                    problem.state == State.STOPPED -> stringResource(R.string.run_why_stopped, name)
                    problem.state == State.NOT_FOUND -> stringResource(R.string.run_why_none, name)
                    problem.failedToStart -> stringResource(R.string.run_failed_to_start)
                    else -> stringResource(R.string.run_why_failed)
                },
                colors.primaryText, 16.sp
            )
            PageText(stringResource(R.string.run_todo), colors.secondaryText, 14.sp)
        }
        HyperGoActionItem(title = stringResource(R.string.run_open_settings), onClick = onOpenSettings)
        HyperGoDivider()
        HyperGoActionItem(
            title = stringResource(R.string.run_report_this),
            summary = stringResource(R.string.run_report_this_summary),
            onClick = onReport
        )
        CodeText(problem.details, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HyperGoDialogButton(
            text = stringResource(R.string.copy),
            onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("HyperGO", problem.details))
                feedback(copied)
            },
            modifier = Modifier.weight(1f)
        )
        // Restarting the system means restarting the phone, which has its own place in the app.
        if (problem.packageName != SYSTEM) HyperGoDialogButton(
            text = stringResource(R.string.run_restart_app, name),
            onClick = onRestart,
            isPrimary = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AppDetails(app: RunRecord.AppRecord, onSelect: (RunRecord.PageState) -> Unit, onRestart: () -> Unit) {
    Column(
        Modifier
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
    ) {
        app.features.forEachIndexed { index, feature ->
            if (index > 0) HyperGoDivider()
            HyperGoActionItem(
                title = stringResource(feature.page.titleRes),
                trailingContent = { StateTag(feature.problem?.shownState ?: feature.state) },
                onClick = { onSelect(feature) }
            )
        }
        if (app.missed.isNotEmpty()) {
            PageText(
                stringResource(R.string.run_missed),
                LocalHyperGoColors.current.secondaryText, 14.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
            CodeText(app.missed, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
    if (app.packageName != SYSTEM) HyperGoDialogButton(
        text = stringResource(R.string.run_restart_app, appName(app.packageName)),
        onClick = onRestart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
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
    onReport: () -> Unit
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
        if (saved == null && !isShared) return@Column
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

/** The name the phone shows for the app, which is shorter than the one in the list of scopes. */
@Composable
internal fun appName(packageName: String): String {
    val context = LocalContext.current
    if (packageName == SYSTEM) return stringResource(R.string.system_framework)
    val label = remember(packageName) { context.labelOf(packageName) }
    return label ?: SystemModuleCatalog.declaredScopes.firstOrNull { it.first == packageName }?.let { stringResource(it.second) } ?: packageName
}

private fun Context.labelOf(packageName: String): String? = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()?.takeIf { it.isNotBlank() && it != packageName }

internal enum class Tone { GOOD, WARNING, BAD, OFF }

/** Text and background, readable on each other in both themes. */
@Composable
internal fun Tone.colors(): Pair<Color, Color> {
    val isDark = LocalIsDarkTheme.current
    return when (this) {
        Tone.GOOD -> if (isDark) Color(0xFF7FD7A0) to Color(0xFF173322) else Color(0xFF1A7F45) to Color(0xFFE4F6EB)
        Tone.WARNING -> if (isDark) Color(0xFFFFC266) to Color(0xFF38290F) else Color(0xFF8A5200) to Color(0xFFFFF3DC)
        Tone.BAD -> if (isDark) Color(0xFFFF9C93) to Color(0xFF3A1D1B) else Color(0xFFC42B23) to Color(0xFFFDECEA)
        Tone.OFF -> LocalHyperGoColors.current.let { it.secondaryText to it.elevatedSurface }
    }
}

@Composable
private fun StateTag(state: State) {
    @StringRes val text: Int
    val tone: Tone
    when (state) {
        State.WORKING -> { text = R.string.run_state_ok; tone = Tone.GOOD }
        State.NOT_FOUND -> { text = R.string.run_state_none; tone = Tone.WARNING }
        State.FAILED -> { text = R.string.run_state_failed; tone = Tone.WARNING }
        State.STOPPED -> { text = R.string.run_state_stopped; tone = Tone.BAD }
        State.OFF -> { text = R.string.run_state_off; tone = Tone.OFF }
    }
    Tag(stringResource(text), tone)
}

@Composable
internal fun Tag(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val (color, background) = tone.colors()
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) { PageText(text, color, 12.sp, FontWeight.Medium, maxLines = 1) }
}

@Composable
internal fun PageText(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified
) = when (LocalUiStyle.current) {
    UiStyle.MIUIX -> MiuixText(
        text = text, color = color, fontSize = size, fontWeight = weight, lineHeight = size * 1.4f, maxLines = maxLines, textAlign = align, modifier = modifier
    )
    UiStyle.NATIVE -> M3Text(
        text = text, color = color, fontSize = size, fontWeight = weight, lineHeight = size * 1.4f, maxLines = maxLines, textAlign = align, modifier = modifier
    )
}

/** Text for the developer. It wraps, so nothing has to be scrolled sideways. */
@Composable
internal fun CodeText(text: String, modifier: Modifier = Modifier) {
    val colors = LocalHyperGoColors.current
    SelectionContainer(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .padding(12.dp)
    ) {
        val style = if (LocalUiStyle.current == UiStyle.MIUIX) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = style.copy(color = colors.primaryText, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
        )
    }
}
