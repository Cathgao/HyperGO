package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.All
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Battery
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.Camera2
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.Desktop
import top.yukonga.miuix.kmp.icon.symbol.DisplayBrightness
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Music2
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.SignalStrength
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Wlan
import top.yukonga.miuix.kmp.symbol.toImageVector

/** The Miuix symbols HyperGO uses. `toImageVector` builds a new image each time, so keep one of each. */
internal object HyperGoMiuixIcons {
    val All: ImageVector by lazy { MiuixIcons.Symbol.All.toImageVector() }
    val Back: ImageVector by lazy { MiuixIcons.Symbol.Back.toImageVector() }
    val Backward: ImageVector by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }
    val Battery: ImageVector by lazy { MiuixIcons.Symbol.Battery.toImageVector() }
    val Bluetooth: ImageVector by lazy { MiuixIcons.Symbol.Bluetooth.toImageVector() }
    val Brightness: ImageVector by lazy { MiuixIcons.Symbol.DisplayBrightness.toImageVector() }
    val Camera: ImageVector by lazy { MiuixIcons.Symbol.Camera2.toImageVector() }
    val Close: ImageVector by lazy { MiuixIcons.Symbol.Close1.toImageVector() }
    val Compass: ImageVector by lazy { MiuixIcons.Symbol.Compass.toImageVector() }
    val Forward: ImageVector by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }
    val GridView: ImageVector by lazy { MiuixIcons.Symbol.GridView.toImageVector() }
    val Home: ImageVector by lazy { MiuixIcons.Symbol.Desktop.toImageVector() }
    val HomeFilled: ImageVector by lazy { MiuixIcons.Symbol.HomeScreen.toImageVector() }
    val Info: ImageVector by lazy { MiuixIcons.Symbol.Info.toImageVector() }
    val Messages: ImageVector by lazy { MiuixIcons.Symbol.Messages.toImageVector() }
    val Music: ImageVector by lazy { MiuixIcons.Symbol.Music2.toImageVector() }
    val Phone: ImageVector by lazy { MiuixIcons.Symbol.Phone.toImageVector() }
    val Pin: ImageVector by lazy { MiuixIcons.Symbol.Pin.toImageVector() }
    val Refresh: ImageVector by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }
    val Share: ImageVector by lazy { MiuixIcons.Symbol.Share.toImageVector() }
    val Reset: ImageVector by lazy { MiuixIcons.Symbol.Reset.toImageVector() }
    val Search: ImageVector by lazy { MiuixIcons.Symbol.Search.toImageVector() }
    val Settings: ImageVector by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val SettingsFilled: ImageVector by lazy { MiuixIcons.Symbol.AppSettings.toImageVector() }
    val SignalStrength: ImageVector by lazy { MiuixIcons.Symbol.SignalStrength.toImageVector() }
    val Sort: ImageVector by lazy { MiuixIcons.Symbol.Sort1.toImageVector() }
    val Tune: ImageVector by lazy { MiuixIcons.Symbol.Tune.toImageVector() }
    val Wlan: ImageVector by lazy { MiuixIcons.Symbol.Wlan.toImageVector() }

    /** Miuix has no filled version of this one. */
    val InfoFilled: ImageVector by lazy { MiuixIcons.Symbol.Info.toImageVector(weight = 700f) }

    /** Points up once turned by [MOVE_ROTATION]. Miuix has no plain up and down arrows. */
    val MoveUp: ImageVector by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }

    /** Points down once turned by [MOVE_ROTATION]. */
    val MoveDown: ImageVector by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }

    const val MOVE_ROTATION = 90f
}
