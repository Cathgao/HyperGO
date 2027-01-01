package com.eggfine.hypergo.ui.screens.statusbar

import android.text.format.DateFormat
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppLanguage
import com.eggfine.hypergo.data.TempSourceAvailability
import com.eggfine.hypergo.hook.core.BatteryDetailPlace
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.HardwareTempReader
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SegmentTokens
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.hook.core.shadeDatePattern
import com.eggfine.hypergo.hook.rules.systemui.statusbar.ShadeClockLayout
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.HighlightGroup
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoClockTokenChips
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.WhileVisible
import com.eggfine.hypergo.ui.designsystem.rememberBatteryStyleOptions
import com.eggfine.hypergo.ui.designsystem.rememberSignalStyleOptions
import com.eggfine.hypergo.ui.designsystem.rememberWifiStyleOptions
import com.eggfine.hypergo.ui.preview.FiveGaPreview
import com.eggfine.hypergo.ui.preview.PreviewScene
import com.eggfine.hypergo.ui.screens.LocalOpenSetting
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ClockPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    shadeClockObstacle: ShadeClockLayout.Obstacle? = null,
    onRefreshReports: () -> Unit = {},
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    // Pulling down the shade takes the focus. SystemUI then reports with a delay.
    val isFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(isFocused, config.centerShadeClock) {
        if (!isFocused || !config.centerShadeClock) return@LaunchedEffect
        onRefreshReports()
        delay(REPORT_WAIT_MS)
        onRefreshReports()
    }

    val context = LocalContext.current
    var is24Hour by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }
    LifecycleResumeEffect(Unit) {
        is24Hour = DateFormat.is24HourFormat(context)
        onPauseOrDispose {}
    }

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.custom_status_bar_clock),
                    checked = config.clockEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(clockEnabled = v) } }
                )
                if (config.clockEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.clock_segments),
                        summary = stringResource(R.string.clock_segments_summary),
                        checked = config.clockSegmentsEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(clockSegmentsEnabled = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.advanced_mode),
                        summary = stringResource(R.string.advanced_mode_summary),
                        checked = config.clockGeekMode,
                        onCheckedChange = { v -> onUpdate { it.copy(clockGeekMode = v) } }
                    )
                    if (!config.clockGeekMode) {
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = stringResource(R.string.show_seconds),
                            checked = config.clockShowSeconds,
                            onCheckedChange = { v -> onUpdate { it.copy(clockShowSeconds = v) } }
                        )
                        // With 24 hours there always is a zero, and no AM or PM.
                        if (!is24Hour) {
                            HyperGoDivider()
                            HyperGoSwitchItem(
                                title = stringResource(R.string.leading_zero_hours),
                                checked = config.clockLeadingZero,
                                onCheckedChange = { v -> onUpdate { it.copy(clockLeadingZero = v) } }
                            )
                            HyperGoDivider()
                            HyperGoSwitchItem(
                                title = stringResource(R.string.show_am_pm),
                                checked = config.clockShowAmPm,
                                onCheckedChange = { v -> onUpdate { it.copy(clockShowAmPm = v) } }
                            )
                        }
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.fixed_width_prevent_jitter),
                        checked = config.clockFixedWidth,
                        onCheckedChange = { v -> onUpdate { it.copy(clockFixedWidth = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.disable_transition_animation),
                        checked = config.clockDisableAnim,
                        onCheckedChange = { v -> onUpdate { it.copy(clockDisableAnim = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.fix_light_dark_color_issues),
                        checked = config.clockFixColor,
                        onCheckedChange = { v -> onUpdate { it.copy(clockFixColor = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_tablet_date_clock),
                        checked = config.clockHidePadDate,
                        onCheckedChange = { v -> onUpdate { it.copy(clockHidePadDate = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item(key = "center_shade_clock") {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.center_shade_clock),
                    summary = stringResource(R.string.center_shade_clock_summary),
                    checked = config.centerShadeClock,
                    onCheckedChange = { value -> onUpdate { it.copy(centerShadeClock = value) } }
                )
                if (config.centerShadeClock) {
                    if (shadeClockObstacle != null) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.shade_clock_not_centered),
                            summary = stringResource(shadeClockObstacle.reasonRes)
                        )
                    }
                    ShadeClockPreview(config)
                } else {
                    HyperGoDivider()
                }
                HyperGoSliderItem(
                    title = stringResource(R.string.shade_clock_size),
                    summary = stringResource(R.string.shade_clock_size_summary),
                    value = (config.centerShadeClockScale * 100f).roundToInt().toFloat(),
                    valueRange = 70f..130f,
                    defaultValue = 100f,
                    unitSuffix = "%",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 100) stringResource(R.string.value_default_100_percent) else "${it.roundToInt()}%" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(centerShadeClockScale = v.roundToInt() / 100f) } }
                )
                // Below the slider, which would move under the finger otherwise.
                if (!config.centerShadeClock && config.centerShadeClockScale != 1f) ShadeClockPreview(config)
                if (config.centerShadeClock) {
                    HyperGoDivider()
                    val hint = stringResource(R.string.date_pattern_hint)
                    PatternInputItem(
                        title = stringResource(R.string.shade_date_format),
                        isDate = true,
                        value = config.centerShadeDatePattern,
                        placeholder = config.shadeDatePattern.ifBlank { hint },
                        onValueConfirm = { v -> onUpdate { it.copy(centerShadeDatePattern = v.trim()) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.token_lunar),
                        checked = SegmentTokens.hasLunarDate(config.shadeDatePattern),
                        onCheckedChange = { enabled ->
                            onUpdate {
                                val next = SegmentTokens.toggleLunarDate(it.shadeDatePattern, hint, enabled)
                                it.copy(centerShadeDatePattern = next)
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.clockEnabled && config.clockSegmentsEnabled) {
            item {
                HyperGoSectionTitle(stringResource(R.string.status_bar_time))
                HyperGoCard {
                    SegmentTextEditor(config.clockSegments, config.batteryDetailCurrentRatio) { code -> onUpdate { it.copy(clockSegments = code) } }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (config.clockEnabled && config.clockGeekMode) {
            item {
                HyperGoSectionTitle(stringResource(R.string.patterns))
                HyperGoCard {
                    PatternInputItem(
                        title = stringResource(R.string.status_bar_time),
                        value = config.clockPatternStatusBar,
                        placeholder = "HH:mm:ss",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternStatusBar = v) } }
                    )
                    HyperGoDivider()
                    val replace = LocalReplaceWithUndo.current
                    HyperGoClockTokenChips(
                        currentPattern = config.clockPatternStatusBar,
                        onPatternChange = { pat ->
                            fun change() = onUpdate { it.copy(clockPatternStatusBar = pat) }
                            // The button that empties it. The others add to what is there.
                            if (pat.isEmpty()) replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.status_bar_time)), ::change)
                            else change()
                        }
                    )
                    HyperGoDivider()
                    PatternInputItem(
                        title = stringResource(R.string.large_notification_shade_clock),
                        value = config.clockPatternBig,
                        placeholder = "HH:mm:ss",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternBig = v) } }
                    )
                    HyperGoDivider()
                    PatternInputItem(
                        title = stringResource(R.string.date_format),
                        isDate = true,
                        value = config.clockPatternDate,
                        placeholder = stringResource(R.string.date_pattern_hint),
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternDate = v) } }
                    )
                    HyperGoDivider()
                    PatternInputItem(
                        title = stringResource(R.string.landscape_time),
                        value = config.clockPatternLandscape,
                        placeholder = "HH:mm",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternLandscape = v) } }
                    )
                    HyperGoDivider()
                    PatternInputItem(
                        title = stringResource(R.string.control_center_date),
                        value = config.clockPatternCcDate,
                        placeholder = stringResource(R.string.date_pattern_hint),
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternCcDate = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (config.clockEnabled) {
            item {
                HyperGoSectionTitle(stringResource(R.string.typography))
                HyperGoCard {
                    if (!config.clockSegmentsEnabled) {
                        HyperGoSliderItem(
                            title = stringResource(R.string.font_size),
                            value = config.clockCustomSizeSp,
                            valueRange = 1f..24f,
                            defaultValue = 0f,
                            unitSuffix = "sp",
                            step = 0.5f,
                            unsetPosition = 13.5f,
                            liveUpdateWhileDragging = true,
                            valueLabel = { if (it < 1f) stringResource(R.string.default_value) else "%.1f sp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                            onValueChangeFinished = { v ->
                                val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                                onUpdate { it.copy(clockCustomSizeSp = snapped) }
                            }
                        )
                        HyperGoDivider()
                    }
                    HyperGoSliderItem(
                        title = stringResource(R.string.left_padding),
                        value = config.clockPaddingStartDp.toFloat(),
                        valueRange = 0f..24f,
                        defaultValue = -1f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(clockPaddingStartDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.right_padding),
                        value = config.clockPaddingEndDp.toFloat(),
                        valueRange = 0f..24f,
                        defaultValue = -1f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(clockPaddingEndDp = v.roundToInt()) } }
                    )
                    if (!config.clockSegmentsEnabled) {
                        HyperGoDivider()
                        HyperGoDropdownItem(
                            title = stringResource(R.string.two_line_alignment),
                            options = listOf(stringResource(R.string.align_left), stringResource(R.string.align_center), stringResource(R.string.align_right)),
                            selectedIndex = config.clockAlignMode,
                            onSelectedIndexChange = { idx -> onUpdate { it.copy(clockAlignMode = idx) } }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.line_spacing),
                            value = config.clockLineSpacing,
                            valueRange = 0.6f..1.6f,
                            defaultValue = 1.0f,
                            unitSuffix = "x",
                            step = 0.05f,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "%.2fx".format(Locale.ROOT, (it * 20f).roundToInt() / 20f) },
                            onValueChangeFinished = { v ->
                                onUpdate { it.copy(clockLineSpacing = (v * 20f).roundToInt() / 20f) }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** A pattern of the clock with what it shows right now, by the same function as on the phone. */
@Composable
private fun PatternInputItem(
    title: String,
    value: String,
    placeholder: String,
    isDate: Boolean = false,
    onValueConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val locale = remember(context) { AppLanguage.systemLocale(context) }
    val invalid = stringResource(R.string.invalid_pattern)
    HyperGoTextInputItem(
        title = title,
        value = value,
        placeholder = placeholder,
        result = { pattern ->
            if (pattern.isBlank()) null else {
                val now = Date(rememberNow(if (SegmentTokens.dateHasSeconds(pattern)) 1000L else 3000L))
                val text = if (isDate) SegmentTokens.dateText(pattern, now, locale) else SegmentTokens.patternText(pattern, now, locale)
                text ?: invalid
            }
        },
        onValueConfirm = onValueConfirm
    )
}

private const val REPORT_WAIT_MS = 4_000L

private val ShadeClockLayout.Obstacle.reasonRes: Int
    get() = when (this) {
        ShadeClockLayout.Obstacle.PRIVACY -> R.string.shade_clock_blocked_privacy
        ShadeClockLayout.Obstacle.DATE -> R.string.shade_clock_blocked_date
        ShadeClockLayout.Obstacle.CARRIER -> R.string.shade_clock_blocked_carrier
        ShadeClockLayout.Obstacle.TIME -> R.string.shade_clock_blocked_time
        ShadeClockLayout.Obstacle.HEIGHT -> R.string.shade_clock_blocked_height
    }

@Composable
fun StatusBarFontPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_variable_font),
                    checked = config.fontEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(fontEnabled = v) } }
                )
                if (config.fontEnabled) {
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.font_source),
                        options = listOf(stringResource(R.string.system_default), stringResource(R.string.system_misansvf), stringResource(R.string.custom_font_file)),
                        selectedIndex = config.fontMode,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(fontMode = idx) } }
                    )
                    if (config.fontMode == 2) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.import_font_file_ttf_otf),
                            trailingText = stringResource(R.string.choose),
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_CUSTOM_FONT, arrayOf("*/*")) }
                        )
                    }
                    val weights: List<Triple<String, Int, (StatusBarConfig, Int) -> StatusBarConfig>> = listOf(
                        Triple(stringResource(R.string.status_bar_time), config.fontWeightClock) { c, w -> c.copy(fontWeightClock = w) },
                        Triple(stringResource(R.string.status_bar_date), config.fontWeightDate) { c, w -> c.copy(fontWeightDate = w) },
                        Triple(stringResource(R.string.large_notification_shade_time), config.fontWeightBigClock) { c, w -> c.copy(fontWeightBigClock = w) },
                        Triple(stringResource(R.string.control_center_date), config.fontWeightCcDate) { c, w -> c.copy(fontWeightCcDate = w) },
                        Triple(stringResource(R.string.lock_screen_carrier), config.fontWeightCarrier) { c, w -> c.copy(fontWeightCarrier = w) },
                        Triple(stringResource(R.string.battery_percentage), config.fontWeightBattery) { c, w -> c.copy(fontWeightBattery = w) },
                        Triple(stringResource(R.string.network_speed), config.fontWeightNetSpeed) { c, w -> c.copy(fontWeightNetSpeed = w) }
                    )
                    val openSetting = LocalOpenSetting.current
                    HighlightGroup(R.string.setting_group_font_weight) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.mobile_network_type),
                            summary = stringResource(R.string.font_weight_elsewhere, stringResource(R.string.page_network_type)),
                            onClick = { openSetting(HyperGoSubPage.NETWORK_TYPE, R.string.type_font_weight) }
                        )
                        weights.forEach { (label, wVal, updater) ->
                            HyperGoDivider()
                            HyperGoSliderItem(
                                title = label,
                                value = wVal.toFloat(),
                                valueRange = 100f..900f,
                                defaultValue = 0f,
                                unitSuffix = "",
                                isInteger = true,
                                step = 10f,
                                unsetPosition = 400f,
                                liveUpdateWhileDragging = true,
                                valueLabel = {
                                    val w = (it / 10f).roundToInt() * 10
                                    if (w < 100) stringResource(R.string.default_value) else "$w"
                                },
                                onValueChangeFinished = { v ->
                                    val snapped = ((v / 10f).roundToInt() * 10).let { if (it < 100) 0 else it }
                                    onUpdate { updater(it, snapped) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MobileSignalPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.sim_card_visibility))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_only_data_sim),
                    checked = config.mobileOnlyDataSim,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileOnlyDataSim = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_sim_1),
                    checked = config.mobileHideSim1,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSim1 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_sim_2),
                    checked = config.mobileHideSim2,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSim2 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.mobile_hide_on_wifi),
                    checked = config.mobileHideOnWifi,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideOnWifi = v) } }
                )
                HyperGoDivider()
                // Hidden in one of the two places or in both, which is set where all the icons are.
                val openSetting = LocalOpenSetting.current
                val inStatusBar = StatusBarConfig.NO_SIM in config.hiddenStatusBarSlots
                val inControlCenter = StatusBarConfig.NO_SIM in config.hiddenControlCenterSlots
                HyperGoActionItem(
                    title = stringResource(R.string.hide_no_sim_icon),
                    trailingText = stringResource(
                        when {
                            inStatusBar && inControlCenter -> R.string.state_on
                            inStatusBar -> R.string.icon_place_status_bar
                            inControlCenter -> R.string.icon_place_control_center
                            else -> R.string.state_off
                        }
                    ),
                    onClick = { openSetting(HyperGoSubPage.ICON_VISIBILITY, R.string.no_sim_card) }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.mobile_real_signal_level),
                    summary = stringResource(R.string.mobile_real_signal_level_summary),
                    checked = config.mobileRealSignalLevel,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileRealSignalLevel = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.hide_extra_icons))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_data_activity_arrows),
                    checked = config.mobileHideActivity,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideActivity = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_roaming_icon),
                    checked = config.mobileHideRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_small_roaming_badge),
                    checked = config.mobileHideSmallRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSmallRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.block_all_roaming_indicators),
                    checked = config.mobileDisableGlobalRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileDisableGlobalRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_volte),
                    checked = config.mobileHideVolte,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVolte = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_volte_no_service_icon),
                    checked = config.mobileHideVolteNoService,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVolteNoService = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_vowifi),
                    checked = config.mobileHideVowifi,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVowifi = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_hd_call_icon),
                    checked = config.mobileHideHd,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideHd = v) } }
                )
            }
        }
    }
}

@Composable
fun StackedSignalPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    val signalStyleOptions = rememberSignalStyleOptions(config)

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.MOBILE) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_stacked_signal_icon),
                    checked = config.stackedSignalEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(stackedSignalEnabled = v) } }
                )
                if (config.stackedSignalEnabled) {
                    HyperGoDivider()
                    HyperGoVisualStyleSelector(
                        title = stringResource(R.string.icon_style),
                        options = signalStyleOptions,
                        selectedIndex = config.stackedSignalStyle,
                        columns = 2,
                        onSelect = { idx -> onUpdate { it.copy(stackedSignalStyle = idx) } }
                    )
                    if (config.stackedSignalStyle == SignalIconStyle.CUSTOM_SVG.code) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.import_single_sim_svg),
                            trailingText = stringResource(R.string.choose),
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG, arrayOf("image/svg+xml", "*/*")) }
                        )
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.import_dual_sim_svg),
                            trailingText = stringResource(R.string.choose),
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG, arrayOf("image/svg+xml", "*/*")) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.stackedSignalEnabled) {
            item {
                HyperGoSectionTitle(stringResource(R.string.size_and_opacity))
                HyperGoCard {
                    HyperGoSliderItem(
                        title = stringResource(R.string.scale),
                        value = config.stackedSignalScale,
                        valueRange = 0.7f..1.4f,
                        defaultValue = 1.0f,
                        unitSuffix = "%",
                        step = 0.05f,
                        displayScale = 100f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalScale = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.foreground_opacity),
                        value = config.stackedSignalFgAlpha,
                        valueRange = 0.3f..1.0f,
                        defaultValue = 1.0f,
                        unitSuffix = "%",
                        step = 0.05f,
                        displayScale = 100f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalFgAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.background_opacity),
                        value = config.stackedSignalBgAlpha,
                        valueRange = 0.1f..0.8f,
                        defaultValue = 0.35f,
                        unitSuffix = "%",
                        step = 0.05f,
                        displayScale = 100f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalBgAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.no_service_opacity),
                        value = config.stackedSignalErrAlpha,
                        valueRange = 0.2f..1.0f,
                        defaultValue = 0.55f,
                        unitSuffix = "%",
                        step = 0.05f,
                        displayScale = 100f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalErrAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.built_in_network_type))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.small_built_in_network_type),
                        checked = config.stackedSignalShowSmallType,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalShowSmallType = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.large_standalone_network_type),
                        checked = config.stackedSignalShowLargeType,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalShowLargeType = v) } }
                    )
                    if (config.stackedSignalShowLargeType) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.large_text_vertical_offset),
                            value = config.stackedSignalLargeTypeOffsetY,
                            valueRange = -4f..4f,
                            defaultValue = 0f,
                            unitSuffix = "dp",
                            step = 0.5f,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "%.1f dp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                            onValueChangeFinished = { v ->
                                onUpdate { it.copy(stackedSignalLargeTypeOffsetY = (v * 2f).roundToInt() / 2f) }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_type_when_disconnected),
                        checked = config.stackedSignalHideDisconnected,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalHideDisconnected = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun NetworkTypePage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    var expandTypeMap by remember { mutableStateOf(false) }
    val replace = LocalReplaceWithUndo.current

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = PreviewScene.MOBILE) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.display_and_behavior))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.standalone_network_type_icon),
                    options = listOf(stringResource(R.string.default_value), stringResource(R.string.force_always_on), stringResource(R.string.force_always_off)),
                    selectedIndex = config.mobileStandaloneType,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(mobileStandaloneType = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.move_network_type_right_signal),
                    checked = config.mobileSwapTypeSignal,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileSwapTypeSignal = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_network_type_5g_4g),
                    checked = config.mobileHideType,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideType = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_network_type_on_wifi),
                    checked = config.mobileHideTypeOnWifi || config.stackedSignalHideOnWifi,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(mobileHideTypeOnWifi = v, stackedSignalHideOnWifi = v) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_network_type_text))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.custom_network_type_text),
                    checked = config.mobileCustomTypeEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileCustomTypeEnabled = v) } }
                )
                if (config.mobileCustomTypeEnabled) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.show_5g_as_5g),
                        onClick = {
                            replace(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(R.string.show_5g_as_5g))) {
                                onUpdate { c ->
                                    val list = c.mobileCustomTypeNames.toMutableList()
                                    while (list.size < StatusBarCatalog.defaultMobileTypeNames.size) {
                                        list.add(StatusBarCatalog.defaultMobileTypeNames[list.size])
                                    }
                                    list[7] = "LTE+"
                                    list[10] = "5G-A"
                                    list[11] = "5G-A"
                                    list[12] = "5G-A"
                                    c.copy(mobileCustomTypeNames = list)
                                }
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = if (expandTypeMap) stringResource(R.string.collapse_15_item_mapping) else stringResource(R.string.edit_15_item_mapping),
                        trailingText = if (expandTypeMap) stringResource(R.string.collapse) else stringResource(R.string.expand),
                        onClick = { expandTypeMap = !expandTypeMap }
                    )
                    if (expandTypeMap) {
                        StatusBarCatalog.mobileTypeLabels.forEachIndexed { idx, label ->
                            HyperGoDivider()
                            HyperGoTextInputItem(
                                title = label,
                                value = config.mobileCustomTypeNames.getOrElse(idx) { "" },
                                placeholder = StatusBarCatalog.defaultMobileTypeNames[idx],
                                onValueConfirm = { newText ->
                                    onUpdate { c ->
                                        val updated = c.mobileCustomTypeNames.toMutableList()
                                        while (updated.size <= idx) {
                                            updated.add(StatusBarCatalog.defaultMobileTypeNames.getOrElse(updated.size) { "" })
                                        }
                                        updated[idx] = newText
                                        c.copy(mobileCustomTypeNames = updated)
                                    }
                                }
                            )
                        }
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = stringResource(R.string.restore_default_mapping),
                            onClick = {
                                replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.custom_network_type_text))) {
                                    onUpdate { it.copy(mobileCustomTypeNames = StatusBarCatalog.defaultMobileTypeNames) }
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item(key = "network_type_5ga") {
            val a = config.fiveGa
            fun updateA(change: (FiveGaStyle) -> FiveGaStyle) = onUpdate { it.copy(fiveGa = change(it.fiveGa)) }
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.five_ga_style),
                    summary = stringResource(R.string.five_ga_summary),
                    checked = a.enabled,
                    onCheckedChange = { v -> updateA { it.copy(enabled = v) } }
                )
                if (a.enabled) {
                    val defaults = FiveGaStyle(enabled = true)
                    FiveGaPreview(config)
                    Amount(R.string.five_ga_size, a.size, FiveGaStyle.SIZE, defaults.size) { v -> updateA { it.copy(size = v) } }
                    HyperGoDivider()
                    Amount(R.string.five_ga_width, a.width, FiveGaStyle.WIDTH, defaults.width) { v -> updateA { it.copy(width = v) } }
                    HyperGoDivider()
                    Amount(R.string.five_ga_lift, a.lift, FiveGaStyle.LIFT, defaults.lift) { v -> updateA { it.copy(lift = v) } }
                    HyperGoDivider()
                    Amount(R.string.five_ga_spacing, a.spacing, FiveGaStyle.SPACING, defaults.spacing) { v -> updateA { it.copy(spacing = v) } }
                    HyperGoDivider()
                    HyperGoActionItem(title = stringResource(R.string.restore_defaults), onClick = {
                        replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.five_ga_style))) { updateA { defaults } }
                    })
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.network_type_appearance_and_layout))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.type_font),
                    options = MobileTypeFontStyle.entries.map { stringResource(it.labelRes) },
                    selectedIndex = config.mobileTypeFontMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(mobileTypeFontMode = idx) } }
                )
                if (config.mobileTypeFontMode == MobileTypeFontStyle.CUSTOM_FILE.code) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.import_type_font_file_ttf_otf),
                        trailingText = stringResource(R.string.choose),
                        onClick = { onImportFile(PrefKeys.REMOTE_FILE_MOBILE_TYPE_FONT, arrayOf("*/*")) }
                    )
                }
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.type_font_weight),
                    value = config.typeFontWeight.toFloat(),
                    valueRange = 100f..900f,
                    defaultValue = 0f,
                    unitSuffix = "",
                    isInteger = true,
                    step = 10f,
                    unsetPosition = 400f,
                    liveUpdateWhileDragging = true,
                    valueLabel = {
                        val w = (it / 10f).roundToInt() * 10
                        if (w < 100) stringResource(R.string.default_value) else "$w"
                    },
                    onValueChangeFinished = { v ->
                        val snapped = ((v / 10f).roundToInt() * 10).let { if (it < 100) 0 else it }
                        onUpdate { it.withTypeFontWeight(snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.font_width),
                    value = config.mobileTypeWidthScale,
                    valueRange = 0.70f..1.20f,
                    defaultValue = 1.0f,
                    unitSuffix = "%",
                    step = 0.02f,
                    displayScale = 100f,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "${(it * 100).roundToInt()}%" },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(mobileTypeWidthScale = (v * 50f).roundToInt() / 50f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.type_font_size),
                    value = config.mobileTypeSizeSp,
                    valueRange = 6f..18f,
                    defaultValue = 0f,
                    unitSuffix = "sp",
                    step = 0.5f,
                    unsetPosition = 10f,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 6f) stringResource(R.string.default_value) else "%.1f sp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        val snapped = if (v < 6f) 0f else (v * 2f).roundToInt() / 2f
                        onUpdate { it.copy(mobileTypeSizeSp = snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.vertical_offset),
                    value = config.mobileTypeOffsetYDp,
                    valueRange = -4f..4f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    step = 0.5f,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "%.1f dp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(mobileTypeOffsetYDp = (v * 2f).roundToInt() / 2f) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun WifiIconPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    val wifiStyleOptions = rememberWifiStyleOptions(config)

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.icon_style_and_padding))
            HyperGoCard {
                HyperGoVisualStyleSelector(
                    title = stringResource(R.string.custom_wifi_icon),
                    options = wifiStyleOptions,
                    selectedIndex = config.wifiCustomIconStyle,
                    columns = 3,
                    onSelect = { idx -> onUpdate { it.copy(wifiCustomIconStyle = idx) } }
                )
                if (config.wifiCustomIconStyle == WifiIconStyle.CUSTOM_SVG.code) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(R.string.import_wifi_svg),
                        trailingText = stringResource(R.string.choose),
                        onClick = { onImportFile(PrefKeys.REMOTE_FILE_WIFI_SVG, arrayOf("image/svg+xml", "*/*")) }
                    )
                }
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.icon_scale),
                    value = config.wifiCustomIconScale,
                    valueRange = 0.7f..1.4f,
                    defaultValue = 1.0f,
                    unitSuffix = "%",
                    step = 0.05f,
                    displayScale = 100f,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "${(it * 100).roundToInt()}%" },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(wifiCustomIconScale = (v * 20f).roundToInt() / 20f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.left_padding),
                    value = config.wifiPaddingStartDp.toFloat(),
                    valueRange = 0f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(wifiPaddingStartDp = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.right_padding),
                    value = config.wifiPaddingEndDp.toFloat(),
                    valueRange = 0f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(wifiPaddingEndDp = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.display_and_behavior))
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.wifi_standard_badge_5_6_7),
                    options = listOf(stringResource(R.string.default_value), stringResource(R.string.always_show), stringResource(R.string.hide), stringResource(R.string.custom_mapping)),
                    selectedIndex = config.wifiStandardMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(wifiStandardMode = idx) } }
                )
                if (config.wifiStandardMode == 3) {
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = stringResource(R.string.standard_mapping_table),
                        value = config.wifiStandardCustomMap,
                        placeholder = "4:4,5:5,6:6,7:7",
                        onValueConfirm = { v -> onUpdate { it.copy(wifiStandardCustomMap = v) } }
                    )
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_wifi_activity_arrows),
                    checked = config.wifiHideActivity,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiHideActivity = v) } }
                )
                if (!config.wifiHideActivity) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.move_activity_arrows_right),
                        checked = config.wifiActivityRight,
                        onCheckedChange = { v -> onUpdate { it.copy(wifiActivityRight = v) } }
                    )
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_icon_without_network),
                    summary = stringResource(R.string.hide_icon_without_network_summary),
                    checked = config.wifiHideUnavailable,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiHideUnavailable = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.swap_mobile_network_and_wifi_positions),
                    summary = stringResource(R.string.swap_mobile_network_and_wifi_positions_summary),
                    checked = config.wifiSwapMobile,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiSwapMobile = v) } }
                )
            }
        }
    }
}

@Composable
fun BatteryPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val batteryStyleOptions = rememberBatteryStyleOptions(config)

    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config) }
    ) {
        item {
            HyperGoSectionTitle(stringResource(R.string.battery_style))
            HyperGoCard {
                HyperGoVisualStyleSelector(
                    title = stringResource(R.string.status_bar_battery_style),
                    options = batteryStyleOptions,
                    selectedIndex = config.batteryStyleStatusBar,
                    columns = 2,
                    onSelect = { idx -> onUpdate { it.copy(batteryStyleStatusBar = idx) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.control_center_battery_style),
                    options = BatteryVisualStyle.entries.map { stringResource(it.labelRes) },
                    selectedIndex = config.batteryStyleControlCenter,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryStyleControlCenter = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_charging_bolt),
                    checked = config.batteryHideChargingIcon,
                    onCheckedChange = { v -> onUpdate { it.copy(batteryHideChargingIcon = v) } }
                )
                if (config.hasBattery { hasIconAndNumber }) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.swap_icon_and_percentage),
                        checked = config.batterySwapIconPercent,
                        onCheckedChange = { v -> onUpdate { it.copy(batterySwapIconPercent = v) } }
                    )
                }
                if (config.hasBattery { hasNumberOutside }) {
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.percent_sign_percent),
                        options = listOf(stringResource(R.string.default_value), stringResource(R.string.match_digit_size), stringResource(R.string.hide)),
                        selectedIndex = config.batteryMarkMode,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryMarkMode = idx) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.size_and_fine_tuning))
            HyperGoCard {
                HyperGoSliderItem(
                    title = stringResource(R.string.battery_icon_size),
                    value = (config.batteryIconScale * 100f).roundToInt().toFloat().coerceIn(60f, 160f),
                    valueRange = 60f..160f,
                    defaultValue = 100f,
                    unitSuffix = "%",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = {
                        val pct = it.roundToInt().coerceIn(60, 160)
                        if (pct == 100) stringResource(R.string.value_default_100_percent) else "$pct%"
                    },
                    onValueChangeFinished = { v ->
                        val pct = v.roundToInt().coerceIn(60, 160)
                        onUpdate { it.copy(batteryIconScale = pct / 100f) }
                    }
                )
                if (config.hasBattery { hasNumberInside }) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.scale_inner_percentage_with_icon),
                        summary = stringResource(R.string.scale_inner_percentage_with_icon_summary),
                        checked = config.batteryIconScaleWithInsideText,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryIconScaleWithInsideText = v) } }
                    )
                }
                if (config.hasBattery { hasNumberOutside }) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.outside_percentage_font_size),
                        value = config.batteryPercentSizeSp,
                        valueRange = 1f..20f,
                        defaultValue = 0f,
                        unitSuffix = "sp",
                        step = 0.5f,
                        unsetPosition = 11f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 1f) stringResource(R.string.default_value) else "%.1f sp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                            onUpdate { it.copy(batteryPercentSizeSp = snapped) }
                        }
                    )
                }
                if (config.hasBattery { hasNumberInside }) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.inside_percentage_font_size),
                        value = config.batteryInsideSizeSp,
                        valueRange = 1f..16f,
                        defaultValue = 0f,
                        unitSuffix = "sp",
                        step = 0.5f,
                        unsetPosition = 8f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 1f) stringResource(R.string.default_value) else "%.1f sp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                            onUpdate { it.copy(batteryInsideSizeSp = snapped) }
                        }
                    )
                }
                if (config.hasBattery { hasNumberOutside }) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.percent_sign_vertical_offset),
                        value = config.batteryMarkOffsetYDp,
                        valueRange = -4f..4f,
                        defaultValue = 0f,
                        unitSuffix = "dp",
                        step = 0.5f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.1f dp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(batteryMarkOffsetYDp = (v * 2f).roundToInt() / 2f) }
                        }
                    )
                }
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.left_padding),
                    value = config.batteryPaddingStartDp.toFloat(),
                    valueRange = 0f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(batteryPaddingStartDp = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.right_padding),
                    value = config.batteryPaddingEndDp.toFloat(),
                    valueRange = 0f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) stringResource(R.string.default_value) else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(batteryPaddingEndDp = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun BatteryInfoPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = { HyperGoStatusBarLivePreview(config = config, scene = if (config.batteryDetailEnabled && config.batteryDetailChargingOnly) PreviewScene.CHARGING else PreviewScene.LIVE) }
    ) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_live_battery_info_in_status),
                    checked = config.batteryDetailEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(batteryDetailEnabled = v) } }
                )
                if (config.batteryDetailEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.temperature_c),
                        checked = config.batteryDetailShowTemp,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowTemp = v) } }
                    )
                    if (config.batteryDetailShowTemp) {
                        WhileVisible(Unit) {
                            while (true) {
                                TempSourceAvailability.refreshIfNeededAsync()
                                delay(HardwareTempReader.DEFAULT_RETRY_COOLDOWN_MS)
                            }
                        }
                        val availableTempSources by TempSourceAvailability.availableSources.collectAsState()
                        val savedSource = BatteryTempSource.fromCode(config.batteryDetailTempSource)
                        val savedIndexInAvailable = availableTempSources.indexOf(savedSource)
                        val isSavedAvailable = savedIndexInAvailable >= 0
                        val displayedSources = if (isSavedAvailable) {
                            availableTempSources
                        } else {
                            availableTempSources + savedSource
                        }
                        val selectedSourceIdx = if (isSavedAvailable) savedIndexInAvailable else displayedSources.lastIndex
                        val unavailableSuffix = stringResource(R.string.temp_source_unavailable)
                        HyperGoDivider()
                        HyperGoDropdownItem(
                            title = stringResource(R.string.temperature_source),
                            summary = if (isSavedAvailable) null else stringResource(R.string.temp_source_unavailable_summary),
                            options = displayedSources.map { src ->
                                val label = stringResource(src.labelRes)
                                if (src == savedSource && !isSavedAvailable) "$label ($unavailableSuffix)" else label
                            },
                            selectedIndex = selectedSourceIdx,
                            onSelectedIndexChange = { idx ->
                                val chosen = displayedSources.getOrNull(idx) ?: return@HyperGoDropdownItem
                                if (chosen != savedSource || isSavedAvailable) {
                                    onUpdate { it.copy(batteryDetailTempSource = chosen.code) }
                                }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.current_ma),
                        checked = config.batteryDetailShowCurrent,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowCurrent = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.power_w),
                        checked = config.batteryDetailShowPower,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowPower = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.only_while_charging),
                        checked = config.batteryDetailChargingOnly,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailChargingOnly = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.two_line_display),
                        checked = config.batteryDetailDualRow,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailDualRow = v) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.dual_row_position),
                        options = BatteryDetailPlace.entries.map { stringResource(it.labelRes) },
                        selectedIndex = config.batteryDetailPlace.ordinal,
                        onSelectedIndexChange = { idx -> onUpdate { it.withBatteryDetailPlace(BatteryDetailPlace.entries[idx]) } }
                    )
                    if (config.batteryDetailPlace == BatteryDetailPlace.BEFORE_BATTERY) {
                        HyperGoDivider()
                        // From the battery to the left, like the icons themselves.
                        val icons = listOf("") + config.iconPlaces.filter { it in StatusBarCatalog.batteryDetailIcons }.asReversed()
                        HyperGoDropdownItem(
                            title = stringResource(R.string.battery_info_before_icon),
                            summary = stringResource(R.string.battery_info_before_icon_summary),
                            options = icons.map { stringResource(StatusBarCatalog.labelOfBatteryDetailIcon(it)) },
                            selectedIndex = icons.indexOf(config.batteryDetailBeforeIcon),
                            onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryDetailBeforeIcon = icons[idx]) } }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.reverse_order),
                        checked = config.batteryDetailReverse,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailReverse = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.always_show_current_as_positive),
                        checked = config.batteryDetailPositiveCurrent,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailPositiveCurrent = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.show_temperature_decimals),
                        checked = config.batteryDetailDecimalTemp,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailDecimalTemp = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_units),
                        checked = config.batteryDetailHideUnit,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailHideUnit = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.bold_text),
                        checked = config.batteryDetailBold,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailBold = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.fixed_width),
                        checked = config.batteryDetailFixedWidth,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailFixedWidth = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.refresh_interval),
                        value = config.batteryDetailRefreshSec.toFloat(),
                        valueRange = 1f..10f,
                        defaultValue = 2f,
                        unitSuffix = stringResource(R.string.unit_seconds),
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { stringResource(R.string.value_seconds, it.roundToInt()) },
                        onValueChangeFinished = { v -> onUpdate { it.copy(batteryDetailRefreshSec = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.font_size),
                        value = config.batteryDetailTextSizeSp,
                        valueRange = 6.5f..14f,
                        defaultValue = 8.0f,
                        unitSuffix = "sp",
                        step = 0.5f,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.1f sp".format(Locale.ROOT, (it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(batteryDetailTextSizeSp = (v * 2f).roundToInt() / 2f) }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            // Without this text there can still be others that show the current.
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.current_scale_correction),
                    summary = stringResource(R.string.current_scale_correction_summary),
                    options = listOf(stringResource(R.string.auto_detect), stringResource(R.string.current_scale_raw), stringResource(R.string.current_scale_microamp)),
                    selectedIndex = config.batteryDetailCurrentRatio,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryDetailCurrentRatio = idx) } }
                )
            }
        }
    }
}
