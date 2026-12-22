package com.eggfine.hypergo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.catalog.PendingChanges
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSquircleShape
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle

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
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
    ) {
        val separator = stringResource(R.string.list_separator)
        val names = shown.map { stringResource(it.scope.labelRes) }.joinToString(separator)
        val container = if (LocalIsDarkTheme.current) Color(0xFF363A45) else Color(0xFF1F2430)
        val shape = if (LocalUiStyle.current == UiStyle.MIUIX) HyperGoSquircleShape(18.dp) else RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(shape)
                .background(container)
                .clickable(role = Role.Button, onClick = onReview)
                .padding(start = 18.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pending_components, shown.size),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = names,
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.pending_review),
                color = LocalHyperGoColors.current.onAccent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(LocalHyperGoColors.current.accent)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/** Everything that waits for a restart, split into "restart the app" and "reboot the phone". */
@Composable
fun PendingChangesSheet(
    show: Boolean,
    pending: List<PendingChanges>,
    restartInProgress: Boolean,
    onDismiss: () -> Unit,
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
        onDismiss = onDismiss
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
