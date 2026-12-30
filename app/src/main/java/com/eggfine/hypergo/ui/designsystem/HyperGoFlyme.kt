package com.eggfine.hypergo.ui.designsystem

import android.content.Context
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.flymeui.FlymeActionSheet
import com.eggfine.flymeui.FlymeAppIcon
import com.eggfine.flymeui.FlymeColors
import com.eggfine.flymeui.FlymeCommand
import com.eggfine.flymeui.FlymeIcons
import com.eggfine.flymeui.FlymeMenuItem
import com.eggfine.flymeui.FlymeOrderSheet
import com.eggfine.flymeui.FlymePicker
import com.eggfine.flymeui.FlymePickerItem
import com.eggfine.flymeui.FlymeScaffold
import com.eggfine.flymeui.FlymeTexts
import com.eggfine.flymeui.FlymeTheme
import com.eggfine.flymeui.FlymeTimeSheet
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.data.InstalledApp
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.UiStyle
import java.io.File
import java.time.LocalTime
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// What stands between HyperGO and the components of flyme-ui, which know nothing of this app: its words, icons, apps and sounds.

/** Whether the shared settings look like Flyme here. */
internal val LocalFlymeControls = staticCompositionLocalOf { false }

private val Icons = FlymeIcons(
    back = R.drawable.flyme_back, more = R.drawable.flyme_more, next = R.drawable.flyme_next, choice = R.drawable.flyme_choice,
    chosen = R.drawable.flyme_single_choice, search = R.drawable.flyme_ic_search, clear = R.drawable.flyme_ic_cancel
)

/** Local to the Flyme settings. Shared pickers and sliders get the same blue, independent of wallpaper colours. */
@Composable
internal fun HyperGoFlymeTheme(content: @Composable () -> Unit) {
    if (LocalFlymeControls.current) {
        content()
        return
    }
    val dark = LocalIsDarkTheme.current
    val res = LocalResources.current
    // The same object may speak another language after a change of the settings.
    val texts = remember(res, LocalConfiguration.current) {
        FlymeTexts(
            ok = res.getString(R.string.ok), cancel = res.getString(R.string.cancel), back = res.getString(R.string.back),
            more = res.getString(R.string.fly_more), reset = res.getString(R.string.reset), clear = res.getString(R.string.clear),
            search = res.getString(R.string.search_apps), loading = res.getString(R.string.loading_apps),
            nothingFound = res.getString(R.string.no_matching_apps), selected = { res.getString(R.string.apps_selected, it) },
            moveUp = res.getString(R.string.move_up), moveDown = res.getString(R.string.move_down),
            hour = res.getString(R.string.time_hour), minute = res.getString(R.string.time_minute),
            customColor = res.getString(R.string.custom), hue = res.getString(R.string.color_hue),
            saturation = res.getString(R.string.color_saturation), brightness = res.getString(R.string.color_brightness),
            colorCode = res.getString(R.string.color_code), invalidColorCode = { res.getString(R.string.color_code_invalid, it) }
        )
    }
    val colors = remember(dark) {
        (if (dark) FlymeColors.Dark else FlymeColors.Light).run {
            HyperGoSemanticColors(
                pageBackground = pageBackground, cardSurface = cardSurface, primaryText = primaryText, secondaryText = secondaryText,
                accent = accent, onActiveContainer = accent, activeContainer = activeContainer, elevatedSurface = elevatedSurface,
                divider = divider
            )
        }
    }
    FlymeTheme(dark, Icons, texts, { Modifier.hyperGoSearchHighlight(LocalHighlightedItemTitle.current == it) }) {
        CompositionLocalProvider(LocalFlymeControls provides true, LocalHyperGoColors provides colors,
            LocalUiStyle provides UiStyle.NATIVE, content = content)
    }
}

/** A page of the topic, with what every page of HyperGO has in its menu. */
@Composable
internal fun HyperGoFlymeScaffold(
    title: String,
    back: () -> Unit,
    pin: (() -> Unit)?,
    pinned: Boolean,
    share: (() -> Unit)?,
    reset: (() -> Unit)?,
    restartTargets: List<RestartTarget>,
    restart: ((RestartTarget) -> Unit)?,
    bottom: (@Composable () -> Unit)?,
    content: @Composable (PaddingValues, Modifier) -> Unit
) = HyperGoFlymeTheme {
    var restarting by remember { mutableStateOf(false) }
    val actions = listOfNotNull(
        pin?.let { FlymeMenuItem(stringResource(if (pinned) R.string.unpin_from_home else R.string.pin_to_home), click = it) },
        share?.let { FlymeMenuItem(stringResource(R.string.share_page), click = it) },
        reset?.let { FlymeMenuItem(stringResource(R.string.reset_page), click = it) },
        if (restart == null || restartTargets.isEmpty()) null
        else FlymeMenuItem(stringResource(R.string.quick_restart)) { restarting = true }
    )
    FlymeScaffold(title, back, actions, bottom, content)
    if (restart != null) FlymeActionSheet(restarting, stringResource(R.string.quick_restart),
        restartTargets.map { FlymeMenuItem(stringResource(it.labelRes), it.needsConfirm) { restart(it) } }) { restarting = false }
}

/** The apps of this phone, with the icons of Flyme where there are some. */
@Composable
internal fun ColumnScope.HyperGoFlymeAppPicker(
    title: String, initial: List<String>, loading: Boolean, apps: List<InstalledApp>, multiple: Boolean,
    onManual: (List<String>) -> Unit, cancel: () -> Unit, confirm: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val notFound = stringResource(R.string.app_not_found_on_phone)
    val items = remember(apps, notFound) { apps.map { FlymePickerItem(it.packageName, it.label, showsKey = it.label == notFound) } }
    val icons by produceState(emptyMap<String, ByteArray>(), apps) {
        if (apps.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { themeIcons(context, apps.mapTo(hashSetOf()) { it.packageName }) }.getOrDefault(emptyMap())
        }
    }
    FlymePicker(title, items, initial, loading, multiple, cancel, confirm, { FlymeAppIcon(it, icons[it]) }) { chosen ->
        FlymeCommand(stringResource(R.string.enter_package_name)) { onManual(chosen) }
    }
}

/** Apps in the order in which they appear. */
@Composable
internal fun HyperGoFlymeAppOrder(show: Boolean, title: String, packages: List<String>, dismiss: () -> Unit, confirm: (List<String>) -> Unit) {
    val context = LocalContext.current
    FlymeOrderSheet(show, title, packages, dismiss, { InstalledApps.label(context, it) }, { FlymeAppIcon(it, size = 36.dp) }, confirm)
}

/** A time of the day. The wheels sound like those of Flyme once its sounds have been downloaded. */
@Composable
internal fun HyperGoFlymeTime(show: Boolean, title: String, start: LocalTime, dismiss: () -> Unit, confirm: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val tick = remember { File(FlymePack.SOUNDS.home(context), "sound_wheel.ogg") }
    FlymeTimeSheet(show, title, start, dismiss, tick, confirm)
}

/** The icons that Flyme drew for these packages, still compressed. There are none before they have been downloaded. */
internal fun themeIcons(context: Context, wanted: Set<String>): Map<String, ByteArray> {
    if (!FlymePack.ICONS.isHere(context)) return emptyMap()
    return ZipFile(FlymePack.ICONS.home(context)).use { zip ->
        wanted.mapNotNull(zip::getEntry).associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
    }
}
