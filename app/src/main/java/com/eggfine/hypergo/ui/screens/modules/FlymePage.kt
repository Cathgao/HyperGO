package com.eggfine.hypergo.ui.screens.modules

import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.eggfine.flymex.*
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.hook.core.*
import com.eggfine.hypergo.hook.rules.gesture.FlymeAppList
import com.eggfine.hypergo.hook.rules.gesture.FlymeApps
import com.eggfine.hypergo.hook.rules.gesture.FlymeEdge
import com.eggfine.hypergo.hook.rules.gesture.FlymePalette
import com.eggfine.hypergo.ring.RingKind
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import com.eggfine.hypergo.ui.designsystem.RuledRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private typealias Edit = ((FlymeConfig) -> FlymeConfig) -> Unit

@Composable
fun FlymePage(
    page: HyperGoSubPage, config: SystemModulesConfig, contentPadding: PaddingValues,
    modifier: Modifier = Modifier, onOpen: (HyperGoSubPage) -> Unit, onUpdate: UpdateSystem,
    statusBar: StatusBarConfig, onUpdateStatusBar: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    if (page == HyperGoSubPage.FLYME) {
        FlymeDirectory(config, statusBar, contentPadding, modifier, onOpen)
        return
    }
    if (page == HyperGoSubPage.FLYME_ALIVE || page == HyperGoSubPage.FLYME_ALIVE_ALL) {
        FlymeAlivePage(contentPadding, modifier, whole = page == HyperGoSubPage.FLYME_ALIVE_ALL,
            { onOpen(HyperGoSubPage.FLYME_ALIVE_ALL) }, { onOpen(HyperGoSubPage.FLYME_ALIVE_AUTO) })
        return
    }
    if (page == HyperGoSubPage.FLYME_SHADE) {
        FlymeShadePage(statusBar, config.notifCc, contentPadding, modifier, onUpdateStatusBar, onUpdate)
        return
    }
    if (page == HyperGoSubPage.FLYME_CC) {
        FlymeControlCenterPage(config.notifCc, contentPadding, modifier, onUpdate)
        return
    }
    if (page == HyperGoSubPage.FLYME_ALIVE_AUTO) {
        FlymeAliveAutoPage(contentPadding, modifier)
        return
    }
    if (page == HyperGoSubPage.FLYME_ICONS) {
        FlymeIconsPage(contentPadding, modifier)
        return
    }
    val f = config.flyme
    val edit: Edit = { change -> onUpdate { it.copy(flyme = change(it.flyme)) } }
    if (page == HyperGoSubPage.FLYME_RINGS) {
        FlymeRingsPage(RingKind.CALL, contentPadding, modifier) {
            FlymeToggle(stringResource(R.string.fly_rings_others), stringResource(R.string.fly_rings_others_hint), f.ringOthers) { v -> edit { it.copy(ringOthers = v) } }
        }
        return
    }
    if (page == HyperGoSubPage.FLYME_TONES) {
        FlymeTonesPage(contentPadding, modifier, onOpen)
        return
    }
    RingKind.TONES.find { it.page == page }?.let {
        FlymeRingsPage(it, contentPadding, modifier)
        return
    }
    val context = LocalContext.current
    val showApps = (page == HyperGoSubPage.FLYME_CORNER && f.corners) ||
        (page == HyperGoSubPage.FLYME_INDEX && f.index)
    val catalog by produceState(FlymeApps.EMPTY, context, showApps) {
        if (showApps && value.all.isEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { FlymeApps.load(context) }.getOrDefault(FlymeApps.EMPTY)
        }
    }
    HyperGoPageList(contentPadding, modifier) {
        if (page == HyperGoSubPage.FLYME_MBACK) item("nav_mback") {
            RuledRow(stringResource(R.string.mback_title), inset = 32.dp) {
                NavigationModes(config.gestureNav.mBackEnabled) { value ->
                    onUpdate { it.copy(gestureNav = it.gestureNav.copy(mBackEnabled = value)) }
                }
            }
            if (config.gestureNav.mBackEnabled) {
                FlymeSection(stringResource(R.string.fly_nav_actions))
                MBackCard(config.gestureNav, onUpdate)
            }
        }
        if (page == HyperGoSubPage.FLYME_CORNER) item("fly_corner") {
            Feature(R.string.fly_corner, R.string.fly_corner_hint, f.corners,
                { v -> edit { it.copy(corners = v) } }) {
                var previewRight by rememberSaveable(f.cornerSide) { mutableStateOf(f.cornerSide == 2) }
                if (f.cornerSide == 0) {
                    FlymeTabs(listOf(stringResource(R.string.fly_left), stringResource(R.string.fly_right)), if (previewRight) 1 else 0) { previewRight = it == 1 }
                }
                PalettePreview(catalog, f, FlymeEdge.Kind.CORNER, previewRight)
                Side(f.cornerSide) { v -> edit { it.copy(cornerSide = v) } }
                Number(R.string.fly_corner_size, f.cornerSize, 24..84, 44, "dp") { v -> edit { it.copy(cornerSize = v) } }
                Number(R.string.fly_corner_distance, f.cornerDistance, 24..96, 50, "dp") { v -> edit { it.copy(cornerDistance = v) } }
                Apps(R.string.fly_apps, R.string.fly_apps_hint, f.leftApps) { v -> edit { it.copy(leftApps = v) } }
                if (f.cornerSide != 1) Apps(R.string.fly_right_apps, R.string.fly_right_hint, f.rightApps) { v ->
                    edit { it.copy(rightApps = v) }
                }
            }
        }
        if (page == HyperGoSubPage.FLYME_LIGHT) item("fly_light") {
            FlymeGroup {
                FlymeToggle(stringResource(R.string.fly_light), stringResource(R.string.fly_light_hint), f.light) { v ->
                    edit { it.copy(light = v) }
                }
            }
            if (f.light) {
                FlymeSection(stringResource(R.string.fly_scenes))
                SceneChooser(f.scenes) { scenes -> edit { it.copy(scenes = scenes) } }
                FlymeSection(stringResource(R.string.fly_rules))
                FlymeGroup { Rules(f, edit) }
            }
        }
        if (page == HyperGoSubPage.FLYME_HOVER) item("fly_hover") {
            Feature(R.string.fly_hover, R.string.fly_hover_hint, f.hover,
                { v -> edit { it.copy(hover = v) } }) {
                HoverPreview(config.oneHanded, f.drop)
                Number(R.string.fly_drop, f.drop, 25..60, 40, "%") { v -> edit { it.copy(drop = v) } }
                Number(R.string.fly_hover_time, f.duration, 120..950, 600, "ms") { v -> edit { it.copy(duration = v) } }
                FlymeToggle(title = stringResource(R.string.fly_return), checked = f.returnOnTap,
                    onCheckedChange = { v -> edit { it.copy(returnOnTap = v) } })
                FlymeChoice(
                    title = stringResource(R.string.small_screen_background),
                    options = listOf(stringResource(R.string.small_screen_wallpaper), stringResource(R.string.small_screen_plain)),
                    selectedIndex = config.oneHanded.background,
                    onSelectedIndexChange = { v -> onUpdate.oneHanded { it.copy(background = v) } }
                )
                if (config.oneHanded.background == OneHandedConfig.BACKGROUND_COLOR) {
                    ColorRow(R.string.small_screen_color, config.oneHanded.backgroundColor, 0) { color ->
                        onUpdate.oneHanded { it.copy(backgroundColor = color) }
                    }
                }
            }
        }
        if (page == HyperGoSubPage.FLYME_INDEX) item("fly_index") {
            Feature(R.string.fly_index, R.string.fly_index_hint, f.index,
                { v -> edit { it.copy(index = v) } }) {
                var previewRight by rememberSaveable(f.indexSide) { mutableStateOf(f.indexSide != 1) }
                if (f.indexSide == 0) {
                    FlymeTabs(listOf(stringResource(R.string.fly_left), stringResource(R.string.fly_right)), if (previewRight) 1 else 0) { previewRight = it == 1 }
                }
                PalettePreview(catalog, f, FlymeEdge.Kind.INDEX, previewRight)
                HighlightGroup(R.string.fly_index) { Side(f.indexSide) { v -> edit { it.copy(indexSide = v) } } }
                Number(R.string.fly_edge_width, f.edgeWidth, 8..36, 17, "dp") { v -> edit { it.copy(edgeWidth = v) } }
                Apps(R.string.fly_pin, R.string.fly_pin_hint, f.favorites) { v -> edit { it.copy(favorites = v) } }
                if (f.indexSide != 1) Apps(R.string.fly_pin_right, R.string.fly_right_hint, f.rightFavorites) { v ->
                    edit { it.copy(rightFavorites = v) }
                }
                FlymeToggle(title = stringResource(R.string.fly_hold), checked = f.holdForWindow,
                    onCheckedChange = { v -> edit { it.copy(holdForWindow = v) } })
            }
        }
        if (page == HyperGoSubPage.FLYME_WINDOWS) item("fly_window") {
            Feature(R.string.fly_window_logic, R.string.fly_window_logic_hint, f.windowLogic,
                { v -> edit { it.copy(windowLogic = v) } }) {
                FlymeToggle(title = stringResource(R.string.fly_outside), summary = stringResource(R.string.fly_outside_hint),
                    checked = f.dismissOutside, onCheckedChange = { v -> edit { it.copy(dismissOutside = v) } })
                FlymeToggle(title = stringResource(R.string.fly_tools), summary = stringResource(R.string.fly_tools_hint),
                    checked = f.windowTools, onCheckedChange = { v -> edit { it.copy(windowTools = v) } })
            }
            FlymeGroup {
                RuledRow(stringResource(R.string.fly_window_look)) {
                    FlymeToggle(title = stringResource(R.string.fly_window_look), summary = stringResource(R.string.fly_window_look_hint),
                        checked = f.windowLook, onCheckedChange = { v -> edit { it.copy(windowLook = v) } })
                }
            }
            FlymeSection(stringResource(R.string.fly_scale_for))
            FlymeGroup {
                Number(R.string.fly_scale, f.windowScale, 42..86, 0, "%") { v ->
                    edit { it.copy(windowScale = v) }
                }
            }
        }
        if (page == HyperGoSubPage.FLYME_STYLE) item("fly_style") {
            FlymeGroup {
                HighlightGroup(R.string.fly_style) {
                    FlymeToggle(title = stringResource(R.string.mback_haptics), checked = f.haptics,
                        onCheckedChange = { v -> edit { it.copy(haptics = v) } })
                }
                ColorRow(R.string.fly_accent, f.accent, FlymeConfig().accent) { v -> edit { it.copy(accent = v) } }
                Number(R.string.fly_round, f.roundness, 0..100, 100, "%") { v -> edit { it.copy(roundness = v) } }
                Number(R.string.fly_icon, f.iconSize, 32..56, 44, "dp") { v -> edit { it.copy(iconSize = v) } }
                Number(R.string.fly_index_size, f.indexIconSize, 32..60, 50, "dp") { v -> edit { it.copy(indexIconSize = v) } }
                Number(R.string.fly_dim, f.dim, 0..100, 0, "%") { v -> edit { it.copy(dim = v) } }
                if (f.dim > 0) ColorRow(R.string.fly_backdrop, f.backdrop, FlymeConfig().backdrop) { v -> edit { it.copy(backdrop = v) } }
                Number(R.string.fly_panel_speed, f.speed, 50..200, 100, "%") { v -> edit { it.copy(speed = v) } }
                val replace = LocalReplaceWithUndo.current
                FlymeCommand(stringResource(R.string.restore_defaults)) {
                    replace(HyperGoApp.str(R.string.setting_restored_to_default, HyperGoApp.str(R.string.fly_style))) {
                        edit { it.copy(accent = FlymeConfig().accent, backdrop = FlymeConfig().backdrop, roundness = 100,
                            iconSize = 44, indexIconSize = 50, dim = 0, speed = 100, haptics = true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Feature(
    @StringRes title: Int, @StringRes hint: Int, enabled: Boolean,
    switch: (Boolean) -> Unit, content: @Composable () -> Unit
) {
    FlymeGroup {
        RuledRow(stringResource(title)) {
            FlymeToggle(title = stringResource(title), summary = stringResource(hint), checked = enabled, onCheckedChange = switch)
        }
    }
    if (enabled) {
        FlymeGroup { content() }
    }
}

@Composable
private fun PalettePreview(catalog: FlymeApps, cfg: FlymeConfig, kind: FlymeEdge.Kind, right: Boolean) {
    val colors = LocalHyperGoColors.current
    var picked by remember(kind, right) { mutableStateOf("") }
    val hint = stringResource(R.string.fly_preview)
    val small = stringResource(R.string.fly_temp)
    val full = stringResource(R.string.fly_full)
    val allApps = stringResource(R.string.fly_app_list)
    val back = stringResource(R.string.back)
    val dark = LocalIsDarkTheme.current
    BasicText(picked.ifBlank { hint }, Modifier.fillMaxWidth().padding(10.dp),
        style = TextStyle(color = colors.secondaryText, fontSize = 13.sp, textAlign = TextAlign.Center))
    key(catalog, cfg, kind, right, dark) {
        AndroidView(
            factory = { ctx ->
                val box = FrameLayout(ctx)
                val palette = FlymePalette(ctx)
                box.addView(palette)
                with(palette) {
                    onPick = { app, window, _, _ -> picked = app.label + " → " + if (window) small else full }
                    onDismiss = { picked = ""; present(catalog, cfg, kind, right, 0f) }
                    onMore = {
                        val list = FlymeAppList(ctx, catalog.all, cfg, dark, allApps, back, 0, 0)
                        list.onPick = { app, _, _ -> picked = app.label + " → " + small }
                        list.onDismiss = { picked = ""; list.dismiss { box.removeView(list) } }
                        box.addView(list)
                        list.present()
                    }
                    present(catalog, cfg, kind, right, 0f)
                    contentDescription = hint
                }
                box
            },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                .height(if (kind == FlymeEdge.Kind.CORNER) 286.dp else 414.dp)
                .clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF5B86C9), Color(0xFF7C8FD6), Color(0xFF4AA3B5))))
        )
    }
}

@Composable
private fun Number(@StringRes label: Int, value: Int, range: IntRange, default: Int, unit: String, set: (Int) -> Unit) {
    HyperGoSliderItem(title = stringResource(label), value = value.toFloat(),
        valueRange = range.first.toFloat()..range.last.toFloat(), defaultValue = default.toFloat(),
        unitSuffix = unit, isInteger = true,
        valueLabel = { if (it < range.first) stringResource(R.string.system_default)
            else it.roundToInt().toString() + if (unit == "%") "%" else " $unit" },
        onValueChangeFinished = { set(it.roundToInt()) })
}

@Composable
private fun Side(side: Int, set: (Int) -> Unit) = FlymeChoice(
    title = stringResource(R.string.fly_side),
    options = listOf(stringResource(R.string.fly_both), stringResource(R.string.fly_left), stringResource(R.string.fly_right)),
    selectedIndex = side, onSelectedIndexChange = set
)

@Composable
private fun ColorRow(@StringRes label: Int, value: Int, default: Int, set: (Int) -> Unit) {
    HyperGoColorItem(title = stringResource(label), value = "#%06X".format(null, value),
        defaultValue = "#%06X".format(null, default)) { text ->
        parseColorCode(text)?.let { set(it.toArgb() and 0xffffff) }
    }
}

@Composable
private fun Apps(@StringRes title: Int, @StringRes summary: Int, value: String, update: (String) -> Unit) {
    val ctx = LocalContext.current
    val toast = flymeToast()
    HyperGoAppPickerItem(title = stringResource(title), summary = stringResource(summary),
        value = value, multiple = true, launchable = true, onValueConfirm = {
            if (InstalledApps.parsePackages(it).size > FlymeConfig.MAX_APPS) {
                toast(R.string.fly_apps_hint, false)
            } else update(it)
        })
    val names = FlymeConfig.packages(value)
    if (names.size > 1) {
        var sort by remember { mutableStateOf(false) }
        val labels = remember(value) { names.map { InstalledApps.label(ctx, it) } }
        FlymeAction(stringResource(R.string.custom_order), labels.joinToString(stringResource(R.string.list_separator)), onClick = { sort = true })
        HyperGoFlymeAppOrder(sort, stringResource(R.string.custom_order), names, { sort = false }) {
            sort = false
            update(it.joinToString(","))
        }
    }
}

@StringRes internal fun WindowScene.label(): Int = when (this) {
    WindowScene.SHARE -> R.string.fly_share
    WindowScene.LINK -> R.string.fly_web
    WindowScene.TEXT -> R.string.fly_text
    WindowScene.SETTINGS -> R.string.fly_settings
    WindowScene.NOTIFICATION -> R.string.fly_notification
    WindowScene.OTHER -> R.string.fly_other
    WindowScene.ANY -> R.string.fly_any
}

@Composable
private fun Rules(f: FlymeConfig, edit: Edit) {
    val ctx = LocalContext.current
    val any = stringResource(R.string.fly_all_apps)
    val modes = listOf(stringResource(R.string.fly_temp), stringResource(R.string.fly_free), stringResource(R.string.system_default))
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var scene by rememberSaveable { mutableIntStateOf(WindowScene.ANY.ordinal) }
    var choice by rememberSaveable { mutableIntStateOf(0) }
    // The dialog still needs its rule while it leaves.
    var chosen by remember { mutableStateOf<WindowRule?>(null) }
    var asking by remember { mutableStateOf(false) }
    val toast = flymeToast()
    @Composable fun name(rule: WindowRule) = remember(rule, any) {
        listOf(rule.source, rule.target).joinToString(" → ") { if (it.isEmpty()) any else InstalledApps.label(ctx, it) }
    }
    @Composable fun effect(rule: WindowRule) = stringResource(rule.scene.label()) + " → " + modes[rule.choice.ordinal]
    for (rule in f.rules) FlymeAction(name(rule), effect(rule), onClick = { chosen = rule; asking = true })
    chosen?.let { rule ->
        HyperGoModalDialog(show = asking, title = name(rule), summary = effect(rule), onDismissRequest = { asking = false }, actions = {
            HyperGoDialogButton(stringResource(R.string.cancel), { asking = false }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.fly_delete), {
                edit { it.copy(rules = it.rules - rule) }
                asking = false
            }, Modifier.weight(1f), isDestructive = true)
        })
    }
    HyperGoAppPickerItem(title = stringResource(R.string.fly_source), summary = any,
        multiple = false, value = from, onValueConfirm = { from = it })
    HyperGoAppPickerItem(title = stringResource(R.string.fly_target), summary = any,
        multiple = false, value = to, onValueConfirm = { to = it })
    FlymeChoice(title = stringResource(R.string.fly_scene), options = WindowScene.entries.map { stringResource(it.label()) },
        selectedIndex = scene, onSelectedIndexChange = { scene = it })
    // Without the switch both are plain windows of HyperOS.
    val same = if (f.windowLogic || choice == WindowChoice.SYSTEM.ordinal) "" else
        "\n" + stringResource(R.string.fly_open_same, stringResource(R.string.fly_window_logic))
    FlymeChoice(title = stringResource(R.string.fly_open), options = modes, selectedIndex = choice, shown = modes[choice] + same,
        onSelectedIndexChange = { choice = it })
    FlymeCommand(stringResource(R.string.fly_add), stringResource(R.string.fly_rule_hint)) {
        val rule = WindowRule(from, to, WindowScene.entries[scene], WindowChoice.entries[choice])
        if (from.isEmpty() && to.isEmpty() || WindowRule.decode(rule.encode()) == null) {
            toast(R.string.fly_rule_hint, false)
        } else if (f.rules.size >= FlymeConfig.MAX_RULES && f.rules.none { it.sameRoute(rule) }) {
            toast(R.string.fly_rule_limit, false)
        } else {
            edit { it.copy(rules = it.rules.filterNot { old -> old.sameRoute(rule) } + rule) }
            from = ""
            to = ""
        }
    }
}
