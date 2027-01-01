package com.eggfine.hypergo.ui.screens.modules

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.data.Pack
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What works at once comes first. The flowers need a file of the user. */
private val ORDER = listOf(AliveSeries.PHOTO, AliveSeries.COSMIC, AliveSeries.PHOENIX, AliveSeries.BUBBLE,
    AliveSeries.MUSIC, AliveSeries.WORD, AliveSeries.FLOWER, AliveSeries.FLOW, AliveSeries.RIBBON)

/** A row shows this many before "All" leads on, as in the wallpaper library of Flyme. */
private const val ROW = 5

/**
 * The wallpaper library of Flyme with the Alive wallpapers. A series is one tile there, and its preview goes on to the
 * others of it. The [whole] library shows every single one.
 */
@Composable
internal fun FlymeAlivePage(contentPadding: PaddingValues, modifier: Modifier, whole: Boolean, openAll: () -> Unit, openAuto: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { AliveSettings.of(context) }
    val toast = flymeToast()
    var version by remember { mutableIntStateOf(settings.version) }
    var auto by remember { mutableIntStateOf(autoState(settings)) }
    var active by remember { mutableStateOf<String?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Set while the user is away to allow the wallpaper. Coming back then goes on with it.
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var mine by remember { mutableStateOf(settings.designs) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<AliveDesign?>(null) }
    var making by rememberSaveable(stateSaver = AliveDesignSaver) { mutableStateOf<AliveDesign?>(null) }
    var managing by remember { mutableStateOf<AliveDesign?>(null) }
    var naming by remember { mutableStateOf<AliveDesign?>(null) }
    var deleting by remember { mutableStateOf<AliveDesign?>(null) }
    fun store(design: AliveDesign) {
        settings.store(design)
        mine = settings.designs
    }
    /** Runs [then] if there is room for one more. */
    fun oneMore(then: () -> Unit) = if (settings.designs.size < AliveDesign.MAX_COUNT) then() else toast(R.string.alive_make_full, false)
    fun make(wallpaper: AliveWallpaper) {
        if (wallpaper.own != null) making = wallpaper.own
        else oneMore {
            scope.launch {
                val name = AliveDesign.freeName(context.getString(wallpaper.name), mine.map { it.name })
                // The photo is copied, for which there may be no room.
                making = runCatching { AliveIdeas.start(context, wallpaper, name) }.getOrNull() ?: return@launch toast(R.string.alive_photo_failed, false)
            }
        }
    }
    fun use(wallpaper: AliveWallpaper) {
        wallpaper.pack?.takeIf { !it.isHere(context) }?.let { pack ->
            Packs.start(context, pack)
            return toast(R.string.alive_make_needs_strokes, false)
        }
        if (!inUse(context) && WallpaperAccess.missing(context)) asking = true
        else apply(context, settings, wallpaper, toast) { active = wallpaper.id }
    }
    LifecycleResumeEffect(Unit) {
        version = settings.version
        mine = settings.designs
        active = settings.wallpaper.id.takeIf { inUse(context) }
        val id = waiting
        waiting = null
        if (id != null && !WallpaperAccess.missing(context)) use(settings.find(id))
        onPauseOrDispose { }
    }
    // The page may lie under another one that changes things, and the schedule changes the wallpaper behind it.
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            version = settings.version
            auto = autoState(settings)
            mine = settings.designs
            active = settings.wallpaper.id.takeIf { inUse(context) }
        }
        settings.listen(listener)
        onDispose { settings.ignore(listener) }
    }
    val importer = rememberImporter { version = settings.version }
    val packs by Packs.states.collectAsState()
    // Photos and fonts of edits that were given up.
    LaunchedEffect(making == null, mine) { if (making == null) withContext(Dispatchers.IO) { AliveFiles.sweep(context) } }
    // What has arrived is there at once.
    LaunchedEffect(packs.keys) { version = settings.version }
    var removing by remember { mutableStateOf(false) }
    val pickPhoto = rememberPhotoPicker {
        version = settings.version
        open = AliveCatalog.of(AliveSeries.PHOTO).first().id
    }
    val missing = remember(version) { AlivePack.entries.filterTo(hashSetOf()) { !it.isHere(context) } }
    val shelf = Shelf(version, active, missing, packs, { pickPhoto(false) }) { open = it.id }
    val designs = remember(mine) { mine.map(AliveDesign::wallpaper) }
    val removable = remember(version, active, packs.keys) { AlivePacks.removable(context, active?.let(settings::find)) }

    HyperGoPageList(contentPadding, modifier) {
        if (whole || designs.isNotEmpty()) item("mine") {
            Column(Modifier.fillMaxWidth().padding(bottom = 15.dp)) {
                Shelfful(stringResource(R.string.alive_mine), designs, null, shelf, if (whole) null else openAll) {
                    PlusTile(stringResource(R.string.light_new), true) { oneMore { choosing = true } }
                }
            }
        }
        if (whole) ORDER.forEach { series ->
            item(series.name) { Column(Modifier.fillMaxWidth().padding(bottom = 15.dp)) { Series(series, shelf) } }
        } else {
            item("flyme") { SeriesRow(stringResource(R.string.alive_from_flyme), ORDER.filter { !it.isOriginal }, shelf, openAll) }
            item("original") { SeriesRow(stringResource(R.string.alive_original), ORDER.filter { it.isOriginal }, shelf, null) }
            item("more") {
                Column(Modifier.padding(top = 4.dp)) {
                    FlymeGroup {
                        if (designs.isEmpty()) FlymeAction(stringResource(R.string.alive_make_new), stringResource(R.string.alive_make_new_hint)) { oneMore { choosing = true } }
                        FlymeAction(stringResource(R.string.alive_auto_page), stringResource(auto), onClick = openAuto)
                    }
                }
            }
        }
        item("originals") {
            if (missing.isNotEmpty() || removable.isNotEmpty()) {
                HyperGoFlymeSection(stringResource(R.string.alive_originals))
                FlymeGroup {
                    if (missing.isNotEmpty()) FlymeCommand(stringResource(R.string.alive_import),
                        stringResource(if (importer.busy) R.string.alive_importing else R.string.alive_import_hint),
                        enabled = !importer.busy, onClick = importer::open)
                    if (removable.isNotEmpty()) FlymeCommand(stringResource(R.string.alive_pack_remove),
                        remember(removable, version) { Formatter.formatShortFileSize(context, Packs.sizeOf(context, removable)) }) { removing = true }
                }
            }
        }
    }
    AlivePreview(remember(open, mine) { open?.let(settings::find) }, settings, version, active, missing, { open = null }, { open = it.id }, ::use, pickPhoto, ::make, { managing = it }) { version = settings.version }
    AliveBaseSheet(choosing, { choosing = false }, { importing = true }, ::make)
    AliveImportSheet(importing, { importing = false }) { found ->
        val added = settings.add(found)
        mine = settings.designs
        when {
            found.isEmpty() -> toast(R.string.alive_import_nothing, false)
            added.isEmpty() -> toast(R.string.alive_make_full, false)
            else -> {
                open = added.first().id
                if (added.size < found.size) toast(R.string.alive_make_full, false)
            }
        }
    }
    AliveShareSheet(sharing) { sharing = null }
    AliveWorkshop(making, stored = mine.any { it.id == making?.id }, { making = null }) {
        making = null
        store(it)
        open = it.id
        toast(R.string.alive_make_saved, true)
    }
    ManageSheets(managing, { managing = it }, naming, { naming = it }, deleting, { deleting = it }, ::store, { sharing = it },
        copy = { old ->
            oneMore {
                val copy = old.copy(id = AliveDesign.newId(), name = AliveDesign.freeName(old.name, mine.map { it.name }))
                store(copy)
                open = copy.id
            }
        }) { old ->
        open = null
        if (active == old.id) active = old.base
        settings.delete(old)
        mine = settings.designs
    }
    HyperGoModalDialog(show = removing, title = stringResource(R.string.alive_pack_remove), summary = stringResource(R.string.alive_pack_remove_hint),
        onDismissRequest = { removing = false }, actions = {
            HyperGoDialogButton(stringResource(R.string.cancel), { removing = false }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.light_delete), {
                removing = false
                val gone = removable
                scope.launch {
                    AlivePacks.remove(context, gone)
                    version = settings.version
                }
            }, Modifier.weight(1f), isPrimary = true)
        })
    HyperGoModalDialog(show = asking, title = stringResource(R.string.alive_allow_title), summary = stringResource(R.string.alive_allow_hint),
        onDismissRequest = { asking = false }, actions = {
            HyperGoDialogButton(stringResource(R.string.cancel), { asking = false }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.alive_allow_open), {
                asking = false
                waiting = open
                if (!WallpaperAccess.openSettings(context)) waiting = null
            }, Modifier.weight(1f), isPrimary = true)
        })
}

/** What can be done with a wallpaper of the user's own. */
@Composable
private fun ManageSheets(
    managing: AliveDesign?, manage: (AliveDesign?) -> Unit, naming: AliveDesign?, rename: (AliveDesign?) -> Unit, deleting: AliveDesign?, remove: (AliveDesign?) -> Unit,
    store: (AliveDesign) -> Unit, share: (AliveDesign) -> Unit, copy: (AliveDesign) -> Unit, delete: (AliveDesign) -> Unit
) {
    // Keeps its words while it goes away.
    var last by remember { mutableStateOf(managing) }
    SideEffect { if (managing != null) last = managing }
    val shown = managing ?: last
    FlymeActionSheet(managing != null, shown?.name.orEmpty(), if (shown == null) emptyList() else listOf(
        FlymeMenuItem(stringResource(R.string.run_share)) { share(shown) },
        FlymeMenuItem(stringResource(R.string.light_rename)) { rename(shown) },
        FlymeMenuItem(stringResource(R.string.light_duplicate)) { copy(shown) },
        FlymeMenuItem(stringResource(R.string.light_delete), destructive = true) { remove(shown) }
    )) { manage(null) }
    AliveNameSheet(naming, { rename(null) }) { name ->
        naming?.let { store(it.copy(name = name)) }
        rename(null)
    }
    HyperGoModalDialog(show = deleting != null, title = stringResource(R.string.light_delete_title, shown?.name.orEmpty()), summary = stringResource(R.string.alive_make_delete_hint),
        onDismissRequest = { remove(null) }, actions = {
            HyperGoDialogButton(stringResource(R.string.cancel), { remove(null) }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.light_delete), {
                deleting?.let(delete)
                remove(null)
            }, Modifier.weight(1f), isPrimary = true)
        })
}

private fun AliveSeries.hint() = when (this) {
    AliveSeries.FLOWER -> R.string.alive_flower_hint
    AliveSeries.PHOENIX -> R.string.alive_phoenix_hint
    AliveSeries.COSMIC -> R.string.alive_cosmic_hint
    AliveSeries.BUBBLE -> R.string.alive_bubble_hint
    AliveSeries.MUSIC -> R.string.alive_music_hint
    AliveSeries.PHOTO -> R.string.alive_photo_hint
    AliveSeries.WORD -> R.string.alive_word_hint
    AliveSeries.FLOW -> R.string.alive_flow_hint
    AliveSeries.RIBBON -> R.string.alive_ribbon_hint
}

private fun inUse(context: Context): Boolean = runCatching {
    WallpaperManager.getInstance(context).wallpaperInfo?.component == ComponentName(context, AliveWallpaperService::class.java)
}.getOrDefault(false)

/** An active Alive wallpaper changes on the spot. Otherwise the system asks once. */
private fun apply(context: Context, settings: AliveSettings, wallpaper: AliveWallpaper, toast: (Int, Boolean) -> Unit, changed: () -> Unit) {
    val active = inUse(context)
    settings.choose(wallpaper)
    if (active) {
        changed()
        toast(R.string.alive_applied, true)
        return
    }
    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, AliveWallpaperService::class.java))
    runCatching { context.startActivity(intent) }.recoverCatching {
        context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
    }.onFailure { toast(R.string.alive_no_picker, false) }
}

/** What the rows of the library need to know and can do. */
private class Shelf(
    val version: Int, val active: String?, val missing: Set<AlivePack>, val packs: Map<Pack, Packs.State>,
    val pickPhoto: () -> Unit, val open: (AliveWallpaper) -> Unit
)

/** The name of a series, and that it is an own one of HyperGO. */
@Composable
internal fun AliveSeries.heading(): String = if (isOriginal) stringResource(R.string.alive_original_series, stringResource(title)) else stringResource(title)

@Composable
private fun Series(series: AliveSeries, shelf: Shelf) {
    val designs = remember(series) { AliveCatalog.of(series) }
    val note = if (designs.any { it.pack in shelf.missing }) R.string.alive_pack_hint else series.hint()
    Shelfful(series.heading(), designs, note, shelf, null,
        if (series == AliveSeries.PHOTO) ({ PlusTile(stringResource(R.string.alive_photo_pick), true, shelf.pickPhoto) }) else null)
}

/** Every series is one tile, with the picture of the one in use or else of its first. */
@Composable
private fun SeriesRow(title: String, series: List<AliveSeries>, shelf: Shelf, openAll: (() -> Unit)?) = Column(Modifier.fillMaxWidth().padding(bottom = 15.dp)) {
    SeriesTitle(title, openAll)
    LazyRow(Modifier.fillMaxWidth().padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(series, key = { it.name }) { one ->
            val designs = remember(one) { AliveCatalog.of(one) }
            val used = designs.firstOrNull { it.id == shelf.active }
            val design = used ?: designs.first()
            LibraryItem(design, used != null, shelf, stringResource(one.title), if (designs.size > 1) stringResource(R.string.alive_count, designs.size) else "")
        }
    }
}

/** What the row for the schedule says about it. */
private fun autoState(settings: AliveSettings): Int = when (settings.schedule.mode) {
    AliveSchedule.Mode.OFF -> R.string.state_off
    AliveSchedule.Mode.DAILY -> R.string.alive_auto_daily
    AliveSchedule.Mode.TIMES -> R.string.alive_auto_times
}

/** Wallpapers in a row to push aside, or without [openAll] in a grid of everything. */
@Composable
private fun Shelfful(title: String, designs: List<AliveWallpaper>, note: Int?, shelf: Shelf, openAll: (() -> Unit)?, first: (@Composable () -> Unit)?) {
    val item: @Composable (AliveWallpaper) -> Unit = { LibraryItem(it, it.id == shelf.active, shelf, it.title()) }
    SeriesTitle(title, openAll.takeIf { designs.size > ROW })
    if (note != null) Text(stringResource(note), Modifier.padding(horizontal = 15.dp).padding(top = 6.dp),
        color = LocalHyperGoColors.current.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
    if (openAll == null) return Shelves(designs, first, item)
    // The wallpaper in use is always among the shown ones.
    val used = designs.firstOrNull { it.id == shelf.active }
    val shown = designs.take(ROW).let { if (used == null || used in it) it else listOf(used) + it.dropLast(1) }
    LazyRow(Modifier.fillMaxWidth().padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (first != null) item("first") { first() }
        items(shown, key = { it.id }) { item(it) }
    }
}

/** Asks for the photo of the lock screen, or for one of its own for the home screen. */
@Composable
private fun rememberPhotoPicker(done: () -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val finish by rememberUpdatedState(done)
    var home by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val second = home
        scope.launch {
            val good = withContext(Dispatchers.IO) { runCatching { AlivePhotos.import(context, uri, second) }.isSuccess }
            if (good) finish() else toast(R.string.alive_photo_failed, false)
        }
    }
    return {
        home = it
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

@Composable
private fun SeriesTitle(title: String, all: (() -> Unit)?) {
    val c = LocalHyperGoColors.current
    Row(Modifier.fillMaxWidth().padding(start = 15.dp, end = 11.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = c.primaryText, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
        if (all != null) Text(stringResource(R.string.alive_all),
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = all).padding(horizontal = 4.dp, vertical = 1.dp),
            color = c.accent, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    }
}

/** As many columns as fit, filled to both edges. */
@Composable
private fun Shelves(designs: List<AliveWallpaper>, first: (@Composable () -> Unit)?, item: @Composable (AliveWallpaper) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)) {
        val columns = ((maxWidth + 8.dp) / (ITEM_WIDTH + 8.dp)).toInt().coerceAtLeast(2)
        val gap = ((maxWidth - ITEM_WIDTH * columns) / (columns - 1)).coerceIn(8.dp, 24.dp)
        val tiles = listOfNotNull(first) + designs.map { design -> @Composable { item(design) } }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.chunked(columns).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { row.forEach { it() } } }
        }
    }
}

/** [note] stands below the [name], unless there is something to say about a download. */
@Composable
private fun LibraryItem(design: AliveWallpaper, used: Boolean, shelf: Shelf, name: String, note: String? = null) {
    val c = LocalHyperGoColors.current
    val pack = design.pack?.takeIf(shelf.missing::contains)
    val state = pack?.let(shelf.packs::get)
    val load = pack?.let { loadText(it, state) }
    Column(Modifier.width(ITEM_WIDTH).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { shelf.open(design) }.semantics {
        selected = used
        if (load != null) stateDescription = load
    }) {
        Box {
            AliveStill(design, ITEM_WIDTH, shelf.version)
            val corner = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)
            if (pack != null) FetchMark(pack, state, corner) else if (used) UsedMark(corner)
        }
        Text(name, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 9.dp),
            color = if (used) c.accent else c.primaryText, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        val below = if (state != null || pack != null && note == null) fetchText(pack, state) else note
        if (below != null) Text(below, Modifier.fillMaxWidth().offset(y = (-7).dp),
            color = if (state is Packs.State.Failed) LocalFlymeTones.current.error else c.secondaryText, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

/** How large it is, how far it has come, or why it did not. */
@Composable
internal fun fetchText(pack: Pack, state: Packs.State?): String = when (state) {
    is Packs.State.Running -> if (state.waiting) stringResource(R.string.alive_pack_waiting) else stringResource(R.string.alive_pack_running, (state.done * 100 / pack.size).toInt())
    is Packs.State.Failed -> stringResource(state.reason)
    null -> Formatter.formatShortFileSize(LocalContext.current, pack.size)
}

/** What [FetchMark] says to those who cannot see it. */
@Composable
internal fun loadText(pack: Pack, state: Packs.State?): String = fetchText(pack, state).let { if (state == null) stringResource(R.string.fly_fetch, it) else it }

/** An arrow to fetch it, and while it is coming a ring that fills, with a square to stop it. */
@Composable
internal fun FetchMark(pack: Pack, state: Packs.State?, modifier: Modifier) {
    val accent = LocalHyperGoColors.current.accent
    val far by animateFloatAsState(if (state is Packs.State.Running) state.done.toFloat() / pack.size else 0f, label = "far")
    Canvas(modifier.size(24.dp).background(Color.Black.copy(.45f), CircleShape)) {
        val line = 1.8.dp.toPx()
        if (state is Packs.State.Running) {
            val at = Offset(line, line) * 1.4f
            val ring = Size(size.width - 2 * at.x, size.height - 2 * at.y)
            drawArc(Color.White.copy(.3f), 0f, 360f, false, at, ring, style = Stroke(line))
            drawArc(accent, -90f, 360f * far, false, at, ring, style = Stroke(line, cap = StrokeCap.Round))
            drawRect(Color.White, center - Offset(size.width, size.width) * .12f, size * .24f)
        } else {
            val s = size.width
            drawLine(Color.White, Offset(s * .5f, s * .27f), Offset(s * .5f, s * .6f), line, StrokeCap.Round)
            drawLine(Color.White, Offset(s * .36f, s * .47f), Offset(s * .5f, s * .61f), line, StrokeCap.Round)
            drawLine(Color.White, Offset(s * .64f, s * .47f), Offset(s * .5f, s * .61f), line, StrokeCap.Round)
            drawLine(Color.White, Offset(s * .34f, s * .73f), Offset(s * .66f, s * .73f), line, StrokeCap.Round)
        }
    }
}

@Composable
internal fun UsedMark(modifier: Modifier) {
    val accent = LocalHyperGoColors.current.accent
    Canvas(modifier.size(20.dp).background(accent, CircleShape)) {
        val s = size.width
        val line = 1.8.dp.toPx()
        drawLine(Color.White, Offset(s * .29f, s * .52f), Offset(s * .44f, s * .66f), line, StrokeCap.Round)
        drawLine(Color.White, Offset(s * .44f, s * .66f), Offset(s * .72f, s * .36f), line, StrokeCap.Round)
    }
}

/** The tile in front of others that brings something in. */
@Composable
private fun PlusTile(label: String, enabled: Boolean, click: () -> Unit) {
    val ink = LocalHyperGoColors.current.secondaryText
    Column(Modifier.size(ITEM_WIDTH, ITEM_HEIGHT).clip(RoundedCornerShape(12.dp)).background(LocalFlymeTones.current.track)
        .clickable(enabled, role = Role.Button, onClick = click).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        PlusSign(ink)
        Text(label, Modifier.padding(top = 8.dp), color = ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun PlusSign(color: Color) = Canvas(Modifier.size(24.dp)) {
    val line = 2.dp.toPx()
    val edge = size.width / 8
    drawLine(color, Offset(center.x, edge), Offset(center.x, size.height - edge), line)
    drawLine(color, Offset(edge, center.y), Offset(size.width - edge, center.y), line)
}

/** A still of the lock screen, drawn by the wallpaper itself. */
@Composable
internal fun AliveStill(design: AliveWallpaper, width: Dp, version: Int = 0, height: Dp = width * (ITEM_HEIGHT / ITEM_WIDTH), corner: Dp = if (width < 80.dp) width * .16f else 12.dp) {
    val dark = LocalIsDarkTheme.current
    val context = LocalContext.current
    // Always the whole screen, of which a lower place shows the middle.
    val (w, h) = with(LocalDensity.current) { width.roundToPx() to (width * (ITEM_HEIGHT / ITEM_WIDTH)).roundToPx() }
    val picture by produceState<Bitmap?>(null, design, dark, version, w) {
        // A flower that is not here yet shows a picture out of its film.
        val still = if (design.series == AliveSeries.FLOWER && !OriginalFiles.hasFlower(context, design.variant)) STILLS[design.variant - 1] else null
        value = if (still == null) AliveSnapshots.take(context, design, AliveScene.KEYGUARD, dark, w, h)
            else withContext(Dispatchers.IO) { BitmapFactory.decodeResource(context.resources, still) }
    }
    StillImage(picture, width, height, corner)
}

@Composable
internal fun StillImage(picture: Bitmap?, width: Dp, height: Dp, corner: Dp, alignment: Alignment = Alignment.Center) {
    Box(Modifier.size(width, height).clip(RoundedCornerShape(corner)).background(LocalFlymeTones.current.track)) {
        Crossfade(picture, label = "still") { still ->
            if (still != null) Image(remember(still) { still.asImageBitmap() }, null, Modifier.fillMaxSize(), alignment, ContentScale.Crop)
        }
    }
}

/** Takes the material from files, for those who cannot reach GitHub. */
private class Importer(private val choose: () -> Unit) {
    var busy by mutableStateOf(false)

    fun open() = choose()
}

@Composable
private fun rememberImporter(imported: () -> Unit): Importer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val holder = remember { arrayOfNulls<Importer>(1) }
    val toast = flymeToast()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        holder[0]?.busy = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { AlivePacks.import(context, uri) }.getOrDefault(false) }
            holder[0]?.busy = false
            toast(if (found) R.string.alive_import_done else R.string.alive_import_none, found)
            imported()
        }
    }
    return remember { Importer { picker.launch(arrayOf("*/*")) }.also { holder[0] = it } }
}

private val STILLS = listOf(R.drawable.alive_flower_still_1, R.drawable.alive_flower_still_2, R.drawable.alive_flower_still_3, R.drawable.alive_flower_still_4)
private val ITEM_WIDTH = 103.dp
private val ITEM_HEIGHT = 229.dp
