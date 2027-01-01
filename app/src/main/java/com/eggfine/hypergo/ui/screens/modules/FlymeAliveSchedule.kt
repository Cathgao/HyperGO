package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.AliveSchedule.Mode
import com.eggfine.hypergo.alive.AliveSchedule.Part
import com.eggfine.hypergo.ui.designsystem.*
import java.time.LocalTime

private fun LocalTime.text() = "%02d:%02d".format(hour, minute)

/** The schedule on a page of its own. */
@Composable
internal fun FlymeAliveAutoPage(contentPadding: PaddingValues, modifier: Modifier) {
    val context = LocalContext.current
    val settings = remember { AliveSettings.of(context) }
    var version by remember { mutableIntStateOf(settings.version) }
    var mine by remember { mutableStateOf(settings.designs) }
    LifecycleResumeEffect(Unit) {
        version = settings.version
        mine = settings.designs
        onPauseOrDispose { }
    }
    HyperGoPageList(contentPadding, modifier) { item("schedule") { AliveScheduleGroup(settings, mine, version) } }
}

/** Another wallpaper each day, or one for each part of the day. [mine] are the designs of the user. */
@Composable
internal fun AliveScheduleGroup(settings: AliveSettings, mine: List<AliveDesign>, version: Int) {
    var schedule by remember(mine, version) { mutableStateOf(settings.schedule) }
    var choosing by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    var part by remember { mutableStateOf<Part?>(null) }
    fun put(next: AliveSchedule) {
        settings.schedule = next
        schedule = settings.schedule
    }
    val known = remember(mine, version) { (mine.map(AliveDesign::wallpaper) + AliveCatalog.all).filter { settings.canShow(it.id) } }
    fun find(id: String) = known.firstOrNull { it.id == id }
    val on = schedule.mode != Mode.OFF

    FlymeGroup {
        FlymeToggle(stringResource(R.string.alive_auto), stringResource(R.string.alive_auto_hint), on) {
            // The first time there is already something in it.
            put(if (!it) schedule.copy(mode = Mode.OFF) else schedule.copy(mode = if (schedule.list.isEmpty()) Mode.DAILY else Mode.TIMES.takeIf { settings.int(LAST) == 2 } ?: Mode.DAILY,
                list = schedule.list.ifEmpty { AliveSchedule.FIRST_LIST }, times = schedule.times.ifEmpty { AliveSchedule.FIRST_TIMES }))
        }
        HyperGoReveal(on) {
            Column {
                // Turned off it has no mode, but goes with the rows of the one it had.
                val isByTime = if (on) schedule.mode == Mode.TIMES else settings.int(LAST) == 2
                val modes = listOf(R.string.alive_auto_daily, R.string.alive_auto_times).map { stringResource(it) }
                FlymeChoice(stringResource(R.string.alive_auto_mode), modes, if (isByTime) 1 else 0) {
                    settings.change { putInt(LAST, it + 1) }
                    put(schedule.copy(mode = if (it == 1) Mode.TIMES else Mode.DAILY))
                }
                if (isByTime) {
                    schedule.times.forEach { one ->
                        FlymeAction(one.from.text(), find(one.wallpaper)?.title() ?: stringResource(R.string.alive_auto_gone), { find(one.wallpaper)?.let { AliveStill(it, 24.dp) } }) { part = one }
                    }
                    if (schedule.times.size < AliveSchedule.MAX_PARTS) FlymeCommand(stringResource(R.string.alive_auto_add)) {
                        // The next free hour after the last one.
                        val taken = schedule.times.map { it.from }
                        val free = generateSequence(taken.maxOrNull() ?: LocalTime.of(7, 0)) { it.plusHours(1) }.drop(1).take(24).firstOrNull { it !in taken } ?: LocalTime.NOON
                        val new = Part(free, AliveCatalog.default.id)
                        put(schedule.copy(times = (schedule.times + new).sortedBy { it.from }))
                        part = new
                    }
                } else {
                    val chosen = schedule.list.count { find(it) != null }
                    FlymeAction(stringResource(R.string.alive_auto_list), stringResource(R.string.alive_auto_count, chosen)) { choosing = true }
                    FlymeAction(stringResource(R.string.alive_auto_at), schedule.at.text()) { timing = true }
                    FlymeToggle(stringResource(R.string.alive_auto_shuffle), null, schedule.shuffled) { put(schedule.copy(shuffled = it)) }
                }
            }
        }
    }

    AliveManySheet(choosing, known, schedule.list, { choosing = false }) {
        choosing = false
        put(schedule.copy(list = it))
    }
    HyperGoFlymeTime(timing, stringResource(R.string.alive_auto_at), schedule.at, { timing = false }) {
        timing = false
        put(schedule.copy(at = it))
    }
    PartSheets(part, schedule.times, known, { part = null }) { old, new ->
        put(schedule.copy(times = (schedule.times - old + listOfNotNull(new)).sortedBy { it.from }))
        part = null
    }
}

/** Which of the two ways was chosen last. */
private const val LAST = "auto_last"

/** What can be changed about one part of the day. [change] gets the old one and the new one, or `null` to remove it. */
@Composable
private fun PartSheets(part: Part?, all: List<Part>, known: List<AliveWallpaper>, dismiss: () -> Unit, change: (Part, Part?) -> Unit) {
    var last by remember { mutableStateOf(part) }
    SideEffect { if (part != null) last = part }
    val shown = part ?: last
    var timing by remember { mutableStateOf<Part?>(null) }
    var choosing by remember { mutableStateOf<Part?>(null) }
    val toast = flymeToast()
    FlymeActionSheet(part != null, shown?.from?.text().orEmpty(), if (shown == null) emptyList() else listOfNotNull(
        FlymeMenuItem(stringResource(R.string.alive_auto_change_time)) { timing = shown },
        FlymeMenuItem(stringResource(R.string.alive_auto_change_wallpaper)) { choosing = shown },
        // One has to stay, or there would be nothing to change to.
        if (all.size < 2) null else FlymeMenuItem(stringResource(R.string.light_delete), destructive = true) { change(shown, null) }
    ), dismiss)
    HyperGoFlymeTime(timing != null, stringResource(R.string.alive_auto_change_time), (timing ?: shown)?.from ?: LocalTime.NOON, { timing = null }) { at ->
        val old = timing ?: return@HyperGoFlymeTime
        if (all.any { it.from == at && it != old }) return@HyperGoFlymeTime toast(R.string.alive_auto_taken, false)
        timing = null
        change(old, old.copy(from = at))
    }
    AliveGridSheet(choosing != null, stringResource(R.string.alive_auto_change_wallpaper), known, { choosing = null }) { wallpaper ->
        val old = choosing ?: return@AliveGridSheet
        choosing = null
        change(old, old.copy(wallpaper = wallpaper.id))
    }
}

/** One of all wallpapers. */
@Composable
private fun AliveGridSheet(show: Boolean, title: String, known: List<AliveWallpaper>, dismiss: () -> Unit, choose: (AliveWallpaper) -> Unit) =
    FlymeSheet(show, title, dismiss, gap = 18.dp, foot = 0.dp) {
        Tiles(known, Modifier.weight(1f, fill = false)) { wallpaper ->
            Tile(wallpaper, null, Modifier.flymePressLayer().clickable(remember { MutableInteractionSource() }, FlymeIconPress, role = Role.Button) { choose(wallpaper) })
        }
        FlymeFootAction(stringResource(R.string.cancel), dismiss)
    }

/** Several of them. They keep the order in which they are touched. */
@Composable
private fun AliveManySheet(show: Boolean, known: List<AliveWallpaper>, start: List<String>, dismiss: () -> Unit, confirm: (List<String>) -> Unit) {
    FlymeSheet(show, stringResource(R.string.alive_auto_list), dismiss, gap = 18.dp) {
        val ids = remember(known) { known.mapTo(HashSet()) { it.id } }
        var chosen by remember { mutableStateOf(start.filter { it in ids }) }
        Tiles(known, Modifier.weight(1f, fill = false)) { wallpaper ->
            val place = chosen.indexOf(wallpaper.id)
            Tile(wallpaper, place >= 0, Modifier.flymePressLayer().toggleable(place >= 0, remember { MutableInteractionSource() }, FlymeIconPress, role = Role.Checkbox) {
                chosen = if (it) chosen + wallpaper.id else chosen - wallpaper.id
            })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.cancel), dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(stringResource(R.string.ok), { confirm(chosen) }, Modifier.weight(1f), primary = true, destructive = false, enabled = chosen.isNotEmpty())
        }
    }
}

/** All wallpapers with a heading for each series, the user's own first. */
@Composable
private fun Tiles(known: List<AliveWallpaper>, modifier: Modifier, tile: @Composable (AliveWallpaper) -> Unit) {
    val groups = remember(known) { known.groupBy { if (it.own != null) null else it.series }.toList() }
    LazyVerticalGrid(GridCells.Adaptive(72.dp), modifier, contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEach { (series, all) ->
            item("title " + series?.name, { GridItemSpan(maxLineSpan) }) {
                Text(series?.heading() ?: stringResource(R.string.alive_mine), Modifier.padding(top = 6.dp), color = LocalHyperGoColors.current.secondaryText,
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
            }
            items(all, { it.id }) { tile(it) }
        }
    }
}

@Composable
private fun Tile(wallpaper: AliveWallpaper, chosen: Boolean?, modifier: Modifier) {
    val c = LocalHyperGoColors.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            AliveStill(wallpaper, 72.dp)
            if (chosen == true) UsedMark(Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Text(wallpaper.title(), Modifier.padding(vertical = 6.dp), color = if (chosen == true) c.accent else c.primaryText, fontSize = 12.sp, lineHeight = 16.sp,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
