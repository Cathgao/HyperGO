package com.eggfine.hypergo.ui.screens

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Announcement
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoButtonItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.screens.engineering.PageText
import com.eggfine.hypergo.ui.screens.engineering.Tag
import com.eggfine.hypergo.ui.screens.engineering.Tone
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton

/** Every announcement for this version, the newest first, also those that the home page no longer shows. */
@Composable
internal fun AnnouncementsPage(
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onSeen: () -> Unit,
    onEnable: () -> Unit
) {
    val openPage = rememberPageOpener()
    LaunchedEffect(state.announcements) { onSeen() }

    HyperGoPageList(contentPadding, modifier) {
        if (!state.announcementsEnabled) {
            item(key = "off") {
                HyperGoCard {
                    HyperGoButtonItem(
                        title = stringResource(R.string.announcements_off),
                        summary = stringResource(R.string.announcements_setting_summary),
                        buttonText = stringResource(R.string.announcements_turn_on),
                        onButtonClick = onEnable
                    )
                }
            }
        } else if (state.announcements.isEmpty()) {
            item(key = "empty") {
                HyperGoCard { HyperGoActionItem(title = stringResource(R.string.announcements_empty)) }
            }
        }
        items(state.announcements.size, key = { "announcement_${state.announcements[it].id}" }) { index ->
            val announcement = state.announcements[index]
            HyperGoCard {
                AnnouncementText(announcement, isShort = false) {
                    announcement.link?.let { link ->
                        CardButton(stringResource(R.string.announcement_details), onClick = { openPage(Uri.parse(link)) })
                    }
                }
            }
        }
    }
}

/** The newest announcement on the home page, until the user closes it. */
@Composable
internal fun AnnouncementCard(announcement: Announcement, onOpen: () -> Unit, onDismiss: () -> Unit) {
    HyperGoCard {
        AnnouncementText(announcement, isShort = true, Modifier.clickable(onClick = onOpen)) {
            CardButton(stringResource(R.string.action_got_it), onDismiss)
            CardButton(stringResource(R.string.view), onOpen, isPrimary = true)
        }
    }
}

@Composable
private fun ColumnScope.AnnouncementText(
    announcement: Announcement,
    isShort: Boolean,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit
) {
    val colors = LocalHyperGoColors.current
    // The language the app is shown in: the first one of the user's list that it is translated into.
    val locale = LocalConfiguration.current.locales[0]
    val date = announcement.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val text = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PageText(
                announcement.title(locale.language), colors.primaryText, 17.sp, FontWeight.Medium,
                Modifier.semantics { heading() }
            )
            PageText(
                announcement.text(locale.language), colors.secondaryText, 14.sp,
                maxLines = if (isShort) SHORT_LINES else Int.MAX_VALUE
            )
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PageText(
                if (isShort) stringResource(R.string.announcement_dated, date) else date,
                colors.secondaryText, 13.sp, modifier = Modifier.weight(1f)
            )
            if (announcement.isImportant) Tag(stringResource(R.string.announcement_important), Tone.WARNING)
        }
        if (isShort) text() else SelectionContainer { text() }
        CardButtons { buttons() }
    }
}

private const val SHORT_LINES = 4

/** Beside each other at the end of a card, and below each other where a language needs more room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardButtons(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
internal fun CardButton(text: String, onClick: () -> Unit, isPrimary: Boolean = false) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> TextButton(
            text = text,
            onClick = onClick,
            minWidth = 0.dp,
            insideMargin = PaddingValues(horizontal = 16.dp),
            colors = if (isPrimary) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors()
        )

        UiStyle.NATIVE -> if (isPrimary) M3Button(onClick) { M3Text(text) } else M3TextButton(onClick) { M3Text(text) }
    }
}
