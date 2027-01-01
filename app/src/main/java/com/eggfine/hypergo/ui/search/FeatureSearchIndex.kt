package com.eggfine.hypergo.ui.search

import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoTab
import com.eggfine.hypergo.ui.PinnedItem
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.catalog.SettingSwitch
import com.eggfine.hypergo.ui.flymeDestination
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A row that search can find. [titleRes] is the title of the row on [targetPage] and [sectionRes] the
 * group it is in, if the catalog names one, so that the page can scroll to it and highlight it.
 * Switches can also be turned right in the results.
 */
data class SearchableFeature(
    /** Also stored when the user pins the row to the home page, so it has to stay the same. */
    val id: String,
    @StringRes val titleRes: Int,
    val targetPage: HyperGoSubPage,
    /** Other words to find it by. Details of a larger setting have none and are found by their title. */
    @StringRes val keywordsRes: Int? = null,
    @StringRes val sectionRes: Int? = null,
    @StringRes val titleArgRes: Int? = null,
    /** Whether the row can be switched in the results. The catalog knows how. */
    val isSwitch: Boolean = false,
    /** For a switch that also turns on what it belongs to, or that says the opposite of what is stored. */
    private val ownSwitch: SettingSwitch? = null,
    /** For what is listed on a tab, in the group [sectionRes]. Unless it [opensPage], [targetPage] only gives it an icon. */
    val tab: HyperGoTab? = null,
    /** Stands for all of [targetPage], which has no row with this title. */
    val opensPage: Boolean = false,
    /** Opens the sheet with the presets, which no page has. */
    val opensPresets: Boolean = false,
    /** The themes of the app in which [targetPage] has the row, if not in all. */
    val themes: Set<AppTheme>? = null,
    /** Made from the catalog, see [FeatureSearchIndex.otherSettings]. */
    internal val isGenerated: Boolean = false,
    /** Names the part of the page in the results where the catalog has no group for it. */
    @StringRes private val placeRes: Int? = null
) {
    val switch: SettingSwitch? by lazy {
        ownSwitch ?: if (isSwitch) SettingCatalog.find(targetPage, titleRes, titleArgRes, sectionRes)?.switch else null
    }

    /** A page itself and not something on it. The results have these first, in a group of their own. */
    val isPage: Boolean get() = opensPresets || opensPage && titleRes == targetPage.titleRes

    fun title(resources: Resources): String = title(textsOf(resources))

    internal fun title(texts: SearchTexts): String =
        if (titleArgRes == null) texts.get(titleRes) else texts.get(titleRes, texts.get(titleArgRes))

    /** Where the row is, as shown below its title. */
    fun place(resources: Resources): String = place(textsOf(resources))

    internal fun place(texts: SearchTexts): String {
        val title = title(texts)
        // Many pages have a switch with their name, and it says nothing to read that name twice.
        val path = listOfNotNull(tab?.labelRes ?: targetPage.titleRes, sectionRes ?: placeRes).map { texts.get(it) }.distinct() - title
        return when (path.size) {
            0 -> texts.get(HomeCategory.parentOf(targetPage)?.titleRes ?: HyperGoTab.FEATURES.labelRes)
            1 -> path.single()
            else -> texts.get(R.string.setting_group_value, path[0], path[1])
        }
    }

    /**
     * How well the row fits [tokens], the best first, or `null` if it does not. Generated rows come after the others, but
     * one whose whole title was typed is not left below those that only have the words elsewhere.
     */
    internal fun rank(tokens: List<String>, words: SearchWords): Int? {
        val title = words.title
        if (isPage && tokens.all { it in title }) return when {
            title.split(whitespace) == tokens -> 0
            title.startsWith(tokens.first()) -> 1
            else -> 2
        }
        if (tokens.all { it in title }) return when {
            !isGenerated -> 0
            title.split(whitespace) == tokens -> 1
            else -> 3
        }
        // The details of a setting would bury the others if the name of their page were enough.
        if (keywordsRes == null && tokens.none { it in title }) return null
        return if (tokens.all { it in title || it in words.rest }) (if (isGenerated) 3 else 2) else null
    }

    internal fun words(texts: SearchTexts) = SearchWords(
        title = foldForSearch(title(texts)),
        rest = foldForSearch(listOfNotNull(place(texts), keywordsRes?.let { texts.get(it) }).joinToString(" "))
    )
}

/** The texts of the app in one language. */
internal fun interface SearchTexts {
    fun get(@StringRes id: Int, vararg args: Any): String
}

private fun textsOf(resources: Resources) = SearchTexts { id, args ->
    if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

/** What a row is found by, in the language of the app. */
internal class SearchWords(val title: String, val rest: String)

private val combiningMarks = Regex("\\p{Mn}+")
private val hyphens = Regex("[-\u2010\u2011]")
private val whitespace = Regex("\\s+")

/** Lets a query match without its accents, Arabic hamzas or the hyphen of Wi-Fi, which are often left out when typing. */
private fun foldForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "").replace(hyphens, "").lowercase()

private fun statusBarSwitch(
    isOn: (StatusBarConfig) -> Boolean,
    turn: (StatusBarConfig, Boolean) -> StatusBarConfig,
    onlyIn: (StatusBarConfig) -> Int? = { null }
) = SettingSwitch({ isOn(it.statusBar) }, { config, on -> config.copy(statusBar = turn(config.statusBar, on)) }, { onlyIn(it.statusBar) })

private fun systemSwitch(isOn: (SystemModulesConfig) -> Boolean, turn: (SystemModulesConfig, Boolean) -> SystemModulesConfig) =
    SettingSwitch({ isOn(it.system) }, { config, on -> config.copy(system = turn(config.system, on)) })

object FeatureSearchIndex {
    /** The settings that have other words to find them by, or a place of their own in the results. */
    private val writtenRows: List<SearchableFeature> = listOf(
        // LAYOUT
        SearchableFeature(
            id = "sb_row_scale",
            titleRes = R.string.row_size,
            keywordsRes = R.string.search_kw_sb_row_scale,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "sb_row_offset_y",
            titleRes = R.string.row_vertical_position,
            keywordsRes = R.string.search_kw_sb_row_offset_y,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "sb_row_left_margin",
            titleRes = R.string.row_left_margin,
            keywordsRes = R.string.search_kw_sb_row_margin,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "sb_row_right_margin",
            titleRes = R.string.row_right_margin,
            keywordsRes = R.string.search_kw_sb_row_margin,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "notif_two_lines",
            titleRes = R.string.notif_two_lines,
            keywordsRes = R.string.search_kw_notif_two_lines,
            targetPage = HyperGoSubPage.LAYOUT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "notif_plain_icons",
            titleRes = R.string.notif_icon_look,
            keywordsRes = R.string.search_kw_notif_plain_icons,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "flyme_suite",
            titleRes = R.string.fly_title,
            keywordsRes = R.string.search_kw_flyme,
            targetPage = HyperGoSubPage.FLYME,
            opensPage = true
        ),
        SearchableFeature(
            id = "flyme_windows",
            titleRes = R.string.fly_window,
            keywordsRes = R.string.search_kw_flyme_windows,
            targetPage = HyperGoSubPage.FLYME_WINDOWS,
            opensPage = true
        ),
        SearchableFeature(
            id = "alive_wallpaper",
            titleRes = R.string.alive_title,
            keywordsRes = R.string.search_kw_alive,
            targetPage = HyperGoSubPage.FLYME_ALIVE,
            opensPage = true
        ),
        SearchableFeature(
            id = "flyme_icons",
            titleRes = R.string.fly_icons,
            keywordsRes = R.string.search_kw_flyme_icons,
            targetPage = HyperGoSubPage.FLYME_ICONS,
            opensPage = true
        ),
        SearchableFeature(
            id = "fly_glyphs",
            titleRes = R.string.fly_glyphs,
            keywordsRes = R.string.search_kw_fly_glyphs,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_shade_wallpaper",
            titleRes = R.string.fly_shade_wallpaper,
            keywordsRes = R.string.search_kw_fly_shade_wallpaper,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_shade_cards",
            titleRes = R.string.fly_shade_cards,
            keywordsRes = R.string.search_kw_fly_shade_cards,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_cc",
            titleRes = R.string.fly_cc_on,
            keywordsRes = R.string.search_kw_fly_cc,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "flyme_rings",
            titleRes = R.string.fly_rings,
            keywordsRes = R.string.search_kw_flyme_rings,
            targetPage = HyperGoSubPage.FLYME_RINGS,
            opensPage = true
        ),
        SearchableFeature(
            id = "flyme_tones",
            titleRes = R.string.fly_tones,
            keywordsRes = R.string.search_kw_flyme_tones,
            targetPage = HyperGoSubPage.FLYME_TONES,
            opensPage = true
        ),
        SearchableFeature(
            id = "fly_corner",
            titleRes = R.string.fly_corner,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_index",
            titleRes = R.string.fly_index,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_light",
            titleRes = R.string.fly_light,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fly_hover",
            titleRes = R.string.fly_hover,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_mback",
            titleRes = R.string.mback_title,
            keywordsRes = R.string.search_kw_mback,
            targetPage = HyperGoSubPage.FLYME,
            isSwitch = true
        ),
        SearchableFeature(
            id = "gesture_bar_lift",
            titleRes = R.string.gesture_bar_lift,
            keywordsRes = R.string.search_kw_gesture_bar_lift,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "gesture_bar_bounce",
            titleRes = R.string.gesture_bar_bounce,
            keywordsRes = R.string.search_kw_gesture_bar_bounce,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hide_mi_share",
            titleRes = R.string.hide_mi_share,
            keywordsRes = R.string.search_kw_hide_mi_share,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sb_dual_row",
            titleRes = R.string.dual_row_status_bar,
            keywordsRes = R.string.search_kw_sb_dual_row,
            targetPage = HyperGoSubPage.DUAL_ROW,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fused_icon",
            titleRes = R.string.fused_icon,
            keywordsRes = R.string.search_kw_fused_icon,
            targetPage = HyperGoSubPage.FUSED_ICON,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fused_performance_color",
            titleRes = R.string.fused_performance_color,
            targetPage = HyperGoSubPage.FUSED_ICON
        ),
        SearchableFeature(
            id = "clock_segments",
            titleRes = R.string.clock_segments,
            keywordsRes = R.string.search_kw_clock_segments,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "icon_ignore_sys_hide",
            titleRes = R.string.ignore_system_icon_hiding,
            keywordsRes = R.string.search_kw_icon_ignore_sys_hide,
            targetPage = HyperGoSubPage.ICON_VISIBILITY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "notif_max_icons",
            titleRes = R.string.maximum_notification_icons,
            keywordsRes = R.string.search_kw_notif_max_icons,
            targetPage = HyperGoSubPage.LAYOUT
        ),
        SearchableFeature(
            id = "layout_show_alarm_only_before_it_rings",
            titleRes = R.string.show_alarm_only_before_it_rings,
            targetPage = HyperGoSubPage.ICON_VISIBILITY
        ),
        SearchableFeature(
            id = "sb_region_sampling",
            titleRes = R.string.adaptive_light_dark_sampling,
            keywordsRes = R.string.search_kw_sb_region_sampling,
            targetPage = HyperGoSubPage.LAYOUT
        ),

        // ICON_ARRANGEMENT
        SearchableFeature(
            id = "icon_order",
            titleRes = R.string.enable_custom_icon_order,
            keywordsRes = R.string.search_kw_icon_order,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "icon_arrangement_move_invisible_icons_forward_automatically",
            titleRes = R.string.move_invisible_icons_forward_automatically,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "icon_arrangement_adjust_icon_order",
            titleRes = R.string.adjust_icon_order,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT
        ),
        SearchableFeature(
            id = "left_container",
            titleRes = R.string.enable_left_side_status_icon_area,
            keywordsRes = R.string.search_kw_left_container,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "icon_arrangement_only_when_unlocked",
            titleRes = R.string.only_when_unlocked,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "compound_icon",
            titleRes = R.string.merge_into_one_slot,
            keywordsRes = R.string.search_kw_compound_icon,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "icon_arrangement_combined_icon_priority",
            titleRes = R.string.combined_icon_priority,
            targetPage = HyperGoSubPage.ICON_ARRANGEMENT
        ),

        // TAP_GESTURES
        SearchableFeature(
            id = "tap_gestures_tap_empty_area",
            titleRes = R.string.tap_empty_area,
            targetPage = HyperGoSubPage.TAP_GESTURES
        ),
        SearchableFeature(
            id = "sb_tap_gesture",
            titleRes = R.string.double_tap_empty_area,
            keywordsRes = R.string.search_kw_sb_tap_gesture,
            targetPage = HyperGoSubPage.TAP_GESTURES
        ),

        // CLOCK
        SearchableFeature(
            id = "center_shade_clock",
            titleRes = R.string.center_shade_clock,
            keywordsRes = R.string.search_kw_center_shade_clock,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "clock_en",
            titleRes = R.string.custom_status_bar_clock,
            keywordsRes = R.string.search_kw_clock_en,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "clock_geek",
            titleRes = R.string.advanced_mode,
            keywordsRes = R.string.search_kw_clock_geek,
            targetPage = HyperGoSubPage.CLOCK,
            ownSwitch = statusBarSwitch(
                isOn = { it.clockGeekMode },
                turn = { c, v -> c.copy(clockEnabled = true, clockGeekMode = v) }
            )
        ),
        SearchableFeature(
            id = "clock_sec",
            titleRes = R.string.show_seconds,
            keywordsRes = R.string.search_kw_clock_sec,
            targetPage = HyperGoSubPage.CLOCK,
            ownSwitch = statusBarSwitch(
                isOn = { it.clockShowSeconds },
                turn = { c, v -> c.copy(clockEnabled = true, clockShowSeconds = v) }
            )
        ),
        SearchableFeature(
            id = "clock_zero",
            titleRes = R.string.leading_zero_hours,
            keywordsRes = R.string.search_kw_clock_zero,
            targetPage = HyperGoSubPage.CLOCK,
            ownSwitch = statusBarSwitch(
                isOn = { it.clockLeadingZero },
                turn = { c, v -> c.copy(clockEnabled = true, clockLeadingZero = v) }
            )
        ),
        SearchableFeature(
            id = "clock_ampm",
            titleRes = R.string.show_am_pm,
            keywordsRes = R.string.search_kw_clock_ampm,
            targetPage = HyperGoSubPage.CLOCK,
            ownSwitch = statusBarSwitch(
                isOn = { it.clockShowAmPm },
                turn = { c, v -> c.copy(clockEnabled = true, clockShowAmPm = v) }
            )
        ),
        SearchableFeature(
            id = "clock_fixed_width_prevent_jitter",
            titleRes = R.string.fixed_width_prevent_jitter,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "clock_disable_transition_animation",
            titleRes = R.string.disable_transition_animation,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "clock_fix_color",
            titleRes = R.string.fix_light_dark_color_issues,
            keywordsRes = R.string.search_kw_clock_fix_color,
            targetPage = HyperGoSubPage.CLOCK,
            ownSwitch = statusBarSwitch(
                isOn = { it.clockFixColor },
                turn = { c, v -> c.copy(clockEnabled = true, clockFixColor = v) }
            )
        ),
        SearchableFeature(
            id = "clock_hide_tablet_date_clock",
            titleRes = R.string.hide_tablet_date_clock,
            targetPage = HyperGoSubPage.CLOCK,
            isSwitch = true
        ),
        SearchableFeature(
            id = "clock_status_bar_time",
            titleRes = R.string.status_bar_time,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_large_notification_shade_clock",
            titleRes = R.string.large_notification_shade_clock,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "shade_clock_size",
            titleRes = R.string.shade_clock_size,
            keywordsRes = R.string.search_kw_center_shade_clock,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "shade_date_format",
            titleRes = R.string.shade_date_format,
            keywordsRes = R.string.search_kw_shade_date_format,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_date_format",
            titleRes = R.string.date_format,
            keywordsRes = R.string.search_kw_clock_date_format,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_landscape_time",
            titleRes = R.string.landscape_time,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_control_center_date",
            titleRes = R.string.control_center_date,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_size",
            titleRes = R.string.font_size,
            keywordsRes = R.string.search_kw_clock_size,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_two_line_alignment",
            titleRes = R.string.two_line_alignment,
            targetPage = HyperGoSubPage.CLOCK
        ),
        SearchableFeature(
            id = "clock_line_spacing",
            titleRes = R.string.line_spacing,
            targetPage = HyperGoSubPage.CLOCK
        ),

        // FONT
        SearchableFeature(
            id = "font_vf",
            titleRes = R.string.enable_variable_font,
            keywordsRes = R.string.search_kw_font_vf,
            targetPage = HyperGoSubPage.FONT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "font_font_source",
            titleRes = R.string.font_source,
            targetPage = HyperGoSubPage.FONT
        ),
        SearchableFeature(
            id = "font_weight_status_bar_time",
            titleRes = R.string.status_bar_time,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_status_bar_date",
            titleRes = R.string.status_bar_date,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_large_notification_shade_time",
            titleRes = R.string.large_notification_shade_time,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_control_center_date",
            titleRes = R.string.control_center_date,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_lock_screen_carrier",
            titleRes = R.string.lock_screen_carrier,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_mobile_network_type",
            titleRes = R.string.mobile_network_type,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_battery_percentage",
            titleRes = R.string.battery_percentage,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),
        SearchableFeature(
            id = "font_weight_network_speed",
            titleRes = R.string.network_speed,
            targetPage = HyperGoSubPage.FONT,
            sectionRes = R.string.setting_group_font_weight
        ),

        // MOBILE
        SearchableFeature(
            id = "mobile_only_data_sim",
            titleRes = R.string.show_only_data_sim,
            keywordsRes = R.string.search_kw_mobile_only_data_sim,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_sim_1",
            titleRes = R.string.hide_sim_1,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_sim_2",
            titleRes = R.string.hide_sim_2,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_on_wifi",
            titleRes = R.string.mobile_hide_on_wifi,
            keywordsRes = R.string.search_kw_mobile_hide_on_wifi,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_no_sim_icon",
            titleRes = R.string.hide_no_sim_icon,
            targetPage = HyperGoSubPage.MOBILE,
            ownSwitch = statusBarSwitch(
                isOn = { StatusBarConfig.NO_SIM in it.hiddenStatusBarSlots && StatusBarConfig.NO_SIM in it.hiddenControlCenterSlots },
                turn = StatusBarConfig::withNoSimHidden,
                onlyIn = StatusBarConfig::onlyPlaceHidingNoSim
            )
        ),
        SearchableFeature(
            id = "mobile_real_signal_level",
            titleRes = R.string.mobile_real_signal_level,
            keywordsRes = R.string.search_kw_mobile_real_signal_level,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_act",
            titleRes = R.string.hide_data_activity_arrows,
            keywordsRes = R.string.search_kw_mobile_hide_act,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_roaming_icon",
            titleRes = R.string.hide_roaming_icon,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_small_roaming_badge",
            titleRes = R.string.hide_small_roaming_badge,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_block_all_roaming_indicators",
            titleRes = R.string.block_all_roaming_indicators,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_volte",
            titleRes = R.string.hide_volte,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_volte_no_service_icon",
            titleRes = R.string.hide_volte_no_service_icon,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_vowifi",
            titleRes = R.string.hide_vowifi,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_hd",
            titleRes = R.string.hide_hd_call_icon,
            keywordsRes = R.string.search_kw_mobile_hide_hd,
            targetPage = HyperGoSubPage.MOBILE,
            isSwitch = true
        ),

        // STACKED_SIGNAL
        SearchableFeature(
            id = "stacked_sig",
            titleRes = R.string.enable_stacked_signal_icon,
            keywordsRes = R.string.search_kw_stacked_sig,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "stacked_signal_icon_style",
            titleRes = R.string.icon_style,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_scale",
            titleRes = R.string.scale,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_foreground_opacity",
            titleRes = R.string.foreground_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_background_opacity",
            titleRes = R.string.background_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_no_service_opacity",
            titleRes = R.string.no_service_opacity,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_small_built_in_network_type",
            titleRes = R.string.small_built_in_network_type,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "stacked_signal_large_standalone_network_type",
            titleRes = R.string.large_standalone_network_type,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "stacked_signal_large_text_vertical_offset",
            titleRes = R.string.large_text_vertical_offset,
            targetPage = HyperGoSubPage.STACKED_SIGNAL
        ),
        SearchableFeature(
            id = "stacked_signal_hide_type_when_disconnected",
            titleRes = R.string.hide_type_when_disconnected,
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            isSwitch = true
        ),

        // NETWORK_TYPE
        SearchableFeature(
            id = "mobile_standalone",
            titleRes = R.string.standalone_network_type_icon,
            keywordsRes = R.string.search_kw_mobile_standalone,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "mobile_swap",
            titleRes = R.string.move_network_type_right_signal,
            keywordsRes = R.string.search_kw_mobile_swap,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "network_type_hide_network_type_5g_4g",
            titleRes = R.string.hide_network_type_5g_4g,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_hide_type_wifi",
            titleRes = R.string.hide_network_type_on_wifi,
            keywordsRes = R.string.search_kw_mobile_hide_type_wifi,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mobile_5g_text",
            titleRes = R.string.custom_network_type_text,
            keywordsRes = R.string.search_kw_mobile_5g_text,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "network_type_5ga",
            titleRes = R.string.five_ga_style,
            keywordsRes = R.string.five_ga_summary,
            targetPage = HyperGoSubPage.NETWORK_TYPE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "network_type_edit_15_item_mapping",
            titleRes = R.string.edit_15_item_mapping,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font",
            titleRes = R.string.type_font,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font_weight",
            titleRes = R.string.type_font_weight,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_font_width",
            titleRes = R.string.font_width,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_type_font_size",
            titleRes = R.string.type_font_size,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),
        SearchableFeature(
            id = "network_type_vertical_offset",
            titleRes = R.string.vertical_offset,
            targetPage = HyperGoSubPage.NETWORK_TYPE
        ),

        // WIFI
        SearchableFeature(
            id = "wifi_custom",
            titleRes = R.string.custom_wifi_icon,
            keywordsRes = R.string.search_kw_wifi_custom,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_icon_scale",
            titleRes = R.string.icon_scale,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_std",
            titleRes = R.string.wifi_standard_badge_5_6_7,
            keywordsRes = R.string.search_kw_wifi_std,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_standard_mapping_table",
            titleRes = R.string.standard_mapping_table,
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_act",
            titleRes = R.string.hide_wifi_activity_arrows,
            keywordsRes = R.string.search_kw_wifi_act,
            targetPage = HyperGoSubPage.WIFI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "wifi_move_activity_arrows_right",
            titleRes = R.string.move_activity_arrows_right,
            targetPage = HyperGoSubPage.WIFI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "wifi_hide_icon_without_network",
            titleRes = R.string.hide_icon_without_network,
            targetPage = HyperGoSubPage.WIFI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "wifi_swap_mobile",
            titleRes = R.string.swap_mobile_network_and_wifi_positions,
            keywordsRes = R.string.search_kw_wifi_swap_mobile,
            targetPage = HyperGoSubPage.WIFI,
            isSwitch = true
        ),

        // NET_SPEED
        SearchableFeature(
            id = "netspeed_en",
            titleRes = R.string.custom_network_speed,
            keywordsRes = R.string.search_kw_netspeed_en,
            targetPage = HyperGoSubPage.NET_SPEED,
            isSwitch = true
        ),
        SearchableFeature(
            id = "net_speed_display_style",
            titleRes = R.string.display_style,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_unit_format",
            titleRes = R.string.unit_format,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_two_line_alignment",
            titleRes = R.string.two_line_alignment,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_refresh_interval",
            titleRes = R.string.refresh_interval,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_font_scale",
            titleRes = R.string.font_scale,
            targetPage = HyperGoSubPage.NET_SPEED
        ),
        SearchableFeature(
            id = "net_speed_swap_value_and_direction_icon",
            titleRes = R.string.swap_value_and_direction_icon,
            targetPage = HyperGoSubPage.NET_SPEED,
            isSwitch = true
        ),
        SearchableFeature(
            id = "netspeed_autohide",
            titleRes = R.string.hide_at_low_speed,
            keywordsRes = R.string.search_kw_netspeed_autohide,
            targetPage = HyperGoSubPage.NET_SPEED,
            ownSwitch = statusBarSwitch(
                isOn = { it.netSpeedAutoHide },
                turn = { c, v -> c.copy(netSpeedEnabled = true, netSpeedAutoHide = v) }
            )
        ),
        SearchableFeature(
            id = "net_speed_low_speed_threshold",
            titleRes = R.string.low_speed_threshold,
            targetPage = HyperGoSubPage.NET_SPEED
        ),

        // BATTERY
        SearchableFeature(
            id = "bat_style",
            titleRes = R.string.status_bar_battery_style,
            keywordsRes = R.string.search_kw_bat_style,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_control_center_battery_style",
            titleRes = R.string.control_center_battery_style,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_hide_chg",
            titleRes = R.string.hide_charging_bolt,
            keywordsRes = R.string.search_kw_bat_hide_chg,
            targetPage = HyperGoSubPage.BATTERY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_swap_icon_and_percentage",
            titleRes = R.string.swap_icon_and_percentage,
            targetPage = HyperGoSubPage.BATTERY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_percent_sign_percent",
            titleRes = R.string.percent_sign_percent,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale",
            titleRes = R.string.battery_icon_size,
            keywordsRes = R.string.search_kw_bat_icon_scale,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale_inside",
            titleRes = R.string.scale_inner_percentage_with_icon,
            keywordsRes = R.string.search_kw_bat_icon_scale_inside,
            targetPage = HyperGoSubPage.BATTERY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_outside_percentage_font_size",
            titleRes = R.string.outside_percentage_font_size,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_inside_percentage_font_size",
            titleRes = R.string.inside_percentage_font_size,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_percent_sign_vertical_offset",
            titleRes = R.string.percent_sign_vertical_offset,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_left_padding",
            titleRes = R.string.left_padding,
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "battery_right_padding",
            titleRes = R.string.right_padding,
            targetPage = HyperGoSubPage.BATTERY
        ),

        // BATTERY_INFO
        SearchableFeature(
            id = "bat_detail",
            titleRes = R.string.show_live_battery_info_in_status,
            keywordsRes = R.string.search_kw_bat_detail,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_temperature_c",
            titleRes = R.string.temperature_c,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_temp_source",
            titleRes = R.string.temperature_source,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_current_ma",
            titleRes = R.string.current_ma,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_power_w",
            titleRes = R.string.power_w,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_only_while_charging",
            titleRes = R.string.only_while_charging,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_two_line_display",
            titleRes = R.string.two_line_display,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        // Pinned rows are stored by the id, which is from when this was a switch.
        SearchableFeature(
            id = "battery_info_show_left_battery",
            titleRes = R.string.dual_row_position,
            keywordsRes = R.string.search_kw_battery_info_position,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_before_icon",
            titleRes = R.string.battery_info_before_icon,
            keywordsRes = R.string.search_kw_battery_info_before_icon,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_reverse_order",
            titleRes = R.string.reverse_order,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_always_show_current_as_positive",
            titleRes = R.string.always_show_current_as_positive,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_current_scale_correction",
            titleRes = R.string.current_scale_correction,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_show_temperature_decimals",
            titleRes = R.string.show_temperature_decimals,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_hide_units",
            titleRes = R.string.hide_units,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_bold_text",
            titleRes = R.string.bold_text,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_fixed_width",
            titleRes = R.string.fixed_width,
            targetPage = HyperGoSubPage.BATTERY_INFO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "battery_info_refresh_interval",
            titleRes = R.string.refresh_interval,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),
        SearchableFeature(
            id = "battery_info_font_size",
            titleRes = R.string.font_size,
            targetPage = HyperGoSubPage.BATTERY_INFO
        ),

        // HYPERISLAND
        SearchableFeature(
            id = "island_always_on",
            titleRes = R.string.keep_hyperisland_always,
            keywordsRes = R.string.search_kw_island_always_on,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hyperisland_always_on_width",
            titleRes = R.string.always_on_width,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "hyperisland_always_on_height",
            titleRes = R.string.always_on_height,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "hyperisland_top_vertical_adjustment",
            titleRes = R.string.top_vertical_adjustment,
            targetPage = HyperGoSubPage.HYPERISLAND
        ),
        SearchableFeature(
            id = "island_wl",
            titleRes = R.string.unlock_hyperisland_focus_notification_allowlist,
            keywordsRes = R.string.search_kw_island_wl,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "island_media_mw",
            titleRes = R.string.unlock_floating_windows_media_island,
            keywordsRes = R.string.search_kw_island_media_mw,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "island_hide_toast",
            titleRes = R.string.hide_status_toasts,
            keywordsRes = R.string.search_kw_island_hide_toast,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "isl4_bridge_progress",
            titleRes = R.string.show_third_party_progress_and_live,
            keywordsRes = R.string.search_kw_isl4_bridge_progress,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "isl4_ai_focus",
            titleRes = R.string.unlock_focus_notifications_and_ai_summaries,
            keywordsRes = R.string.search_kw_isl4_ai_focus,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "isl4_gestures",
            titleRes = R.string.enhance_hyperisland_switching_and_gestures,
            keywordsRes = R.string.search_kw_isl4_gestures,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_screen_share_island",
            titleRes = R.string.hide_screen_sharing_island,
            keywordsRes = R.string.search_kw_sec_screen_share_island,
            targetPage = HyperGoSubPage.HYPERISLAND,
            isSwitch = true
        ),

        // NOTIF_CONTROL_CENTER
        SearchableFeature(
            id = "ncc_auto_expand",
            titleRes = R.string.expand_notifications_automatically,
            keywordsRes = R.string.search_kw_ncc_auto_expand,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_disable_fold",
            titleRes = R.string.dont_fold_unimportant_and_older_notifications,
            keywordsRes = R.string.search_kw_ncc_disable_fold,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_pull_freeform",
            titleRes = R.string.pull_down_notifications_into_floating_window,
            keywordsRes = R.string.search_kw_ncc_pull_freeform,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_max_count",
            titleRes = R.string.remove_notification_count_limits,
            keywordsRes = R.string.search_kw_ncc_max_count,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_mute_screen_on",
            titleRes = R.string.mute_notifications_while_using_phone,
            keywordsRes = R.string.search_kw_ncc_mute_screen_on,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_media_cover",
            titleRes = R.string.media_cover,
            keywordsRes = R.string.search_kw_ncc_media_cover,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_media_progress",
            titleRes = R.string.media_progress,
            keywordsRes = R.string.search_kw_ncc_media_progress,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "ncc_media_hide_output",
            titleRes = R.string.media_hide_output,
            keywordsRes = R.string.search_kw_ncc_media_hide_output,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_hide_edit",
            titleRes = R.string.hide_edit_button_in_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_edit,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            ownSwitch = systemSwitch(
                isOn = { it.notifCc.ccHideEditButton && !it.notifCc.ccTileWidthsEditable },
                turn = { c, v ->
                c.copy(notifCc = c.notifCc.copy(ccHideEditButton = v, ccEditTileWidths = c.notifCc.ccEditTileWidths && !(v && c.notifCc.ccTileWidthsEditable)))
            }
            )
        ),
        SearchableFeature(
            id = "ncc_cc_hide_carrier",
            titleRes = R.string.hide_carrier_name_in_control_center,
            keywordsRes = R.string.search_kw_ncc_cc_hide_carrier,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_hide_after_tap",
            titleRes = R.string.hide_control_center_after_tap,
            keywordsRes = R.string.search_kw_ncc_cc_hide_after_tap,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_edit_tile_widths",
            titleRes = R.string.cc_edit_tile_widths,
            keywordsRes = R.string.search_kw_ncc_cc_edit_tile_widths,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_layout",
            titleRes = R.string.cc_layout_on,
            keywordsRes = R.string.search_kw_ncc_cc_layout,
            targetPage = HyperGoSubPage.CC_LAYOUT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_tile_cols",
            titleRes = R.string.tiles_per_row,
            keywordsRes = R.string.search_kw_ncc_cc_tile_cols,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "ncc_cc_bright_vol_pct",
            titleRes = R.string.show_brightness_and_volume_percentages,
            keywordsRes = R.string.search_kw_ncc_cc_bright_vol_pct,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_brightness_icon",
            titleRes = R.string.tap_brightness_icon_for_auto,
            keywordsRes = R.string.search_kw_ncc_cc_brightness_icon,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ncc_cc_5g_toggle",
            titleRes = R.string.show_5g_toggle_in_mobile_data_detail,
            keywordsRes = R.string.search_kw_ncc_cc_5g_toggle,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_bubble_wl",
            titleRes = R.string.unlock_bubble_notification_allowlist,
            keywordsRes = R.string.search_kw_sec_bubble_wl,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "notif_control_center_hide_displaying_over_other_apps_notifications",
            titleRes = R.string.hide_displaying_over_other_apps_notifications,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_barrage_apps",
            titleRes = R.string.unlock_barrage_notification_allowlist,
            keywordsRes = R.string.search_kw_utl_barrage_apps,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_barrage_noclick",
            titleRes = R.string.make_barrage_notifications_non_clickable,
            keywordsRes = R.string.search_kw_utl_barrage_noclick,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_barrage_len",
            titleRes = R.string.maximum_barrage_text_length,
            keywordsRes = R.string.search_kw_utl_barrage_len,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),

        // GESTURE_BAR
        SearchableFeature(
            id = "nav_hide_bar",
            titleRes = R.string.hide_bottom_gesture_bar,
            keywordsRes = R.string.search_kw_nav_hide_bar,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_hide_freeform_bar",
            titleRes = R.string.hide_floating_window_gesture_bar,
            keywordsRes = R.string.search_kw_nav_hide_freeform_bar,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_bar_height_dp",
            titleRes = R.string.custom_navigation_bar_height,
            keywordsRes = R.string.search_kw_nav_bar_height_dp,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "nav_custom_size",
            titleRes = R.string.custom_gesture_bar_size_and_opacity,
            keywordsRes = R.string.search_kw_nav_custom_size,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_width",
            titleRes = R.string.gesture_bar_width,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_thickness",
            titleRes = R.string.gesture_bar_thickness,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_opacity",
            titleRes = R.string.gesture_bar_opacity,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "nav_custom_color",
            titleRes = R.string.custom_gesture_bar_colors,
            keywordsRes = R.string.search_kw_nav_custom_color,
            targetPage = HyperGoSubPage.GESTURE_BAR,
            isSwitch = true
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_color_on_dark_backgrounds",
            titleRes = R.string.gesture_bar_color_on_dark_backgrounds,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_gesture_bar_color_on_light_backgrounds",
            titleRes = R.string.gesture_bar_color_on_light_backgrounds,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),

        SearchableFeature(
            id = "gesture_bar_tap",
            titleRes = R.string.mback_tap,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_double_tap",
            titleRes = R.string.key_double_tap,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_hold",
            titleRes = R.string.mback_hold,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),
        SearchableFeature(
            id = "gesture_bar_swipe_down",
            titleRes = R.string.key_swipe_down,
            keywordsRes = R.string.search_kw_bar_shortcuts,
            sectionRes = R.string.key_section,
            targetPage = HyperGoSubPage.GESTURE_BAR
        ),

        // AI_KEY
        SearchableFeature(
            id = "ai_key_press",
            titleRes = R.string.key_press,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),
        SearchableFeature(
            id = "ai_key_double_press",
            titleRes = R.string.key_double_tap,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),
        SearchableFeature(
            id = "ai_key_hold",
            titleRes = R.string.mback_hold,
            keywordsRes = R.string.search_kw_ai_key,
            targetPage = HyperGoSubPage.AI_KEY
        ),

        // BACK_GESTURE
        SearchableFeature(
            id = "nav_edge_back_land",
            titleRes = R.string.disable_edge_back_in_landscape_full,
            keywordsRes = R.string.search_kw_nav_edge_back_land,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_fix_pred_back",
            titleRes = R.string.fix_predictive_back_triggering_too_early,
            keywordsRes = R.string.search_kw_nav_fix_pred_back,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_back_haptic",
            titleRes = R.string.back_gesture_haptics,
            keywordsRes = R.string.search_kw_nav_back_haptic,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),
        SearchableFeature(
            id = "nav_custom_back_zone",
            titleRes = R.string.custom_back_gesture_area,
            keywordsRes = R.string.search_kw_nav_custom_back_zone,
            targetPage = HyperGoSubPage.BACK_GESTURE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "back_gesture_edge_trigger_width",
            titleRes = R.string.edge_trigger_width,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),
        SearchableFeature(
            id = "back_gesture_inactive_area_at_top",
            titleRes = R.string.inactive_area_at_top,
            targetPage = HyperGoSubPage.BACK_GESTURE
        ),

        // RECENTS
        SearchableFeature(
            id = "nav_snapshot_mask",
            titleRes = R.string.remove_privacy_mask_on_recents_cards,
            keywordsRes = R.string.search_kw_nav_snapshot_mask,
            targetPage = HyperGoSubPage.RECENTS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_hidden_recents",
            titleRes = R.string.hide_recents_cards_selected_apps,
            keywordsRes = R.string.search_kw_nav_hidden_recents,
            targetPage = HyperGoSubPage.RECENTS
        ),
        SearchableFeature(
            id = "nav_hide_recents_clear",
            titleRes = R.string.hide_clear_all_button_in_recents,
            keywordsRes = R.string.search_kw_nav_hide_recents_clear,
            targetPage = HyperGoSubPage.RECENTS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "nav_zero_dex_native",
            titleRes = R.string.enable_zero_dex_launcher_native_hook,
            keywordsRes = R.string.search_kw_nav_zero_dex_native,
            targetPage = HyperGoSubPage.RECENTS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sub_pa_widgets",
            titleRes = R.string.remove_app_vault_widget_limit,
            keywordsRes = R.string.search_kw_sub_pa_widgets,
            targetPage = HyperGoSubPage.RECENTS,
            isSwitch = true
        ),

        // SMALL_SCREEN
        SearchableFeature(
            id = "small_screen",
            titleRes = R.string.small_screen,
            keywordsRes = R.string.search_kw_small_screen,
            targetPage = HyperGoSubPage.SMALL_SCREEN,
            isSwitch = true
        ),

        // HOME_ICONS
        SearchableFeature(
            id = "ssn_app_icon_names",
            titleRes = R.string.rename_app_icons,
            keywordsRes = R.string.search_kw_ssn_app_icon_names,
            targetPage = HyperGoSubPage.HOME_ICONS
        ),
        SearchableFeature(
            id = "ssn_share_app",
            titleRes = R.string.share_app_from_launcher,
            keywordsRes = R.string.search_kw_ssn_share_app,
            targetPage = HyperGoSubPage.HOME_ICONS,
            isSwitch = true
        ),

        // FLOATING_WINDOWS
        SearchableFeature(
            id = "fw_force_freeform",
            titleRes = R.string.allow_floating_windows_for_all_apps,
            keywordsRes = R.string.search_kw_fw_force_freeform,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_more_channel_options",
            titleRes = R.string.more_notification_category_options,
            keywordsRes = R.string.search_kw_more_channel_options,
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_freeform_limit",
            titleRes = R.string.remove_floating_window_limit,
            keywordsRes = R.string.search_kw_fw_freeform_limit,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_freeform_pin",
            titleRes = R.string.keep_docked_floating_windows_running,
            keywordsRes = R.string.search_kw_fw_freeform_pin,
            targetPage = HyperGoSubPage.FLOATING_WINDOWS,
            isSwitch = true
        ),

        // HYPER_AI
        SearchableFeature(
            id = "hai_recognize_bl",
            titleRes = R.string.remove_xiaoai_screen_recognition_blocklist,
            keywordsRes = R.string.search_kw_hai_recognize_bl,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_writing_memory",
            titleRes = R.string.open_ai_writing_and_device_memory,
            keywordsRes = R.string.search_kw_hai_writing_memory,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_voice_offline",
            titleRes = R.string.allow_recording_wake_word_offline,
            keywordsRes = R.string.search_kw_hai_voice_offline,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_no_watermark",
            titleRes = R.string.remove_hyperai_and_beta_watermarks,
            keywordsRes = R.string.search_kw_hai_no_watermark,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_any_browser",
            titleRes = R.string.use_any_browser_ai_search,
            keywordsRes = R.string.search_kw_hai_any_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_portal_browser",
            titleRes = R.string.open_taplus_links_in_any_browser,
            keywordsRes = R.string.search_kw_hai_portal_browser,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_aivs_folder",
            titleRes = R.string.redirect_aivs_cache_folder,
            keywordsRes = R.string.search_kw_hai_aivs_folder,
            targetPage = HyperGoSubPage.HYPER_AI,
            isSwitch = true
        ),
        SearchableFeature(
            id = "hai_xiaoai_search_url",
            titleRes = R.string.super_xiaoai_custom_search_url,
            keywordsRes = R.string.search_kw_hai_xiaoai_search_url,
            targetPage = HyperGoSubPage.HYPER_AI
        ),

        // BLUETOOTH_AUDIO
        SearchableFeature(
            id = "con_bt_island",
            titleRes = R.string.unlock_bluetooth_pairing_pop_up_allowlist,
            keywordsRes = R.string.search_kw_con_bt_island,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_bt_airpods",
            titleRes = R.string.better_airpods_battery_and_announcements,
            keywordsRes = R.string.search_kw_con_bt_airpods,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_bt_read_notifs",
            titleRes = R.string.read_out_notifications_from_every_app,
            keywordsRes = R.string.search_kw_con_bt_read_notifs,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_bt_auracast",
            titleRes = R.string.unlock_auracast_broadcast_audio,
            keywordsRes = R.string.search_kw_con_bt_auracast,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_bt_dist_audio",
            titleRes = R.string.bluetooth_mic_and_cross_device_audio,
            keywordsRes = R.string.search_kw_con_bt_dist_audio,
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            isSwitch = true
        ),

        // HYPER_CONNECT
        SearchableFeature(
            id = "con_hc_apple_watch",
            titleRes = R.string.unlock_apple_watch_notification_allowlist,
            keywordsRes = R.string.search_kw_con_hc_apple_watch,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_hc_apple_relay",
            titleRes = R.string.better_apple_call_relay_and_ai,
            keywordsRes = R.string.search_kw_con_hc_apple_relay,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_hc_mirror",
            titleRes = R.string.unlock_screen_handoff_and_pc_clipboard,
            keywordsRes = R.string.search_kw_con_hc_mirror,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_hc_lebo",
            titleRes = R.string.block_lebo_casting_junk_folder,
            keywordsRes = R.string.search_kw_con_hc_lebo,
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            isSwitch = true
        ),

        // CARWITH
        SearchableFeature(
            id = "con_carwith_apps",
            titleRes = R.string.unlock_in_car_app_allowlist,
            keywordsRes = R.string.search_kw_con_carwith_apps,
            targetPage = HyperGoSubPage.CARWITH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_carwith_model",
            titleRes = R.string.bypass_car_model_blocklist_and_cloud,
            keywordsRes = R.string.search_kw_con_carwith_model,
            targetPage = HyperGoSubPage.CARWITH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "con_carwith_fps",
            titleRes = R.string.unlock_high_resolution_and_frame_rate,
            keywordsRes = R.string.search_kw_con_carwith_fps,
            targetPage = HyperGoSubPage.CARWITH,
            isSwitch = true
        ),

        // REAR_DISPLAY
        SearchableFeature(
            id = "sub_unlock_apps",
            titleRes = R.string.unlock_rear_display_app_allowlist,
            keywordsRes = R.string.search_kw_sub_unlock_apps,
            targetPage = HyperGoSubPage.REAR_DISPLAY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sub_live_board",
            titleRes = R.string.unlock_live_rear_dashboard_and_lyrics,
            keywordsRes = R.string.search_kw_sub_live_board,
            targetPage = HyperGoSubPage.REAR_DISPLAY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sub_timeout",
            titleRes = R.string.custom_rear_display_timeout_seconds,
            keywordsRes = R.string.search_kw_sub_timeout,
            targetPage = HyperGoSubPage.REAR_DISPLAY
        ),

        // INSTALL
        SearchableFeature(
            id = "fw_corepatch_digest",
            titleRes = R.string.disable_apk_digest_verification,
            keywordsRes = R.string.search_kw_fw_corepatch_digest,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_corepatch_downgrade",
            titleRes = R.string.allow_downgrade_installs,
            keywordsRes = R.string.search_kw_fw_corepatch_downgrade,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_corepatch_sign",
            titleRes = R.string.allow_installs_with_different_signature,
            keywordsRes = R.string.search_kw_fw_corepatch_sign,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "install_bypass_permission_and_shared_signature_checks",
            titleRes = R.string.bypass_permission_and_shared_signature_checks,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "install_remove_low_target_sdk_limit",
            titleRes = R.string.remove_low_target_sdk_limit,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_native_installer",
            titleRes = R.string.use_native_android_installer,
            keywordsRes = R.string.search_kw_fw_native_installer,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "install_allow_uninstalling_or_clearing_protected_system",
            titleRes = R.string.allow_uninstalling_or_clearing_protected_system,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "install_bypass_adb_and_shell_install_checks",
            titleRes = R.string.bypass_adb_and_shell_install_checks,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_usb_a11y",
            titleRes = R.string.skip_usb_install_blocking_and_accessibility,
            keywordsRes = R.string.search_kw_sec_usb_a11y,
            targetPage = HyperGoSubPage.INSTALL,
            isSwitch = true
        ),

        // PACKAGE_INSTALLER
        SearchableFeature(
            id = "pkg_ext_info",
            titleRes = R.string.show_full_app_info_on_install,
            keywordsRes = R.string.search_kw_pkg_ext_info,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_safe",
            titleRes = R.string.turn_off_pure_mode_and_risk,
            keywordsRes = R.string.search_kw_pkg_safe,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_count_limit",
            titleRes = R.string.remove_frequent_install_limit,
            keywordsRes = R.string.search_kw_pkg_count_limit,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_cloud_scan",
            titleRes = R.string.skip_cloud_security_scan,
            keywordsRes = R.string.search_kw_pkg_cloud_scan,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_offline",
            titleRes = R.string.fast_install_by_faking_offline,
            keywordsRes = R.string.search_kw_pkg_offline,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "package_installer_treat_every_install_as_system_app",
            titleRes = R.string.treat_every_install_as_system_app,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_spoof_source",
            titleRes = R.string.custom_installer_package_name,
            keywordsRes = R.string.search_kw_pkg_spoof_source,
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER
        ),

        // ADS
        SearchableFeature(
            id = "mkt_splash",
            titleRes = R.string.skip_splash_ads,
            keywordsRes = R.string.search_kw_mkt_splash,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.page_app_store,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_ads",
            titleRes = R.string.clean_up_search_and_recommendation_ads,
            keywordsRes = R.string.search_kw_mkt_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.page_app_store,
            isSwitch = true
        ),
        SearchableFeature(
            id = "pkg_ads",
            titleRes = R.string.block_ads_and_recommendations_on_install,
            keywordsRes = R.string.search_kw_pkg_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.package_installer,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_splash_ads",
            titleRes = R.string.skip_splash_screen_and_block_ads,
            keywordsRes = R.string.search_kw_brw_splash_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.xiaomi_browser,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_splash_ads",
            titleRes = R.string.skip_splash_screen_and_remove_themes,
            keywordsRes = R.string.search_kw_thm_splash_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.themes,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_clean_home",
            titleRes = R.string.clean_up_home_page_cards,
            keywordsRes = R.string.search_kw_sec_clean_home,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_skip_splash",
            titleRes = R.string.skip_security_splash_screen,
            keywordsRes = R.string.search_kw_sec_skip_splash,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_sidebar_toolbox",
            titleRes = R.string.clean_up_sidebar_game_and_video,
            keywordsRes = R.string.search_kw_sec_sidebar_toolbox,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_na_ads",
            titleRes = R.string.block_network_assistant_ads,
            keywordsRes = R.string.search_kw_sec_na_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.app_security,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_mms_ads",
            titleRes = R.string.block_promo_cards_and_bottom_menu,
            keywordsRes = R.string.search_kw_com_mms_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.messages_and_contacts,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_contacts_ads",
            titleRes = R.string.block_carrier_store_ads_in_contacts,
            keywordsRes = R.string.search_kw_com_contacts_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.messages_and_contacts,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_remote_ads",
            titleRes = R.string.block_splash_and_feed_ads,
            keywordsRes = R.string.search_kw_utl_remote_ads,
            targetPage = HyperGoSubPage.ADS,
            sectionRes = R.string.mi_remote,
            isSwitch = true
        ),

        // APP_STORE
        SearchableFeature(
            id = "mkt_upd_dialog",
            titleRes = R.string.block_update_pop_ups_and_auto,
            keywordsRes = R.string.search_kw_mkt_upd_dialog,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_hide_sec",
            titleRes = R.string.hide_app_security_check,
            keywordsRes = R.string.search_kw_mkt_hide_sec,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_bg_monitor",
            titleRes = R.string.stop_background_install_uninstall_monitoring,
            keywordsRes = R.string.search_kw_mkt_bg_monitor,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "app_store_block_promotional_icon_changes",
            titleRes = R.string.block_promotional_icon_changes,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_blur",
            titleRes = R.string.force_bottom_bar_blur,
            keywordsRes = R.string.search_kw_mkt_blur,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_spoof_device",
            titleRes = R.string.app_store_device_spoofing,
            keywordsRes = R.string.search_kw_mkt_spoof_device,
            targetPage = HyperGoSubPage.APP_STORE
        ),
        SearchableFeature(
            id = "mkt_tab_shortplay",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.short_dramas,
            keywordsRes = R.string.search_kw_mkt_tab_shortplay,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_stop_force_store",
            titleRes = R.string.stop_forced_jumps_xiaomi_app_store,
            keywordsRes = R.string.search_kw_fw_stop_force_store,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_tab_game",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.games,
            keywordsRes = R.string.search_kw_mkt_tab_game,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),
        SearchableFeature(
            id = "mkt_tab_agent",
            titleRes = R.string.hide_tab,
            titleArgRes = R.string.ai_agents,
            keywordsRes = R.string.search_kw_mkt_tab_agent,
            targetPage = HyperGoSubPage.APP_STORE,
            isSwitch = true
        ),

        // UPDATER
        SearchableFeature(
            id = "upd_ota",
            titleRes = R.string.disable_ota_validation_local_packages,
            keywordsRes = R.string.search_kw_upd_ota,
            targetPage = HyperGoSubPage.UPDATER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "upd_older_patch",
            titleRes = R.string.allow_older_security_patch,
            keywordsRes = R.string.search_kw_upd_patch,
            targetPage = HyperGoSubPage.UPDATER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "upd_block",
            titleRes = R.string.block_new_version_pop_ups,
            keywordsRes = R.string.search_kw_upd_block,
            targetPage = HyperGoSubPage.UPDATER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "upd_sota",
            titleRes = R.string.block_silent_sota_component_updates,
            keywordsRes = R.string.search_kw_upd_sota,
            targetPage = HyperGoSubPage.UPDATER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "upd_sota_filter",
            titleRes = R.string.filter_sota_by_package_name,
            keywordsRes = R.string.search_kw_upd_sota_filter,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_mod_device",
            titleRes = R.string.spoof_device_codename_mod_device,
            keywordsRes = R.string.search_kw_upd_mod_device,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_android",
            titleRes = R.string.spoof_android_version,
            keywordsRes = R.string.search_kw_upd_spoof_android,
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_os",
            titleRes = R.string.spoof_hyperos_xms_version,
            keywordsRes = R.string.search_kw_upd_spoof_os,
            targetPage = HyperGoSubPage.UPDATER
        ),

        // BROWSER
        SearchableFeature(
            id = "install_disable_forced_app_link_domain_verification",
            titleRes = R.string.disable_forced_app_link_domain_verification,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_block_upd",
            titleRes = R.string.disable_in_app_update_checks,
            keywordsRes = R.string.search_kw_brw_block_upd,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_simple_header",
            titleRes = R.string.hide_simple_home_page_header,
            keywordsRes = R.string.search_kw_brw_simple_header,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_search_sel",
            titleRes = R.string.restore_search_picks_switch,
            keywordsRes = R.string.search_kw_brw_search_sel,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_client_hints",
            titleRes = R.string.sync_client_hints_when_switching_ua,
            keywordsRes = R.string.search_kw_brw_client_hints,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_back_blacklist",
            titleRes = R.string.fix_back_button_and_disable_url,
            keywordsRes = R.string.search_kw_brw_back_blacklist,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_back_key",
            titleRes = R.string.fix_browser_back_button,
            keywordsRes = R.string.search_kw_brw_back_key,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "brw_debug_pre",
            titleRes = R.string.enable_legacy_debug_and_staging_menu,
            keywordsRes = R.string.search_kw_brw_debug_pre,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "dl_block_xldir",
            titleRes = R.string.block_xldownload_folder,
            keywordsRes = R.string.search_kw_dl_block_xldir,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "dl_hide_xunlei",
            titleRes = R.string.hide_xunlei_branding,
            keywordsRes = R.string.search_kw_dl_hide_xunlei,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),
        SearchableFeature(
            id = "dl_full_url",
            titleRes = R.string.always_show_full_download_link,
            keywordsRes = R.string.search_kw_dl_full_url,
            targetPage = HyperGoSubPage.BROWSER,
            isSwitch = true
        ),

        // MY_DEVICE
        SearchableFeature(
            id = "my_device",
            titleRes = R.string.my_device_custom,
            keywordsRes = R.string.search_kw_my_device,
            targetPage = HyperGoSubPage.MY_DEVICE,
            isSwitch = true
        ),

        // FONT_WORKSHOP
        SearchableFeature(
            id = "font_workshop",
            titleRes = R.string.page_font_workshop,
            keywordsRes = R.string.search_kw_font_workshop,
            targetPage = HyperGoSubPage.FONT_WORKSHOP
        ),

        // THEMES
        SearchableFeature(
            id = "thm_guest_limit",
            titleRes = R.string.remove_free_download_limit_when_signed,
            keywordsRes = R.string.search_kw_thm_guest_limit,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_local_import",
            titleRes = R.string.restore_local_theme_import_button,
            keywordsRes = R.string.search_kw_thm_local_import,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_ai_wallpaper",
            titleRes = R.string.unlock_ai_wallpaper_creation,
            keywordsRes = R.string.search_kw_thm_ai_wallpaper,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_old_ver",
            titleRes = R.string.support_legacy_theme_packages,
            keywordsRes = R.string.search_kw_thm_old_ver,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_loop_lock_video",
            titleRes = R.string.loop_lock_screen_video_wallpaper,
            keywordsRes = R.string.search_kw_thm_loop_lock_video,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "thm_loop_home_video",
            titleRes = R.string.loop_home_screen_video_wallpaper,
            keywordsRes = R.string.search_kw_thm_loop_home_video,
            targetPage = HyperGoSubPage.THEMES,
            isSwitch = true
        ),

        // ANTI_FRAUD
        SearchableFeature(
            id = "sec_xsof_db",
            titleRes = R.string.block_writes_anti_fraud_database,
            keywordsRes = R.string.search_kw_sec_xsof_db,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_xsof_monitor",
            titleRes = R.string.disable_screenshot_call_and_screen_recording,
            keywordsRes = R.string.search_kw_sec_xsof_monitor,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_xsof_query",
            titleRes = R.string.reject_external_xsof_risk_queries,
            keywordsRes = R.string.search_kw_sec_xsof_query,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "anti_fraud_disable_payment_page_monitoring_and_anti",
            titleRes = R.string.disable_payment_page_monitoring_and_anti,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_guard_upload",
            titleRes = R.string.block_silent_uploads_apks_and_app,
            keywordsRes = R.string.search_kw_sec_guard_upload,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_guard_push",
            titleRes = R.string.block_remote_push_commands_and_environment,
            keywordsRes = R.string.search_kw_sec_guard_push,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_joyose",
            titleRes = R.string.disable_joyose_cloud_control_and_scheduled,
            keywordsRes = R.string.search_kw_sec_joyose,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_mitrust",
            titleRes = R.string.block_mitrustservice_status_reports,
            keywordsRes = R.string.search_kw_sec_mitrust,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_analytics",
            titleRes = R.string.block_xiaomi_analytics_and_onetrack_telemetry,
            keywordsRes = R.string.search_kw_sec_analytics,
            targetPage = HyperGoSubPage.ANTI_FRAUD,
            isSwitch = true
        ),

        // PERMISSIONS
        SearchableFeature(
            id = "sec_countdown",
            titleRes = R.string.skip_5_s_10_s_high,
            keywordsRes = R.string.search_kw_sec_countdown,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_keep_a11y",
            titleRes = R.string.keep_accessibility_services_on,
            keywordsRes = R.string.search_kw_sec_keep_a11y,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_chain_dialog",
            titleRes = R.string.block_app_launch_confirmation_dialogs,
            keywordsRes = R.string.search_kw_sec_chain_dialog,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_high_risk",
            titleRes = R.string.unlock_restricted_settings,
            keywordsRes = R.string.search_kw_set_high_risk,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_direct_jump",
            titleRes = R.string.jump_straight_high_risk_permission_pages,
            keywordsRes = R.string.search_kw_set_direct_jump,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_malware_notif",
            titleRes = R.string.block_malicious_app_found_notifications,
            keywordsRes = R.string.search_kw_sec_malware_notif,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_report_btn",
            titleRes = R.string.remove_report_button_from_app_info,
            keywordsRes = R.string.search_kw_sec_report_btn,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_score_100",
            titleRes = R.string.lock_security_score_at_100,
            keywordsRes = R.string.search_kw_sec_score_100,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_app_info_geek",
            titleRes = R.string.advanced_app_info_and_tap_launch,
            keywordsRes = R.string.search_kw_sec_app_info_geek,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_video_heat",
            titleRes = R.string.lift_video_toolbox_temperature_limit,
            keywordsRes = R.string.search_kw_sec_video_heat,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_sys_app_net",
            titleRes = R.string.network_and_power_control_system_apps,
            keywordsRes = R.string.search_kw_sec_sys_app_net,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_na_offline",
            titleRes = R.string.bypass_network_assistant_offline,
            keywordsRes = R.string.search_kw_sec_na_offline,
            targetPage = HyperGoSubPage.PERMISSIONS,
            isSwitch = true
        ),

        // LOCK_PRIVACY
        SearchableFeature(
            id = "fw_strong_auth",
            titleRes = R.string.disable_72_hour_lock_screen_password,
            keywordsRes = R.string.search_kw_fw_strong_auth,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_lock_screen_pin",
            titleRes = R.string.shuffle_lock_screen_keypad,
            keywordsRes = R.string.search_kw_sec_lock_screen_pin,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_lock_screen_slide",
            titleRes = R.string.slide_lock_screen_keypad,
            keywordsRes = R.string.search_kw_sec_lock_screen_slide,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_applock_pin",
            titleRes = R.string.shuffle_app_lock_keypad,
            keywordsRes = R.string.search_kw_sec_applock_pin,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_mifido_passkey",
            titleRes = R.string.unlock_mi_fido_passkeys_third_party,
            keywordsRes = R.string.search_kw_utl_mifido_passkey,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "isl4_flashlight_auto",
            titleRes = R.string.turn_on_flashlight_as_soon,
            keywordsRes = R.string.search_kw_isl4_flashlight_auto,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "screenshot_hide_status_bar",
            titleRes = R.string.screenshot_hide_status_bar,
            keywordsRes = R.string.search_kw_screenshot_hide_status_bar,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_flag_secure",
            titleRes = R.string.allow_screenshots_and_recording_on_protected,
            keywordsRes = R.string.search_kw_fw_flag_secure,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_clip_toast",
            titleRes = R.string.hide_clipboard_paste_notices,
            keywordsRes = R.string.search_kw_fw_clip_toast,
            targetPage = HyperGoSubPage.LOCK_PRIVACY,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_bg_clip_wl",
            titleRes = R.string.packages_allowed_read_clipboard_in_background,
            keywordsRes = R.string.search_kw_fw_bg_clip_wl,
            targetPage = HyperGoSubPage.LOCK_PRIVACY
        ),

        // DISPLAY_SOUND
        SearchableFeature(
            id = "fw_all_rot",
            titleRes = R.string.allow_360_screen_rotation,
            keywordsRes = R.string.search_kw_fw_all_rot,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_rot_suggest",
            titleRes = R.string.rotation_suggestion_button_in_corner,
            keywordsRes = R.string.search_kw_fw_rot_suggest,
            targetPage = HyperGoSubPage.DISPLAY_SOUND
        ),
        SearchableFeature(
            id = "fw_adv_blur",
            titleRes = R.string.force_advanced_materials_everywhere,
            keywordsRes = R.string.search_kw_fw_adv_blur,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_force_dark",
            titleRes = R.string.unlock_forced_dark_mode_allowlist,
            keywordsRes = R.string.search_kw_fw_force_dark,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_never_sleep",
            titleRes = R.string.unlock_never_screen_timeout_option,
            keywordsRes = R.string.search_kw_set_never_sleep,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_app_refresh_rate",
            titleRes = R.string.app_refresh_rate,
            keywordsRes = R.string.search_kw_fw_app_refresh_rate,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_vol_steps",
            titleRes = R.string.custom_media_volume_steps,
            keywordsRes = R.string.search_kw_fw_vol_steps,
            targetPage = HyperGoSubPage.DISPLAY_SOUND
        ),
        SearchableFeature(
            id = "fw_high_vol_warn",
            titleRes = R.string.disable_high_volume_warning,
            keywordsRes = R.string.search_kw_fw_high_vol_warn,
            targetPage = HyperGoSubPage.DISPLAY_SOUND,
            isSwitch = true
        ),

        // BACKGROUND
        SearchableFeature(
            id = "fw_thermal",
            titleRes = R.string.remove_thermal_process_kills_and_frame,
            keywordsRes = R.string.search_kw_fw_thermal,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_bg_kill",
            titleRes = R.string.stop_automatic_background_kills,
            keywordsRes = R.string.search_kw_fw_bg_kill,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_non_thermal_dim",
            titleRes = R.string.stop_non_thermal_screen_dimming,
            keywordsRes = R.string.search_kw_fw_non_thermal_dim,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_nav_charge",
            titleRes = R.string.remove_navigation_charging_limit,
            keywordsRes = R.string.search_kw_fw_nav_charge,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "background_disable_background_wake_up_chain_tracking",
            titleRes = R.string.disable_background_wake_up_chain_tracking,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_low_bat_20",
            titleRes = R.string.hide_20_percent_low_battery_dialog,
            keywordsRes = R.string.search_kw_sec_low_bat_20,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_bat_screen",
            titleRes = R.string.show_screen_usage_and_screen,
            keywordsRes = R.string.search_kw_sec_bat_screen,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),
        SearchableFeature(
            id = "sec_bat_hidden",
            titleRes = R.string.show_hidden_apps_and_system_usage,
            keywordsRes = R.string.search_kw_sec_bat_hidden,
            targetPage = HyperGoSubPage.BACKGROUND,
            isSwitch = true
        ),

        // WIRELESS_DEBUGGING
        SearchableFeature(
            id = "fw_adb_wifi_keep_alive",
            titleRes = R.string.keep_wireless_debugging_alive,
            keywordsRes = R.string.search_kw_fw_adb_wifi_keep_alive,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_adb_wifi_auto_boot",
            titleRes = R.string.start_wireless_debugging_on_boot,
            keywordsRes = R.string.search_kw_fw_adb_wifi_auto_boot,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING,
            isSwitch = true
        ),
        SearchableFeature(
            id = "fw_adb_fixed_port",
            titleRes = R.string.fixed_wireless_debugging_port_root,
            keywordsRes = R.string.search_kw_fw_adb_fixed_port,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),
        SearchableFeature(
            id = "wireless_debugging_custom_fixed_port",
            titleRes = R.string.custom_fixed_port,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),
        SearchableFeature(
            id = "fw_adb_wifi_static_ip",
            titleRes = R.string.static_ip_current_wifi_no_router,
            keywordsRes = R.string.search_kw_fw_adb_wifi_static_ip,
            targetPage = HyperGoSubPage.WIRELESS_DEBUGGING
        ),

        // CALLS_MESSAGES
        SearchableFeature(
            id = "con_voip_all_rec",
            titleRes = R.string.unlock_voip_call_recording_all_apps,
            keywordsRes = R.string.search_kw_con_voip_all_rec,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "tel_hide_crbt",
            titleRes = R.string.hide_video_ringback_tones_crbt,
            keywordsRes = R.string.search_kw_tel_hide_crbt,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "tel_float_answer",
            titleRes = R.string.answer_from_banner_without_going_full,
            keywordsRes = R.string.search_kw_tel_float_answer,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "tel_call_fwd_mmi",
            titleRes = R.string.allow_dialing_call_forwarding_mmi_codes,
            keywordsRes = R.string.search_kw_tel_call_fwd_mmi,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_mms_otp",
            titleRes = R.string.copy_verification_codes_automatically,
            keywordsRes = R.string.search_kw_com_mms_otp,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_mms_fraud_tip",
            titleRes = R.string.hide_overseas_message_and_suspected_fraud,
            keywordsRes = R.string.search_kw_com_mms_fraud_tip,
            targetPage = HyperGoSubPage.CALLS_MESSAGES,
            isSwitch = true
        ),

        // SIM_NFC
        SearchableFeature(
            id = "com_phone_menus",
            titleRes = R.string.unlock_hidden_network_types_and_nr,
            keywordsRes = R.string.search_kw_com_phone_menus,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_phone_vowifi",
            titleRes = R.string.unlock_smart_dual_sim_and_wifi,
            keywordsRes = R.string.search_kw_com_phone_vowifi,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_phone_dual_volte_data",
            titleRes = R.string.switch_data_automatically_during_volte_calls,
            keywordsRes = R.string.search_kw_com_phone_dual_volte_data,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "com_phone_disable_non_data_5g",
            titleRes = R.string.disable_non_data_sim_5g,
            keywordsRes = R.string.search_kw_com_phone_disable_non_data_5g,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_sim2_roam",
            titleRes = R.string.stop_sim_2_roaming_from_triggering,
            keywordsRes = R.string.search_kw_ssn_sim2_roam,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_nfc_screen_off",
            titleRes = R.string.use_nfc_with_screen_off,
            keywordsRes = R.string.search_kw_ssn_nfc_screen_off,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_nfc_mute",
            titleRes = R.string.mute_nfc_tap_sound,
            keywordsRes = R.string.search_kw_ssn_nfc_mute,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_tsm_auto_nfc",
            titleRes = R.string.turn_nfc_on_and_off,
            keywordsRes = R.string.search_kw_ssn_tsm_auto_nfc,
            targetPage = HyperGoSubPage.SIM_NFC,
            isSwitch = true
        ),

        // KEYBOARD
        SearchableFeature(
            id = "utl_ime_bar",
            titleRes = R.string.unlock_full_screen_keyboard_layout_third,
            keywordsRes = R.string.search_kw_utl_ime_bar,
            targetPage = HyperGoSubPage.KEYBOARD,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_phrase_clip",
            titleRes = R.string.remove_phrase_and_clipboard_limits,
            keywordsRes = R.string.search_kw_utl_phrase_clip,
            targetPage = HyperGoSubPage.KEYBOARD,
            isSwitch = true
        ),

        // FILES_BACKUP
        SearchableFeature(
            id = "stg_android_data",
            titleRes = R.string.unlock_access_android_data_and_obb,
            keywordsRes = R.string.search_kw_stg_android_data,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            isSwitch = true
        ),
        SearchableFeature(
            id = "stg_file_single_line",
            titleRes = R.string.single_line_file_names_and_long,
            keywordsRes = R.string.search_kw_stg_file_single_line,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            isSwitch = true
        ),
        SearchableFeature(
            id = "stg_photopicker",
            titleRes = R.string.bypass_system_photo_picker,
            keywordsRes = R.string.search_kw_stg_photopicker,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_backup_huanji",
            titleRes = R.string.remove_app_limits_in_backup,
            keywordsRes = R.string.search_kw_utl_backup_huanji,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            isSwitch = true
        ),
        SearchableFeature(
            id = "utl_cloud_totp",
            titleRes = R.string.complete_xiaomi_cloud_sync_list,
            keywordsRes = R.string.search_kw_utl_cloud_totp,
            targetPage = HyperGoSubPage.FILES_BACKUP,
            isSwitch = true
        ),

        // SHARE_SEARCH
        SearchableFeature(
            id = "ssn_share_xiaoai",
            titleRes = R.string.block_pinned_ask_xiaoai_rear_display,
            keywordsRes = R.string.search_kw_ssn_share_xiaoai,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_share_aosp",
            titleRes = R.string.use_clean_aosp_share_sheet,
            keywordsRes = R.string.search_kw_ssn_share_aosp,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "ssn_share_pin_pkgs",
            titleRes = R.string.packages_pinned_in_share_sheet,
            keywordsRes = R.string.search_kw_ssn_share_pin_pkgs,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "share_search_packages_hidden_from_share_sheet",
            titleRes = R.string.packages_hidden_from_share_sheet,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_text_menu_hidden",
            titleRes = R.string.packages_hidden_from_text_menu,
            keywordsRes = R.string.search_kw_ssn_text_menu_hidden,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_bing_google",
            titleRes = R.string.add_bing_and_google_search,
            keywordsRes = R.string.search_kw_ssn_search_bing_google,
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            isSwitch = true
        ),
        SearchableFeature(
            id = "share_search_custom_search_engine_name",
            titleRes = R.string.custom_search_engine_name,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_custom",
            titleRes = R.string.custom_search_engine_url_template,
            keywordsRes = R.string.search_kw_ssn_search_custom,
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),

        // SYSTEM_SETTINGS
        SearchableFeature(
            id = "set_entry",
            titleRes = R.string.show_hypergo_on_settings_home_page,
            keywordsRes = R.string.search_kw_set_entry,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "system_settings_entry_title",
            titleRes = R.string.entry_title,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS
        ),
        SearchableFeature(
            id = "system_settings_entry_position",
            titleRes = R.string.entry_position,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS
        ),
        SearchableFeature(
            id = "set_wifi_pwd",
            titleRes = R.string.show_saved_wifi_passwords_in_plain,
            keywordsRes = R.string.search_kw_set_wifi_pwd,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_usb_nodialog",
            titleRes = R.string.usb_default_mode_without_dialog,
            keywordsRes = R.string.search_kw_set_usb_nodialog,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "set_google_debug",
            titleRes = R.string.restore_google_services_and_cellular_debug,
            keywordsRes = R.string.search_kw_set_google_debug,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            isSwitch = true
        ),

        // SCOPE_HOT_RELOAD
        SearchableFeature(
            id = "eng_scope_hot",
            titleRes = R.string.allow_hot_reload_regular_app_scopes,
            keywordsRes = R.string.search_kw_eng_scope_hot,
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD
        ),

        // DIAGNOSTICS_LOGS
        SearchableFeature(
            id = "run_debug_log",
            titleRes = R.string.debug_log,
            keywordsRes = R.string.search_kw_run_debug_log,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),

        // ADVANCED_TOOLS
        SearchableFeature(
            id = "eng_diag",
            titleRes = R.string.enable_host_crash_fuse,
            keywordsRes = R.string.search_kw_eng_diag,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "diagnostics_logs_fuse_threshold",
            titleRes = R.string.fuse_threshold,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_dexkit_cache",
            titleRes = R.string.enable_cross_process_dexkit_disk_cache,
            keywordsRes = R.string.search_kw_eng_dexkit_cache,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS,
            isSwitch = true
        ),
        SearchableFeature(
            id = "eng_dexkit_rebuild",
            titleRes = R.string.clear_and_rebuild_dexkit_cache,
            keywordsRes = R.string.search_kw_eng_dexkit_rebuild,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_native_home_probe",
            titleRes = R.string.view_full_launcher_native_probe_log,
            keywordsRes = R.string.search_kw_eng_native_home_probe,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        ),
        SearchableFeature(
            id = "eng_native_home_fuse_clear",
            titleRes = R.string.clear_launcher_native_fuse,
            keywordsRes = R.string.search_kw_eng_native_home_fuse_clear,
            targetPage = HyperGoSubPage.ADVANCED_TOOLS
        )
    ) + iconSwitches() + appRows()

    val allFeatures: List<SearchableFeature> = writtenRows + otherPages() + otherSettings()

    /** The words of all rows, for the language they were made in. */
    @Volatile
    private var words: Pair<LocaleList, List<SearchWords>>? = null

    private fun wordsIn(resources: Resources): List<SearchWords> {
        val locales = resources.configuration.locales
        words?.let { (known, list) -> if (known == locales) return list }
        return wordsIn(textsOf(resources)).also { words = locales to it }
    }

    internal fun wordsIn(texts: SearchTexts): List<SearchWords> = allFeatures.map { it.words(texts) }

    /** Reads all words before the first letter is typed. */
    suspend fun prepare(resources: Resources) {
        withContext(Dispatchers.Default) { wordsIn(resources) }
    }

    fun search(query: String, resources: Resources): List<SearchableFeature> = search(query, wordsIn(resources))

    /**
     * What fits [query], the pages first.
     *
     * @param words those of [allFeatures], in their order
     */
    internal fun search(query: String, words: List<SearchWords>): List<SearchableFeature> {
        val tokens = foldForSearch(query).split(whitespace).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return allFeatures
            .mapIndexedNotNull { i, feature -> feature.rank(tokens, words[i])?.let { feature to it } }
            .sortedWith(compareBy({ (feature, _) -> !feature.isPage }, { (_, rank) -> rank }))
            .map { (feature, _) -> feature }
    }

    /** What of [page] can be pinned. */
    fun onPage(page: HyperGoSubPage): List<SearchableFeature> =
        writtenRows.filter { it.tab == null && !it.isPage && pageOf(it) == page }

    /** The page that has the row of [feature]. The catalog has the settings of all Flyme pages on the first one. */
    fun pageOf(feature: SearchableFeature): HyperGoSubPage = feature
        .takeIf { it.targetPage == HyperGoSubPage.FLYME }
        ?.let { SettingCatalog.find(it.targetPage, it.titleRes, it.titleArgRes, it.sectionRes) }
        ?.let(::flymeDestination)
        ?: feature.targetPage

    fun byId(id: String): SearchableFeature? = writtenRows.firstOrNull { it.id == id }

    /** Every page of the features without a row above. */
    private fun otherPages(): List<SearchableFeature> {
        val written = writtenRows.filter { it.isPage && it.opensPage }.mapTo(HashSet()) { it.targetPage }
        return (HomeCategory.entries.map { it.page } + HomeCategory.settingPages - written).distinct().map { page ->
            SearchableFeature(
                id = PinnedItem.Page(page).key,
                titleRes = page.titleRes,
                targetPage = page,
                keywordsRes = otherNamesOf(page),
                opensPage = true,
                isGenerated = true
            )
        }
    }

    /** What people call a page whose name they may not know. */
    @StringRes
    private fun otherNamesOf(page: HyperGoSubPage): Int? = when (page) {
        HyperGoSubPage.CLOCK -> R.string.search_kw_clock_en
        HyperGoSubPage.WIFI -> R.string.search_kw_wifi_custom
        HyperGoSubPage.HYPERISLAND -> R.string.search_kw_island_wl
        HyperGoSubPage.GESTURE_BAR -> R.string.search_kw_nav_hide_bar
        HyperGoSubPage.ICON_VISIBILITY -> R.string.search_kw_icon_visibility
        else -> null
    }

    /** Every setting without a row above, to be found by its title. */
    private fun otherSettings(): List<SearchableFeature> {
        val written = writtenRows.mapTo(HashSet()) { listOf(it.targetPage, it.titleRes, it.titleArgRes, it.sectionRes) }
        return SettingCatalog.entries.filter { listOf(it.page, it.titleRes, it.titleArgRes, it.groupRes) !in written }.map { entry ->
            SearchableFeature(
                // Another build may number the texts differently, so these rows cannot be pinned.
                id = listOfNotNull(entry.page, entry.titleRes, entry.titleArgRes, entry.groupRes).joinToString(":"),
                titleRes = entry.titleRes,
                titleArgRes = entry.titleArgRes,
                targetPage = entry.page,
                sectionRes = entry.groupRes,
                ownSwitch = entry.switch,
                isGenerated = true,
                placeRes = flymeSection(entry)
            )
        }
    }

    /** All settings of the Flyme pages belong to the first one, which says little about where they are. */
    @StringRes
    private fun flymeSection(entry: SettingEntry): Int? =
        if (entry.page == HyperGoSubPage.FLYME) flymeDestination(entry).titleRes.takeIf { it != entry.page.titleRes } else null

    /** What the app itself offers, on its tabs and the pages behind them. */
    private fun appRows(): List<SearchableFeature> = listOf(
        // Settings
        SearchableFeature(
            id = "app_interface_style",
            titleRes = R.string.interface_style,
            keywordsRes = R.string.search_kw_app_interface_style,
            targetPage = HyperGoSubPage.APPEARANCE,
            sectionRes = R.string.appearance,
            tab = HyperGoTab.SETTINGS,
            opensPage = true
        ),
        SearchableFeature(
            id = "app_light_effect",
            titleRes = R.string.light_effect,
            keywordsRes = R.string.search_kw_app_light_effect,
            targetPage = HyperGoSubPage.APPEARANCE,
            themes = setOf(AppTheme.GLASS, AppTheme.CLASSIC)
        ),
        SearchableFeature(
            id = "app_light_area",
            titleRes = R.string.light_area,
            targetPage = HyperGoSubPage.APPEARANCE,
            themes = setOf(AppTheme.CLASSIC)
        ),
        SearchableFeature(
            id = "app_festive_effect",
            titleRes = R.string.festive_effect,
            targetPage = HyperGoSubPage.APPEARANCE
        ),
        SearchableFeature(
            id = "app_festive_gallery",
            titleRes = R.string.festive_gallery,
            targetPage = HyperGoSubPage.APPEARANCE
        ),
        SearchableFeature(
            id = "app_festive_birthday",
            titleRes = R.string.festive_my_birthday,
            targetPage = HyperGoSubPage.APPEARANCE
        ),
        SearchableFeature(
            id = "app_color_mode",
            titleRes = R.string.color_mode,
            keywordsRes = R.string.search_kw_app_color_mode,
            targetPage = HyperGoSubPage.APPEARANCE,
            sectionRes = R.string.appearance,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_language",
            titleRes = R.string.language,
            keywordsRes = R.string.search_kw_app_language,
            targetPage = HyperGoSubPage.APPEARANCE,
            sectionRes = R.string.appearance,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_predictive_back",
            titleRes = R.string.predictive_back_gesture,
            keywordsRes = R.string.search_kw_app_predictive_back,
            targetPage = HyperGoSubPage.APPEARANCE,
            sectionRes = R.string.appearance,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_enable",
            titleRes = R.string.enable_hypergo,
            keywordsRes = R.string.search_kw_app_enable,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            sectionRes = R.string.module_and_entry_points,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_update_check",
            titleRes = R.string.update_check,
            keywordsRes = R.string.search_kw_app_update_check,
            targetPage = HyperGoSubPage.UPDATER,
            sectionRes = R.string.module_and_entry_points,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_announcements_setting",
            titleRes = R.string.announcements_setting,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            sectionRes = R.string.module_and_entry_points,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_hide_launcher_icon",
            titleRes = R.string.hide_launcher_icon,
            targetPage = HyperGoSubPage.SYSTEM_SETTINGS,
            sectionRes = R.string.module_and_entry_points,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_scopes",
            titleRes = R.string.scope_sync_and_process_hot_reload,
            keywordsRes = R.string.search_kw_eng_scope_hot,
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD,
            sectionRes = R.string.engineering_and_diagnostics,
            tab = HyperGoTab.SETTINGS,
            opensPage = true
        ),
        SearchableFeature(
            id = "app_run_record",
            titleRes = R.string.page_run_record,
            keywordsRes = R.string.search_kw_run_debug_log,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            sectionRes = R.string.engineering_and_diagnostics,
            tab = HyperGoTab.SETTINGS,
            opensPage = true
        ),
        SearchableFeature(
            id = "app_run_export",
            titleRes = R.string.run_export,
            keywordsRes = R.string.search_kw_run_debug_log,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            opensPage = true
        ),
        SearchableFeature(
            id = "app_full_log",
            titleRes = R.string.run_export_log,
            keywordsRes = R.string.search_kw_run_debug_log,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "app_advanced_tools",
            titleRes = R.string.page_advanced_tools,
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "app_full_backup",
            titleRes = R.string.full_backup,
            keywordsRes = R.string.search_kw_app_backup,
            targetPage = HyperGoSubPage.SHARE_SETTINGS,
            sectionRes = R.string.backup_and_reset,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_import_settings",
            titleRes = R.string.page_import_settings,
            keywordsRes = R.string.search_kw_app_backup,
            targetPage = HyperGoSubPage.IMPORT_SETTINGS,
            sectionRes = R.string.backup_and_reset,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_share_settings",
            titleRes = R.string.page_share_settings,
            keywordsRes = R.string.search_kw_app_backup,
            targetPage = HyperGoSubPage.SHARE_SETTINGS,
            sectionRes = R.string.backup_and_reset,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_reset_status_bar",
            titleRes = R.string.reset_status_bar_settings,
            keywordsRes = R.string.search_kw_app_reset,
            targetPage = HyperGoSubPage.SHARE_SETTINGS,
            sectionRes = R.string.backup_and_reset,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_reset_all",
            titleRes = R.string.reset_all_settings,
            keywordsRes = R.string.search_kw_app_reset,
            targetPage = HyperGoSubPage.SHARE_SETTINGS,
            sectionRes = R.string.backup_and_reset,
            tab = HyperGoTab.SETTINGS
        ),
        SearchableFeature(
            id = "app_presets",
            titleRes = R.string.recommended_presets,
            keywordsRes = R.string.search_kw_presets,
            targetPage = HyperGoSubPage.MODIFIED,
            tab = HyperGoTab.FEATURES,
            opensPresets = true
        ),
        SearchableFeature(
            id = "app_changed_settings",
            titleRes = R.string.page_modified_settings,
            targetPage = HyperGoSubPage.MODIFIED,
            tab = HyperGoTab.FEATURES,
            opensPage = true
        ),
        // About
        SearchableFeature(
            id = "app_announcements",
            titleRes = R.string.page_announcements,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT,
            opensPage = true
        ),
        SearchableFeature(
            id = "app_update_search",
            titleRes = R.string.update_search,
            keywordsRes = R.string.search_kw_app_update_check,
            targetPage = HyperGoSubPage.UPDATER,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_github",
            titleRes = R.string.github_repository,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_report_problem",
            titleRes = R.string.report_problem,
            keywordsRes = R.string.search_kw_app_feedback,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_suggest_feature",
            titleRes = R.string.suggest_feature,
            keywordsRes = R.string.search_kw_app_feedback,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_qq_group",
            titleRes = R.string.qq_group,
            keywordsRes = R.string.search_kw_app_feedback,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_support",
            titleRes = R.string.support_hypergo,
            targetPage = HyperGoSubPage.ANNOUNCEMENTS,
            tab = HyperGoTab.ABOUT
        ),
        SearchableFeature(
            id = "app_framework_status",
            titleRes = R.string.framework_status,
            keywordsRes = R.string.search_kw_app_framework,
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD,
            tab = HyperGoTab.ABOUT
        )
    )

    /** The switches that show or hide each icon in the status bar and in Control Center. */
    private fun iconSwitches(): List<SearchableFeature> =
        StatusBarCatalog.allIconSlots.map { icon ->
            SearchableFeature(
                id = "icon_status_bar_${icon.slot}",
                titleRes = icon.labelRes,
                targetPage = HyperGoSubPage.ICON_VISIBILITY,
                sectionRes = R.string.icon_place_status_bar,
                ownSwitch = statusBarSwitch(
                    isOn = { icon.slot !in it.hiddenStatusBarSlots },
                    turn = { c, shown ->
                        c.copy(hiddenStatusBarSlots = if (shown) c.hiddenStatusBarSlots - icon.slot else c.hiddenStatusBarSlots + icon.slot)
                    }
                )
            )
        } + StatusBarCatalog.allIconSlots.map { icon ->
            SearchableFeature(
                id = "icon_control_center_${icon.slot}",
                titleRes = icon.labelRes,
                targetPage = HyperGoSubPage.ICON_VISIBILITY,
                sectionRes = R.string.icon_place_control_center,
                ownSwitch = statusBarSwitch(
                    isOn = { icon.slot !in it.hiddenControlCenterSlots },
                    turn = { c, shown ->
                        c.copy(hiddenControlCenterSlots = if (shown) c.hiddenControlCenterSlots - icon.slot else c.hiddenControlCenterSlots + icon.slot)
                    }
                )
            )
        }
}
