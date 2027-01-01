package com.eggfine.hypergo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.ActionResult
import com.eggfine.hypergo.ui.catalog.PendingChanges
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoMotion
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.screens.engineering.PageText
import com.eggfine.hypergo.ui.screens.engineering.Tone
import com.eggfine.hypergo.ui.screens.engineering.colors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Floating bar that stays on every screen for as long as a change waits for a restart. */
@Composable
fun PendingChangesBar(
    pending: List<PendingChanges>,
    modifier: Modifier = Modifier,
    onReview: () -> Unit
) {
    // Keeps the last text while the bar animates away.
    var shown by remember { mutableStateOf(pending) }
    if (pending.isNotEmpty()) shown = pending

    AnimatedVisibility(
        visible = pending.isNotEmpty(),
        modifier = modifier,
        enter = expandVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top) + fadeIn(HyperGoMotion.fade()),
        exit = shrinkVertically(HyperGoMotion.reveal(IntSize.VisibilityThreshold), Alignment.Top) + fadeOut(HyperGoMotion.fade())
    ) {
        val separator = stringResource(R.string.list_separator)
        val names = shown.map { stringResource(it.scope.labelRes) }.joinToString(separator)
        // A restart of the phone covers the apps as well.
        val title = if (shown.any { it.scope.needsReboot }) {
            stringResource(R.string.pending_after_phone_reboot)
        } else {
            stringResource(R.string.pending_components, shown.size)
        }
        val review = stringResource(R.string.pending_review)
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> FloatingToolbar(
                cornerRadius = CardDefaults.CornerRadius,
                outSidePadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                // The outline sets it apart from the cards below it in dark mode, where shadows do not show.
                showDivider = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onReview)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        MiuixText(
                            text = title,
                            style = MiuixTheme.textStyles.headline1,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        MiuixText(
                            text = names,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    MiuixTextButton(
                        text = review,
                        onClick = onReview,
                        minHeight = 34.dp,
                        minWidth = 0.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        textStyle = MiuixTheme.textStyles.footnote1,
                        colors = ButtonDefaults.textButtonColorsPrimary()
                    )
                }
            }

            UiStyle.NATIVE -> Surface(
                onClick = onReview,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                        M3Text(
                            text = names,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    M3Button(onClick = onReview) {
                        M3Text(review)
                    }
                }
            }
        }
    }
}

/** How something ended, inside the sheet where it was started. A failure stays there in red until the next try. */
@Composable
internal fun ResultText(result: ActionResult, modifier: Modifier = Modifier) = PageText(
    text = result.text,
    color = if (result.isSuccess) LocalHyperGoColors.current.primaryText else Tone.BAD.colors().first,
    size = 14.sp,
    modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
)

/** Everything that waits for a restart, split into "restart the app" and "reboot the phone". */
@Composable
fun PendingChangesSheet(
    show: Boolean,
    pending: List<PendingChanges>,
    restartInProgress: Boolean,
    restartResult: ActionResult?,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onRestart: (List<RestartScope>) -> Unit,
    onRebootPhone: () -> Unit,
    onClear: () -> Unit
) {
    // Keeps the last content while the sheet slides away.
    var shown by remember { mutableStateOf(pending) }
    if (pending.isNotEmpty()) shown = pending

    val resources = LocalResources.current
    HyperGoBottomSheet(
        show = show && pending.isNotEmpty(),
        title = stringResource(R.string.pending_changes),
        onDismiss = onDismiss,
        onClosed = onClosed
    ) {
        val apps = shown.filterNot { it.scope.needsReboot }
        val phone = shown.filter { it.scope.needsReboot }.flatMap { it.entries }

        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            if (apps.isNotEmpty()) {
                HyperGoSectionTitle(stringResource(R.string.pending_after_app_restart))
                HyperGoCard {
                    apps.forEachIndexed { index, change ->
                        if (index > 0) HyperGoDivider()
                        HyperGoButtonItem(
                            title = stringResource(change.scope.labelRes),
                            summary = stringResource(R.string.pending_change_count, change.entries.size),
                            buttonText = stringResource(R.string.restart_only_this),
                            enabled = !restartInProgress,
                            onButtonClick = { onRestart(listOf(change.scope)) }
                        )
                    }
                }
                if (restartResult != null) ResultText(restartResult, Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
                HyperGoDialogButton(
                    text = when {
                        restartInProgress -> stringResource(R.string.restart_in_progress)
                        else -> stringResource(R.string.restart_these_apps, apps.size)
                    },
                    onClick = { onRestart(apps.map { it.scope }) },
                    isPrimary = true,
                    enabled = !restartInProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            // All of them are restarted, and only the phone is left.
            if (apps.isEmpty() && restartResult != null) ResultText(restartResult, Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
            if (phone.isNotEmpty()) {
                HyperGoSectionTitle(stringResource(R.string.pending_after_phone_reboot))
                val separator = stringResource(R.string.list_separator)
                HyperGoCard {
                    phone.groupBy { it.page }.entries.forEachIndexed { index, (page, entries) ->
                        if (index > 0) HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(page.titleRes),
                            summary = entries.joinToString(separator) { it.title(resources) }
                        )
                    }
                }
            }
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.pending_clear),
                    onClick = {
                        onClear()
                        onDismiss()
                    }
                )
            }
        }
        if (phone.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HyperGoDialogButton(
                    text = stringResource(R.string.later),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                HyperGoDialogButton(
                    text = stringResource(R.string.reboot_phone_with_confirm),
                    onClick = onRebootPhone,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
