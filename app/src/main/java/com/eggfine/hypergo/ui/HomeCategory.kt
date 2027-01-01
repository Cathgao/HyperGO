package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/**
 * The entries of the home page, in order. Each opens [page]: a list of its [subPages], one card per
 * group, or, when there are none, the settings themselves.
 */
enum class HomeCategory(
    val page: HyperGoSubPage,
    @StringRes val summaryRes: Int,
    val groups: List<List<HyperGoSubPage>> = emptyList()
) {
    STATUS_BAR(
        HyperGoSubPage.STATUS_BAR,
        R.string.category_status_bar_summary,
        listOf(
            listOf(
                HyperGoSubPage.LAYOUT,
                HyperGoSubPage.DUAL_ROW,
                HyperGoSubPage.FUSED_ICON,
                HyperGoSubPage.ICON_VISIBILITY,
                HyperGoSubPage.ICON_ARRANGEMENT,
                HyperGoSubPage.TAP_GESTURES
            ),
            listOf(
                HyperGoSubPage.CLOCK,
                HyperGoSubPage.FONT
            ),
            listOf(
                HyperGoSubPage.MOBILE,
                HyperGoSubPage.STACKED_SIGNAL,
                HyperGoSubPage.NETWORK_TYPE,
                HyperGoSubPage.WIFI,
                HyperGoSubPage.NET_SPEED
            ),
            listOf(
                HyperGoSubPage.BATTERY,
                HyperGoSubPage.BATTERY_INFO
            )
        )
    ),
    HYPERISLAND(HyperGoSubPage.HYPERISLAND, R.string.category_hyperisland_summary),
    HOME_GESTURES(
        HyperGoSubPage.HOME_GESTURES,
        R.string.category_home_gestures_summary,
        listOf(
            listOf(
                HyperGoSubPage.GESTURE_BAR,
                HyperGoSubPage.BACK_GESTURE,
                HyperGoSubPage.AI_KEY,
                HyperGoSubPage.SMALL_SCREEN,
                HyperGoSubPage.RECENTS,
                HyperGoSubPage.FLOATING_WINDOWS,
                HyperGoSubPage.HOME_ICONS
            )
        )
    ),
    NOTIF_CONTROL_CENTER(HyperGoSubPage.NOTIF_CONTROL_CENTER, R.string.category_notifications_summary),
    FLYME(HyperGoSubPage.FLYME, R.string.category_flyme_summary),
    AI_DEVICES(
        HyperGoSubPage.AI_DEVICES,
        R.string.category_ai_devices_summary,
        listOf(
            listOf(
                HyperGoSubPage.HYPER_AI,
                HyperGoSubPage.BLUETOOTH_AUDIO,
                HyperGoSubPage.HYPER_CONNECT,
                HyperGoSubPage.CARWITH,
                HyperGoSubPage.REAR_DISPLAY
            )
        )
    ),
    APPS(
        HyperGoSubPage.APPS,
        R.string.category_apps_summary,
        listOf(
            listOf(
                HyperGoSubPage.INSTALL,
                HyperGoSubPage.PACKAGE_INSTALLER,
                HyperGoSubPage.ADS,
                HyperGoSubPage.APP_STORE,
                HyperGoSubPage.UPDATER,
                HyperGoSubPage.BROWSER,
                HyperGoSubPage.THEMES,
                HyperGoSubPage.FONT_WORKSHOP
            )
        )
    ),
    PRIVACY(
        HyperGoSubPage.PRIVACY,
        R.string.category_privacy_summary,
        listOf(
            listOf(
                HyperGoSubPage.ANTI_FRAUD,
                HyperGoSubPage.PERMISSIONS,
                HyperGoSubPage.LOCK_PRIVACY
            )
        )
    ),
    SYSTEM(
        HyperGoSubPage.SYSTEM,
        R.string.category_system_summary,
        listOf(
            listOf(
                HyperGoSubPage.DISPLAY_SOUND,
                HyperGoSubPage.BACKGROUND,
                HyperGoSubPage.WIRELESS_DEBUGGING,
                HyperGoSubPage.CALLS_MESSAGES,
                HyperGoSubPage.SIM_NFC,
                HyperGoSubPage.KEYBOARD,
                HyperGoSubPage.FILES_BACKUP,
                HyperGoSubPage.SHARE_SEARCH,
                HyperGoSubPage.SYSTEM_SETTINGS,
                HyperGoSubPage.MY_DEVICE
            )
        )
    );

    val subPages: List<HyperGoSubPage> = groups.flatten()

    companion object {
        /** Pages inside a category. It takes more than one tap to get to them from the home page. */
        val innerPages: Set<HyperGoSubPage> = entries.flatMap { it.subPages }.toSet()

        /**
         * Every page that has settings of the module. Each can be pinned as a whole and counts as recently used.
         * [HyperGoSubPage.FLYME_ALIVE_ALL] is the rest of a list and has the name of the page that it goes on from.
         */
        val settingPages: Set<HyperGoSubPage> = innerPages + entries.filter { it.subPages.isEmpty() }.map { it.page } +
            HyperGoSubPage.CC_LAYOUT + HyperGoSubPage.entries.filter { it.flymeDetail } - HyperGoSubPage.FLYME_ALIVE_ALL

        /** The page that leads to [page], or `null` for what is on a tab. */
        fun parentOf(page: HyperGoSubPage): HyperGoSubPage? = when (page) {
            HyperGoSubPage.CC_LAYOUT -> HyperGoSubPage.NOTIF_CONTROL_CENTER
            HyperGoSubPage.FLYME_ALIVE_ALL, HyperGoSubPage.FLYME_ALIVE_AUTO -> HyperGoSubPage.FLYME_ALIVE
            HyperGoSubPage.FLYME_TONE_MESSAGE, HyperGoSubPage.FLYME_TONE_MAIL,
            HyperGoSubPage.FLYME_TONE_CALENDAR, HyperGoSubPage.FLYME_TONE_OTHER -> HyperGoSubPage.FLYME_TONES
            else -> if (page.flymeDetail) HyperGoSubPage.FLYME else entries.firstOrNull { page in it.subPages }?.page
        }
    }
}
