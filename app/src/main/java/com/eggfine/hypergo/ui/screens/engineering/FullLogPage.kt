package com.eggfine.hypergo.ui.screens.engineering

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.LogEntry
import com.eggfine.hypergo.ui.FullLog
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.pagesOf

/** The module log of LSPosed, the newest first. A tap shows an entry as it was written. */
@Composable
fun FullLogPage(log: FullLog, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var opened by remember(log) { mutableStateOf<LogEntry?>(null) }
    val entries = (log as? FullLog.Entries)?.list.orEmpty()
    val shown = remember(entries, filter, query.text) {
        entries.filter { entry ->
            val isShown = when (filter) {
                0 -> true
                1 -> entry.level != LogEntry.Level.INFO
                else -> entry.level == LogEntry.Level.ERROR
            }
            isShown && (query.text.isBlank() || entry.raw.contains(query.text.trim(), ignoreCase = true))
        }
    }

    HyperGoPageList(contentPadding, modifier) {
        item(key = "filter") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HyperGoDialogTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.log_search),
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                HyperGoSegmentedTabs(
                    options = listOf(
                        stringResource(R.string.log_filter_all),
                        stringResource(R.string.log_filter_warnings),
                        stringResource(R.string.log_filter_errors)
                    ),
                    selectedIndex = filter,
                    onSelect = { filter = it }
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        val note = when {
            log is FullLog.Loading -> R.string.reading_log
            log is FullLog.NeedsRoot -> R.string.log_empty_no_root
            entries.isEmpty() -> R.string.log_empty
            shown.isEmpty() -> R.string.log_none
            else -> null
        }
        if (note != null) item(key = "note") {
            PageText(
                stringResource(note), LocalHyperGoColors.current.secondaryText, 14.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp)
            )
        }
        items(shown.size) { index ->
            val entry = shown[index]
            LogCard(entry, isOpen = opened === entry, onClick = { opened = if (opened === entry) null else entry })
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LogCard(entry: LogEntry, isOpen: Boolean, onClick: () -> Unit) {
    val colors = LocalHyperGoColors.current
    HyperGoCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 11.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val process = entry.process.takeIf { it.isNotEmpty() && it != "null" }
                    val name = process?.let { appName(it.substringBefore(':').replace("system_server", "system")) }
                    PageText(listOfNotNull(entry.time.ifEmpty { null }, name).joinToString(" "), colors.secondaryText, 12.sp)
                    PageText(entry.title(), colors.primaryText, 15.sp)
                }
                when (entry.level) {
                    LogEntry.Level.ERROR -> Tag(stringResource(R.string.log_level_error), Tone.BAD)
                    LogEntry.Level.WARNING -> Tag(stringResource(R.string.log_level_warning), Tone.WARNING)
                    LogEntry.Level.INFO -> Unit
                }
            }
            if (isOpen) CodeText(entry.raw, Modifier.padding(top = 8.dp))
        }
    }
}

/** Says in words what happened. What is of no use to anybody but the developer stays as it is. */
@Composable
private fun LogEntry.title(): String {
    // The IDs of hooks start with the one of their feature.
    val page = remember(feature) {
        generateSequence(feature) { it.substringBeforeLast('_', "").ifEmpty { null } }.firstNotNullOfOrNull { pagesOf(it).firstOrNull() }
    }
    val name = page?.let { stringResource(it.titleRes) } ?: feature
    return when (event) {
        "module_loaded" -> stringResource(R.string.log_ev_loaded)
        "strategy_installed" -> stringResource(R.string.log_ev_installed, name)
        "strategy_found_nothing" -> stringResource(R.string.log_ev_none, name)
        "strategy_failed", "hook_fallback", "install_hook" -> stringResource(R.string.log_ev_failed, name)
        "circuit_breaker_tripped" -> stringResource(R.string.log_ev_stopped, name)
        "crash_guard" -> stringResource(R.string.log_ev_paused)
        "load_class" -> stringResource(R.string.log_ev_class, target.substringAfterLast('.'))
        "" -> raw.lineSequence().first().substringAfter("] ").take(160)
        else -> event.replace('_', ' ')
    }
}
