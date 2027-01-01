package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.data.RunningConfig
import com.eggfine.hypergo.hook.core.AppIconNames
import com.eggfine.hypergo.hook.core.AppRefreshRates
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.MediaProgress
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.NetworkSpeedStyle
import com.eggfine.hypergo.hook.core.OneHandedConfig
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.isShownOn
import com.eggfine.hypergo.ui.screens.modules.labelRes
import com.eggfine.hypergo.ui.shownPage
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Changed settings that wait for the same restart. */
data class PendingChanges(val scope: RestartScope, val entries: List<SettingEntry>)

/**
 * Every setting that has a row on a feature page.
 *
 * The pending restarts, the counts on the home page, the list of changed settings, "restore
 * defaults" on a page and the hints for hidden search results are all derived from this list, so
 * a new row on a page needs an entry here.
 */
object SettingCatalog {

    val entries: List<SettingEntry> = buildList {
        statusBarEntries()
        islandAndHomeEntries()
        aiAndDeviceEntries()
        appEntries()
        privacyEntries()
        systemEntries()
        engineeringEntries()
    }

    private val byPage: Map<HyperGoSubPage, List<SettingEntry>> =
        HyperGoSubPage.entries.associateWith { page -> entries.filter { it.isOnPage(page) } }

    fun onPage(page: HyperGoSubPage): List<SettingEntry> = byPage.getValue(page)

    private val byFlymePage = onPage(HyperGoSubPage.FLYME).filter { it.page != it.shownPage }.groupBy { it.shownPage }

    /** As [onPage], and for a page inside of Flyme those that the catalog keeps with the rest of Flyme. */
    fun shownOn(page: HyperGoSubPage): List<SettingEntry> = onPage(page) + byFlymePage[page].orEmpty()

    fun find(page: HyperGoSubPage, title: String, @StringRes group: Int?, resources: Resources): SettingEntry? =
        onPage(page).firstOrNull { it.groupRes == group && it.title(resources) == title }

    /** The same without the words, for a row that names its texts. Without a [group] it is the first of several. */
    fun find(page: HyperGoSubPage, @StringRes title: Int, @StringRes titleArg: Int?, @StringRes group: Int?): SettingEntry? {
        val named = onPage(page).filter { it.titleRes == title && it.titleArgRes == titleArg }
        return named.firstOrNull { it.groupRes == group } ?: if (group == null) named.firstOrNull() else null
    }

    /** Of several with that title the one that was changed, so that a row which says so leads there. */
    fun findChanged(page: HyperGoSubPage, @StringRes title: Int, config: ConfigSnapshot): SettingEntry? {
        val first = find(page, title, null, null)
        if (first?.groupRes == null) return first
        return onPage(page).firstOrNull { it.titleRes == title && it.titleArgRes == null && it.isModified(config) } ?: first
    }

    fun modified(config: ConfigSnapshot): List<SettingEntry> = entries.filter { it.isModified(config) }

    fun activeCounts(config: ConfigSnapshot): Map<HyperGoSubPage, Int> =
        byPage.mapValues { (page, items) ->
            if (page.flymeDetail) shownOn(page).count { it.isActiveOn(if (it.isOnPage(page)) page else HyperGoSubPage.FLYME, config) }
            else items.count { it.isActiveOn(page, config) }
        }

    /** The pages with a setting in use that works in the app [packageName], or in the "system". */
    fun pagesInUseIn(packageName: String, config: ConfigSnapshot): Set<HyperGoSubPage> =
        byPage.filter { (page, items) -> items.any { packageName in it.hosts && it.isActiveOn(page, config) } }.keys

    private val SettingEntry.hosts: Set<String>
        get() = when (val scope = if (isStatusBar) RestartScope.SYSTEM_UI else scope) {
            null -> emptySet()
            RestartScope.PHONE -> scope.reportedBy
            else -> scope.allPackages
        }

    // These values are edited inside other controls. Give them their own selections for
    // sharing/restoring, without inflating the active counts on the feature pages.
    internal val extraEntries = buildList<SettingEntry> {
        statusBar(HyperGoSubPage.STACKED_SIGNAL) {
            entry(R.string.type_font, { stackedSignalCondensedFont }, { copy(stackedSignalCondensedFont = it) }) {
                if (it == 1) "SF Pro" else "MiSans"
            }
        }
        statusBar(HyperGoSubPage.ICON_ARRANGEMENT) {
            entry(R.string.import_excluded_icons, { leftContainerBlockSlots }, { copy(leftContainerBlockSlots = it) }, personal = NOTHING_PERSONAL) { slots ->
                slots.sorted().joinToString(getString(R.string.list_separator)).ifEmpty { getString(R.string.no_icon_excluded) }
            }
        }
        system(HyperGoSubPage.MY_DEVICE, null, { myDevice }, { copy(myDevice = it) }) {
            entry(R.string.my_device_color_start, { titleColorStart }, { copy(titleColorStart = it) }) { rgb(it) }
            entry(R.string.my_device_color_end, { titleColorEnd }, { copy(titleColorEnd = it) }) { rgb(it) }
            entry(R.string.device_scene_kind, { scene }, { copy(scene = it) }) { getString(it.labelRes) }
            entry(R.string.light_tab_shape, { sceneShape }, { copy(sceneShape = it) }, group = R.string.device_scene, personal = NOTHING_PERSONAL) {
                listOf(it.bend, it.slope, it.height, it.gap, it.folds, it.foldDepth).joinToString(" / ")
            }
            entry(
                R.string.segment_background_color, { backgroundColors to backgroundNightColors },
                { copy(backgroundColors = it.first, backgroundNightColors = it.second) }, personal = NOTHING_PERSONAL
            ) { (colors, night) -> listOfNotNull(colors, night).joinToString(" / ") { it.joinToString(" ", transform = ::rgb) } }
        }
    }

    internal val shareEntries = entries + extraEntries

    // Saved templates belong to the owner. Never share them or reset them with the page.
    internal val savedLooksEntry = buildList<SettingEntry> {
        system(HyperGoSubPage.MY_DEVICE, null, { myDevice }, { copy(myDevice = it) }) {
            entry(R.string.device_my_looks, { savedLooks }, { copy(savedLooks = it) }, personal = { it.size }) { looks ->
                looks.joinToString(getString(R.string.list_separator)) { it.name }.ifEmpty {
                    getString(R.string.device_card_none_chosen)
                }
            }
        }
    }.single()
    internal val backupEntries = buildList<SettingEntry> {
        addAll(shareEntries)
        add(savedLooksEntry)
        system(HyperGoSubPage.ADVANCED_TOOLS, null, { engineering }, { copy(engineering = it) }) {
            switch(R.string.hide_launcher_icon, { hideLauncherIcon }, { copy(hideLauncherIcon = it) })
        }
    }

    /** Not for the page of ringtones: it is about the chosen ones, which are no settings and would stay. */
    fun canReset(page: HyperGoSubPage): Boolean = page != HyperGoSubPage.FLYME_RINGS && shownOn(page).isNotEmpty()

    fun resetPage(page: HyperGoSubPage, config: ConfigSnapshot): ConfigSnapshot =
        shareEntries.filter { it.isShownOn(page, config) }.fold(config) { acc, entry -> entry.restoredToDefault(acc) }

    /** Everything at its default, but what the user has made or imported stays: the templates, and which fonts and pictures there are. */
    fun resetAll(config: ConfigSnapshot): ConfigSnapshot = ConfigSnapshot(
        StatusBarConfig(fileRevision = config.statusBar.fileRevision),
        SystemModulesConfig(myDevice = config.system.myDevice.run { MyDeviceConfig(imageRevision = imageRevision, savedLooks = savedLooks) })
    )

    /**
     * Settings in [current] that the running apps have not picked up yet.
     *
     * @param running the values the host processes were started with
     * @param systemUiHooked whether System UI was started while HyperGO was switched on; its status
     *   bar hooks follow every change live once they are installed
     * @param added apps without HyperGO in them, so that nothing set for them works before they are restarted
     */
    fun pending(
        running: SystemModulesConfig,
        systemUiHooked: Boolean,
        current: ConfigSnapshot,
        added: Set<String> = emptySet()
    ): List<PendingChanges> {
        val before = ConfigSnapshot(StatusBarConfig(), running)
        val grouped = LinkedHashMap<RestartScope, MutableList<SettingEntry>>()
        for (entry in entries) {
            val scope = when {
                entry.isStatusBar -> if (!systemUiHooked && entry.isModified(current)) RestartScope.SYSTEM_UI else null
                entry.scope != null && entry.differs(before, current) -> entry.scope
                else -> null
            }
            val addedApps = if (added.isNotEmpty() && entry.isInUse(current)) entry.appsFor(current) intersect added else emptySet()
            for (each in setOfNotNull(scope) + addedApps.mapNotNull { entry.restartOf(it) }) grouped.getOrPut(each) { mutableListOf() } += entry
        }
        return grouped.entries.sortedBy { it.key.ordinal }.map { PendingChanges(it.key, it.value) }
    }

    /** What to restart for the setting to reach [app]; its own scope is for a change, which may be read elsewhere. */
    private fun SettingEntry.restartOf(app: String): RestartScope? =
        scope?.takeIf { app in it.allPackages || app in it.reportedBy } ?: RestartScope.of(app)

    /**
     * The scopes that wait in [running] for a change, and whose apps have all started since or do not run.
     * [RunningConfig.addedApps] are not held against them: until HyperGO is in those, they look like apps that do not run.
     */
    fun restartedSince(
        running: RunningConfig, current: ConfigSnapshot, reports: HookReports, changedAt: (RestartScope) -> Long?
    ): Set<RestartScope> =
        pending(running.system, running.systemUiHooked, current).map { it.scope }.filterTo(HashSet()) { scope ->
            val time = changedAt(scope)
            time != null && scope.reportedBy.isNotEmpty() && reports.startedAfter(scope.reportedBy, time)
        }

    /** Whose settings differ between [before] and [after]. */
    fun changedScopes(before: SystemModulesConfig, after: SystemModulesConfig): Set<RestartScope> {
        val old = ConfigSnapshot(system = before)
        val new = ConfigSnapshot(system = after)
        return entries.filter { it.scope != null && it.differs(old, new) }.mapNotNullTo(HashSet()) { it.scope }
    }

    /** [running] after the hosts of [scopes] were restarted with [current]. */
    fun afterRestart(
        running: SystemModulesConfig,
        current: SystemModulesConfig,
        scopes: Set<RestartScope>
    ): SystemModulesConfig {
        val from = ConfigSnapshot(system = current)
        return entries.filter { it.scope in scopes }
            .fold(ConfigSnapshot(system = running)) { acc, entry -> entry.copyInto(acc, from) }
            .system
    }
}

/** Settings that the status bar hooks in System UI follow while it is running. */
private fun MutableList<SettingEntry>.statusBar(
    page: HyperGoSubPage,
    block: SettingSection<StatusBarConfig>.() -> Unit
) = SettingSection(
    page = page,
    scope = null,
    isStatusBar = true,
    read = { it.statusBar },
    write = { snapshot, value -> snapshot.copy(statusBar = value) },
    out = this
).block()

private fun <C> MutableList<SettingEntry>.system(
    page: HyperGoSubPage,
    scope: RestartScope?,
    read: SystemModulesConfig.() -> C,
    write: SystemModulesConfig.(C) -> SystemModulesConfig,
    @StringRes group: Int? = null,
    block: SettingSection<C>.() -> Unit
) = SettingSection(
    page = page,
    scope = scope,
    group = group,
    read = { it.system.read() },
    write = { snapshot, value -> snapshot.copy(system = snapshot.system.write(value)) },
    out = this
).block()

private fun MutableList<SettingEntry>.connectAudio(
    page: HyperGoSubPage,
    scope: RestartScope,
    block: SettingSection<ConnectAndAudioConfig>.() -> Unit
) = system(page, scope, { connectAudio }, { copy(connectAudio = it) }, block = block)

/** The tiles of apps, which name the app, in a layout of the control centre. HyperOS has one of its own among them. */
private val APP_TILES: PersonalCount<String> = { Regex("""custom\((?!com\.milink\.service/)""").findAll(it).count() }

// Value labels, matching what the sliders on the pages show.

private fun rgb(color: Int) = "#%06X".format(Locale.ROOT, color and 0xFFFFFF)

private fun percent(value: Float): String = "${(value * 100f).roundToInt()}%"

/** At most two decimals, and none that are zero. */
private fun short(value: Float): String = BigDecimal("%.2f".format(Locale.ROOT, value)).let { if (it.signum() == 0) "0" else it.stripTrailingZeros().toPlainString() }

private fun times(value: Float): String = "${short(value)}x"

private fun Resources.spOrDefault(value: Float, min: Float): String =
    if (value < min) getString(R.string.system_default) else "${short(half(value))} sp"

private fun Resources.marginChange(value: Float): String {
    val amount = abs(value).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return when {
        value > 0f -> getString(R.string.inward_dp, amount)
        value < 0f -> getString(R.string.outward_dp, amount)
        else -> "0 dp"
    }
}

private fun halfDp(value: Float): String = "${short(half(value))} dp"

private fun Resources.dpOrDefault(value: Int): String =
    if (value < 0) getString(R.string.system_default) else "$value dp"

private fun Resources.weightOrDefault(value: Int): String =
    if (value < 100) getString(R.string.system_default) else "$value"

private fun Set<String>.with(item: String, included: Boolean): Set<String> = if (included) this + item else this - item

private fun MutableList<SettingEntry>.statusBarEntries() {
    statusBar(HyperGoSubPage.LAYOUT) {
        entry(R.string.row_size, { rowScale }, { copy(rowScale = it) }) { percent(it) }
        entry(R.string.row_vertical_position, { rowOffsetYDp }, { copy(rowOffsetYDp = it) }) {
            val amount = abs(it).let { dp -> if (dp % 1f == 0f) dp.toInt().toString() else dp.toString() }
            when {
                it > 0f -> getString(R.string.down_dp, amount)
                it < 0f -> getString(R.string.up_dp, amount)
                else -> "0 dp"
            }
        }
        entry(R.string.row_left_margin, { rowLeftMarginDp }, { copy(rowLeftMarginDp = it) }) { marginChange(it) }
        entry(R.string.row_right_margin, { rowRightMarginDp }, { copy(rowRightMarginDp = it) }) { marginChange(it) }
        entry(
            R.string.maximum_notification_icons, { notifMaxIcons }, { copy(notifMaxIcons = it) },
            inContext = { if (it.notifMaxIcons == 0) unsetNotificationIcons(it) else null }
        ) {
            if (it == 0) getString(R.string.system_default) else getString(R.string.value_count, it.toString())
        }
        switch(R.string.notif_two_lines, { notifTwoLines }, { copy(notifTwoLines = it) })
        within(R.string.notif_two_lines, { notifTwoLines }) {
            entry(R.string.notif_icon_size, { notifIconScale }, { copy(notifIconScale = it) }) { percent(it) }
        }
        // The third choice is a setting of the Flyme pages.
        entry(R.string.notif_icon_look, { notifPlainIcons }, { copy(notifPlainIcons = it) }) {
            getString(if (it) R.string.notif_icon_look_plain else R.string.notif_icon_look_original)
        }
        choice(
            R.string.adaptive_light_dark_sampling, { regionSamplingMode }, { copy(regionSamplingMode = it) },
            R.string.system_default, R.string.force_on, R.string.force_off
        )
    }

    statusBar(HyperGoSubPage.DUAL_ROW) {
        switch(R.string.dual_row_status_bar, { dualRowEnabled }, { copy(dualRowEnabled = it) })
        within(R.string.dual_row_status_bar, { dualRowEnabled }) {
            entry(R.string.dual_row_content, { dualRowLayoutCode }, { copy(dualRowLayoutCode = it) }, personal = NOTHING_PERSONAL) { getString(R.string.custom) }
            entry(R.string.dual_row_top_size, { dualRowTopScale }, { copy(dualRowTopScale = it) }) { percent(it) }
            entry(R.string.dual_row_bottom_size, { dualRowBottomScale }, { copy(dualRowBottomScale = it) }) { percent(it) }
            entry(R.string.dual_row_distance, { dualRowDistanceDp }, { copy(dualRowDistanceDp = it) }) { halfDp(it) }
            entry(R.string.dual_row_item_gap, { dualRowItemGapDp }, { copy(dualRowItemGapDp = it) }) { halfDp(it) }
            entry(R.string.dual_row_bottom_inset, { dualRowBottomInsetDp }, { copy(dualRowBottomInsetDp = it) }) { halfDp(it) }
        }
    }

    statusBar(HyperGoSubPage.FUSED_ICON) {
        switch(R.string.fused_icon, { fusedIconEnabled }, { copy(fusedIconEnabled = it) })
        within(R.string.fused_icon, { fusedIconEnabled }) {
            entry(R.string.fused_look, { fusedIconCode }, { copy(fusedIconCode = it) }, personal = NOTHING_PERSONAL) { getString(R.string.custom) }
            switch(R.string.fused_hide_originals, { fusedHidesOriginals }, { copy(fusedHidesOriginals = it) })
            switch(R.string.fused_two_rows, { fusedInTwoRows }, { copy(fusedInTwoRows = it) })
        }
    }

    statusBar(HyperGoSubPage.ICON_ARRANGEMENT) {
        switch(R.string.enable_custom_icon_order, { iconCustomOrderEnabled }, { copy(iconCustomOrderEnabled = it) })
        within(R.string.enable_custom_icon_order, { iconCustomOrderEnabled }) {
            switch(R.string.move_invisible_icons_forward_automatically, { iconAutoMoveInvisible }, { copy(iconAutoMoveInvisible = it) })
            entry(R.string.adjust_icon_order, { iconCustomOrder }, { copy(iconCustomOrder = it) }, personal = NOTHING_PERSONAL) { getString(R.string.custom) }
        }
        switch(R.string.enable_left_side_status_icon_area, { leftContainerEnabled }, { copy(leftContainerEnabled = it) })
        within(R.string.enable_left_side_status_icon_area, { leftContainerEnabled }) {
            switch(R.string.only_when_unlocked, { leftContainerUnlockedOnly }, { copy(leftContainerUnlockedOnly = it) })
            for ((slot, labelRes) in StatusBarCatalog.leftContainerSlotLabels) {
                switch(
                    labelRes,
                    { slot in leftContainerSlots },
                    { moved -> copy(leftContainerSlots = leftContainerSlots.with(slot, moved)) },
                    group = R.string.move_icons_left
                )
            }
        }
        switch(R.string.merge_into_one_slot, { compoundIconEnabled }, { copy(compoundIconEnabled = it) })
        within(R.string.merge_into_one_slot, { compoundIconEnabled }) {
            entry(R.string.combined_icon_priority, { compoundIconPriority }, { copy(compoundIconPriority = it) }, personal = NOTHING_PERSONAL) {
                getString(R.string.custom)
            }
        }
    }

    statusBar(HyperGoSubPage.ICON_VISIBILITY) {
        switch(R.string.ignore_system_icon_hiding, { ignoreSysIconHide }, { copy(ignoreSysIconHide = it) })
        entry(R.string.show_alarm_only_before_it_rings, { alarmPreRingHours }, { copy(alarmPreRingHours = it) }) {
            if (it == 0) getString(R.string.state_off_closed) else getString(R.string.value_hours_before, it.toString())
        }
        for (icon in StatusBarCatalog.allIconSlots) {
            entry(
                icon.labelRes,
                { icon.slot in hiddenStatusBarSlots },
                { hidden -> copy(hiddenStatusBarSlots = hiddenStatusBarSlots.with(icon.slot, hidden)) },
                group = R.string.icon_place_status_bar
            ) { hidden -> getString(if (hidden) R.string.state_hidden else R.string.state_shown) }
            entry(
                icon.labelRes,
                { icon.slot in hiddenControlCenterSlots },
                { hidden -> copy(hiddenControlCenterSlots = hiddenControlCenterSlots.with(icon.slot, hidden)) },
                group = R.string.icon_place_control_center
            ) { hidden -> getString(if (hidden) R.string.state_hidden else R.string.state_shown) }
        }
    }

    statusBar(HyperGoSubPage.CLOCK) {
        switch(R.string.center_shade_clock, { centerShadeClock }, { copy(centerShadeClock = it) })
        entry(R.string.shade_clock_size, { centerShadeClockScale }, { copy(centerShadeClockScale = it) }) { percent(it) }
        within(R.string.center_shade_clock, { centerShadeClock }) {
            text(R.string.shade_date_format, NOTHING_PERSONAL, { centerShadeDatePattern }, { copy(centerShadeDatePattern = it) })
        }
        switch(R.string.custom_status_bar_clock, { clockEnabled }, { copy(clockEnabled = it) })
        within(R.string.custom_status_bar_clock, { clockEnabled }) {
            switch(R.string.clock_segments, { clockSegmentsEnabled }, { copy(clockSegmentsEnabled = it) })
            within(R.string.clock_segments, { clockSegmentsEnabled }) {
                entry(R.string.segment_edit_code, { clockSegments }, { copy(clockSegments = it) }, personal = NOTHING_PERSONAL) { getString(R.string.custom) }
            }
            switch(R.string.advanced_mode, { clockGeekMode }, { copy(clockGeekMode = it) })
            within(R.string.advanced_mode, { !clockGeekMode }) {
                switch(R.string.show_seconds, { clockShowSeconds }, { copy(clockShowSeconds = it) })
                switch(R.string.leading_zero_hours, { clockLeadingZero }, { copy(clockLeadingZero = it) })
                switch(R.string.show_am_pm, { clockShowAmPm }, { copy(clockShowAmPm = it) })
            }
            switch(R.string.fixed_width_prevent_jitter, { clockFixedWidth }, { copy(clockFixedWidth = it) })
            switch(R.string.disable_transition_animation, { clockDisableAnim }, { copy(clockDisableAnim = it) })
            switch(R.string.fix_light_dark_color_issues, { clockFixColor }, { copy(clockFixColor = it) })
            switch(R.string.hide_tablet_date_clock, { clockHidePadDate }, { copy(clockHidePadDate = it) })
            within(R.string.advanced_mode, { clockGeekMode }) {
                text(R.string.status_bar_time, NOTHING_PERSONAL, { clockPatternStatusBar }, { copy(clockPatternStatusBar = it) })
                text(R.string.large_notification_shade_clock, NOTHING_PERSONAL, { clockPatternBig }, { copy(clockPatternBig = it) })
                text(R.string.date_format, NOTHING_PERSONAL, { clockPatternDate }, { copy(clockPatternDate = it) })
                text(R.string.landscape_time, NOTHING_PERSONAL, { clockPatternLandscape }, { copy(clockPatternLandscape = it) })
                text(R.string.control_center_date, NOTHING_PERSONAL, { clockPatternCcDate }, { copy(clockPatternCcDate = it) })
            }
            entry(R.string.font_size, { clockCustomSizeSp }, { copy(clockCustomSizeSp = it) }) { spOrDefault(it, 1f) }
            entry(R.string.left_padding, { clockPaddingStartDp }, { copy(clockPaddingStartDp = it) }) { dpOrDefault(it) }
            entry(R.string.right_padding, { clockPaddingEndDp }, { copy(clockPaddingEndDp = it) }) { dpOrDefault(it) }
            choice(
                R.string.two_line_alignment, { clockAlignMode }, { copy(clockAlignMode = it) },
                R.string.align_left, R.string.align_center, R.string.align_right
            )
            entry(R.string.line_spacing, { clockLineSpacing }, { copy(clockLineSpacing = it) }) { times(it) }
        }
    }

    statusBar(HyperGoSubPage.FONT) {
        switch(R.string.enable_variable_font, { fontEnabled }, { copy(fontEnabled = it) })
        within(R.string.enable_variable_font, { fontEnabled }) {
            choice(
                R.string.font_source, { fontMode }, { copy(fontMode = it) },
                R.string.system_default, R.string.system_misansvf, R.string.custom_font_file
            )
            /** [always] is for the texts that get the chosen font without a weight of their own, too. */
            fun weight(title: Int, get: StatusBarConfig.() -> Int, set: StatusBarConfig.(Int) -> StatusBarConfig, always: Boolean = false) =
                entry(
                    title, get, set, group = R.string.setting_group_font_weight,
                    inContext = { if (always && it.get() < 100) unsetFontWeight(it) else null }
                ) { weightOrDefault(it) }
            weight(R.string.status_bar_time, { fontWeightClock }, { copy(fontWeightClock = it) }, always = true)
            weight(R.string.status_bar_date, { fontWeightDate }, { copy(fontWeightDate = it) }, always = true)
            weight(R.string.large_notification_shade_time, { fontWeightBigClock }, { copy(fontWeightBigClock = it) }, always = true)
            weight(R.string.control_center_date, { fontWeightCcDate }, { copy(fontWeightCcDate = it) }, always = true)
            weight(R.string.lock_screen_carrier, { fontWeightCarrier }, { copy(fontWeightCarrier = it) })
            weight(R.string.battery_percentage, { fontWeightBattery }, { copy(fontWeightBattery = it) })
            weight(R.string.network_speed, { fontWeightNetSpeed }, { copy(fontWeightNetSpeed = it) })
        }
    }

    statusBar(HyperGoSubPage.MOBILE) {
        switch(R.string.show_only_data_sim, { mobileOnlyDataSim }, { copy(mobileOnlyDataSim = it) })
        switch(R.string.hide_sim_1, { mobileHideSim1 }, { copy(mobileHideSim1 = it) })
        switch(R.string.hide_sim_2, { mobileHideSim2 }, { copy(mobileHideSim2 = it) })
        switch(R.string.mobile_hide_on_wifi, { mobileHideOnWifi }, { copy(mobileHideOnWifi = it) })
        switch(R.string.mobile_real_signal_level, { mobileRealSignalLevel }, { copy(mobileRealSignalLevel = it) })
        switch(R.string.hide_data_activity_arrows, { mobileHideActivity }, { copy(mobileHideActivity = it) })
        switch(R.string.hide_roaming_icon, { mobileHideRoam }, { copy(mobileHideRoam = it) })
        switch(R.string.hide_small_roaming_badge, { mobileHideSmallRoam }, { copy(mobileHideSmallRoam = it) })
        switch(R.string.block_all_roaming_indicators, { mobileDisableGlobalRoam }, { copy(mobileDisableGlobalRoam = it) })
        switch(R.string.hide_volte, { mobileHideVolte }, { copy(mobileHideVolte = it) })
        switch(R.string.hide_volte_no_service_icon, { mobileHideVolteNoService }, { copy(mobileHideVolteNoService = it) })
        switch(R.string.hide_vowifi, { mobileHideVowifi }, { copy(mobileHideVowifi = it) })
        switch(R.string.hide_hd_call_icon, { mobileHideHd }, { copy(mobileHideHd = it) })
    }

    statusBar(HyperGoSubPage.STACKED_SIGNAL) {
        switch(R.string.enable_stacked_signal_icon, { stackedSignalEnabled }, { copy(stackedSignalEnabled = it) })
        within(R.string.enable_stacked_signal_icon, { stackedSignalEnabled }) {
            entry(R.string.icon_style, { stackedSignalStyle }, { copy(stackedSignalStyle = it) }) {
                getString(SignalIconStyle.fromCode(it).labelRes)
            }
            entry(R.string.scale, { stackedSignalScale }, { copy(stackedSignalScale = it) }) { percent(it) }
            entry(R.string.foreground_opacity, { stackedSignalFgAlpha }, { copy(stackedSignalFgAlpha = it) }) { percent(it) }
            entry(R.string.background_opacity, { stackedSignalBgAlpha }, { copy(stackedSignalBgAlpha = it) }) { percent(it) }
            entry(R.string.no_service_opacity, { stackedSignalErrAlpha }, { copy(stackedSignalErrAlpha = it) }) { percent(it) }
            switch(R.string.small_built_in_network_type, { stackedSignalShowSmallType }, { copy(stackedSignalShowSmallType = it) })
            switch(R.string.large_standalone_network_type, { stackedSignalShowLargeType }, { copy(stackedSignalShowLargeType = it) })
            within(R.string.large_standalone_network_type, { stackedSignalShowLargeType }) {
                entry(R.string.large_text_vertical_offset, { stackedSignalLargeTypeOffsetY }, { copy(stackedSignalLargeTypeOffsetY = it) }) { halfDp(it) }
            }
            switch(R.string.hide_type_when_disconnected, { stackedSignalHideDisconnected }, { copy(stackedSignalHideDisconnected = it) })
        }
    }

    statusBar(HyperGoSubPage.NETWORK_TYPE) {
        choice(
            R.string.standalone_network_type_icon, { mobileStandaloneType }, { copy(mobileStandaloneType = it) },
            R.string.system_default, R.string.force_always_on, R.string.force_always_off
        )
        switch(R.string.move_network_type_right_signal, { mobileSwapTypeSignal }, { copy(mobileSwapTypeSignal = it) })
        switch(R.string.hide_network_type_5g_4g, { mobileHideType }, { copy(mobileHideType = it) })
        // One switch, stored once for each of the two signal icons.
        switch(
            R.string.hide_network_type_on_wifi,
            { mobileHideTypeOnWifi || stackedSignalHideOnWifi },
            { copy(mobileHideTypeOnWifi = it, stackedSignalHideOnWifi = it) }
        )
        switch(R.string.custom_network_type_text, { mobileCustomTypeEnabled }, { copy(mobileCustomTypeEnabled = it) })
        within(R.string.custom_network_type_text, { mobileCustomTypeEnabled }) {
            entry(R.string.edit_15_item_mapping, { mobileCustomTypeNames }, { copy(mobileCustomTypeNames = it) }, personal = NOTHING_PERSONAL) {
                getString(R.string.custom)
            }
        }
        switch(R.string.five_ga_style, { fiveGa.enabled }, { copy(fiveGa = fiveGa.copy(enabled = it)) })
        within(R.string.five_ga_style, { fiveGa.enabled }) {
            entry(R.string.five_ga_size, { fiveGa.size }, { copy(fiveGa = fiveGa.copy(size = it)) }) { "$it%" }
            entry(R.string.five_ga_width, { fiveGa.width }, { copy(fiveGa = fiveGa.copy(width = it)) }) { "$it%" }
            entry(R.string.five_ga_lift, { fiveGa.lift }, { copy(fiveGa = fiveGa.copy(lift = it)) }) { "$it%" }
            entry(R.string.five_ga_spacing, { fiveGa.spacing }, { copy(fiveGa = fiveGa.copy(spacing = it)) }) { "$it%" }
        }
        entry(
            R.string.type_font, { mobileTypeFontMode }, { copy(mobileTypeFontMode = it) },
            inContext = { if (it.mobileTypeFontMode == 0) unsetTypeFont(it) else null }
        ) {
            getString(MobileTypeFontStyle.fromCode(it).labelRes)
        }
        entry(
            R.string.type_font_weight, { typeFontWeight }, { withTypeFontWeight(it) },
            inContext = { if (it.typeFontWeight < 100) unsetTypeWeight(it) else null }
        ) { weightOrDefault(it) }
        entry(R.string.font_width, { mobileTypeWidthScale }, { copy(mobileTypeWidthScale = it) }) { percent(it) }
        entry(R.string.type_font_size, { mobileTypeSizeSp }, { copy(mobileTypeSizeSp = it) }) { spOrDefault(it, 6f) }
        entry(R.string.vertical_offset, { mobileTypeOffsetYDp }, { copy(mobileTypeOffsetYDp = it) }) { halfDp(it) }
    }

    statusBar(HyperGoSubPage.WIFI) {
        entry(R.string.custom_wifi_icon, { wifiCustomIconStyle }, { copy(wifiCustomIconStyle = it) }) {
            getString(WifiIconStyle.fromCode(it).labelRes)
        }
        entry(R.string.icon_scale, { wifiCustomIconScale }, { copy(wifiCustomIconScale = it) }) { percent(it) }
        entry(R.string.left_padding, { wifiPaddingStartDp }, { copy(wifiPaddingStartDp = it) }) { dpOrDefault(it) }
        entry(R.string.right_padding, { wifiPaddingEndDp }, { copy(wifiPaddingEndDp = it) }) { dpOrDefault(it) }
        choice(
            R.string.wifi_standard_badge_5_6_7, { wifiStandardMode }, { copy(wifiStandardMode = it) },
            R.string.system_default, R.string.always_show, R.string.hide, R.string.custom_mapping
        )
        within(R.string.wifi_standard_badge_5_6_7, { wifiStandardMode == 3 }) {
            text(R.string.standard_mapping_table, NOTHING_PERSONAL, { wifiStandardCustomMap }, { copy(wifiStandardCustomMap = it) })
        }
        switch(R.string.hide_wifi_activity_arrows, { wifiHideActivity }, { copy(wifiHideActivity = it) })
        within(R.string.hide_wifi_activity_arrows, { !wifiHideActivity }) {
            switch(R.string.move_activity_arrows_right, { wifiActivityRight }, { copy(wifiActivityRight = it) })
        }
        switch(R.string.hide_icon_without_network, { wifiHideUnavailable }, { copy(wifiHideUnavailable = it) })
        switch(R.string.swap_mobile_network_and_wifi_positions, { wifiSwapMobile }, { copy(wifiSwapMobile = it) })
    }

    statusBar(HyperGoSubPage.BATTERY) {
        entry(R.string.status_bar_battery_style, { batteryStyleStatusBar }, { copy(batteryStyleStatusBar = it) }) {
            getString(BatteryVisualStyle.fromCode(it).labelRes)
        }
        entry(R.string.control_center_battery_style, { batteryStyleControlCenter }, { copy(batteryStyleControlCenter = it) }) {
            getString(BatteryVisualStyle.fromCode(it).labelRes)
        }
        switch(R.string.hide_charging_bolt, { batteryHideChargingIcon }, { copy(batteryHideChargingIcon = it) })
        within(R.string.status_bar_battery_style, { hasBattery { hasIconAndNumber } }) {
            switch(R.string.swap_icon_and_percentage, { batterySwapIconPercent }, { copy(batterySwapIconPercent = it) })
        }
        within(R.string.status_bar_battery_style, { hasBattery { hasNumberOutside } }) {
            choice(
                R.string.percent_sign_percent, { batteryMarkMode }, { copy(batteryMarkMode = it) },
                R.string.system_default, R.string.match_digit_size, R.string.hide
            )
        }
        entry(R.string.battery_icon_size, { batteryIconScale }, { copy(batteryIconScale = it) }) { percent(it) }
        within(R.string.status_bar_battery_style, { hasBattery { hasNumberInside } }) {
            switch(
                R.string.scale_inner_percentage_with_icon,
                { batteryIconScaleWithInsideText }, { copy(batteryIconScaleWithInsideText = it) }
            )
        }
        within(R.string.status_bar_battery_style, { hasBattery { hasNumberOutside } }) {
            entry(R.string.outside_percentage_font_size, { batteryPercentSizeSp }, { copy(batteryPercentSizeSp = it) }) { spOrDefault(it, 1f) }
        }
        within(R.string.status_bar_battery_style, { hasBattery { hasNumberInside } }) {
            entry(R.string.inside_percentage_font_size, { batteryInsideSizeSp }, { copy(batteryInsideSizeSp = it) }) { spOrDefault(it, 1f) }
        }
        within(R.string.status_bar_battery_style, { hasBattery { hasNumberOutside } }) {
            entry(R.string.percent_sign_vertical_offset, { batteryMarkOffsetYDp }, { copy(batteryMarkOffsetYDp = it) }) { halfDp(it) }
        }
        entry(R.string.left_padding, { batteryPaddingStartDp }, { copy(batteryPaddingStartDp = it) }) { dpOrDefault(it) }
        entry(R.string.right_padding, { batteryPaddingEndDp }, { copy(batteryPaddingEndDp = it) }) { dpOrDefault(it) }
    }

    statusBar(HyperGoSubPage.BATTERY_INFO) {
        switch(R.string.show_live_battery_info_in_status, { batteryDetailEnabled }, { copy(batteryDetailEnabled = it) })
        within(R.string.show_live_battery_info_in_status, { batteryDetailEnabled }) {
            switch(R.string.temperature_c, { batteryDetailShowTemp }, { copy(batteryDetailShowTemp = it) })
            within(R.string.temperature_c, { batteryDetailShowTemp }) {
                entry(R.string.temperature_source, { batteryDetailTempSource }, { copy(batteryDetailTempSource = it) }) {
                    getString(BatteryTempSource.fromCode(it).labelRes)
                }
            }
            switch(R.string.current_ma, { batteryDetailShowCurrent }, { copy(batteryDetailShowCurrent = it) })
            switch(R.string.power_w, { batteryDetailShowPower }, { copy(batteryDetailShowPower = it) })
            switch(R.string.only_while_charging, { batteryDetailChargingOnly }, { copy(batteryDetailChargingOnly = it) })
            switch(R.string.two_line_display, { batteryDetailDualRow }, { copy(batteryDetailDualRow = it) })
            entry(R.string.dual_row_position, { batteryDetailPlace }, { withBatteryDetailPlace(it) }) { getString(it.labelRes) }
            within(R.string.dual_row_position, { batteryDetailPlace == BatteryDetailPlace.BEFORE_BATTERY }) {
                entry(R.string.battery_info_before_icon, { batteryDetailBeforeIcon }, { copy(batteryDetailBeforeIcon = it) }, personal = NOTHING_PERSONAL) {
                    getString(StatusBarCatalog.labelOfBatteryDetailIcon(it))
                }
            }
            switch(R.string.reverse_order, { batteryDetailReverse }, { copy(batteryDetailReverse = it) })
            switch(R.string.always_show_current_as_positive, { batteryDetailPositiveCurrent }, { copy(batteryDetailPositiveCurrent = it) })
            switch(R.string.show_temperature_decimals, { batteryDetailDecimalTemp }, { copy(batteryDetailDecimalTemp = it) })
            switch(R.string.hide_units, { batteryDetailHideUnit }, { copy(batteryDetailHideUnit = it) })
            switch(R.string.bold_text, { batteryDetailBold }, { copy(batteryDetailBold = it) })
            switch(R.string.fixed_width, { batteryDetailFixedWidth }, { copy(batteryDetailFixedWidth = it) })
            entry(R.string.refresh_interval, { batteryDetailRefreshSec }, { copy(batteryDetailRefreshSec = it) }) {
                getString(R.string.value_seconds, it.toString())
            }
            entry(R.string.font_size, { batteryDetailTextSizeSp }, { copy(batteryDetailTextSizeSp = it) }) { spOrDefault(it, 1f) }
        }
        choice(
            R.string.current_scale_correction, { batteryDetailCurrentRatio }, { copy(batteryDetailCurrentRatio = it) },
            R.string.auto_detect, R.string.current_scale_raw, R.string.current_scale_microamp
        )
    }

    statusBar(HyperGoSubPage.NET_SPEED) {
        switch(R.string.custom_network_speed, { netSpeedEnabled }, { copy(netSpeedEnabled = it) })
        within(R.string.custom_network_speed, { netSpeedEnabled }) {
            entry(R.string.display_style, { netSpeedStyle }, { copy(netSpeedStyle = it) }) {
                getString(NetworkSpeedStyle.fromCode(it).labelRes)
            }
            choice(
                R.string.unit_format, { netSpeedUnitStyle }, { copy(netSpeedUnitStyle = it) },
                R.string.speed_unit_default, R.string.speed_unit_minimal, R.string.speed_unit_short,
                R.string.speed_unit_full, R.string.hide_units
            )
            within(R.string.display_style, { netSpeedStyle != NetworkSpeedStyle.SINGLE_LINE.code }) {
                within(R.string.unit_format, { netSpeedHasTwoRows }) {
                    choice(
                        R.string.two_line_alignment, { netSpeedAlignMode }, { copy(netSpeedAlignMode = it) },
                        R.string.align_left, R.string.align_center, R.string.align_right
                    )
                }
            }
            entry(R.string.refresh_interval, { netSpeedRefreshSec }, { copy(netSpeedRefreshSec = it) }) {
                getString(R.string.value_seconds, it.toString())
            }
            entry(R.string.font_scale, { netSpeedScale }, { copy(netSpeedScale = it) }) { percent(it) }
            switch(R.string.swap_value_and_direction_icon, { netSpeedSwapIcon }, { copy(netSpeedSwapIcon = it) })
            switch(R.string.hide_at_low_speed, { netSpeedAutoHide }, { copy(netSpeedAutoHide = it) })
            within(R.string.hide_at_low_speed, { netSpeedAutoHide }) {
                entry(R.string.low_speed_threshold, { netSpeedHideThresholdKb }, { copy(netSpeedHideThresholdKb = it) }) { "$it KB/s" }
            }
        }
    }

    statusBar(HyperGoSubPage.TAP_GESTURES) {
        shortcut(KeyTrigger.STATUS_TAP, { gestureSingleTap }, { copy(gestureSingleTap = it) })
        shortcut(KeyTrigger.STATUS_DOUBLE_TAP, { gestureDoubleTap }, { copy(gestureDoubleTap = it) })
    }
}

private fun MutableList<SettingEntry>.islandAndHomeEntries() {
    statusBar(HyperGoSubPage.HYPERISLAND) {
        switch(R.string.keep_hyperisland_always, { islandAlwaysOn }, { copy(islandAlwaysOn = it) })
        within(R.string.keep_hyperisland_always, { islandAlwaysOn }) {
            entry(R.string.always_on_width, { islandAlwaysOnWidthDp }, { copy(islandAlwaysOnWidthDp = it) }) { "$it dp" }
            entry(R.string.always_on_height, { islandAlwaysOnHeightDp }, { copy(islandAlwaysOnHeightDp = it) }) { "$it dp" }
            entry(R.string.top_vertical_adjustment, { islandAlwaysOnTopMarginDp }, { copy(islandAlwaysOnTopMarginDp = it) }) { "$it dp" }
            switch(R.string.island_tap_feedback, { islandTapFeedback }, { copy(islandTapFeedback = it) })
        }
        switch(R.string.unlock_hyperisland_focus_notification_allowlist, { islandUnlockWhitelist }, { copy(islandUnlockWhitelist = it) })
        switch(R.string.hide_status_toasts, { hideStrongToast }, { copy(hideStrongToast = it) })
    }

    system(HyperGoSubPage.HYPERISLAND, RestartScope.SYSTEM_UI, { island4 }, { copy(island4 = it) }) {
        switch(R.string.show_third_party_progress_and_live, { bridgeProgressToIsland }, { copy(bridgeProgressToIsland = it) })
        switch(R.string.unlock_focus_notifications_and_ai_summaries, { unlockAiNotifSummaryAndFocus }, { copy(unlockAiNotifSummaryAndFocus = it) })
        switch(R.string.enhance_hyperisland_switching_and_gestures, { enhanceIslandGestures }, { copy(enhanceIslandGestures = it) })
    }

    statusBar(HyperGoSubPage.HYPERISLAND) {
        switch(R.string.unlock_floating_windows_media_island, { islandUnlockMediaMiniWindow }, { copy(islandUnlockMediaMiniWindow = it) })
    }

    system(HyperGoSubPage.HYPERISLAND, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.hide_screen_sharing_island, { hideScreenShareIsland }, { copy(hideScreenShareIsland = it) })
    }

    // Followed live while SystemUI runs.
    system(HyperGoSubPage.FLYME, null, { gestureNav }, { copy(gestureNav = it) }) {
        val bar = mapOf<HyperGoSubPage, (ConfigSnapshot) -> Boolean>(HyperGoSubPage.GESTURE_BAR to { true })
        switch(R.string.mback_title, { mBackEnabled }, { copy(mBackEnabled = it) }, alsoOn = bar)
        within(R.string.mback_title, { mBackEnabled }) {
            shortcut(KeyTrigger.MBACK_TAP, { mBackTap }, { copy(mBackTap = it) })
            shortcut(KeyTrigger.MBACK_HOLD, { mBackHold }, { copy(mBackHold = it) })
            switch(R.string.mback_haptics, { mBackHaptics }, { copy(mBackHaptics = it) })
            entry(R.string.mback_width, { mBackWidth }, { copy(mBackWidth = it) }) { "$it dp" }
            entry(
                R.string.mback_time, { mBackHoldMs }, { copy(mBackHoldMs = it) },
                inContext = { if (it.mBackHoldMs == 0) unsetMBackTime(it) else null }
            ) { "$it ms" }
        }
    }
    statusBar(HyperGoSubPage.FLYME) {
        switch(R.string.fly_glyphs, { notifGlyphs }, { copy(notifGlyphs = it) })
        within(R.string.fly_glyphs, { notifGlyphs }) {
            switch(R.string.fly_glyphs_own, { notifGlyphOwnFirst }, { copy(notifGlyphOwnFirst = it) })
            text(R.string.fly_glyphs_skip, APP_LIST, { notifGlyphSkip }, { copy(notifGlyphSkip = it) })
        }
    }

    system(HyperGoSubPage.FLYME, RestartScope.SYSTEM_UI, { notifCc }, { copy(notifCc = it) }) {
        switch(R.string.fly_shade_wallpaper, { shadeWallpaper }, { copy(shadeWallpaper = it) })
        within(R.string.fly_shade_wallpaper, { shadeWallpaper }) {
            entry(R.string.fly_shade_way, { shadeWallpaperFade }, { copy(shadeWallpaperFade = it) }) {
                getString(if (it) R.string.fly_shade_fade else R.string.fly_shade_follow)
            }
        }
        switch(R.string.fly_shade_cards, { shadeCards }, { copy(shadeCards = it) })
        switch(R.string.fly_cc_on, { ccFlyme }, { copy(ccFlyme = it) })
        within(R.string.fly_cc_on, { ccFlyme }) {
            switch(R.string.fly_cc_no_labels, { ccFlymeNoLabels }, { copy(ccFlymeNoLabels = it) })
        }
    }

    system(HyperGoSubPage.FLYME, null, { flyme }, { copy(flyme = it) }) {
        switch(R.string.fly_corner, { corners }, { copy(corners = it) })
        within(R.string.fly_corner, { corners }) {
            choice(R.string.fly_side, { cornerSide }, { copy(cornerSide = it) }, R.string.fly_both, R.string.fly_left, R.string.fly_right)
            entry(R.string.fly_corner_size, { cornerSize }, { copy(cornerSize = it) }) { "$it dp" }
            entry(R.string.fly_corner_distance, { cornerDistance }, { copy(cornerDistance = it) }) { "$it dp" }
            text(R.string.fly_apps, APP_LIST, { leftApps }, { copy(leftApps = it) })
            within(R.string.fly_side, { cornerSide != 1 }) {
                text(R.string.fly_right_apps, APP_LIST, { rightApps }, { copy(rightApps = it) })
            }
        }
        switch(R.string.fly_index, { index }, { copy(index = it) })
        within(R.string.fly_index, { index }) {
            entry(R.string.fly_side, { indexSide }, { copy(indexSide = it) }, group = R.string.fly_index) {
                getString(listOf(R.string.fly_both, R.string.fly_left, R.string.fly_right)[it])
            }
            entry(R.string.fly_edge_width, { edgeWidth }, { copy(edgeWidth = it) }) { "$it dp" }
            text(R.string.fly_pin, APP_LIST, { favorites }, { copy(favorites = it) })
            within(R.string.fly_side, { indexSide != 1 }, group = R.string.fly_index) {
                text(R.string.fly_pin_right, APP_LIST, { rightFavorites }, { copy(rightFavorites = it) })
            }
            switch(R.string.fly_hold, { holdForWindow }, { copy(holdForWindow = it) })
        }
        switch(R.string.fly_hover, { hover }, { copy(hover = it) })
        within(R.string.fly_hover, { hover }) {
            entry(R.string.fly_drop, { drop }, { copy(drop = it) }) { "$it%" }
            entry(R.string.fly_hover_time, { duration }, { copy(duration = it) }) { "$it ms" }
            switch(R.string.fly_return, { returnOnTap }, { copy(returnOnTap = it) })
        }
        switch(R.string.fly_light, { light }, { copy(light = it) })
        within(R.string.fly_light, { light }) {
            entry(R.string.fly_scenes, { scenes }, { copy(scenes = it) }, personal = NOTHING_PERSONAL) { it.size.toString() }
            entry(R.string.fly_rules, { rules }, { copy(rules = it) }, personal = { it.size }) { it.size.toString() }
        }
        switch(R.string.fly_window_logic, { windowLogic }, { copy(windowLogic = it) })
        within(R.string.fly_window_logic, { windowLogic }) {
            switch(R.string.fly_outside, { dismissOutside }, { copy(dismissOutside = it) })
            switch(R.string.fly_tools, { windowTools }, { copy(windowTools = it) })
        }
        switch(R.string.fly_window_look, { windowLook }, { copy(windowLook = it) })
        entry(
            R.string.fly_scale, { windowScale }, { copy(windowScale = it) },
            inContext = { if (it.windowScale == 0 && it.windowLook) getString(R.string.fly_window_look) else null }
        ) { if (it == 0) getString(R.string.system_default) else "$it%" }
        entry(R.string.fly_icon, { iconSize }, { copy(iconSize = it) }) { "$it dp" }
        entry(R.string.fly_index_size, { indexIconSize }, { copy(indexIconSize = it) }) { "$it dp" }
        entry(R.string.fly_dim, { dim }, { copy(dim = it) }) { "$it%" }
        entry(R.string.fly_accent, { accent }, { copy(accent = it) }) { rgb(it) }
        within(R.string.fly_dim, { dim > 0 }) {
            entry(R.string.fly_backdrop, { backdrop }, { copy(backdrop = it) }) { rgb(it) }
        }
        entry(R.string.fly_round, { roundness }, { copy(roundness = it) }) { "$it%" }
        entry(R.string.fly_panel_speed, { speed }, { copy(speed = it) }) { "$it%" }
        switch(R.string.mback_haptics, { haptics }, { copy(haptics = it) }, group = R.string.fly_style)
        switch(R.string.fly_rings_others, { ringOthers }, { copy(ringOthers = it) })
    }
    system(HyperGoSubPage.GESTURE_BAR, null, { gestureNav }, { copy(gestureNav = it) }) {
        within(R.string.hide_bottom_gesture_bar, { !hideGestureBar }) {
            switch(R.string.gesture_bar_lift, { gestureBarLift }, { copy(gestureBarLift = it) })
            within(R.string.gesture_bar_lift, { gestureBarLift }) {
                entry(R.string.gesture_bar_lift_distance, { gestureBarLiftDp }, { copy(gestureBarLiftDp = it) }) { "$it dp" }
            }
            switch(R.string.gesture_bar_bounce, { gestureBarBounce }, { copy(gestureBarBounce = it) })
        }
        shortcut(KeyTrigger.BAR_SWIPE_DOWN)
        within(R.string.mback_title, { !mBackEnabled }) {
            for (trigger in listOf(KeyTrigger.BAR_TAP, KeyTrigger.BAR_DOUBLE_TAP, KeyTrigger.BAR_HOLD)) shortcut(trigger)
        }
    }

    // Read by the system each time the key is pressed.
    system(HyperGoSubPage.AI_KEY, null, { gestureNav }, { copy(gestureNav = it) }) {
        for (trigger in listOf(KeyTrigger.AI_PRESS, KeyTrigger.AI_DOUBLE_PRESS, KeyTrigger.AI_HOLD)) shortcut(trigger)
    }

    system(HyperGoSubPage.GESTURE_BAR, RestartScope.LAUNCHER, { gestureNav }, { copy(gestureNav = it) }) {
        switch(R.string.hide_bottom_gesture_bar, { hideGestureBar }, { copy(hideGestureBar = it) })
        switch(R.string.hide_floating_window_gesture_bar, { hideFreeformGestureBar }, { copy(hideFreeformGestureBar = it) })
        entry(
            R.string.custom_navigation_bar_height, { customNavBarHeightDp }, { copy(customNavBarHeightDp = it) },
            inContext = { if (it.customNavBarHeightDp < 8) unsetNavBarHeight(it) else null }
        ) {
            if (it < 8) getString(R.string.system_default) else "$it dp"
        }
        within(R.string.hide_bottom_gesture_bar, { !hideGestureBar }) {
            switch(R.string.custom_gesture_bar_size_and_opacity, { customGestureBarSize }, { copy(customGestureBarSize = it) })
            within(R.string.custom_gesture_bar_size_and_opacity, { customGestureBarSize }) {
                entry(R.string.gesture_bar_width, { gestureBarWidthScale }, { copy(gestureBarWidthScale = it) }) { percent(it) }
                entry(R.string.gesture_bar_thickness, { gestureBarHeightScale }, { copy(gestureBarHeightScale = it) }) { percent(it) }
                entry(R.string.gesture_bar_opacity, { gestureBarAlpha }, { copy(gestureBarAlpha = it) }) { percent(it) }
            }
            switch(R.string.custom_gesture_bar_colors, { customGestureBarColorEnabled }, { copy(customGestureBarColorEnabled = it) })
            within(R.string.custom_gesture_bar_colors, { customGestureBarColorEnabled }) {
                text(R.string.gesture_bar_color_on_dark_backgrounds, NOTHING_PERSONAL, { gestureBarLightColorHex }, { copy(gestureBarLightColorHex = it) })
                text(R.string.gesture_bar_color_on_light_backgrounds, NOTHING_PERSONAL, { gestureBarDarkColorHex }, { copy(gestureBarDarkColorHex = it) })
            }
        }
    }

    // Followed live while SystemUI runs.
    system(HyperGoSubPage.SMALL_SCREEN, null, { oneHanded }, { copy(oneHanded = it) }) {
        switch(R.string.small_screen, { enabled }, { copy(enabled = it) })
        within(R.string.small_screen, { enabled }) {
            choice(
                R.string.small_screen_side, { side }, { copy(side = it) },
                R.string.small_screen_side_follow, R.string.zone_bottom_left, R.string.zone_bottom_right
            )
            entry(R.string.small_screen_size, { scale }, { copy(scale = it) }) { "$it%" }
            entry(R.string.small_screen_margin, { marginDp }, { copy(marginDp = it) }) { "$it dp" }
            // What is behind the screen is the same when Flyme pulls it down.
            val hover = mapOf<HyperGoSubPage, (ConfigSnapshot) -> Boolean>(HyperGoSubPage.FLYME_HOVER to { it.system.flyme.hover })
            entry(R.string.small_screen_background, { background }, { copy(background = it) }, alsoOn = hover) {
                getString(if (it == OneHandedConfig.BACKGROUND_COLOR) R.string.small_screen_plain else R.string.small_screen_wallpaper)
            }
            val hoverColor = mapOf<HyperGoSubPage, (ConfigSnapshot) -> Boolean>(
                HyperGoSubPage.FLYME_HOVER to { it.system.flyme.hover && it.system.oneHanded.background == OneHandedConfig.BACKGROUND_COLOR }
            )
            within(R.string.small_screen_background, { background == OneHandedConfig.BACKGROUND_COLOR }) {
                entry(R.string.small_screen_color, { backgroundColor }, { copy(backgroundColor = it) }, alsoOn = hoverColor) { "#%06X".format(null, it) }
            }
            switch(R.string.small_screen_keep, { keepOnSwitch }, { copy(keepOnSwitch = it) })
        }
    }

    system(HyperGoSubPage.BACK_GESTURE, RestartScope.LAUNCHER, { gestureNav }, { copy(gestureNav = it) }) {
        switch(R.string.disable_edge_back_in_landscape_full, { disableEdgeBackInLandscape }, { copy(disableEdgeBackInLandscape = it) })
        switch(R.string.fix_predictive_back_triggering_too_early, { fixPredictiveBackTravel }, { copy(fixPredictiveBackTravel = it) })
        choice(
            R.string.back_gesture_haptics, { backGestureHapticMode }, { copy(backGestureHapticMode = it) },
            R.string.system_default, R.string.crisp_enhanced_feedback, R.string.no_haptics
        )
        switch(R.string.custom_back_gesture_area, { customBackGestureZone }, { copy(customBackGestureZone = it) })
        within(R.string.custom_back_gesture_area, { customBackGestureZone }) {
            entry(R.string.edge_trigger_width, { backGestureWidthScale }, { copy(backGestureWidthScale = it) }) { percent(it) }
            entry(R.string.inactive_area_at_top, { backGestureTopLimitRatio }, { copy(backGestureTopLimitRatio = it) }) {
                val pct = (it * 100f).roundToInt()
                if (pct == 0) "0%" else getString(R.string.value_top_percent, pct.toString())
            }
        }
    }

    system(HyperGoSubPage.RECENTS, RestartScope.LAUNCHER, { gestureNav }, { copy(gestureNav = it) }) {
        switch(
            R.string.remove_privacy_mask_on_recents_cards,
            { disableTaskSnapshotMask }, { copy(disableTaskSnapshotMask = it) }, scope = RestartScope.PHONE
        )
        text(R.string.hide_recents_cards_selected_apps, APP_LIST, { hiddenRecentsPackages }, { copy(hiddenRecentsPackages = it) })
        switch(R.string.enable_zero_dex_launcher_native_hook, { enableZeroDexNativeHomePatch }, { copy(enableZeroDexNativeHomePatch = it) })
        switch(R.string.hide_clear_all_button_in_recents, { hideRecentsClearButton }, { copy(hideRecentsClearButton = it) })
    }

    system(HyperGoSubPage.RECENTS, RestartScope.APP_VAULT, { subScreen }, { copy(subScreen = it) }) {
        switch(R.string.remove_app_vault_widget_limit, { paUnlockUnlimitedWidgets }, { copy(paUnlockUnlimitedWidgets = it) })
    }

    system(HyperGoSubPage.FLOATING_WINDOWS, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.allow_floating_windows_for_all_apps, { forceFreeform }, { copy(forceFreeform = it) })
        switch(R.string.remove_floating_window_limit, { unlockFreeformLimit }, { copy(unlockFreeformLimit = it) })
        switch(R.string.keep_docked_floating_windows_running, { keepPinnedFreeformActive }, { copy(keepPinnedFreeformActive = it) })
    }

    // The launcher keeps the menu of an icon it has shown before, and looks up the names of apps when it starts.
    system(HyperGoSubPage.HOME_ICONS, RestartScope.LAUNCHER, { shareSearchNfc }, { copy(shareSearchNfc = it) }) {
        switch(R.string.share_app_from_launcher, { shareAppFromLauncher }, { copy(shareAppFromLauncher = it) })
        entry(R.string.rename_app_icons, { appIconNames }, { copy(appIconNames = it) }, personal = { AppIconNames.parse(it).size.coerceAtLeast(1) }) {
            val count = AppIconNames.parse(it).size
            if (count == 0) getString(R.string.no_app_chosen) else getString(R.string.apps_selected, count.toString())
        }
    }

    system(HyperGoSubPage.NOTIF_CONTROL_CENTER, RestartScope.SYSTEM_UI, { notifCc }, { copy(notifCc = it) }) {
        switch(R.string.expand_notifications_automatically, { autoExpandNotifications }, { copy(autoExpandNotifications = it) })
        switch(R.string.dont_fold_unimportant_and_older_notifications, { disableHistoryNotifFold }, { copy(disableHistoryNotifFold = it) })
        switch(R.string.pull_down_notifications_into_floating_window, { allowNotifPullDownFreeform }, { copy(allowNotifPullDownFreeform = it) })
        switch(R.string.remove_notification_count_limits, { unlockNotifMaxCount }, { copy(unlockNotifMaxCount = it) })
        switch(R.string.mute_notifications_while_using_phone, { muteNotifWhenScreenOn }, { copy(muteNotifWhenScreenOn = it) })
        switch(R.string.media_cover, { mediaCover }, { copy(mediaCover = it) })
        entry(R.string.media_progress, { mediaProgress }, { copy(mediaProgress = it) }) {
            getString(
                when (it) {
                    MediaProgress.LINE -> R.string.media_progress_line
                    MediaProgress.WAVE -> R.string.media_progress_wave
                    else -> R.string.system_default
                }
            )
        }
        switch(R.string.media_hide_output, { mediaHideOutput }, { copy(mediaHideOutput = it) })
        switch(R.string.hide_edit_button_in_control_center, { ccHideEditButton }, { copy(ccHideEditButton = it) })
        switch(R.string.hide_carrier_name_in_control_center, { ccHideCarrierLabels }, { copy(ccHideCarrierLabels = it) })
        switch(R.string.hide_control_center_after_tap, { ccHideAfterTap }, { copy(ccHideAfterTap = it) })
        switch(R.string.cc_edit_tile_widths, { ccEditTileWidths }, { copy(ccEditTileWidths = it) })
        entry(R.string.tiles_per_row, { ccCustomTileColumns }, { copy(ccCustomTileColumns = it) }) {
            getString(
                when (it) {
                    3 -> R.string.columns_3
                    4 -> R.string.columns_4
                    5 -> R.string.columns_5
                    6 -> R.string.columns_6
                    else -> R.string.system_default
                }
            )
        }
        switch(R.string.show_brightness_and_volume_percentages, { ccShowBrightnessAndVolumePct }, { copy(ccShowBrightnessAndVolumePct = it) })
        switch(R.string.tap_brightness_icon_for_auto, { ccBrightnessIconAuto }, { copy(ccBrightnessIconAuto = it) })
        switch(R.string.show_5g_toggle_in_mobile_data_detail, { ccShow5gDetailToggle }, { copy(ccShow5gDetailToggle = it) })
    }

    system(HyperGoSubPage.CC_LAYOUT, RestartScope.SYSTEM_UI, { notifCc }, { copy(notifCc = it) }) {
        switch(R.string.cc_layout_on, { ccLayoutOn }, { copy(ccLayoutOn = it) })
        within(R.string.cc_layout_on, { ccLayoutOn }) {
            entry(R.string.cc_layout_preview, { ccLayout }, { copy(ccLayout = it) }, personal = APP_TILES) {
                getString(if (it.isEmpty() || CcLayout.parse(it) == CcLayout.STOCK) R.string.cc_layout_stock else R.string.custom)
            }
            entry(R.string.cc_layout_corner, { ccCorner }, { copy(ccCorner = it) }) { "$it dp" }
            switch(R.string.cc_layout_square, { ccTileSquare }, { copy(ccTileSquare = it) })
            switch(R.string.cc_layout_buttons, { ccTopButtons }, { copy(ccTopButtons = it) })
            switch(R.string.cc_layout_home, { ccHomeDevices }, { copy(ccHomeDevices = it) })
        }
    }

    // Read when the page is opened.
    system(HyperGoSubPage.NOTIF_CONTROL_CENTER, null, { settingsStorage }, { copy(settingsStorage = it) }) {
        switch(R.string.more_notification_category_options, { moreChannelOptions }, { copy(moreChannelOptions = it) })
    }

    system(HyperGoSubPage.NOTIF_CONTROL_CENTER, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.unlock_bubble_notification_allowlist, { unlockBubbleWhitelist }, { copy(unlockBubbleWhitelist = it) })
    }

    system(HyperGoSubPage.NOTIF_CONTROL_CENTER, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.hide_displaying_over_other_apps_notifications, { hideOverlayAlertNotification }, { copy(hideOverlayAlertNotification = it) })
    }

    system(HyperGoSubPage.NOTIF_CONTROL_CENTER, RestartScope.SYSTEM_TOOLS, { utilitiesIme }, { copy(utilitiesIme = it) }) {
        switch(R.string.unlock_barrage_notification_allowlist, { barrageUnlockAllApps }, { copy(barrageUnlockAllApps = it) })
        switch(R.string.make_barrage_notifications_non_clickable, { barrageNonClickable }, { copy(barrageNonClickable = it) })
        entry(R.string.maximum_barrage_text_length, { barrageMaxLength }, { copy(barrageMaxLength = it) }) {
            if (it < 16) getString(R.string.system_default) else getString(R.string.value_chars, it.toString())
        }
    }
}

private fun MutableList<SettingEntry>.aiAndDeviceEntries() {
    system(HyperGoSubPage.HYPER_AI, RestartScope.HYPER_AI, { hyperAi }, { copy(hyperAi = it) }) {
        switch(R.string.remove_xiaoai_screen_recognition_blocklist, { unlockRecognizeBlacklist }, { copy(unlockRecognizeBlacklist = it) })
        switch(R.string.open_ai_writing_and_device_memory, { unlockGlobalAiWritingAndMemory }, { copy(unlockGlobalAiWritingAndMemory = it) })
        switch(R.string.allow_recording_wake_word_offline, { voiceTriggerOfflineEnroll }, { copy(voiceTriggerOfflineEnroll = it) })
        switch(R.string.remove_hyperai_and_beta_watermarks, { removeAllAiWatermarks }, { copy(removeAllAiWatermarks = it) })
        switch(R.string.use_any_browser_ai_search, { openAiLinksInAnyBrowser }, { copy(openAiLinksInAnyBrowser = it) })
        switch(R.string.open_taplus_links_in_any_browser, { portalOpenInAnyBrowser }, { copy(portalOpenInAnyBrowser = it) })
        switch(R.string.redirect_aivs_cache_folder, { redirectAivsFolder }, { copy(redirectAivsFolder = it) })
        text(R.string.super_xiaoai_custom_search_url, OWN_TEXT, { xiaoaiCustomSearchEngineUrl }, { copy(xiaoaiCustomSearchEngineUrl = it) })
    }

    connectAudio(HyperGoSubPage.BLUETOOTH_AUDIO, RestartScope.BLUETOOTH_AUDIO) {
        switch(R.string.unlock_bluetooth_pairing_pop_up_allowlist, { btUnlockIslandPopupWhitelist }, { copy(btUnlockIslandPopupWhitelist = it) })
        switch(R.string.better_airpods_battery_and_announcements, { btEnhanceAirPodsAndHeadset }, { copy(btEnhanceAirPodsAndHeadset = it) })
        switch(R.string.read_out_notifications_from_every_app, { btReadAllNotifications }, { copy(btReadAllNotifications = it) })
        switch(R.string.unlock_auracast_broadcast_audio, { btUnlockAuracast }, { copy(btUnlockAuracast = it) })
        switch(
            R.string.bluetooth_mic_and_cross_device_audio, { voipUnlockBtAndDistAudio }, { copy(voipUnlockBtAndDistAudio = it) },
            alsoOn = mapOf(HyperGoSubPage.CALLS_MESSAGES to { _ -> true })
        )
    }

    connectAudio(HyperGoSubPage.HYPER_CONNECT, RestartScope.CROSS_DEVICE) {
        switch(R.string.unlock_apple_watch_notification_allowlist, { hcUnlockAppleWatchNotifFilter }, { copy(hcUnlockAppleWatchNotifFilter = it) })
        switch(R.string.better_apple_call_relay_and_ai, { hcEnhanceAppleRelayAndAiSummary }, { copy(hcEnhanceAppleRelayAndAiSummary = it) })
        switch(R.string.unlock_screen_handoff_and_pc_clipboard, { hcUnlockMirrorCastAndClipboard }, { copy(hcUnlockMirrorCastAndClipboard = it) })
        switch(R.string.block_lebo_casting_junk_folder, { hcBlockLeboJunkFiles }, { copy(hcBlockLeboJunkFiles = it) })
    }

    connectAudio(HyperGoSubPage.CARWITH, RestartScope.CARWITH) {
        switch(R.string.unlock_in_car_app_allowlist, { carWithUnlockAllApps }, { copy(carWithUnlockAllApps = it) })
        switch(R.string.bypass_car_model_blocklist_and_cloud, { carWithBypassModelAndCloud }, { copy(carWithBypassModelAndCloud = it) })
        switch(R.string.unlock_high_resolution_and_frame_rate, { carWithUnlockResAndFps }, { copy(carWithUnlockResAndFps = it) })
    }

    system(HyperGoSubPage.REAR_DISPLAY, RestartScope.REAR_DISPLAY, { subScreen }, { copy(subScreen = it) }) {
        switch(R.string.unlock_rear_display_app_allowlist, { unlockAllAppsAndPin }, { copy(unlockAllAppsAndPin = it) })
        switch(R.string.unlock_live_rear_dashboard_and_lyrics, { enableLiveBoardAndLyric }, { copy(enableLiveBoardAndLyric = it) })
        entry(R.string.custom_rear_display_timeout_seconds, { customDisplayTimeoutSec }, { copy(customDisplayTimeoutSec = it) }) {
            if (it < 15) getString(R.string.system_default) else getString(R.string.value_seconds, it.toString())
        }
    }
}

private fun MutableList<SettingEntry>.appEntries() {
    system(HyperGoSubPage.INSTALL, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.disable_apk_digest_verification, { corePatchDisableDigestVerify }, { copy(corePatchDisableDigestVerify = it) })
        switch(R.string.allow_downgrade_installs, { corePatchAllowDowngrade }, { copy(corePatchAllowDowngrade = it) })
        switch(R.string.allow_installs_with_different_signature, { corePatchAllowMismatchedSign }, { copy(corePatchAllowMismatchedSign = it) })
        switch(R.string.bypass_permission_and_shared_signature_checks, { corePatchBypassPermissionSign }, { copy(corePatchBypassPermissionSign = it) })
        switch(R.string.remove_low_target_sdk_limit, { corePatchBypassMinSdk }, { copy(corePatchBypassMinSdk = it) })
        switch(R.string.use_native_android_installer, { useNativePackageInstaller }, { copy(useNativePackageInstaller = it) })
        switch(R.string.allow_uninstalling_or_clearing_protected_system, { allowUninstallProtectedApps }, { copy(allowUninstallProtectedApps = it) })
        switch(R.string.bypass_adb_and_shell_install_checks, { bypassShellInstallCheck }, { copy(bypassShellInstallCheck = it) })
    }

    system(HyperGoSubPage.INSTALL, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.skip_usb_install_blocking_and_accessibility, { bypassUsbInstallAndA11yGuard }, { copy(bypassUsbInstallAndA11yGuard = it) })
    }

    system(HyperGoSubPage.PACKAGE_INSTALLER, RestartScope.PACKAGE_INSTALLER, { packageInstaller }, { copy(packageInstaller = it) }) {
        switch(R.string.show_full_app_info_on_install, { showExtendedApkInfo }, { copy(showExtendedApkInfo = it) })
        switch(R.string.turn_off_pure_mode_and_risk, { disableRiskAndSafeMode }, { copy(disableRiskAndSafeMode = it) })
        switch(R.string.remove_frequent_install_limit, { disableInstallCountLimit }, { copy(disableInstallCountLimit = it) })
        switch(R.string.skip_cloud_security_scan, { disableCloudVirusScan }, { copy(disableCloudVirusScan = it) })
        switch(R.string.fast_install_by_faking_offline, { pretendOfflineInstall }, { copy(pretendOfflineInstall = it) })
        switch(R.string.treat_every_install_as_system_app, { treatAllAsSystemApp }, { copy(treatAllAsSystemApp = it) })
        text(R.string.custom_installer_package_name, OWN_TEXT, { spoofInstallerSource }, { copy(spoofInstallerSource = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.APP_STORE, { market }, { copy(market = it) }, R.string.page_app_store) {
        switch(R.string.skip_splash_ads, { skipSplashAd }, { copy(skipSplashAd = it) })
        switch(R.string.clean_up_search_and_recommendation_ads, { blockPageAndSearchAds }, { copy(blockPageAndSearchAds = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.PACKAGE_INSTALLER, { packageInstaller }, { copy(packageInstaller = it) }, R.string.package_installer) {
        switch(R.string.block_ads_and_recommendations_on_install, { disableAdsAndRecommend }, { copy(disableAdsAndRecommend = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.BROWSER, { browser }, { copy(browser = it) }, R.string.xiaomi_browser) {
        switch(R.string.skip_splash_screen_and_block_ads, { skipSplashAndAds }, { copy(skipSplashAndAds = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.THEMES, { themeManager }, { copy(themeManager = it) }, R.string.themes) {
        switch(R.string.skip_splash_screen_and_remove_themes, { skipSplashAndAds }, { copy(skipSplashAndAds = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.SECURITY_APP, { security }, { copy(security = it) }, R.string.app_security) {
        switch(R.string.clean_up_home_page_cards, { cleanSecurityHomeCards }, { copy(cleanSecurityHomeCards = it) })
        switch(R.string.skip_security_splash_screen, { skipSecuritySplash }, { copy(skipSecuritySplash = it) })
        switch(R.string.clean_up_sidebar_game_and_video, { cleanSidebarGameVideoToolbox }, { copy(cleanSidebarGameVideoToolbox = it) })
        switch(R.string.block_network_assistant_ads, { networkAssistantBlockAds }, { copy(networkAssistantBlockAds = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.MESSAGES, { commModem }, { copy(commModem = it) }, R.string.messages_and_contacts) {
        switch(R.string.block_promo_cards_and_bottom_menu, { mmsBlockAdsAndButtons }, { copy(mmsBlockAdsAndButtons = it) })
        switch(R.string.block_carrier_store_ads_in_contacts, { contactsBlockAds }, { copy(contactsBlockAds = it) })
    }

    system(HyperGoSubPage.ADS, RestartScope.SYSTEM_TOOLS, { utilitiesIme }, { copy(utilitiesIme = it) }, R.string.mi_remote) {
        switch(R.string.block_splash_and_feed_ads, { remoteControllerBlockAds }, { copy(remoteControllerBlockAds = it) })
    }

    system(HyperGoSubPage.APP_STORE, RestartScope.APP_STORE, { market }, { copy(market = it) }) {
        switch(R.string.block_update_pop_ups_and_auto, { blockUpdateDialog }, { copy(blockUpdateDialog = it) })
        switch(R.string.hide_app_security_check, { hideAppSecurityCheck }, { copy(hideAppSecurityCheck = it) })
        switch(R.string.stop_background_install_uninstall_monitoring, { blockBgAppMonitor }, { copy(blockBgAppMonitor = it) })
        switch(R.string.block_promotional_icon_changes, { disableCustomizeIcon }, { copy(disableCustomizeIcon = it) })
        switch(R.string.force_bottom_bar_blur, { forceBottomBarBlur }, { copy(forceBottomBarBlur = it) })
        text(R.string.app_store_device_spoofing, OWN_TEXT, { spoofMarketDevice }, { copy(spoofMarketDevice = it) })
        for (tab in SystemModuleCatalog.marketBottomTabs) {
            switch(
                R.string.hide_tab,
                { tab.tag in hiddenTabs },
                { hidden -> copy(hiddenTabs = hiddenTabs.with(tab.tag, hidden)) },
                titleArg = tab.labelRes
            )
        }
    }

    system(HyperGoSubPage.APP_STORE, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.stop_forced_jumps_xiaomi_app_store, { stopForceMiStoreAndDownload }, { copy(stopForceMiStoreAndDownload = it) })
    }

    system(HyperGoSubPage.UPDATER, RestartScope.UPDATER, { updater }, { copy(updater = it) }) {
        switch(R.string.disable_ota_validation_local_packages, { disableOtaValidate }, { copy(disableOtaValidate = it) })
        switch(R.string.allow_older_security_patch, { allowOlderPatch }, { copy(allowOlderPatch = it) })
        switch(R.string.block_new_version_pop_ups, { blockAutoUpdateDialog }, { copy(blockAutoUpdateDialog = it) })
        switch(R.string.block_silent_sota_component_updates, { blockSotaUpdates }, { copy(blockSotaUpdates = it) })
        text(R.string.filter_sota_by_package_name, APP_LIST, { sotaFilterPackages }, { copy(sotaFilterPackages = it) })
        // Another phone needs other values, and the wrong ones can bring it the wrong system update.
        text(R.string.spoof_device_codename_mod_device, OWN_TEXT, { spoofModDevice }, { copy(spoofModDevice = it) })
        text(R.string.spoof_android_version, OWN_TEXT, { spoofAndroidVersion }, { copy(spoofAndroidVersion = it) })
        text(R.string.spoof_hyperos_xms_version, OWN_TEXT, { spoofOsVersion }, { copy(spoofOsVersion = it) })
    }

    system(HyperGoSubPage.BROWSER, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.disable_forced_app_link_domain_verification, { disableDomainVerification }, { copy(disableDomainVerification = it) })
    }

    system(HyperGoSubPage.BROWSER, RestartScope.BROWSER, { browser }, { copy(browser = it) }) {
        switch(R.string.disable_in_app_update_checks, { blockUpdateCheck }, { copy(blockUpdateCheck = it) })
        switch(R.string.hide_simple_home_page_header, { hideSimpleHomeHeader }, { copy(hideSimpleHomeHeader = it) })
        switch(R.string.restore_search_picks_switch, { restoreSearchSelection }, { copy(restoreSearchSelection = it) })
        switch(R.string.sync_client_hints_when_switching_ua, { syncClientHintsUa }, { copy(syncClientHintsUa = it) })
        switch(R.string.fix_back_button_and_disable_url, { fixBackKeyAndDisableBlacklist }, { copy(fixBackKeyAndDisableBlacklist = it) })
        switch(R.string.fix_browser_back_button, { fixBackKey }, { copy(fixBackKey = it) })
        switch(R.string.enable_legacy_debug_and_staging_menu, { enableDebugAndPreRelease }, { copy(enableDebugAndPreRelease = it) })
    }

    system(HyperGoSubPage.BROWSER, RestartScope.DOWNLOADS, { downloads }, { copy(downloads = it) }) {
        switch(R.string.block_xldownload_folder, { blockXlDownloadDir }, { copy(blockXlDownloadDir = it) })
        switch(R.string.hide_xunlei_branding, { hideXunleiBrand }, { copy(hideXunleiBrand = it) })
        switch(R.string.always_show_full_download_link, { showFullDownloadUrl }, { copy(showFullDownloadUrl = it) })
    }

    system(HyperGoSubPage.THEMES, RestartScope.THEMES, { themeManager }, { copy(themeManager = it) }) {
        switch(R.string.remove_free_download_limit_when_signed, { unlockFreeAndGuestLimit }, { copy(unlockFreeAndGuestLimit = it) })
        switch(R.string.restore_local_theme_import_button, { restoreLocalThemeImport }, { copy(restoreLocalThemeImport = it) })
        switch(R.string.unlock_ai_wallpaper_creation, { unlockAiWallpaperEntry }, { copy(unlockAiWallpaperEntry = it) })
        switch(R.string.support_legacy_theme_packages, { bypassOldThemeVersionCheck }, { copy(bypassOldThemeVersionCheck = it) })
    }

    system(HyperGoSubPage.THEMES, RestartScope.WALLPAPER, { themeManager }, { copy(themeManager = it) }) {
        switch(R.string.loop_lock_screen_video_wallpaper, { loopLockVideoWallpaper }, { copy(loopLockVideoWallpaper = it) })
        switch(R.string.loop_home_screen_video_wallpaper, { loopHomeVideoWallpaper }, { copy(loopHomeVideoWallpaper = it) })
    }
}

private fun MutableList<SettingEntry>.privacyEntries() {
    system(HyperGoSubPage.ANTI_FRAUD, RestartScope.SECURITY_SERVICES, { security }, { copy(security = it) }) {
        switch(R.string.block_writes_anti_fraud_database, { blockXsofFraudDb }, { copy(blockXsofFraudDb = it) })
        switch(R.string.disable_screenshot_call_and_screen_recording, { blockXsofSensorMonitor }, { copy(blockXsofSensorMonitor = it) })
        switch(R.string.reject_external_xsof_risk_queries, { denyXsofExternalQuery }, { copy(denyXsofExternalQuery = it) })
        switch(R.string.disable_payment_page_monitoring_and_anti, { blockPayAndAntiFraudMonitor }, { copy(blockPayAndAntiFraudMonitor = it) })
        switch(R.string.block_silent_uploads_apks_and_app, { blockGuardApkUpload }, { copy(blockGuardApkUpload = it) })
        switch(R.string.block_remote_push_commands_and_environment, { blockGuardPushAndRootReport }, { copy(blockGuardPushAndRootReport = it) })
        switch(R.string.disable_joyose_cloud_control_and_scheduled, { blockJoyoseCloudControl }, { copy(blockJoyoseCloudControl = it) })
        switch(R.string.block_mitrustservice_status_reports, { blockMiTrustDeviceStatus }, { copy(blockMiTrustDeviceStatus = it) })
        switch(R.string.block_xiaomi_analytics_and_onetrack_telemetry, { blockMiuiAnalytics }, { copy(blockMiuiAnalytics = it) })
    }

    system(HyperGoSubPage.PERMISSIONS, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.skip_5_s_10_s_high, { skipHighRiskCountdown }, { copy(skipHighRiskCountdown = it) })
        switch(R.string.keep_accessibility_services_on, { keepAccessibilityServices }, { copy(keepAccessibilityServices = it) })
        switch(R.string.block_app_launch_confirmation_dialogs, { removeChainLaunchDialog }, { copy(removeChainLaunchDialog = it) })
    }

    system(HyperGoSubPage.PERMISSIONS, RestartScope.SETTINGS, { settingsStorage }, { copy(settingsStorage = it) }) {
        switch(R.string.unlock_restricted_settings, { quickGrantHighRiskPerms }, { copy(quickGrantHighRiskPerms = it) })
        switch(R.string.jump_straight_high_risk_permission_pages, { directJumpHighRiskPerms }, { copy(directJumpHighRiskPerms = it) })
    }

    system(HyperGoSubPage.PERMISSIONS, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.block_malicious_app_found_notifications, { blockMalwareAppNotification }, { copy(blockMalwareAppNotification = it) })
        switch(R.string.remove_report_button_from_app_info, { removeAppInfoReportButton }, { copy(removeAppInfoReportButton = it) })
        switch(R.string.lock_security_score_at_100, { lockSecurityScore100 }, { copy(lockSecurityScore100 = it) })
        switch(R.string.advanced_app_info_and_tap_launch, { enhanceAppInfoGeekDetails }, { copy(enhanceAppInfoGeekDetails = it) })
        switch(R.string.lift_video_toolbox_temperature_limit, { liftVideoToolboxHeatLimit }, { copy(liftVideoToolboxHeatLimit = it) })
        switch(R.string.network_and_power_control_system_apps, { unlockSystemAppNetworkAndBattery }, { copy(unlockSystemAppNetworkAndBattery = it) })
        switch(R.string.bypass_network_assistant_offline, { networkAssistantBypassOffline }, { copy(networkAssistantBypassOffline = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.disable_72_hour_lock_screen_password, { disableStrongAuthTimeout }, { copy(disableStrongAuthTimeout = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.SYSTEM_UI, { security }, { copy(security = it) }) {
        switch(R.string.shuffle_lock_screen_keypad, { lockScreenShufflePin }, { copy(lockScreenShufflePin = it) })
        switch(R.string.slide_lock_screen_keypad, { lockScreenSlidePin }, { copy(lockScreenSlidePin = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.shuffle_app_lock_keypad, { appLockShufflePin }, { copy(appLockShufflePin = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.SYSTEM_TOOLS, { utilitiesIme }, { copy(utilitiesIme = it) }) {
        switch(R.string.unlock_mi_fido_passkeys_third_party, { miFidoUnlockPasskeys }, { copy(miFidoUnlockPasskeys = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.SYSTEM_UI, { island4 }, { copy(island4 = it) }) {
        switch(R.string.turn_on_flashlight_as_soon, { lockscreenFlashlightAutoOn }, { copy(lockscreenFlashlightAutoOn = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.SCREENSHOT, { utilitiesIme }, { copy(utilitiesIme = it) }) {
        switch(R.string.screenshot_hide_status_bar, { hideStatusBarInScreenshots }, { copy(hideStatusBarInScreenshots = it) })
    }

    system(HyperGoSubPage.LOCK_PRIVACY, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.allow_screenshots_and_recording_on_protected, { disableFlagSecure }, { copy(disableFlagSecure = it) })
        switch(R.string.hide_clipboard_paste_notices, { disableClipboardToast }, { copy(disableClipboardToast = it) })
        text(R.string.packages_allowed_read_clipboard_in_background, APP_LIST, { bgClipboardReadWhitelist }, { copy(bgClipboardReadWhitelist = it) })
    }
}

private fun MutableList<SettingEntry>.systemEntries() {
    system(HyperGoSubPage.DISPLAY_SOUND, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(R.string.allow_360_screen_rotation, { allowAllRotations }, { copy(allowAllRotations = it) })
        choice(
            R.string.rotation_suggestion_button_in_corner, { rotationSuggestionMode }, { copy(rotationSuggestionMode = it) },
            R.string.system_default, R.string.force_on, R.string.force_off
        )
        switch(R.string.force_advanced_materials_everywhere, { forceAdvancedTextureBlur }, { copy(forceAdvancedTextureBlur = it) })
        switch(R.string.unlock_forced_dark_mode_allowlist, { unlockForceDarkWhitelist }, { copy(unlockForceDarkWhitelist = it) })
    }

    system(HyperGoSubPage.DISPLAY_SOUND, RestartScope.SETTINGS, { settingsStorage }, { copy(settingsStorage = it) }) {
        switch(R.string.unlock_never_screen_timeout_option, { unlockNeverSleepOption }, { copy(unlockNeverSleepOption = it) })
    }

    // Followed by the hooks as it changes.
    system(HyperGoSubPage.DISPLAY_SOUND, null, { framework }, { copy(framework = it) }) {
        switch(R.string.app_refresh_rate, { appRefreshRateOn }, { copy(appRefreshRateOn = it) })
        within(R.string.app_refresh_rate, { appRefreshRateOn }) {
            entry(R.string.app_refresh_rate_apps, { appRefreshRates }, { copy(appRefreshRates = it) }, personal = APP_LIST) {
                val count = AppRefreshRates.parse(it).size
                if (count == 0) getString(R.string.no_app_chosen) else getString(R.string.apps_selected, count.toString())
            }
        }
    }

    system(HyperGoSubPage.DISPLAY_SOUND, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        entry(R.string.custom_media_volume_steps, { customMediaVolumeSteps }, { copy(customMediaVolumeSteps = it) }) {
            if (it < 15) getString(R.string.system_default) else getString(R.string.value_steps, it.toString())
        }
        switch(R.string.disable_high_volume_warning, { disableHighVolumeWarning }, { copy(disableHighVolumeWarning = it) })
    }

    system(HyperGoSubPage.BACKGROUND, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        switch(
            R.string.remove_thermal_process_kills_and_frame,
            { disableThermalKillAndLimit }, { copy(disableThermalKillAndLimit = it) }, scope = RestartScope.BATTERY
        )
        switch(R.string.stop_automatic_background_kills, { disableBackgroundAutoKill }, { copy(disableBackgroundAutoKill = it) })
        switch(R.string.stop_non_thermal_screen_dimming, { disableNonThermalDimming }, { copy(disableNonThermalDimming = it) })
        switch(R.string.remove_navigation_charging_limit, { unlockNavChargingCutoff }, { copy(unlockNavChargingCutoff = it) })
        switch(R.string.disable_background_wake_up_chain_tracking, { disableWakePathTrack }, { copy(disableWakePathTrack = it) })
    }

    system(HyperGoSubPage.BACKGROUND, RestartScope.SECURITY_APP, { security }, { copy(security = it) }) {
        switch(R.string.hide_20_percent_low_battery_dialog, { hideLowBattery20Dialog }, { copy(hideLowBattery20Dialog = it) })
        switch(R.string.show_screen_usage_and_screen, { showBatteryScreenUsage }, { copy(showBatteryScreenUsage = it) })
        switch(R.string.show_hidden_apps_and_system_usage, { showBatteryHiddenAndSystem }, { copy(showBatteryHiddenAndSystem = it) })
    }

    system(HyperGoSubPage.WIRELESS_DEBUGGING, RestartScope.PHONE, { framework }, { copy(framework = it) }) {
        // Wireless debugging follows these four values while the phone is running.
        switch(R.string.keep_wireless_debugging_alive, { adbWifiKeepAlive }, { copy(adbWifiKeepAlive = it) }, scope = null)
        switch(R.string.start_wireless_debugging_on_boot, { adbWifiAutoStartOnBoot }, { copy(adbWifiAutoStartOnBoot = it) }, scope = null)
        switch(R.string.fixed_wireless_debugging_port_root, { adbFixedTcpPortEnabled }, { copy(adbFixedTcpPortEnabled = it) }, scope = null)
        entry(R.string.custom_fixed_port, { adbFixedTcpPort }, { copy(adbFixedTcpPort = it) }, scope = null) { it.toString() }
    }

    connectAudio(HyperGoSubPage.CALLS_MESSAGES, RestartScope.CALLS) {
        switch(R.string.unlock_voip_call_recording_all_apps, { voipUnlockAllAppsRecording }, { copy(voipUnlockAllAppsRecording = it) })
    }

    system(HyperGoSubPage.CALLS_MESSAGES, RestartScope.CALLS, { telecom }, { copy(telecom = it) }) {
        switch(R.string.hide_video_ringback_tones_crbt, { hideVideoCrbt }, { copy(hideVideoCrbt = it) })
        switch(R.string.answer_from_banner_without_going_full, { floatingAnswerNoFullScreen }, { copy(floatingAnswerNoFullScreen = it) })
        // The telephony hook is always installed and reads this value on every dial.
        switch(R.string.allow_dialing_call_forwarding_mmi_codes, { allowCallForwardMmi }, { copy(allowCallForwardMmi = it) }, scope = null)
    }

    system(HyperGoSubPage.CALLS_MESSAGES, RestartScope.MESSAGES, { commModem }, { copy(commModem = it) }) {
        switch(R.string.copy_verification_codes_automatically, { mmsAutoCopyOtp }, { copy(mmsAutoCopyOtp = it) })
        switch(R.string.hide_overseas_message_and_suspected_fraud, { mmsDisableFraudTips }, { copy(mmsDisableFraudTips = it) })
    }

    system(HyperGoSubPage.SIM_NFC, RestartScope.PHONE, { commModem }, { copy(commModem = it) }) {
        switch(R.string.unlock_hidden_network_types_and_nr, { phoneUnlockNetworkMenus }, { copy(phoneUnlockNetworkMenus = it) })
        switch(R.string.unlock_smart_dual_sim_and_wifi, { phoneUnlockSmartDualSimAndWlan }, { copy(phoneUnlockSmartDualSimAndWlan = it) })
        switch(R.string.switch_data_automatically_during_volte_calls, { phoneDualSimVolteDataSwitch }, { copy(phoneDualSimVolteDataSwitch = it) })
        // The phone hook stays installed and enforces this live, and Control Center reads it on every tap.
        switch(R.string.disable_non_data_sim_5g, { phoneDisableNonDataSimFiveG }, { copy(phoneDisableNonDataSimFiveG = it) }, scope = null)
    }

    system(HyperGoSubPage.SIM_NFC, RestartScope.NFC_CARDS, { shareSearchNfc }, { copy(shareSearchNfc = it) }) {
        switch(R.string.stop_sim_2_roaming_from_triggering, { blockSim2RoamActivate }, { copy(blockSim2RoamActivate = it) })
        switch(R.string.use_nfc_with_screen_off, { nfcScreenOffDetect }, { copy(nfcScreenOffDetect = it) })
        switch(R.string.mute_nfc_tap_sound, { nfcDisableTapSound }, { copy(nfcDisableTapSound = it) })
        switch(R.string.turn_nfc_on_and_off, { tsmAutoToggleNfc }, { copy(tsmAutoToggleNfc = it) })
    }

    system(HyperGoSubPage.KEYBOARD, RestartScope.SYSTEM_TOOLS, { utilitiesIme }, { copy(utilitiesIme = it) }) {
        switch(
            R.string.unlock_full_screen_keyboard_layout_third,
            { imeUnlockFullScreenBar }, { copy(imeUnlockFullScreenBar = it) }, scope = RestartScope.PHONE
        )
        switch(R.string.remove_phrase_and_clipboard_limits, { phraseUnlockClipboardLimits }, { copy(phraseUnlockClipboardLimits = it) })
    }

    system(HyperGoSubPage.FILES_BACKUP, RestartScope.STORAGE, { settingsStorage }, { copy(settingsStorage = it) }) {
        switch(R.string.unlock_access_android_data_and_obb, { unlockAndroidDataStorage }, { copy(unlockAndroidDataStorage = it) })
        switch(R.string.single_line_file_names_and_long, { fileExplorerSingleLineFolder }, { copy(fileExplorerSingleLineFolder = it) })
        switch(R.string.bypass_system_photo_picker, { bypassPhotoPicker }, { copy(bypassPhotoPicker = it) })
    }

    system(HyperGoSubPage.FILES_BACKUP, RestartScope.SYSTEM_TOOLS, { utilitiesIme }, { copy(utilitiesIme = it) }) {
        switch(R.string.remove_app_limits_in_backup, { backupAndHuanjiUnlockAll }, { copy(backupAndHuanjiUnlockAll = it) })
        switch(R.string.complete_xiaomi_cloud_sync_list, { cloudAndPasswordsUnlockSync }, { copy(cloudAndPasswordsUnlockSync = it) })
    }

    system(HyperGoSubPage.SHARE_SEARCH, RestartScope.SHARE_SEARCH, { shareSearchNfc }, { copy(shareSearchNfc = it) }) {
        switch(R.string.use_clean_aosp_share_sheet, { shareUseAospStyle }, { copy(shareUseAospStyle = it) })
        switch(R.string.block_pinned_ask_xiaoai_rear_display, { shareBlockPinnedXiaoaiAndPin }, { copy(shareBlockPinnedXiaoaiAndPin = it) })
        switch(R.string.hide_mi_share, { shareHideMiShare }, { copy(shareHideMiShare = it) })
        text(R.string.packages_pinned_in_share_sheet, APP_LIST, { sharePinnedPackages }, { copy(sharePinnedPackages = it) })
        text(R.string.packages_hidden_from_share_sheet, APP_LIST, { shareHiddenPackages }, { copy(shareHiddenPackages = it) })
        switch(R.string.add_bing_and_google_search, { searchAddBingAndGoogle }, { copy(searchAddBingAndGoogle = it) })
        text(R.string.custom_search_engine_name, OWN_TEXT, { searchCustomEngineName }, { copy(searchCustomEngineName = it) })
        text(R.string.custom_search_engine_url_template, OWN_TEXT, { searchCustomEngineUrl }, { copy(searchCustomEngineUrl = it) })
    }

    // Read whenever text is selected.
    system(HyperGoSubPage.SHARE_SEARCH, null, { shareSearchNfc }, { copy(shareSearchNfc = it) }) {
        text(R.string.packages_hidden_from_text_menu, APP_LIST, { textMenuHiddenPackages }, { copy(textMenuHiddenPackages = it) })
    }

    // Read whenever the page is opened, so nothing has to be restarted.
    system(HyperGoSubPage.MY_DEVICE, null, { myDevice }, { copy(myDevice = it) }) {
        switch(R.string.my_device_custom, { enabled }, { copy(enabled = it) })
        within(R.string.my_device_custom, { enabled }) {
            choice(
                R.string.my_device_title_kind, { titleMode }, { copy(titleMode = it) },
                R.string.system_default, R.string.my_device_text, R.string.my_device_picture, R.string.my_device_hidden
            )
            within(R.string.my_device_title_kind, { titleMode == MyDeviceConfig.TITLE_TEXT }) {
                text(R.string.my_device_title_text, OWN_TEXT, { titleText }, { copy(titleText = it) })
                entry(R.string.segment_weight, { titleWeight }, { copy(titleWeight = it) }) { "$it" }
                choice(
                    R.string.device_title_effect, { titleEffect }, { copy(titleEffect = it) },
                    R.string.device_effect_blend, R.string.device_effect_gradient, R.string.device_effect_sheen,
                    R.string.device_effect_outline, R.string.device_effect_glass, R.string.device_effect_rise
                )
                switch(R.string.device_title_two_lines, { titleTwoLines }, { copy(titleTwoLines = it) })
            }
            within(R.string.my_device_title_kind, { titleMode == MyDeviceConfig.TITLE_TEXT || titleMode == MyDeviceConfig.TITLE_IMAGE }) {
                entry(R.string.my_device_size, { titleScale }, { copy(titleScale = it) }) { percent(it) }
            }
            choice(
                R.string.device_title_layout, { titleLayout }, { copy(titleLayout = it) },
                R.string.device_layout_center, R.string.device_layout_start, R.string.device_layout_low, R.string.device_layout_badge
            )
            switch(R.string.my_device_version_hide, { hideVersion }, { copy(hideVersion = it) })
            within(R.string.my_device_version_hide, { !hideVersion }) {
                text(R.string.my_device_version_text, OWN_TEXT, { versionText }, { copy(versionText = it) })
            }
            switch(R.string.my_device_update_hide, { hideUpdateButton }, { copy(hideUpdateButton = it) })
            within(R.string.my_device_update_hide, { !hideUpdateButton }) {
                text(R.string.my_device_update_text, OWN_TEXT, { updateButtonText }, { copy(updateButtonText = it) })
            }
            choice(
                R.string.my_device_background_kind, { backgroundMode }, { copy(backgroundMode = it) },
                R.string.system_default, R.string.my_device_moving_colors, R.string.my_device_picture, R.string.device_scene
            )
            within(R.string.my_device_background_kind, { backgroundMode == MyDeviceConfig.BACKGROUND_COLORS || backgroundMode == MyDeviceConfig.BACKGROUND_SCENE }) {
                entry(R.string.light_speed, { backgroundSpeed }, { copy(backgroundSpeed = it) }) { percent(it) }
            }
            within(R.string.my_device_background_kind, { backgroundMode == MyDeviceConfig.BACKGROUND_IMAGE }) {
                entry(R.string.my_device_dim, { backgroundDim }, { copy(backgroundDim = it) }) { "$it%" }
            }
            choice(
                R.string.device_card_style, { cardStyle }, { copy(cardStyle = it) },
                R.string.device_card_solid, R.string.device_effect_glass, R.string.device_effect_outline, R.string.device_card_none
            )
            switch(R.string.device_tiles, { tiles }, { copy(tiles = it) })
            within(R.string.device_card_style, { cardStyle == MyDeviceConfig.CARD_SOLID }) {
                entry(R.string.my_device_card_opacity, { cardOpacity }, { copy(cardOpacity = it) }) { "$it%" }
            }
            entry(R.string.segment_corner, { cardCorner }, { copy(cardCorner = it) }) { "$it dp" }
            switch(R.string.my_device_warranty_hide, { hideWarranty }, { copy(hideWarranty = it) })
            switch(R.string.my_device_specs_hide, { hideSpecs }, { copy(hideSpecs = it) })
            text(R.string.my_device_name, OWN_TEXT, { deviceName }, { copy(deviceName = it) })
            text(R.string.my_device_storage, OWN_TEXT, { storage }, { copy(storage = it) })
            text(R.string.my_device_os_version, OWN_TEXT, { osVersion }, { copy(osVersion = it) })
            within(R.string.my_device_specs_hide, { !hideSpecs }) {
                text(R.string.my_device_specs_name, OWN_TEXT, { specsName }, { copy(specsName = it) })
                text(R.string.my_device_processor, OWN_TEXT, { specsProcessor }, { copy(specsProcessor = it) })
            }
            entry(R.string.my_device_rows, { rows }, { copy(rows = it) }, personal = { it.size }) { "${it.size}" }
        }
    }

    system(HyperGoSubPage.SYSTEM_SETTINGS, RestartScope.SETTINGS, { settingsStorage }, { copy(settingsStorage = it) }) {
        switch(R.string.show_hypergo_on_settings_home_page, { injectSettingsEntry }, { copy(injectSettingsEntry = it) })
        within(R.string.show_hypergo_on_settings_home_page, { injectSettingsEntry }) {
            text(R.string.entry_title, OWN_TEXT, { settingsEntryTitle }, { copy(settingsEntryTitle = it) })
            choice(
                R.string.entry_position, { settingsEntryPosition }, { copy(settingsEntryPosition = it) },
                R.string.top_list_below_my_device, R.string.middle_near_more_settings, R.string.bottom_list
            )
        }
        switch(R.string.show_saved_wifi_passwords_in_plain, { showWifiPlaintextPassword }, { copy(showWifiPlaintextPassword = it) })
        switch(R.string.usb_default_mode_without_dialog, { usbDefaultModeNoDialog }, { copy(usbDefaultModeNoDialog = it) })
        switch(R.string.restore_google_services_and_cellular_debug, { restoreGoogleAndCellularDebugEntry }, { copy(restoreGoogleAndCellularDebugEntry = it) })
    }
}

private fun MutableList<SettingEntry>.engineeringEntries() {
    system(HyperGoSubPage.SCOPE_HOT_RELOAD, null, { engineering }, { copy(engineering = it) }) {
        switch(R.string.allow_hot_reload_regular_app_scopes, { enableHotReload }, { copy(enableHotReload = it) })
    }

    system(HyperGoSubPage.ADVANCED_TOOLS, null, { engineering }, { copy(engineering = it) }) {
        switch(R.string.enable_host_crash_fuse, { safeModeFuseEnabled }, { copy(safeModeFuseEnabled = it) })
        within(R.string.enable_host_crash_fuse, { safeModeFuseEnabled }) {
            entry(R.string.fuse_threshold, { safeModeFuseThreshold }, { copy(safeModeFuseThreshold = it) }) {
                getString(R.string.value_times, it.toString())
            }
        }
        switch(R.string.enable_cross_process_dexkit_disk_cache, { dexKitCacheEnabled }, { copy(dexKitCacheEnabled = it) })
    }
}

private fun SettingSection<GestureNavConfig>.shortcut(trigger: KeyTrigger) =
    // mBack has rows with the same names, on the pages of Flyme.
    shortcut(trigger, { shortcut(trigger) }, { with(trigger, it) }, group = R.string.key_section.takeUnless { trigger.isAiKey })

private fun <C> SettingSection<C>.shortcut(
    trigger: KeyTrigger,
    value: C.() -> KeyShortcut,
    with: C.(KeyShortcut) -> C,
    alsoOn: Map<HyperGoSubPage, (ConfigSnapshot) -> Boolean> = emptyMap(),
    @StringRes group: Int? = null
) = entry(
    trigger.labelRes, value, with, alsoOn = alsoOn, group = group,
    personal = { if (it.app.isEmpty()) 0 else 1 }, needsSystem = trigger::needsSystem
) { shortcut ->
    val action = getString(trigger.labelOf(shortcut.action))
    if (shortcut.action == KeyAction.APP && shortcut.app.isNotEmpty()) "$action ${shortcut.app}" else action
}
