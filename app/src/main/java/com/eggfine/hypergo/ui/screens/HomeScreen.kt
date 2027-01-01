package com.eggfine.hypergo.ui.screens

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator as M3LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.Project
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.data.UpdateDownload
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.presetsIcon
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.festive.SnowyPage
import com.eggfine.hypergo.ui.festive.catchesSnow
import com.eggfine.hypergo.ui.setupStepsDone
import com.eggfine.hypergo.ui.status
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Whether the module works, whether there is a newer one, and the way to what the user needs most. */
@Composable
internal fun HomeScreen(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    statusActions: StatusActions,
    updateActions: UpdateActions,
    onDismissAnnouncement: (Announcement) -> Unit,
    onAnswerSupportRequest: (again: Boolean) -> Unit,
    onRebootPhone: () -> Unit,
    onOpenFeatures: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageAt: (HyperGoSubPage, HighlightedRow) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val resources = LocalResources.current
    // A status that needs attention looks as usual.
    val festivity = LocalFestivity.current.takeIf { state.status == ModuleStatus.ACTIVE }
    var showSponsorSheet by remember { mutableStateOf(false) }
    val openPage = rememberPageOpener()
    SnowyPage(festivity, scrollState, modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    top = contentPadding.calculateTopPadding() + if (LocalIsOnLight.current) 16.dp else 6.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                )
        ) {
            StatusHero(state, statusActions)
            Spacer(Modifier.height(if (LocalIsOnLight.current) 0.dp else 12.dp))

            state.announcementOnHome?.let { announcement ->
                AnnouncementCard(
                    announcement = announcement,
                    onOpen = { onOpenSubPage(HyperGoSubPage.ANNOUNCEMENTS) },
                    onDismiss = { onDismissAnnouncement(announcement) }
                )
            }
            state.setupStepsDone?.let { done ->
                SetupSteps(done, onRebootPhone)
                if (state.status == ModuleStatus.INACTIVE) return@Column
            }
            state.update?.let { UpdateCard(it, state.updateDownload, updateActions) }
            if (state.supportRequestOnHome) {
                SupportCard(
                    onLater = { onAnswerSupportRequest(true) },
                    onDonate = {
                        onAnswerSupportRequest(false)
                        showSponsorSheet = true
                    },
                    onStar = {
                        onAnswerSupportRequest(false)
                        openPage(Uri.parse(Project.PAGE))
                    }
                )
            }

            val pinned = state.pinnedOnHome
            val recent = state.recentOnHome
            if (pinned.isNotEmpty()) {
                PinnedItems(
                    items = pinned,
                    state = state,
                    onOpenPage = onOpenSubPage,
                    onOpenFeature = {
                        onOpenSubPageAt(it.targetPage, HighlightedRow(it.title(resources), it.sectionRes))
                    },
                    onUpdateStatusBar = onUpdateStatusBar,
                    onUpdateSystem = onUpdateSystem
                )
            } else {
                HyperGoSectionTitle(stringResource(R.string.pinned_items))
                HyperGoCard(Modifier.catchesSnow()) {
                    HyperGoActionItem(
                        title = stringResource(R.string.home_nothing_pinned),
                        summary = stringResource(R.string.home_nothing_pinned_summary),
                        onClick = onOpenFeatures
                    )
                }
            }
            if (recent.isNotEmpty()) PageTiles(R.string.recent_pages, recent, onOpenSubPage)
            val suggested = state.suggestedOnHome
            if (suggested.isNotEmpty()) PageTiles(R.string.suggested_pages, suggested, onOpenSubPage)
            if (state.offersPresets) {
                Spacer(Modifier.height(6.dp))
                HyperGoCard(Modifier.catchesSnow()) {
                    HyperGoNavEntryItem(
                        icon = presetsIcon,
                        title = stringResource(R.string.home_presets),
                        summary = stringResource(R.string.home_presets_summary),
                        onClick = onOpenPresets
                    )
                }
            }
        }
    }
    SponsorSupportSheet(show = showSponsorSheet, onDismiss = { showSponsorSheet = false })
}

/** What the buttons of the update card do. */
internal class UpdateActions(
    /** `null` where the version is offered in any case. */
    val onIgnore: (() -> Unit)?,
    val onDownload: () -> Unit,
    val onCancel: () -> Unit,
    val onInstall: () -> Unit
)

@Composable
internal fun UpdateCard(update: AppVersion, download: UpdateDownload, actions: UpdateActions) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    val openPage = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.page))) }
            .onFailure { showFeedback(update.page) }
        Unit
    }
    val title = stringResource(R.string.update_to, update.name)
    val summary = when (download) {
        UpdateDownload.None -> stringResource(R.string.update_notes)
        is UpdateDownload.Running -> if (download.total == 0L) {
            stringResource(R.string.update_connecting)
        } else {
            stringResource(
                R.string.update_downloading,
                Formatter.formatShortFileSize(context, download.done),
                Formatter.formatShortFileSize(context, download.total)
            )
        }
        UpdateDownload.Ready -> stringResource(R.string.update_ready)
        is UpdateDownload.Failed -> stringResource(download.reasonRes)
    }
    // The other choice first, then what most people want.
    val ignore = actions.onIgnore?.let { R.string.update_ignore to it }
    val (other, main) = when (download) {
        UpdateDownload.None -> ignore to (R.string.update_now to actions.onDownload)
        is UpdateDownload.Running -> null to (R.string.cancel to actions.onCancel)
        UpdateDownload.Ready -> ignore to (R.string.update_install to actions.onInstall)
        is UpdateDownload.Failed -> (R.string.view to openPage) to (R.string.update_retry to actions.onDownload)
    }
    val isRunning = download is UpdateDownload.Running
    val progress = (download as? UpdateDownload.Running)?.takeIf { it.total > 0 }?.let { it.done.toFloat() / it.total }
    val openNotes = Modifier.clickable(role = Role.Button, onClick = openPage)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> HyperGoCard {
            Column(Modifier.padding(16.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = MiuixTheme.textStyles.headline1.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = summary,
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            color = when (download) {
                                UpdateDownload.None -> MiuixTheme.colorScheme.primary
                                is UpdateDownload.Failed -> MiuixTheme.colorScheme.error
                                else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                            modifier = if (download == UpdateDownload.None) openNotes else Modifier
                        )
                    }
                    val margin = PaddingValues(horizontal = 16.dp)
                    if (other != null) {
                        TextButton(
                            text = stringResource(other.first),
                            onClick = other.second,
                            minWidth = 0.dp,
                            insideMargin = margin
                        )
                    }
                    TextButton(
                        text = stringResource(main.first),
                        onClick = main.second,
                        minWidth = 0.dp,
                        insideMargin = margin,
                        colors = if (isRunning) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary()
                    )
                }
                if (isRunning) LinearProgressIndicator(Modifier.padding(top = 12.dp), progress)
            }
        }

        UiStyle.NATIVE -> {
            val colors = MaterialTheme.colorScheme
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            M3Text(title, style = MaterialTheme.typography.titleMedium)
                            M3Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (download == UpdateDownload.None) TextDecoration.Underline else null,
                                modifier = if (download == UpdateDownload.None) openNotes else Modifier
                            )
                        }
                        if (other != null) {
                            M3TextButton(
                                onClick = other.second,
                                colors = M3ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)
                            ) { M3Text(stringResource(other.first)) }
                        }
                        if (isRunning) {
                            M3TextButton(
                                onClick = main.second,
                                colors = M3ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)
                            ) { M3Text(stringResource(main.first)) }
                        } else {
                            M3Button(
                                onClick = main.second,
                                colors = M3ButtonDefaults.buttonColors(
                                    containerColor = colors.tertiary,
                                    contentColor = colors.onTertiary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) { M3Text(stringResource(main.first)) }
                        }
                    }
                    if (isRunning) {
                        val bar = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, end = 8.dp)
                        val track = colors.onTertiaryContainer.copy(alpha = 0.2f)
                        if (progress == null) {
                            M3LinearProgressIndicator(bar, color = colors.tertiary, trackColor = track)
                        } else {
                            M3LinearProgressIndicator({ progress }, bar, color = colors.tertiary, trackColor = track)
                        }
                    }
                }
            }
        }
    }
}

/** Shown until HyperGO runs in the system: what to do, in order. The first [done] steps are behind the user. */
@Composable
private fun SetupSteps(done: Int, onRebootPhone: () -> Unit) {
    val steps = listOf(
        R.string.setup_step_module to R.string.setup_step_module_summary,
        R.string.setup_step_scope to R.string.setup_step_scope_summary,
        R.string.setup_step_reboot to R.string.setup_step_reboot_summary
    )
    HyperGoSectionTitle(stringResource(R.string.setup_title), Modifier.semantics { heading() })
    HyperGoCard {
        steps.forEachIndexed { index, (title, summary) ->
            if (index > 0) HyperGoDivider()
            SetupStep(mark = if (index < done) "✓" else "${index + 1}", title = stringResource(title), summary = stringResource(summary))
        }
    }
    val note = stringResource(R.string.setup_note)
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            TextButton(
                text = stringResource(R.string.reboot_phone_with_confirm),
                onClick = onRebootPhone,
                minHeight = 50.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Text(
                text = note,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 8.dp)
            )
        }

        UiStyle.NATIVE -> {
            M3Button(
                onClick = onRebootPhone,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .heightIn(min = 56.dp)
            ) { M3Text(stringResource(R.string.reboot_phone_with_confirm), style = MaterialTheme.typography.titleMedium) }
            M3Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SetupStep(mark: String, title: String, summary: String) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> BasicComponent(
            title = title,
            summary = summary,
            startAction = {
                Text(
                    text = mark,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    // As wide as the tick, so that all titles start at the same place.
                    modifier = Modifier.width(with(LocalDensity.current) { 28.sp.toDp() })
                )
            }
        )

        UiStyle.NATIVE -> Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(32.dp)
            ) {
                M3Text(
                    text = mark,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Column {
                M3Text(title, style = MaterialTheme.typography.bodyLarge)
                M3Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
