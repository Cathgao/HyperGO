package com.eggfine.hypergo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.HyperGoNavEntryItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSystemIcons
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme

/** A row that opens [page] and shows how many settings behind it are in use. */
@Composable
internal fun PageEntry(
    page: HyperGoSubPage,
    activeCount: Int,
    summary: String? = null,
    onOpen: (HyperGoSubPage) -> Unit
) {
    HyperGoNavEntryItem(
        icon = page.icon,
        title = stringResource(page.titleRes),
        iconTint = page.iconTint(),
        trailingText = if (activeCount > 0) stringResource(R.string.active_count, activeCount) else null,
        accentTrailing = true,
        summary = summary,
        onClick = { onOpen(page) }
    )
}

internal val HyperGoSubPage.icon: ImageVector get() = look.icon

@Composable
internal fun HyperGoSubPage.iconTint(): Color = if (LocalIsDarkTheme.current) look.dark else look.light

private class PageLook(val icon: ImageVector, val light: Color, val dark: Color)

/** Icon and colour of a page, the same wherever it is listed. */
private val HyperGoSubPage.look: PageLook
    get() = when (this) {
        HyperGoSubPage.STATUS_BAR -> PageLook(HyperGoSystemIcons.StatusBarRow, Color(0xFF3482FF), Color(0xFF5C9DFF))
        HyperGoSubPage.LAYOUT -> PageLook(HyperGoSystemIcons.IconTuner, Color(0xFF7C4DFF), Color(0xFF9E7BFF))
        HyperGoSubPage.DUAL_ROW -> PageLook(HyperGoSystemIcons.TwoRows, Color(0xFF00ACC1), Color(0xFF4DD0E1))
        HyperGoSubPage.ICON_VISIBILITY -> PageLook(HyperGoSystemIcons.Eye, Color(0xFF3949AB), Color(0xFF7C92FF))
        HyperGoSubPage.ICON_ARRANGEMENT -> PageLook(HyperGoSystemIcons.Arrange, Color(0xFFFF7043), Color(0xFFFF9E80))
        HyperGoSubPage.CLOCK -> PageLook(HyperGoSystemIcons.Clock, Color(0xFF3482FF), Color(0xFF5C9DFF))
        HyperGoSubPage.FONT -> PageLook(HyperGoSystemIcons.FontLetter, Color(0xFFE91E63), Color(0xFFF06292))
        HyperGoSubPage.MOBILE -> PageLook(HyperGoSystemIcons.Cellular5G, Color(0xFF00B0FF), Color(0xFF40C4FF))
        HyperGoSubPage.STACKED_SIGNAL -> PageLook(HyperGoSystemIcons.StackedBars, Color(0xFF7C4DFF), Color(0xFF9E7BFF))
        HyperGoSubPage.NETWORK_TYPE -> PageLook(HyperGoSystemIcons.NetworkLabel, Color(0xFF0097A7), Color(0xFF4DD0E1))
        HyperGoSubPage.WIFI -> PageLook(HyperGoSystemIcons.Wifi, Color(0xFF2979FF), Color(0xFF5C9DFF))
        HyperGoSubPage.BATTERY -> PageLook(HyperGoSystemIcons.Battery, Color(0xFF18B96B), Color(0xFF3DDC84))
        HyperGoSubPage.BATTERY_INFO -> PageLook(HyperGoSystemIcons.Pulse, Color(0xFFFFB300), Color(0xFFFFD54F))
        HyperGoSubPage.NET_SPEED -> PageLook(HyperGoSystemIcons.NetSpeed, Color(0xFF00BFA5), Color(0xFF26D7BE))
        HyperGoSubPage.TAP_GESTURES -> PageLook(HyperGoSystemIcons.GestureNav, Color(0xFF00ACC1), Color(0xFF4DD0E1))

        HyperGoSubPage.HYPERISLAND -> PageLook(HyperGoSystemIcons.DynamicIsland, Color(0xFF8E24AA), Color(0xFFBA68C8))
        HyperGoSubPage.HOME_GESTURES -> PageLook(HyperGoSystemIcons.GestureNav, Color(0xFF00ACC1), Color(0xFF4DD0E1))
        HyperGoSubPage.NOTIF_CONTROL_CENTER -> PageLook(HyperGoSystemIcons.NotifControl, Color(0xFFF59E0B), Color(0xFFFFD54F))

        HyperGoSubPage.GESTURE_BAR -> PageLook(HyperGoSystemIcons.GestureBar, Color(0xFF3482FF), Color(0xFF5C9DFF))
        HyperGoSubPage.BACK_GESTURE -> PageLook(HyperGoSystemIcons.BackSwipe, Color(0xFF00BFA5), Color(0xFF26D7BE))
        HyperGoSubPage.RECENTS -> PageLook(HyperGoSystemIcons.RecentCards, Color(0xFF7C4DFF), Color(0xFF9E7BFF))
        HyperGoSubPage.FLOATING_WINDOWS -> PageLook(HyperGoSystemIcons.FloatingWindow, Color(0xFFFF7043), Color(0xFFFF9E80))

        HyperGoSubPage.AI_DEVICES,
        HyperGoSubPage.HYPER_AI -> PageLook(HyperGoSystemIcons.SparkleAi, Color(0xFF651FFF), Color(0xFF9E7BFF))
        HyperGoSubPage.BLUETOOTH_AUDIO -> PageLook(HyperGoSystemIcons.BluetoothAudio, Color(0xFF0288D1), Color(0xFF4FC3F7))
        HyperGoSubPage.HYPER_CONNECT -> PageLook(HyperGoSystemIcons.HyperConnectLink, Color(0xFF1E88E5), Color(0xFF64B5F6))
        HyperGoSubPage.CARWITH -> PageLook(HyperGoSystemIcons.CarWithWheel, Color(0xFF10B981), Color(0xFF4CE08A))
        HyperGoSubPage.REAR_DISPLAY -> PageLook(HyperGoSystemIcons.SubScreenRear, Color(0xFF9C27B0), Color(0xFFCE93D8))

        HyperGoSubPage.APPS -> PageLook(HyperGoSystemIcons.PackageInstaller, Color(0xFFFF6D00), Color(0xFFFF9E40))
        HyperGoSubPage.INSTALL -> PageLook(HyperGoSystemIcons.CorePatch, Color(0xFF7C4DFF), Color(0xFF9E7BFF))
        HyperGoSubPage.PACKAGE_INSTALLER -> PageLook(HyperGoSystemIcons.InstallTray, Color(0xFF18B96B), Color(0xFF3DDC84))
        HyperGoSubPage.ADS -> PageLook(HyperGoSystemIcons.Block, Color(0xFFF44336), Color(0xFFFF6E6E))
        HyperGoSubPage.APP_STORE -> PageLook(HyperGoSystemIcons.AppMarket, Color(0xFFFF6D00), Color(0xFFFF9E40))
        HyperGoSubPage.UPDATER -> PageLook(HyperGoSystemIcons.SystemUpdate, Color(0xFF2979FF), Color(0xFF5C9DFF))
        HyperGoSubPage.BROWSER -> PageLook(HyperGoSystemIcons.BrowserGlobe, Color(0xFF0097A7), Color(0xFF4DD0E1))
        HyperGoSubPage.FONT_WORKSHOP -> PageLook(HyperGoSystemIcons.FontBaseline, Color(0xFF7E57C2), Color(0xFFB39DDB))
        HyperGoSubPage.THEMES -> PageLook(HyperGoSystemIcons.ThemePalette, Color(0xFFE91E63), Color(0xFFF06292))

        HyperGoSubPage.PRIVACY,
        HyperGoSubPage.ANTI_FRAUD -> PageLook(HyperGoSystemIcons.AntiFraudShield, Color(0xFFF44336), Color(0xFFFF6E6E))
        HyperGoSubPage.PERMISSIONS -> PageLook(HyperGoSystemIcons.SecurityCenter, Color(0xFF00C853), Color(0xFF4CE08A))
        HyperGoSubPage.LOCK_PRIVACY -> PageLook(HyperGoSystemIcons.Lock, Color(0xFF3949AB), Color(0xFF7C92FF))

        HyperGoSubPage.DISPLAY_SOUND -> PageLook(HyperGoSystemIcons.DisplaySecurity, Color(0xFF5C6BC0), Color(0xFF8C9EFF))
        HyperGoSubPage.BACKGROUND -> PageLook(HyperGoSystemIcons.ThermalPerf, Color(0xFFFF7043), Color(0xFFFF9E80))
        HyperGoSubPage.WIRELESS_DEBUGGING -> PageLook(HyperGoSystemIcons.DiagnosticsTerminal, Color(0xFF009688), Color(0xFF4DB6AC))
        HyperGoSubPage.CALLS_MESSAGES -> PageLook(HyperGoSystemIcons.PhoneCall, Color(0xFF10B981), Color(0xFF4CE08A))
        HyperGoSubPage.SIM_NFC -> PageLook(HyperGoSystemIcons.SimModem, Color(0xFF3949AB), Color(0xFF7C92FF))
        HyperGoSubPage.KEYBOARD -> PageLook(HyperGoSystemIcons.ToolboxIme, Color(0xFF00897B), Color(0xFF80CBC4))
        HyperGoSubPage.FILES_BACKUP -> PageLook(HyperGoSystemIcons.FileStorage, Color(0xFFFFB300), Color(0xFFFFD54F))
        HyperGoSubPage.SHARE_SEARCH -> PageLook(HyperGoSystemIcons.ShareSearch, Color(0xFF0097A7), Color(0xFF4DD0E1))

        HyperGoSubPage.SYSTEM,
        HyperGoSubPage.SYSTEM_SETTINGS,
        HyperGoSubPage.SCOPE_HOT_RELOAD,
        HyperGoSubPage.DIAGNOSTICS_LOGS,
        HyperGoSubPage.MODIFIED -> PageLook(HyperGoSystemIcons.SettingsGear, Color(0xFF546E7A), Color(0xFF90A4AE))
    }
