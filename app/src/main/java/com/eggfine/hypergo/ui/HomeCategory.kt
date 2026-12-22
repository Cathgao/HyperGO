package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/**
 * The entries of the home page, in order. Each opens [page]: a list of its [subPages], or, when
 * there are none, the settings themselves.
 */
enum class HomeCategory(
    val page: HyperGoSubPage,
    @StringRes val summaryRes: Int,
    val subPages: List<HyperGoSubPage> = emptyList()
) {
    STATUS_BAR(
        HyperGoSubPage.STATUS_BAR,
        R.string.category_status_bar_summary,
        listOf(
            HyperGoSubPage.LAYOUT,
            HyperGoSubPage.CLOCK_FONT,
            HyperGoSubPage.MOBILE,
            HyperGoSubPage.WIFI,
            HyperGoSubPage.BATTERY,
            HyperGoSubPage.NET_SPEED,
            HyperGoSubPage.TAP_GESTURES
        )
    ),
    HYPERISLAND(HyperGoSubPage.HYPERISLAND, R.string.category_hyperisland_summary),
    HOME_GESTURES(HyperGoSubPage.HOME_GESTURES, R.string.category_home_gestures_summary),
    NOTIF_CONTROL_CENTER(HyperGoSubPage.NOTIF_CONTROL_CENTER, R.string.category_notifications_summary),
    AI_DEVICES(
        HyperGoSubPage.AI_DEVICES,
        R.string.category_ai_devices_summary,
        listOf(
            HyperGoSubPage.HYPER_AI,
            HyperGoSubPage.BLUETOOTH_AUDIO,
            HyperGoSubPage.HYPER_CONNECT,
            HyperGoSubPage.CARWITH,
            HyperGoSubPage.REAR_DISPLAY
        )
    ),
    APPS(
        HyperGoSubPage.APPS,
        R.string.category_apps_summary,
        listOf(
            HyperGoSubPage.INSTALL,
            HyperGoSubPage.ADS,
            HyperGoSubPage.APP_STORE,
            HyperGoSubPage.UPDATER,
            HyperGoSubPage.BROWSER,
            HyperGoSubPage.THEMES
        )
    ),
    PRIVACY(
        HyperGoSubPage.PRIVACY,
        R.string.category_privacy_summary,
        listOf(
            HyperGoSubPage.ANTI_FRAUD,
            HyperGoSubPage.PERMISSIONS,
            HyperGoSubPage.LOCK_PRIVACY
        )
    ),
    SYSTEM(
        HyperGoSubPage.SYSTEM,
        R.string.category_system_summary,
        listOf(
            HyperGoSubPage.DISPLAY_SOUND,
            HyperGoSubPage.BACKGROUND,
            HyperGoSubPage.WIRELESS_DEBUGGING,
            HyperGoSubPage.CALLS_MESSAGES,
            HyperGoSubPage.SIM_NFC,
            HyperGoSubPage.KEYBOARD,
            HyperGoSubPage.FILES_BACKUP,
            HyperGoSubPage.SHARE_SEARCH,
            HyperGoSubPage.SYSTEM_SETTINGS
        )
    )
}
