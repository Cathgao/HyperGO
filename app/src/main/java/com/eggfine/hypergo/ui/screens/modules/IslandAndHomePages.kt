package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.rules.gesture.GestureAndNavHookStrategy
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.unsetNavBarHeight
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoAppPickerItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoColorItem
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoLinkedSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedRow
import com.eggfine.hypergo.ui.screens.LocalOpenSetting
import kotlin.math.roundToInt

@Composable
fun HyperIslandPage(
    statusBar: StatusBarConfig,
    system: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onUpdateSystem: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier, pinned = { HyperGoStatusBarLivePreview(config = statusBar) }) {
        item {
            HyperGoSectionTitle(stringResource(R.string.section_always_on_island))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_hyperisland_always),
                    summary = stringResource(R.string.keep_hyperisland_always_summary),
                    checked = statusBar.islandAlwaysOn,
                    onCheckedChange = { v -> onUpdateStatusBar { it.copy(islandAlwaysOn = v) } }
                )
                HyperGoReveal(statusBar.islandAlwaysOn) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.always_on_width),
                        value = statusBar.islandAlwaysOnWidthDp.toFloat(),
                        valueRange = 76f..190f,
                        defaultValue = 118f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdateStatusBar { it.copy(islandAlwaysOnWidthDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.always_on_height),
                        value = statusBar.islandAlwaysOnHeightDp.toFloat(),
                        valueRange = 18f..40f,
                        defaultValue = 28f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdateStatusBar { it.copy(islandAlwaysOnHeightDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.top_vertical_adjustment),
                        value = statusBar.islandAlwaysOnTopMarginDp.toFloat(),
                        valueRange = -6f..14f,
                        defaultValue = 0f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdateStatusBar { it.copy(islandAlwaysOnTopMarginDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.island_tap_feedback),
                        summary = stringResource(R.string.island_tap_feedback_summary),
                        checked = statusBar.islandTapFeedback,
                        onCheckedChange = { v -> onUpdateStatusBar { it.copy(islandTapFeedback = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_island_notifications))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_hyperisland_focus_notification_allowlist),
                    summary = stringResource(R.string.unlock_hyperisland_focus_notification_allowlist_summary),
                    checked = statusBar.islandUnlockWhitelist,
                    onCheckedChange = { v -> onUpdateStatusBar { it.copy(islandUnlockWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_focus_notifications_and_ai_summaries),
                    summary = stringResource(R.string.unlock_focus_notifications_and_ai_summaries_summary),
                    checked = system.island4.unlockAiNotifSummaryAndFocus,
                    onCheckedChange = { v -> onUpdateSystem.island4 { it.copy(unlockAiNotifSummaryAndFocus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.show_third_party_progress_and_live),
                    summary = stringResource(R.string.show_third_party_progress_and_live_summary),
                    checked = system.island4.bridgeProgressToIsland,
                    onCheckedChange = { v -> onUpdateSystem.island4 { it.copy(bridgeProgressToIsland = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_status_toasts),
                    summary = stringResource(R.string.hide_status_toasts_summary),
                    checked = statusBar.hideStrongToast,
                    onCheckedChange = { v -> onUpdateStatusBar { it.copy(hideStrongToast = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_screen_sharing_island),
                    summary = stringResource(R.string.hide_screen_sharing_island_summary),
                    checked = system.security.hideScreenShareIsland,
                    onCheckedChange = { v -> onUpdateSystem.security { it.copy(hideScreenShareIsland = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.section_island_gestures))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.enhance_hyperisland_switching_and_gestures),
                    summary = stringResource(R.string.enhance_hyperisland_switching_and_gestures_summary),
                    checked = system.island4.enhanceIslandGestures,
                    onCheckedChange = { v -> onUpdateSystem.island4 { it.copy(enhanceIslandGestures = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.unlock_floating_windows_media_island),
                    summary = stringResource(R.string.unlock_floating_windows_media_island_summary),
                    checked = statusBar.islandUnlockMediaMiniWindow,
                    onCheckedChange = { v -> onUpdateStatusBar { it.copy(islandUnlockMediaMiniWindow = v) } }
                )
            }
        }
    }
}

@Composable
fun GestureBarPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (HyperGoSubPage) -> Unit,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item(key = "nav_mback") {
            // Its details belong to the Flyme page, whose controls look different from the ones here.
            HyperGoCard {
                HyperGoLinkedSwitchItem(
                    icon = null,
                    title = stringResource(R.string.mback_title),
                    summary = stringResource(R.string.mback_summary),
                    checked = config.gestureNav.mBackEnabled,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(mBackEnabled = v) } },
                    onOpen = { onOpen(HyperGoSubPage.FLYME_MBACK) }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item(key = "nav_shortcuts") {
            HyperGoReveal(!config.gestureNav.gestureBarHidden) {
                BarShortcutsCard(config, onUpdate)
                Spacer(Modifier.height(6.dp))
            }
        }

        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_bottom_gesture_bar),
                    summary = stringResource(R.string.hide_bottom_gesture_bar_summary),
                    checked = config.gestureNav.hideGestureBar,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(hideGestureBar = v) } }
                )
                HyperGoReveal(!config.gestureNav.hideGestureBar) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.gesture_bar_lift),
                        summary = stringResource(R.string.gesture_bar_lift_summary),
                        checked = config.gestureNav.gestureBarLift,
                        onCheckedChange = { v -> onUpdate.gestureNav { it.copy(gestureBarLift = v) } }
                    )
                    HyperGoReveal(config.gestureNav.gestureBarLift) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_lift_distance),
                            value = config.gestureNav.gestureBarLiftDp.toFloat(),
                            valueRange = 2f..9f,
                            defaultValue = 6f,
                            unitSuffix = "dp",
                            isInteger = true,
                            valueLabel = { "${it.roundToInt()} dp" },
                            onValueChangeFinished = { v -> onUpdate.gestureNav { it.copy(gestureBarLiftDp = v.roundToInt()) } }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.gesture_bar_bounce),
                        summary = stringResource(R.string.gesture_bar_bounce_summary),
                        checked = config.gestureNav.gestureBarBounce,
                        onCheckedChange = { v -> onUpdate.gestureNav { it.copy(gestureBarBounce = v) } }
                    )
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_floating_window_gesture_bar),
                    summary = stringResource(R.string.hide_floating_window_gesture_bar_summary),
                    checked = config.gestureNav.hideFreeformGestureBar,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(hideFreeformGestureBar = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = stringResource(R.string.custom_navigation_bar_height),
                    value = config.gestureNav.customNavBarHeightDp.toFloat(),
                    valueRange = 8f..48f,
                    defaultValue = 0f,
                    unsetPosition = if (config.gestureNav.mBackEnabled) GestureAndNavHookStrategy.MBACK_BAR_DP.toFloat() else 8f,
                    unsetLabel = LocalResources.current.unsetNavBarHeight(config.gestureNav),
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    onLiveValueChange = { raw ->
                        val dpVal = raw.roundToInt()
                        val normalized = if (dpVal < 4) 0 else dpVal.coerceIn(8, 48)
                        onUpdate.gestureNav { it.copy(customNavBarHeightDp = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val dpVal = raw.roundToInt()
                        val normalized = if (dpVal < 4) 0 else dpVal.coerceIn(8, 48)
                        onUpdate.gestureNav { it.copy(customNavBarHeightDp = normalized) }
                    }
                )
                HyperGoReveal(!config.gestureNav.hideGestureBar) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.custom_gesture_bar_size_and_opacity),
                        checked = config.gestureNav.customGestureBarSize,
                        onCheckedChange = { v -> onUpdate.gestureNav { it.copy(customGestureBarSize = v) } }
                    )
                    HyperGoReveal(config.gestureNav.customGestureBarSize) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_width),
                            value = config.gestureNav.gestureBarWidthScale * 100f,
                            valueRange = 40f..180f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarWidthScale = (pct.roundToInt() / 100f).coerceIn(0.4f, 1.8f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarWidthScale = (pct.roundToInt() / 100f).coerceIn(0.4f, 1.8f))
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_thickness),
                            value = config.gestureNav.gestureBarHeightScale * 100f,
                            valueRange = 50f..220f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarHeightScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.2f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarHeightScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.2f))
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = stringResource(R.string.gesture_bar_opacity),
                            value = config.gestureNav.gestureBarAlpha * 100f,
                            valueRange = 10f..100f,
                            defaultValue = 100f,
                            unitSuffix = "%",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()}%" },
                            onLiveValueChange = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarAlpha = (pct.roundToInt() / 100f).coerceIn(0.1f, 1.0f))
                                }
                            },
                            onValueChangeFinished = { pct ->
                                onUpdate.gestureNav {
                                    it.copy(gestureBarAlpha = (pct.roundToInt() / 100f).coerceIn(0.1f, 1.0f))
                                }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.custom_gesture_bar_colors),
                        summary = stringResource(R.string.custom_gesture_bar_colors_summary),
                        checked = config.gestureNav.customGestureBarColorEnabled,
                        onCheckedChange = { v -> onUpdate.gestureNav { it.copy(customGestureBarColorEnabled = v) } }
                    )
                    HyperGoReveal(config.gestureNav.customGestureBarColorEnabled) {
                        HyperGoDivider()
                        HyperGoColorItem(
                            title = stringResource(R.string.gesture_bar_color_on_dark_backgrounds),
                            value = config.gestureNav.gestureBarLightColorHex,
                            defaultValue = "#FFFFFF",
                            onValueConfirm = { v -> onUpdate.gestureNav { it.copy(gestureBarLightColorHex = v) } }
                        )
                        HyperGoDivider()
                        HyperGoColorItem(
                            title = stringResource(R.string.gesture_bar_color_on_light_backgrounds),
                            value = config.gestureNav.gestureBarDarkColorHex,
                            defaultValue = "#000000",
                            onValueConfirm = { v -> onUpdate.gestureNav { it.copy(gestureBarDarkColorHex = v) } }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun BackGesturePage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.disable_edge_back_in_landscape_full),
                    summary = stringResource(R.string.disable_edge_back_in_landscape_full_summary),
                    checked = config.gestureNav.disableEdgeBackInLandscape,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(disableEdgeBackInLandscape = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.fix_predictive_back_triggering_too_early),
                    summary = stringResource(R.string.fix_predictive_back_triggering_too_early_summary),
                    checked = config.gestureNav.fixPredictiveBackTravel,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(fixPredictiveBackTravel = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = stringResource(R.string.back_gesture_haptics),
                    options = listOf(stringResource(R.string.system_default), stringResource(R.string.crisp_enhanced_feedback), stringResource(R.string.no_haptics)),
                    selectedIndex = config.gestureNav.backGestureHapticMode.coerceIn(0, 2),
                    onSelectedIndexChange = { idx -> onUpdate.gestureNav { it.copy(backGestureHapticMode = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.custom_back_gesture_area),
                    summary = stringResource(R.string.custom_back_gesture_area_summary),
                    checked = config.gestureNav.customBackGestureZone,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(customBackGestureZone = v) } }
                )
                HyperGoReveal(config.gestureNav.customBackGestureZone) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.edge_trigger_width),
                        value = config.gestureNav.backGestureWidthScale * 100f,
                        valueRange = 50f..200f,
                        defaultValue = 100f,
                        unitSuffix = "%",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()}%" },
                        onLiveValueChange = { pct ->
                            onUpdate.gestureNav {
                                it.copy(backGestureWidthScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.0f))
                            }
                        },
                        onValueChangeFinished = { pct ->
                            onUpdate.gestureNav {
                                it.copy(backGestureWidthScale = (pct.roundToInt() / 100f).coerceIn(0.5f, 2.0f))
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.inactive_area_at_top),
                        value = config.gestureNav.backGestureTopLimitRatio * 100f,
                        valueRange = 0f..60f,
                        defaultValue = 0f,
                        unitSuffix = "%",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = {
                            val p = it.roundToInt()
                            if (p == 0) "0%" else stringResource(R.string.value_top_percent, p)
                        },
                        onLiveValueChange = { pct ->
                            onUpdate.gestureNav {
                                it.copy(backGestureTopLimitRatio = (pct.roundToInt() / 100f).coerceIn(0.0f, 0.6f))
                            }
                        },
                        onValueChangeFinished = { pct ->
                            onUpdate.gestureNav {
                                it.copy(backGestureTopLimitRatio = (pct.roundToInt() / 100f).coerceIn(0.0f, 0.6f))
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Settings for floating windows that belong to other pages, and where they are. */
internal val OTHER_WINDOW_SETTINGS: List<Pair<Int, HyperGoSubPage>> = listOf(
    R.string.enhance_hyperisland_switching_and_gestures to HyperGoSubPage.HYPERISLAND,
    R.string.unlock_floating_windows_media_island to HyperGoSubPage.HYPERISLAND,
    R.string.pull_down_notifications_into_floating_window to HyperGoSubPage.NOTIF_CONTROL_CENTER,
    R.string.hide_floating_window_gesture_bar to HyperGoSubPage.GESTURE_BAR,
    R.string.fly_window_logic to HyperGoSubPage.FLYME_WINDOWS,
    R.string.fly_window_look to HyperGoSubPage.FLYME_WINDOWS,
    R.string.fly_corner to HyperGoSubPage.FLYME_CORNER,
    R.string.fly_hold to HyperGoSubPage.FLYME_INDEX,
    R.string.fly_light to HyperGoSubPage.FLYME_LIGHT
)

@Composable
fun FloatingWindowsPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.allow_floating_windows_for_all_apps),
                    summary = stringResource(R.string.allow_floating_windows_for_all_apps_summary),
                    checked = config.framework.forceFreeform,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(forceFreeform = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_floating_window_limit),
                    summary = stringResource(R.string.remove_floating_window_limit_summary),
                    checked = config.framework.unlockFreeformLimit,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(unlockFreeformLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.keep_docked_floating_windows_running),
                    summary = stringResource(R.string.keep_docked_floating_windows_running_summary),
                    checked = config.framework.keepPinnedFreeformActive,
                    onCheckedChange = { v -> onUpdate.framework { it.copy(keepPinnedFreeformActive = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            val openSetting = LocalOpenSetting.current
            HyperGoSectionTitle(stringResource(R.string.section_other_window_settings))
            HyperGoCard {
                OTHER_WINDOW_SETTINGS.forEachIndexed { index, (title, page) ->
                    if (index > 0) HyperGoDivider()
                    HyperGoActionItem(
                        title = stringResource(title),
                        // A page named like its setting would only say the same again.
                        summary = stringResource(page.titleRes).takeIf { it != stringResource(title) } ?: stringResource(HyperGoSubPage.FLYME.titleRes),
                        onClick = { openSetting(if (page.flymeDetail) HyperGoSubPage.FLYME else page, title) }
                    )
                }
            }
        }
    }
}

@Composable
fun RecentsAndAppVaultPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    HyperGoPageList(contentPadding, modifier) {
        item {
            HyperGoSectionTitle(stringResource(R.string.recents_and_zero_dex_launcher_engine))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_privacy_mask_on_recents_cards),
                    summary = stringResource(R.string.remove_privacy_mask_on_recents_cards_summary),
                    checked = config.gestureNav.disableTaskSnapshotMask,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(disableTaskSnapshotMask = v) } }
                )
                HyperGoDivider()
                HyperGoAppPickerItem(
                    title = stringResource(R.string.hide_recents_cards_selected_apps),
                    summary = stringResource(R.string.hide_recents_cards_selected_apps_hint),
                    value = config.gestureNav.hiddenRecentsPackages,
                    multiple = true,
                    onValueConfirm = { v -> onUpdate.gestureNav { it.copy(hiddenRecentsPackages = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.enable_zero_dex_launcher_native_hook),
                    summary = stringResource(R.string.enable_zero_dex_launcher_native_hook_summary),
                    checked = config.gestureNav.enableZeroDexNativeHomePatch,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(enableZeroDexNativeHomePatch = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.hide_clear_all_button_in_recents),
                    summary = stringResource(R.string.hide_clear_all_button_in_recents_summary),
                    checked = config.gestureNav.hideRecentsClearButton,
                    onCheckedChange = { v -> onUpdate.gestureNav { it.copy(hideRecentsClearButton = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle(stringResource(R.string.app_vault))
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.remove_app_vault_widget_limit),
                    summary = stringResource(R.string.remove_app_vault_widget_limit_summary),
                    checked = config.subScreen.paUnlockUnlimitedWidgets,
                    onCheckedChange = { v -> onUpdate.subScreen { it.copy(paUnlockUnlimitedWidgets = v) } }
                )
            }
        }
    }
}

/** The rows in the second tab of the page below. All others of the page are in the first. */
internal val CONTROL_CENTER_ROWS: Set<Int> = setOf(
    R.string.cc_layout,
    R.string.hide_edit_button_in_control_center,
    R.string.hide_carrier_name_in_control_center,
    R.string.hide_control_center_after_tap,
    R.string.cc_edit_tile_widths,
    R.string.tiles_per_row,
    R.string.show_brightness_and_volume_percentages,
    R.string.tap_brightness_icon_for_auto,
    R.string.show_5g_toggle_in_mobile_data_detail
)

@Composable
fun NotificationsAndControlCenterPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (HyperGoSubPage) -> Unit,
    onUpdate: UpdateSystem
) {
    val tileColumnOptions = listOf(stringResource(R.string.system_default), stringResource(R.string.columns_3), stringResource(R.string.columns_4), stringResource(R.string.columns_5), stringResource(R.string.columns_6))
    val tileColumnSelectedIndex = when (config.notifCc.ccCustomTileColumns) {
        3 -> 1
        4 -> 2
        5 -> 3
        6 -> 4
        else -> 0
    }

    // Coming from the search, another page or the list of changed settings: show the tab that has the row.
    val highlighted = LocalHighlightedRow.current
    val controlCenterTitles = CONTROL_CENTER_ROWS.map { stringResource(it) }
    fun tabOf(row: HighlightedRow) = if (row.title in controlCenterTitles) 1 else 0
    var tab by rememberSaveable { mutableIntStateOf(highlighted?.let(::tabOf) ?: 0) }
    LaunchedEffect(highlighted) { if (highlighted != null) tab = tabOf(highlighted) }

    val listState = rememberLazyListState()
    HyperGoPageList(
        contentPadding = contentPadding,
        modifier = modifier,
        pinned = {
            HyperGoSegmentedTabs(
                options = listOf(stringResource(R.string.tab_notifications), stringResource(R.string.section_control_center)),
                selectedIndex = tab,
                onSelect = {
                    if (it != tab) listState.requestScrollToItem(0)
                    tab = it
                }
            )
        },
        listState = listState
    ) {
        if (tab == 0) {
            item {
                HyperGoSectionTitle(stringResource(R.string.section_notification_shade))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.expand_notifications_automatically),
                        summary = stringResource(R.string.expand_notifications_automatically_summary),
                        checked = config.notifCc.autoExpandNotifications,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(autoExpandNotifications = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.dont_fold_unimportant_and_older_notifications),
                        summary = stringResource(R.string.dont_fold_unimportant_and_older_notifications_summary),
                        checked = config.notifCc.disableHistoryNotifFold,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(disableHistoryNotifFold = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.more_notification_category_options),
                        summary = stringResource(R.string.more_notification_category_options_summary),
                        checked = config.settingsStorage.moreChannelOptions,
                        onCheckedChange = { v -> onUpdate.settingsStorage { it.copy(moreChannelOptions = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.pull_down_notifications_into_floating_window),
                        summary = stringResource(R.string.pull_down_notifications_into_floating_window_summary),
                        checked = config.notifCc.allowNotifPullDownFreeform,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(allowNotifPullDownFreeform = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.remove_notification_count_limits),
                        summary = stringResource(R.string.remove_notification_count_limits_summary),
                        checked = config.notifCc.unlockNotifMaxCount,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(unlockNotifMaxCount = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.mute_notifications_while_using_phone),
                        summary = stringResource(R.string.mute_notifications_while_using_phone_summary),
                        checked = config.notifCc.muteNotifWhenScreenOn,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(muteNotifWhenScreenOn = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.unlock_bubble_notification_allowlist),
                        summary = stringResource(R.string.unlock_bubble_notification_allowlist_summary),
                        checked = config.security.unlockBubbleWhitelist,
                        onCheckedChange = { v -> onUpdate.security { it.copy(unlockBubbleWhitelist = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_displaying_over_other_apps_notifications),
                        summary = stringResource(R.string.hide_displaying_over_other_apps_notifications_summary),
                        checked = config.framework.hideOverlayAlertNotification,
                        onCheckedChange = { v -> onUpdate.framework { it.copy(hideOverlayAlertNotification = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.media_card))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.media_cover),
                        summary = stringResource(R.string.media_cover_summary),
                        checked = config.notifCc.mediaCover,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(mediaCover = v) } }
                    )
                    HyperGoDivider()
                    // In the order of MediaProgress
                    HyperGoDropdownItem(
                        title = stringResource(R.string.media_progress),
                        options = listOf(
                            stringResource(R.string.system_default), stringResource(R.string.media_progress_line), stringResource(R.string.media_progress_wave)
                        ),
                        selectedIndex = config.notifCc.mediaProgress,
                        onSelectedIndexChange = { v -> onUpdate.notifCc { it.copy(mediaProgress = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.media_hide_output),
                        summary = stringResource(R.string.media_hide_output_summary),
                        checked = config.notifCc.mediaHideOutput,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(mediaHideOutput = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle(stringResource(R.string.barrage_notifications))
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = stringResource(R.string.unlock_barrage_notification_allowlist),
                        summary = stringResource(R.string.unlock_barrage_notification_allowlist_summary),
                        checked = config.utilitiesIme.barrageUnlockAllApps,
                        onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(barrageUnlockAllApps = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.make_barrage_notifications_non_clickable),
                        summary = stringResource(R.string.make_barrage_notifications_non_clickable_summary),
                        checked = config.utilitiesIme.barrageNonClickable,
                        onCheckedChange = { v -> onUpdate.utilitiesIme { it.copy(barrageNonClickable = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = stringResource(R.string.maximum_barrage_text_length),
                        value = config.utilitiesIme.barrageMaxLength.toFloat(),
                        valueRange = 16f..120f,
                        defaultValue = 0f,
                        unitSuffix = stringResource(R.string.unit_chars),
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { stringResource(R.string.value_chars, it.roundToInt()) },
                        onLiveValueChange = { raw ->
                            val len = raw.roundToInt()
                            val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                            onUpdate.utilitiesIme { it.copy(barrageMaxLength = normalized) }
                        },
                        onValueChangeFinished = { raw ->
                            val len = raw.roundToInt()
                            val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                            onUpdate.utilitiesIme { it.copy(barrageMaxLength = normalized) }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        } else {
            item {
                HyperGoCard {
                    HyperGoActionItem(
                        title = stringResource(R.string.cc_layout),
                        summary = stringResource(R.string.cc_layout_entry_summary),
                        onClick = { onOpen(HyperGoSubPage.CC_LAYOUT) }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_edit_button_in_control_center),
                        summary = stringResource(if (config.notifCc.ccTileWidthsEditable) R.string.cc_edit_button_required
                            else R.string.hide_edit_button_in_control_center_summary),
                        enabled = !config.notifCc.ccTileWidthsEditable,
                        checked = config.notifCc.ccHideEditButton && !config.notifCc.ccTileWidthsEditable,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccHideEditButton = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_carrier_name_in_control_center),
                        summary = stringResource(R.string.hide_carrier_name_in_control_center_summary),
                        checked = config.notifCc.ccHideCarrierLabels,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccHideCarrierLabels = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.hide_control_center_after_tap),
                        summary = stringResource(R.string.hide_control_center_after_tap_summary),
                        checked = config.notifCc.ccHideAfterTap,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccHideAfterTap = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.cc_edit_tile_widths),
                        summary = stringResource(arrangedBy(config.notifCc) ?: R.string.cc_edit_tile_widths_summary),
                        enabled = !config.notifCc.ccArranged,
                        checked = config.notifCc.ccEditTileWidths,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccEditTileWidths = v) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = stringResource(R.string.tiles_per_row),
                        summary = arrangedBy(config.notifCc)?.let { stringResource(it) },
                        options = tileColumnOptions,
                        selectedIndex = tileColumnSelectedIndex,
                        onSelectedIndexChange = { idx ->
                            val cols = when (idx) {
                                1 -> 3
                                2 -> 4
                                3 -> 5
                                4 -> 6
                                else -> 0
                            }
                            onUpdate.notifCc { it.copy(ccCustomTileColumns = cols) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.show_brightness_and_volume_percentages),
                        summary = stringResource(R.string.show_brightness_and_volume_percentages_summary),
                        checked = config.notifCc.ccShowBrightnessAndVolumePct,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccShowBrightnessAndVolumePct = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.tap_brightness_icon_for_auto),
                        summary = stringResource(R.string.tap_brightness_icon_for_auto_summary),
                        checked = config.notifCc.ccBrightnessIconAuto,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccBrightnessIconAuto = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = stringResource(R.string.show_5g_toggle_in_mobile_data_detail),
                        summary = stringResource(R.string.show_5g_toggle_in_mobile_data_detail_summary),
                        checked = config.notifCc.ccShow5gDetailToggle,
                        onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccShow5gDetailToggle = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** Why the tiles cannot be arranged one by one; Flyme's panel comes before a layout of the user. */
private fun arrangedBy(cc: NotifAndControlCenterConfig): Int? = when {
    cc.ccFlyme -> R.string.cc_flyme_in_use
    cc.ccLayoutOn -> R.string.cc_layout_in_use
    else -> null
}
