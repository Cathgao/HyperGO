package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoSubPage

/**
 * One setting that takes the place of others for as long as it is on. Which of the two gives way is fixed here, as it
 * follows from what the hooks do; nothing is ever changed in the settings of the user.
 */
class SettingRule internal constructor(
    /** The page of what is affected. */
    val page: HyperGoSubPage,
    /** Where the other setting is found, by the page and title it has in the catalog. */
    val ownerPage: HyperGoSubPage,
    @StringRes val ownerTitle: Int,
    /** `false` where the page itself already shows it in the row. */
    val hasNotice: Boolean = true,
    /** Rows within the affected ones that still work. */
    private val except: List<Int> = emptyList(),
    /** The row of the affected setting offers the other one as well, so it is only paused once it has a value of its own. */
    val isSameRow: Boolean = false,
    private val affected: ConfigSnapshot.() -> List<Int>?
) {
    /** The titles of the affected rows, empty for the whole page; `null` while the rule does not apply. */
    fun rows(config: ConfigSnapshot): List<Int>? = config.affected()

    fun affects(entry: SettingEntry, config: ConfigSnapshot): Boolean {
        if (entry.page != page || entry.titleRes in except) return false
        val rows = rows(config) ?: return false
        return rows.isEmpty() || entry.titleRes in rows || entry.isWithin(rows)
    }

    val owner: SettingEntry get() = SettingCatalog.entries.first { it.page == ownerPage && it.titleRes == ownerTitle }

    /** What it says above the page. */
    fun notice(resources: Resources, rows: List<Int>): String {
        val owner = resources.getString(ownerTitle)
        return if (rows.isEmpty()) resources.getString(R.string.rule_paused_page, owner)
        else resources.getString(R.string.rule_paused_rows, owner, rows.names(resources))
    }
}

/**
 * Every pair of settings of which one replaces the other. Pages, search, pinned rows, the counts on the home page, imports
 * and presets all ask here, so they cannot disagree.
 */
object SettingRules {
    val all: List<SettingRule> = listOf(
        // Both start with a swipe down on the gesture bar. What is behind the screen is the same for both.
        SettingRule(
            HyperGoSubPage.SMALL_SCREEN, HyperGoSubPage.FLYME, R.string.fly_hover,
            except = listOf(R.string.small_screen_background, R.string.small_screen_color)
        ) { listOf(R.string.small_screen).takeIf { system.flyme.hover } },

        // CcGrid takes the layout of Flyme before any other.
        SettingRule(HyperGoSubPage.CC_LAYOUT, HyperGoSubPage.FLYME, R.string.fly_cc_on) { wholePage(system.notifCc.ccFlyme) },
        SettingRule(HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.FLYME, R.string.fly_cc_on, hasNotice = false) {
            TILE_ROWS.takeIf { system.notifCc.ccFlyme }
        },
        SettingRule(HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.CC_LAYOUT, R.string.cc_layout_on, hasNotice = false) {
            TILE_ROWS.takeIf { system.notifCc.ccLayoutOn && !system.notifCc.ccFlyme }
        },

        // One row chooses between them, so that it needs no notice.
        SettingRule(HyperGoSubPage.LAYOUT, HyperGoSubPage.FLYME, R.string.fly_glyphs, hasNotice = false, isSameRow = true) {
            listOf(R.string.notif_icon_look).takeIf { statusBar.notifGlyphs }
        },

        // The icon is drawn in place of the battery, in the control centre as well, and only keeps its padding.
        SettingRule(HyperGoSubPage.BATTERY, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            BATTERY_ROWS.takeIf { statusBar.fusedIconEnabled }
        },
        SettingRule(HyperGoSubPage.WIFI, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) { wholePage("wifi" in statusBar.slotsInFusedIcon) },
        SettingRule(HyperGoSubPage.STACKED_SIGNAL, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            wholePage("mobile" in statusBar.slotsInFusedIcon)
        },
        SettingRule(HyperGoSubPage.NETWORK_TYPE, HyperGoSubPage.FUSED_ICON, R.string.fused_icon) {
            TYPE_ROWS.takeIf { "mobile" in statusBar.slotsInFusedIcon }
        }
    )

    /** The rule that keeps [entry] from doing anything at the moment, if any. */
    fun pausing(entry: SettingEntry, config: ConfigSnapshot): SettingRule? = all.firstOrNull { it.affects(entry, config) }

    /** Whether to call [entry] paused where it stands alone. */
    fun isShownPaused(entry: SettingEntry, config: ConfigSnapshot): Boolean =
        pausing(entry, config)?.let { !it.isSameRow || entry.isModified(config) } == true

    /** What to say above [page], with the rows it is about. */
    fun noticesOn(page: HyperGoSubPage, config: ConfigSnapshot): List<Pair<SettingRule, List<Int>>> =
        all.filter { it.page == page && it.hasNotice }.mapNotNull { rule -> rule.rows(config)?.let { rule to it } }

    /** What the user has in use in [after] and what will do nothing there, unless it was like that in [before]. */
    fun newlyPaused(before: ConfigSnapshot, after: ConfigSnapshot): Map<SettingRule, List<SettingEntry>> {
        val paused = LinkedHashMap<SettingRule, MutableList<SettingEntry>>()
        for (entry in SettingCatalog.entries) {
            if (!entry.isInUse(after)) continue
            val rule = pausing(entry, after) ?: continue
            if (entry.isInUse(before) && pausing(entry, before) != null) continue
            paused.getOrPut(rule) { mutableListOf() } += entry
        }
        return paused
    }

    /** [newlyPaused] in words, a line for each rule; empty when there is nothing to say. */
    fun newlyPausedText(resources: Resources, before: ConfigSnapshot, after: ConfigSnapshot): String =
        newlyPaused(before, after).map { (rule, entries) ->
            val isPage = rule.rows(after).isNullOrEmpty()
            val names = if (isPage) resources.getString(rule.page.titleRes) else entries.map { it.titleRes }.distinct().names(resources)
            resources.getString(R.string.rule_will_pause_line, names, resources.getString(rule.ownerTitle))
        }.joinToString("\n")

    private fun wholePage(applies: Boolean): List<Int>? = if (applies) emptyList() else null

    private val TILE_ROWS = listOf(R.string.cc_edit_tile_widths, R.string.tiles_per_row)
    private val BATTERY_ROWS = listOf(
        R.string.status_bar_battery_style, R.string.control_center_battery_style, R.string.hide_charging_bolt,
        R.string.swap_icon_and_percentage, R.string.percent_sign_percent, R.string.battery_icon_size,
        R.string.scale_inner_percentage_with_icon, R.string.outside_percentage_font_size,
        R.string.inside_percentage_font_size, R.string.percent_sign_vertical_offset
    )
    private val TYPE_ROWS = listOf(
        R.string.standalone_network_type_icon, R.string.move_network_type_right_signal, R.string.type_font,
        R.string.type_font_weight, R.string.font_width, R.string.type_font_size, R.string.vertical_offset
    )
}

private fun List<Int>.names(resources: Resources): String =
    joinToString(resources.getString(R.string.list_separator)) { resources.getString(it) }
