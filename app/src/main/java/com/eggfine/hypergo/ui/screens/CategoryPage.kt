package com.eggfine.hypergo.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList

/** The pages of a category that is too large for a single page. */
@Composable
fun CategoryPage(
    category: HomeCategory,
    state: HyperGoUiState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (HyperGoSubPage) -> Unit
) {
    HyperGoPageList(contentPadding, modifier) {
        category.groups.forEach { group ->
            item {
                HyperGoCard {
                    group.forEachIndexed { index, page ->
                        if (index > 0) HyperGoDivider()
                        PageEntry(
                            page = page,
                            activeCount = state.activeCounts[page] ?: 0,
                            summary = page.summaryRes?.let { stringResource(it) },
                            unavailable = state.unavailable(page),
                            onOpen = onOpen
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** What a page is for, where its name leaves that open. The others have none, so that the list stays short. */
private val HyperGoSubPage.summaryRes: Int?
    @StringRes get() = when (this) {
        HyperGoSubPage.LAYOUT -> R.string.page_layout_summary
        HyperGoSubPage.DUAL_ROW -> R.string.page_dual_row_summary
        HyperGoSubPage.FUSED_ICON -> R.string.page_fused_icon_summary
        HyperGoSubPage.ICON_VISIBILITY -> R.string.page_icon_visibility_summary
        HyperGoSubPage.ICON_ARRANGEMENT -> R.string.page_icon_arrangement_summary
        HyperGoSubPage.TAP_GESTURES -> R.string.page_tap_gestures_summary
        HyperGoSubPage.STACKED_SIGNAL -> R.string.page_stacked_signal_summary
        HyperGoSubPage.BATTERY_INFO -> R.string.page_battery_info_summary
        HyperGoSubPage.GESTURE_BAR -> R.string.page_gesture_bar_summary
        HyperGoSubPage.BACK_GESTURE -> R.string.page_back_gesture_summary
        HyperGoSubPage.AI_KEY -> R.string.page_ai_key_summary
        HyperGoSubPage.SMALL_SCREEN -> R.string.page_small_screen_summary
        HyperGoSubPage.FLOATING_WINDOWS -> R.string.page_floating_windows_summary
        HyperGoSubPage.HYPER_AI -> R.string.page_hyper_ai_summary
        HyperGoSubPage.HYPER_CONNECT -> R.string.page_hyper_connect_summary
        HyperGoSubPage.INSTALL -> R.string.page_install_summary
        HyperGoSubPage.PACKAGE_INSTALLER -> R.string.page_package_installer_summary
        HyperGoSubPage.FONT_WORKSHOP -> R.string.page_font_workshop_summary
        HyperGoSubPage.BACKGROUND -> R.string.page_background_summary
        HyperGoSubPage.SHARE_SEARCH -> R.string.page_share_search_summary
        HyperGoSubPage.SYSTEM_SETTINGS -> R.string.page_system_settings_summary
        HyperGoSubPage.MY_DEVICE -> R.string.page_my_device_summary
        else -> null
    }
