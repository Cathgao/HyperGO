package com.eggfine.hypergo.ui.designsystem

import android.content.Context
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.FlymeActionSheet
import com.eggfine.flymex.FlymeAppIcon
import com.eggfine.flymex.FlymeColors
import com.eggfine.flymex.FlymeCommand
import com.eggfine.flymex.FlymeMenuItem
import com.eggfine.flymex.FlymeOrderSheet
import com.eggfine.flymex.FlymePicker
import com.eggfine.flymex.FlymePickerItem
import com.eggfine.flymex.FlymeScaffold
import com.eggfine.flymex.FlymeSection
import com.eggfine.flymex.FlymeTexts
import com.eggfine.flymex.FlymeTheme
import com.eggfine.flymex.FlymeTimeSheet
import com.eggfine.flymex.rememberFlymeTick
import com.eggfine.flymex.rememberFlymeToast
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

// What stands between HyperGO and the components of FlymeX, which know nothing of this app: its words, apps, sounds and Material colours.

/** Whether the shared settings look like Flyme here. */
internal val LocalFlymeControls = staticCompositionLocalOf { false }

/** FlymeX does without Material. What this app adds to its pages from there takes the same colours. */
private fun materialColors(colors: FlymeColors) = with(colors) {
    (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = accent, onPrimary = Color.White, secondary = accent, background = pageBackground,
        surface = cardSurface, onSurface = primaryText, onSurfaceVariant = secondaryText,
        surfaceContainer = cardSurface, surfaceContainerHigh = cardSurface, secondaryContainer = activeContainer,
        primaryContainer = activeContainer, onPrimaryContainer = accent, surfaceVariant = elevatedSurface,
        outlineVariant = divider, surfaceTint = Color.Transparent
    )
}

/** Material spaces the letters of its texts out, FlymeX does not. The first of these is that of any text without a style. */
private val PlainTypography = Typography().run {
    fun TextStyle.plain() = copy(letterSpacing = 0.sp)
    copy(bodyLarge = bodyLarge.plain(), bodyMedium = bodyMedium.plain(), bodySmall = bodySmall.plain(), titleMedium = titleMedium.plain(),
        titleSmall = titleSmall.plain(), labelLarge = labelLarge.plain(), labelMedium = labelMedium.plain(), labelSmall = labelSmall.plain())
}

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
    val material = remember(dark) { materialColors(if (dark) FlymeColors.Dark else FlymeColors.Light) }
    MaterialTheme(material, typography = PlainTypography) {
        FlymeTheme(dark, texts, { Modifier.hyperGoSearchHighlight(LocalHighlightedItemTitle.current == it) }) {
            CompositionLocalProvider(LocalFlymeControls provides true, LocalHyperGoColors provides colors,
                LocalUiStyle provides UiStyle.NATIVE, content = content)
        }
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
    val isRestarting = LocalRestartRunning.current
    val sayRestarting = rememberRestartNote()
    // The bar of Flyme has no icon for it that could turn into a progress circle.
    LaunchedEffect(isRestarting) { if (isRestarting) sayRestarting() }
    val actions = listOfNotNull(
        pin?.let { FlymeMenuItem(stringResource(if (pinned) R.string.unpin_from_home else R.string.pin_to_home), onClick = it) },
        share?.let { FlymeMenuItem(stringResource(R.string.share_page), onClick = it) },
        reset?.let { FlymeMenuItem(stringResource(R.string.reset_page), onClick = it) },
        if (restart == null || restartTargets.isEmpty()) null
        else FlymeMenuItem(stringResource(R.string.quick_restart)) { if (isRestarting) sayRestarting() else restarting = true }
    )
    FlymeScaffold(title, back, actions = actions, bottomBar = bottom) { padding ->
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content(padding, Modifier.fillMaxSize()) }
    }
    if (restart != null) FlymeActionSheet(restarting, stringResource(R.string.quick_restart),
        restartTargets.map { FlymeMenuItem(stringResource(it.labelRes), it.needsConfirm) { restart(it) } }) { restarting = false }
}

/** For what shows a touch with FlymeIconPress. In a layer of its own, otherwise the card below would turn paler as well. */
internal fun Modifier.flymePressLayer() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }

/** The title of a group of rows, which a screen reader can jump to. */
@Composable
internal fun HyperGoFlymeSection(label: String) = FlymeSection(label, Modifier.semantics { heading() })

/** Shows a string resource as a message of the page, with a tick when something is done. */
@Composable
internal fun flymeToast(): (text: Int, done: Boolean) -> Unit {
    val show = rememberFlymeToast()
    val res = LocalResources.current
    return remember(show, res) { { text, done -> show(res.getString(text), done) } }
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
    FlymeTimeSheet(show, title, start.hour, start.minute, dismiss, rememberFlymeTick(tick)) { hour, minute -> confirm(LocalTime.of(hour, minute)) }
}

/** The icons that Flyme drew for these packages, still compressed. There are none before they have been downloaded. */
internal fun themeIcons(context: Context, wanted: Set<String>): Map<String, ByteArray> {
    if (!FlymePack.ICONS.isHere(context)) return emptyMap()
    return ZipFile(FlymePack.ICONS.home(context)).use { zip ->
        wanted.mapNotNull(zip::getEntry).associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
    }
}
