package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.CcCell
import com.eggfine.hypergo.hook.core.CcEntry
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcPlanner
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.CcSlots
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalReplaceWithUndo
import kotlin.math.abs
import kotlin.math.roundToInt

/** The cards of the control centre as they will stand there. They are dragged about, and the tiles of this phone fill the rest. */
@Composable
fun ControlCenterLayoutPage(config: SystemModulesConfig, contentPadding: PaddingValues, modifier: Modifier = Modifier, onUpdate: UpdateSystem) {
    val cc = config.notifCc
    val layout = remember(cc.ccLayout) { CcLayout.parse(cc.ccLayout) ?: CcLayout.STOCK }
    var chosen by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val language = LocalConfiguration.current
    val tiles = remember(context, language) { PhoneTiles.load(context) }
    fun put(next: CcLayout) = onUpdate.notifCc { it.copy(ccLayout = next.encode()) }
    fun name(key: String): String = cardName(context, key, tiles)
    val replace = LocalReplaceWithUndo.current
    fun use(title: Int, next: CcLayout, corner: Int, square: Boolean, buttons: Boolean, devices: Boolean) {
        chosen = null
        replace(HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(title))) {
            onUpdate.notifCc { it.copy(ccLayout = next.encode(), ccCorner = corner, ccTileSquare = square, ccTopButtons = buttons, ccHomeDevices = devices) }
        }
    }

    HyperGoPageList(contentPadding, modifier) {
        item(key = "switch") {
            HyperGoCard {
                HyperGoSwitchItem(
                    title = stringResource(R.string.cc_layout_on),
                    summary = if (cc.ccFlyme) stringResource(R.string.cc_layout_replaces, stringResource(R.string.fly_cc_on))
                        else stringResource(R.string.cc_layout_on_summary),
                    checked = cc.ccLayoutOn && !cc.ccFlyme,
                    onCheckedChange = { v ->
                        fun turn() = onUpdate.notifCc { it.copy(ccLayoutOn = v, ccFlyme = false, ccLayout = it.ccLayout.ifEmpty { CcLayout.STOCK.encode() }) }
                        // Only one of them can be on. What was arranged here stays for when Flyme's is off again.
                        if (cc.ccFlyme) replace(HyperGoApp.str(R.string.other_turned_off, HyperGoApp.str(R.string.fly_cc_on)), ::turn) else turn()
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        if (!cc.ccLayoutOn || cc.ccFlyme) {
            item(key = "example") {
                // What was arranged here before, or one that looks different from HyperOS.
                val own = layout != CcLayout.STOCK
                HyperGoSectionTitle(stringResource(R.string.preview_sample, stringResource(if (own) R.string.cc_layout else R.string.cc_layout_switches)))
                HyperGoCard {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        val size = Modifier.size(190.dp, 330.dp)
                        if (own) CcLayoutPicture(layout, cc.ccCorner, cc.ccTileSquare, cc.ccHomeDevices, size)
                        else CcLayoutPicture(CcLayout.SWITCHES, 36, square = false, devices = true, size)
                    }
                }
            }
            return@HyperGoPageList
        }

        item(key = "panel") {
            HyperGoSectionTitle(stringResource(R.string.cc_layout_preview))
            HyperGoCard { Panel(layout, tiles, chosen, cc.ccCorner, cc.ccTileSquare, cc.ccHomeDevices, ::name, { chosen = it }, ::put) }
            Spacer(Modifier.height(6.dp))
        }

        item(key = "look") {
            HyperGoSectionTitle(stringResource(R.string.cc_layout_look))
            HyperGoCard {
                HyperGoSliderItem(
                    title = stringResource(R.string.cc_layout_corner),
                    summary = stringResource(R.string.cc_layout_corner_summary),
                    value = cc.ccCorner.toFloat(),
                    valueRange = CcLayout.CORNERS.first.toFloat()..CcLayout.CORNERS.last.toFloat(),
                    defaultValue = 24f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = false,
                    valueLabel = { "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate.notifCc { it.copy(ccCorner = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.cc_layout_square),
                    summary = stringResource(R.string.cc_layout_square_summary),
                    checked = cc.ccTileSquare,
                    onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccTileSquare = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.cc_layout_buttons),
                    summary = stringResource(R.string.cc_layout_buttons_summary),
                    checked = cc.ccTopButtons,
                    onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccTopButtons = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = stringResource(R.string.cc_layout_home),
                    summary = stringResource(R.string.cc_layout_home_summary),
                    checked = cc.ccHomeDevices,
                    onCheckedChange = { v -> onUpdate.notifCc { it.copy(ccHomeDevices = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        val missing = CARDS.filter { layout[it] == null }
        val group = layout.freeGroup()
        if (missing.isNotEmpty() || group != null) item(key = "add") {
            HyperGoSectionTitle(stringResource(R.string.cc_layout_add))
            HyperGoCard {
                if (group != null) HyperGoActionItem(stringResource(R.string.cc_card_group), stringResource(R.string.cc_card_group_hint), onClick = {
                    val first = tiles.map { it.spec }.filter { it !in CARD_SPECS && it !in layout.grouped() && layout[CcLayout.TILE + it] == null }.take(4)
                    put(layout.plus(group, CcLayout.sizes(group).first()).fill(group, first))
                    chosen = group
                })
                missing.forEachIndexed { i, card ->
                    if (i > 0 || group != null) HyperGoDivider()
                    HyperGoActionItem(name(card), hint(card)?.let { stringResource(it) }, onClick = { put(layout.plus(card, CcLayout.sizes(card).first())) })
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        val narrow = tiles.filter { layout[CcLayout.TILE + it.spec] == null && it.spec !in CARD_SPECS && it.spec !in layout.grouped() }
        if (narrow.isNotEmpty()) item(key = "wide") {
            HyperGoCard {
                HyperGoDropdownItem(
                    title = stringResource(R.string.cc_layout_widen),
                    summary = stringResource(R.string.cc_layout_widen_summary),
                    options = listOf(stringResource(R.string.cc_layout_choose)) + narrow.map { it.name },
                    selectedIndex = 0,
                    onSelectedIndexChange = { i ->
                        narrow.getOrNull(i - 1)?.let { put(layout.plus(CcLayout.TILE + it.spec, CcSize(2, 1))) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item(key = "presets") {
            HyperGoSectionTitle(stringResource(R.string.cc_layout_presets))
            HyperGoCard {
                HyperGoActionItem(stringResource(R.string.cc_layout_switches), stringResource(R.string.cc_layout_switches_summary), leading = { CcLayoutPicture(CcLayout.SWITCHES, 36, square = false, devices = true) }, onClick = { use(R.string.cc_layout_switches, CcLayout.SWITCHES, 36, false, true, true) })
                HyperGoDivider()
                HyperGoActionItem(stringResource(R.string.cc_layout_blocks), stringResource(R.string.cc_layout_blocks_summary), leading = { CcLayoutPicture(CcLayout.BLOCKS, 24, square = false, devices = false) }, onClick = { use(R.string.cc_layout_blocks, CcLayout.BLOCKS, 24, false, false, false) })
                HyperGoDivider()
                HyperGoActionItem(stringResource(R.string.cc_layout_mixed), stringResource(R.string.cc_layout_mixed_summary), leading = { CcLayoutPicture(CcLayout.MIXED, 24, square = true, devices = false) }, onClick = { use(R.string.cc_layout_mixed, CcLayout.MIXED, 24, true, false, false) })
                HyperGoDivider()
                HyperGoActionItem(stringResource(R.string.cc_layout_stock), stringResource(R.string.cc_layout_stock_summary), leading = { CcLayoutPicture(CcLayout.STOCK, 24, square = false, devices = false) }, onClick = { use(R.string.cc_layout_stock, CcLayout.STOCK, 24, false, false, false) })
            }
        }
    }

    // Keeps its words while it goes away.
    var last by remember { mutableStateOf<CcCell?>(null) }
    val cell = chosen?.let { layout[it] }
    if (cell != null && cell != last) last = cell
    val card = last ?: return
    val isGroup = card.key in CcLayout.GROUPS
    HyperGoBottomSheet(cell != null, name(card.key), { chosen = null }) {
        if (isGroup) GroupContent(layout, card, tiles) { put(layout.fill(card.key, it)) }
        val sizes = CcLayout.sizes(card.key)
        if (isGroup) HyperGoDropdownItem(
            title = stringResource(R.string.cc_layout_size),
            options = sizes.map { stringResource(R.string.cc_layout_size_value, it.w, it.h) },
            selectedIndex = sizes.indexOf(CcSize(card.w, card.h)),
            onSelectedIndexChange = { put(layout.with(card.key, card.x, card.y, sizes[it])) }
        ) else if (sizes.size > 1) for (size in sizes) HyperGoActionItem(
            title = stringResource(R.string.cc_layout_size_value, size.w, size.h),
            trailingText = if (size == CcSize(card.w, card.h)) stringResource(R.string.cc_layout_now) else null,
            onClick = { put(layout.with(card.key, card.x, card.y, size)); chosen = null }
        )
        // A tile does not go away, it only is a small one again.
        val isTile = card.key.startsWith(CcLayout.TILE)
        HyperGoActionItem(
            title = stringResource(if (isTile) R.string.cc_layout_small else R.string.cc_layout_hide),
            onClick = {
                val message = if (isTile) HyperGoApp.str(R.string.preset_applied, HyperGoApp.str(R.string.cc_layout_small))
                else HyperGoApp.str(R.string.item_removed, name(card.key))
                replace(message) { put(layout.minus(card.key)) }
                chosen = null
            }
        )
        Spacer(Modifier.height(12.dp))
    }
}

/** What a group holds. A tile that is switched on comes after the ones that are there. */
@Composable
private fun GroupContent(layout: CcLayout, card: CcCell, tiles: List<PhoneTile>, put: (List<String>) -> Unit) {
    val context = LocalContext.current
    val room = CcSlots.room(CcSize(card.w, card.h))
    val inside = layout.shown(card.key)
    // The list stays as it is while the sheet is open, so that nothing jumps away from under the finger.
    val all = remember(tiles, card.key) {
        (inside + listOf("wifi", "cell") + tiles.map { it.spec } + PhoneTiles.MORE).distinct().filter { it != "edit" }
    }
    HyperGoSectionTitle(stringResource(R.string.cc_group_tiles, inside.size, room))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
        items(all, key = { it }) { spec ->
            val at = inside.indexOf(spec)
            HyperGoSwitchItem(
                title = tileName(context, spec, tiles),
                summary = if (at < 0) null else stringResource(R.string.cc_group_place, at + 1),
                checked = at >= 0,
                enabled = at >= 0 || inside.size < room,
                onCheckedChange = { put(if (it) inside + spec else inside - spec) }
            )
        }
    }
}

private val CARDS = listOf(
    CcLayout.CARD + "wifi", CcLayout.CARD + "cell", CcLayout.NETWORK, CcLayout.RINGER, CcLayout.MEDIA,
    CcLayout.BRIGHTNESS, CcLayout.VOLUME, CcLayout.DEVICES, CcLayout.HOME
)
private val CARD_SPECS = setOf("wifi", "cell", "edit")

private fun hint(key: String): Int? = when (key) {
    CcLayout.NETWORK -> R.string.cc_card_network_hint
    CcLayout.RINGER -> R.string.cc_card_ringer_hint
    CcLayout.DEVICES -> R.string.cc_card_devices_hint
    else -> null
}

private fun cardName(context: Context, key: String, tiles: List<PhoneTile>): String {
    val id = when (key) {
        CcLayout.NETWORK -> R.string.cc_card_network
        CcLayout.RINGER -> R.string.cc_card_ringer
        CcLayout.MEDIA -> R.string.cc_card_media
        CcLayout.BRIGHTNESS -> R.string.cc_card_brightness
        CcLayout.VOLUME -> R.string.cc_card_volume
        CcLayout.DEVICES -> R.string.cc_card_devices
        CcLayout.HOME -> R.string.cc_card_home
        CcLayout.CARD + "wifi" -> R.string.cc_card_wifi
        CcLayout.CARD + "cell" -> R.string.cc_card_cell
        in CcLayout.GROUPS -> R.string.cc_card_group
        else -> return tileName(context, key.substringAfter(':'), tiles)
    }
    return context.getString(id)
}

private fun tileName(context: Context, spec: String, tiles: List<PhoneTile>): String = when (spec) {
    "wifi" -> context.getString(R.string.cc_card_wifi)
    "cell" -> context.getString(R.string.cc_card_cell)
    else -> tiles.firstOrNull { it.spec == spec }?.name ?: PhoneTiles.name(context, spec)
}

/** A tile of the control centre of this phone. */
internal class PhoneTile(val spec: String, val name: String)

internal object PhoneTiles {
    private const val SYSTEM_UI = "com.android.systemui"

    /** Shown where the phone does not say which tiles it has. */
    private val COMMON = listOf("bt", "airplane", "gps", "mute", "flashlight", "batterysaver", "rotation", "hotspot", "nfc", "screenshot", "night", "autobrightness")

    /** What a group may hold as well, whether or not it is among the tiles of the panel. */
    val MORE = COMMON + listOf("vibrate", "quietmode", "papermode", "screenlock")

    fun load(context: Context): List<PhoneTile> {
        val saved = runCatching { Settings.Secure.getString(context.contentResolver, "sysui_qs_tiles") }.getOrNull()
        val specs = saved?.split(Regex(",(?![^(]*\\))"))?.map(String::trim)?.filter(String::isNotEmpty)?.ifEmpty { null } ?: COMMON
        return specs.distinct().map { PhoneTile(it, name(context, it)) }
    }

    fun name(context: Context, spec: String): String {
        if (spec.startsWith("custom(")) return runCatching {
            val part = requireNotNull(android.content.ComponentName.unflattenFromString(spec.removePrefix("custom(").removeSuffix(")")))
            context.packageManager.getServiceInfo(part, 0).loadLabel(context.packageManager).toString()
        }.getOrDefault(spec.removePrefix("custom(").substringBefore('/').substringAfterLast('.'))
        val names = when (spec) {
            "airplane" -> listOf("airplane_mode")
            "gps" -> listOf("quick_settings_location_label")
            "batterysaver" -> listOf("battery_detail_switch_title")
            "rotation" -> listOf("quick_settings_rotationlock_label")
            "bt" -> listOf("quick_settings_bluetooth_label")
            "night" -> listOf("quick_settings_nightmode_label", "quick_settings_ui_mode_night_label")
            else -> listOf("quick_settings_${spec}_label")
        }
        return runCatching {
            val res = context.createPackageContext(SYSTEM_UI, 0).createConfigurationContext(context.resources.configuration).resources
            names.firstNotNullOf { n -> res.getIdentifier(n, "string", SYSTEM_UI).takeIf { it != 0 }?.let(res::getString) }
        }.getOrDefault(spec)
    }
}

/** What is being moved or resized, and how far the finger has come. */
private class Move(val key: String, val base: CcLayout, val resize: Boolean) {
    var by by mutableStateOf(Offset.Zero)
}

@Composable
private fun Panel(
    layout: CcLayout, tiles: List<PhoneTile>, chosen: String?, corner: Int, square: Boolean, devices: Boolean, name: (String) -> String, choose: (String?) -> Unit, put: (CcLayout) -> Unit
) {
    var move by remember { mutableStateOf<Move?>(null) }
    var draft by remember { mutableStateOf<CcLayout?>(null) }
    val shown = draft ?: layout
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val small = remember(shown, tiles) {
        val network = shown[CcLayout.NETWORK] != null
        val grouped = shown.grouped()
        tiles.filter { shown[CcLayout.TILE + it.spec] == null && it.spec !in CARD_SPECS && it.spec !in grouped && !(network && it.spec == "bt") }
    }
    val description = stringResource(R.string.cc_layout_drag)
    val stringOfDevice = stringResource(R.string.cc_home_device)

    Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.widthIn(max = 380.dp).fillMaxWidth()
                .background(CC_BACKDROP, RoundedCornerShape(28.dp))
                .padding(horizontal = 14.dp, vertical = 18.dp)
        ) {
            val density = LocalDensity.current
            val width = with(density) { maxWidth.roundToPx() }
            val cell = width / CcLayout.COLUMNS
            // As round as in the panel, only smaller.
            val round = maxWidth / (CcLayout.COLUMNS * CcSlots.CELL) * corner
            val cardShape = RoundedCornerShape(round)
            val tileShape = if (square) cardShape else CircleShape
            val plan = remember(shown, small, width, rtl) {
                CcPlanner.plan(
                    shown.cells.map { CcEntry(CcEntry.Place.CARD, cell, it.key, CcSize(it.w, it.h)) } + small.map { CcEntry(CcEntry.Place.TILE, cell, it.spec) },
                    shown, width, cell, rtl
                )
            }
            fun finish(save: Boolean) {
                draft?.takeIf { save }?.let(put)
                move = null
                draft = null
            }
            fun follow() {
                val m = move ?: return
                val from = m.base[m.key] ?: return
                val dx = (if (rtl) -m.by.x else m.by.x) / cell
                val dy = m.by.y / cell
                val next = if (m.resize) {
                    val size = CcLayout.sizes(m.key).minBy { abs(it.w - from.w - dx) + abs(it.h - from.h - dy) }
                    m.base.with(m.key, from.x, from.y, size)
                } else {
                    m.base.with(m.key, (from.x + dx).roundToInt(), (from.y + dy).roundToInt().coerceAtMost(m.base.rows), CcSize(from.w, from.h))
                }
                if (next != draft) {
                    if (draft != null) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    draft = next
                }
            }
            val step by rememberUpdatedState(::follow)
            val end by rememberUpdatedState(::finish)
            val base by rememberUpdatedState(layout)

            Box(Modifier.fillMaxWidth().height(with(density) { plan.height.toDp() })) {
                for ((i, tile) in small.withIndex()) key("t" + tile.spec) {
                    val at = shown.cells.size + i
                    Plate(plan.left[at], plan.top[at], plan.right[at] - plan.left[at], plan.bottom[at] - plan.top[at], tile.name, false, true, tileShape, Modifier)
                }
                for ((i, card) in shown.cells.withIndex()) key(card.key) {
                    val mine = move?.takeIf { it.key == card.key }
                    val from = mine?.base?.get(card.key)
                    val on = chosen == card.key
                    val label = name(card.key)
                    val lifted = mine != null && !mine.resize && from != null
                    val x = if (lifted) (if (rtl) width - from.right * cell else from.x * cell) + mine.by.x.roundToInt() else plan.left[i]
                    val y = if (lifted) from.y * cell + mine.by.y.roundToInt() else plan.top[i]
                    Plate(
                        x, y, plan.right[i] - plan.left[i], plan.bottom[i] - plan.top[i], label, on, false, cardShape,
                        Modifier.clearAndSetSemantics { selected = on; contentDescription = label; onClick(description) { choose(card.key); true } }
                            .pointerInput(card.key) { detectTapGestures { choose(card.key) } }
                            .pointerInput(card.key) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); move = Move(card.key, base, false) },
                                    onDragEnd = { end(true) }, onDragCancel = { end(false) }
                                ) { change, by -> change.consume(); move?.let { it.by += by }; step() }
                            },
                        still = lifted, above = mine != null, isNamed = card.key !in CcLayout.GROUPS && !(devices && card.key == CcLayout.HOME)
                    ) {
                        // Nobody knows here which devices there are.
                        if (devices && card.key == CcLayout.HOME) Switches(card, List(CcSlots.room(CcSize(card.w, card.h))) { "$it" }, label) {
                            if (it == "${CcSlots.room(CcSize(card.w, card.h)) - 1}") "…" else stringOfDevice
                        }
                        if (card.key in CcLayout.GROUPS) Switches(card, shown.shown(card.key), label) { name(CcLayout.TILE + it) }
                        if (CcLayout.sizes(card.key).size > 1) Box(
                            Modifier.align(Alignment.BottomEnd).size(36.dp).pointerInput(card.key) {
                                detectDragGestures(
                                    onDragStart = { move = Move(card.key, base, true) }, onDragEnd = { end(true) }, onDragCancel = { end(false) }
                                ) { change, by -> change.consume(); move?.let { it.by += by }; step() }
                            }
                        ) {
                            Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = if (rtl) -1f else 1f }) {
                                val r = 12.dp.toPx()
                                val c = Offset(size.width - 20.dp.toPx(), size.height - 20.dp.toPx())
                                drawArc(Color.White.copy(.6f), 10f, 70f, false, c - Offset(r, r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.cc_layout_help), Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp), color = LocalHyperGoColors.current.secondaryText,
            fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
    }
}

/** The switches of a group where they will be. The small ones have no room for a name. */
@Composable
private fun Switches(card: CcCell, specs: List<String>, empty: String, name: (String) -> String) {
    if (specs.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(empty, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        return
    }
    val size = CcSize(card.w, card.h)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = maxWidth / CcSlots.width(size)
        for ((spec, slot) in specs zip CcSlots.place(size, specs.size)) Box(
            Modifier.offset(unit * (slot.x - slot.size / 2), maxHeight / 2 + unit * (slot.y - slot.size / 2 - CcSlots.height(size) / 2)).size(unit * slot.size)
                .background(Color.White.copy(.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (slot.size > 40) Text(name(spec), Modifier.padding(horizontal = 4.dp), color = Color.White, fontSize = 10.sp, lineHeight = 12.sp,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Plate(
    x: Int, y: Int, width: Int, height: Int, name: String, chosen: Boolean, small: Boolean, shape: Shape, modifier: Modifier, still: Boolean = false, above: Boolean = false,
    isNamed: Boolean = true,
    extra: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}
) {
    val move = if (still) spring<Float>(stiffness = 100_000f) else spring(dampingRatio = .85f, stiffness = 500f)
    val px by animateFloatAsState(x.toFloat(), move, label = "x")
    val py by animateFloatAsState(y.toFloat(), move, label = "y")
    val w by animateFloatAsState(width.toFloat(), spring(dampingRatio = .85f, stiffness = 500f), label = "w")
    val h by animateFloatAsState(height.toFloat(), spring(dampingRatio = .85f, stiffness = 500f), label = "h")
    val density = LocalDensity.current
    Box(
        // What the finger does comes after the place, or it would have to look for the card where it is not.
        Modifier.zIndex(if (above) 2f else if (small) 0f else 1f)
            .offset { androidx.compose.ui.unit.IntOffset(px.roundToInt(), py.roundToInt()) }
            .size(with(density) { w.coerceAtLeast(0f).toDp() }, with(density) { h.coerceAtLeast(0f).toDp() })
            .then(modifier).padding(5.dp)
            .background(Color.White.copy(if (small) .12f else .24f), shape)
            .border(if (chosen) 2.dp else 1.dp, Color.White.copy(if (chosen) 1f else .22f), shape)
    ) {
        if (isNamed) Column(Modifier.align(Alignment.Center).padding(horizontal = 5.dp), verticalArrangement = Arrangement.Center) {
            Text(name, color = Color.White.copy(if (small) .75f else 1f), fontSize = if (small) 11.sp else 14.sp, lineHeight = if (small) 14.sp else 18.sp,
                fontWeight = if (small) FontWeight.Normal else FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        extra()
    }
}
