package com.eggfine.hypergo.ui.screens

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.catalog.SettingRule
import com.eggfine.hypergo.ui.catalog.SettingRules
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.RowRule
import com.eggfine.hypergo.ui.designsystem.RuledSetting
import com.eggfine.hypergo.ui.designsystem.RuledSettings

/** What the rows of [page] say about each other and about settings on other pages. */
@Composable
internal fun rememberRowRules(page: HyperGoSubPage, config: ConfigSnapshot, open: (SettingEntry) -> Unit): Map<HighlightedRow, List<RowRule>> {
    val resources = LocalResources.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(page, config, resources, is24Hour) { rowRules(page, config, resources, if (is24Hour) ONLY_12_HOURS else emptySet(), open) }
}

/** The clock page has no rows for these with 24 hours. */
private val ONLY_12_HOURS = setOf(R.string.leading_zero_hours, R.string.show_am_pm)

internal fun rowRules(
    page: HyperGoSubPage, config: ConfigSnapshot, resources: Resources, absent: Set<Int>, open: (SettingEntry) -> Unit
): Map<HighlightedRow, List<RowRule>> {
    val rules = LinkedHashMap<HighlightedRow, MutableList<RowRule>>()
    for ((entry, rule) in SettingRules.affectedOn(page, config)) {
        val rows = rule.rows(config).orEmpty()
        // What belongs to an affected row is pale with it, and has nothing to add.
        val hasNote = rule.isSaidInRows(rows) && entry.titleRes in rows
        rules.getOrPut(HighlightedRow(entry.title(resources), entry.groupRes)) { mutableListOf() } +=
            RowRule(
                rule.effect.isIdle, if (rule.effect.isIdle) entry.valueText(resources, config) else null, if (hasNote) rule.rowNote(resources) else null
            ) { open(rule.owner) }
    }
    for ((title, caused) in SettingRules.causedOn(page, config)) {
        val said = caused.entries.sortedBy { it.key.effect }.groupBy({ it.key.countText }) { (rule, entries) -> rule to entries.filter { it.titleRes !in absent } }
        val counts = said.mapValues { (_, parts) -> parts.sumOf { it.second.size } }.filterValues { it > 0 }
        if (counts.isEmpty()) continue
        val separator = resources.getString(R.string.clause_separator)
        rules.getOrPut(HighlightedRow(resources.getString(title), caused.keys.first().owner.groupRes)) { mutableListOf() } += RowRule(
            text = counts.map { (text, count) -> resources.getString(text, count) }.joinToString(separator),
            settings = counts.map { (text, count) ->
                RuledSettings(resources.getString(text, count), said.getValue(text).flatMap { (rule, entries) -> entries.map { it.named(resources, page, rule, open) } })
            }
        )
    }
    return rules
}

/** With its page where that is another one. */
private fun SettingEntry.named(resources: Resources, from: HyperGoSubPage, rule: SettingRule, open: (SettingEntry) -> Unit) = RuledSetting(
    title(resources), resources.getString(rule.page.titleRes).takeIf { rule.noticePage != from }
) { open(this) }
