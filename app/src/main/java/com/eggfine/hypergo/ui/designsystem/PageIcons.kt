package com.eggfine.hypergo.ui.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.HorizontalSplit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalMall
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StackedBarChart
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WebAsset
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HyperGoSubPage
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Activity
import top.yukonga.miuix.kmp.icon.symbol.Address
import top.yukonga.miuix.kmp.icon.symbol.AllSdCardData
import top.yukonga.miuix.kmp.icon.symbol.ArrowUp
import top.yukonga.miuix.kmp.icon.symbol.BatteryFill
import top.yukonga.miuix.kmp.icon.symbol.BluetoothHeadphones
import top.yukonga.miuix.kmp.icon.symbol.Car
import top.yukonga.miuix.kmp.icon.symbol.ClockFill
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.ConnectionSpeed
import top.yukonga.miuix.kmp.icon.symbol.ControlCenter
import top.yukonga.miuix.kmp.icon.symbol.Custom
import top.yukonga.miuix.kmp.icon.symbol.Device
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.EditSelection
import top.yukonga.miuix.kmp.icon.symbol.FileDownloads
import top.yukonga.miuix.kmp.icon.symbol.FolderFill
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HapticIntensity
import top.yukonga.miuix.kmp.icon.symbol.HighRiskCall
import top.yukonga.miuix.kmp.icon.symbol.HomeFill
import top.yukonga.miuix.kmp.icon.symbol.Hotspot
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Keyboard
import top.yukonga.miuix.kmp.icon.symbol.LockFill
import top.yukonga.miuix.kmp.icon.symbol.MobileNetwork
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.icon.symbol.NotificationsStatusBar
import top.yukonga.miuix.kmp.icon.symbol.OuterScreenApps
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.PhoneBackupRestore
import top.yukonga.miuix.kmp.icon.symbol.Promotions
import top.yukonga.miuix.kmp.icon.symbol.RearScreen
import top.yukonga.miuix.kmp.icon.symbol.RecentTasks
import top.yukonga.miuix.kmp.icon.symbol.RepairMode
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Rocket
import top.yukonga.miuix.kmp.icon.symbol.ScreenSize
import top.yukonga.miuix.kmp.icon.symbol.SecurityBolt
import top.yukonga.miuix.kmp.icon.symbol.SecurityCheckFill
import top.yukonga.miuix.kmp.icon.symbol.SettingsFill
import top.yukonga.miuix.kmp.icon.symbol.ShowFill
import top.yukonga.miuix.kmp.icon.symbol.SignalStrength
import top.yukonga.miuix.kmp.icon.symbol.SmallWindow
import top.yukonga.miuix.kmp.icon.symbol.SmallWindowFold
import top.yukonga.miuix.kmp.icon.symbol.Sort
import top.yukonga.miuix.kmp.icon.symbol.SplitScreenVertical
import top.yukonga.miuix.kmp.icon.symbol.StoreFill
import top.yukonga.miuix.kmp.icon.symbol.SunFill
import top.yukonga.miuix.kmp.icon.symbol.SuperXiaoAi
import top.yukonga.miuix.kmp.icon.symbol.SystemPersonalization
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.TopNavigation
import top.yukonga.miuix.kmp.icon.symbol.Unlock
import top.yukonga.miuix.kmp.icon.symbol.Wlan
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/** The icon of a page, the same wherever it is listed: a symbol of HyperOS, or one of Material. */
internal val HyperGoSubPage.icon: ImageVector
    @Composable get() = when (LocalUiStyle.current) {
        UiStyle.MIUIX -> miuixIcons.getOrPut(this) { symbol.toImageVector() }
        UiStyle.NATIVE -> materialIcon
    }

/** The icon of the presets, the same as in the bar of the features tab. */
internal val presetsIcon: ImageVector
    @Composable get() = when (LocalUiStyle.current) {
        UiStyle.MIUIX -> HyperGoMiuixIcons.Tune
        UiStyle.NATIVE -> Icons.Rounded.Tune
    }

// `toImageVector` builds a new image each time.
private val miuixIcons = mutableMapOf<HyperGoSubPage, ImageVector>()

private val HyperGoSubPage.symbol: VariableSymbol
    get() = when (this) {
        HyperGoSubPage.STATUS_BAR -> MiuixIcons.Symbol.NotificationsStatusBar
        HyperGoSubPage.LAYOUT -> MiuixIcons.Symbol.ScreenSize
        HyperGoSubPage.DUAL_ROW -> MiuixIcons.Symbol.SplitScreenVertical
        HyperGoSubPage.FUSED_ICON -> MiuixIcons.Symbol.BatteryFill
        HyperGoSubPage.ICON_VISIBILITY -> MiuixIcons.Symbol.ShowFill
        HyperGoSubPage.ICON_ARRANGEMENT -> MiuixIcons.Symbol.Sort
        HyperGoSubPage.TAP_GESTURES -> MiuixIcons.Symbol.HapticIntensity
        HyperGoSubPage.CLOCK -> MiuixIcons.Symbol.ClockFill
        HyperGoSubPage.FONT -> MiuixIcons.Symbol.EditSelection
        HyperGoSubPage.MOBILE -> MiuixIcons.Symbol.SignalStrength
        HyperGoSubPage.STACKED_SIGNAL -> MiuixIcons.Symbol.DigitalStatistics
        HyperGoSubPage.NETWORK_TYPE -> MiuixIcons.Symbol.MobileNetwork
        HyperGoSubPage.WIFI -> MiuixIcons.Symbol.Wlan
        HyperGoSubPage.NET_SPEED -> MiuixIcons.Symbol.ConnectionSpeed
        HyperGoSubPage.BATTERY -> MiuixIcons.Symbol.BatteryFill
        HyperGoSubPage.BATTERY_INFO -> MiuixIcons.Symbol.Activity
        HyperGoSubPage.HYPERISLAND -> MiuixIcons.Symbol.TopNavigation
        HyperGoSubPage.HOME_GESTURES -> MiuixIcons.Symbol.HomeFill
        HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.CC_LAYOUT -> MiuixIcons.Symbol.ControlCenter
        HyperGoSubPage.GESTURE_BAR -> MiuixIcons.Symbol.PhoneBackupRestore
        HyperGoSubPage.FLYME, HyperGoSubPage.FLYME_MBACK, HyperGoSubPage.FLYME_HOVER,
        HyperGoSubPage.FLYME_INDEX, HyperGoSubPage.FLYME_CORNER, HyperGoSubPage.FLYME_LIGHT,
        HyperGoSubPage.FLYME_WINDOWS, HyperGoSubPage.FLYME_STYLE, HyperGoSubPage.FLYME_ALIVE,
        HyperGoSubPage.FLYME_ALIVE_ALL, HyperGoSubPage.FLYME_ALIVE_AUTO, HyperGoSubPage.FLYME_ICONS, HyperGoSubPage.FLYME_RINGS, HyperGoSubPage.FLYME_TONES,
        HyperGoSubPage.FLYME_TONE_MESSAGE, HyperGoSubPage.FLYME_TONE_MAIL, HyperGoSubPage.FLYME_TONE_CALENDAR, HyperGoSubPage.FLYME_TONE_OTHER,
        HyperGoSubPage.FLYME_SHADE, HyperGoSubPage.FLYME_CC -> MiuixIcons.Symbol.Compass
        HyperGoSubPage.BACK_GESTURE -> MiuixIcons.Symbol.Reset
        HyperGoSubPage.SMALL_SCREEN -> MiuixIcons.Symbol.SmallWindowFold
        HyperGoSubPage.RECENTS -> MiuixIcons.Symbol.RecentTasks
        HyperGoSubPage.FLOATING_WINDOWS -> MiuixIcons.Symbol.SmallWindow
        HyperGoSubPage.HOME_ICONS -> MiuixIcons.Symbol.GridView
        HyperGoSubPage.AI_DEVICES,
        HyperGoSubPage.AI_KEY,
        HyperGoSubPage.HYPER_AI -> MiuixIcons.Symbol.SuperXiaoAi
        HyperGoSubPage.BLUETOOTH_AUDIO -> MiuixIcons.Symbol.BluetoothHeadphones
        HyperGoSubPage.HYPER_CONNECT -> MiuixIcons.Symbol.Device
        HyperGoSubPage.CARWITH -> MiuixIcons.Symbol.Car
        HyperGoSubPage.REAR_DISPLAY -> MiuixIcons.Symbol.RearScreen
        HyperGoSubPage.APPS -> MiuixIcons.Symbol.OuterScreenApps
        HyperGoSubPage.INSTALL -> MiuixIcons.Symbol.Unlock
        HyperGoSubPage.PACKAGE_INSTALLER -> MiuixIcons.Symbol.FileDownloads
        HyperGoSubPage.ADS -> MiuixIcons.Symbol.Promotions
        HyperGoSubPage.APP_STORE -> MiuixIcons.Symbol.StoreFill
        HyperGoSubPage.UPDATER -> MiuixIcons.Symbol.ArrowUp
        HyperGoSubPage.BROWSER -> MiuixIcons.Symbol.Compass
        HyperGoSubPage.THEMES -> MiuixIcons.Symbol.SystemPersonalization
        HyperGoSubPage.FONT_WORKSHOP -> MiuixIcons.Symbol.Custom
        HyperGoSubPage.PRIVACY -> MiuixIcons.Symbol.SecurityCheckFill
        HyperGoSubPage.ANTI_FRAUD -> MiuixIcons.Symbol.HighRiskCall
        HyperGoSubPage.PERMISSIONS -> MiuixIcons.Symbol.Key
        HyperGoSubPage.LOCK_PRIVACY -> MiuixIcons.Symbol.LockFill
        HyperGoSubPage.SYSTEM,
        HyperGoSubPage.SYSTEM_SETTINGS -> MiuixIcons.Symbol.SettingsFill
        HyperGoSubPage.MY_DEVICE -> MiuixIcons.Symbol.Phone
        HyperGoSubPage.DISPLAY_SOUND -> MiuixIcons.Symbol.SunFill
        HyperGoSubPage.BACKGROUND -> MiuixIcons.Symbol.Rocket
        HyperGoSubPage.WIRELESS_DEBUGGING -> MiuixIcons.Symbol.HtmlViewer
        HyperGoSubPage.CALLS_MESSAGES -> MiuixIcons.Symbol.Phone
        HyperGoSubPage.SIM_NFC -> MiuixIcons.Symbol.AllSdCardData
        HyperGoSubPage.KEYBOARD -> MiuixIcons.Symbol.Keyboard
        HyperGoSubPage.FILES_BACKUP -> MiuixIcons.Symbol.FolderFill
        HyperGoSubPage.SHARE_SEARCH -> MiuixIcons.Symbol.Address
        HyperGoSubPage.SCOPE_HOT_RELOAD -> MiuixIcons.Symbol.Hotspot
        HyperGoSubPage.DIAGNOSTICS_LOGS, HyperGoSubPage.FULL_LOG, HyperGoSubPage.ADVANCED_TOOLS,
        HyperGoSubPage.SHARE_SETTINGS, HyperGoSubPage.IMPORT_SETTINGS -> MiuixIcons.Symbol.SecurityBolt
        HyperGoSubPage.MODIFIED -> MiuixIcons.Symbol.RepairMode
        HyperGoSubPage.ANNOUNCEMENTS -> MiuixIcons.Symbol.Notifications
        HyperGoSubPage.APPEARANCE, HyperGoSubPage.LIGHT_WORKSHOP -> MiuixIcons.Symbol.Theme
    }

private val HyperGoSubPage.materialIcon: ImageVector
    get() = when (this) {
        HyperGoSubPage.STATUS_BAR -> Icons.Rounded.WebAsset
        HyperGoSubPage.LAYOUT -> Icons.Rounded.AspectRatio
        HyperGoSubPage.DUAL_ROW -> Icons.Rounded.HorizontalSplit
        HyperGoSubPage.FUSED_ICON -> Icons.Rounded.BatteryFull
        HyperGoSubPage.ICON_VISIBILITY -> Icons.Rounded.Visibility
        HyperGoSubPage.ICON_ARRANGEMENT -> Icons.Rounded.SwapVert
        HyperGoSubPage.TAP_GESTURES -> Icons.Rounded.TouchApp
        HyperGoSubPage.CLOCK -> Icons.Rounded.Schedule
        HyperGoSubPage.FONT -> Icons.Rounded.TextFields
        HyperGoSubPage.MOBILE -> Icons.Rounded.SignalCellularAlt
        HyperGoSubPage.STACKED_SIGNAL -> Icons.Rounded.StackedBarChart
        HyperGoSubPage.NETWORK_TYPE -> Icons.Rounded.NetworkCell
        HyperGoSubPage.WIFI -> Icons.Rounded.Wifi
        HyperGoSubPage.NET_SPEED -> Icons.Rounded.Speed
        HyperGoSubPage.BATTERY -> Icons.Rounded.BatteryFull
        HyperGoSubPage.BATTERY_INFO -> Icons.Rounded.Bolt
        HyperGoSubPage.HYPERISLAND -> Icons.Rounded.PictureInPictureAlt
        HyperGoSubPage.HOME_GESTURES -> Icons.Rounded.Swipe
        HyperGoSubPage.NOTIF_CONTROL_CENTER, HyperGoSubPage.CC_LAYOUT -> Icons.Rounded.Notifications
        HyperGoSubPage.GESTURE_BAR -> Icons.Rounded.Smartphone
        HyperGoSubPage.FLYME, HyperGoSubPage.FLYME_MBACK, HyperGoSubPage.FLYME_HOVER,
        HyperGoSubPage.FLYME_INDEX, HyperGoSubPage.FLYME_CORNER, HyperGoSubPage.FLYME_LIGHT,
        HyperGoSubPage.FLYME_WINDOWS, HyperGoSubPage.FLYME_STYLE, HyperGoSubPage.FLYME_ALIVE,
        HyperGoSubPage.FLYME_ALIVE_ALL, HyperGoSubPage.FLYME_ALIVE_AUTO, HyperGoSubPage.FLYME_ICONS, HyperGoSubPage.FLYME_RINGS, HyperGoSubPage.FLYME_TONES,
        HyperGoSubPage.FLYME_TONE_MESSAGE, HyperGoSubPage.FLYME_TONE_MAIL, HyperGoSubPage.FLYME_TONE_CALENDAR, HyperGoSubPage.FLYME_TONE_OTHER,
        HyperGoSubPage.FLYME_SHADE, HyperGoSubPage.FLYME_CC -> Icons.Rounded.TouchApp
        HyperGoSubPage.BACK_GESTURE -> Icons.Rounded.SwipeLeft
        HyperGoSubPage.AI_KEY -> Icons.Rounded.SmartButton
        HyperGoSubPage.SMALL_SCREEN -> Icons.Rounded.PictureInPicture
        HyperGoSubPage.RECENTS -> Icons.Rounded.ViewCarousel
        HyperGoSubPage.FLOATING_WINDOWS -> Icons.Rounded.PictureInPicture
        HyperGoSubPage.HOME_ICONS -> Icons.Rounded.GridView
        HyperGoSubPage.AI_DEVICES -> Icons.Rounded.Devices
        HyperGoSubPage.HYPER_AI -> Icons.Rounded.SmartToy
        HyperGoSubPage.BLUETOOTH_AUDIO -> Icons.Rounded.Headphones
        HyperGoSubPage.HYPER_CONNECT -> Icons.Rounded.CastConnected
        HyperGoSubPage.CARWITH -> Icons.Rounded.DirectionsCar
        HyperGoSubPage.REAR_DISPLAY -> Icons.Rounded.FlipToBack
        HyperGoSubPage.APPS -> Icons.Rounded.Apps
        HyperGoSubPage.INSTALL -> Icons.Rounded.LockOpen
        HyperGoSubPage.PACKAGE_INSTALLER -> Icons.Rounded.InstallMobile
        HyperGoSubPage.ADS -> Icons.Rounded.Block
        HyperGoSubPage.APP_STORE -> Icons.Rounded.LocalMall
        HyperGoSubPage.UPDATER -> Icons.Rounded.SystemUpdate
        HyperGoSubPage.BROWSER -> Icons.Rounded.Explore
        HyperGoSubPage.THEMES,
        HyperGoSubPage.APPEARANCE, HyperGoSubPage.LIGHT_WORKSHOP -> Icons.Rounded.Palette
        HyperGoSubPage.FONT_WORKSHOP -> Icons.Rounded.FontDownload
        HyperGoSubPage.PRIVACY -> Icons.Rounded.Shield
        HyperGoSubPage.ANTI_FRAUD -> Icons.Rounded.GppMaybe
        HyperGoSubPage.PERMISSIONS -> Icons.Rounded.VpnKey
        HyperGoSubPage.LOCK_PRIVACY -> Icons.Rounded.Lock
        HyperGoSubPage.SYSTEM,
        HyperGoSubPage.SYSTEM_SETTINGS -> Icons.Rounded.Settings
        HyperGoSubPage.MY_DEVICE -> Icons.Rounded.Smartphone
        HyperGoSubPage.DISPLAY_SOUND -> Icons.Rounded.LightMode
        HyperGoSubPage.BACKGROUND -> Icons.Rounded.RocketLaunch
        HyperGoSubPage.WIRELESS_DEBUGGING -> Icons.Rounded.Terminal
        HyperGoSubPage.CALLS_MESSAGES -> Icons.Rounded.Call
        HyperGoSubPage.SIM_NFC -> Icons.Rounded.SimCard
        HyperGoSubPage.KEYBOARD -> Icons.Rounded.Keyboard
        HyperGoSubPage.FILES_BACKUP -> Icons.Rounded.Folder
        HyperGoSubPage.SHARE_SEARCH -> Icons.Rounded.Share
        HyperGoSubPage.SCOPE_HOT_RELOAD -> Icons.Rounded.Hub
        HyperGoSubPage.DIAGNOSTICS_LOGS, HyperGoSubPage.FULL_LOG, HyperGoSubPage.ADVANCED_TOOLS,
        HyperGoSubPage.SHARE_SETTINGS, HyperGoSubPage.IMPORT_SETTINGS -> Icons.Rounded.HealthAndSafety
        HyperGoSubPage.MODIFIED -> Icons.Rounded.Tune
        HyperGoSubPage.ANNOUNCEMENTS -> Icons.Rounded.Campaign
    }
