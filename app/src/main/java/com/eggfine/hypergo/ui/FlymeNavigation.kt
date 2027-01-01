package com.eggfine.hypergo.ui

import android.content.res.Resources
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingEntry

/** Search, pinned settings and modified-setting links all use the original catalogue entries. */
internal fun flymeDestination(entry: SettingEntry): HyperGoSubPage = when (entry.titleRes) {
    R.string.mback_title, R.string.mback_tap, R.string.mback_hold, R.string.mback_time,
    R.string.mback_width -> HyperGoSubPage.FLYME_MBACK
    R.string.mback_haptics -> if (entry.groupRes == R.string.fly_style) HyperGoSubPage.FLYME_STYLE
        else HyperGoSubPage.FLYME_MBACK
    R.string.fly_side -> if (entry.groupRes == R.string.fly_index) HyperGoSubPage.FLYME_INDEX
        else HyperGoSubPage.FLYME_CORNER
    R.string.fly_corner, R.string.fly_corner_size, R.string.fly_corner_distance,
    R.string.fly_apps, R.string.fly_right_apps -> HyperGoSubPage.FLYME_CORNER
    R.string.fly_index, R.string.fly_edge_width, R.string.fly_pin, R.string.fly_pin_right,
    R.string.fly_hold -> HyperGoSubPage.FLYME_INDEX
    R.string.fly_hover, R.string.fly_drop, R.string.fly_return, R.string.fly_hover_time -> HyperGoSubPage.FLYME_HOVER
    R.string.fly_light, R.string.fly_scenes, R.string.fly_rules -> HyperGoSubPage.FLYME_LIGHT
    R.string.fly_window_logic, R.string.fly_outside, R.string.fly_tools, R.string.fly_window_look, R.string.fly_scale -> HyperGoSubPage.FLYME_WINDOWS
    R.string.fly_icon, R.string.fly_index_size, R.string.fly_dim, R.string.fly_accent,
    R.string.fly_backdrop, R.string.fly_round, R.string.fly_panel_speed -> HyperGoSubPage.FLYME_STYLE
    R.string.fly_rings_others -> HyperGoSubPage.FLYME_RINGS
    R.string.fly_glyphs, R.string.fly_glyphs_own, R.string.fly_glyphs_skip,
    R.string.fly_shade_wallpaper, R.string.fly_shade_way, R.string.fly_shade_cards -> HyperGoSubPage.FLYME_SHADE
    R.string.fly_cc_on, R.string.fly_cc_no_labels -> HyperGoSubPage.FLYME_CC
    else -> HyperGoSubPage.FLYME
}

/** The page that has the row of this setting. The catalog keeps those of Flyme on one page, and the app spreads them over several. */
internal val SettingEntry.shownPage: HyperGoSubPage get() = if (page == HyperGoSubPage.FLYME) flymeDestination(this) else page

/** Whether [target] is the page of this setting, and not just one that shows it as well. All of Flyme also belongs to its first page. */
internal fun SettingEntry.belongsTo(target: HyperGoSubPage): Boolean = page == target || shownPage == target

/** Whether [target] shows this setting with [config], so that it is reset and shared with that page. */
internal fun SettingEntry.isShownOn(target: HyperGoSubPage, config: ConfigSnapshot): Boolean = isOnPage(target, config) || shownPage == target

/** By page with all of Flyme as one, for where its many pages would leave no room for others. A single one of them keeps its own name. */
internal fun Collection<SettingEntry>.byWholePage(): List<Pair<HyperGoSubPage, List<SettingEntry>>> =
    groupBy { it.page }.map { (page, entries) -> (entries.map { it.shownPage }.distinct().singleOrNull() ?: page) to entries }

/** The name of this page in a list with all others, where "Control center" alone would not say that it is the one of Flyme. */
internal fun HyperGoSubPage.titleInList(resources: Resources): String = resources.getString(titleRes).let { title ->
    if (flymeDetail) resources.getString(R.string.setting_group_value, resources.getString(HyperGoSubPage.FLYME.titleRes), title) else title
}
