package com.eggfine.hypergo.ui.designsystem

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.symbol.toImageVector

/** The Miuix symbols HyperGO uses. `toImageVector` builds a new image each time, so keep one of each. */
internal object HyperGoMiuixIcons {
    val Back: ImageVector by lazy { MiuixIcons.Symbol.Back.toImageVector() }
    val Close: ImageVector by lazy { MiuixIcons.Symbol.Close1.toImageVector() }
    val GridView: ImageVector by lazy { MiuixIcons.Symbol.GridView.toImageVector() }
    val Info: ImageVector by lazy { MiuixIcons.Symbol.Info.toImageVector() }
    val Pin: ImageVector by lazy { MiuixIcons.Symbol.Pin.toImageVector() }
    val Refresh: ImageVector by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }
    val Reset: ImageVector by lazy { MiuixIcons.Symbol.Reset.toImageVector() }
    val Settings: ImageVector by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val Sort: ImageVector by lazy { MiuixIcons.Symbol.Sort1.toImageVector() }
    val Tune: ImageVector by lazy { MiuixIcons.Symbol.Tune.toImageVector() }

    /** Points up once turned by [MOVE_ROTATION]. Miuix has no plain up and down arrows. */
    val MoveUp: ImageVector by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }

    /** Points down once turned by [MOVE_ROTATION]. */
    val MoveDown: ImageVector by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }

    const val MOVE_ROTATION = 90f
}
