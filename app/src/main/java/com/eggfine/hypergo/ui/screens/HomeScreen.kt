package com.eggfine.hypergo.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppVersion
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.status
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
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
    onIgnoreUpdate: () -> Unit,
    onRebootPhone: () -> Unit,
    onOpenFeatures: () -> Unit,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageAt: (HyperGoSubPage, HighlightedRow) -> Unit,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: ((SystemModulesConfig) -> SystemModulesConfig) -> Unit
) {
    val resources = LocalResources.current
    Column(
        modifier
            .verticalScroll(scrollState)
            .padding(
                top = contentPadding.calculateTopPadding() + if (LocalIsOnLight.current) 16.dp else 6.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            )
    ) {
        StatusHero(state, statusActions)
        Spacer(Modifier.height(if (LocalIsOnLight.current) 0.dp else 12.dp))

        if (state.status == ModuleStatus.INACTIVE) {
            SetupSteps(onRebootPhone)
            return@Column
        }
        state.update?.let { UpdateCard(it, onIgnoreUpdate) }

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
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(R.string.home_nothing_pinned),
                    summary = stringResource(R.string.home_nothing_pinned_summary),
                    onClick = onOpenFeatures
                )
            }
        }
        if (recent.isNotEmpty()) RecentPages(pages = recent, onOpen = onOpenSubPage)
    }
}

@Composable
private fun UpdateCard(update: AppVersion, onIgnore: () -> Unit) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    val onView = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.page))) }
            .onFailure { showFeedback(update.page) }
        Unit
    }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> HyperGoCard {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = update.name,
                        fontSize = MiuixTheme.textStyles.headline1.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.update_available),
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                val margin = PaddingValues(horizontal = 16.dp)
                TextButton(
                    text = stringResource(R.string.update_ignore),
                    onClick = onIgnore,
                    minWidth = 0.dp,
                    insideMargin = margin
                )
                TextButton(
                    text = stringResource(R.string.view),
                    onClick = onView,
                    minWidth = 0.dp,
                    insideMargin = margin,
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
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
                Row(
                    modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        M3Text(update.name, style = MaterialTheme.typography.titleMedium)
                        M3Text(stringResource(R.string.update_available), style = MaterialTheme.typography.bodyMedium)
                    }
                    M3TextButton(
                        onClick = onIgnore,
                        colors = M3ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)
                    ) { M3Text(stringResource(R.string.update_ignore)) }
                    M3Button(
                        onClick = onView,
                        colors = M3ButtonDefaults.buttonColors(
                            containerColor = colors.tertiary,
                            contentColor = colors.onTertiary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) { M3Text(stringResource(R.string.view)) }
                }
            }
        }
    }
}

/** Shown until LSPosed has loaded the module: what to do, in order. */
@Composable
private fun SetupSteps(onRebootPhone: () -> Unit) {
    val steps = listOf(
        R.string.setup_step_module to R.string.setup_step_module_summary,
        R.string.setup_step_scope to R.string.setup_step_scope_summary,
        R.string.setup_step_reboot to R.string.setup_step_reboot_summary
    )
    HyperGoSectionTitle(stringResource(R.string.setup_title), Modifier.semantics { heading() })
    HyperGoCard {
        steps.forEachIndexed { index, (title, summary) ->
            if (index > 0) HyperGoDivider()
            SetupStep(number = index + 1, title = stringResource(title), summary = stringResource(summary))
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
private fun SetupStep(number: Int, title: String, summary: String) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> BasicComponent(
            title = title,
            summary = summary,
            startAction = {
                Text(
                    text = number.toString(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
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
                    text = number.toString(),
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
