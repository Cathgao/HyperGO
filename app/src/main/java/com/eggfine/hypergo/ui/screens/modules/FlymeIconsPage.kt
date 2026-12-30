package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.collection.LruCache
import com.eggfine.flymeui.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveCatalog
import com.eggfine.hypergo.alive.AliveScene
import com.eggfine.hypergo.alive.AliveSnapshots
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.hook.rules.theme.IconBridge
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.tribute.AgeIcons
import com.eggfine.hypergo.ui.tribute.IconAge
import com.eggfine.hypergo.ui.tribute.IconPack
import com.eggfine.hypergo.ui.tribute.Stills
import com.eggfine.hypergo.ui.tribute.SystemApp
import com.eggfine.hypergo.ui.tribute.SystemIcons
import com.eggfine.hypergo.utils.IdleMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What a card shows of its generation. */
private val SAMPLE = listOf(SystemApp.PHONE, SystemApp.GALLERY, SystemApp.CALENDAR, SystemApp.SETTINGS, SystemApp.MUSIC, SystemApp.CAMERA)
private const val COLUMNS = 4

/** The newest generation first, as in the library of Flyme. A touch shows it, and the button at the foot puts it to use. */
@Composable
internal fun FlymeIconsPage(contentPadding: PaddingValues, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val ages = remember { IconAge.entries.asReversed() }
    // Without an answer the system has not loaded this part of HyperGO yet.
    var state by remember { mutableStateOf<InUse>(InUse.Asking) }
    var picked by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    // All pages start anew with new icons, and only then is there time to read.
    var news by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { state = withContext(Dispatchers.IO) { ask() } }
    LaunchedEffect(news) {
        if (news == 0) return@LaunchedEffect
        delay(600)
        toast(news, true)
        news = 0
    }
    val known = state as? InUse.Known
    val active = known?.age
    val age = IconAge.of(picked) ?: active ?: ages.first()
    // Flyme cut all icons alike, so that comes first.
    var choice by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val all = choice ?: known?.all ?: true
    val used = known?.mark == IconPack.mark(age, all)
    val apps by produceState<List<Shown>?>(null) { value = withContext(Dispatchers.IO) { installed(context) } }

    fun change(done: Int, act: suspend () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val good = withContext(Dispatchers.IO) { runCatching { act() }.getOrDefault(false) }
            state = withContext(Dispatchers.IO) { ask() }
            busy = false
            if (good) news = done else toast(R.string.fly_icons_failed, false)
        }
    }

    val missing = missingPacks(FlymePack.ICONS)
    if (missing.isNotEmpty()) {
        Box(modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
            FlymeFetch(missing, stringResource(R.string.fly_fetch_icons_title), stringResource(R.string.fly_fetch_icons_text), Modifier.widthIn(max = 480.dp)) {
                // Those in use can go back without the others.
                if (active != null) FlymeTextButton(stringResource(R.string.fly_icons_back)) { change(R.string.fly_icons_back_done) { IconBridge.clear() } }
            }
        }
        return
    }

    Box(modifier) {
        val bottom = contentPadding.calculateBottomPadding()
        HyperGoPageList(PaddingValues(top = contentPadding.calculateTopPadding(), bottom = bottom + FOOT), Modifier.fillMaxSize()) {
            item("ages") {
                val at = ages.indexOf(age)
                val row = rememberLazyListState((at - 1).coerceAtLeast(0))
                LaunchedEffect(at) {
                    val seen = row.layoutInfo
                    val card = seen.visibleItemsInfo.firstOrNull { it.index == at }
                    // The first look is right already. After that, a card that is cut off comes all the way in.
                    if (card != null && (card.offset < 0 || card.offset + card.size > seen.viewportEndOffset)) row.animateScrollToItem((at - 1).coerceAtLeast(0))
                }
                LazyRow(Modifier.fillMaxWidth().padding(bottom = 16.dp), row, contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ages, key = { it.number }) { AgeCard(it, it == age, it == active, all) { picked = it.number } }
                }
            }
            item("wall") { IconWall(age, all, apps) }
            item("outline") {
                Spacer(Modifier.height(16.dp))
                FlymeGroup {
                    FlymeToggle(stringResource(R.string.fly_icons_outline), stringResource(R.string.fly_icons_outline_hint), all) { choice = it }
                }
            }
            item("hint") {
                Text(stringResource(R.string.fly_icons_hint), Modifier.padding(horizontal = 32.dp).padding(bottom = 20.dp),
                    color = LocalHyperGoColors.current.secondaryText, fontSize = 13.sp, lineHeight = 19.sp)
            }
            if (active != null) item("back") {
                FlymeGroup {
                    FlymeCommand(stringResource(R.string.fly_icons_back), stringResource(R.string.fly_icons_back_hint), enabled = !busy) {
                        change(R.string.fly_icons_back_done) { IconBridge.clear() }
                    }
                }
            }
        }
        val ground = LocalHyperGoColors.current.pageBackground
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(0f to ground.copy(0f), .28f to ground, 1f to ground))
            .padding(horizontal = 24.dp).padding(top = 26.dp, bottom = bottom + 14.dp), contentAlignment = Alignment.Center) {
            val text = when {
                state == InUse.NoAnswer || known?.ready == false -> R.string.fly_icons_reboot
                used -> R.string.alive_in_use
                else -> R.string.fly_icons_use
            }
            FlymeFootButton(stringResource(text), !busy && known?.ready == true && !used) {
                change(R.string.fly_icons_done) {
                    val file = File(context.cacheDir, "flyme_icons.zip")
                    file.writeBytes(IconPack.build(context, age, all))
                    try { IconBridge.put(file) } finally { file.delete() }
                }
            }
        }
    }
}

private val FOOT = 74.dp

private sealed interface InUse {
    data object Asking : InUse
    data object NoAnswer : InUse
    /** Not [ready] while the system still runs an older version of its part. */
    data class Known(val mark: String, val ready: Boolean) : InUse {
        private val parts = mark.split('.')
        val age = IconAge.of(parts[0].toIntOrNull())
        val all = parts.getOrNull(2)?.let { it == "1" }
    }
}

private fun ask(): InUse = IconBridge.current()?.let { InUse.Known(it, IconBridge.isReady()) } ?: InUse.NoAnswer

@Composable
private fun AgeCard(age: IconAge, chosen: Boolean, used: Boolean, all: Boolean, click: () -> Unit) {
    val c = LocalHyperGoColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(CARD).clip(shape).clickable(role = Role.Button, onClick = click).semantics { selected = chosen }) {
        Box(Modifier.size(CARD, CARD * 1.34f).clip(shape).background(LocalFlymeTones.current.track)) {
            Wallpaper(age, CARD, CARD * 1.34f)
            Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SAMPLE.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { DeskIcon(age, it, 26.dp, true, all) } } }
            }
            if (chosen) Box(Modifier.matchParentSize().border(2.dp, c.accent, shape))
            if (used) UsedMark(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 6.dp))
        }
        Text(age.title, Modifier.fillMaxWidth().padding(top = 8.dp), color = if (chosen) c.accent else c.primaryText,
            fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
        Text(age.year.toString(), Modifier.fillMaxWidth().padding(bottom = 6.dp), color = c.secondaryText,
            fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
    }
}

private val CARD = 92.dp

/** The home screen of that time with the apps of this phone. */
@Composable
private fun IconWall(age: IconAge, all: Boolean, apps: List<Shown>?) {
    BoxWithConstraints(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalFlymeTones.current.track)) {
        val wide = maxWidth
        Box(Modifier.matchParentSize()) { Wallpaper(age, wide, wide * 1.9f, Modifier.fillMaxSize()) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // An empty list keeps the place of the icons until they are known.
            (apps ?: SystemApp.entries.take(24).map { Shown(it, "") }).chunked(COLUMNS).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { shown ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (apps == null) Spacer(Modifier.size(ICON)) else DeskIcon(age, shown.app, ICON, true, all)
                            Text(shown.label, Modifier.padding(horizontal = 2.dp).padding(top = 6.dp),
                                color = if (age.era.dark) Color(0xFF3C4048) else Color.White, fontSize = 12.sp, lineHeight = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val ICON = 54.dp

@Composable
private fun Wallpaper(age: IconAge, wide: Dp, high: Dp, modifier: Modifier = Modifier.size(wide, high)) {
    val context = LocalContext.current
    val (w, h) = with(LocalDensity.current) { wide.roundToPx() to high.roundToPx() }
    val picture by produceState<ImageBitmap?>(null, age, w, h) {
        value = DeskPictures.wallpaper(context, age, w, h)
    }
    Crossfade(picture, modifier, label = "wallpaper") { now ->
        if (now != null) Image(now, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Without the [originals] it is a drawn one. */
@Composable
internal fun DeskIcon(age: IconAge, app: SystemApp, size: Dp, originals: Boolean, all: Boolean = true) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val picture by produceState(DeskPictures.ready(age, app, px, all, originals), age, app, px, all, originals) { value = DeskPictures.icon(context, age, app, px, all, originals) }
    Box(Modifier.size(size)) { picture?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

/** Pictures for this page only. The package has its own, larger ones. */
private object DeskPictures {
    /** Before the [originals] are there, every icon is a drawn one. */
    private data class Key(val age: IconAge, val app: SystemApp?, val width: Int, val height: Int, val all: Boolean = true, val originals: Boolean = true)

    private val cache = object : LruCache<Key, ImageBitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    private var firmware: SystemIcons.Firmware? = null

    init {
        IdleMemory.whenHidden { cache.evictAll(); firmware = null }
    }

    fun ready(age: IconAge, app: SystemApp, size: Int, all: Boolean, originals: Boolean): ImageBitmap? = cache[Key(age, app, size, size, all, originals)]

    suspend fun icon(context: Context, age: IconAge, app: SystemApp, size: Int, all: Boolean, originals: Boolean): ImageBitmap? = ready(age, app, size, all, originals) ?: withContext(IconPack.drawing) {
        ready(age, app, size, all, originals) ?: runCatching {
            AgeIcons.load(context)
            if (age == IconAge.TWELVE && firmware == null && originals) firmware = SystemIcons.Firmware.load(context)
            IconPack.picture(IconPack.shaped(age, app, firmware, all), size, fine = 2).asImageBitmap().also { cache.put(Key(age, app, size, size, all, originals), it) }
        }.getOrNull()
    }

    suspend fun wallpaper(context: Context, age: IconAge, width: Int, height: Int): ImageBitmap? {
        val name = age.wallpaper
        if (name != null) return AliveSnapshots.take(context, AliveCatalog.find(name), AliveScene.UNLOCKED, false, width, height)?.asImageBitmap()
        val key = Key(age, null, width, height)
        return cache[key] ?: withContext(IconPack.drawing) {
            cache[key] ?: Stills.paint(age.era, width, height, 375f, 375f * height / width)?.home?.also { cache.put(key, it) }
        }
    }
}

private class Shown(val app: SystemApp, val label: String)

/** Those of the apps that this phone has, under the names of its own home screen. */
private fun installed(context: Context): List<Shown> {
    val manager = context.packageManager
    val names = HashMap<String, String>()
    val pages = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    for (page in pages) {
        val label = page.loadLabel(manager).toString()
        names[page.activityInfo.name] = label
        // The dialler lives in the contacts, and its name must not become theirs.
        if (page.activityInfo.name !in SystemApp.PHONE.icons) names.putIfAbsent(page.activityInfo.packageName, label)
    }
    return SystemApp.entries.mapNotNull { app -> app.icons.firstNotNullOfOrNull(names::get)?.let { Shown(app, it) } }
        .ifEmpty { SystemApp.entries.map { Shown(it, "") } }
}
