package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R

/** What a row says about another setting that takes its place, or about those whose place it takes. */
@Immutable
class RowRule(
    /** Whether the row makes no difference for now. */
    val isIdle: Boolean = false,
    /** How the setting of an idle row is set, for a screen reader, which cannot go into the row. */
    val value: String? = null,
    /** Stands below the row; `null` where the page has already said it. */
    val text: String? = null,
    /** What [text] sums up, to choose from. Without any, a tap on it runs [onClick]. */
    val settings: List<RuledSettings> = emptyList(),
    val onClick: () -> Unit = {}
)

/** Settings of which the same can be said. */
@Immutable
class RuledSettings(val title: String, val settings: List<RuledSetting>)

@Immutable
class RuledSetting(val title: String, val page: String?, val onOpen: () -> Unit)

val LocalRowRules = compositionLocalOf<Map<HighlightedRow, List<RowRule>>> { emptyMap() }

/** For rows that have the title of another one on the page. */
@Composable
internal fun WithoutRowRules(content: @Composable () -> Unit) = CompositionLocalProvider(LocalRowRules provides emptyMap(), content = content)

/**
 * The row [title] with what [LocalRowRules] has to say about it. While another setting takes its place it is pale and cannot
 * be used, but keeps its value. What is said stands below and [inset] from the side, so that the row itself never moves.
 */
@Composable
internal fun RuledRow(title: String?, inset: Dp = 16.dp, content: @Composable () -> Unit) {
    val rules = title?.let { LocalRowRules.current[HighlightedRow(it)] }.orEmpty()
    val idle = rules.firstOrNull { it.isIdle }
    val isIdle = idle != null
    val alpha by animateFloatAsState(if (isIdle) IDLE_ALPHA else 1f, label = "idle")
    // The text is closer to the row than the room that every row has below.
    Column(verticalArrangement = Arrangement.spacedBy(-LINE_OVERLAP)) {
        Box(
            Modifier
                .then(if (alpha < 1f) Modifier.graphicsLayer { this.alpha = alpha } else Modifier)
                // A switch within a row takes the focus by itself, so the row as a whole has to refuse it.
                .then(if (idle != null) Modifier.focusProperties { canFocus = false; onEnter = { cancelFocusChange() } }.focusGroup().clearAndSetSemantics {
                    text = AnnotatedString(title.orEmpty())
                    idle.value?.let { stateDescription = it }
                    disabled()
                } else Modifier)
        ) {
            WithoutRowRules(content)
            // Keeps touches from the row, but not from the page, which can still be scrolled from here.
            if (isIdle) Box(Modifier.matchParentSize().pointerInput(Unit) {})
        }
        for (rule in rules) if (rule.text != null) RuleLine(rule.text, rule, inset)
    }
}

@Composable
private fun RuleLine(text: String, rule: RowRule, inset: Dp) {
    val accent = LocalHyperGoColors.current.accent
    var showSettings by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { if (rule.settings.isEmpty()) rule.onClick() else showSettings = true }
            .padding(start = inset, end = inset, top = 8.dp, bottom = LINE_OVERLAP),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(text, Modifier.weight(1f, fill = false), style = TextStyle(color = accent, fontSize = 13.sp, lineHeight = 18.sp))
        M3Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
    }
    if (rule.settings.isNotEmpty()) HyperGoBottomSheet(showSettings, stringResource(R.string.rule_affected), { showSettings = false }) {
        // These name rows of the page below, and are not those rows.
        CompositionLocalProvider(LocalRowRules provides emptyMap(), LocalRowNotes provides emptyMap(), LocalHighlightedItemTitle provides null) {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                for (group in rule.settings) item {
                    HyperGoSectionTitle(group.title)
                    HyperGoCard {
                        group.settings.forEachIndexed { index, setting ->
                            if (index > 0) HyperGoDivider()
                            HyperGoActionItem(setting.title, setting.page, onClick = { showSettings = false; setting.onOpen() })
                        }
                    }
                }
            }
        }
    }
}

private const val IDLE_ALPHA = 0.4f
private val LINE_OVERLAP = 14.dp
