package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.All
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.CameraFill
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Home
import top.yukonga.miuix.kmp.icon.symbol.HomeFill
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.MessagesFill
import top.yukonga.miuix.kmp.icon.symbol.MusicNote
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.SettingsFill
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Sort
import top.yukonga.miuix.kmp.icon.symbol.SunFill
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Wlan
import top.yukonga.miuix.kmp.symbol.toImageVector

/** The Miuix symbols HyperGO uses. `toImageVector` builds a new image each time, so keep one of each. */
internal object HyperGoMiuixIcons {
    val All: ImageVector by lazy { MiuixIcons.Symbol.All.toImageVector() }
    val Back: ImageVector by lazy { MiuixIcons.Symbol.Back.toImageVector() }
    val Backward: ImageVector by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }
    val Bluetooth: ImageVector by lazy { MiuixIcons.Symbol.Bluetooth.toImageVector() }
    val Brightness: ImageVector by lazy { MiuixIcons.Symbol.SunFill.toImageVector() }
    val Camera: ImageVector by lazy { MiuixIcons.Symbol.CameraFill.toImageVector() }
    val Close: ImageVector by lazy { MiuixIcons.Symbol.Close.toImageVector() }
    val Compass: ImageVector by lazy { MiuixIcons.Symbol.Compass.toImageVector() }
    val Forward: ImageVector by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }
    val GridView: ImageVector by lazy { MiuixIcons.Symbol.GridView.toImageVector() }
    val Home: ImageVector by lazy { MiuixIcons.Symbol.Home.toImageVector() }
    val HomeFilled: ImageVector by lazy { MiuixIcons.Symbol.HomeFill.toImageVector() }
    val Info: ImageVector by lazy { MiuixIcons.Symbol.Info.toImageVector() }
    val Messages: ImageVector by lazy { MiuixIcons.Symbol.MessagesFill.toImageVector() }
    val Music: ImageVector by lazy { MiuixIcons.Symbol.MusicNote.toImageVector() }
    val Phone: ImageVector by lazy { MiuixIcons.Symbol.Phone.toImageVector() }
    val Pin: ImageVector by lazy { MiuixIcons.Symbol.Pin.toImageVector() }
    val Refresh: ImageVector by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }
    val Share: ImageVector by lazy { MiuixIcons.Symbol.Share.toImageVector() }
    val Reset: ImageVector by lazy { MiuixIcons.Symbol.Reset.toImageVector() }
    val Search: ImageVector by lazy { MiuixIcons.Symbol.Search.toImageVector() }
    val Settings: ImageVector by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val SettingsFilled: ImageVector by lazy { MiuixIcons.Symbol.SettingsFill.toImageVector() }
    val Sort: ImageVector by lazy { MiuixIcons.Symbol.Sort.toImageVector() }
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
